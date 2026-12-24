package app.vidxtube.core.sabr.protocol

import java.io.ByteArrayOutputStream
import java.io.InputStream

/**
 * Decodes YouTube UMP envelope framing.
 *
 * UMP integers are little-endian compact integers with a variable-width prefix;
 * they are not protobuf varints. This reader deliberately handles framing only.
 * It does not interpret SABR protobuf payloads or perform network requests.
 */
object UmpPartReader {
    data class Part(val type: Int, val payload: ByteArray)

    fun readAll(
        bytes: ByteArray,
        maxPartBytes: Int = DEFAULT_MAX_PART_BYTES,
        maxParts: Int = DEFAULT_MAX_PARTS
    ): List<Part> {
        require(maxPartBytes > 0) { "maxPartBytes must be positive" }
        require(maxParts > 0) { "maxParts must be positive" }
        val cursor = Cursor(bytes)
        val parts = ArrayList<Part>()
        while (!cursor.isAtEnd()) {
            require(parts.size < maxParts) { "UMP response contains too many parts" }
            val type = cursor.readUmpInt()
            val size = cursor.readUmpInt()
            require(size <= maxPartBytes) { "UMP part exceeds configured size limit" }
            parts += Part(type, cursor.readBytes(size))
        }
        return parts
    }

    /**
     * Reads one framed UMP part from a stream. Returns null only when EOF occurs
     * between parts; EOF inside an integer or payload is treated as truncation.
     */
    fun readNext(
        input: InputStream,
        maxPartBytes: Int = DEFAULT_MAX_PART_BYTES
    ): Part? {
        require(maxPartBytes > 0) { "maxPartBytes must be positive" }
        val type = readUmpInt(input, allowCleanEof = true) ?: return null
        val size = readUmpInt(input, allowCleanEof = false)
            ?: error("Missing UMP part size")
        require(size <= maxPartBytes) { "UMP part exceeds configured size limit" }
        val payload = ByteArray(size)
        var offset = 0
        while (offset < size) {
            val count = input.read(payload, offset, size - offset)
            if (count < 0) error("Unexpected end of UMP payload")
            if (count == 0) {
                val next = input.read()
                if (next < 0) error("Unexpected end of UMP payload")
                payload[offset++] = next.toByte()
            } else offset += count
        }
        return Part(type, payload)
    }

    fun readAll(
        input: InputStream,
        maxPartBytes: Int = DEFAULT_MAX_PART_BYTES,
        maxParts: Int = DEFAULT_MAX_PARTS
    ): List<Part> {
        require(maxParts > 0) { "maxParts must be positive" }
        val parts = ArrayList<Part>()
        while (true) {
            val part = readNext(input, maxPartBytes) ?: break
            require(parts.size < maxParts) { "UMP response contains too many parts" }
            parts += part
        }
        return parts
    }

    private fun readUmpInt(input: InputStream, allowCleanEof: Boolean): Int? {
        val first = input.read()
        if (first < 0) {
            if (allowCleanEof) return null
            error("Unexpected end of UMP integer")
        }
        val value = when {
            first < 128 -> first.toLong()
            first < 192 -> (first and 0x3f) + 64L * readRequiredByte(input)
            first < 224 -> (first and 0x1f) + 32L *
                (readRequiredByte(input).toLong() + 256L * readRequiredByte(input))
            first < 240 -> (first and 0x0f) + 16L *
                (readRequiredByte(input).toLong() + 256L *
                    (readRequiredByte(input) + 256L * readRequiredByte(input)))
            else -> readRequiredByte(input).toLong() + 256L *
                (readRequiredByte(input) + 256L *
                    (readRequiredByte(input) + 256L * readRequiredByte(input)))
        }
        require(value in 0..Int.MAX_VALUE.toLong()) { "UMP integer is out of range" }
        return value.toInt()
    }

    private fun readRequiredByte(input: InputStream): Int =
        input.read().takeIf { it >= 0 } ?: error("Unexpected end of UMP integer")

    /** Encodes one UMP integer; useful for deterministic protocol fixtures. */
    fun encodeInteger(value: Int): ByteArray {
        require(value >= 0) { "UMP integer cannot be negative" }
        val out = ByteArrayOutputStream(5)
        when {
            value < 128 -> out.write(value)
            value < 16_384 -> {
                out.write((value ushr 0).and(0x3f) or 0x80)
                out.write(value ushr 6)
            }
            value < 2_097_152 -> {
                out.write((value and 0x1f) or 0xc0)
                out.write(value ushr 5)
                out.write(value ushr 13)
            }
            value < 268_435_456 -> {
                out.write((value and 0x0f) or 0xe0)
                out.write(value ushr 4)
                out.write(value ushr 12)
                out.write(value ushr 20)
            }
            else -> {
                out.write(0xf0)
                out.write(value)
                out.write(value ushr 8)
                out.write(value ushr 16)
                out.write(value ushr 24)
            }
        }
        return out.toByteArray()
    }

    private class Cursor(private val data: ByteArray) {
        private var offset = 0
        fun isAtEnd(): Boolean = offset == data.size

        fun readUmpInt(): Int {
            val first = readByte()
            val value = when {
                first < 128 -> first.toLong()
                first < 192 -> ((first and 0x3f) + 64L * readByte()).toLong()
                first < 224 -> (first and 0x1f) + 32L *
                    (readByte().toLong() + 256L * readByte())
                first < 240 -> (first and 0x0f) + 16L *
                    (readByte().toLong() + 256L * (readByte() + 256L * readByte()))
                else -> readByte().toLong() + 256L *
                    (readByte() + 256L * (readByte() + 256L * readByte()))
            }
            require(value in 0..Int.MAX_VALUE.toLong()) { "UMP integer is out of range" }
            return value.toInt()
        }

        fun readBytes(length: Int): ByteArray {
            require(length >= 0 && length <= data.size - offset) {
                "Unexpected end of UMP payload"
            }
            return data.copyOfRange(offset, offset + length).also { offset += length }
        }

        private fun readByte(): Int {
            require(offset < data.size) { "Unexpected end of UMP integer" }
            return data[offset++].toInt() and 0xff
        }
    }

    const val DEFAULT_MAX_PART_BYTES = 64 * 1024 * 1024
    const val DEFAULT_MAX_PARTS = 4096
}
