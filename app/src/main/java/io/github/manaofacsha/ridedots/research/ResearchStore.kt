package io.github.manaofacsha.ridedots.research

import io.github.manaofacsha.ridedots.research.ResearchSchema.Consent
import io.github.manaofacsha.ridedots.research.ResearchSchema.Profile
import io.github.manaofacsha.ridedots.i18n.T
import java.io.File
import java.text.SimpleDateFormat
import java.util.Locale

/**
 * 연구 참여 상태기계 + 기기 안 대기열(보낼 것) + 보낸 내역. 파일 하나(research_state.json)에 원자적으로 저장한다.
 * 안드로이드 없이 File 만으로 동작해 JVM 단위 테스트가 가능하다. 네트워크는 [ResearchSync] 가 한다.
 *
 * 상태:  NONE(참여 안 함) --join--> ACTIVE --withdraw--> WITHDRAWING --(서버 삭제 끝)--> NONE
 *        ACTIVE 에서만 탑승을 대기열에 넣는다. withdraw 즉시 대기열(아직 안 보낸 것)을 지우고 수집을 멈춘다.
 */
class ResearchStore(val file: File) {

    enum class Phase { NONE, ACTIVE, WITHDRAWING }

    /** 서버에 할 일 하나. path 의 {uid} 는 보낼 때 익명 계정 번호로 바뀐다. */
    data class Op(
        val kind: String,      // consent | profile | ride | deletion | account
        val method: String,    // create | delete | delete_account
        val path: String,      // 컬렉션 경로 (예: participants/{uid}/rides)
        val docId: String,
        val fields: Map<String, Any>? = null,
        val createdMs: Long = 0L,
        /** 탑승이면 기기 안 세션 id(중복 방지). 서버로는 보내지 않는다. */
        val sessionId: String? = null,
    )

    data class Sent(val kind: String, val path: String, val docId: String, val fields: Map<String, Any>, val sentMs: Long)

    data class State(
        val phase: Phase = Phase.NONE,
        val consent: Consent? = null,
        val joinedAtMs: Long = 0L,
        val uid: String? = null,
        val refreshToken: String? = null,
        val idToken: String? = null,
        val idTokenExpMs: Long = 0L,
        val rideSeq: Long = 0L,
        /** 주(YYYY-Www)별로 만든 탑승 문서 수 — 문서 이름 번호(00~59) */
        val dayCounts: Map<String, Int> = emptyMap(),
        val sessions: List<String> = emptyList(),
        val wifiOnly: Boolean = false,
        val profile: Profile? = null,
        val rejected: Int = 0,
        val lastSyncMs: Long = 0L,
        val lastError: String? = null,
        /** 마지막 철회 결과(사람이 읽는 문장)와 시각 — 참여 안 함 화면에 보여 준다 */
        val withdrawResult: String? = null,
        val withdrawMs: Long = 0L,
        val pending: List<Op> = emptyList(),
        val sent: List<Sent> = emptyList(),
    )

    // ---------------- 읽기·쓰기 ----------------

    @Volatile private var cache: State? = null

    fun load(): State = synchronized(LOCK) {
        cache ?: (runCatching { if (file.exists()) decode(MiniJson.obj(file.readText())) else State() }.getOrElse { State() })
            .also { cache = it }
    }

    fun save(s: State) = synchronized(LOCK) {
        val tmp = File(file.parentFile, file.name + ".tmp")
        val text = MiniJson.write(encode(s))
        tmp.writeText(text)
        if (!tmp.renameTo(file)) { file.writeText(text); tmp.delete() }
        cache = s
    }

    fun update(f: (State) -> State): State = synchronized(LOCK) { f(load()).also { save(it) } }

    // ---------------- 상태 바꾸기(순수 규칙) ----------------

