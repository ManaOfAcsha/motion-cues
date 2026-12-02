package io.github.manaofacsha.ridedots.research

import io.github.manaofacsha.ridedots.research.ResearchSchema.Consent
import io.github.manaofacsha.ridedots.research.ResearchStore.Phase
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.io.File
import java.io.IOException
import java.text.SimpleDateFormat
import java.util.Locale

/** 동의 상태기계·대기열·철회 + 서버 통신(가짜 서버)까지. */
class ResearchStoreTest {
    private lateinit var dir: File
    private lateinit var store: ResearchStore
    private val ok = Consent(ride = true, health = true, profile = true, overseas = true, age19 = true, korea = true)
    private val fmt = SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ssZ", Locale.US)
    private var now = fmt.parse("2026-12-01T08:00:00+0900")!!.time

    @Before fun setUp() {
        io.github.manaofacsha.ridedots.i18n.T.override = "ko" // 아래 안내 문구 검사는 한국어 기준
        dir = createTempDir("rstore")
        store = ResearchStore(File(dir, ResearchStore.FILE_NAME))
    }

    @org.junit.After fun tearDown() { io.github.manaofacsha.ridedots.i18n.T.override = null }

    @Test fun consentRejectedRecognizedInBothLanguages() {
        val ko = ResearchStore.consentRejectedMessage()
        io.github.manaofacsha.ridedots.i18n.T.override = "en"
        val en = ResearchStore.consentRejectedMessage()
        assertTrue(ResearchStore.isConsentRejected(ko)); assertTrue(ResearchStore.isConsentRejected(en))
        assertFalse(ResearchStore.isConsentRejected("No internet connection"))
        // 홈 카드는 첫 문장(마침표 앞)만 보여 준다
        assertEquals("You've left the study", ResearchStore.withdrawDoneMessage(2).substringBefore('.'))
    }

    private fun row(id: String, startMs: Long, durS: Long = 1800, vararg extra: Pair<String, String>) = mapOf(
        "session_id" to id, "start_local" to fmt.format(java.util.Date(startMs)), "end_local" to fmt.format(java.util.Date(startMs + durS * 1000)),
        "duration_s" to durS.toString(), "condition" to "cues_on", "assignment" to "manual", "preset" to "default",
        "end_reason" to "user", "misc_max" to "5", "misc_end" to "1", "ride_type" to "bus", "screen_use" to "video",
    ) + extra

    // ---------------- 상태기계 ----------------

    @Test fun joinNeedsAllRequired() {
        for (bad in listOf(ok.copy(age19 = false), ok.copy(korea = false), ok.copy(ride = false), ok.copy(overseas = false))) {
            assertFalse(store.join(bad, "0.7.0", 14, now))
            assertEquals(Phase.NONE, store.load().phase)
        }
        assertTrue("선택 동의는 없어도 됨", store.join(ok.copy(health = false, profile = false), "0.7.0", 14, now))
        assertEquals(Phase.ACTIVE, store.load().phase)
        assertFalse("이미 참여 중이면 다시 못 함", store.join(ok, "0.7.0", 14, now))
        val first = store.load().pending.single()
        assertEquals("consent", first.kind); assertEquals(false, first.fields!!["consent_health"])
    }

    @Test fun notJoinedCollectsNothing() {
        assertFalse(store.enqueueRide(row("a1", now), "0.7.0", now))
        assertTrue(store.load().pending.isEmpty())
    }

    @Test fun ridesBeforeJoiningAreNotSent() {
        store.join(ok, "0.7.0", 14, now)
        assertFalse(store.enqueueRide(row("old", now - 3_600_000), "0.7.0", now))
        assertTrue(store.enqueueRide(row("new", now + 60_000), "0.7.0", now + 3_000_000))
        assertFalse("같은 탑승 두 번", store.enqueueRide(row("new", now + 60_000), "0.7.0", now + 3_000_000))
        val r = store.load().pending.last()
        assertEquals("2026W49-00", r.docId); assertEquals(1L, r.fields!!["ride_seq"])
    }

