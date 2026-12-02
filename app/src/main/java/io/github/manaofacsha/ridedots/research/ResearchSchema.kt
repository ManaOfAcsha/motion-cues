package io.github.manaofacsha.ridedots.research

import io.github.manaofacsha.ridedots.i18n.T
import java.time.LocalDate
import java.util.Locale
import kotlin.math.roundToLong

/**
 * 연구 서버로 보내는 문서의 모양(스키마). 서버 규칙 server/firestore.rules 와 **같은 목록**이어야 한다
 * (ResearchSchemaTest 가 규칙 파일의 hasOnly 목록과 비교한다).
 *
 * 원칙(docs/DATA_PLAN.md 1단계): 요약 숫자·선택형 답만. 자유 텍스트·위치·기기 모델·기기 ID·광고 ID·정확한 시각은 없다.
 * 재식별을 줄이려고(레드팀 M1) 날짜 대신 ISO 주 + 요일, 시각 대신 시간대 5구간, 탑승 시간은 5분 단위로만 보낸다.
 */
object ResearchSchema {
    /** 동의 문구 버전. 문구(ConsentText)를 바꾸면 올리고 서버 규칙의 consent_ver 허용 목록에도 추가한다. */
    /** v0.8.0: "2" = 설문 없는 지표(점 모양·완화법·화면 연속 사용·타는 중 끔, 건강: 한 번 누르기·짐작한 불편) 추가 */
    const val CONSENT_VER = "2"
    /** v0.15.0 간편 참여(시작 안내 단계·확인 창 한 번). 보여 준 문구가 전문 동의서(2판)와 달라 따로 기록한다. 서버 규칙에도 있음. */
    const val CONSENT_VER_QUICK = "3"
    val CONSENT_VERS = setOf("1", "2", "3")
    /** 동의 문구 2판부터 보내는 필드(1판 동의자에게는 보내지 않는다) */
    val V2_FIELDS = setOf("dot_style", "remedy", "longest_use_min", "stopped_in_vehicle", "quick_feel", "weak_score")
    const val SCHEMA = 1L

    /** cues_system = v0.8.0 '점은 시스템 것 쓰고 예보만'(우리 점 없음) */
    val CONDITIONS = setOf("cues_on", "cues_off", "cues_failed", "cues_system")
    val DOT_STYLES = setOf("uniform", "depth")
    val REMEDIES = setOf("uniform", "depth", "horizon", "early", "gain_low", "gain_high")
    val ASSIGNMENTS = setOf("random_block", "manual")
    val PRESETS = setOf("default", "video", "reading", "citybus", "highway", "sensitive", "trainboat", "custom")
    val END_REASONS = setOf("user", "interrupted", "overlay_lost", "system", "short")
    val SENSOR_SOURCES = setOf("linear+gravity", "accel_fallback")
    val RIDE_TYPES = setOf("car_front", "car_back", "bus", "train_subway", "boat", "other")
    val SCREEN_USES = setOf("reading", "video", "game", "mixed", "little")
    val SEAT_DIRS = setOf("forward", "backward", "sideways", "standing")
    val AGE_BANDS = listOf("19-29", "30s", "40s", "50s", "60s", "70+", "na")
    val SEXES = listOf("f", "m", "na")
    val MIGRAINE = listOf("yes", "no", "na")

    val PARTICIPANT_FIELDS = listOf(
        "schema", "consent_ver", "consent_date", "consent_ride", "consent_health",
        "consent_profile", "consent_overseas", "age19", "korea", "app_ver", "android_major",
    )
    val PROFILE_FIELDS = listOf("schema", "age_band", "sex", "mssq_child", "mssq_adult", "migraine")
    val RIDE_REQUIRED = listOf(
        "schema", "app_ver", "ride_seq", "week", "weekday", "time_band", "duration_min",
        "condition", "assignment", "preset", "end_reason", "surveyed",
    )
    val RIDE_FIELDS = listOf(
        "schema", "app_ver", "ride_seq", "week", "weekday", "time_band", "duration_min",
        "condition", "assignment", "preset", "dot_size_dp", "dot_count", "opacity_pct", "sensitivity_pct",
        "auto_hide", "horizon", "settings_changed", "sensor_source", "sensor_stalls", "end_reason",
        "mean_acc", "p95_acc", "moving_fraction", "visible_fraction", "screen_off_min",
        "msdv_lat", "msdv_lon", "lowfreq_energy", "phone_pitch_med", "dose_msdv",
        "surveyed", "ride_type", "screen_use", "seat_dir", "survey_delay_min",
        "misc_max", "misc_end", "onset_min",
        // v0.8.0 설문 없이 쓰는 지표(DATA_PLAN 'v0.8.0 수동 지표')
        "dot_style", "remedy", "longest_use_min", "stopped_in_vehicle", "quick_feel", "weak_score",
    )
    /**
     * 건강 관련(민감정보) — 건강 정보 별도 동의가 있을 때만 보낸다.
     * v0.8.0: 이모지(얼마나 불편했나)와 수동 신호로 짐작한 불편 정도도 건강 상태를 짐작하게 하므로 여기에 넣는다.
     */
    val HEALTH_FIELDS = setOf("misc_max", "misc_end", "onset_min", "quick_feel", "weak_score")
    val DELETION_FIELDS = listOf("schema", "date", "deleted")

