package app.vidxtube.core.network

/**
 * Incremental reader for UMP's type/length/payload framing.
 *
 * The framing integers use UMP's custom 1–5 byte encoding (not protobuf varints).
 * Payloads remain opaque: protocol-specific protobuf decoding belongs to a
 * separately versioned layer. Unknown part types are intentionally preserved.
 */
data class UmpPart(val type: Int, val payload: ByteArray)

class UmpFrameReader(
    private val maxPartBytes: Int = DEFAULT_MAX_PART_BYTES,
    private val maxBufferedBytes: Int = maxPartBytes + MAX_HEADER_BYTES
) {
    private var pending = ByteArray(0)

    init {
        require(maxPartBytes >= 0) { "maxPartBytes must not be negative" }
        require(maxBufferedBytes >= maxPartBytes + MAX_HEADER_BYTES) {
            "maxBufferedBytes must allow one maximum-sized part and its header"
        }
    }

    /**
     * Adds a network chunk and returns all complete parts now available.
     *
     * Large chunks are consumed incrementally: the configured buffer bounds
     * retained incomplete data, not the size of the caller's input array.
     */
    @Synchronized
    fun feed(chunk: ByteArray): List<UmpPart> {
        if (chunk.isEmpty()) return emptyList()

        val parts = ArrayList<UmpPart>()
        var offset = 0
        while (offset < chunk.size) {
            val available = maxBufferedBytes - pending.size
            if (available == 0) {
                val before = pending.size
                parts += drainCompleteParts()
                check(pending.size < before) {
                    "UMP buffered data exceeds configured limit"
                }
                continue
            }

            val count = minOf(available, chunk.size - offset)
            val combined = ByteArray(pending.size + count)
            pending.copyInto(combined)
            chunk.copyInto(combined, pending.size, offset, offset + count)
            pending = combined
            offset += count
            parts += drainCompleteParts()
        }
        return parts
    }

    /** Call when the HTTP response ends; partial frames are a protocol error. */
    @Synchronized
    fun finish() {
        check(pending.isEmpty()) { "UMP response ended with an incomplete frame" }
    }

    @Synchronized
    fun reset() {
        pending = ByteArray(0)
    }

    @Synchronized
    fun bufferedByteCount(): Int = pending.size

    private fun drainCompleteParts(): List<UmpPart> {
        val parts = ArrayList<UmpPart>()
        var cursor = 0
        while (cursor < pending.size) {
            val type = decodeUmpInt(pending, cursor) ?: break
            val size = decodeUmpInt(pending, type.nextOffset) ?: break
            require(type.value >= 0) { "UMP part type exceeds supported integer range" }
            require(size.value >= 0 && size.value <= maxPartBytes) {
                "UMP part payload exceeds configured limit"
            }
            val payloadStart = size.nextOffset
            val payloadEndLong = payloadStart.toLong() + size.value.toLong()
            require(payloadEndLong - cursor.toLong() <= maxBufferedBytes.toLong()) {
                "UMP frame exceeds configured buffer limit"
            }
            if (payloadEndLong > pending.size.toLong()) break

            val payloadEnd = payloadEndLong.toInt()
            parts += UmpPart(type.value, pending.copyOfRange(payloadStart, payloadEnd))
            cursor = payloadEnd
        }
        pending = pending.copyOfRange(cursor, pending.size)
        return parts
    }

    private data class DecodedInt(val value: Int, val nextOffset: Int)

    private fun decodeUmpInt(bytes: ByteArray, start: Int): DecodedInt? {
        if (start >= bytes.size) return null
        val first = bytes[start].toInt() and 0xff
        val count = when {
            first < 0x80 -> 1
            first < 0xc0 -> 2
            first < 0xe0 -> 3
            first < 0xf0 -> 4
            else -> 5
        }
        if (bytes.size - start < count) return null

        val value = when (count) {
            1 -> first
            2 -> (first and 0x3f) or ((bytes[start + 1].toInt() and 0xff) shl 6)
            3 -> (first and 0x1f) or
                ((bytes[start + 1].toInt() and 0xff) shl 5) or
                ((bytes[start + 2].toInt() and 0xff) shl 13)
            4 -> (first and 0x0f) or
                ((bytes[start + 1].toInt() and 0xff) shl 4) or
                ((bytes[start + 2].toInt() and 0xff) shl 12) or
                ((bytes[start + 3].toInt() and 0xff) shl 20)
            else -> {
                val unsigned = (bytes[start + 1].toLong() and 0xffL) or
                    ((bytes[start + 2].toLong() and 0xffL) shl 8) or
                    ((bytes[start + 3].toLong() and 0xffL) shl 16) or
                    ((bytes[start + 4].toLong() and 0xffL) shl 24)
                if (unsigned > Int.MAX_VALUE) {
                    throw IllegalArgumentException("UMP integer exceeds supported range")
                }
                unsigned.toInt()
            }
        }
        return DecodedInt(value, start + count)
    }

    companion object {
        const val DEFAULT_MAX_PART_BYTES = 8 * 1024 * 1024
        private const val MAX_HEADER_BYTES = 10
    }
}