    @Test fun sixtyRidesPerWeekCap() {
        store.join(ok, "0.7.0", 14, now)
        repeat(65) { i -> store.enqueueRide(row("r$i", now + i * 60_000L, 30), "0.7.0", now) }
        val rides = store.load().pending.filter { it.kind == "ride" }
        assertEquals(60, rides.size)
        assertEquals("2026W49-59", rides.last().docId)
    }

    @Test fun queueCapDropsOldestRides() {
        store.join(ok, "0.7.0", 14, now)
        val day = 86_400_000L
        for (d in 0 until 5) repeat(50) { i -> store.enqueueRide(row("d${d}r$i", now + d * 7 * day + i * 60_000L, 30), "0.7.0", now + d * 7 * day) }
        val s = store.load()
        assertEquals(ResearchStore.MAX_QUEUED_RIDES, s.pending.count { it.kind == "ride" })
        assertEquals("동의 기록은 남음", "consent", s.pending.first().kind)
        assertEquals(250L, s.rideSeq)
    }

    @Test fun persistsAcrossRestart() {
        store.join(ok, "0.7.0", 14, now)
        store.enqueueRide(row("x", now + 1000), "0.7.0", now)
        store.setProfile(ResearchSchema.Profile(ageBand = "30s", migraine = "no"), now)
        val again = ResearchStore(store.file).load()
        assertEquals(store.load(), again)
    }

    @Test fun withdrawWithoutServerAccountIsImmediate() {
        store.join(ok, "0.7.0", 14, now)
        store.enqueueRide(row("x", now + 1000), "0.7.0", now)
        assertFalse(store.withdraw(now))
        val s = store.load()
        assertEquals(Phase.NONE, s.phase); assertTrue(s.pending.isEmpty()); assertNull(s.consent)
        assertTrue(s.withdrawResult!!.contains("보낸 기록이 없어서"))
        assertFalse("그만둔 뒤엔 수집 안 함", store.enqueueRide(row("y", now + 2000), "0.7.0", now))
    }

    // ---------------- 통신(가짜 Firebase) ----------------

    /** 규칙을 흉내 내는 가짜 서버: 자기 uid 아래 만들기·지우기만, 같은 문서 다시 만들기는 409. */
    class FakeFirebase : ResearchSync.Transport {
        val docs = linkedMapOf<String, String>()
        val accounts = mutableSetOf<String>()
        var online = true
        var reject: ((String) -> Boolean) = { false }
        var calls = 0
        private var n = 0
        override fun send(method: String, url: String, headers: Map<String, String>, body: String?): ResearchSync.Response {
            calls++
            if (!online) throw IOException("offline")
            assertEquals("io.test", headers["X-Android-Package"] ?: headers["Authorization"]?.let { "io.test" })
            return when {
                url.contains("accounts:signUp") -> { n++; val uid = "uid$n"; accounts += uid
                    ResearchSync.Response(200, """{"localId":"$uid","idToken":"tok-$uid","refreshToken":"ref-$uid","expiresIn":"3600"}""") }
                url.contains("securetoken") -> { val uid = body!!.substringAfter("ref-")
                    if (uid in accounts) ResearchSync.Response(200, """{"id_token":"tok-$uid","refresh_token":"ref-$uid","expires_in":"3600","user_id":"$uid"}""")
                    else ResearchSync.Response(400, """{"error":{"message":"USER_NOT_FOUND"}}""") }
                url.contains("accounts:delete") -> { accounts -= MiniJson.obj(body!!)["idToken"].toString().removePrefix("tok-"); ResearchSync.Response(200, "{}") }
                else -> {
                    val uid = headers["Authorization"]!!.removePrefix("Bearer tok-")
                    val path = url.substringAfter("/documents/").substringBefore("?")
                    val full = if (method == "POST") path + "/" + url.substringAfter("documentId=") else path
                    val owner = full.split("/").let { if (it[0] == "participants" || it[0] == "deletions") it[1] else "" }
                    if (owner != uid || reject(full)) return ResearchSync.Response(403, "{}")
                    when (method) {
                        "POST" -> if (full in docs) ResearchSync.Response(409, "{}") else { docs[full] = body!!; ResearchSync.Response(200, "{}") }
                        "DELETE" -> { docs.remove(full); ResearchSync.Response(200, "{}") }
                        else -> ResearchSync.Response(405, "{}")
                    }
                }
            }
        }
    }