    /** 동의 기록. [atMs] 는 기기 안에만 정확히 두고, 서버에는 날짜만 보낸다. */
    data class Consent(
        val ride: Boolean,
        val health: Boolean,
        val profile: Boolean,
        val overseas: Boolean,
        /** 만 19세 이상(레드팀 H5: 생명윤리법상 미성년자 연구는 법정대리인 동의가 필요해 성인만 받는다) */
        val age19: Boolean,
        val korea: Boolean,
        val version: String = CONSENT_VER,
        val atMs: Long = 0L,
        /** 동의한 날(기기 시간대 기준 YYYY-MM-DD) */
        val date: String = "",
    ) {
        /** 참여에 꼭 필요한 것: 탑승 요약 동의 + 국외 보관(익명 계정) 동의 + 만 19세 이상 + 한국 거주 */
        val canJoin: Boolean get() = ride && overseas && age19 && korea
    }

    data class Profile(
        val ageBand: String? = null,
        val sex: String? = null,
        /** MSSQ-short 9칸: 0~3 = 멀미 빈도, t = 타 본 적 없음, n = 답하지 않음 */
        val mssqChild: String? = null,
        val mssqAdult: String? = null,
        val migraine: String? = null,
    ) {
        val isEmpty: Boolean get() = listOf(ageBand, sex, mssqChild, mssqAdult, migraine).all { it == null }
    }

    val MSSQ_RE = Regex("^[0-3tn]{9}$")
    private val APP_VER_RE = Regex("^[0-9]+\\.[0-9]+\\.[0-9]+$")
    private val WEEK_RE = Regex("^20[2-9][0-9]-W(0[1-9]|[1-4][0-9]|5[0-3])$")
    private val DATE_RE = Regex("^20[2-9][0-9]-(0[1-9]|1[0-2])-(0[1-9]|[12][0-9]|3[01])$")

    fun participantDoc(c: Consent, appVer: String, androidMajor: Int): Map<String, Any> = linkedMapOf(
        "schema" to SCHEMA,
        "consent_ver" to c.version,
        "consent_date" to c.date,
        "consent_ride" to c.ride,
        "consent_health" to c.health,
        "consent_profile" to c.profile,
        "consent_overseas" to c.overseas,
        "age19" to c.age19,
        "korea" to c.korea,
        "app_ver" to cleanVer(appVer),
        "android_major" to androidMajor.coerceIn(8, 60).toLong(),
    )

    /** 동의 범위 밖 항목은 빼고 만든다. 보낼 것이 없으면 null. */
    fun profileDoc(p: Profile, c: Consent): Map<String, Any>? {
        val m = linkedMapOf<String, Any>("schema" to SCHEMA)
        if (c.profile) {
            p.ageBand?.takeIf { it in AGE_BANDS }?.let { m["age_band"] = it }
            p.sex?.takeIf { it in SEXES }?.let { m["sex"] = it }
            p.mssqChild?.takeIf { MSSQ_RE.matches(it) }?.let { m["mssq_child"] = it }
            p.mssqAdult?.takeIf { MSSQ_RE.matches(it) }?.let { m["mssq_adult"] = it }
        }
        if (c.health) p.migraine?.takeIf { it in MIGRAINE }?.let { m["migraine"] = it }
        return if (m.size > 1) m else null
    }

