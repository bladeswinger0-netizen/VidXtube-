package app.vidxtube.core.sabr.protocol

import java.io.ByteArrayOutputStream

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
