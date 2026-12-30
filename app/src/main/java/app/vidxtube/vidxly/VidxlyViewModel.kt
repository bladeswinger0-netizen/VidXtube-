package app.vidxtube.vidxly

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.media3.session.MediaController
import app.vidxtube.core.database.VidxlyVaultDao
import app.vidxtube.core.database.WatchHistoryEntity
import app.vidxtube.core.model.StreamVariant
import app.vidxtube.core.model.Video
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.stateIn

/** VidxLY-only state holder: selected video, adaptive renditions, player surface and watch history. */
class VidxlyViewModel(
    @Suppress("unused") private val appContext: Context,
    private val dao: VidxlyVaultDao,
    initialVideo: Video?
) : ViewModel() {
    private val _selectedVideo = MutableStateFlow(initialVideo)
    val selectedVideo: StateFlow<Video?> = _selectedVideo.asStateFlow()

    private val _adaptiveStreams = MutableStateFlow<List<StreamVariant>>(emptyList())
    val adaptiveStreams: StateFlow<List<StreamVariant>> = _adaptiveStreams.asStateFlow()

    private val _playerSurface = MutableStateFlow<MediaController?>(null)
    val playerSurface: StateFlow<MediaController?> = _playerSurface.asStateFlow()

    val watchHistory: StateFlow<List<WatchHistoryEntity>> = dao.observeHistory()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000L), emptyList())

    fun selectVideo(video: Video?) { _selectedVideo.value = video }
    fun updateAdaptiveStreams(streams: List<StreamVariant>) { _adaptiveStreams.value = streams.toList() }
    fun attachPlayerSurface(controller: MediaController?) { _playerSurface.value = controller }

    class Factory(
        private val context: Context,
        private val dao: VidxlyVaultDao,
        private val initialVideo: Video?
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            require(modelClass.isAssignableFrom(VidxlyViewModel::class.java))
            return VidxlyViewModel(context.applicationContext, dao, initialVideo) as T
        }
    }
}