    /**
     * 기기 안 연구 기록(SessionLog CSV 한 줄) → 탑승 문서. 시작 시각은 기록된 지역 시간 그대로(날짜 + 시만).
     * 형식이 깨졌거나 필수 값이 없으면 null(보내지 않음).
     */
    fun rideDoc(row: Map<String, String>, c: Consent, rideSeq: Long, appVer: String): Map<String, Any>? {
        val start = row["start_local"].orEmpty()
        if (start.length < 13) return null
        val date = start.substring(0, 10)
        if (!DATE_RE.matches(date)) return null
        val hour = start.substring(11, 13).toIntOrNull()?.takeIf { it in 0..23 } ?: return null
        val day = runCatching { LocalDate.parse(date) }.getOrNull() ?: return null
        val durS = row["duration_s"]?.toLongOrNull()?.coerceAtLeast(0) ?: return null
        val condition = row["condition"]?.takeIf { it in CONDITIONS } ?: return null
        val assignment = row["assignment"]?.takeIf { it in ASSIGNMENTS } ?: return null
        // '멀미 심함' 설정을 쓴다는 것 자체가 건강 상태를 짐작하게 하므로 건강 동의가 없으면 '직접 설정'으로 뭉갠다(레드팀 L2).
        val preset = row["preset"]?.takeIf { it in PRESETS && (c.health || it != "sensitive") } ?: "custom"
        val endReason = row["end_reason"]?.takeIf { it in END_REASONS } ?: return null
        val surveyed = !row["misc_max"].isNullOrBlank() || !row["ride_type"].isNullOrBlank()

        val m = linkedMapOf<String, Any>(
            "schema" to SCHEMA,
            "app_ver" to cleanVer(appVer),
            "ride_seq" to rideSeq.coerceIn(1, 100_000),
            "week" to isoWeek(day),
            "weekday" to day.dayOfWeek.value.toLong(),
            "time_band" to timeBand(hour).toLong(),
            "duration_min" to ((durS / 60).coerceAtMost(1440) / 5 * 5),
            "condition" to condition,
            "assignment" to assignment,
            "preset" to preset,
            "end_reason" to endReason,
            "surveyed" to surveyed,
        )
        fun int(k: String, src: String, lo: Long, hi: Long, div: Long = 1) {
            row[src]?.toDoubleOrNull()?.takeIf { it.isFinite() }?.let { m[k] = (it / div).toLong().coerceIn(lo, hi) }
        }
        fun num(k: String, src: String, hi: Double, places: Int) {
            row[src]?.toDoubleOrNull()?.takeIf { it.isFinite() && it >= 0 }?.let { m[k] = round(it.coerceAtMost(hi), places) }
        }
        fun bool(k: String, src: String) { row[src]?.takeIf { it == "0" || it == "1" }?.let { m[k] = it == "1" } }
        int("dot_size_dp", "dot_size_dp", 0, 200)
        int("dot_count", "dot_count", 0, 50)
        int("opacity_pct", "opacity_pct", 0, 100)
        int("sensitivity_pct", "sensitivity_pct", 0, 1000)
        bool("auto_hide", "auto_hide")
        bool("horizon", "horizon")
        bool("settings_changed", "settings_changed")
        row["sensor_source"]?.takeIf { it in SENSOR_SOURCES }?.let { m["sensor_source"] = it }
        int("sensor_stalls", "sensor_stalls", 0, 10_000)
        num("mean_acc", "mean_horiz_acc_ms2", 100.0, 2)
        num("p95_acc", "p95_horiz_acc_ms2", 100.0, 2)
        num("moving_fraction", "moving_fraction", 1.0, 2)
        num("visible_fraction", "visible_fraction", 1.0, 2)
        int("screen_off_min", "screen_off_s", 0, 1440, div = 60)
        num("msdv_lat", "msdv_lat", 1000.0, 2)
        num("msdv_lon", "msdv_lon", 1000.0, 2)
        num("lowfreq_energy", "lowfreq_energy", 1000.0, 4)
        int("phone_pitch_med", "phone_pitch_med", 0, 180)
        num("dose_msdv", "dose_msdv", 1000.0, 2)
        row["ride_type"]?.takeIf { it in RIDE_TYPES }?.let { m["ride_type"] = it }
        row["screen_use"]?.takeIf { it in SCREEN_USES }?.let { m["screen_use"] = it }
        row["seat_dir"]?.takeIf { it in SEAT_DIRS }?.let { m["seat_dir"] = it }
        int("survey_delay_min", "survey_delay_s", 0, 10_080, div = 60)
        val v2 = c.version == "2" || c.version == ResearchSchema.CONSENT_VER_QUICK // v0.15.0 간편(3판)도 건강 아닌 2판 항목은 보냄
        if (v2) row["dot_style"]?.takeIf { it in DOT_STYLES }?.let { m["dot_style"] = it }
        if (v2) {
            row["remedy"]?.takeIf { it in REMEDIES }?.let { m["remedy"] = it }
            // 재식별 줄이기(레드팀): 탑승 시간처럼 5분 단위, 탑승 시간을 넘지 않게
            row["longest_use_s"]?.toLongOrNull()?.let { m["longest_use_min"] = ((it / 60) / 5 * 5).coerceIn(0, m["duration_min"] as Long) }
            bool("stopped_in_vehicle", "stopped_in_vehicle")
        }
        if (c.health) {
            int("misc_max", "misc_max", 0, 10)
            int("misc_end", "misc_end", 0, 10)
            int("onset_min", "onset_s", 0, 1440, div = 60)
            if (v2) {
                int("quick_feel", "quick_feel", 0, 2)
                num("weak_score", "weak_score", 0.7, 2)
            }
        }
        return m
    }

