package com.example.carviz

import android.content.Context
import android.os.Handler
import android.os.Looper
import androidx.annotation.OptIn
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.DefaultRenderersFactory
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.audio.AudioSink
import androidx.media3.exoplayer.audio.DefaultAudioSink
import androidx.media3.exoplayer.audio.TeeAudioProcessor
import androidx.media3.session.LibraryResult
import androidx.media3.session.MediaLibraryService
import androidx.media3.session.MediaLibraryService.LibraryParams
import androidx.media3.session.MediaLibraryService.MediaLibrarySession
import androidx.media3.session.MediaSession
import com.google.common.collect.ImmutableList
import com.google.common.util.concurrent.Futures
import com.google.common.util.concurrent.ListenableFuture
import com.google.common.util.concurrent.MoreExecutors
import java.util.concurrent.Callable
import java.util.concurrent.Executors

private const val FRAME_MS = 160L        // artwork refresh interval for smooth fading bars
private const val AUDIO_DELAY_MS = 400L  // raise or lower to line the bars up with the sound
private const val QUEUE_LIMIT = 50       // the queue is re-sent on every frame, so keep it short

@OptIn(UnstableApi::class)
class PlaybackService : MediaLibraryService() {
    private lateinit var player: ExoPlayer
    private var session: MediaLibrarySession? = null
    private val spectrum = Spectrum()
    private val renderer = ArtRenderer()
    private val handler = Handler(Looper.getMainLooper())
    private val io = MoreExecutors.listeningDecorator(Executors.newSingleThreadExecutor())
    private var paintedId: String? = null

    private val tick = object : Runnable {
        override fun run() {
            paint()
            handler.postDelayed(this, FRAME_MS)
        }
    }

    override fun onCreate() {
        super.onCreate()
        val renderers = object : DefaultRenderersFactory(this) {
            override fun buildAudioSink(
                context: Context,
                enableFloatOutput: Boolean,
                enableAudioOutputPlaybackParams: Boolean,
            ): AudioSink = DefaultAudioSink.Builder(context)
                .setAudioProcessors(arrayOf(TeeAudioProcessor(spectrum)))
                .build()
        }
        player = ExoPlayer.Builder(this, renderers)
            .setAudioAttributes(
                AudioAttributes.Builder()
                    .setUsage(C.USAGE_MEDIA)
                    .setContentType(C.AUDIO_CONTENT_TYPE_MUSIC)
                    .build(),
                /* handleAudioFocus = */ true,
            )
            .setHandleAudioBecomingNoisy(true)
            .setWakeMode(C.WAKE_MODE_LOCAL)
            .build()

        player.addListener(object : Player.Listener {
            override fun onIsPlayingChanged(isPlaying: Boolean) {
                handler.removeCallbacks(tick)
                if (isPlaying) handler.post(tick)
            }

            override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
                renderer.reset()
                handler.post { clearOldFrames() }
            }
        })

        session = MediaLibrarySession.Builder(this, player, Callbacks())
            .setBitmapLoader(SyncBitmapLoader(this))
            .build()
    }

    /** Puts the newest visualizer frame into the current song's album art. */
    private fun paint() {
        val item = player.currentMediaItem ?: return
        val art = renderer.render(spectrum.frame(AUDIO_DELAY_MS))
        paintedId = item.mediaId
        player.replaceMediaItem(player.currentMediaItemIndex, withArt(item, art))
    }

    /** Removes frames left on songs that are no longer current. */
    private fun clearOldFrames() {
        for (i in 0 until player.mediaItemCount) {
            val item = player.getMediaItemAt(i)
            if (i != player.currentMediaItemIndex && item.mediaMetadata.artworkData != null) {
                player.replaceMediaItem(i, withArt(item, null))
            }
        }
        if (player.currentMediaItem?.mediaId != paintedId) paintedId = null
    }

    private fun withArt(item: MediaItem, art: ByteArray?): MediaItem {
        val metadata = item.mediaMetadata.buildUpon()
            .setArtworkData(art, art?.let { MediaMetadata.PICTURE_TYPE_FRONT_COVER })
            .build()
        return item.buildUpon().setMediaMetadata(metadata).build()
    }

    override fun onGetSession(controllerInfo: MediaSession.ControllerInfo) = session

    override fun onDestroy() {
        handler.removeCallbacksAndMessages(null)
        session?.release()
        session = null
        player.release()
        io.shutdown()
        super.onDestroy()
    }

    private inner class Callbacks : MediaLibrarySession.Callback {
        override fun onGetLibraryRoot(
            session: MediaLibrarySession,
            browser: MediaSession.ControllerInfo,
            params: LibraryParams?,
        ): ListenableFuture<LibraryResult<MediaItem>> =
            Futures.immediateFuture(LibraryResult.ofItem(Library.root(), params))

        override fun onGetChildren(
            session: MediaLibrarySession,
            browser: MediaSession.ControllerInfo,
            parentId: String,
            page: Int,
            pageSize: Int,
            params: LibraryParams?,
        ): ListenableFuture<LibraryResult<ImmutableList<MediaItem>>> = io.submit(Callable {
            val all = if (parentId == Library.ROOT) Library.songs(this@PlaybackService) else emptyList()
            val from = (page.toLong() * pageSize).coerceAtMost(all.size.toLong()).toInt()
            val to = (from.toLong() + pageSize).coerceAtMost(all.size.toLong()).toInt()
            LibraryResult.ofItemList(ImmutableList.copyOf(all.subList(from, to)), params)
        })

        /** Picking one song queues the songs around it, so next and previous work. */
        override fun onSetMediaItems(
            mediaSession: MediaSession,
            controller: MediaSession.ControllerInfo,
            mediaItems: List<MediaItem>,
            startIndex: Int,
            startPositionMs: Long,
        ): ListenableFuture<MediaSession.MediaItemsWithStartPosition> = io.submit(Callable {
            val all = Library.songs(this@PlaybackService)
            check(all.isNotEmpty()) { "No songs, or audio permission not granted" }
            val wanted = mediaItems.firstOrNull()
            val query = wanted?.requestMetadata?.searchQuery
            val found = all.indexOfFirst {
                if (!query.isNullOrBlank()) {
                    "${it.mediaMetadata.title} ${it.mediaMetadata.artist}".contains(query, ignoreCase = true)
                } else {
                    it.mediaId == wanted?.mediaId
                }
            }.coerceAtLeast(0)
            val first = (found - QUEUE_LIMIT / 2).coerceAtMost(all.size - QUEUE_LIMIT).coerceAtLeast(0)
            val queue = all.subList(first, minOf(all.size, first + QUEUE_LIMIT)).toList()
            MediaSession.MediaItemsWithStartPosition(queue, found - first, C.TIME_UNSET)
        })
    }
}
