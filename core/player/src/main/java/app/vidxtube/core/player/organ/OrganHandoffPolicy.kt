package app.vidxtube.core.player.organ

/**
 * Defines when the currently playing organ must yield the shared Media3 session
 * before a morph. The app intentionally keeps one playback service/player.
 */
object OrganHandoffPolicy {
    fun shouldPauseSource(
        source: MediaOrgan,
        destination: MediaOrgan,
        sourceIsAudioOnly: Boolean,
        sourceWasPlaying: Boolean
    ): Boolean {
        if (!sourceWasPlaying || source == destination) return false
        return when (source) {
            MediaOrgan.VIDXLY -> destination == MediaOrgan.SWARLYX && !sourceIsAudioOnly
            MediaOrgan.SWARLYX -> destination == MediaOrgan.VIDXLY && sourceIsAudioOnly
        }
    }

    fun pausesVideoForMusicMorph(
        source: MediaOrgan,
        destination: MediaOrgan,
        sourceIsAudioOnly: Boolean,
        sourceWasPlaying: Boolean
    ): Boolean = source == MediaOrgan.VIDXLY && destination == MediaOrgan.SWARLYX &&
        shouldPauseSource(source, destination, sourceIsAudioOnly, sourceWasPlaying)
}
