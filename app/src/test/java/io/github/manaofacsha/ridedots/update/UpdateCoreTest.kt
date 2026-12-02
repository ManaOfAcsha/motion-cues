package io.github.manaofacsha.ridedots.update

import io.github.manaofacsha.ridedots.update.UpdateCore.Decision
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test
import java.io.File

class UpdateCoreTest {
    private val sha = "6ce86c9dfac3e0911da0598aa738730f9ce1a9d4b4943af82d1a005eccb40542"
    private val url = "https://github.com/ManaOfAcsha/motion-cues/releases/download/v0.2.1/RideDots-0.2.1.apk"

    private fun json(
        code: String = "3", name: String = "\"0.2.1\"", apk: String = "\"$url\"", s: String = "\"$sha\"",
        extra: String = "",
    ) = """{"versionCode": $code, "versionName": $name, "apkUrl": $apk, "sha256": $s, "size": 123456,
        "minSdk": 26, "changes": ["점이 \"더\" 부드러워졌어요", "자동 업데이트 한글"]$extra}"""

    private fun assertRejected(j: String) {
        try { UpdateCore.parse(j); fail("should reject: $j") } catch (_: IllegalArgumentException) {}
    }

    // ---------- json 파싱

    @Test fun parsesValidJson() {
        val i = UpdateCore.parse(json())
        assertEquals(3, i.versionCode)
        assertEquals("0.2.1", i.versionName)
        assertEquals(url, i.apkUrl)
        assertEquals(sha, i.sha256)
        assertEquals(123456L, i.size)
        assertEquals(26, i.minSdk)
        assertEquals(listOf("점이 \"더\" 부드러워졌어요", "자동 업데이트 한글"), i.changes)
    }

    @Test fun parsesScriptOutputWithUppercaseShaAndUnknownFields() {
        val i = UpdateCore.parse(json(s = "\"${sha.uppercase()}\"", extra = ""","future": {"x": [1, 2.5, null, true]}"""))
        assertEquals(sha, i.sha256)
    }

    @Test fun rejectsBrokenOrMissing() {
        assertRejected("")
        assertRejected("[]")
        assertRejected("{\"versionCode\": 3}")
        assertRejected(json().dropLast(1))
        assertRejected(json() + "x")
        assertRejected(json(code = "\"3\""))
        assertRejected(json(code = "0"))
        assertRejected(json(code = "-1"))
        assertRejected(json(code = "99999999999"))
    }

    @Test fun rejectsBadSha() {
        assertRejected(json(s = "\"abc\""))
        assertRejected(json(s = "\"${sha.dropLast(1)}g\""))
    }

    @Test fun rejectsForeignApkUrls() {
        assertRejected(json(apk = "\"http://github.com/ManaOfAcsha/motion-cues/releases/download/v1/a.apk\""))
        assertRejected(json(apk = "\"https://evil.example/ManaOfAcsha/motion-cues/releases/download/v1/a.apk\""))
        assertRejected(json(apk = "\"https://github.com/someone/motion-cues/releases/download/v1/a.apk\""))
        assertRejected(json(apk = "\"https://github.com/ManaOfAcsha/motion-cues/releases/download/../../x/a.apk\""))
        assertRejected(json(apk = "\"https://github.com/ManaOfAcsha/motion-cues/releases/download/v1/a.apk?x=https://evil\""))
        assertRejected(json(apk = "\"https://github.com/ManaOfAcsha/motion-cues/releases/download/v1/a.zip\""))
    }

    @Test fun finalHostCheck() {
        assertTrue(UpdateCore.isAllowedFinalUrl("https", "github.com"))
        assertTrue(UpdateCore.isAllowedFinalUrl("https", "release-assets.githubusercontent.com"))
        assertTrue(UpdateCore.isAllowedFinalUrl("https", "objects.githubusercontent.com"))
        assertFalse(UpdateCore.isAllowedFinalUrl("http", "github.com"))
        assertFalse(UpdateCore.isAllowedFinalUrl("https", "github.com.evil.example"))
        assertFalse(UpdateCore.isAllowedFinalUrl("https", null))
    }

    @Test fun miniJsonEscapes() {
        val v = MiniJson.parse("""{"a":"x\\y\/z\nA","b":[],"c":{},"d":-1.5e2}""") as Map<*, *>
        assertEquals("x\\y/z\nA", v["a"])
        assertEquals(emptyList<Any>(), v["b"])
        assertEquals(-150.0, v["d"])
    }

    @Test fun miniJsonRejectsDeepNesting() {
        try { MiniJson.parse("[".repeat(100) + "]".repeat(100)); fail() } catch (_: IllegalArgumentException) {}
    }

    // ---------- 버전 비교·판단

    @Test fun neverDowngradeOrReinstallSameVersion() {
        assertTrue(UpdateCore.isNewer(3, 2))
        assertFalse(UpdateCore.isNewer(2, 2))
        assertFalse(UpdateCore.isNewer(1, 2))
    }

