package com.example.localplayer

import androidx.annotation.StringRes

data class Track(
    val uri: String,
    val title: String,
    val artist: String,
    val albumArtist: String,
    val album: String,
    val durationMs: Long,
    val trackNo: Int,
    val info: AudioInfo = AudioInfo(),
    /** File modification date (ms): needed for sorting "by file date". */
    val modified: Long = 0L,
    /** When the track first appeared in the player's library (ms). 0 means unknown. */
    val added: Long = 0L,
    /** Lyrics file next to the track (.lrc or .txt with the same name). null means no such file. */
    val lyricsUri: String? = null,
    /** Lyrics embedded in the file's own tags (ID3 USLT/SYLT, Vorbis LYRICS, M4A ©lyr). */
    val tagLyrics: Boolean = false,
) {
    /** Some lyrics source was found for this track (checked on every folder scan). */
    val hasLyrics: Boolean get() = lyricsUri != null || tagLyrics
}

data class Album(
    val key: String,
    val name: String,
    val artist: String,
    val tracks: List<Track>,
)

data class Playlist(
    val id: String,
    val name: String,
    val trackUris: List<String>,
    val createdAt: Long = 0L,
    val updatedAt: Long = 0L,
)

/** Default playlist: it cannot be deleted or renamed, and it is always pinned at the top of the list. */
const val FAVORITES_ID = "favorites"
/** The name the playlist is stored under in the file. The screen shows the translation `R.string.favorites_name`, not this value. */
const val FAVORITES_NAME = "Понравившиеся треки"

/** Number of queues: always exactly four, they can be neither created nor deleted. */
const val QUEUE_COUNT = 4

/** Listening queue. There are [QUEUE_COUNT] of them; each has a fixed number [id] (0..3), the name "Queue N" comes from resources. */
data class PlayQueue(
    val id: Int,
    val trackUris: List<String>,
)

/** Appearance theme. Default is [SYSTEM]: follows the phone's setting. */
enum class ThemeMode(@StringRes val label: Int, @StringRes val description: Int) {
    LIGHT(R.string.theme_light, R.string.theme_light_desc),
    DARK(R.string.theme_dark, R.string.theme_dark_desc),
    SYSTEM(R.string.theme_system, R.string.theme_system_desc),
}

/**
 * Service values "no album" / "no artist": stored in the library cache and in album keys, so they do not change
 * with the language. The screen shows `R.string.no_album` and `R.string.unknown_artist` instead.
 */
const val NO_ALBUM = "Без альбома"
const val NO_ARTIST = "Неизвестный исполнитель"

/** Sort modes for lists. [MANUAL] is the order the user set by dragging. */
enum class SortKey(@StringRes val label: Int) {
    MANUAL(R.string.sort_manual),
    NAME(R.string.sort_name),
    ARTIST(R.string.sort_artist),
    ALBUM(R.string.sort_album),
    DURATION(R.string.sort_duration),
    COUNT(R.string.sort_count),
    FILE_DATE(R.string.sort_file_date),
    CREATED(R.string.sort_created),
    UPDATED(R.string.sort_updated),
}

data class SortState(val key: SortKey, val descending: Boolean = false)

val TRACK_SORT_KEYS = listOf(SortKey.MANUAL, SortKey.NAME, SortKey.ARTIST, SortKey.ALBUM, SortKey.DURATION, SortKey.FILE_DATE)
val ALBUM_SORT_KEYS = listOf(SortKey.MANUAL, SortKey.NAME, SortKey.ARTIST, SortKey.COUNT, SortKey.FILE_DATE)
val PLAYLIST_SORT_KEYS = listOf(SortKey.MANUAL, SortKey.NAME, SortKey.CREATED, SortKey.UPDATED, SortKey.COUNT)