    private val fake = FakeFirebase()
    private fun sync(metered: Boolean = false) =
        ResearchSync(store, fake, ResearchSync.Config(project = "p", apiKey = "k", androidPackage = "io.test", androidCertSha1 = "AB"), { now }).run(metered)

    @Test fun uploadsConsentProfileRidesThenWithdrawDeletesEverything() {
        store.join(ok, "0.7.0", 14, now)
        store.setProfile(ResearchSchema.Profile(ageBand = "40s", mssqChild = "0123t0123", migraine = "yes"), now)
        store.enqueueRide(row("a", now + 1000), "0.7.0", now)
        store.enqueueRide(row("b", now + 9000_000), "0.7.0", now)
        assertEquals(ResearchSync.Outcome.DONE, sync())
        val uid = store.load().uid!!
        assertEquals(setOf("participants/$uid", "participants/$uid/profile/current",
            "participants/$uid/rides/2026W49-00", "participants/$uid/rides/2026W49-01"), fake.docs.keys)
        assertTrue(fake.docs["participants/$uid/rides/2026W49-00"]!!.contains("\"misc_max\":{\"integerValue\":\"5\"}"))
        assertEquals(4, store.load().sent.size); assertTrue(store.load().pending.isEmpty())

        // 프로필 고치기 → 지우고 새로 만들기
        store.setProfile(ResearchSchema.Profile(ageBand = "50s"), now)
        sync()
        assertTrue(fake.docs["participants/$uid/profile/current"]!!.contains("50s"))
        assertFalse(fake.docs["participants/$uid/profile/current"]!!.contains("migraine"))

        // 철회: 서버 문서 전부 + 계정 삭제, 삭제 기록 1건만 남음
        assertTrue(store.withdraw(now))
        assertEquals(Phase.WITHDRAWING, store.load().phase)
        assertFalse("철회 중 수집 안 함", store.enqueueRide(row("c", now + 99_000_000), "0.7.0", now))
        assertEquals(ResearchSync.Outcome.DONE, sync())
        assertEquals(setOf("deletions/$uid"), fake.docs.keys)
        assertFalse(uid in fake.accounts)
        val s = store.load()
        assertEquals(Phase.NONE, s.phase); assertNull(s.uid); assertNull(s.refreshToken); assertTrue(s.sent.isEmpty())
        assertTrue(s.withdrawResult!!.contains("탑승 2건"))
    }

    @Test fun offlineKeepsQueueAndRetriesLater() {
        store.join(ok, "0.7.0", 14, now)
        store.enqueueRide(row("a", now + 1000), "0.7.0", now)
        fake.online = false
        assertEquals(ResearchSync.Outcome.OFFLINE_OR_LATER, sync())
        assertEquals(2, store.load().pending.size)
        assertEquals("인터넷 연결 안 됨", store.load().lastError)
        fake.online = true
        assertEquals(ResearchSync.Outcome.DONE, sync())
        assertTrue(store.load().pending.isEmpty()); assertNull(store.load().lastError)
    }

    @Test fun wifiOnlyWaitsButWithdrawGoesAnyway() {
        store.join(ok, "0.7.0", 14, now)
        store.setWifiOnly(true)
        store.enqueueRide(row("a", now + 1000), "0.7.0", now)
        assertEquals(ResearchSync.Outcome.WAIT_WIFI, sync(metered = true))
        assertEquals(0, fake.calls)
        assertEquals(ResearchSync.Outcome.DONE, sync(metered = false))
        store.withdraw(now)
        assertEquals("철회 삭제는 데이터 요금제에서도 바로", ResearchSync.Outcome.DONE, sync(metered = true))
        assertEquals(Phase.NONE, store.load().phase)
        assertTrue(store.load().wifiOnly)
    }

