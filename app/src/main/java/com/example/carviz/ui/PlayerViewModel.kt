package com.example.carviz.ui

import android.app.Application
import android.content.ComponentName
import android.graphics.BitmapFactory
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.core.content.ContextCompat
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.Player
import androidx.media3.session.MediaController
import androidx.media3.session.SessionToken
import com.example.carviz.AudioTrack
import com.example.carviz.Library
import com.example.carviz.PlaybackService
import com.google.common.util.concurrent.ListenableFuture
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

data class PlayerUiState(
    val hasAudioPermission: Boolean = false,
    val isConnected: Boolean = false,
    val tracks: List<AudioTrack> = emptyList(),
    val isPlaying: Boolean = false,
    val currentMediaId: String? = null,
    val currentTitle: String? = null,
    val currentArtist: String? = null,
    val artworkBitmap: ImageBitmap? = null,
    val positionMs: Long = 0L,
    val durationMs: Long = 0L,
    val hasPrevious: Boolean = false,
    val hasNext: Boolean = false,
    val statusMessage: String? = null,
)

class PlayerViewModel(application: Application) : AndroidViewModel(application) {
    private val _uiState = MutableStateFlow(PlayerUiState())
    val uiState: StateFlow<PlayerUiState> = _uiState.asStateFlow()

    private var controllerFuture: ListenableFuture<MediaController>? = null
    private var controller: MediaController? = null
    private var progressJob: Job? = null
    private var lastArtworkBytes: ByteArray? = null

    private val playerListener = object : Player.Listener {
        override fun onIsPlayingChanged(isPlaying: Boolean) {
            syncFromPlayer()
            if (isPlaying) startProgressTicker() else stopProgressTicker()
        }

        override fun onMediaMetadataChanged(mediaMetadata: MediaMetadata) {
            syncFromPlayer()
        }

        override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
            syncFromPlayer()
        }

        override fun onPlaybackStateChanged(playbackState: Int) {
            syncFromPlayer()
        }

        override fun onAvailableCommandsChanged(availableCommands: Player.Commands) {
            syncFromPlayer()
        }
    }

    fun connectController() {
        if (controllerFuture != null) return
        val context = getApplication<Application>()
        val token = SessionToken(context, ComponentName(context, PlaybackService::class.java))
        val pending = MediaController.Builder(context, token).buildAsync()
        controllerFuture = pending
        pending.addListener({
            if (!pending.isCancelled) {
                runCatching { pending.get() }.onSuccess { mc ->
                    controller = mc
                    mc.addListener(playerListener)
                    _uiState.update { it.copy(isConnected = true) }
                    syncFromPlayer()
                    if (mc.isPlaying) startProgressTicker()
                }
            }
        }, ContextCompat.getMainExecutor(context))
    }

    fun disconnectController() {
        stopProgressTicker()
        controller?.removeListener(playerListener)
        controller = null
        controllerFuture?.let { MediaController.releaseFuture(it) }
        controllerFuture = null
        _uiState.update { it.copy(isConnected = false) }
    }

    fun onPermissionStatusChanged(granted: Boolean) {
        _uiState.update { it.copy(hasAudioPermission = granted) }
        if (granted) {
            refreshLibrary()
        } else {
            _uiState.update { it.copy(tracks = emptyList()) }
        }
    }

    fun refreshLibrary() {
        if (!_uiState.value.hasAudioPermission) return
        val context = getApplication<Application>()
        viewModelScope.launch(Dispatchers.IO) {
            val songs = Library.tracks(context)
            _uiState.update { it.copy(tracks = songs) }
        }
    }

    fun playAll(noMusicMessage: String) {
        if (!_uiState.value.hasAudioPermission) return
        val mc = controller ?: return
        val context = getApplication<Application>()
        viewModelScope.launch(Dispatchers.IO) {
            val songs = Library.tracks(context)
            _uiState.update { it.copy(tracks = songs) }
            val first = songs.firstOrNull()
            if (first == null) {
                _uiState.update { it.copy(statusMessage = noMusicMessage) }
                return@launch
            }
            viewModelScope.launch(Dispatchers.Main) {
                mc.setMediaItem(MediaItem.Builder().setMediaId(first.id).build())
                mc.prepare()
                mc.play()
            }
        }
    }

    fun playTrack(mediaId: String) {
        val mc = controller ?: return
        mc.setMediaItem(MediaItem.Builder().setMediaId(mediaId).build())
        mc.prepare()
        mc.play()
    }

    fun togglePlayPause() {
        val mc = controller ?: return
        if (mc.isPlaying) {
            mc.pause()
        } else if (mc.currentMediaItem != null) {
            mc.play()
        } else {
            val first = _uiState.value.tracks.firstOrNull()
            if (first != null) {
                playTrack(first.id)
            }
        }
    }

    fun skipToPrevious() {
        controller?.seekToPreviousMediaItem()
    }

    fun skipToNext() {
        controller?.seekToNextMediaItem()
    }

    fun seekTo(positionMs: Long) {
        val mc = controller ?: return
        mc.seekTo(positionMs.coerceAtLeast(0L))
        _uiState.update { it.copy(positionMs = positionMs.coerceAtLeast(0L)) }
    }

    fun consumeStatusMessage() {
        _uiState.update { it.copy(statusMessage = null) }
    }

    private fun syncFromPlayer() {
        val mc = controller ?: return
        val item = mc.currentMediaItem
        val metadata = item?.mediaMetadata ?: mc.mediaMetadata
        val artBytes = metadata.artworkData
        val decodedArt = if (artBytes != null && !artBytes.contentEquals(lastArtworkBytes)) {
            lastArtworkBytes = artBytes
            BitmapFactory.decodeByteArray(artBytes, 0, artBytes.size)?.asImageBitmap()
        } else if (artBytes == null) {
            lastArtworkBytes = null
            null
        } else {
            _uiState.value.artworkBitmap
        }
        val duration = mc.duration.takeIf { it > 0L } ?: (metadata.durationMs ?: 0L)
        _uiState.update { state ->
            state.copy(
                isPlaying = mc.isPlaying,
                currentMediaId = item?.mediaId,
                currentTitle = metadata.title?.toString()?.takeIf { it.isNotBlank() },
                currentArtist = metadata.artist?.toString()?.takeIf { it.isNotBlank() },
                artworkBitmap = decodedArt,
                positionMs = mc.currentPosition.coerceAtLeast(0L),
                durationMs = duration.coerceAtLeast(0L),
                hasPrevious = mc.hasPreviousMediaItem(),
                hasNext = mc.hasNextMediaItem(),
            )
        }
    }

    private fun startProgressTicker() {
        if (progressJob?.isActive == true) return
        progressJob = viewModelScope.launch {
            while (isActive) {
                val mc = controller
                if (mc != null) {
                    val dur = mc.duration.takeIf { it > 0L } ?: _uiState.value.durationMs
                    _uiState.update {
                        it.copy(
                            positionMs = mc.currentPosition.coerceAtLeast(0L),
                            durationMs = dur.coerceAtLeast(0L),
                        )
                    }
                }
                delay(250L)
            }
        }
    }

    private fun stopProgressTicker() {
        progressJob?.cancel()
        progressJob = null
    }

    override fun onCleared() {
        disconnectController()
        super.onCleared()
    }
}
