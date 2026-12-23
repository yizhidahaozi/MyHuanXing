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
}
