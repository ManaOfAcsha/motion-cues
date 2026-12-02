package io.github.manaofacsha.ridedots.research

import io.github.manaofacsha.ridedots.research.ResearchSchema.Consent
import io.github.manaofacsha.ridedots.research.ResearchSchema.Profile
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/** 직렬화·스키마: 기기 기록 → 서버 문서 변환, 건강 정보 동의 분리, 서버 규칙 파일과 필드 목록 일치. */
class ResearchSchemaTest {
    private val full = Consent(ride = true, health = true, profile = true, overseas = true, age19 = true, korea = true, date = "2026-12-01")
    private val noHealth = full.copy(health = false)

    private fun row(vararg extra: Pair<String, String>) = mapOf(
        "session_id" to "ab12cd34", "start_local" to "2026-12-01T08:47:10+0900", "end_local" to "2026-12-01T09:20:00+0900",
        "duration_s" to "1970", "condition" to "cues_on", "assignment" to "random_block", "preset" to "default",
        "dot_size_dp" to "14", "dot_count" to "5", "opacity_pct" to "60", "sensitivity_pct" to "100", "auto_hide" to "0",
        "horizon" to "0", "settings_changed" to "1", "sensor_source" to "linear+gravity", "sensor_stalls" to "0",
        "mean_horiz_acc_ms2" to "0.312", "p95_horiz_acc_ms2" to "0.905", "moving_fraction" to "0.800",
        "visible_fraction" to "0.950", "screen_off_s" to "130", "end_reason" to "user", "dose_msdv" to "2.345",
        "msdv_lat" to "1.234", "msdv_lon" to "0.876", "lowfreq_energy" to "0.00412", "phone_pitch_med" to "41",
        "ride_type" to "car_back", "screen_use" to "game", "seat_dir" to "forward", "misc_max" to "6", "misc_end" to "2",
        "onset_s" to "754", "survey_delay_s" to "190", "survey_local" to "2026-12-01T09:23:10+0900",
    ) + extra

    @Test fun rideDocCoarsensTimeAndKeepsOnlySummaries() {
        val d = ResearchSchema.rideDoc(row(), full, 3, "0.7.0 debug")!!
        assertEquals("2026-W49", d["week"])          // 날짜 대신 ISO 주
        assertEquals(2L, d["weekday"])               // 2026-12-01 = 화요일
        assertEquals(1L, d["time_band"])             // 8시 → 출근 시간대
        assertEquals(30L, d["duration_min"])         // 1970초 → 32분 → 5분 단위 30
        assertEquals(2L, d["screen_off_min"])
        assertEquals(3L, d["survey_delay_min"])
        assertEquals(12L, d["onset_min"])
        assertEquals("0.7.0", d["app_ver"])          // 꼬리 글자 제거
        assertEquals(0.31, d["mean_acc"])
        assertEquals(1.23, d["msdv_lat"])
        assertEquals(0.0041, d["lowfreq_energy"])
        assertEquals(41L, d["phone_pitch_med"])
        assertEquals(true, d["settings_changed"])
        assertEquals(true, d["surveyed"])
        assertFalse("세션 id·정확한 시각·날짜는 보내지 않음", d.keys.any { it in setOf("session_id", "start_local", "end_local", "survey_local", "date", "start_hour") })
        assertTrue(ResearchSchema.rideProblems(d, healthConsent = true).isEmpty())
    }

    @Test fun healthFieldsOnlyWithSeparateConsent() {
        val d = ResearchSchema.rideDoc(row(), noHealth, 1, "0.7.0")!!
        assertTrue(d.keys.none { it in ResearchSchema.HEALTH_FIELDS })
        assertTrue(ResearchSchema.rideProblems(d, healthConsent = false).isEmpty())
        val withHealth = ResearchSchema.rideDoc(row(), full, 1, "0.7.0")!!
        assertEquals(listOf("건강 동의 없이 misc_max", "건강 동의 없이 misc_end", "건강 동의 없이 onset_min").toSet(),
            ResearchSchema.rideProblems(withHealth, healthConsent = false).toSet())
    }

