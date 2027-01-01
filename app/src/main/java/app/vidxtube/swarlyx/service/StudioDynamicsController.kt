package app.vidxtube.swarlyx.service

import android.media.audiofx.DynamicsProcessing
import android.os.Build
import androidx.annotation.RequiresApi

/**
 * Optional Swarlyx-only dynamics stage bound to the service player's audio session.
 * The existing AudioEngineEffects Virtualizer remains the stereo-stage enhancer;
 * this adds conservative multiband compression and peak limiting.
 */
internal class StudioDynamicsController(audioSessionId: Int) {
    private var processor: DynamicsProcessing? = null

    init {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P && audioSessionId > 0) {
            runCatching {
                val mbc = DynamicsProcessing.Mbc(true, true, 4).apply {
                    setBand(0, band(120f, 2.2f, -24f, 10f, 120f))
                    setBand(1, band(500f, 2.0f, -22f, 12f, 140f))
                    setBand(2, band(3_200f, 1.8f, -20f, 8f, 110f))
                    setBand(3, band(18_000f, 1.5f, -18f, 5f, 90f))
                }
                val limiter = DynamicsProcessing.Limiter(
                    true, true, 0, 1.0f, 40.0f, 4.0f, -0.5f, 0.0f
                )
                val config = DynamicsProcessing.Config.Builder(
                    DynamicsProcessing.VARIANT_FAVOR_FREQUENCY_RESOLUTION,
                    2, false, 0, true, 4, false, 0, true
                ).setMbcAllChannelsTo(mbc)
                    .setLimiterAllChannelsTo(limiter)
                    .build()
                processor = DynamicsProcessing(0, audioSessionId, config).apply { enabled = true }
            }
        }
    }

    @RequiresApi(Build.VERSION_CODES.P)
    private fun band(
        cutoffHz: Float, ratio: Float, thresholdDb: Float,
        attackMs: Float, releaseMs: Float
    ) = DynamicsProcessing.MbcBand(
        true, cutoffHz, attackMs, releaseMs, ratio, thresholdDb,
        4.0f, -90.0f, 1.0f, 0.0f, 0.0f
    )

    fun release() {
        runCatching { processor?.enabled = false }
        runCatching { processor?.release() }
        processor = null
    }
}