    /** 참여 시작. 조건(19세·한국·필수 동의)이 안 맞으면 false. */
    fun join(c: Consent, appVer: String, androidMajor: Int, nowMs: Long): Boolean = synchronized(LOCK) {
        if (!c.canJoin || (c.version != ResearchSchema.CONSENT_VER && c.version != ResearchSchema.CONSENT_VER_QUICK)) return false
        val cur = load()
        if (cur.phase != Phase.NONE) return false
        save(State(
            phase = Phase.ACTIVE, consent = c.copy(atMs = nowMs, date = c.date.ifEmpty { day(nowMs) }), joinedAtMs = nowMs,
            wifiOnly = cur.wifiOnly,
            pending = listOf(Op("consent", "create", "participants", UID,
                ResearchSchema.participantDoc(c.copy(date = c.date.ifEmpty { day(nowMs) }), appVer, androidMajor), nowMs)),
        ))
        true
    }

    /** 1회성 프로필 저장(고치기 포함): 안 보낸 프로필은 바꿔 끼우고, 보낸 것이 있으면 지운 뒤 새로 만든다. */
    fun setProfile(p: Profile, nowMs: Long): Boolean = synchronized(LOCK) {
        val s = load()
        if (s.phase != Phase.ACTIVE) return false
        val c = s.consent ?: return false
        var pending = s.pending.filterNot { it.kind == "profile" && it.method == "create" }
        if (s.sent.any { it.kind == "profile" } && pending.none { it.kind == "profile" && it.method == "delete" }) {
            pending = pending + Op("profile", "delete", PROFILE_PATH, "current", null, nowMs)
        }
        ResearchSchema.profileDoc(p, c)?.let { pending = pending + Op("profile", "create", PROFILE_PATH, "current", it, nowMs) }
        save(s.copy(profile = p, pending = pending))
        true
    }

    /**
     * 끝난 탑승 하나를 대기열에 넣는다(설문 저장·건너뛰기·짧은 탑승 직후). 참여 전 시작한 탑승·이미 넣은 탑승은 넣지 않는다.
     * 반환: 넣었으면 true.
     */
    fun enqueueRide(row: Map<String, String>, appVer: String, nowMs: Long): Boolean = synchronized(LOCK) {
        val s = load()
        if (s.phase != Phase.ACTIVE) return false
        val c = s.consent ?: return false
        val sid = row["session_id"].orEmpty()
        if (sid.isEmpty() || sid in s.sessions) return false
        val startMs = parseLocal(row["start_local"]) ?: return false
        if (startMs < s.joinedAtMs) return false
        val doc0 = ResearchSchema.rideDoc(row, c, s.rideSeq + 1, appVer) ?: return false
        val week = doc0["week"] as String
        val n = s.dayCounts[week] ?: 0
        if (n >= MAX_RIDES_PER_WEEK) return false
        val docId = week.replace("-", "") + "-" + "%02d".format(Locale.US, n)
        var pending = s.pending + Op("ride", "create", RIDES_PATH, docId, doc0, nowMs, sid)
        // 대기열 상한: 탑승이 200건을 넘으면 가장 오래된 탑승부터 버린다(동의·프로필은 남김).
        val rides = pending.filter { it.kind == "ride" }
        if (rides.size > MAX_QUEUED_RIDES) pending = pending - rides.take(rides.size - MAX_QUEUED_RIDES).toSet()
        save(s.copy(
            rideSeq = s.rideSeq + 1,
            dayCounts = (s.dayCounts + (week to n + 1)).entries.sortedBy { it.key }.takeLast(12).associate { it.key to it.value },
            sessions = (s.sessions + sid).takeLast(500),
            pending = pending,
        ))
        true
    }