    /** 서버 규칙과 같은 검사(보내기 전 마지막 확인·테스트용). 문제 목록, 비면 통과. */
    fun rideProblems(d: Map<String, Any>, healthConsent: Boolean): List<String> {
        val p = mutableListOf<String>()
        (d.keys - RIDE_FIELDS.toSet()).forEach { p += "모르는 필드 $it" }
        (RIDE_REQUIRED - d.keys).forEach { p += "필수 없음 $it" }
        if (!healthConsent) (d.keys intersect HEALTH_FIELDS).forEach { p += "건강 동의 없이 $it" }
        d.values.forEach { if (it is String && it.length > 32) p += "글자 너무 김" }
        (d["week"] as? String)?.let { if (!WEEK_RE.matches(it)) p += "주 형식" }
        (d["duration_min"] as? Long)?.let { if (it % 5 != 0L) p += "5분 단위 아님" }
        (d["longest_use_min"] as? Long)?.let { if (it % 5 != 0L) p += "5분 단위 아님(화면)" }
        (d["app_ver"] as? String)?.let { if (!APP_VER_RE.matches(it)) p += "버전 형식" }
        return p
    }

    /** ISO 8601 주 'YYYY-Www' (예: 2026-12-01 → 2026-W49) */
    fun isoWeek(d: LocalDate): String =
        "%d-W%02d".format(Locale.US, d.get(java.time.temporal.IsoFields.WEEK_BASED_YEAR), d.get(java.time.temporal.IsoFields.WEEK_OF_WEEK_BASED_YEAR))

    /** 시간대 5구간: 0 새벽(0~5시) · 1 출근(6~9) · 2 낮(10~15) · 3 퇴근(16~19) · 4 밤(20~23) */
    fun timeBand(hour: Int): Int = when (hour) { in 0..5 -> 0; in 6..9 -> 1; in 10..15 -> 2; in 16..19 -> 3; else -> 4 }
    val TIME_BANDS: List<String> get() = listOf(
        T.r("새벽(0~5시)", "Early morning (0 to 5 h)"), T.r("출근 시간(6~9시)", "Morning commute (6 to 9 h)"),
        T.r("낮(10~15시)", "Daytime (10 to 15 h)"), T.r("퇴근 시간(16~19시)", "Evening commute (16 to 19 h)"), T.r("밤(20~23시)", "Night (20 to 23 h)"))

    fun cleanVer(v: String): String = Regex("^[0-9]+\\.[0-9]+\\.[0-9]+").find(v)?.value ?: "0.0.0"

    private fun round(v: Double, places: Int): Double {
        val f = Math.pow(10.0, places.toDouble())
        return (v * f).roundToLong() / f
    }

