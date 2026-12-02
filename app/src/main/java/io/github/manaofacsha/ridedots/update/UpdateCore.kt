package io.github.manaofacsha.ridedots.update

import java.io.File
import java.io.InputStream
import java.security.MessageDigest

/**
 * 자동 업데이트의 '안드로이드와 무관한' 부분. JVM 단위 테스트로 검증한다.
 *
 * latest.json 형식 (scripts/release.sh 가 만든다):
 * {
 *   "versionCode": 3,
 *   "versionName": "0.2.1",
 *   "apkUrl": "https://github.com/ManaOfAcsha/motion-cues/releases/download/v0.2.1/RideDots-0.2.1.apk",
 *   "sha256": "64자 16진수",
 *   "size": 123456,
 *   "minSdk": 26,
 *   "changes": ["쉬운 한국어 변경 내역", "..."]
 * }
 */
data class UpdateInfo(
    val versionCode: Int,
    val versionName: String,
    val apkUrl: String,
    val sha256: String,
    val size: Long,
    val minSdk: Int,
    val changes: List<String>,
    /** v0.15.0 비상 정지: true 면 아무도 받지 않는다(문제 있는 버전을 급히 멈출 때 latest.json 만 고쳐 올림) */
    val hold: Boolean = false,
    /** v0.15.0 단계 배포: 0~100. 설치마다 정해진 번호(0~99)가 이 값보다 작으면 받는다. 없으면 100(모두) */
    val rolloutPct: Int = 100,
)

object UpdateCore {
    /** 앱이 접속하는 유일한 주소(항상 최신 릴리스의 latest.json 을 가리키는 고정 주소). */
    const val LATEST_JSON_URL =
        "https://github.com/ManaOfAcsha/motion-cues/releases/latest/download/latest.json"

    /** APK 는 이 저장소의 릴리스 첨부 파일에서만 받는다. */
    const val APK_URL_PREFIX = "https://github.com/ManaOfAcsha/motion-cues/releases/download/"

    /** GitHub 가 릴리스 파일을 넘겨줄 때 거치는(리다이렉트) 호스트. 이 밖으로 가면 중단한다. */
    val ALLOWED_HOSTS = setOf("github.com", "objects.githubusercontent.com", "release-assets.githubusercontent.com")

    const val MAX_JSON_BYTES = 64 * 1024
    const val MAX_APK_BYTES = 50L * 1024 * 1024

    private val SHA_RE = Regex("^[0-9a-f]{64}$")
    private val APK_NAME_RE = Regex("^v[0-9A-Za-z._-]+/[0-9A-Za-z._-]+\\.apk$")

    /** latest.json 을 읽는다. 형식이 틀리거나 값이 이상하면 IllegalArgumentException. */
    fun parse(json: String): UpdateInfo {
        val root = MiniJson.parse(json) as? Map<*, *> ?: throw IllegalArgumentException("not an object")
        fun num(k: String): Long = (root[k] as? Number)?.toLong() ?: throw IllegalArgumentException("missing $k")
        fun str(k: String): String = root[k] as? String ?: throw IllegalArgumentException("missing $k")
        val code = num("versionCode")
        require(code in 1..Int.MAX_VALUE) { "bad versionCode" }
        val sha = str("sha256").lowercase()
        require(SHA_RE.matches(sha)) { "bad sha256" }
        val url = str("apkUrl")
        require(isAllowedApkUrl(url)) { "apkUrl not allowed" }
        val size = (root["size"] as? Number)?.toLong() ?: 0L
        require(size in 0..MAX_APK_BYTES) { "bad size" }
        val changes = (root["changes"] as? List<*>)?.mapNotNull { (it as? String)?.trim()?.takeIf(String::isNotEmpty) }
            ?: emptyList()
        return UpdateInfo(
            versionCode = code.toInt(),
            versionName = str("versionName").take(40),
            apkUrl = url,
            sha256 = sha,
            size = size,
            minSdk = (root["minSdk"] as? Number)?.toInt() ?: 1,
            changes = changes.take(20).map { it.take(300) },
            hold = root["hold"] as? Boolean ?: false,
            rolloutPct = ((root["rolloutPct"] as? Number)?.toInt() ?: 100).coerceIn(0, 100),
        )
    }

    fun isAllowedApkUrl(url: String): Boolean {
        if (!url.startsWith(APK_URL_PREFIX)) return false
        val rest = url.removePrefix(APK_URL_PREFIX)
        return APK_NAME_RE.matches(rest) && !rest.contains("..")
    }

    /** 리다이렉트 끝에 도착한 주소가 허용 범위인지(https + 허용 호스트). */
    fun isAllowedFinalUrl(protocol: String?, host: String?): Boolean =
        protocol.equals("https", ignoreCase = true) && host?.lowercase() in ALLOWED_HOSTS

    /** 다운그레이드·같은 버전은 절대 받지 않는다. */
    fun isNewer(remoteCode: Int, installedCode: Int): Boolean = remoteCode > installedCode

    enum class Decision { NONE, TOO_NEW_ANDROID, KNOWN_BAD, ALREADY_READY, DOWNLOAD, HELD, NOT_YET }