    /**
     * 연구 참여 그만두기: 즉시 수집 중단 + 기기 안 대기열 삭제 + (서버에 보낸 게 있으면) 서버 삭제 작업을 만든다.
     * 반환: 서버 삭제가 필요하면 true(→ [ResearchSync] 실행), 아니면 false(이미 끝).
     */
    fun withdraw(nowMs: Long): Boolean = synchronized(LOCK) {
        val s = load()
        if (s.phase == Phase.NONE) return false
        if (s.uid == null) {
            save(State(wifiOnly = s.wifiOnly, withdrawResult = T.r("그만뒀어요. 서버로 보낸 기록이 없어서 지울 것도 없어요. 기기 안 대기열은 지웠어요.",
                "You've left the study. Nothing was sent to the server, so there was nothing to delete there. The queue on this device was deleted."), withdrawMs = nowMs))
            return false
        }
        if (s.phase == Phase.WITHDRAWING) return true
        val deletes = s.sent.filter { it.kind == "ride" || it.kind == "profile" }
            .map { Op(it.kind, "delete", it.path, it.docId, null, nowMs) }
        // 순서: ① 삭제 요청 기록(동의 문서가 있어야 만들 수 있음) ② 탑승·프로필 ③ 동의 문서 ④ 익명 계정.
        // 회장 스크립트는 ①을 보고 앱이 놓친 문서까지 지운 뒤 ①도 지운다.
        val ops = listOfNotNull(
            if (s.sent.any { it.kind == "consent" }) Op("deletion", "create", "deletions", UID,
                linkedMapOf("schema" to ResearchSchema.SCHEMA, "date" to day(nowMs), "deleted" to (deletes.size + 1).toLong()), nowMs) else null,
        ) + deletes +
            Op("consent", "delete", "participants", UID, null, nowMs) +
            // docId 자리에 지울 탑승 수를 적어 둔다(끝났을 때 결과 문장용 — 서버로 가지 않음)
            Op("account", "delete_account", "", s.sent.count { it.kind == "ride" }.toString(), null, nowMs)
        save(s.copy(phase = Phase.WITHDRAWING, pending = ops, withdrawResult = null, lastError = null))
        true
    }

    /** 서버 작업 하나가 끝났을 때(성공 또는 서버가 영구 거절). */
    fun opDone(op: Op, nowMs: Long, rejected: Boolean = false) = synchronized(LOCK) {
        val s = load()
        val pending = s.pending.toMutableList()
        val idx = pending.indexOfFirst { it == op }
        if (idx >= 0) pending.removeAt(idx)
        else if (s.phase == Phase.WITHDRAWING && op.method == "create" && !rejected && op.kind != "deletion") {
            // 철회 버튼을 누르는 순간 이미 보내던 문서가 뒤늦게 만들어졌다 → 그것도 지우도록 맨 앞에 넣는다.
            pending.add(0, Op(op.kind, "delete", op.path, op.docId, null, nowMs))
        }
        var sent = s.sent
        if (!rejected) {
            when (op.method) {
                "create" -> if (op.kind != "deletion") sent = sent.filterNot { it.path == op.path && it.docId == op.docId } +
                    Sent(op.kind, op.path, op.docId, op.fields.orEmpty(), nowMs)
                "delete" -> sent = sent.filterNot { it.path == op.path && it.docId == op.docId }
            }
        }
        var next = s.copy(pending = pending, sent = sent, rejected = s.rejected + if (rejected) 1 else 0)
        if (rejected && op.kind == "consent" && op.method == "create") {
            // 동의 기록이 거절되면 뒤의 탑승도 모두 거절된다 — 사용자에게 알린다(휴대폰 날짜가 틀렸거나 수집이 멈춘 경우).
            next = next.copy(lastError = consentRejectedMessage())
        }
        if (s.phase == Phase.WITHDRAWING && op.method == "delete_account") {
            val n = op.docId.toIntOrNull() ?: 0
            next = State(wifiOnly = s.wifiOnly, withdrawMs = nowMs,
                withdrawResult = withdrawDoneMessage(n))
        }
        save(next)
    }

    fun setWifiOnly(v: Boolean) { update { it.copy(wifiOnly = v) } }

    fun setAuth(uid: String, refresh: String, idToken: String, expMs: Long) = synchronized(LOCK) {
        val s = load()
        if (s.phase == Phase.NONE) {
            // 익명 가입 요청이 오가는 사이에 사용자가 그만뒀다(레드팀 보안 4) → 방금 생긴 계정과, 곧 만들어질 수 있는 동의 문서를 지운다.
            save(State(phase = Phase.WITHDRAWING, uid = uid, refreshToken = refresh, idToken = idToken, idTokenExpMs = expMs,
                wifiOnly = s.wifiOnly, withdrawResult = null,
                pending = listOf(Op("consent", "delete", "participants", UID, null, s.withdrawMs),
                    Op("account", "delete_account", "", "", null, s.withdrawMs))))
            return
        }
        save(s.copy(uid = uid, refreshToken = refresh, idToken = idToken, idTokenExpMs = expMs))
    }