    /** 사람이 읽는 이름('보낸 데이터 보기'). 키(서버 필드 이름)는 그대로, 보이는 이름만 언어에 따라 바뀐다. */
    val LABELS: Map<String, String> get() = mapOf(
        "ride_seq" to T.r("참여 후 몇 번째 탑승", "Ride number since joining"), "week" to T.r("주(연도-주차)", "Week (year-week)"),
        "weekday" to T.r("요일(1=월)", "Weekday (1 = Mon)"), "time_band" to T.r("시간대", "Time of day"),
        "duration_min" to T.r("탑승 시간(5분 단위)", "Ride length (5-minute steps)"), "condition" to T.r("점 조건", "Dot condition"),
        "assignment" to T.r("조건 정한 방법", "How the condition was set"), "preset" to T.r("상황 설정", "Situation preset"),
        "dot_size_dp" to T.r("점 크기", "Dot size"), "dot_count" to T.r("점 개수", "Dot count"),
        "opacity_pct" to T.r("진하기(%)", "Opacity (%)"), "sensitivity_pct" to T.r("민감도(%)", "Sensitivity (%)"),
        "auto_hide" to T.r("움직일 때만 보이기", "Show only when moving"), "horizon" to T.r("수평선", "Horizon line"),
        "settings_changed" to T.r("도중에 설정 바꿈", "Settings changed during ride"),
        "sensor_source" to T.r("센서 종류", "Sensor type"), "sensor_stalls" to T.r("센서 멈춤 횟수", "Sensor stalls"),
        "end_reason" to T.r("끝난 이유", "Why it ended"),
        "mean_acc" to T.r("평균 흔들림(m/s²)", "Average shaking (m/s²)"), "p95_acc" to T.r("큰 흔들림(m/s²)", "Strong shaking (m/s²)"),
        "moving_fraction" to T.r("움직인 비율", "Share of time moving"),
        "visible_fraction" to T.r("점 보인 비율", "Share of time dots were visible"), "screen_off_min" to T.r("화면 꺼진 시간(분)", "Screen-off time (min)"),
        "msdv_lat" to T.r("좌우 느린 흔들림 양", "Side-to-side slow sway"), "msdv_lon" to T.r("앞뒤 느린 흔들림 양", "Front-to-back slow sway"),
        "lowfreq_energy" to T.r("아주 느린 흔들림", "Very slow sway"),
        "phone_pitch_med" to T.r("폰 기울기(도)", "Phone tilt (degrees)"), "dose_msdv" to T.r("흔들림 노출량", "Motion exposure"),
        "surveyed" to T.r("설문 답함", "Answered survey"),
        "ride_type" to T.r("탈것", "Vehicle"), "screen_use" to T.r("화면으로 한 일", "Screen activity"),
        "seat_dir" to T.r("앉은 방향", "Seat direction"), "survey_delay_min" to T.r("설문까지 걸린 시간(분)", "Time until survey (min)"),
        "dot_style" to T.r("점 모양", "Dot style"), "remedy" to T.r("완화법", "Relief method"),
        "longest_use_min" to T.r("화면을 가장 오래 이어 본 시간(분)", "Longest continuous screen use (min)"),
        "stopped_in_vehicle" to T.r("타는 중에 직접 끔", "Turned off during ride"),
        "quick_feel" to T.r("탑승 끝 한 번 누르기(0 괜찮음, 1 조금, 2 불편)", "One-tap rating at ride end (0 fine, 1 a little, 2 uncomfortable)"),
        "weak_score" to T.r("수동 신호로 짐작한 불편(0~0.7)", "Discomfort estimated from passive signals (0 to 0.7)"),
        "misc_max" to T.r("가장 심했던 멀미(0~10)", "Worst motion sickness (0 to 10)"),
        "misc_end" to T.r("설문 때 멀미(0~10)", "Motion sickness at survey time (0 to 10)"),
        "onset_min" to T.r("'속 불편해요' 누른 때(분)", "When \"I feel sick\" was tapped (min)"),
        "consent_ver" to T.r("동의 문구 버전", "Consent text version"), "consent_date" to T.r("동의한 날", "Consent date"),
        "consent_ride" to T.r("탑승 요약 동의", "Ride summary consent"),
        "consent_health" to T.r("건강 정보 동의", "Health data consent"), "consent_profile" to T.r("내 정보 동의", "About-you consent"),
        "consent_overseas" to T.r("익명 계정 국외 보관 동의", "Consent to store anonymous account abroad"),
        "age19" to T.r("만 19세 이상", "19 or older"), "korea" to T.r("한국 거주", "Lives in South Korea"),
        "app_ver" to T.r("앱 버전", "App version"), "android_major" to T.r("안드로이드 버전", "Android version"),
        "age_band" to T.r("나이대", "Age group"), "sex" to T.r("성별", "Sex"),
        "mssq_child" to T.r("평소 멀미(12살 이전)", "Usual motion sickness (before age 12)"),
        "mssq_adult" to T.r("평소 멀미(최근 10년)", "Usual motion sickness (last 10 years)"),
        "migraine" to T.r("편두통, 어지럼 진단", "Migraine or dizziness diagnosis"), "date" to T.r("날짜", "Date"),
        "deleted" to T.r("지운 문서 수", "Documents deleted"), "schema" to T.r("형식 번호", "Format version"),
    )

