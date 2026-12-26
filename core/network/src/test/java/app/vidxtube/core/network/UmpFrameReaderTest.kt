package app.vidxtube.core.network

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

class UmpFrameReaderTest {
    @Test fun readsSingleAndMultiplePartsIncludingUnknownTypes() {
        val reader = UmpFrameReader()
        // 200 uses UMP's two-byte integer form: 0x88 + (0x03 << 6).
        val parts = reader.feed(byteArrayOf(1, 3, 10, 11, 12, 0x88.toByte(), 0x03, 1, 42))
        assertEquals(2, parts.size)
        assertEquals(1, parts[0].type)
        assertArrayEquals(byteArrayOf(10, 11, 12), parts[0].payload)
        assertEquals(200, parts[1].type)
        assertArrayEquals(byteArrayOf(42), parts[1].payload)
        reader.finish()
    }

    @Test fun handlesHeaderSplitAcrossChunks() {
        val reader = UmpFrameReader()
        assertTrue(reader.feed(byteArrayOf(0x80.toByte())).isEmpty())
        val parts = reader.feed(byteArrayOf(0x02, 0x01, 0x55))
        assertEquals(1, parts.size)
        assertEquals(128, parts.single().type)
        assertArrayEquals(byteArrayOf(0x55), parts.single().payload)
        reader.finish()
    }

    @Test fun handlesPayloadSplitAcrossChunks() {
        val reader = UmpFrameReader()
        assertTrue(reader.feed(byteArrayOf(3, 4, 1, 2)).isEmpty())
        // The incomplete frame retains its two-byte header and two payload bytes.
        assertEquals(4, reader.bufferedByteCount())
        val parts = reader.feed(byteArrayOf(3, 4))
        assertEquals(1, parts.size)
        assertArrayEquals(byteArrayOf(1, 2, 3, 4), parts.single().payload)
        reader.finish()
    }

    @Test fun handlesFiveByteUmpIntegerEncoding() {
        val reader = UmpFrameReader()
        // Five-byte form is reserved for values >= 2^28.
        val type = 0x12345678
        val header = byteArrayOf(
            0xF0.toByte(),
            (type and 0xff).toByte(),
            ((type ushr 8) and 0xff).toByte(),
            ((type ushr 16) and 0xff).toByte(),
            ((type ushr 24) and 0xff).toByte()
        )
        val parts = reader.feed(header + byteArrayOf(1, 0x66))
        assertEquals(type, parts.single().type)
        assertArrayEquals(byteArrayOf(0x66), parts.single().payload)
        reader.finish()
    }

    @Test fun consumesLargeChunkContainingManySmallFramesWithinBufferLimit() {
        val reader = UmpFrameReader(maxPartBytes = 4, maxBufferedBytes = 14)
        val frameCount = 100
        val chunk = ByteArray(frameCount * 3)
        repeat(frameCount) { index ->
            chunk[index * 3] = 1
            chunk[index * 3 + 1] = 1
            chunk[index * 3 + 2] = index.toByte()
        }

        val parts = reader.feed(chunk)
        assertEquals(frameCount, parts.size)
        parts.forEachIndexed { index, part ->
            assertEquals(1, part.type)
            assertArrayEquals(byteArrayOf(index.toByte()), part.payload)
        }
        assertEquals(0, reader.bufferedByteCount())
        reader.finish()
    }

    @Test fun completesPendingFrameBeforeConsumingLargeFollowingChunk() {
        val reader = UmpFrameReader(maxPartBytes = 4, maxBufferedBytes = 14)
        assertTrue(reader.feed(byteArrayOf(2, 3, 0x11)).isEmpty())

        // The first two bytes finish the pending three-byte payload.
        // The following 30 complete frames begin immediately afterwards.
        val following = ByteArray(2 + 30 * 3)
        following[0] = 1
        following[1] = 1
        repeat(30) { index ->
            val offset = 2 + index * 3
            following[offset] = 1
            following[offset + 1] = 1
            following[offset + 2] = index.toByte()
        }

        val parts = reader.feed(following)
        assertEquals(31, parts.size)
        assertArrayEquals(byteArrayOf(0x11, 1, 1), parts.first().payload)
        assertEquals(2, parts.first().type)
        assertEquals(1, parts.last().type)
        reader.finish()
    }

    @Test fun rejectsPayloadLargerThanConfiguredLimit() {
        val reader = UmpFrameReader(maxPartBytes = 4, maxBufferedBytes = 14)
        assertThrows(IllegalArgumentException::class.java) {
            reader.feed(byteArrayOf(1, 5))
        }
    }

    @Test fun rejectsUnsignedIntegerOutsideSupportedRange() {
        val reader = UmpFrameReader()
        assertThrows(IllegalArgumentException::class.java) {
            reader.feed(byteArrayOf(0xF0.toByte(), 0, 0, 0, 0x80.toByte(), 0))
        }
    }

    @Test fun finishRejectsTruncatedHeaderOrPayload() {
        val headerReader = UmpFrameReader()
        headerReader.feed(byteArrayOf(0x80.toByte()))
        assertThrows(IllegalStateException::class.java) { headerReader.finish() }

        val payloadReader = UmpFrameReader()
        payloadReader.feed(byteArrayOf(2, 3, 9))
        assertThrows(IllegalStateException::class.java) { payloadReader.finish() }
    }

    @Test fun resetDiscardsIncompleteFrame() {
        val reader = UmpFrameReader()
        reader.feed(byteArrayOf(2, 4, 9))
        reader.reset()
        assertEquals(0, reader.bufferedByteCount())
        reader.finish()
    }

    @Test fun acceptsZeroLengthPayload() {
        val reader = UmpFrameReader()
        val parts = reader.feed(byteArrayOf(7, 0))
        assertEquals(1, parts.size)
        assertTrue(parts.single().payload.isEmpty())
        reader.finish()
    }
}