    @Test fun badRowsAreNotSent() {
        assertNull(ResearchSchema.rideDoc(row("start_local" to "garbage"), full, 1, "0.7.0"))
        assertNull(ResearchSchema.rideDoc(row("condition" to "weird"), full, 1, "0.7.0"))
        assertNull(ResearchSchema.rideDoc(row("end_reason" to ""), full, 1, "0.7.0"))
        // 모르는 탈것 값·이상한 숫자는 그 필드만 빠진다
        val d = ResearchSchema.rideDoc(row("ride_type" to "plane", "mean_horiz_acc_ms2" to "NaN"), full, 1, "0.7.0")!!
        assertFalse("ride_type" in d); assertFalse("mean_acc" in d)
        assertFalse(d["surveyed"] == null)
    }

    @Test fun sensitivePresetIsHiddenWithoutHealthConsent() {
        assertEquals("custom", ResearchSchema.rideDoc(row("preset" to "sensitive"), noHealth, 1, "0.7.0")!!["preset"])
        assertEquals("sensitive", ResearchSchema.rideDoc(row("preset" to "sensitive"), full, 1, "0.7.0")!!["preset"])
    }

    @Test fun weekAndTimeBands() {
        assertEquals("2026-W53", ResearchSchema.isoWeek(java.time.LocalDate.parse("2026-12-31")))
        assertEquals("2027-W01", ResearchSchema.isoWeek(java.time.LocalDate.parse("2027-01-04")))
        assertEquals(listOf(0, 0, 1, 1, 2, 2, 3, 3, 4, 4), listOf(0, 5, 6, 9, 10, 15, 16, 19, 20, 23).map(ResearchSchema::timeBand))
    }

    @Test fun shortRideWithoutSurvey() {
        val d = ResearchSchema.rideDoc(row("misc_max" to "", "misc_end" to "", "ride_type" to "", "screen_use" to "", "seat_dir" to "",
            "end_reason" to "short", "duration_s" to "20", "onset_s" to ""), full, 1, "0.7.0")!!
        assertEquals(false, d["surveyed"]); assertEquals(0L, d["duration_min"]); assertFalse("misc_max" in d)
    }

    @Test fun profileRespectsConsents() {
        val p = Profile("30s", "f", "0123t0123", "nnnnnnnnn", "no")
        assertEquals(setOf("schema", "age_band", "sex", "mssq_child", "mssq_adult", "migraine"), ResearchSchema.profileDoc(p, full)!!.keys)
        assertEquals(setOf("schema", "age_band", "sex", "mssq_child", "mssq_adult"), ResearchSchema.profileDoc(p, noHealth)!!.keys)
        assertEquals(setOf("schema", "migraine"), ResearchSchema.profileDoc(p, full.copy(profile = false))!!.keys)
        assertNull(ResearchSchema.profileDoc(Profile(ageBand = "30s"), full.copy(profile = false)))
        assertNull("형식 틀린 MSSQ 는 버림", ResearchSchema.profileDoc(Profile(mssqChild = "99"), full)?.get("mssq_child"))
    }

    @Test fun participantDocHasConsentRecord() {
        val d = ResearchSchema.participantDoc(full, "0.7.0", 14)
        assertEquals(ResearchSchema.PARTICIPANT_FIELDS.toSet(), d.keys)
        assertEquals(ResearchSchema.CONSENT_VER, d["consent_ver"]); assertEquals("2026-12-01", d["consent_date"]); assertEquals(14L, d["android_major"])
    }

    @Test fun firestoreEncodingKeepsIntVsDouble() {
        val j = MiniJson.obj(Firestore.document(mapOf("a" to 3L, "b" to 1.0, "c" to true, "d" to "x")))
        @Suppress("UNCHECKED_CAST") val f = j["fields"] as Map<String, Map<String, Any?>>
        assertEquals("3", f["a"]!!["integerValue"]); assertEquals(1.0, f["b"]!!["doubleValue"])
        assertEquals(true, f["c"]!!["booleanValue"]); assertEquals("x", f["d"]!!["stringValue"])
    }

