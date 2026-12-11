package com.example.localplayer

import android.app.Application
import android.content.ComponentName
import android.content.Intent
import android.net.Uri
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.content.ContextCompat
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.PlaybackParameters
import androidx.media3.common.Player
import androidx.media3.session.MediaController
import androidx.media3.session.SessionToken
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.UUID
import kotlin.math.roundToInt

sealed interface Screen {
    data object Settings : Screen
    data object Equalizer : Screen
    /** Equalizer screen opened from the player: no mode switching. */
    data object PlayerEqualizer : Screen
    data object Player : Screen
    /** Lyrics window: opened from the player, and the player itself collapses to a mini player at the bottom. */
    data object Lyrics : Screen
    data class AlbumScreen(val key: String) : Screen
    data class PlaylistScreen(val id: String) : Screen
}

class PlayerViewModel(app: Application) : AndroidViewModel(app) {

    private val library = Library(app)

    // ---------- Data ----------
    var folder by mutableStateOf<Uri?>(null)
        private set
    var tracks by mutableStateOf<List<Track>>(emptyList())
        private set
    var playlists by mutableStateOf<List<Playlist>>(emptyList())
        private set
    var scanning by mutableStateOf(false)
        private set
    /** Four queues (always exactly [QUEUE_COUNT]). */
    var queues by mutableStateOf(library.loadQueues())
        private set
    /** Which queue is open in the "Queues" section (0..3). */
    var selectedQueue by mutableIntStateOf(library.loadSelectedQueue())
        private set

    val trackByUri by derivedStateOf { tracks.associateBy { it.uri } }

    /** Albums are built from file tags (album + album artist). */
    val albums by derivedStateOf {
        tracks.groupBy { it.album to it.albumArtist }
            .map { (k, list) ->
                Album(
                    key = "${k.first}\u0000${k.second}",
                    name = k.first,
                    artist = k.second,
                    tracks = list.sortedWith(compareBy({ it.trackNo.takeIf { n -> n > 0 } ?: Int.MAX_VALUE }, { it.title.lowercase() })),
                )
            }
            .sortedBy { it.name.lowercase() }
    }

    // ---------- Sorting and manual order ----------

    var trackSort by mutableStateOf(library.loadSort("tracks", SortState(SortKey.NAME), TRACK_SORT_KEYS))
        private set
    var albumSort by mutableStateOf(library.loadSort("albums", SortState(SortKey.NAME), ALBUM_SORT_KEYS))
        private set
    var playlistSort by mutableStateOf(library.loadSort("playlists", SortState(SortKey.MANUAL), PLAYLIST_SORT_KEYS))
        private set

    private var trackOrder by mutableStateOf(library.loadOrder("tracks"))
    private var albumOrder by mutableStateOf(library.loadOrder("albums"))
    private var playlistOrder by mutableStateOf(library.loadOrder("playlists"))

    /** Universal sorting: manual order or a comparator, then (if needed) reversed. */
    private fun <T> applySort(
        base: List<T>,
        sort: SortState,
        manual: List<String>,
        id: (T) -> String,
        comparator: (SortKey) -> Comparator<T>,
    ): List<T> {
        val asc = if (sort.key == SortKey.MANUAL) {
            val pos = HashMap<String, Int>(manual.size * 2)
            manual.forEachIndexed { i, k -> pos[k] = i }
            // New items that are not in the saved order stay at the end in their original order
            base.sortedBy { pos[id(it)] ?: Int.MAX_VALUE }
        } else {
            base.sortedWith(comparator(sort.key))
        }
        return if (sort.descending) asc.asReversed() else asc
    }

    val sortedTracks by derivedStateOf {
        applySort(tracks, trackSort, trackOrder, { it.uri }) { key ->
            when (key) {
                SortKey.ARTIST -> compareBy<Track>({ it.artist.lowercase() }, { it.title.lowercase() })
                SortKey.ALBUM -> compareBy<Track>(
                    { it.album.lowercase() },
                    { it.trackNo.takeIf { n -> n > 0 } ?: Int.MAX_VALUE },
                    { it.title.lowercase() },
                )
                SortKey.DURATION -> compareBy<Track>({ it.durationMs }, { it.title.lowercase() })
                SortKey.FILE_DATE -> compareBy<Track>({ it.modified }, { it.title.lowercase() })
                else -> compareBy<Track> { it.title.lowercase() }
            }
        }
    }

