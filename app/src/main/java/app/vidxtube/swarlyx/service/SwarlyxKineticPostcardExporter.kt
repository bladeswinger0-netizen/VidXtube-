package app.vidxtube.swarlyx.service

import android.content.Context
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Shader
import android.media.MediaCodec
import android.media.MediaCodecInfo
import android.media.MediaFormat
import android.media.MediaMuxer
import android.view.Surface
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import java.io.File
import kotlin.coroutines.coroutineContext
import kotlin.math.sin

/** Six-second 60-fps MP4 postcard renderer; it only renders caller-supplied lyric text. */
internal class SwarlyxKineticPostcardExporter(private val context: Context) {
    suspend fun export(title: String, artist: String, lyricLines: List<String>,
        output: File = File(context.cacheDir, "swarlyx-lyric-postcard.mp4")): File = withContext(Dispatchers.IO) {
        val lines = lyricLines.asSequence().map(String::trim).filter(String::isNotBlank).take(4).toList()
        require(lines.isNotEmpty()) { "At least one lyric line is required." }
        require(output.parentFile?.exists() == true || output.parentFile?.mkdirs() == true) {
            "Unable to create the export directory."
        }
        output.delete()
        val width = 720; val height = 1280; val fps = 60; val frames = fps * 6
        val format = MediaFormat.createVideoFormat(MediaFormat.MIMETYPE_VIDEO_AVC, width, height).apply {
            setInteger(MediaFormat.KEY_COLOR_FORMAT, MediaCodecInfo.CodecCapabilities.COLOR_FormatSurface)
            setInteger(MediaFormat.KEY_BIT_RATE, 4_000_000)
            setInteger(MediaFormat.KEY_FRAME_RATE, fps)
            setInteger(MediaFormat.KEY_I_FRAME_INTERVAL, 1)
        }
        var codec: MediaCodec? = null; var surface: Surface? = null; var muxer: MediaMuxer? = null
        var started = false; var track = -1
        try {
            codec = MediaCodec.createEncoderByType(MediaFormat.MIMETYPE_VIDEO_AVC)
            codec.configure(format, null, null, MediaCodec.CONFIGURE_FLAG_ENCODE)
            surface = codec.createInputSurface()
            muxer = MediaMuxer(output.absolutePath, MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4)
            codec.start()
            val info = MediaCodec.BufferInfo()
            var ended = false
            repeat(frames) { frame ->
                coroutineContext.ensureActive()
                val canvas = surface.lockCanvas(null)
                try { drawFrame(canvas, width, height, title, artist, lines, frame, frames) }
                finally { surface.unlockCanvasAndPost(canvas) }
                val state = drain(codec, muxer, info, false, started, track)
                started = state.first; track = state.second; ended = state.third
            }
            codec.signalEndOfInputStream()
            var attempts = 0
            while (!ended && attempts++ < 200) {
                coroutineContext.ensureActive()
                val state = drain(codec, muxer, info, true, started, track)
                started = state.first; track = state.second; ended = state.third
            }
            check(ended && started) { "The encoder did not finish a valid MP4 stream." }
            output
        } catch (failure: Throwable) {
            output.delete()
            throw failure
        } finally {
            runCatching { codec?.stop() }; runCatching { codec?.release() }
            runCatching { surface?.release() }
            if (started) runCatching { muxer?.stop() }
            runCatching { muxer?.release() }
        }
    }

    private fun drain(codec: MediaCodec, muxer: MediaMuxer, info: MediaCodec.BufferInfo,
        wait: Boolean, wasStarted: Boolean, oldTrack: Int): Triple<Boolean, Int, Boolean> {
        var started = wasStarted; var track = oldTrack; var ended = false; var count = 0
        while (count++ < if (wait) 100 else 6) {
            when (val index = codec.dequeueOutputBuffer(info, if (wait) 10_000L else 0L)) {
                MediaCodec.INFO_TRY_AGAIN_LATER -> if (!wait) break
                MediaCodec.INFO_OUTPUT_FORMAT_CHANGED -> {
                    check(!started) { "Encoder output format changed more than once." }
                    track = muxer.addTrack(codec.outputFormat); muxer.start(); started = true
                }
                else -> if (index >= 0) {
                    val buffer = codec.getOutputBuffer(index)
                    if (buffer != null && info.size > 0 && started &&
                        info.flags and MediaCodec.BUFFER_FLAG_CODEC_CONFIG == 0) {
                        buffer.position(info.offset); buffer.limit(info.offset + info.size)
                        muxer.writeSampleData(track, buffer, info)
                    }
                    ended = info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM != 0
                    codec.releaseOutputBuffer(index, false)
                    if (ended) break
                }
            }
        }
        return Triple(started, track, ended)
    }

    private fun drawFrame(canvas: Canvas, w: Int, h: Int, title: String, artist: String,
        lines: List<String>, frame: Int, total: Int) {
        val progress = frame.toFloat() / total
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply { textAlign = Paint.Align.CENTER }
        paint.shader = LinearGradient(0f, 0f, w.toFloat(), h.toFloat(),
            intArrayOf(0xFF160D2A.toInt(), 0xFF071B2A.toInt(), 0xFF24102D.toInt()), null, Shader.TileMode.CLAMP)
        canvas.drawRect(0f, 0f, w.toFloat(), h.toFloat(), paint); paint.shader = null
        val pulse = (0.5 + 0.5 * sin(progress * Math.PI * 4.0)).toFloat()
        paint.color = 0x3349D9FF; canvas.drawCircle(w * .5f, h * .43f, 190f + pulse * 36f, paint)
        paint.color = 0x44C084FC; canvas.drawCircle(w * (.25f + progress * .5f), h * .54f, 110f + pulse * 28f, paint)
        paint.color = 0xFFE9C77A.toInt(); paint.textSize = 23f; canvas.drawText("SWARLYX  •  KINETIC LYRIC POSTCARD", w / 2f, 170f, paint)
        paint.color = 0xFFF8F4FF.toInt(); paint.textSize = 34f; canvas.drawText(title.take(48), w / 2f, 260f, paint)
        paint.color = 0xFFBBAFCB.toInt(); paint.textSize = 24f; canvas.drawText(artist.take(52), w / 2f, 302f, paint)
        val active = (progress * lines.size).toInt().coerceIn(0, lines.lastIndex)
        lines.forEachIndexed { index, line ->
            val distance = index - active
            paint.color = if (distance == 0) 0xFFFFFFFF.toInt() else 0x88D9D1E8.toInt()
            paint.alpha = if (distance == 0) 255 else (125 - kotlin.math.abs(distance) * 22).coerceIn(48, 125)
            paint.textSize = if (distance == 0) 38f else 29f
            canvas.drawText(line.take(42), w / 2f, h * .48f + distance * 76f, paint)
        }
        paint.alpha = 255; paint.color = 0x66FFFFFF
        canvas.drawRoundRect(RectF(92f, h - 142f, w - 92f, h - 136f), 3f, 3f, paint)
        paint.color = 0xFFE9C77A.toInt()
        canvas.drawRoundRect(RectF(92f, h - 142f, 92f + (w - 184f) * progress, h - 136f), 3f, 3f, paint)
        paint.color = 0xFFBBAFCB.toInt(); paint.textSize = 18f
        canvas.drawText("A moment in sound", w / 2f, h - 88f, paint)
    }
}
