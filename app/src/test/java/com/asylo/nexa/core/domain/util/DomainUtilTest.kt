package com.asylo.nexa.core.domain.util

import com.asylo.nexa.core.domain.model.PeerVisibility
import com.asylo.nexa.core.domain.model.UsernameCheck
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.security.MessageDigest
import java.security.SecureRandom

class KeyFingerprintTest {
    @Test
    fun `fingerprint is uppercase sha256 of the key`() {
        val key = ByteArray(32)
        val expected = MessageDigest.getInstance("SHA-256").digest(key)
            .joinToString("") { "%02X".format(it) }
        val fp = KeyFingerprint.of(key)
        assertEquals(expected, fp.hex)
        assertEquals(64, fp.hex.length)
        assertEquals(16, fp.groups.size)
    }

    @Test
    fun `short verify and full forms have 16 32 and 64 hex chars`() {
        val fp = KeyFingerprint.of(ByteArray(32) { it.toByte() })
        assertEquals(16, fp.short.replace(" ", "").length)
        assertEquals(32, fp.verify.replace(" ", "").length)
        assertEquals(64, fp.full.replace(" ", "").length)
        assertTrue(fp.full.startsWith(fp.verify))
        assertTrue(fp.verify.startsWith(fp.short))
    }

    @Test
    fun `missing key gives null`() {
        assertNull(KeyFingerprint.ofOrNull(null))
        assertNull(KeyFingerprint.ofOrNull(ByteArray(0)))
    }
}

class GhostHandleTest {
    @Test
    fun `generated handles match the frozen format`() {
        val random = SecureRandom()
        repeat(50) {
            val handle = GhostHandle.generate(random)
            assertTrue(handle, Regex("^ghost-[0-9a-f]{10}$").matches(handle))
            assertTrue(GhostHandle.isGhostHandle(handle))
        }
    }

    @Test
    fun `detection is case insensitive and strict`() {
        assertTrue(GhostHandle.isGhostHandle("GHOST-0A1B2C3D4E"))
        assertFalse(GhostHandle.isGhostHandle("ghost-xyz"))
        assertFalse(GhostHandle.isGhostHandle("ghosted"))
        assertFalse(GhostHandle.isGhostHandle(null))
    }
}

class UsernamePolicyTest {
    @Test
    fun `rejects blank long and reserved names`() {
        assertEquals(UsernameCheck.Blank, UsernamePolicy.validate("   "))
        assertEquals(UsernameCheck.TooLong, UsernamePolicy.validate("a".repeat(33)))
        assertEquals(UsernameCheck.Reserved, UsernamePolicy.validate("Ghost-me"))
        assertNull(UsernamePolicy.validate("  amara "))
    }

    @Test
    fun `display name may not read as a ghost handle`() {
        assertFalse(UsernamePolicy.isDisplayNameAllowed("ghost-abc", null))
        assertTrue(UsernamePolicy.isDisplayNameAllowed("Amara", "Okafor"))
    }
}

class QrPayloadTest {
    @Test
    fun `accepts every device id format`() {
        // NexaApp generates UUID.randomUUID().toString(); any case is accepted.
        repeat(50) {
            val generated = java.util.UUID.randomUUID().toString()
            assertEquals(generated, QrPayload.parse(generated))
        }
        val uuid = "123e4567-e89b-12d3-a456-426614174000"
        assertEquals(uuid.uppercase(), QrPayload.parse(uuid.uppercase()))
        // Older builds: other hex, letter, digit and dash ids.
        assertEquals("abcdef12", QrPayload.parse("abcdef12"))
        assertEquals("9774d56d682e549c", QrPayload.parse("9774d56d682e549c"))
        assertEquals("Pixel-7a-0042", QrPayload.parse("Pixel-7a-0042"))
    }

    @Test
    fun `trims surrounding whitespace but not inner whitespace`() {
        val uuid = "123e4567-e89b-12d3-a456-426614174000"
        assertEquals(uuid, QrPayload.parse(" $uuid "))
        assertEquals(uuid, QrPayload.parse("\t$uuid\r\n"))
        assertNull(QrPayload.parse("123e4567 e89b"))
        assertNull(QrPayload.parse("   "))
    }

    @Test
    fun `length must be 8 to 64 characters`() {
        assertNull(QrPayload.parse("abc1234"))
        assertEquals("abcd1234", QrPayload.parse("abcd1234"))
        assertEquals("a".repeat(64), QrPayload.parse("a".repeat(64)))
        assertNull(QrPayload.parse("a".repeat(65)))
        assertNull(QrPayload.parse("short"))
        assertNull(QrPayload.parse(""))
        assertNull(QrPayload.parse(null))
    }