    val sortedAlbums by derivedStateOf {
        // "No album" is always at the very bottom, for any sort and direction
        val (noAlbum, regular) = applySort(albums, albumSort, albumOrder, { it.key }) { key ->
            when (key) {
                SortKey.ARTIST -> compareBy<Album>({ it.artist.lowercase() }, { it.name.lowercase() })
                SortKey.COUNT -> compareBy<Album>({ it.tracks.size }, { it.name.lowercase() })
                SortKey.FILE_DATE -> compareBy<Album>({ a -> a.tracks.maxOfOrNull { it.modified } ?: 0L }, { it.name.lowercase() })
                else -> compareBy<Album> { it.name.lowercase() }
            }
        }.partition { it.name == NO_ALBUM }
        regular + noAlbum
    }

    val sortedPlaylists by derivedStateOf {
        // "Liked tracks" is always at the very top, for any sort and direction
        val (fav, regular) = applySort(playlists, playlistSort, playlistOrder, { it.id }) { key ->
            when (key) {
                SortKey.CREATED -> compareBy<Playlist>({ it.createdAt }, { it.name.lowercase() })
                SortKey.UPDATED -> compareBy<Playlist>({ it.updatedAt }, { it.name.lowercase() })
                SortKey.COUNT -> compareBy<Playlist>({ it.trackUris.size }, { it.name.lowercase() })
                else -> compareBy<Playlist> { it.name.lowercase() }
            }
        }.partition { it.id == FAVORITES_ID }
        fav + regular
    }

    /** URIs of tracks that are in at least one playlist (for the filled heart in the player). */
    val savedUris by derivedStateOf {
        HashSet<String>().also { set -> playlists.forEach { set.addAll(it.trackUris) } }
    }

    fun changeTrackSort(s: SortState) { trackSort = s; library.saveSort("tracks", s) }
    fun changeAlbumSort(s: SortState) { albumSort = s; library.saveSort("albums", s) }
    fun changePlaylistSort(s: SortState) { playlistSort = s; library.saveSort("playlists", s) }

    /**
     * The user dragged an item: the shown order becomes manual, and the sort switches to "Manual".
     * With descending direction the manual order is stored reversed so the list does not "flip".
     */
    fun commitTrackOrder(shown: List<String>) {
        val manual = if (trackSort.descending) shown.asReversed() else shown
        trackOrder = manual.toList()
        viewModelScope.launch(Dispatchers.IO) { library.saveOrder("tracks", manual.toList()) }
        changeTrackSort(trackSort.copy(key = SortKey.MANUAL))
    }

    fun commitAlbumOrder(shown: List<String>) {
        val manual = if (albumSort.descending) shown.asReversed() else shown
        albumOrder = manual.toList()
        viewModelScope.launch(Dispatchers.IO) { library.saveOrder("albums", manual.toList()) }
        changeAlbumSort(albumSort.copy(key = SortKey.MANUAL))
    }

    fun commitPlaylistOrder(shown: List<String>) {
        val manual = if (playlistSort.descending) shown.asReversed() else shown
        playlistOrder = manual.toList()
        viewModelScope.launch(Dispatchers.IO) { library.saveOrder("playlists", manual.toList()) }
        changePlaylistSort(playlistSort.copy(key = SortKey.MANUAL))
    }

    // ---------- Theme ----------

    var themeMode by mutableStateOf(library.loadTheme())
        private set

    fun changeTheme(mode: ThemeMode) {
        themeMode = mode
        library.saveTheme(mode)
    }

    // ---------- Power efficiency ----------

    val powerMode: PowerMode get() = PowerSave.mode

    fun changePowerMode(mode: PowerMode) {
        PowerSave.set(getApplication<Application>(), mode)
        applyCoverCachePolicy()
        applySpeed() // in intensive mode the speed is always 1x
    }

    // ---------- Sound settings ----------
    var monoEnabled by mutableStateOf(false)
        private set
    var normalizeEnabled by mutableStateOf(false)
        private set

    fun changeMono(value: Boolean) {
        monoEnabled = value
        AudioFx.mono = value
        AudioFx.persistSettings()
    }

    fun changeNormalize(value: Boolean) {
        normalizeEnabled = value
        AudioFx.normalize = value
        AudioFx.persistSettings()
    }

    // ---------- Bass, treble, subsonic filter and equalizer ----------
    // All four settings are independent of each other and work simultaneously.