    @Test fun decisions() {
        val i = UpdateCore.parse(json())
        assertEquals(Decision.NONE, UpdateCore.decide(i, 3, 34, 0, null, null))
        assertEquals(Decision.NONE, UpdateCore.decide(i, 4, 34, 0, null, null))
        assertEquals(Decision.DOWNLOAD, UpdateCore.decide(i, 2, 34, 0, null, null))
        assertEquals(Decision.TOO_NEW_ANDROID, UpdateCore.decide(i, 2, 25, 0, null, null))
        // 이미 받아 둔 같은 파일 → 다시 받지 않음
        assertEquals(Decision.ALREADY_READY, UpdateCore.decide(i, 2, 34, 3, sha, null))
        // 같은 버전 번호인데 파일 지문이 바뀌었으면 다시 받음
        assertEquals(Decision.DOWNLOAD, UpdateCore.decide(i, 2, 34, 3, "0".repeat(64), null))
        // 검증 실패했던 파일 → 반복해서 받지 않음
        assertEquals(Decision.KNOWN_BAD, UpdateCore.decide(i, 2, 34, 0, null, "3:$sha"))
        // 다른 파일로 다시 올라오면 받음
        assertEquals(Decision.DOWNLOAD, UpdateCore.decide(i, 2, 34, 0, null, "3:${"1".repeat(64)}"))
    }

    // ---------- sha256

    @Test fun sha256KnownVectors() {
        assertEquals("e3b0c44298fc1c149afbf4c8996fb92427ae41e4649b934ca495991b7852b855", UpdateCore.sha256Hex(ByteArray(0)))
        assertEquals("ba7816bf8f01cfea414140de5dae2223b00361a396177a9cb410ff61f20015ad", UpdateCore.sha256Hex("abc".toByteArray()))
    }

    @Test fun verifySha256OfFile() {
        val f = File.createTempFile("ridedots", ".apk")
        try {
            f.writeBytes(ByteArray(200_000) { (it % 251).toByte() })
            val good = UpdateCore.sha256Hex(f)
            assertTrue(UpdateCore.verifySha256(f, good))
            assertTrue(UpdateCore.verifySha256(f, good.uppercase()))
            assertFalse(UpdateCore.verifySha256(f, "0".repeat(64)))
            f.appendBytes(byteArrayOf(1))
            assertFalse(UpdateCore.verifySha256(f, good))
            assertFalse(UpdateCore.verifySha256(File(f.path + ".missing"), good))
        } finally { f.delete() }
    }

    @Test fun signerComparison() {
        assertTrue(UpdateCore.sameSigners(setOf("a"), setOf("a")))
        assertFalse(UpdateCore.sameSigners(setOf("a"), setOf("b")))
        assertFalse(UpdateCore.sameSigners(setOf("a"), setOf("a", "b")))
        assertFalse(UpdateCore.sameSigners(emptySet(), emptySet()))
    }
}

class UpdateRolloutTest {
    private val base = """{"versionCode":30,"versionName":"0.15.0","apkUrl":"https://github.com/ManaOfAcsha/motion-cues/releases/download/v0.15.0/RideDots-0.15.0.apk","sha256":"${"a".repeat(64)}","size":1000,"minSdk":26,"changes":[]}"""

    @org.junit.Test fun holdStopsEveryone() {
        val i = UpdateCore.parse(base.replace("\"changes\"", "\"hold\":true,\"changes\""))
        org.junit.Assert.assertEquals(UpdateCore.Decision.HELD, UpdateCore.decide(i, 20, 34, 0, null, null, bucket = 0, manual = true))
    }

    @org.junit.Test fun rolloutByBucketButManualSkipsQueue() {
        val i = UpdateCore.parse(base.replace("\"changes\"", "\"rolloutPct\":30,\"changes\""))
        org.junit.Assert.assertEquals(UpdateCore.Decision.DOWNLOAD, UpdateCore.decide(i, 20, 34, 0, null, null, bucket = 29))
        org.junit.Assert.assertEquals(UpdateCore.Decision.NOT_YET, UpdateCore.decide(i, 20, 34, 0, null, null, bucket = 30))
        org.junit.Assert.assertEquals(UpdateCore.Decision.DOWNLOAD, UpdateCore.decide(i, 20, 34, 0, null, null, bucket = 99, manual = true))
    }

    @org.junit.Test fun oldJsonMeansEveryone() {
        val i = UpdateCore.parse(base)
        org.junit.Assert.assertFalse(i.hold); org.junit.Assert.assertEquals(100, i.rolloutPct)
        org.junit.Assert.assertEquals(UpdateCore.Decision.DOWNLOAD, UpdateCore.decide(i, 20, 34, 0, null, null, bucket = 99))
    }
}
