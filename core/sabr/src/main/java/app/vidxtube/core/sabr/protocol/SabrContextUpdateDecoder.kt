package app.vidxtube.core.sabr.protocol

/** SABR context update metadata. Opaque value bytes are copied and never logged. */
data class SabrContextUpdate(
    val type: Int? = null,
    val scope: Int? = null,
    val value: ByteArray? = null,
    val sendByDefault: Boolean? = null,
    val writePolicy: Int? = null
)

/** Bounded decoder for video_streaming.SabrContextUpdate (UMP part 57). */
object SabrContextUpdateDecoder {
    const val DEFAULT_MAX_PAYLOAD_BYTES = 256 * 1024

    fun decode(payload: ByteArray, maxPayloadBytes: Int = DEFAULT_MAX_PAYLOAD_BYTES): SabrContextUpdate {
        require(maxPayloadBytes >= 0) { "maxPayloadBytes must not be negative" }
        require(payload.size <= maxPayloadBytes) { "SABR context update exceeds configured limit" }
        val reader = Reader(payload)
        var type: Int? = null
        var scope: Int? = null
        var value: ByteArray? = null
        var sendByDefault: Boolean? = null
        var writePolicy: Int? = null
        while (!reader.exhausted()) {
            val tag = reader.varint()
            require(tag in 1..Int.MAX_VALUE.toLong()) { "Invalid SABR context update field tag" }
            val field = (tag ushr 3).toInt()
            val wire = (tag and 7).toInt()
            when (field) {
                1 -> { reader.requireWire(wire, 0); type = reader.int32() }
                2 -> { reader.requireWire(wire, 0); scope = reader.int32() }
                3 -> { reader.requireWire(wire, 2); value = reader.bytes() }
                4 -> {
                    reader.requireWire(wire, 0)
                    val flag = reader.varint()
                    require(flag == 0L || flag == 1L) { "Invalid SABR context sendByDefault boolean" }
                    sendByDefault = flag == 1L
                }
                5 -> { reader.requireWire(wire, 0); writePolicy = reader.int32() }
                else -> reader.skip(wire)
            }
        }
        return SabrContextUpdate(type, scope, value?.copyOf(), sendByDefault, writePolicy)
    }

    private class Reader(private val bytes: ByteArray) {
        private var offset = 0
        fun exhausted() = offset == bytes.size
        fun varint(): Long {
            var result = 0L
            for (index in 0 until 10) {
                require(offset < bytes.size) { "Truncated protobuf varint" }
                val next = bytes[offset++].toInt() and 0xff
                if (index == 9) require(next <= 1) { "Protobuf varint exceeds 64 bits" }
                result = result or ((next and 0x7f).toLong() shl (index * 7))
                if ((next and 0x80) == 0) return result
            }
            throw IllegalArgumentException("Malformed protobuf varint")
        }
        fun int32(): Int {
            val raw = varint()
            require(raw <= Int.MAX_VALUE.toLong()) { "SABR context int32 value out of range" }
            return raw.toInt()
        }
        fun requireWire(actual: Int, expected: Int) {
            require(actual == expected) { "Unexpected protobuf wire type $actual; expected $expected" }
        }
        fun bytes(): ByteArray {
            val length = varint()
            require(length in 0..(bytes.size - offset).toLong()) { "Truncated protobuf length-delimited field" }
            return bytes.copyOfRange(offset, offset + length.toInt()).also { offset += length.toInt() }
        }
        fun skip(wire: Int) {
            when (wire) {
                0 -> varint()
                1 -> advance(8)
                2 -> {
                    val length = varint()
                    require(length in 0..(bytes.size - offset).toLong()) { "Truncated protobuf length-delimited field" }
                    offset += length.toInt()
                }
                5 -> advance(4)
                else -> throw IllegalArgumentException("Unsupported protobuf wire type $wire")
            }
        }
        private fun advance(count: Int) {
            require(count <= bytes.size - offset) { "Truncated protobuf fixed-width field" }
            offset += count
        }
    }
}