    /**
     * 받을지 판단.
     * @param readyCode 이미 받아 검증까지 끝난 APK 의 versionCode (없으면 0)
     * @param readySha 그 APK 의 sha256
     * @param badKey 검증에 실패해 다시 받지 않기로 한 "versionCode:sha256"
     */
    fun decide(
        info: UpdateInfo, installedCode: Int, deviceSdk: Int,
        readyCode: Int, readySha: String?, badKey: String?,
        bucket: Int = 0, manual: Boolean = false,
    ): Decision = when {
        !isNewer(info.versionCode, installedCode) -> Decision.NONE
        info.hold -> Decision.HELD
        // 직접 '확인'을 누른 사람은 단계 배포 순서를 기다리지 않는다(비상 정지는 따른다)
        !manual && bucket >= info.rolloutPct -> Decision.NOT_YET
        deviceSdk < info.minSdk -> Decision.TOO_NEW_ANDROID
        badKey == key(info) -> Decision.KNOWN_BAD
        readyCode == info.versionCode && readySha == info.sha256 -> Decision.ALREADY_READY
        else -> Decision.DOWNLOAD
    }

    fun key(info: UpdateInfo) = "${info.versionCode}:${info.sha256}"

    fun sha256Hex(input: InputStream): String {
        val md = MessageDigest.getInstance("SHA-256")
        val buf = ByteArray(64 * 1024)
        while (true) {
            val n = input.read(buf)
            if (n < 0) break
            md.update(buf, 0, n)
        }
        return md.digest().joinToString("") { "%02x".format(it) }
    }

    fun sha256Hex(file: File): String = file.inputStream().use { sha256Hex(it) }

    fun sha256Hex(bytes: ByteArray): String = sha256Hex(bytes.inputStream())

    fun verifySha256(file: File, expected: String): Boolean =
        file.isFile && MessageDigest.isEqual(
            sha256Hex(file).toByteArray(), expected.lowercase().toByteArray()
        )

    /** 서명 인증서 비교: 받은 APK 의 서명자 집합이 설치된 앱과 정확히 같아야 한다. */
    fun sameSigners(installed: Set<String>, candidate: Set<String>): Boolean =
        installed.isNotEmpty() && installed == candidate
}

/** 외부 라이브러리 없이 latest.json 을 읽기 위한 최소 JSON 파서(객체·배열·문자열·숫자·true/false/null). */
object MiniJson {
    fun parse(s: String): Any? {
        val p = P(s)
        p.ws()
        val v = p.value(0)
        p.ws()
        require(p.i == s.length) { "trailing data" }
        return v
    }

    private class P(val s: String) {
        var i = 0
        fun ws() { while (i < s.length && s[i] in " \t\r\n\uFEFF") i++ }
        fun value(depth: Int): Any? {
            require(depth < 32) { "too deep" }
            require(i < s.length) { "eof" }
            return when (s[i]) {
                '{' -> obj(depth)
                '[' -> arr(depth)
                '"' -> str()
                't' -> lit("true", true)
                'f' -> lit("false", false)
                'n' -> lit("null", null)
                else -> num()
            }
        }
        fun lit(w: String, v: Any?): Any? { require(s.startsWith(w, i)) { "bad literal" }; i += w.length; return v }
        fun obj(d: Int): Map<String, Any?> {
            val m = LinkedHashMap<String, Any?>()
            i++; ws()
            if (s.getOrNull(i) == '}') { i++; return m }
            while (true) {
                ws(); require(s.getOrNull(i) == '"') { "key expected" }
                val k = str(); ws()
                require(s.getOrNull(i) == ':') { "colon expected" }; i++; ws()
                m[k] = value(d + 1); ws()
                when (s.getOrNull(i)) {
                    ',' -> i++
                    '}' -> { i++; return m }
                    else -> throw IllegalArgumentException("bad object")
                }
            }
        }
        fun arr(d: Int): List<Any?> {
            val l = ArrayList<Any?>()
            i++; ws()
            if (s.getOrNull(i) == ']') { i++; return l }
            while (true) {
                ws(); l += value(d + 1); ws()
                when (s.getOrNull(i)) {
                    ',' -> i++
                    ']' -> { i++; return l }
                    else -> throw IllegalArgumentException("bad array")
                }
            }
        }
        fun str(): String {
            i++
            val b = StringBuilder()
            while (true) {
                require(i < s.length) { "unterminated string" }
                val c = s[i++]
                when {
                    c == '"' -> return b.toString()
                    c == '\\' -> {
                        require(i < s.length) { "bad escape" }
                        when (val e = s[i++]) {
                            '"' -> b.append('"'); '\\' -> b.append('\\'); '/' -> b.append('/')
                            'b' -> b.append('\b'); 'f' -> b.append('\u000C'); 'n' -> b.append('\n')
                            'r' -> b.append('\r'); 't' -> b.append('\t')
                            'u' -> {
                                require(i + 4 <= s.length) { "bad unicode" }
                                b.append(s.substring(i, i + 4).toInt(16).toChar()); i += 4
                            }
                            else -> throw IllegalArgumentException("bad escape $e")
                        }
                    }
                    c < ' ' -> throw IllegalArgumentException("control char")
                    else -> b.append(c)
                }
            }
        }
        fun num(): Number {
            val st = i
            if (s.getOrNull(i) == '-') i++
            while (i < s.length && (s[i].isDigit() || s[i] in ".eE+-")) i++
            val t = s.substring(st, i)
            require(t.isNotEmpty() && t != "-") { "bad value" }
            return if (t.any { it in ".eE" }) t.toDouble() else t.toLong()
        }
    }
}
