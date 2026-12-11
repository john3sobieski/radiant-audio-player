package com.example.localplayer

import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource

// Labels that depend on the UI language. Data (library cache, playlists file, album keys) holds service
// values, and the screen shows a translation instead.

/** Artist for display: the service "no artist" value is replaced with a translation. */
@Composable
internal fun artistText(artist: String): String =
    if (artist == NO_ARTIST) stringResource(R.string.unknown_artist) else artist

/** Album for display: the service "no album" value is replaced with a translation. */
@Composable
internal fun albumText(album: String): String =
    if (album == NO_ALBUM) stringResource(R.string.no_album) else album

/** Playlist name for display: for "Liked tracks" it depends on the language, for others it is as the user typed it. */
@Composable
internal fun Playlist.label(): String =
    if (id == FAVORITES_ID) stringResource(R.string.favorites_name) else name

/** "Queue N". */
@Composable
internal fun PlayQueue.label(): String = stringResource(R.string.queue_name, id + 1)

/** "5 tracks" with the right word form for the current language (every app language has its own plural rules). */
@Composable
internal fun tracksCount(n: Int): String =
    LocalContext.current.resources.getQuantityString(R.plurals.tracks_count, n, n)
