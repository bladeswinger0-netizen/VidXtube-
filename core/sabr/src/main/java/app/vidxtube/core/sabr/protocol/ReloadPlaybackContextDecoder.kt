package app.vidxtube.core.sabr.protocol

import java.nio.ByteBuffer
import java.nio.charset.CodingErrorAction

/**
 * Wire schema:
 * ReloadPlaybackContext { optional ReloadPlaybackParams reload_playback_params = 1; }
 * ReloadPlaybackParams { optional string token = 1; }
 * The token is opaque player-request input and is never logged or persisted here.
 */
data class ReloadPlaybackContextMetadata(val token: String) {
    override fun toString(): String = "ReloadPlaybackContextMetadata(token=<redacted>)"
    init {
        require(token.isNotEmpty()) { "Reload playback token is empty" }
        require(token.toByteArray(Charsets.UTF_8).size <= MAX_TOKEN_BYTES) {
            "Reload playback token exceeds configured limit"
        }
    }
    companion object { const val MAX_TOKEN_BYTES = 4 * 1024 }
}

object ReloadPlaybackContextDecoder {
    const val MAX_PAYLOAD_BYTES = 8 * 1024
    fun decode(payload: ByteArray): ReloadPlaybackContextMetadata {
        require(payload.size <= MAX_PAYLOAD_BYTES) { "ReloadPlaybackContext exceeds configured limit" }
        val outer = Reader(payload)
        var nested: ByteArray? = null
        while (!outer.exhausted()) {
            val (field, wire) = outer.tag()
            when (field) {
                1 -> { outer.requireWire(wire, 2); nested = outer.bytes() }
                else -> outer.skip(wire)
            }
        }
        val params = nested ?: throw IllegalArgumentException("ReloadPlaybackContext is missing reload_playback_params")
        val inner = Reader(params)
        var token: String? = null
        while (!inner.exhausted()) {
            val (field, wire) = inner.tag()
            when (field) {
                1 -> { inner.requireWire(wire, 2); token = inner.string() }
                else -> inner.skip(wire)
            }
        }
        return ReloadPlaybackContextMetadata(token ?: throw IllegalArgumentException("ReloadPlaybackParams is missing token"))
    }

    private class Reader(private val data: ByteArray) {
        private var offset = 0
        fun exhausted() = offset == data.size
        fun tag(): Pair<Int, Int> {
            val value = varint()
            require(value in 8..Int.MAX_VALUE.toLong()) { "Invalid protobuf tag" }
            return (value ushr 3).toInt() to (value and 7).toInt()
        }
        fun bytes(): ByteArray {
            val size = varint()
            require(size in 0..(data.size - offset).toLong()) { "Truncated protobuf length-delimited field" }
            val end = offset + size.toInt()
            return data.copyOfRange(offset, end).also { offset = end }
        }
        fun string(): String = Charsets.UTF_8.newDecoder()
            .onMalformedInput(CodingErrorAction.REPORT)
            .onUnmappableCharacter(CodingErrorAction.REPORT)
            .decode(ByteBuffer.wrap(bytes())).toString()
        fun requireWire(actual: Int, expected: Int) {
            require(actual == expected) { "Unexpected protobuf wire type $actual; expected $expected" }
        }
        fun skip(wire: Int) {
            when (wire) {
                0 -> varint()
                1 -> advance(8)
                2 -> bytes()
                5 -> advance(4)
                else -> throw IllegalArgumentException("Unsupported protobuf wire type $wire")
            }
        }
        private fun varint(): Long {
            var result = 0L
            for (index in 0 until 10) {
                require(offset < data.size) { "Truncated protobuf varint" }
                val value = data[offset++].toInt() and 0xff
                if (index == 9) require(value <= 1) { "Protobuf varint exceeds 64 bits" }
                result = result or ((value and 0x7f).toLong() shl (index * 7))
                if ((value and 0x80) == 0) return result
            }
            throw IllegalArgumentException("Malformed protobuf varint")
        }
        private fun advance(count: Int) {
            require(count <= data.size - offset) { "Truncated protobuf fixed-width field" }
            offset += count
        }
    }
}