    var eqMode by mutableStateOf(EqMode.OFF)
        private set
    var bassEnabled by mutableStateOf(false)
        private set
    var bassDb by mutableFloatStateOf(6f)
        private set
    var trebleEnabled by mutableStateOf(false)
        private set
    var trebleDb by mutableFloatStateOf(6f)
        private set
    var subEnabled by mutableStateOf(false)
        private set
    var subLevel by mutableFloatStateOf(50f)
        private set
    var globalGains by mutableStateOf(List(AudioFx.BANDS) { 0f })
        private set
    var speedEnabled by mutableStateOf(false)
        private set
    /** Speed slider position (−2...+2), see [AudioFx.SPEED_MIN]. */
    var speedValue by mutableFloatStateOf(0f)
        private set

    /** A counter that increases on any change of track curves or when the current track changes. */
    private var trackRev by mutableIntStateOf(0)

    /** In settings the sliders are active only in "all tracks" mode. In "per track" mode they are locked. */
    val canEditInSettings: Boolean
        get() = eqMode == EqMode.GLOBAL

    /** The curve the equalizer in the player shows: the global one or the current track's, depending on the mode. */
    val playerGains: List<Float>
        get() = when (eqMode) {
            EqMode.PER_TRACK -> trackRev.let { AudioFx.trackGainsFor(currentId).toList() }
            // The track is excluded from the global setting: show and change its own curve
            EqMode.GLOBAL ->
                if (currentExcludesGlobal) AudioFx.trackGainsFor(currentId).toList() else globalGains
            else -> globalGains
        }

    /** "Do not apply the global equalizer" is on for the playing track. */
    val currentExcludesGlobal: Boolean
        get() = trackRev.let { AudioFx.isGlobalExcluded(currentId) }

    fun changeGlobalExcluded(value: Boolean) {
        val id = currentId ?: return
        AudioFx.setGlobalExcluded(id, value)
        AudioFx.persistSettings()
        trackRev++
    }

    /** In the player the sliders are active in both modes ("per track" mode needs a playing track). */
    val canEditInPlayer: Boolean
        get() = when (eqMode) {
            EqMode.OFF -> false
            EqMode.GLOBAL -> true
            EqMode.PER_TRACK -> currentId != null
        }

    val customTrackCount: Int get() = trackRev.let { AudioFx.customTrackCount() }

    fun changeEqMode(mode: EqMode) {
        eqMode = mode
        AudioFx.eqMode = mode
        AudioFx.refresh()
        AudioFx.persistSettings()
        trackRev++
    }

    fun changeBassEnabled(value: Boolean) {
        bassEnabled = value
        AudioFx.bassEnabled = value
        AudioFx.refresh()
        AudioFx.persistSettings()
    }

    /** Changes "live" while the slider is dragged; saved in [commitSound]. */
    fun changeBassDb(value: Float) {
        bassDb = value
        AudioFx.bassLevel = value
        AudioFx.refresh()
    }

    fun changeTrebleEnabled(value: Boolean) {
        trebleEnabled = value
        AudioFx.trebleEnabled = value
        AudioFx.refresh()
        AudioFx.persistSettings()
    }

    fun changeTrebleDb(value: Float) {
        trebleDb = value
        AudioFx.trebleLevel = value
        AudioFx.refresh()
    }

    fun changeSubEnabled(value: Boolean) {
        subEnabled = value
        AudioFx.subEnabled = value
        AudioFx.refresh()
        AudioFx.persistSettings()
    }

    fun changeSubLevel(value: Float) {
        subLevel = value
        AudioFx.subLevel = value
        AudioFx.refresh()
    }

    private fun applySpeed() {
        controller?.setPlaybackParameters(PlaybackParameters(AudioFx.effectiveSpeed()))
    }

    fun changeSpeedEnabled(value: Boolean) {
        speedEnabled = value
        AudioFx.speedEnabled = value
        applySpeed()
        AudioFx.persistSettings()
    }

    /** Speed from −3x (3 times slower) to 3x (3 times faster) in steps of 0.1. Changes "live" while the slider is dragged; saved in [commitSound]. */
    fun changeSpeedValue(value: Float) {
        val v = ((value * 10f).roundToInt() / 10f).coerceIn(AudioFx.SPEED_MIN, AudioFx.SPEED_MAX)
        speedValue = v
        AudioFx.speedLevel = v
        if (speedEnabled) applySpeed()
    }