    /** 값 코드 → 사람이 읽는 말(서버에는 코드 그대로 감) */
    val VALUE_LABELS: Map<String, String> get() = mapOf(
        "cues_on" to T.r("점 보임", "Dots shown"), "cues_off" to T.r("점 숨김(비교용)", "Dots hidden (for comparison)"),
        "cues_failed" to T.r("점을 못 띄움", "Dots failed to show"), "cues_system" to T.r("예보만(점은 시스템 기능)", "Forecast only (system dots)"),
        "uniform" to T.r("균일한 점", "Uniform dots"), "depth" to T.r("깊이 점", "Depth dots"), "early" to T.r("이른 미리 알림", "Early alert"),
        "random_block" to T.r("앱이 무작위로", "Randomly by the app"), "manual" to T.r("직접", "Manually"),
        "default" to T.r("기본", "Default"), "video" to T.r("영상, 게임", "Video, games"), "reading" to T.r("글 읽기", "Reading"),
        "citybus" to T.r("시내버스", "City bus"), "highway" to T.r("고속도로", "Highway"),
        "sensitive" to T.r("멀미 심함", "Strong motion sickness"), "trainboat" to T.r("기차, 배", "Train, boat"), "custom" to T.r("직접 설정", "Custom"),
        "user" to T.r("직접 끔", "Turned off by you"), "interrupted" to T.r("앱이 강제 종료됨", "App was force-closed"),
        "overlay_lost" to T.r("권한이 꺼짐", "Permission turned off"), "system" to T.r("시스템이 끝냄", "Ended by the system"),
        "short" to T.r("30초 미만", "Under 30 seconds"),
        "linear+gravity" to T.r("표준 센서", "Standard sensor"), "accel_fallback" to T.r("간이 센서", "Basic sensor"),
        "car_front" to T.r("승용차 앞자리", "Car, front seat"), "car_back" to T.r("승용차 뒷자리", "Car, back seat"), "bus" to T.r("버스", "Bus"),
        "train_subway" to T.r("기차, 지하철", "Train, subway"), "boat" to T.r("배", "Boat"), "other" to T.r("기타", "Other"),
        "little" to T.r("거의 안 봄", "Barely used"), "game" to T.r("게임", "Games"), "mixed" to T.r("섞어서", "Mixed"),
        "forward" to T.r("앞(가는 방향)", "Forward (direction of travel)"), "backward" to T.r("뒤", "Backward"),
        "sideways" to T.r("옆", "Sideways"), "standing" to T.r("서 있음", "Standing"),
        "f" to T.r("여성", "Female"), "m" to T.r("남성", "Male"), "na" to T.r("답하지 않음", "Prefer not to say"),
        "yes" to T.r("예", "Yes"), "no" to T.r("아니요", "No"),
    )

    fun describe(d: Map<String, Any?>): String {
        val labels = LABELS
        val values = VALUE_LABELS
        val bands = TIME_BANDS
        return d.entries.filter { it.key != "schema" }.joinToString("\n") { (k, v) ->
            val value = when {
                k == "time_band" && v is Long -> bands.getOrElse(v.toInt()) { v.toString() }
                v is Boolean -> if (v) T.r("예", "Yes") else T.r("아니요", "No")
                v is Double -> "%.4f".format(Locale.US, v).trimEnd('0').trimEnd('.')
                k == "screen_use" && v == "video" -> T.r("영상", "Video")
                k == "screen_use" && v == "reading" -> T.r("글 읽기", "Reading")
                v is String && k != "app_ver" && k != "consent_ver" -> values[v] ?: v
                else -> v.toString()
            }
            "${labels[k] ?: k}: $value"
        }
    }
}