    @Test
    fun `urls wifi codes and free text are not nexa codes`() {
        assertNull(QrPayload.parse("https://example.com/a-long-link"))
        assertNull(QrPayload.parse("example.com/abcdef12"))
        assertNull(QrPayload.parse("WIFI:S:home;T:WPA;P:secret;;"))
        assertNull(QrPayload.parse("hello world"))
        assertNull(QrPayload.parse("nexa:123e4567-e89b-12d3-a456-426614174000"))
        assertNull(QrPayload.parse("123e4567_e89b_12d3"))
        assertNull(QrPayload.parse("\u00fcn\u00efcode-1234"))
    }
}

class IdentityDisplayTest {
    private val fp = KeyFingerprint.of(ByteArray(32))

    @Test
    fun `named peer shows name with fingerprint subtitle`() {
        val label = IdentityDisplay.labelFor("Amara", fp, "id")
        assertEquals("Amara", label.title)
        assertEquals(fp.short, label.fingerprintSubtitle)
        assertFalse(label.titleIsFingerprint)
    }

    @Test
    fun `ghost peer shows fingerprint only`() {
        val label = IdentityDisplay.labelFor("ghost-0a1b2c3d4e", fp, "id")
        assertEquals(fp.short, label.title)
        assertTrue(label.titleIsFingerprint)
        assertTrue(label.isGhost)
        assertNull(label.fingerprintSubtitle)
    }

    @Test
    fun `no name and no key falls back to a device label`() {
        val label = IdentityDisplay.labelFor(null, null, "3f2a91c0-0000")
        assertEquals("Device 3F2A 91C0", label.title)
    }
}

class HandshakeVisibilityRuleTest {
    private val a = byteArrayOf(1, 2, 3)
    private val b = byteArrayOf(9, 9, 9)

    @Test
    fun `new peer is open`() {
        val d = HandshakeVisibilityRule.decide(null, null, a)
        assertEquals(PeerVisibility.OPEN, d.visibility)
        assertFalse(d.keyChanged)
    }

    @Test
    fun `blocked stays blocked even on key change`() {
        val d = HandshakeVisibilityRule.decide(PeerVisibility.BLOCKED, a, b)
        assertEquals(PeerVisibility.BLOCKED, d.visibility)
        assertTrue(d.keyChanged)
    }

    @Test
    fun `trusted drops to open on key change`() {
        val d = HandshakeVisibilityRule.decide(PeerVisibility.TRUSTED, a, b)
        assertEquals(PeerVisibility.OPEN, d.visibility)
        assertTrue(d.keyChanged)
        assertTrue(d.keyToPersist!!.contentEquals(b))
    }

    @Test
    fun `trusted without stored key drops when a key appears`() {
        assertEquals(PeerVisibility.OPEN, HandshakeVisibilityRule.decide(PeerVisibility.TRUSTED, null, a).visibility)
    }

    @Test
    fun `same key keeps trust and null incoming keeps stored key`() {
        assertEquals(PeerVisibility.TRUSTED, HandshakeVisibilityRule.decide(PeerVisibility.TRUSTED, a, a.copyOf()).visibility)
        val d = HandshakeVisibilityRule.decide(PeerVisibility.TRUSTED, a, null)
        assertEquals(PeerVisibility.TRUSTED, d.visibility)
        assertTrue(d.keyToPersist!!.contentEquals(a))
        assertFalse(d.keyChanged)
    }
}

class AccountTagTest {
    @Test
    fun `the tag is stable per account and differs between accounts`() {
        val id = "3f2b8c1e-9a4d-4e7b-8f10-2c6d5e7a9b01"
        assertEquals(AccountTag.of(id), AccountTag.of(" $id\n"))
        assertFalse(AccountTag.of(id) == AccountTag.of("3f2b8c1e-9a4d-4e7b-8f10-2c6d5e7a9b02"))
    }

    @Test
    fun `the tag is truncated sha256 hex and never contains the user id`() {
        val id = "ghost-user-1234"
        val tag = AccountTag.of(id)
        assertEquals(AccountTag.LENGTH, tag.length)
        assertFalse(tag.contains(id))
        val digest = MessageDigest.getInstance("SHA-256").digest(id.toByteArray(Charsets.UTF_8))
        assertEquals(digest.joinToString("") { "%02x".format(it) }.take(AccountTag.LENGTH), tag)
    }
}