    fun setEqBand(band: Int, db: Float, fromPlayer: Boolean) {
        val v = db.coerceIn(-AudioFx.EQ_RANGE_DB, AudioFx.EQ_RANGE_DB)
        when (eqMode) {
            EqMode.GLOBAL -> {
                val id = currentId
                if (fromPlayer && id != null && AudioFx.isGlobalExcluded(id)) {
                    // The global setting is off for this track: the sliders change its own curve
                    AudioFx.setTrackBand(id, band, v)
                    trackRev++
                } else {
                    AudioFx.setGlobalBand(band, v)
                    globalGains = AudioFx.globalGains.toList()
                }
            }
            EqMode.PER_TRACK -> {
                if (!fromPlayer) return // per-track curves change only from the player
                val id = currentId ?: return
                AudioFx.setTrackBand(id, band, v)
                trackRev++
            }
            EqMode.OFF -> Unit
        }
    }

    /** Applies a preset by the same rules as manual slider movement (see [setEqBand]). */
    fun applyEqPreset(preset: EqPreset, fromPlayer: Boolean) {
        val g = FloatArray(AudioFx.BANDS) { preset.gains[it].coerceIn(-AudioFx.EQ_RANGE_DB, AudioFx.EQ_RANGE_DB) }
        when (eqMode) {
            EqMode.GLOBAL -> {
                val id = currentId
                if (fromPlayer && id != null && AudioFx.isGlobalExcluded(id)) {
                    AudioFx.setTrackGains(id, g)
                    trackRev++
                } else {
                    AudioFx.setGlobalGains(g)
                    globalGains = AudioFx.globalGains.toList()
                }
            }
            EqMode.PER_TRACK -> {
                if (!fromPlayer) return // per-track curves change only from the player
                val id = currentId ?: return
                AudioFx.setTrackGains(id, g)
                trackRev++
            }
            EqMode.OFF -> return
        }
        commitSound()
    }

    fun resetEq(fromPlayer: Boolean) {
        when (eqMode) {
            EqMode.GLOBAL -> {
                val id = currentId
                if (fromPlayer && id != null && AudioFx.isGlobalExcluded(id)) {
                    AudioFx.resetTrack(id)
                    trackRev++
                } else {
                    AudioFx.resetGlobal()
                    globalGains = AudioFx.globalGains.toList()
                }
            }
            EqMode.PER_TRACK -> {
                if (!fromPlayer) return
                currentId?.let {
                    AudioFx.resetTrack(it)
                    trackRev++
                }
            }
            EqMode.OFF -> Unit
        }
        commitSound()
    }

    /** Writes the settings to disk (called when the user releases the slider). */
    fun commitSound() {
        AudioFx.persistSettings()
        AudioFx.persistTracks()
    }

    /** The equalizer opened from the player is shown over the player; the "Back" button returns to the player. */
    fun openPlayerEqualizer() {
        if (screen != Screen.PlayerEqualizer) push(Screen.PlayerEqualizer)
    }

    /** Lyrics open over the player; "Back" (or tapping the mini player) returns to the player. */
    fun openLyrics() {
        if (screen != Screen.Lyrics) push(Screen.Lyrics)
    }

    // ---------- Navigation ----------
    var tab by mutableIntStateOf(0)
    // ---------- Search (on library tabs) ----------
    var searchOpen by mutableStateOf(false)
        private set
    var searchQuery by mutableStateOf("")

    /** Current query; empty if search is closed. */
    val activeQuery: String get() = if (searchOpen) searchQuery.trim() else ""

    fun openSearch() { searchOpen = true }
    fun closeSearch() { searchOpen = false; searchQuery = "" }

    val stack = mutableStateListOf<Screen>()
    val screen: Screen? get() = stack.lastOrNull()
    /**
     * Pressing the same button again while the transition animation runs must not open the screen twice:
     * if the needed screen is already on top of the stack, we do nothing.
     */
    fun push(s: Screen) {
        if (stack.lastOrNull() == s) return
        stack.add(s)
    }
    fun pop() { if (stack.isNotEmpty()) stack.removeAt(stack.lastIndex) }

    /** Switch to a library tab from any screen (the bottom navigation is available everywhere). */
    fun openTab(index: Int) {
        if (tab != index) searchQuery = "" // each tab has its own search
        tab = index
        stack.clear()
    }

    fun openPlayer() {
        if (screen != Screen.Player) push(Screen.Player)
    }

    // ---------- Dialogs ----------
    var trackForPlaylist by mutableStateOf<Track?>(null)
    /** The track for which the queue picker window is open. */
    var trackForQueue by mutableStateOf<Track?>(null)
    /** The track for which the "Create stems" window is open. */
    var stemsTrack by mutableStateOf<Track?>(null)
    var newPlaylistDialog by mutableStateOf(false)
    var newPlaylistFirstTrack by mutableStateOf<Track?>(null)
    var renameTarget by mutableStateOf<Playlist?>(null)

