package com.myhuanxing.app.manager.update

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import java.security.MessageDigest

class UpdateCheckerTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    @Test
    fun versionCodeMatchesVersionNameEncoding() {
        assertEquals(2_050_016L, UpdateChecker.versionCodeOf("2.5.0.16"))
        assertEquals(2_050_000L, UpdateChecker.versionCodeOf("2.5.0"))
        assertEquals(1_000_102L, UpdateChecker.versionCodeOf("1.0.1.2"))
    }

    @Test
    fun digestParserAcceptsOnlyFullSha256Hex() {
        val hex = "a".repeat(64)
        assertEquals(hex, UpdateChecker.parseSha256Digest("sha256:$hex"))
        assertEquals(hex, UpdateChecker.parseSha256Digest("SHA256:${hex.uppercase()}"))
        assertNull(UpdateChecker.parseSha256Digest(null))
        assertNull(UpdateChecker.parseSha256Digest(""))
        assertNull(UpdateChecker.parseSha256Digest("sha256:abc"))
        assertNull(UpdateChecker.parseSha256Digest("md5:$hex"))
        assertNull(UpdateChecker.parseSha256Digest("sha256:${"g".repeat(64)}"))
    }

    @Test
    fun verifySha256AcceptsMatchingAndRejectsTamperedFile() {
        val file = tempFolder.newFile("app.apk")
        val payload = ByteArray(100_000) { (it % 251).toByte() }
        file.writeBytes(payload)
        val digest = MessageDigest.getInstance("SHA-256").digest(payload)
            .joinToString("") { "%02x".format(it) }

        assertTrue(UpdateChecker.verifySha256(file, digest))
        assertTrue(UpdateChecker.verifySha256(file, digest.uppercase()))
        assertFalse(UpdateChecker.verifySha256(file, "0".repeat(64)))

        file.writeBytes(payload.copyOf().also { it[0] = (it[0].toInt() xor 0xFF).toByte() })
        assertFalse(UpdateChecker.verifySha256(file, digest))
    }

    @Test
    fun verifySha256RejectsMissingFile() {
        val missing = File(tempFolder.root, "does-not-exist.apk")
        assertFalse(UpdateChecker.verifySha256(missing, "a".repeat(64)))
    }

    @Test
    fun parseReleaseExtractsApkAndSha256() {
        val hex = "a".repeat(64)
        val json = """
            {
              "tag_name": "v2.5.0.21",
              "html_url": "https://github.com/yizhidahaozi/MyHuanXing/releases/tag/v2.5.0.21",
              "body": "release notes",
              "assets": [
                {"name": "MyHuanXing-2.5.0.21-release.apk", "browser_download_url": "https://example.com/app.apk", "digest": "sha256:$hex"}
              ]
            }
        """.trimIndent()

        val info = UpdateChecker.parseRelease(json)
        assertEquals("2.5.0.21", info?.tagName)
        assertEquals("https://example.com/app.apk", info?.downloadUrl)
        assertEquals(hex, info?.sha256)
        assertEquals("release notes", info?.body)
        assertEquals(
            "https://github.com/yizhidahaozi/MyHuanXing/releases/tag/v2.5.0.21",
            info?.htmlUrl,
        )
    }

    @Test
    fun parseReleasePicksFirstApkAssetAndSkipsNonApk() {
        val hex = "b".repeat(64)
        val json = """
            {
              "tag_name": "2.5.0.20",
              "assets": [
                {"name": "source.zip", "browser_download_url": "https://example.com/src.zip"},
                {"name": "MyHuanXing-2.5.0.20-release.apk", "browser_download_url": "https://example.com/app2.apk", "digest": "sha256:$hex"},
                {"name": "other-release.apk", "browser_download_url": "https://example.com/other.apk", "digest": "sha256:${"c".repeat(64)}"}
              ]
            }
        """.trimIndent()

        val info = UpdateChecker.parseRelease(json)
        assertEquals("2.5.0.20", info?.tagName)
        assertEquals("https://example.com/app2.apk", info?.downloadUrl)
        assertEquals(hex, info?.sha256)
    }

    @Test
    fun parseReleaseAcceptsMisnamedApkAssetAsFallback() {
        // Regression: releases whose asset was uploaded without the "-release" infix
        // (e.g. "MyHuanXing-v2.5.0.40.apk") must still offer the update.
        val hex = "d".repeat(64)
        val json = """
            {
              "tag_name": "v2.5.0.40",
              "assets": [
                {"name": "MyHuanXing-v2.5.0.40.apk", "browser_download_url": "https://example.com/misnamed.apk", "digest": "sha256:$hex"}
              ]
            }
        """.trimIndent()

        val info = UpdateChecker.parseRelease(json)
        assertEquals("2.5.0.40", info?.tagName)
        assertEquals("https://example.com/misnamed.apk", info?.downloadUrl)
        assertEquals(hex, info?.sha256)
    }

    @Test
    fun parseReleasePrefersCanonicalNameOverMisnamedFallback() {
        val hex = "e".repeat(64)
        val json = """
            {
              "tag_name": "v2.5.0.41",
              "assets": [
                {"name": "MyHuanXing-v2.5.0.41.apk", "browser_download_url": "https://example.com/misnamed.apk", "digest": "sha256:${"f".repeat(64)}"},
                {"name": "MyHuanXing-2.5.0.41-release.apk", "browser_download_url": "https://example.com/canonical.apk", "digest": "sha256:$hex"}
              ]
            }
        """.trimIndent()

        val info = UpdateChecker.parseRelease(json)
        assertEquals("https://example.com/canonical.apk", info?.downloadUrl)
        assertEquals(hex, info?.sha256)
    }

    @Test
    fun parseReleaseReturnsNullForMalformedInput() {
        assertNull(UpdateChecker.parseRelease("not json"))
        assertNull(UpdateChecker.parseRelease("""{"tag_name": ""}"""))
        // No assets array.
        assertNull(UpdateChecker.parseRelease("""{"tag_name": "v1.0.0"}"""))
        // Assets exist but none ends with -release.apk.
        assertNull(
            UpdateChecker.parseRelease(
                """{"tag_name": "v1.0.0", "assets": [{"name": "src.zip", "browser_download_url": "https://x/src.zip"}]}"""
            )
        )
    }

    @Test
    fun manualDownloadUrlsAreWellFormed() {
        val direct = UpdateChecker.currentVersionApkUrl()
        assertTrue(direct.startsWith("https://github.com/yizhidahaozi/MyHuanXing/releases/download/v"))
        assertTrue(direct.endsWith("-release.apk"))

        val accelerated = UpdateChecker.acceleratedUrl(direct)
        assertTrue(accelerated.startsWith("https://"))
        assertTrue(accelerated.endsWith(direct))
        assertTrue(accelerated != direct)
    }

    @Test
    fun downloadCandidatesRespectSelectedSource() {
        val original = "https://github.com/yizhidahaozi/MyHuanXing/releases/download/v2.5.0.33/MyHuanXing-2.5.0.33-release.apk"
        val direct = UpdateChecker.downloadCandidates(original, UpdateChecker.DownloadSource.DIRECT)
        assertEquals(listOf(original), direct)

        val accelerated = UpdateChecker.downloadCandidates(original, UpdateChecker.DownloadSource.ACCELERATED)
        assertTrue(accelerated.size > 1)
        assertEquals(original, accelerated.last())
        assertTrue(accelerated.dropLast(1).all { it.endsWith(original) && it != original })
    }

    @Test
    fun parseReleaseAllowsMissingDigest() {
        val json = """{"tag_name": "v1.0.0", "assets": [{"name": "app-release.apk", "browser_download_url": "https://x/app.apk"}]}"""
        val info = UpdateChecker.parseRelease(json)
        assertEquals("1.0.0", info?.tagName)
        assertEquals("https://x/app.apk", info?.downloadUrl)
        assertNull(info?.sha256)
    }
}