    fun noteSync(nowMs: Long, error: String?) { update { it.copy(lastSyncMs = nowMs, lastError = error) } }

    /** 서버 계정이 사라진 경우(예: 토큰 무효) — 철회 중이면 더 지울 방법이 없으므로 마무리한다. */
    fun finishWithdrawWithoutAccount(nowMs: Long, why: String) = synchronized(LOCK) {
        val s = load()
        if (s.phase != Phase.WITHDRAWING) return
        // 남은 일이 계정 지우기뿐이면(앞서 지웠는데 응답을 못 받은 경우) 실제로는 끝난 것이다.
        val onlyAccount = s.pending.all { it.method == "delete_account" }
        val n = s.pending.firstOrNull { it.method == "delete_account" }?.docId?.toIntOrNull() ?: s.sent.count { it.kind == "ride" }
        save(State(wifiOnly = s.wifiOnly, withdrawMs = nowMs,
            withdrawResult = if (onlyAccount) withdrawDoneMessage(n) else {
                val id = s.uid?.take(8) ?: "-"
                T.r("그만뒀어요. 서버 삭제를 끝까지 못 했어요($why). 남은 기록은 1년 안에 자동으로 지워져요. 더 빨리 지우려면 비공개 창구로 참여 번호($id)를 보내 주세요.",
                    "You've left the study. Server deletion didn't finish ($why). Remaining records are deleted automatically within 1 year. To delete them sooner, send your participant ID ($id) through the private channel.")
            }))
    }