    // ---------- Player ----------
    var controller: MediaController? = null
        private set
    var currentId by mutableStateOf<String?>(null)
        private set
    var isPlaying by mutableStateOf(false)
        private set

    /**
     * What to show on the Play/Pause button. Changes immediately on press, without waiting for the smooth fade-out to
     * actually stop the sound (the fade-out itself stays); it is synced with the real player state by events.
     */
    var uiPlaying by mutableStateOf(false)
        private set

    private var uiTarget: Boolean? = null
    private var uiTargetJob: Job? = null

    /**
     * The button changes instantly on press. MediaController first "optimistically" pauses by itself, and then the session
     * sends the real state (the sound is still fading, isPlaying = true), so player events during a short
     * window after the press are ignored, and only then does the button follow the player again.
     */
    private fun markUiPlaying(value: Boolean) {
        uiPlaying = value
        uiTarget = value
        uiTargetJob?.cancel()
        uiTargetJob = viewModelScope.launch {
            kotlinx.coroutines.delay(if (value) 2000L else 800L)
            uiTarget = null
            val c = controller
            uiPlaying = isPlaying || (c != null && c.playWhenReady && c.playbackState == Player.STATE_BUFFERING)
        }
    }

    var shuffle by mutableStateOf(false)
        private set
    var repeat by mutableIntStateOf(Player.REPEAT_MODE_OFF)
        private set

    val currentTrack: Track? get() = currentId?.let { trackByUri[it] }