    /** 서버 규칙(server/firestore.rules)의 hasOnly 목록 = 앱 스키마 목록. 한쪽만 고치면 여기서 깨진다. */
    @Test fun rulesFileMatchesSchema() {
        val rules = listOf(File("../server/firestore.rules"), File("server/firestore.rules")).first { it.exists() }.readText()
        fun lists(fn: String): List<Set<String>> = Regex("$fn\\(\\[([^\\]]*)\\]\\)").findAll(rules).map { m ->
            Regex("'([^']+)'").findAll(m.groupValues[1]).map { it.groupValues[1] }.toSet()
        }.toList()
        val only = lists("hasOnly")
        assertTrue("탑승 필드", ResearchSchema.RIDE_FIELDS.toSet() in only)
        assertTrue("동의 필드", ResearchSchema.PARTICIPANT_FIELDS.toSet() in only)
        assertTrue("프로필 필드", ResearchSchema.PROFILE_FIELDS.toSet() in only)
        assertTrue("삭제 기록 필드", ResearchSchema.DELETION_FIELDS.toSet() in only)
        assertTrue("탑승 필수", ResearchSchema.RIDE_REQUIRED.toSet() in lists("hasAll"))
        assertTrue("건강 필드", ResearchSchema.HEALTH_FIELDS in lists("hasAny"))
        assertTrue("동의 버전", Regex("consent_ver in \\[[^]]*'${ResearchSchema.CONSENT_VER}'").containsMatchIn(rules))
        for (v in ResearchSchema.RIDE_TYPES + ResearchSchema.SCREEN_USES + ResearchSchema.SEAT_DIRS + ResearchSchema.PRESETS +
            ResearchSchema.AGE_BANDS + ResearchSchema.MIGRAINE) assertTrue("허용값 $v", rules.contains("'$v'"))
    }

    private fun consentAll() = (ConsentText.INTRO + ConsentText.WHERE + ConsentText.ITEMS.flatMap { i ->
        i.rows.flatMap { listOf(it.first, it.second, it.third) } + i.note + i.check + i.short.flatMap { listOf(it.first, it.second) } + i.tag + i.title + i.headline
    } + ConsentText.INTRO_SHORT.map { it.second } + ConsentText.WHERE_SHORT.map { it.second } + ConsentText.WITHDRAW_BODY).joinToString(" ")

    private fun <R> lang(l: String, f: () -> R): R {
        io.github.manaofacsha.ridedots.i18n.T.override = l
        try { return f() } finally { io.github.manaofacsha.ridedots.i18n.T.override = null }
    }

    @Test fun consentTextCoversLegalItems() = lang("ko") {
        val all = consentAll()
        for (w in listOf("민감정보", "국외", "미국", "Google LLC", "general_privacy_form", "서울", "그만두기", "동의하지 않을 수", "IRB",
            "앱을 지우면", "1년", "비공개", "118", "1833-6972", "증빙", "2031년 12월 31일")) assertTrue(w, all.contains(w))
        assertTrue(ConsentText.AGE_Q.contains("19"))
        assertNotNull(ConsentText.PRIVACY_URL.takeIf { it.startsWith("https://") })
    }

    /** 영어 동의문도 같은 필수 고지를 담는다(충실한 번역). */
    @Test fun consentTextCoversLegalItemsInEnglish() = lang("en") {
        val all = consentAll()
        for (w in listOf("sensitive data", "abroad", "United States", "Google LLC", "general_privacy_form", "Seoul", "Leave the study",
            "You may refuse", "IRB", "uninstall", "1 year", "private channel", "118", "1833-6972", "proof of deletion", "December 31, 2031"))
            assertTrue(w, all.contains(w))
        assertTrue(ConsentText.AGE_Q.contains("19"))
        assertFalse("한국어가 섞이면 안 됨", Regex("[가-힣]").containsMatchIn(all))
    }