    @Test fun serverRejectionIsDroppedNotRetriedForever() {
        store.join(ok, "0.7.0", 14, now)
        store.enqueueRide(row("a", now + 1000), "0.7.0", now)
        store.enqueueRide(row("b", now + 9_000_000), "0.7.0", now)
        fake.reject = { it.endsWith("W49-00") }
        assertEquals(ResearchSync.Outcome.DONE, sync())
        val s = store.load()
        assertEquals(1, s.rejected); assertTrue(s.pending.isEmpty())
        assertEquals(listOf("consent", "ride"), s.sent.map { it.kind })
    }

    @Test fun alreadyExistsCountsAsSent() {
        store.join(ok, "0.7.0", 14, now)
        sync()
        val uid = store.load().uid!!
        store.enqueueRide(row("a", now + 1000), "0.7.0", now)
        fake.docs["participants/$uid/rides/2026W49-00"] = "{}" // 앞서 보냈지만 응답을 못 받은 경우
        assertEquals(ResearchSync.Outcome.DONE, sync())
        assertEquals(0, store.load().rejected)
        assertEquals(2, store.load().sent.size)
    }

    @Test fun expiredTokenIsRefreshed() {
        store.join(ok, "0.7.0", 14, now)
        sync()
        val calls0 = fake.calls
        now += 2 * 3_600_000L // 토큰 만료
        store.enqueueRide(row("a", now + 1000), "0.7.0", now)
        sync()
        assertEquals("새로 받기 1 + 문서 1", calls0 + 2, fake.calls)
        assertTrue(store.load().pending.isEmpty())
    }

    @Test fun withdrawWhenAccountAlreadyGoneFinishesWithNotice() {
        store.join(ok, "0.7.0", 14, now)
        sync()
        val uid = store.load().uid!!
        fake.accounts -= uid
        now += 2 * 3_600_000L
        store.withdraw(now)
        sync(); sync()
        val s = store.load()
        assertEquals(Phase.NONE, s.phase)
        assertTrue(s.withdrawResult!!.contains(uid.take(8)))
    }

    @Test fun withdrawDuringFirstSignUpCleansUp() {
        store.join(ok, "0.7.0", 14, now)
        // 익명 가입 응답이 오기 전에 그만두기 → 그 뒤 가입이 끝나면 계정·동의 문서를 지우는 작업으로 바뀐다
        store.withdraw(now)
        assertEquals(Phase.NONE, store.load().phase)
        store.setAuth("uidX", "ref-uidX", "tok-uidX", now + 3_600_000)
        val s = store.load()
        assertEquals(Phase.WITHDRAWING, s.phase)
        assertEquals(listOf("delete", "delete_account"), s.pending.map { it.method })
    }

    @Test fun deletionRecordComesFirstWhileConsentStillExists() {
        store.join(ok, "0.7.0", 14, now)
        store.enqueueRide(row("a", now + 1000), "0.7.0", now)
        sync()
        store.withdraw(now)
        assertEquals(listOf("deletion/create", "ride/delete", "consent/delete", "account/delete_account"),
            store.load().pending.map { "${it.kind}/${it.method}" })
    }

    @Test fun consentRejectedTellsTheUser() {
        store.join(ok, "0.7.0", 14, now)
        fake.reject = { it.startsWith("participants/") && it.count { c -> c == '/' } == 1 }
        sync()
        assertTrue(store.load().lastError!!.contains("참여 기록"))
    }

    @Test fun lateCreateDuringWithdrawIsAlsoDeleted() {
        store.join(ok, "0.7.0", 14, now)
        store.enqueueRide(row("a", now + 1000), "0.7.0", now)
        sync()
        store.enqueueRide(row("b", now + 9_000_000), "0.7.0", now)
        val inFlight = store.load().pending.single()
        store.withdraw(now)                       // 사용자가 그만두기를 누른 순간
        store.opDone(inFlight, now)               // 그 전에 보내던 탑승이 뒤늦게 성공
        assertEquals("delete", store.load().pending.first().method)
        assertEquals(inFlight.docId, store.load().pending.first().docId)
    }
}