    private val listener = object : Player.Listener {
        override fun onIsPlayingChanged(isPlaying: Boolean) {
            this@PlayerViewModel.isPlaying = isPlaying
            if (uiTarget == null) uiPlaying = isPlaying
        }
        override fun onPlayerError(error: androidx.media3.common.PlaybackException) {
            uiPlaying = isPlaying
            // Playback errors used to be silently ignored: we show the reason (code and message chain)
            val msg = generateSequence<Throwable>(error) { it.cause }
                .mapNotNull { it.message }.distinct().joinToString(" <- ")
            android.util.Log.e("Radiant", "Playback error ${error.errorCodeName}: $msg", error)
            android.widget.Toast.makeText(getApplication<Application>(), "${error.errorCodeName}: $msg".take(300), android.widget.Toast.LENGTH_LONG).show()
        }
        override fun onPlaybackStateChanged(playbackState: Int) {
            if (playbackState == Player.STATE_ENDED) uiPlaying = isPlaying
        }
        override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
            currentId = mediaItem?.mediaId?.takeIf { it.isNotEmpty() }
            AudioFx.setCurrentUri(currentId)
            trackRev++
        }
        override fun onShuffleModeEnabledChanged(shuffleModeEnabled: Boolean) { shuffle = shuffleModeEnabled }
        override fun onRepeatModeChanged(repeatMode: Int) { repeat = repeatMode }
    }

    private var scanJob: Job? = null
    private var scanId = 0

    init {
        PowerSave.load(app)
        applyCoverCachePolicy()
        AudioFx.load(app)
        monoEnabled = AudioFx.mono
        normalizeEnabled = AudioFx.normalize
        eqMode = AudioFx.eqMode
        bassEnabled = AudioFx.bassEnabled
        bassDb = AudioFx.bassLevel
        trebleEnabled = AudioFx.trebleEnabled
        trebleDb = AudioFx.trebleLevel
        subEnabled = AudioFx.subEnabled
        subLevel = AudioFx.subLevel
        speedEnabled = AudioFx.speedEnabled
        speedValue = AudioFx.speedLevel
        globalGains = AudioFx.globalGains.toList()

        val loaded = library.loadPlaylists()
        playlists = withFavorites(loaded)
        if (playlists.size != loaded.size) library.savePlaylists(playlists)
        connectPlayer()

        val saved = library.savedFolder()
        val cr = app.contentResolver
        if (saved != null && cr.persistedUriPermissions.any { it.uri == saved && it.isReadPermission }) {
            folder = saved
            // Show the result of the previous scan right away; the current scan is started by MainActivity.onStart()
            viewModelScope.launch {
                val cached = withContext(Dispatchers.IO) { library.cachedTracks() }
                if (tracks.isEmpty()) tracks = cached
            }
        } else if (saved != null) {
            library.saveFolder(null) // access lost: ask to choose again
        }
    }

    private fun connectPlayer() {
        val app = getApplication<Application>()
        val token = SessionToken(app, ComponentName(app, PlaybackService::class.java))
        val future = MediaController.Builder(app, token).buildAsync()
        future.addListener({
            try {
                val c = future.get()
                controller = c
                c.addListener(listener)
                isPlaying = c.isPlaying
                uiPlaying = c.isPlaying
                currentId = c.currentMediaItem?.mediaId?.takeIf { it.isNotEmpty() }
                AudioFx.setCurrentUri(currentId)
                trackRev++
                shuffle = c.shuffleModeEnabled
                repeat = c.repeatMode
                applySpeed()
            } catch (_: Exception) {
            }
        }, ContextCompat.getMainExecutor(app))
    }

    // ---------- Cache and settings reset ----------

    /** Size of the disk cover cache (updated when settings are opened and after clearing). */
    var cacheBytes by mutableLongStateOf(0L)
        private set

    fun refreshCacheSize() {
        viewModelScope.launch {
            cacheBytes = withContext(Dispatchers.IO) { CoverStore.sizeBytes(getApplication<Application>()) }
        }
    }

    fun clearAppCache() {
        viewModelScope.launch {
            withContext(Dispatchers.IO) { CoverStore.clear(getApplication<Application>()) }
            cacheBytes = withContext(Dispatchers.IO) { CoverStore.sizeBytes(getApplication<Application>()) }
        }
    }

    /** Factory settings: sound, equalizers, sorting. Playlists and the chosen folder are kept. */
    fun factoryReset(clearCache: Boolean) {
        changePowerMode(PowerMode.OFF)
        AudioFx.resetAll()
        monoEnabled = false
        normalizeEnabled = false
        eqMode = AudioFx.eqMode
        bassEnabled = AudioFx.bassEnabled
        bassDb = AudioFx.bassLevel
        trebleEnabled = AudioFx.trebleEnabled
        trebleDb = AudioFx.trebleLevel
        subEnabled = AudioFx.subEnabled
        subLevel = AudioFx.subLevel
        speedEnabled = AudioFx.speedEnabled
        speedValue = AudioFx.speedLevel
        globalGains = AudioFx.globalGains.toList()
        applySpeed()
        trackRev++

        viewModelScope.launch(Dispatchers.IO) { library.resetViewSettings() }
        trackSort = SortState(SortKey.NAME)
        albumSort = SortState(SortKey.NAME)
        playlistSort = SortState(SortKey.MANUAL)
        trackOrder = emptyList()
        albumOrder = emptyList()
        playlistOrder = emptyList()

        if (clearCache) clearAppCache()
    }

    // ---------- Folder and scanning ----------

    init {
        // After a cloud download new files appeared in the folder: rescan it
        CloudSync.onDownloaded = { viewModelScope.launch { rescan() } }
        // Stems were written to the music folder: rescan so they appear in the library
        Stems.onCreated = { viewModelScope.launch { rescan() } }
        Stems.refreshModels(app)
    }

    fun selectFolder(uri: Uri) {
        val cr = getApplication<Application>().contentResolver
        // Write access is needed only for cloud download (creating the folder and files), the player itself does not modify files
        val rw = Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION
        runCatching { cr.takePersistableUriPermission(uri, rw) }
        folder?.takeIf { it != uri }?.let { old ->
            runCatching { cr.releasePersistableUriPermission(old, rw) }
        }
        controller?.apply { stop(); clearMediaItems() }
        currentId = null
        playingSource = null
        library.saveFolder(uri)
        folder = uri
        tracks = emptyList()
        rescan(force = true)
    }

    /**
     * Called on every entry into the app: picks up added and deleted files.
     * In intensive mode there is no automatic scanning: the list is refreshed only with the button.
     */
    fun refresh() {
        if (folder != null && !PowerSave.intensive) rescan()
    }

    fun rescan(force: Boolean = false) {
        val f = folder ?: return
        if (force) library.clearCache()
        scanJob?.cancel()
        val id = ++scanId
        scanJob = viewModelScope.launch {
            scanning = true
            try {
                if (force) withContext(Dispatchers.IO) { CoverStore.clear(getApplication<Application>()) }
                tracks = library.scan(f)
                Lyrics.clearCache() // .lrc/.txt may have changed: lyrics will be re-read on next open
                // Clean the disk cover cache of tracks that are no longer in the library
                val uris = tracks.map { it.uri }
                if (uris.isNotEmpty()) withContext(Dispatchers.IO) { CoverStore.prune(getApplication<Application>(), uris) }
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                // keep the previous list
            } finally {
                if (id == scanId) scanning = false
            }
        }
    }

    // ---------- Playback ----------

    /** In the notification and on the lock screen "no artist/album" are shown in the app's chosen language. */
    private fun Track.toItem(): MediaItem {
        val app = getApplication<Application>()
        val shownArtist = if (artist == NO_ARTIST) AppLocale.string(app, R.string.unknown_artist) else artist
        val shownAlbum = if (album == NO_ALBUM) AppLocale.string(app, R.string.no_album) else album
        return MediaItem.Builder()
            .setMediaId(uri)
            .setUri(Uri.parse(uri))
            .setMediaMetadata(
                MediaMetadata.Builder().setTitle(title).setArtist(shownArtist).setAlbumTitle(shownAlbum).build(),
            )
            .build()
    }

    /**
     * Where the queue is currently playing from: the key of an album/playlist screen (for example `album:…`, `playlist:…`) or null
     * if the track was started from the general list. The "Play" button on a list screen uses it to tell that it is this one playing.
     */
    var playingSource by mutableStateOf<String?>(null)
        private set

    fun play(list: List<Track>, index: Int, shuffled: Boolean = false, source: String? = null) {
        val c = controller ?: return
        if (list.isEmpty()) return
        playingSource = source
        c.shuffleModeEnabled = shuffled
        c.setMediaItems(list.map { it.toItem() }, index.coerceIn(0, list.lastIndex), 0L)
        c.prepare()
        c.play()
        markUiPlaying(true)
    }

    fun playShuffled(list: List<Track>, source: String? = null) {
        if (list.isEmpty()) return
        play(list, list.indices.random(), shuffled = true, source = source)
    }

    /**
     * "Play / Pause" button on an album or playlist screen: if the queue is already loaded from this list,
     * pauses or resumes; otherwise starts the list from the beginning.
     */
    fun toggleList(list: List<Track>, source: String) {
        val c = controller ?: return
        if (playingSource == source && c.mediaItemCount > 0 && c.playbackState != Player.STATE_ENDED) togglePlay()
        else play(list, 0, source = source)
    }

    fun togglePlay() {
        val c = controller ?: return
        // We go by what the user sees: during fade-out c.isPlaying is still true
        if (uiPlaying) {
            markUiPlaying(false)
            c.pause()
        } else {
            markUiPlaying(true)
            c.play()
        }
    }
    fun next() { controller?.seekToNextMediaItem() }
    fun prev() {
        val c = controller ?: return
        if (c.currentPosition > 3000) c.seekTo(0) else c.seekToPreviousMediaItem()
    }
    fun seekTo(ms: Long) { controller?.seekTo(ms) }
    fun toggleShuffle() { controller?.let { it.shuffleModeEnabled = !it.shuffleModeEnabled } }
    fun cycleRepeat() {
        controller?.let {
            it.repeatMode = when (it.repeatMode) {
                Player.REPEAT_MODE_OFF -> Player.REPEAT_MODE_ALL
                Player.REPEAT_MODE_ALL -> Player.REPEAT_MODE_ONE
                else -> Player.REPEAT_MODE_OFF
            }
        }
    }

    // ---------- Playlists ----------

    private fun commit(list: List<Playlist>) {
        playlists = list
        library.savePlaylists(list)
    }

    /** Ensures that the "Liked tracks" playlist exists. */
    private fun withFavorites(list: List<Playlist>): List<Playlist> {
        if (list.any { it.id == FAVORITES_ID }) return list
        val now = System.currentTimeMillis()
        return listOf(Playlist(FAVORITES_ID, FAVORITES_NAME, emptyList(), now, now)) + list
    }

    /** The heart in the player (like the "plus" in Spotify): opens the playlist picker window for this track. */
    fun openAddToPlaylist(track: Track) { trackForPlaylist = track }

    /** In the playlist picker: a tap adds the track to the playlist or, if it is already there, removes it. */
    fun togglePlaylistMembership(id: String, track: Track) {
        val p = playlists.firstOrNull { it.id == id } ?: return
        if (track.uri in p.trackUris) removeFromPlaylist(id, track) else addToPlaylist(id, track)
    }

    /** Number of channels of the playing file (per the player); 0 means unknown. */
    fun currentChannelCount(): Int = runCatching {
        controller?.currentTracks?.groups
            ?.firstOrNull { it.type == C.TRACK_TYPE_AUDIO && it.isSelected }
            ?.getTrackFormat(0)?.channelCount
    }.getOrNull()?.takeIf { it > 0 } ?: 0

    fun createPlaylist(name: String, first: Track? = null) {
        val clean = name.trim().ifEmpty { return }
        val now = System.currentTimeMillis()
        commit(playlists + Playlist(UUID.randomUUID().toString(), clean, listOfNotNull(first?.uri), now, now))
    }

    fun renamePlaylist(id: String, name: String) {
        if (id == FAVORITES_ID) return
        val clean = name.trim().ifEmpty { return }
        commit(playlists.map { if (it.id == id) it.copy(name = clean, updatedAt = System.currentTimeMillis()) else it })
    }

    fun deletePlaylist(id: String) {
        if (id == FAVORITES_ID) return
        commit(playlists.filterNot { it.id == id })
    }

    fun addToPlaylist(id: String, track: Track) {
        commit(playlists.map {
            if (it.id == id && track.uri !in it.trackUris) {
                it.copy(trackUris = it.trackUris + track.uri, updatedAt = System.currentTimeMillis())
            } else it
        })
    }

    fun removeFromPlaylist(id: String, track: Track) {
        commit(playlists.map {
            if (it.id == id) it.copy(trackUris = it.trackUris - track.uri, updatedAt = System.currentTimeMillis()) else it
        })
    }

    /** New order of tracks inside a playlist (after dragging). Files that are unavailable right now stay at the end. */
    fun reorderPlaylistTracks(id: String, shown: List<String>) {
        commit(playlists.map {
            if (it.id != id) it
            else {
                val shownSet = shown.toHashSet()
                it.copy(
                    trackUris = shown + it.trackUris.filter { u -> u !in shownSet },
                    updatedAt = System.currentTimeMillis(),
                )
            }
        })
    }

    fun playlistTracks(p: Playlist): List<Track> = p.trackUris.mapNotNull { trackByUri[it] }

    // ---------- Queues ----------

    private fun commitQueues(list: List<PlayQueue>) {
        queues = list
        library.saveQueues(list)
    }

    private fun updateQueue(id: Int, change: (List<String>) -> List<String>) {
        commitQueues(queues.map { if (it.id == id) it.copy(trackUris = change(it.trackUris)) else it })
    }

    fun selectQueue(index: Int) {
        val i = index.coerceIn(0, QUEUE_COUNT - 1)
        selectedQueue = i
        library.saveSelectedQueue(i)
    }

    fun queueTracks(q: PlayQueue): List<Track> = q.trackUris.mapNotNull { trackByUri[it] }

    /** URIs of tracks that are in at least one queue (highlighting of the queue button in the player). */
    val queuedUris by derivedStateOf {
        HashSet<String>().also { set -> queues.forEach { set.addAll(it.trackUris) } }
    }

    /** In the queue picker: a tap adds the track to the end of the queue or, if it is already there, removes it. */
    fun toggleQueueMembership(id: Int, track: Track) {
        val q = queues.firstOrNull { it.id == id } ?: return
        if (track.uri in q.trackUris) removeFromQueue(id, track) else addToQueue(id, track)
    }

    fun addToQueue(id: Int, track: Track) {
        updateQueue(id) { if (track.uri in it) it else it + track.uri }
    }

    fun removeFromQueue(id: Int, track: Track) {
        updateQueue(id) { it - track.uri }
    }

    /**
     * Moves a track one position up ([delta] = −1) or down (+1) relative to the nearest neighbor visible in the list
     * (files missing from the library do not interfere).
     */
    fun moveInQueue(id: Int, track: Track, delta: Int) {
        updateQueue(id) { uris ->
            val visible = uris.filter { it in trackByUri }
            val vi = visible.indexOf(track.uri)
            val neighbour = visible.getOrNull(vi + delta)
            if (vi < 0 || neighbour == null) uris
            else uris.toMutableList().apply {
                val from = indexOf(track.uri)
                removeAt(from)
                val at = indexOf(neighbour)
                add(if (delta > 0) at + 1 else at, track.uri)
            }
        }
    }

    /** New order of queue tracks after dragging. Files that are unavailable right now stay at the end. */
    fun reorderQueueTracks(id: Int, shown: List<String>) {
        updateQueue(id) { uris ->
            val shownSet = shown.toHashSet()
            shown + uris.filter { it !in shownSet }
        }
    }

    override fun onCleared() {
        controller?.removeListener(listener)
        controller?.release()
        super.onCleared()
    }
}