    companion object {
        /** 동의 기록이 거절됐을 때의 안내. [isConsentRejected] 로 다시 알아본다(두 언어 모두). */
        private const val CONSENT_REJECTED_KO = "서버가 참여 기록을 받지 않았어요"
        private const val CONSENT_REJECTED_EN = "The server didn't accept your participation record"
        fun consentRejectedMessage(): String = T.r(
            "$CONSENT_REJECTED_KO(휴대폰 날짜를 확인해 주세요. 연구 수집이 잠시 멈췄을 수도 있어요)",
            "$CONSENT_REJECTED_EN (check your phone's date, or data collection may be paused)")
        fun isConsentRejected(msg: String?): Boolean =
            msg != null && (msg.startsWith(CONSENT_REJECTED_KO) || msg.startsWith(CONSENT_REJECTED_EN))
        fun withdrawDoneMessage(rides: Int): String = T.r(
            "그만뒀어요. 서버에 있던 내 기록(탑승 ${rides}건 포함)을 지웠고, 기기 안 대기열도 지웠어요.",
            "You've left the study. Your records on the server (including $rides rides) and the queue on this device were deleted.")

        private val LOCK = Any()
        const val FILE_NAME = "research_state.json"
        const val UID = "{uid}"
        const val RIDES_PATH = "participants/{uid}/rides"
        const val PROFILE_PATH = "participants/{uid}/profile"
        const val MAX_RIDES_PER_WEEK = 60
        const val MAX_QUEUED_RIDES = 200

        fun day(ms: Long): String = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(java.util.Date(ms))

        fun parseLocal(s: String?): Long? = runCatching {
            SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ssZ", Locale.US).parse(s!!)!!.time
        }.getOrNull()

        // ---------- JSON ----------
        fun encode(s: State): Map<String, Any?> = linkedMapOf(
            "v" to 1L,
            "phase" to s.phase.name,
            "consent" to s.consent?.let { c ->
                linkedMapOf("ride" to c.ride, "health" to c.health, "profile" to c.profile, "overseas" to c.overseas,
                    "age19" to c.age19, "korea" to c.korea, "version" to c.version, "atMs" to c.atMs, "date" to c.date)
            },
            "joinedAtMs" to s.joinedAtMs, "uid" to s.uid, "refreshToken" to s.refreshToken,
            "idToken" to s.idToken, "idTokenExpMs" to s.idTokenExpMs,
            "rideSeq" to s.rideSeq, "dayCounts" to s.dayCounts.mapValues { it.value.toLong() },
            "sessions" to s.sessions, "wifiOnly" to s.wifiOnly,
            "profile" to s.profile?.let { p ->
                linkedMapOf("ageBand" to p.ageBand, "sex" to p.sex, "mssqChild" to p.mssqChild, "mssqAdult" to p.mssqAdult, "migraine" to p.migraine)
            },
            "rejected" to s.rejected.toLong(), "lastSyncMs" to s.lastSyncMs, "lastError" to s.lastError,
            "withdrawResult" to s.withdrawResult, "withdrawMs" to s.withdrawMs,
            "pending" to s.pending.map { o ->
                linkedMapOf("kind" to o.kind, "method" to o.method, "path" to o.path, "docId" to o.docId,
                    "fields" to o.fields, "createdMs" to o.createdMs, "sessionId" to o.sessionId)
            },
            "sent" to s.sent.map { x ->
                linkedMapOf("kind" to x.kind, "path" to x.path, "docId" to x.docId, "fields" to x.fields, "sentMs" to x.sentMs)
            },
        )

        @Suppress("UNCHECKED_CAST")
        fun decode(m: Map<String, Any?>): State {
            fun l(k: String, mm: Map<String, Any?> = m) = (mm[k] as? Number)?.toLong() ?: 0L
            fun b(k: String, mm: Map<String, Any?>) = mm[k] as? Boolean ?: false
            fun str(k: String, mm: Map<String, Any?> = m) = mm[k] as? String
            fun fields(x: Any?): Map<String, Any>? = (x as? Map<String, Any?>)?.filterValues { it != null } as Map<String, Any>?
            val c = (m["consent"] as? Map<String, Any?>)?.let { c ->
                Consent(b("ride", c), b("health", c), b("profile", c), b("overseas", c), b("age19", c), b("korea", c),
                    str("version", c) ?: "", l("atMs", c), str("date", c).orEmpty())
            }
            val p = (m["profile"] as? Map<String, Any?>)?.let { p ->
                Profile(str("ageBand", p), str("sex", p), str("mssqChild", p), str("mssqAdult", p), str("migraine", p))
            }
            return State(
                phase = runCatching { Phase.valueOf(str("phase") ?: "NONE") }.getOrDefault(Phase.NONE),
                consent = c, joinedAtMs = l("joinedAtMs"), uid = str("uid"), refreshToken = str("refreshToken"),
                idToken = str("idToken"), idTokenExpMs = l("idTokenExpMs"), rideSeq = l("rideSeq"),
                dayCounts = (m["dayCounts"] as? Map<String, Any?>).orEmpty().mapValues { (it.value as? Number)?.toInt() ?: 0 },
                sessions = (m["sessions"] as? List<Any?>).orEmpty().filterIsInstance<String>(),
                wifiOnly = m["wifiOnly"] as? Boolean ?: false, profile = p, rejected = l("rejected").toInt(),
                lastSyncMs = l("lastSyncMs"), lastError = str("lastError"),
                withdrawResult = str("withdrawResult"), withdrawMs = l("withdrawMs"),
                pending = (m["pending"] as? List<Any?>).orEmpty().mapNotNull { x ->
                    val o = x as? Map<String, Any?> ?: return@mapNotNull null
                    Op(str("kind", o) ?: return@mapNotNull null, str("method", o) ?: return@mapNotNull null,
                        str("path", o).orEmpty(), str("docId", o).orEmpty(), fields(o["fields"]), l("createdMs", o), str("sessionId", o))
                },
                sent = (m["sent"] as? List<Any?>).orEmpty().mapNotNull { x ->
                    val o = x as? Map<String, Any?> ?: return@mapNotNull null
                    Sent(str("kind", o) ?: return@mapNotNull null, str("path", o).orEmpty(), str("docId", o).orEmpty(),
                        fields(o["fields"]).orEmpty(), l("sentMs", o))
                },
            )
        }
    }
}