    /** 표기 규칙: 보이는 문구에 가운뎃점, 줄표(em/en dash), 말줄임표를 쓰지 않는다. */
    @Test fun consentTextHasNoMiddleDotOrDash() {
        for (l in listOf("ko", "en")) lang(l) {
            val all = consentAll() + ResearchSchema.LABELS.values + ResearchSchema.VALUE_LABELS.values + ResearchSchema.TIME_BANDS +
                ConsentText.AGE_NO + ConsentText.KOREA_NO + ConsentText.KEEP_UNTIL
            for (bad in listOf("·", "—", "–", "…")) assertFalse("$l: '$bad'", all.contains(bad))
        }
    }

    /** 보낸 데이터 보기: 필드 이름은 언어에 따라, 서버 값(코드)은 그대로. */
    @Test fun describeIsLocalizedButDocUnchanged() {
        val d = ResearchSchema.rideDoc(row(), full, 1, "0.15.0")!!
        val ko = lang("ko") { ResearchSchema.describe(d) }
        val en = lang("en") { ResearchSchema.describe(d) }
        assertTrue(ko, ko.contains("시간대: 출근 시간(6~9시)"))
        assertTrue(en, en.contains("Time of day: Morning commute (6 to 9 h)"))
        assertEquals("cues_on", d["condition"])
        assertFalse(Regex("[가-힣]").containsMatchIn(en))
    }

    @Test fun jsonRoundTrip() {
        val v = mapOf("s" to "따옴표\"·역슬래시\\·줄\n", "i" to 12L, "d" to 0.5, "w" to 2.0, "b" to false, "n" to null, "l" to listOf(1L, "x"))
        assertEquals(v, MiniJson.parse(MiniJson.write(v)))
    }

    /** v0.8.0 설문 없는 지표: 2판 동의자에게만, 건강 관련(한 번 누르기·짐작한 불편)은 건강 동의가 있을 때만. */
    @Test fun v2FieldsNeedV2ConsentAndHealthGate() {
        val extra = row("quick_feel" to "2", "weak_score" to "0.35", "dot_style" to "depth", "remedy" to "early",
            "longest_use_s" to "605", "stopped_in_vehicle" to "1", "condition" to "cues_system")
        val v2 = ResearchSchema.rideDoc(extra, full, 1, "0.8.0")!!
        assertEquals("depth", v2["dot_style"]); assertEquals("early", v2["remedy"]); assertEquals(10L, v2["longest_use_min"]) // 605초 → 10분(5분 단위)
        assertEquals(true, v2["stopped_in_vehicle"]); assertEquals(2L, v2["quick_feel"]); assertEquals(0.35, v2["weak_score"])
        assertEquals("cues_system", v2["condition"])
        assertTrue(ResearchSchema.rideProblems(v2, true).isEmpty())
        val v2NoHealth = ResearchSchema.rideDoc(extra, noHealth, 1, "0.8.0")!!
        assertNull(v2NoHealth["quick_feel"]); assertNull(v2NoHealth["weak_score"]); assertEquals("depth", v2NoHealth["dot_style"])
        val v1 = ResearchSchema.rideDoc(extra, full.copy(version = "1"), 1, "0.8.0")!!
        assertTrue(v1.keys.none { it in ResearchSchema.V2_FIELDS })
        // 서버 규칙도 같은 문지기를 가진다
        val rules = File("../server/firestore.rules").let { if (it.exists()) it else File("server/firestore.rules") }.readText()
        assertTrue(rules.contains("participant(uid).consent_ver in ['2', '3']"))
        // v0.15.0 간편 참여(3판)도 건강 아닌 2판 항목은 보내고, 건강 항목은 건강 동의 없이는 빠진다
        val v3 = ResearchSchema.rideDoc(extra, noHealth.copy(version = ResearchSchema.CONSENT_VER_QUICK), 1, "0.15.0")!!
        assertEquals("depth", v3["dot_style"]); assertNull(v3["quick_feel"])
        ResearchSchema.V2_FIELDS.forEach { assertTrue(it, rules.contains("'$it'")) }
    }
}
