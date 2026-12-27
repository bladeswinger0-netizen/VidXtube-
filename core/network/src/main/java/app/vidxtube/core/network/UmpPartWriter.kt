package app.vidxtube.core.network

import java.io.ByteArrayOutputStream

/**
 * Encodes UMP type/length/payload frames.
 *
 * UMP framing integers use the protocol's compact 1–5 byte encoding; they are
 * not protobuf varints. This writes only the outer frame, not SABR request protobufs.
 */
object UmpPartWriter {
    const val DEFAULT_MAX_PART_BYTES = 8 * 1024 * 1024
    const val DEFAULT_MAX_TOTAL_BYTES = 32 * 1024 * 1024

    fun encode(part: UmpPart, maxPartBytes: Int = DEFAULT_MAX_PART_BYTES): ByteArray {
        require(part.type >= 0) { "UMP part type cannot be negative" }
        require(maxPartBytes >= 0) { "maxPartBytes cannot be negative" }
        require(part.payload.size <= maxPartBytes) { "UMP part exceeds configured size limit" }
        val output = ByteArrayOutputStream(part.payload.size + 10)
        writeInteger(output, part.type)
        writeInteger(output, part.payload.size)
        output.write(part.payload)
        return output.toByteArray()
    }

    fun encodeAll(
        parts: Iterable<UmpPart>,
        maxPartBytes: Int = DEFAULT_MAX_PART_BYTES,
        maxTotalBytes: Int = DEFAULT_MAX_TOTAL_BYTES
    ): ByteArray {
        require(maxTotalBytes >= 0) { "maxTotalBytes cannot be negative" }
        val output = ByteArrayOutputStream()
        for (part in parts) {
            val encoded = encode(part, maxPartBytes)
            require(encoded.size <= maxTotalBytes - output.size()) {
                "Encoded UMP message exceeds configured size limit"
            }
            output.write(encoded)
        }
        return output.toByteArray()
    }

    private fun writeInteger(output: ByteArrayOutputStream, value: Int) {
        when {
            value < 128 -> output.write(value)
            value < 16_384 -> {
                output.write((value and 0x3f) or 0x80)
                output.write(value ushr 6)
            }
            value < 2_097_152 -> {
                output.write((value and 0x1f) or 0xc0)
                output.write(value ushr 5)
                output.write(value ushr 13)
            }
            value < 268_435_456 -> {
                output.write((value and 0x0f) or 0xe0)
                output.write(value ushr 4)
                output.write(value ushr 12)
                output.write(value ushr 20)
            }
            else -> {
                output.write(0xf0)
                output.write(value)
                output.write(value ushr 8)
                output.write(value ushr 16)
                output.write(value ushr 24)
            }
        }
    }
}
