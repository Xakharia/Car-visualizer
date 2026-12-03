package com.example.carviz

import android.content.ContentUris
import android.content.Context
import android.provider.MediaStore
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata

data class AudioTrack(
    val id: String,
    val title: String,
    val artist: String,
    val durationMs: Long,
)

object Library {
    const val ROOT = "root"

    fun root(): MediaItem = MediaItem.Builder()
        .setMediaId(ROOT)
        .setMediaMetadata(
            MediaMetadata.Builder()
                .setTitle("My music")
                .setIsBrowsable(true)
                .setIsPlayable(false)
                .build()
        )
        .build()

    /** Music files stored on the phone. Empty until the audio permission is granted. */
    fun songs(context: Context): List<MediaItem> = try {
        val base = MediaStore.Audio.Media.EXTERNAL_CONTENT_URI
        val columns = arrayOf(
            MediaStore.Audio.Media._ID,
            MediaStore.Audio.Media.TITLE,
            MediaStore.Audio.Media.ARTIST,
            MediaStore.Audio.Media.DURATION,
        )
        val result = mutableListOf<MediaItem>()
        context.contentResolver.query(
            base,
            columns,
            "${MediaStore.Audio.Media.IS_MUSIC} != 0",
            null,
            MediaStore.Audio.Media.TITLE,
        )?.use { c ->
            while (c.moveToNext()) {
                val id = c.getLong(0)
                val title = c.getString(1)?.takeIf { it.isNotBlank() } ?: "Untitled track"
                val artist = c.getString(2)?.takeIf { it.isNotBlank() && it != "<unknown>" } ?: "Unknown artist"
                val durationMs = c.getLong(3).coerceAtLeast(0L)
                result += MediaItem.Builder()
                    .setMediaId(id.toString())
                    .setUri(ContentUris.withAppendedId(base, id))
                    .setMediaMetadata(
                        MediaMetadata.Builder()
                            .setTitle(title)
                            .setArtist(artist)
                            .setDurationMs(durationMs)
                            .setIsBrowsable(false)
                            .setIsPlayable(true)
                            .build()
                    )
                    .build()
            }
        }
        result
    } catch (_: SecurityException) {
        emptyList()
    }

    fun tracks(context: Context): List<AudioTrack> = songs(context).map { item ->
        AudioTrack(
            id = item.mediaId,
            title = item.mediaMetadata.title?.toString() ?: "Untitled track",
            artist = item.mediaMetadata.artist?.toString() ?: "Unknown artist",
            durationMs = item.mediaMetadata.durationMs ?: 0L,
        )
    }
}
