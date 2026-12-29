package com.hentaichan.app.data.remote.network

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayOutputStream
import java.io.OutputStream

class SniFragmentingSocketFactoryTest {

    @Test
    fun splitsClientHelloAcrossSniHostnameAndPreservesExactPayload() {
        val hostname = "k-hentai.org"
        val clientHelloRecord = buildSyntheticClientHelloRecord(hostname)

        val fragments = TlsClientHelloFragmenter.splitClientHelloRecord(
            data = clientHelloRecord,
            offset = 0,
            length = clientHelloRecord.size,
            fallbackFragmentSize = 40,
        )

        assertNotNull(fragments)
        requireNotNull(fragments)
        assertEquals(2, fragments.size)

        for (fragment in fragments) {
            assertEquals(0x16.toByte(), fragment[0])
            assertEquals(0x03.toByte(), fragment[1])
            assertEquals(0x01.toByte(), fragment[2])
            val recLen = ((fragment[3].toInt() and 0xFF) shl 8) or (fragment[4].toInt() and 0xFF)
            assertEquals(fragment.size - 5, recLen)
            assertFalse(fragment.decodeToString().contains(hostname))
        }

        val reassembledPayload = ByteArrayOutputStream().apply {
            fragments.forEach { write(it, 5, it.size - 5) }
        }.toByteArray()
        val originalPayload = clientHelloRecord.copyOfRange(5, clientHelloRecord.size)
        assertArrayEquals(originalPayload, reassembledPayload)
    }

    @Test
    fun outputStreamFragmentsOnlyFirstClientHelloAndPassesSubsequentWrites() {
        val writes = mutableListOf<ByteArray>()
        val recordingStream = object : OutputStream() {
            override fun write(b: Int) {
                writes.add(byteArrayOf(b.toByte()))
            }

            override fun write(b: ByteArray, off: Int, len: Int) {
                writes.add(b.copyOfRange(off, off + len))
            }
        }
        val delays = mutableListOf<Long>()
        val stream = SniFragmentingOutputStream(
            delegate = recordingStream,
            isEnabled = { true },
            fragmentSizeProvider = { 40 },
            delayMillisProvider = { 15L },
            sleeper = { delays.add(it) },
        )

        val clientHello = buildSyntheticClientHelloRecord("k-hentai.org")
        val appData = byteArrayOf(0x17, 0x03, 0x03, 0x00, 0x04, 1, 2, 3, 4)

        stream.write(clientHello)
        stream.write(appData)

        assertEquals(3, writes.size)
        assertEquals(listOf(15L), delays)
        assertArrayEquals(appData, writes[2])
    }

    @Test
    fun outputStreamPassesThroughWhenDisabled() {
        val writes = mutableListOf<ByteArray>()
        val recordingStream = object : OutputStream() {
            override fun write(b: Int) = Unit
            override fun write(b: ByteArray, off: Int, len: Int) {
                writes.add(b.copyOfRange(off, off + len))
            }
        }
        val stream = SniFragmentingOutputStream(
            delegate = recordingStream,
            isEnabled = { false },
            fragmentSizeProvider = { 40 },
            delayMillisProvider = { 15L },
            sleeper = { throw AssertionError("Should not sleep when disabled") },
        )

        val clientHello = buildSyntheticClientHelloRecord("k-hentai.org")
        stream.write(clientHello)

        assertEquals(1, writes.size)
        assertArrayEquals(clientHello, writes[0])
        assertTrue(writes[0].decodeToString().contains("k-hentai.org"))
    }

    private fun buildSyntheticClientHelloRecord(hostname: String): ByteArray {
        val hostBytes = hostname.toByteArray(Charsets.US_ASCII)
        val sniListLen = 1 + 2 + hostBytes.size
        val sniExtBody = ByteArrayOutputStream().apply {
            writeShort(sniListLen)
            write(0x00)
            writeShort(hostBytes.size)
            write(hostBytes)
        }.toByteArray()

        val extensions = ByteArrayOutputStream().apply {
            writeShort(0x0000)
            writeShort(sniExtBody.size)
            write(sniExtBody)
        }.toByteArray()

        val clientHelloBody = ByteArrayOutputStream().apply {
            write(byteArrayOf(0x03, 0x03))
            write(ByteArray(32) { 0x42 })
            write(0x00)
            writeShort(2)
            write(byteArrayOf(0x13, 0x01))
            write(0x01)
            write(0x00)
            writeShort(extensions.size)
            write(extensions)
        }.toByteArray()

        val handshake = ByteArrayOutputStream().apply {
            write(0x01)
            write((clientHelloBody.size ushr 16) and 0xFF)
            write((clientHelloBody.size ushr 8) and 0xFF)
            write(clientHelloBody.size and 0xFF)
            write(clientHelloBody)
        }.toByteArray()

        return ByteArrayOutputStream().apply {
            write(0x16)
            write(0x03)
            write(0x01)
            writeShort(handshake.size)
            write(handshake)
        }.toByteArray()
    }

    private fun ByteArrayOutputStream.writeShort(value: Int) {
        write((value ushr 8) and 0xFF)
        write(value and 0xFF)
    }
}
