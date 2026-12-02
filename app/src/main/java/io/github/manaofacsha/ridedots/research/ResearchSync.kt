package io.github.manaofacsha.ridedots.research

import io.github.manaofacsha.ridedots.i18n.T
import java.net.URLEncoder

/**
 * 연구 서버와 통신(Firebase, SDK 없이 REST). 접속하는 곳은 아래 세 호스트뿐이다(ResearchHttp 가 다시 검사).
 *  - identitytoolkit.googleapis.com : 익명 계정 만들기 · 계정 지우기
 *  - securetoken.googleapis.com     : 로그인 토큰 새로 받기
 *  - firestore.googleapis.com       : 문서 만들기 · 지우기 (서울 asia-northeast3)
 *
 * 대기열의 작업을 앞에서부터 하나씩 처리한다. 네트워크 오류·서버 일시 오류면 멈추고 다음에 다시 한다.
 * 서버가 규칙으로 거절(403/400)한 작업은 버리고 [ResearchStore.State.rejected] 를 센다(무한 재시도 방지).
 */
class ResearchSync(
    private val store: ResearchStore,
    private val http: Transport,
    private val cfg: Config = Config(),
    private val clock: () -> Long = System::currentTimeMillis,
) {
    fun interface Transport {
        /** 응답 코드와 본문. 연결 실패는 예외. */
        fun send(method: String, url: String, headers: Map<String, String>, body: String?): Response
    }

    data class Response(val code: Int, val body: String)

    data class Config(
        val project: String = PROJECT_ID,
        val apiKey: String = API_KEY,
        /** API 키 '안드로이드 앱 제한' 용 머리글(패키지 이름 + 서명 인증서 SHA-1). 비면 안 붙인다. */
        val androidPackage: String = "",
        val androidCertSha1: String = "",
    )

    enum class Outcome { NOTHING_TO_DO, DONE, PARTIAL, OFFLINE_OR_LATER, WAIT_WIFI }

    private val docs get() = "https://firestore.googleapis.com/v1/projects/${cfg.project}/databases/(default)/documents"

    /** [metered] 지금 연결이 데이터 요금제(와이파이 아님)인지. '와이파이에서만'이면 업로드를 미룬다(철회 삭제는 바로). */
    fun run(metered: Boolean): Outcome = synchronized(RUN_LOCK) {
        val s0 = store.load()
        if (s0.phase == ResearchStore.Phase.NONE || s0.pending.isEmpty()) return Outcome.NOTHING_TO_DO
        if (s0.phase == ResearchStore.Phase.ACTIVE && s0.wifiOnly && metered) return Outcome.WAIT_WIFI
        var done = 0
        try {
            var guard = 0
            while (guard++ < 1000) {
                val s = store.load()
                val op = s.pending.firstOrNull() ?: break
                if (s.phase == ResearchStore.Phase.NONE) break
                val token = token(s) ?: run {
                    val s2 = store.load()
                    if (s2.phase == ResearchStore.Phase.WITHDRAWING && s2.uid != null && s2.refreshToken == null) {
                        store.finishWithdrawWithoutAccount(clock(), T.r("로그인 정보 없음", "no sign-in data"))
                    }
                    if (s2.phase == ResearchStore.Phase.NONE) return if (done > 0) Outcome.PARTIAL else Outcome.DONE
                    store.noteSync(clock(), T.r("로그인 실패", "Sign-in failed")); return if (done > 0) Outcome.PARTIAL else Outcome.OFFLINE_OR_LATER
                }
                val uid = store.load().uid ?: return Outcome.OFFLINE_OR_LATER
                when (val r = perform(op, uid, token)) {
                    Result.OK -> { store.opDone(op, clock()); done++ }
                    Result.REJECTED -> { store.opDone(op, clock(), rejected = true); done++ }
                    Result.AUTH -> {
                        store.update { it.copy(idToken = null, idTokenExpMs = 0L) }
                        // 한 번만 다시 받아 본다. 그래도 안 되면 다음에.
                        val again = token(store.load()) ?: run { store.noteSync(clock(), T.r("로그인 만료", "Sign-in expired")); return Outcome.OFFLINE_OR_LATER }
                        when (perform(op, uid, again)) {
                            Result.OK -> { store.opDone(op, clock()); done++ }
                            Result.REJECTED -> { store.opDone(op, clock(), rejected = true); done++ }
                            else -> { store.noteSync(clock(), T.r("서버 인증 오류", "Server authentication error")); return Outcome.OFFLINE_OR_LATER }
                        }
                    }
                    Result.LATER -> { store.noteSync(clock(), T.r("서버가 바빠요", "Server is busy")); return if (done > 0) Outcome.PARTIAL else Outcome.OFFLINE_OR_LATER }
                }
            }
        } catch (e: Exception) {
            store.noteSync(clock(), T.r("인터넷 연결 안 됨", "No internet connection"))
            return if (done > 0) Outcome.PARTIAL else Outcome.OFFLINE_OR_LATER
        }
        store.noteSync(clock(), store.load().lastError?.takeIf { ResearchStore.isConsentRejected(it) })
        Outcome.DONE
    }

    private enum class Result { OK, REJECTED, AUTH, LATER }

    private fun perform(op: ResearchStore.Op, uid: String, token: String): Result {
        val bearer = mapOf("Authorization" to "Bearer $token", "Content-Type" to "application/json")
        return when (op.method) {
            "create" -> {
                val path = op.path.replace(ResearchStore.UID, uid)
                val id = op.docId.replace(ResearchStore.UID, uid)
                val r = http.send("POST", "$docs/$path?documentId=${enc(id)}", bearer, Firestore.document(op.fields.orEmpty()))
                classify(r.code, alreadyOk = true)
            }
            "delete" -> {
                val path = op.path.replace(ResearchStore.UID, uid)
                val id = op.docId.replace(ResearchStore.UID, uid)
                val r = http.send("DELETE", "$docs/$path/${enc(id)}", bearer, null)
                if (r.code == 404) Result.OK else classify(r.code, alreadyOk = false)
            }
            "delete_account" -> {
                val r = http.send("POST", "https://identitytoolkit.googleapis.com/v1/accounts:delete?key=${cfg.apiKey}",
                    keyHeaders() + ("Content-Type" to "application/json"), MiniJson.write(mapOf("idToken" to token)))
                when {
                    r.code in 200..299 -> Result.OK
                    r.code == 400 && (r.body.contains("USER_NOT_FOUND") || r.body.contains("INVALID_ID_TOKEN")) -> Result.OK
                    else -> classify(r.code, alreadyOk = false)
                }
            }
            else -> Result.REJECTED
        }
    }

    private fun classify(code: Int, alreadyOk: Boolean): Result = when {
        code in 200..299 -> Result.OK
        code == 409 && alreadyOk -> Result.OK            // 이미 있음(앞서 보냈는데 응답을 못 받은 경우) → 보낸 것으로
        code == 401 -> Result.AUTH
        code == 403 || code == 400 -> Result.REJECTED    // 규칙 위반·형식 오류 → 다시 보내도 같음
        else -> Result.LATER                             // 429·5xx 등
    }

    /** 유효한 ID 토큰. 계정이 없으면 익명 가입, 만료가 가까우면 새로 받기. 실패하면 null. */
    private fun token(s: ResearchStore.State): String? {
        val now = clock()
        if (s.idToken != null && s.idTokenExpMs - now > 5 * 60_000L) return s.idToken
        if (s.refreshToken != null && s.uid != null) {
            val r = http.send("POST", "https://securetoken.googleapis.com/v1/token?key=${cfg.apiKey}",
                keyHeaders() + ("Content-Type" to "application/x-www-form-urlencoded"),
                "grant_type=refresh_token&refresh_token=${enc(s.refreshToken)}")
            if (r.code !in 200..299) {
                // 계정이 지워졌거나 토큰이 무효(400) — 참여 중이면 새 계정이 필요하지만, 데이터가 다른 번호로 흩어지지 않도록 사용자가 다시 참여하게 둔다.
                if (r.code == 400 && s.phase == ResearchStore.Phase.WITHDRAWING) {
                    store.update { it.copy(refreshToken = null) }
                    store.finishWithdrawWithoutAccount(now, T.r("익명 계정이 이미 없음", "anonymous account already gone"))
                }
                return null
            }
            val m = runCatching { MiniJson.obj(r.body) }.getOrNull() ?: return null
            val id = m["id_token"] as? String ?: return null
            val exp = (m["expires_in"] as? String)?.toLongOrNull() ?: 3600L
            store.setAuth(s.uid, m["refresh_token"] as? String ?: s.refreshToken, id, now + exp * 1000)
            return id
        }
        if (s.phase != ResearchStore.Phase.ACTIVE) return null
        val r = http.send("POST", "https://identitytoolkit.googleapis.com/v1/accounts:signUp?key=${cfg.apiKey}",
            keyHeaders() + ("Content-Type" to "application/json"), "{\"returnSecureToken\":true}")
        if (r.code !in 200..299) return null
        val m = runCatching { MiniJson.obj(r.body) }.getOrNull() ?: return null
        val uid = m["localId"] as? String ?: return null
        val id = m["idToken"] as? String ?: return null
        val refresh = m["refreshToken"] as? String ?: return null
        val exp = (m["expiresIn"] as? String)?.toLongOrNull() ?: 3600L
        store.setAuth(uid, refresh, id, now + exp * 1000)
        return id
    }

    private fun keyHeaders(): Map<String, String> =
        if (cfg.androidPackage.isEmpty()) emptyMap()
        else mapOf("X-Android-Package" to cfg.androidPackage, "X-Android-Cert" to cfg.androidCertSha1)

    private fun enc(s: String) = URLEncoder.encode(s, "UTF-8")

    companion object {
        private val RUN_LOCK = Any()
        /** Firebase 프로젝트(Spark 무료 요금제, 결제 수단 없음). docs/RESEARCH_SERVER.md */
        const val PROJECT_ID = "perceptive-bay-127207"
        /**
         * Firebase 웹 API 키 — **비밀이 아닌 공개값**이다(앱 안에 들어가 누구나 꺼낼 수 있음). 권한은 키가 아니라 보안 규칙이 정한다.
         * 그래도 남용을 줄이려고 Google Cloud 에서 ① 안드로이드 앱 제한(이 패키지 + 배포 서명 SHA-1) ② API 제한
         * (identitytoolkit·securetoken·firestore 3개만)을 걸었다.
         */
        const val API_KEY = "AIzaSyC4KMeYiNfdNjNRj5OFvLpdlbwvGR6ZL0c"
        val HOSTS = setOf("identitytoolkit.googleapis.com", "securetoken.googleapis.com", "firestore.googleapis.com")
    }
}

/** Firestore REST 문서 형식 { "fields": { 이름: { integerValue | doubleValue | booleanValue | stringValue } } } */
object Firestore {
    fun document(fields: Map<String, Any>): String = MiniJson.write(mapOf("fields" to fields.mapValues { (_, v) -> value(v) }))

    fun value(v: Any): Map<String, Any> = when (v) {
        is Boolean -> mapOf("booleanValue" to v)
        is Int -> mapOf("integerValue" to v.toString())
        is Long -> mapOf("integerValue" to v.toString())
        is Float -> mapOf("doubleValue" to v.toDouble())
        is Double -> mapOf("doubleValue" to v)
        else -> mapOf("stringValue" to v.toString())
    }
}
