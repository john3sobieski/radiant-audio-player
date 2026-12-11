package com.example.localplayer

import android.content.Context
import android.graphics.BitmapFactory
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.util.LruCache
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.ContentTransform
import androidx.compose.animation.Crossfade
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.ui.semantics.Role
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.foundation.interaction.collectIsDraggedAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.spring
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.expandHorizontally
import androidx.compose.animation.shrinkHorizontally
import androidx.compose.animation.core.tween
import androidx.compose.animation.core.snap
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.fadeIn
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.expandVertically
import androidx.compose.animation.shrinkOut
import androidx.compose.animation.expandIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.animation.core.VisibilityThreshold
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.PagerDefaults
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.PlaylistPlay
import androidx.compose.material.icons.automirrored.filled.QueueMusic
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Album
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Equalizer
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DarkMode
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.Language
import androidx.compose.material.icons.filled.LightMode
import androidx.compose.material.icons.filled.PowerSettingsNew
import androidx.compose.material.icons.filled.BatteryAlert
import androidx.compose.material.icons.filled.BatteryFull
import androidx.compose.material.icons.filled.BatteryStd
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.SettingsBrightness
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.LibraryMusic
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Repeat
import androidx.compose.material.icons.filled.RepeatOne
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.Speaker
import androidx.compose.material.icons.filled.Speed
import androidx.compose.material.icons.filled.Waves
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.material.icons.filled.Shuffle
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material.icons.filled.SkipPrevious
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.media3.common.Player
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import kotlin.math.abs
import kotlin.math.roundToInt

// =====================================================================
// Transition animations
// =====================================================================

/** Screen + stack depth: the depth tells us whether we are going "forward" or "back". */
private data class NavState(val screen: Screen?, val depth: Int)

/**
 * Screen transitions are made "light": only the incoming screen is semi-transparent
 * (and therefore expensive to draw), while the outgoing one just slides away. This way a frame has
 * one layer with transparency instead of two.
 */
private fun screenTransition(from: NavState, to: NavState): ContentTransform =
    if (PowerSave.reduceMotion) {
        // Power saving: instead of a slide, a short fade-in of the new screen, the old one disappears at once
        ContentTransform(
            fadeIn(tween(QUICK_FADE_MS)),
            fadeOut(snap()),
            targetContentZIndex = if (to.depth > from.depth) 0f else -1f,
        )
    } else if (to.depth > from.depth) {
        // Forward: the new screen slides in from the right over the old one
        ContentTransform(
            slideInHorizontally(mtween(300)) { it / 4 } + fadeIn(mtween(250)),
            slideOutHorizontally(mtween(300)) { -it / 4 },
        )
    } else {
        // Back: the outgoing screen slides off to the right, revealing the previous one beneath it
        ContentTransform(
            slideInHorizontally(mtween(300)) { -it / 4 } + fadeIn(mtween(250)),
            slideOutHorizontally(mtween(300)) { it },
            targetContentZIndex = -1f,
        )
    }

// =====================================================================
// App root
// =====================================================================

@Composable
fun App(vm: PlayerViewModel) {
    // The full-screen player lives as a separate layer above the whole app and is not part of regular navigation.
    val playerOpen = Screen.Player in vm.stack
    val playerEqOpen = vm.screen == Screen.PlayerEqualizer
    val lyricsOpen = vm.screen == Screen.Lyrics
    val base = vm.stack.lastOrNull { it !is Screen.Player && it !is Screen.PlayerEqualizer && it !is Screen.Lyrics }
    val depth = vm.stack.count { it !is Screen.Player && it !is Screen.PlayerEqualizer && it !is Screen.Lyrics }

    BackHandler(enabled = vm.screen != null) { vm.pop() }
    BackHandler(enabled = vm.searchOpen && vm.screen == null) { vm.closeSearch() }

    val folderPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { uri ->
        if (uri != null) vm.selectFolder(uri)
    }

    Box(Modifier.fillMaxSize()) {
        Scaffold(
            topBar = { TopBar(vm, base) },
            bottomBar = {
                // The height of the bottom bars is not animated: otherwise the whole screen recomputes sizes on every transition frame
                Column {
                    // Stem creation is running and the progress window is hidden: a thin bar with the percentage
                    StemBanner()
                    AnimatedVisibility(
                        visible = vm.currentId != null,
                        enter = slideInVertically(mtween(250)) { it },
                        exit = slideOutVertically(mtween(200)) { it },
                    ) {
                        MiniPlayer(vm)
                    }
                    LibraryNavBar(vm)
                }
            },
        ) { pad ->
            Box(Modifier.padding(pad).fillMaxSize()) {
                AnimatedContent(
                    targetState = NavState(base, depth),
                    transitionSpec = { screenTransition(initialState, targetState) },
                    label = "screens",
                ) { state ->
                    // Opaque background so screens do not show through each other during the transition
                    Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
                        when (val s = state.screen) {
                            null -> LibraryScreen(vm) { AppLock.skipNextLock(); folderPicker.launch(null) }
                            Screen.Settings -> SettingsScreen(vm) { AppLock.skipNextLock(); folderPicker.launch(null) }
                            Screen.Equalizer -> EqualizerScreen(vm, fromPlayer = false)
                            Screen.Player, Screen.PlayerEqualizer, Screen.Lyrics -> Unit // drawn as separate layers below
                            is Screen.AlbumScreen -> AlbumScreen(vm, s.key)
                            is Screen.PlaylistScreen -> PlaylistScreen(vm, s.id)
                        }
                    }
                }
            }
        }

        // The player slides in from the bottom over everything. The main screen beneath it does not change and is not redrawn.
        AnimatedVisibility(
            visible = playerOpen,
            enter = if (PowerSave.reduceMotion) fadeIn(tween(QUICK_FADE_MS)) else slideInVertically(mtween(350)) { it },
            exit = if (PowerSave.reduceMotion) ExitTransition.None else slideOutVertically(mtween(300)) { it },
        ) {
            PlayerScreen(vm)
        }

        // The equalizer from the player slides in from the right over the player. The "Back" button returns to the player.
        AnimatedVisibility(
            visible = playerEqOpen,
            enter = if (PowerSave.reduceMotion) fadeIn(tween(QUICK_FADE_MS)) else slideInHorizontally(mtween(300)) { it },
            exit = if (PowerSave.reduceMotion) ExitTransition.None else slideOutHorizontally(mtween(250)) { it },
        ) {
            PlayerEqualizerScreen(vm)
        }

        // Lyrics slide in from the bottom over the player; the player is collapsed to a mini player at the bottom of the lyrics window.
        AnimatedVisibility(
            visible = lyricsOpen,
            enter = if (PowerSave.reduceMotion) fadeIn(tween(QUICK_FADE_MS)) else slideInVertically(mtween(350)) { it } + fadeIn(mtween(250)),
            exit = if (PowerSave.reduceMotion) ExitTransition.None else slideOutVertically(mtween(300)) { it } + fadeOut(mtween(200)),
        ) {
            LyricsScreen(vm) { MiniPlayer(vm, onClick = { vm.pop() }, showProgress = true) }
        }
    }

    // ----- Dialogs -----
    vm.trackForPlaylist?.let { t ->
        AddToPlaylistDialog(vm, t)
    }
    vm.trackForQueue?.let { t ->
        AddToQueueDialog(vm, t)
    }
    vm.stemsTrack?.let { t ->
        StemStartDialog(vm, t) { vm.stemsTrack = null }
    }
    StemProgressDialog()
    StemNoticeDialog { AppLock.skipNextLock(); folderPicker.launch(null) }
    if (vm.newPlaylistDialog) {
        NameDialog(
            title = stringResource(R.string.new_playlist),
            initial = "",
            onConfirm = { vm.createPlaylist(it, vm.newPlaylistFirstTrack); vm.newPlaylistDialog = false; vm.newPlaylistFirstTrack = null },
            onDismiss = { vm.newPlaylistDialog = false; vm.newPlaylistFirstTrack = null },
        )
    }
    vm.renameTarget?.let { p ->
        NameDialog(
            title = stringResource(R.string.rename_playlist),
            initial = p.name,
            onConfirm = { vm.renamePlaylist(p.id, it); vm.renameTarget = null },
            onDismiss = { vm.renameTarget = null },
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun TopBar(vm: PlayerViewModel, screen: Screen?) {
    val title = when (screen) {
        null -> stringResource(R.string.title_my_music)
        Screen.Settings -> stringResource(R.string.title_settings)
        Screen.Equalizer -> stringResource(R.string.title_equalizer)
        Screen.Player, Screen.PlayerEqualizer, Screen.Lyrics -> "" // player screens have their own header, they never get here
        is Screen.AlbumScreen -> vm.albums.find { it.key == screen.key }?.let { albumText(it.name) } ?: ""
        is Screen.PlaylistScreen -> vm.playlists.find { it.id == screen.id }?.let { it.label() } ?: ""
    }
    val searching = vm.searchOpen && screen == null
    // 0 -> 1: the title slides left and fades, the search field expands in its place
    val shift by animateFloatAsState(if (searching) 1f else 0f, mtween(320), label = "titleShift")
    val barColors = MaterialTheme.colorScheme
    // Inside TopAppBar the background color is animated by its own spring (on top of our theme animation),
    // which made the bar lag. So we draw the background ourselves and make the TopAppBar container transparent.
    Surface(color = barColors.surface) {
    TopAppBar(
        colors = TopAppBarDefaults.topAppBarColors(
            containerColor = Color.Transparent,
            scrolledContainerColor = Color.Transparent,
            navigationIconContentColor = barColors.onSurface,
            titleContentColor = barColors.onSurface,
            actionIconContentColor = barColors.onSurfaceVariant,
        ),
        title = {
            Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.CenterStart) {
                AnimatedContent(
                    targetState = title,
                    modifier = Modifier.graphicsLayer {
                        translationX = -(size.width + 64.dp.toPx()) * shift
                        alpha = 1f - shift
                    },
                    transitionSpec = { fadeIn(mtween(200)) togetherWith fadeOut(mtween(150)) },
                    label = "title",
                ) { text ->
                    Text(text, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                AnimatedVisibility(
                    visible = searching,
                    enter = fadeIn(mtween(250, delayMillis = 120)) + expandHorizontally(mtween(320), expandFrom = Alignment.End),
                    exit = fadeOut(mtween(150)) + shrinkHorizontally(mtween(250), shrinkTowards = Alignment.End),
                ) {
                    SearchField(vm)
                }
            }
        },
        navigationIcon = {
            AnimatedVisibility(
                visible = screen != null,
                enter = calmEnter(fadeIn() + expandIn()),
                exit = calmExit(shrinkOut() + fadeOut()),
            ) {
                IconButton(onClick = { vm.pop() }) {
                    Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = stringResource(R.string.back))
                }
            }
        },
        actions = {
            // The magnifier is to the left of the gear; when search is open it turns into a cross
            AnimatedVisibility(
                visible = screen == null && vm.folder != null,
                enter = calmEnter(fadeIn() + expandHorizontally()),
                exit = calmExit(shrinkHorizontally() + fadeOut()),
            ) {
                IconButton(onClick = { if (searching) vm.closeSearch() else vm.openSearch() }) {
                    Crossfade(targetState = searching, animationSpec = mtween(300), label = "searchIcon") { isOpen ->
                        Icon(
                            if (isOpen) Icons.Default.Close else Icons.Default.Search,
                            contentDescription = stringResource(if (isOpen) R.string.cd_close_search else R.string.cd_search),
                        )
                    }
                }
            }
            AnimatedVisibility(
                visible = screen == null,
                enter = calmEnter(fadeIn() + expandHorizontally()),
                exit = calmExit(shrinkHorizontally() + fadeOut()),
            ) {
                IconButton(onClick = { vm.push(Screen.Settings) }) {
                    Icon(Icons.Default.Settings, contentDescription = stringResource(R.string.title_settings))
                }
            }
        },
    )
    }
}

/** Search field in the top bar. Searches the current tab: playlists, albums or tracks. */
@Composable
private fun SearchField(vm: PlayerViewModel) {
    val focus = remember { FocusRequester() }
    val focusManager = LocalFocusManager.current
    LaunchedEffect(Unit) {
        delay(150)
        runCatching { focus.requestFocus() }
    }
    TextField(
        value = vm.searchQuery,
        onValueChange = { vm.searchQuery = it },
        modifier = Modifier.fillMaxWidth().focusRequester(focus),
        singleLine = true,
        placeholder = {
            Text(
                when (vm.tab) {
                    0 -> stringResource(R.string.search_playlists)
                    1 -> stringResource(R.string.search_albums)
                    2 -> stringResource(R.string.search_queue)
                    else -> stringResource(R.string.search_tracks)
                },
                maxLines = 1, overflow = TextOverflow.Ellipsis,
            )
        },
        colors = TextFieldDefaults.colors(
            focusedContainerColor = Color.Transparent,
            unfocusedContainerColor = Color.Transparent,
            disabledContainerColor = Color.Transparent,
            focusedIndicatorColor = Color.Transparent,
            unfocusedIndicatorColor = Color.Transparent,
            disabledIndicatorColor = Color.Transparent,
        ),
        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
        keyboardActions = KeyboardActions(onSearch = { focusManager.clearFocus() }),
    )
}

@Composable
private fun LibraryNavBar(vm: PlayerViewModel) {
    val cs = MaterialTheme.colorScheme
    val items = listOf(
        stringResource(R.string.tab_playlists) to Icons.AutoMirrored.Filled.PlaylistPlay,
        stringResource(R.string.tab_albums) to Icons.Default.Album,
        stringResource(R.string.tab_queues) to Icons.AutoMirrored.Filled.QueueMusic,
        stringResource(R.string.tab_tracks) to Icons.Default.LibraryMusic,
    )
    Surface(color = cs.surfaceContainer) {
        BoxWithConstraints(Modifier.navigationBarsPadding().fillMaxWidth().height(80.dp)) {
            val itemW = maxWidth / items.size
            // One shared "pill" for the selected section: on a section change it does not vanish but moves over on a spring
            val pillX by animateDpAsState(
                itemW * vm.tab + (itemW - 64.dp) / 2,
                mspring(dampingRatio = 0.72f, stiffness = 420f),
                label = "navPill",
            )
            Box(
                Modifier
                    .offset(x = pillX, y = 12.dp)
                    .size(width = 64.dp, height = 32.dp)
                    .background(cs.secondaryContainer, RoundedCornerShape(16.dp)),
            )
            Row(Modifier.fillMaxSize()) {
                items.forEachIndexed { i, (label, icon) ->
                    val selected = vm.tab == i
                    val iconColor by animateColorAsState(if (selected) cs.onSecondaryContainer else cs.onSurfaceVariant, mtween(220), label = "navIcon")
                    val textColor by animateColorAsState(if (selected) cs.onSurface else cs.onSurfaceVariant, mtween(220), label = "navText")
                    val iconScale by animateFloatAsState(if (selected) 1.12f else 1f, mspring(dampingRatio = 0.5f, stiffness = 500f), label = "navScale")
                    val src = remember { MutableInteractionSource() }
                    Column(
                        Modifier
                            .weight(1f)
                            .fillMaxHeight()
                            .pressScale(src, 0.93f)
                            .clickable(interactionSource = src, indication = null, role = Role.Tab) { vm.openTab(i) },
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        Spacer(Modifier.height(12.dp))
                        Box(Modifier.size(width = 64.dp, height = 32.dp), contentAlignment = Alignment.Center) {
                            Icon(icon, null, Modifier.graphicsLayer { scaleX = iconScale; scaleY = iconScale }, tint = iconColor)
                        }
                        Spacer(Modifier.height(4.dp))
                        Text(label, style = MaterialTheme.typography.labelMedium, color = textColor, maxLines = 1)
                    }
                }
            }
        }
    }
}

// =====================================================================
// Library: 4 tabs
// =====================================================================

@Composable
private fun LibraryScreen(vm: PlayerViewModel, pickFolder: () -> Unit) {
    if (vm.folder == null) {
        EmptyFolderState(pickFolder)
        return
    }
    Column(Modifier.fillMaxSize()) {
        AnimatedVisibility(
            visible = vm.scanning,
            enter = calmEnter(fadeIn() + expandVertically()),
            exit = calmExit(shrinkVertically() + fadeOut()),
        ) {
            if (PowerSave.reduceMotion) {
                // An endless indicator animation wakes the screen on every frame: a static label instead
                Text(
                    stringResource(R.string.scanning_folder),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp),
                )
            } else {
                LinearProgressIndicator(Modifier.fillMaxWidth())
            }
        }
        // Tabs are pages of a horizontal pager: a transition is interrupted and redirected on the fly,
        // so on fast switching the pages do not pile up on each other. Swipe works too.
        val pagerState = rememberPagerState(initialPage = vm.tab) { 4 }
        // pending is the page we scroll to ourselves on a bottom bar tap. Until it is reached,
        // intermediate pager stops are not treated as the user's choice (they used to send the tab back
        // and because of that the transition "stuck").
        var pending by remember { mutableIntStateOf(-1) }
        val dragging by pagerState.interactionSource.collectIsDraggedAsState()
        LaunchedEffect(dragging) { if (dragging) pending = -1 }
        LaunchedEffect(vm.tab) {
            // If the pager is already heading to this tab (for example on a swipe), we do not start the animation
            if (pagerState.targetPage != vm.tab) {
                pending = vm.tab
                if (PowerSave.reduceMotion) pagerState.scrollToPage(vm.tab)
                else pagerState.animateScrollToPage(vm.tab, animationSpec = mtween(300, easing = FastOutSlowInEasing))
            }
        }
        LaunchedEffect(pagerState) {
            snapshotFlow { pagerState.settledPage }.collect { page ->
                if (page == pending) pending = -1 else if (pending == -1 && page != vm.tab) vm.openTab(page)
            }
        }
        // On a swipe the bottom bar button switches right away, as soon as the pager has chosen a new page,
        // without waiting for the animation to end
        LaunchedEffect(pagerState) {
            snapshotFlow { pagerState.targetPage }.collect { page ->
                if (pending == -1 && page != vm.tab) vm.openTab(page)
            }
        }
        HorizontalPager(
            state = pagerState,
            modifier = Modifier.weight(1f).fillMaxWidth(),
            // Neighboring pages are built ahead: the transition does not wait for the heavy track list to render
            // In intensive mode pages are not built ahead: less memory and CPU work
            beyondViewportPageCount = PowerSave.pagerBeyondCount(),
            // Power saving: after a swipe the page snaps into place at once, with no settling
            flingBehavior = if (PowerSave.reduceMotion) PagerDefaults.flingBehavior(state = pagerState, snapAnimationSpec = snap())
            else PagerDefaults.flingBehavior(state = pagerState),
            key = { it },
        ) { page ->
            Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
                when (page) {
                    0 -> PlaylistsTab(vm)
                    1 -> AlbumsTab(vm)
                    2 -> QueuesTab(vm)
                    else -> TracksTab(vm)
                }
            }
        }
    }
}

@Composable
private fun EmptyFolderState(pickFolder: () -> Unit) {
    Column(
        Modifier.fillMaxSize().padding(32.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Icon(Icons.Default.FolderOpen, null, Modifier.size(72.dp), tint = MaterialTheme.colorScheme.primary)
        Spacer(Modifier.height(16.dp))
        Text(stringResource(R.string.choose_folder_title), style = MaterialTheme.typography.titleLarge, textAlign = TextAlign.Center)
        Spacer(Modifier.height(8.dp))
        Text(
            stringResource(R.string.choose_folder_hint),
            textAlign = TextAlign.Center,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(Modifier.height(24.dp))
        Button(onClick = pickFolder) { Text(stringResource(R.string.choose_folder)) }
    }
}

@Composable
private fun EmptyHint(text: String) {
    Box(Modifier.fillMaxSize().padding(32.dp), contentAlignment = Alignment.Center) {
        Text(text, textAlign = TextAlign.Center, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

/** Moves item [from] to the place of item [to] (by keys); used during dragging. */
private fun <T> MutableList<T>.moveByKey(from: Any, to: Any, key: (T) -> Any) {
    val a = indexOfFirst { key(it) == from }
    val b = indexOfFirst { key(it) == to }
    if (a < 0 || b < 0 || a == b) return
    add(b, removeAt(a))
}

@Composable
private fun TracksTab(vm: PlayerViewModel) {
    if (vm.tracks.isEmpty()) {
        EmptyHint(if (vm.scanning) stringResource(R.string.scanning_folder) else stringResource(R.string.no_audio_in_folder))
        return
    }
    val query = vm.activeQuery
    val all = vm.sortedTracks
    val sorted = remember(all, query) { if (query.isEmpty()) all else all.filter { it.matches(query) } }
    val working = remember { mutableStateListOf<Track>() }
    val listState = rememberLazyListState()
    val scope = rememberCoroutineScope()
    val reorder = rememberReorderState(
        listState,
        ReorderCallbacks(
            canDrag = { it is String && vm.activeQuery.isEmpty() }, // during search we do not change the order
            onStart = { working.clear(); working.addAll(sorted) },
            onMove = { from, to -> working.moveByKey(from, to) { it.uri } },
            onEnd = { vm.commitTrackOrder(working.map { it.uri }) },
        ),
    )
    val list: List<Track> = if (reorder.isDragging) working else sorted

    Column(Modifier.fillMaxSize()) {
        SortBar(vm.trackSort, TRACK_SORT_KEYS, { vm.changeTrackSort(it); scope.launch { listState.scrollToItem(0) } })
        if (list.isEmpty()) EmptyHint(stringResource(R.string.nothing_found)) else
        FastScrollContainer(listState) {
        LazyColumn(Modifier.fillMaxSize(), state = listState) {
            itemsIndexed(list, key = { _, t -> t.uri }) { i, t ->
                TrackRow(
                    track = t,
                    current = vm.currentId == t.uri,
                    number = i + 1,
                    onClick = { vm.play(list, i) },
                    menu = listOf(
                        MenuKind.ADD_TO_PLAYLIST to { vm.trackForPlaylist = t },
                        MenuKind.ADD_TO_QUEUE to { vm.trackForQueue = t },
                        MenuKind.CREATE_STEMS to { vm.stemsTrack = t },
                    ),
                    modifier = reorderableItem(reorder, t.uri),
                )
            }
        }
        }
    }
}

@Composable
private fun AlbumsTab(vm: PlayerViewModel) {
    if (vm.albums.isEmpty()) {
        EmptyHint(if (vm.scanning) stringResource(R.string.scanning_folder) else stringResource(R.string.no_albums_yet))
        return
    }
    val query = vm.activeQuery
    val all = vm.sortedAlbums
    val sorted = remember(all, query) { if (query.isEmpty()) all else all.filter { it.matches(query) } }
    val working = remember { mutableStateListOf<Album>() }
    val listState = rememberLazyListState()
    val scope = rememberCoroutineScope()
    val reorder = rememberReorderState(
        listState,
        ReorderCallbacks(
            // "No album" is pinned at the bottom and cannot be dragged
            canDrag = { it is String && !it.startsWith(NO_ALBUM + "\u0000") && vm.activeQuery.isEmpty() },
            onStart = { working.clear(); working.addAll(sorted) },
            onMove = { from, to -> working.moveByKey(from, to) { it.key } },
            onEnd = { vm.commitAlbumOrder(working.map { it.key }) },
        ),
    )
    val list: List<Album> = if (reorder.isDragging) working else sorted

    Column(Modifier.fillMaxSize()) {
        SortBar(vm.albumSort, ALBUM_SORT_KEYS, { vm.changeAlbumSort(it); scope.launch { listState.scrollToItem(0) } })
        if (list.isEmpty()) EmptyHint(stringResource(R.string.nothing_found)) else
        FastScrollContainer(listState) {
        LazyColumn(Modifier.fillMaxSize(), state = listState) {
            itemsIndexed(list, key = { _, a -> a.key }) { _, a ->
                ListItem(
                    modifier = reorderableItem(reorder, a.key).pressableRow({ vm.push(Screen.AlbumScreen(a.key)) }),
                    colors = ListItemDefaults.colors(containerColor = Color.Transparent),
                    leadingContent = { Cover(a.tracks.firstOrNull()?.uri, 56.dp) },
                    headlineContent = { Text(albumText(a.name), maxLines = 1, overflow = TextOverflow.Ellipsis) },
                    supportingContent = {
                        Text("${artistText(a.artist)} · ${tracksCount(a.tracks.size)}", maxLines = 1, overflow = TextOverflow.Ellipsis)
                    },
                )
            }
        }
        }
    }
}

@Composable
private fun PlaylistsTab(vm: PlayerViewModel) {
    val query = vm.activeQuery
    val all = vm.sortedPlaylists
    val favoritesName = stringResource(R.string.favorites_name)
    val sorted = remember(all, query, favoritesName) {
        if (query.isEmpty()) all else all.filter { it.matches(query, if (it.id == FAVORITES_ID) favoritesName else it.name) }
    }
    val working = remember { mutableStateListOf<Playlist>() }
    val listState = rememberLazyListState()
    val scope = rememberCoroutineScope()
    val reorder = rememberReorderState(
        listState,
        ReorderCallbacks(
            canDrag = { it is String && it != FAVORITES_ID && vm.activeQuery.isEmpty() }, // "Liked tracks" are pinned at the top
            onStart = { working.clear(); working.addAll(sorted) },
            onMove = { from, to -> working.moveByKey(from, to) { it.id } },
            onEnd = { vm.commitPlaylistOrder(working.map { it.id }) },
        ),
    )
    val list: List<Playlist> = if (reorder.isDragging) working else sorted

    Column(Modifier.fillMaxSize()) {
        if (vm.playlists.isNotEmpty()) {
            SortBar(vm.playlistSort, PLAYLIST_SORT_KEYS, { vm.changePlaylistSort(it); scope.launch { listState.scrollToItem(0) } })
        }
        FastScrollContainer(listState, headerCount = 1) {
        LazyColumn(Modifier.fillMaxSize(), state = listState) {
            item {
                ListItem(
                    modifier = Modifier.pressableRow({ vm.newPlaylistFirstTrack = null; vm.newPlaylistDialog = true }),
                    colors = ListItemDefaults.colors(containerColor = Color.Transparent),
                    leadingContent = { Icon(Icons.Default.Add, null, tint = MaterialTheme.colorScheme.primary) },
                    headlineContent = { Text(stringResource(R.string.new_playlist), color = MaterialTheme.colorScheme.primary) },
                )
                HorizontalDivider()
            }
            if (vm.playlists.isEmpty()) {
                item { Text(stringResource(R.string.no_playlists_yet), Modifier.padding(24.dp), color = MaterialTheme.colorScheme.onSurfaceVariant) }
            } else if (list.isEmpty()) {
                item { Text(stringResource(R.string.nothing_found), Modifier.padding(24.dp), color = MaterialTheme.colorScheme.onSurfaceVariant) }
            }
            itemsIndexed(list, key = { _, p -> p.id }) { _, p ->
                val n = vm.playlistTracks(p).size
                ListItem(
                    modifier = reorderableItem(reorder, p.id).pressableRow({ vm.push(Screen.PlaylistScreen(p.id)) }),
                    colors = ListItemDefaults.colors(containerColor = Color.Transparent),
                    leadingContent = {
                        if (p.id == FAVORITES_ID) Icon(Icons.Default.Favorite, null, tint = MaterialTheme.colorScheme.primary)
                        else Icon(Icons.AutoMirrored.Filled.PlaylistPlay, null)
                    },
                    headlineContent = { Text(p.label(), maxLines = 1, overflow = TextOverflow.Ellipsis) },
                    supportingContent = { Text(tracksCount(n)) },
                    trailingContent = {
                        // The default playlist cannot be renamed or deleted
                        if (p.id != FAVORITES_ID) {
                            RowMenu(
                                listOf(
                                    MenuKind.RENAME to { vm.renameTarget = p },
                                    MenuKind.DELETE to { vm.deletePlaylist(p.id) },
                                ),
                            )
                        }
                    },
                )
            }
        }
        }
    }
}

// =====================================================================
// "Queues" section
// =====================================================================

/**
 * "Queues" section: on top a compact switch between the four queues (like the bottom bar, only smaller),
 * below it the tracks of the selected queue. Tracks can be reordered (long press or menu items), removed and played.
 */
@Composable
private fun QueuesTab(vm: PlayerViewModel) {
    Column(Modifier.fillMaxSize()) {
        QueueSwitcher(vm)
        HorizontalDivider(thickness = 0.5.dp, color = MaterialTheme.colorScheme.outlineVariant)
        // Switching the queue is the same horizontal slide as between sections, only twice as fast.
        // The direction depends on the queue number; each queue has its own list state.
        AnimatedContent(
            targetState = vm.selectedQueue,
            transitionSpec = {
                val dir = if (targetState > initialState) 1 else -1
                val spec = mtween<IntOffset>(QUEUE_SWITCH_MS, easing = FastOutSlowInEasing)
                (slideInHorizontally(spec) { it * dir }) togetherWith (slideOutHorizontally(spec) { -it * dir })
            },
            modifier = Modifier.fillMaxSize().clipToBounds(),
            label = "queueSwitch",
        ) { queueId ->
            // Opaque background: the outgoing and incoming lists do not show through each other
            Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
                QueueList(vm, queueId)
            }
        }
    }
}

private const val QUEUE_SWITCH_MS = 150

@Composable
private fun QueueList(vm: PlayerViewModel, queueId: Int) {
    val queue = vm.queues.getOrNull(queueId) ?: return
    val query = vm.activeQuery
    // The queue's track list is recomputed only when the queue itself or the library changes,
    // not on every recomposition (otherwise while the pager passes the list would be rebuilt every frame)
    val trackByUri = vm.trackByUri
    val all = remember(queue.trackUris, trackByUri) { queue.trackUris.mapNotNull { trackByUri[it] } }
    val shown = remember(all, query) { if (query.isEmpty()) all else all.filter { it.matches(query) } }
    val searching = query.isNotEmpty()
    TrackListScreen(
        vm = vm,
        header = "${queue.label()} · ${tracksCount(all.size)}",
        list = shown,
        emptyText = if (searching) stringResource(R.string.nothing_found) else stringResource(R.string.queue_empty, queue.label()),
        menuFor = { t ->
            val i = shown.indexOfFirst { it.uri == t.uri }
            buildList {
                // During search we do not change the order (same as with dragging)
                if (!searching && i > 0) add(MenuKind.MOVE_UP to { vm.moveInQueue(queue.id, t, -1) })
                if (!searching && i in 0 until shown.lastIndex) add(MenuKind.MOVE_DOWN to { vm.moveInQueue(queue.id, t, 1) })
                add(MenuKind.CREATE_STEMS to { vm.stemsTrack = t })
                add(MenuKind.REMOVE_FROM_QUEUE to { vm.removeFromQueue(queue.id, t) })
            }
        },
        sourceKey = "queue:${queue.id}",
        onReorder = if (searching) null else ({ uris -> vm.reorderQueueTracks(queue.id, uris) }),
    )
}

/** Compact queue switch: a capsule with four segments and a "pill" of the selected queue that moves over on a spring. */
@Composable
private fun QueueSwitcher(vm: PlayerViewModel) {
    val cs = MaterialTheme.colorScheme
    Box(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp)) {
        BoxWithConstraints(
            Modifier.fillMaxWidth().height(36.dp).clip(RoundedCornerShape(18.dp)).background(cs.surfaceContainerHigh),
        ) {
            val segW = maxWidth / QUEUE_COUNT
            val pillX by animateDpAsState(
                segW * vm.selectedQueue,
                mspring(dampingRatio = 0.75f, stiffness = 480f),
                label = "queuePill",
            )
            Box(
                Modifier
                    .offset(x = pillX)
                    .padding(3.dp)
                    .size(width = segW - 6.dp, height = 30.dp)
                    .background(cs.secondaryContainer, RoundedCornerShape(15.dp)),
            )
            Row(Modifier.fillMaxSize()) {
                vm.queues.forEach { q ->
                    val selected = vm.selectedQueue == q.id
                    val textColor by animateColorAsState(
                        if (selected) cs.onSecondaryContainer else cs.onSurfaceVariant, mtween(220), label = "queueText",
                    )
                    val src = remember { MutableInteractionSource() }
                    Box(
                        Modifier
                            .weight(1f)
                            .fillMaxHeight()
                            .pressScale(src, 0.95f)
                            .clickable(interactionSource = src, indication = null, role = Role.Tab) {
                                if (!selected) {
                                    vm.selectQueue(q.id)
                                    vm.searchQuery = "" // each queue has its own list: the old query does not apply to the new one
                                }
                            },
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            q.label(),
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                            color = textColor,
                            maxLines = 1,
                            softWrap = false,
                        )
                    }
                }
            }
        }
    }
}

// =====================================================================
// Album and playlist screens
// =====================================================================

@Composable
private fun AlbumScreen(vm: PlayerViewModel, key: String) {
    val album = vm.albums.find { it.key == key }
    if (album == null) { EmptyHint(stringResource(R.string.album_not_found)); return }
    TrackListScreen(
        vm = vm,
        header = "${artistText(album.artist)} · ${tracksCount(album.tracks.size)}",
        list = album.tracks,
        showCovers = false, // inside an album all tracks share one cover: we show it once at the top
        coverUri = album.tracks.firstOrNull()?.uri,
        menuFor = { t ->
            listOf(
                MenuKind.ADD_TO_PLAYLIST to { vm.trackForPlaylist = t },
                MenuKind.ADD_TO_QUEUE to { vm.trackForQueue = t },
                MenuKind.CREATE_STEMS to { vm.stemsTrack = t },
            )
        },
        sourceKey = "album:$key",
    )
}

@Composable
private fun PlaylistScreen(vm: PlayerViewModel, id: String) {
    val pl = vm.playlists.find { it.id == id }
    if (pl == null) { EmptyHint(stringResource(R.string.playlist_not_found)); return }
    val list = vm.playlistTracks(pl).distinctBy { it.uri }
    TrackListScreen(
        vm = vm,
        header = tracksCount(list.size),
        list = list,
        emptyText = stringResource(R.string.playlist_empty),
        menuFor = { t ->
            listOf(
                MenuKind.ADD_TO_QUEUE to { vm.trackForQueue = t },
                MenuKind.CREATE_STEMS to { vm.stemsTrack = t },
                MenuKind.REMOVE_FROM_PLAYLIST to { vm.removeFromPlaylist(pl.id, t) },
            )
        },
        sourceKey = "playlist:$id",
        onReorder = { uris -> vm.reorderPlaylistTracks(pl.id, uris) },
    )
}

@Composable
private fun TrackListScreen(
    vm: PlayerViewModel,
    header: String,
    list: List<Track>,
    emptyText: String = stringResource(R.string.no_tracks),
    showCovers: Boolean = true,
    /** If set, a large cover is shown above the header (album screen). */
    coverUri: String? = null,
    menuFor: (Track) -> List<Pair<MenuKind, () -> Unit>>,
    /** List key (album/playlist): the "Play" button uses it to know the queue was started from here. */
    sourceKey: String,
    /** If set, tracks can be dragged (long press); receives the new order of URIs. */
    onReorder: ((List<String>) -> Unit)? = null,
) {
    val working = remember { mutableStateListOf<Track>() }
    val listState = rememberLazyListState()
    val reorder = rememberReorderState(
        listState,
        ReorderCallbacks(
            canDrag = { onReorder != null && it is String },
            onStart = { working.clear(); working.addAll(list) },
            onMove = { from, to -> working.moveByKey(from, to) { it.uri } },
            onEnd = { onReorder?.invoke(working.map { it.uri }) },
        ),
    )
    val shown: List<Track> = if (reorder.isDragging) working else list

    FastScrollContainer(listState, headerCount = 1) {
    LazyColumn(Modifier.fillMaxSize(), state = listState) {
        item {
            Column(
                Modifier.fillMaxWidth().padding(16.dp),
                horizontalAlignment = if (coverUri != null) Alignment.CenterHorizontally else Alignment.Start,
            ) {
                if (coverUri != null) {
                    Cover(coverUri, ALBUM_COVER_SIZE)
                    Spacer(Modifier.height(16.dp))
                }
                Text(header, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Spacer(Modifier.height(12.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    // While the queue plays from this list, the button turns into "Pause" and pauses playback
                    val listPlaying = vm.playingSource == sourceKey && vm.currentId != null && vm.uiPlaying
                    ActionPill(
                        stringResource(if (listPlaying) R.string.pause else R.string.play),
                        if (listPlaying) Icons.Default.Pause else Icons.Default.PlayArrow,
                        primary = true, enabled = list.isNotEmpty(),
                        onClick = { vm.toggleList(list, sourceKey) },
                    )
                    ActionPill(
                        stringResource(R.string.shuffle_list), Icons.Default.Shuffle, primary = false, enabled = list.isNotEmpty(),
                        onClick = { vm.playShuffled(list, sourceKey) }, spin = true,
                    )
                }
            }
        }
        if (list.isEmpty()) item { Text(emptyText, Modifier.padding(24.dp), color = MaterialTheme.colorScheme.onSurfaceVariant) }
        itemsIndexed(shown, key = { _, t -> t.uri }) { i, t ->
            TrackRow(
                t, vm.currentId == t.uri, i + 1, { vm.play(shown, i, source = sourceKey) }, menuFor(t),
                if (onReorder != null) reorderableItem(reorder, t.uri) else Modifier.animateItem(
                    fadeInSpec = null,
                    fadeOutSpec = null,
                    placementSpec = if (FastScroll.active || PowerSave.reduceMotion) null else mspring(
                        stiffness = androidx.compose.animation.core.Spring.StiffnessMediumLow,
                        visibilityThreshold = androidx.compose.ui.unit.IntOffset.Companion.VisibilityThreshold,
                    ),
                ),
                showCover = showCovers,
            )
        }
    }
    }
}

// =====================================================================
// Shared elements
// =====================================================================

@Composable
private fun TrackRow(
    track: Track,
    current: Boolean,
    number: Int,
    onClick: () -> Unit,
    menu: List<Pair<MenuKind, () -> Unit>>,
    modifier: Modifier = Modifier,
    showCover: Boolean = true,
) {
    val color by animateColorAsState(
        if (current) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
        mtween(300), label = "trackColor",
    )
    ListItem(
        modifier = modifier.pressableRow(onClick, highlighted = current),
        colors = ListItemDefaults.colors(containerColor = Color.Transparent),
        leadingContent = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                // Sequence number (up to 4-5 digits fit without wrapping); for the playing track a triangle instead of it
                Box(Modifier.width(TRACK_NUMBER_WIDTH), contentAlignment = Alignment.Center) {
                    if (current) {
                        Icon(Icons.Default.PlayArrow, stringResource(R.string.now_playing), Modifier.size(22.dp), tint = MaterialTheme.colorScheme.primary)
                    } else {
                        Text(
                            number.toString(),
                            style = MaterialTheme.typography.labelMedium.copy(fontFeatureSettings = "tnum"),
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            softWrap = false,
                        )
                    }
                }
                if (showCover) {
                    Spacer(Modifier.width(8.dp))
                    Cover(track.uri, TRACK_COVER_SIZE)
                }
            }
        },
        headlineContent = { Text(track.title, maxLines = 1, overflow = TextOverflow.Ellipsis, color = color) },
        supportingContent = { Text(artistText(track.artist), maxLines = 1, overflow = TextOverflow.Ellipsis) },
        trailingContent = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (track.durationMs > 0) Text(formatTime(track.durationMs), style = MaterialTheme.typography.bodySmall)
                RowMenu(menu)
            }
        },
    )
}

@Composable
private fun RowMenu(items: List<Pair<MenuKind, () -> Unit>>) = AppMenu(items)

/** Cover size in track lists (smaller than the 56 dp in "Albums"). */
private val TRACK_COVER_SIZE = 44.dp
private val TRACK_NUMBER_WIDTH = 36.dp

/** Cover size on the album screen: slightly smaller than in the player. */
private val ALBUM_COVER_SIZE = 200.dp

/** Cover size in the full-screen player. The mini player decodes the cover at the same size so that it is already in the cache when the player opens. */
private val PLAYER_COVER_SIZE = 280.dp

/** Height of everything in the player below the cover (badge, title, progress bar, buttons, sound panel) with a margin. The rest goes to the cover. */
private val PLAYER_CONTENT_RESERVE = 400.dp

/** No more than two simultaneous cover decodes, so that list scrolling does not clog the CPU. */
private val coverGate = Semaphore(2)

/** In-memory cover cache; on top of it works the disk cache [CoverStore] (survives an app restart). */
private val coverCache = object : LruCache<String, ImageBitmap>(24 * 1024 * 1024) {
    override fun sizeOf(key: String, value: ImageBitmap): Int = value.width * value.height * 4
}

/** Intensive mode: the in-memory cover cache is three times smaller (fewer live images on the heap, less garbage collector work). */
internal fun applyCoverCachePolicy() {
    coverCache.resize(if (PowerSave.intensiveNow) 8 * 1024 * 1024 else 24 * 1024 * 1024)
}

@Composable
private fun Cover(uri: String?, size: Dp, decodeSize: Dp = size) {
    val ctx = LocalContext.current
    val targetPx = with(LocalDensity.current) { decodeSize.roundToPx() }
    val key = "$uri@${CoverStore.tierPx(targetPx)}"
    val fastScrolling = FastScroll.active
    val bmp by produceState<ImageBitmap?>(if (uri == null) null else coverCache.get(key), key, fastScrolling) {
        if (uri == null) {
            value = null
            return@produceState
        }
        val cached = coverCache.get(key)
        if (cached != null) {
            value = cached
            return@produceState
        }
        // While the thumb is dragged we do not load new covers: otherwise the list jitters and flickers
        if (fastScrolling) return@produceState
        value = withContext(Dispatchers.IO) { coverGate.withPermit { CoverStore.load(ctx, uri, targetPx) } }
            ?.also { coverCache.put(key, it) }
    }
    Box(
        Modifier.size(size).clip(RoundedCornerShape(8.dp)).background(MaterialTheme.colorScheme.surfaceVariant),
        contentAlignment = Alignment.Center,
    ) {
        Crossfade(targetState = bmp, animationSpec = mtween(if (fastScrolling) 0 else 200), label = "cover") { b ->
            if (b != null) Image(b, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
            else Icon(Icons.Default.MusicNote, null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

/**
 * Playlist picker window for a track (the heart in the player works like the "plus" in Spotify; the "Add to playlist" item opens the same window).
 * Tapping a playlist adds the track or, if it is already there, removes it. A checkmark shows which playlists already contain the track.
 * At the top, outside the scroll area, "Liked tracks" is pinned with a divider; below are the other playlists in the same order as in the "Playlists" section.
 */
@Composable
private fun AddToPlaylistDialog(vm: PlayerViewModel, track: Track) {
    // We fix the order on open: otherwise with sorting "by modification date" rows would jump after every tap
    val order = remember { vm.sortedPlaylists.map { it.id } }
    val byId = vm.playlists.associateBy { it.id }
    val favorites = byId[FAVORITES_ID]
    val others = order.filter { it != FAVORITES_ID }.mapNotNull { byId[it] }
    val close = { vm.trackForPlaylist = null }

    Dialog(onDismissRequest = close, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Surface(
            shape = RoundedCornerShape(12.dp),
            color = MaterialTheme.colorScheme.surfaceContainerHigh,
            modifier = Modifier.padding(horizontal = 16.dp).widthIn(max = 560.dp).fillMaxWidth(),
        ) {
            Column(Modifier.heightIn(max = (LocalConfiguration.current.screenHeightDp * 0.75f).dp)) {
                Text(
                    stringResource(R.string.menu_add_to_playlist),
                    style = MaterialTheme.typography.titleMedium,
                    modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 16.dp, bottom = 8.dp),
                )
                if (favorites != null) {
                    PlaylistPickRow(vm, favorites, track, favorite = true)
                    HorizontalDivider()
                }
                LazyColumn(Modifier.weight(1f, fill = false)) {
                    items(others, key = { it.id }) { p -> PlaylistPickRow(vm, p, track, favorite = false) }
                }
                HorizontalDivider()
                Row(Modifier.fillMaxWidth().padding(horizontal = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                    TextButton(onClick = {
                        vm.newPlaylistFirstTrack = track
                        vm.newPlaylistDialog = true
                        close()
                    }) {
                        Icon(Icons.Default.Add, null, Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(stringResource(R.string.new_playlist))
                    }
                    Spacer(Modifier.weight(1f))
                    TextButton(onClick = close) { Text(stringResource(R.string.done)) }
                }
            }
        }
    }
}

/** Compact playlist row in the picker: name, track count and a checkmark if the track is already in this playlist. */
@Composable
private fun PlaylistPickRow(vm: PlayerViewModel, p: Playlist, track: Track, favorite: Boolean) {
    val n = vm.playlistTracks(p).size
    val contains = track.uri in p.trackUris
    Row(
        Modifier.fillMaxWidth().clickable { vm.togglePlaylistMembership(p.id, track) }
            .heightIn(min = 48.dp).padding(horizontal = 16.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (favorite) Icon(Icons.Default.Favorite, null, Modifier.size(20.dp), tint = MaterialTheme.colorScheme.primary)
        else Icon(Icons.AutoMirrored.Filled.PlaylistPlay, null, Modifier.size(20.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
        Column(Modifier.weight(1f).padding(horizontal = 12.dp)) {
            Text(p.label(), style = MaterialTheme.typography.bodyMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(
                tracksCount(n),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Box(Modifier.size(20.dp)) {
            if (contains) Icon(Icons.Default.Check, stringResource(R.string.cd_in_playlist), tint = MaterialTheme.colorScheme.primary)
        }
    }
}

/**
 * Queue picker window for a track (the queue button in the player and the "Add to queue" item in the "⋮" menu).
 * Looks the same as the playlist window, but rows are larger: there are always four queues. A tap adds the track to the end of the queue
 * or, if it is already there, removes it; a checkmark shows which queues already contain the track.
 */
@Composable
private fun AddToQueueDialog(vm: PlayerViewModel, track: Track) {
    val close = { vm.trackForQueue = null }
    Dialog(onDismissRequest = close, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Surface(
            shape = RoundedCornerShape(12.dp),
            color = MaterialTheme.colorScheme.surfaceContainerHigh,
            modifier = Modifier.padding(horizontal = 16.dp).widthIn(max = 560.dp).fillMaxWidth(),
        ) {
            Column {
                Text(
                    stringResource(R.string.menu_add_to_queue),
                    style = MaterialTheme.typography.titleMedium,
                    modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 16.dp, bottom = 8.dp),
                )
                vm.queues.forEach { q -> QueuePickRow(vm, q, track) }
                HorizontalDivider()
                Row(Modifier.fillMaxWidth().padding(horizontal = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                    Spacer(Modifier.weight(1f))
                    TextButton(onClick = close) { Text(stringResource(R.string.done)) }
                }
            }
        }
    }
}

/** Spacious queue row in the picker: name, track count and a checkmark if the track is already in this queue. */
@Composable
private fun QueuePickRow(vm: PlayerViewModel, q: PlayQueue, track: Track) {
    val n = vm.queueTracks(q).size
    val contains = track.uri in q.trackUris
    Row(
        Modifier.fillMaxWidth().clickable { vm.toggleQueueMembership(q.id, track) }
            .heightIn(min = 64.dp).padding(horizontal = 16.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            Icons.AutoMirrored.Filled.QueueMusic, null, Modifier.size(24.dp),
            tint = if (contains) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Column(Modifier.weight(1f).padding(horizontal = 16.dp)) {
            Text(q.label(), style = MaterialTheme.typography.bodyLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(
                tracksCount(n),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Box(Modifier.size(24.dp)) {
            if (contains) Icon(Icons.Default.Check, stringResource(R.string.cd_in_queue), tint = MaterialTheme.colorScheme.primary)
        }
    }
}

@Composable
private fun NameDialog(title: String, initial: String, onConfirm: (String) -> Unit, onDismiss: () -> Unit) {
    var text by remember { mutableStateOf(initial) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = { OutlinedTextField(text, { text = it }, singleLine = true, label = { Text(stringResource(R.string.name_label)) }) },
        confirmButton = { TextButton(onClick = { onConfirm(text) }, enabled = text.isNotBlank()) { Text("OK") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel)) } },
    )
}

// =====================================================================
// Mini player and full player
// =====================================================================

@Composable
private fun MiniPlayer(vm: PlayerViewModel, onClick: () -> Unit = { vm.openPlayer() }, showProgress: Boolean = false) {
    val t = vm.currentTrack
    Surface(
        color = MaterialTheme.colorScheme.surfaceContainer,
        modifier = Modifier.fillMaxWidth().clickable(onClick = onClick),
    ) {
        Column {
            if (showProgress) MiniProgress(vm, t?.durationMs ?: 0L)
            Row(Modifier.padding(horizontal = 12.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                Cover(t?.uri, 44.dp, decodeSize = PLAYER_COVER_SIZE)
                Column(Modifier.weight(1f).padding(horizontal = 12.dp)) {
                    Text(t?.title ?: "…", maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.titleSmall)
                    Text(artistText(t?.artist.orEmpty()), maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.bodySmall)
                }
                PlayPauseButton(vm.uiPlaying, { vm.togglePlay() }, buttonSize = 40.dp, iconSize = 20.dp)
                Spacer(Modifier.width(4.dp))
                SkipButton(Icons.Default.SkipNext, stringResource(R.string.next), 1, { vm.next() }, boxSize = 44.dp, iconSize = 26.dp)
            }
        }
    }
}

/** Full-screen player. Drawn as a separate layer above the app, so it has its own header and its own insets for the system bars. */
@Composable
private fun PlayerScreen(vm: PlayerViewModel) {
    val t = vm.currentTrack
    var showInfo by remember { mutableStateOf(false) }
    Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
        Column(
            Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding().padding(horizontal = 24.dp),
        ) {
            Row(Modifier.fillMaxWidth().height(56.dp), verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = { vm.pop() }) {
                    Icon(Icons.Default.KeyboardArrowDown, contentDescription = stringResource(R.string.cd_collapse))
                }
                Text(
                    stringResource(R.string.now_playing),
                    style = MaterialTheme.typography.titleMedium,
                    modifier = Modifier.padding(start = 8.dp),
                )
                Spacer(Modifier.weight(1f))
                // "Track info" sits in the top right corner, on the same line as the "Now playing" label
                TrackInfoButton(enabled = t != null) { showInfo = true }
            }
            // The "Lyrics" button sits right under the "i" button; we raise the row so there is no gap between the buttons
            Row(Modifier.fillMaxWidth().height(40.dp).offset(y = (-8).dp), verticalAlignment = Alignment.CenterVertically) {
                Spacer(Modifier.weight(1f))
                LyricsButton(enabled = t != null) { vm.openLyrics() }
            }
            // The cover grows on tall screens so that the player fills the full height with no empty strip at the bottom.
            // On short screens the content scrolls: the sound panel does not fit next to the cover.
            BoxWithConstraints(Modifier.weight(1f).fillMaxWidth()) {
                val lo = minOf(PLAYER_COVER_SIZE, maxWidth)
                val hi = maxOf(lo, maxWidth)
                val coverSize = minOf(maxOf(maxHeight - PLAYER_CONTENT_RESERVE, lo), hi)
                Column(
                    Modifier.fillMaxWidth().heightIn(min = maxHeight).verticalScroll(rememberScrollState()),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center,
                ) {
                    QualityBadge(t?.info)
                    Spacer(Modifier.height(12.dp))
                    Cover(t?.uri, coverSize)
                    Spacer(Modifier.height(24.dp))
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        QueueButton(inQueue = t != null && t.uri in vm.queuedUris, enabled = t != null) {
                            t?.let { vm.trackForQueue = it }
                        }
                        AnimatedContent(
                            targetState = t,
                            modifier = Modifier.weight(1f).padding(horizontal = 8.dp),
                            transitionSpec = { fadeIn(mtween(250)) togetherWith fadeOut(mtween(150)) },
                            label = "nowPlayingTitle",
                        ) { tr ->
                            Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
                                Text(
                                    tr?.title ?: "", style = MaterialTheme.typography.titleLarge,
                                    maxLines = 2, overflow = TextOverflow.Ellipsis, textAlign = TextAlign.Center,
                                )
                                Text(
                                    artistText(tr?.artist.orEmpty()), style = MaterialTheme.typography.bodyLarge,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }
                        SaveToPlaylistButton(saved = t != null && t.uri in vm.savedUris, trackKey = t?.uri, enabled = t != null) {
                            t?.let { vm.openAddToPlaylist(it) }
                        }
                    }
                    Spacer(Modifier.height(16.dp))
                    SeekBar(vm, t?.durationMs ?: 0L)
                    Spacer(Modifier.height(8.dp))
                    PlayerControls(vm)
                    Spacer(Modifier.height(16.dp))
                    SoundPanel(vm)
                }
            }
        }
    }

    if (showInfo && t != null) TrackInfoDialog(vm, t) { showInfo = false }
}

/**
 * Queue button to the left of the title: opens the queue picker window (there are four in total) the track is added to.
 * The icon is filled with the theme color if the track is already in at least one queue.
 */
@Composable
private fun QueueButton(inQueue: Boolean, enabled: Boolean, onClick: () -> Unit) {
    val tint = if (inQueue) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
    Box(
        Modifier.size(40.dp).clip(CircleShape).clickable(enabled = enabled, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            Icons.AutoMirrored.Filled.QueueMusic,
            contentDescription = stringResource(if (inQueue) R.string.cd_edit_queues else R.string.menu_add_to_queue),
            tint = tint,
        )
    }
}

/** Round "i" button in the top right corner of the player: opens a window with all data about the track. */
@Composable
private fun TrackInfoButton(enabled: Boolean, onClick: () -> Unit) {
    val c = MaterialTheme.colorScheme.onSurfaceVariant
    Box(
        Modifier.size(40.dp).clip(CircleShape).clickable(enabled = enabled, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Box(Modifier.size(26.dp).border(1.5.dp, c, CircleShape), contentAlignment = Alignment.Center) {
            Text(
                "i", color = c, fontSize = 15.sp, fontWeight = FontWeight.Bold,
                fontFamily = FontFamily.Serif, fontStyle = FontStyle.Italic,
            )
        }
    }
}

/** Heart to the right of the title (like the "plus" in Spotify): opens the playlist picker window. Filled if the track is already in at least one playlist. */
@Composable
private fun SaveToPlaylistButton(saved: Boolean, trackKey: Any?, enabled: Boolean, onClick: () -> Unit) {
    AnimatedHeart(
        saved = saved, trackKey = trackKey, enabled = enabled,
        description = stringResource(if (saved) R.string.cd_edit_playlists else R.string.menu_add_to_playlist),
        onClick = onClick,
    )
}

/** "Track info" window: tags and file properties (without the folder path). */
@Composable
private fun TrackInfoDialog(vm: PlayerViewModel, track: Track, onDismiss: () -> Unit) {
    val ctx = LocalContext.current
    val channels = remember(track.uri) { vm.currentChannelCount() }
    val sections by produceState<List<TrackDetails.Section>?>(null, track.uri) {
        value = TrackDetails.load(ctx, track, channels)
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.track_info_title)) },
        text = {
            val list = sections
            if (list == null) {
                Box(Modifier.fillMaxWidth().padding(24.dp), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator()
                }
            } else {
                Column(Modifier.verticalScroll(rememberScrollState())) {
                    list.forEachIndexed { si, section ->
                        if (si > 0) Spacer(Modifier.height(12.dp))
                        Text(section.title, style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.primary)
                        Spacer(Modifier.height(4.dp))
                        section.rows.forEach { (label, value) ->
                            Row(Modifier.fillMaxWidth().padding(vertical = 4.dp)) {
                                Text(
                                    label, Modifier.weight(0.42f),
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                                Text(value, Modifier.weight(0.58f), style = MaterialTheme.typography.bodyMedium)
                            }
                        }
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.close)) } },
    )
}

/**
 * Rounded badge above the cover: format and quality of the playing track ("MP3 / 192 kbps", "FLAC / 24 Bit – 96 kHz").
 * The color depends on the quality "rarity" (see [QualityTier]). The height is reserved so the cover does not jump on track change.
 */
@Composable
private fun QualityBadge(info: AudioInfo?) {
    Box(Modifier.height(28.dp), contentAlignment = Alignment.Center) {
        AnimatedContent(
            targetState = info?.takeIf { it.format.isNotEmpty() },
            transitionSpec = { fadeIn(mtween(250)) togetherWith fadeOut(mtween(150)) },
            label = "qualityBadge",
        ) { q ->
            if (q != null) {
                val tier = q.tier()
                Text(
                    q.label(),
                    color = tier.fg,
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    modifier = Modifier
                        .background(Brush.horizontalGradient(listOf(tier.from, tier.to)), RoundedCornerShape(50))
                        .padding(horizontal = 14.dp, vertical = 5.dp),
                )
            }
        }
    }
}

/**
 * Quick sound settings right in the player: a row of "Bass", "Treble", "Subsonic", "EQ", "Speed" buttons.
 * Tapping "Bass", "Treble", "Subsonic" and "Speed" opens a window with the same switch and slider as in settings;
 * "EQ" opens the equalizer. Enabled effects are highlighted in the accent color.
 */
@Composable
private fun SoundPanel(vm: PlayerViewModel) {
    var dialog by remember { mutableStateOf<Int?>(null) }
    val lk = PowerSave.intensive // intensive mode: all buttons are locked
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        SoundButton("Bass", Icons.Default.Speaker, vm.bassEnabled && !lk, Modifier.weight(1f), lk) { dialog = 0 }
        SoundButton("Treble", Icons.Default.GraphicEq, vm.trebleEnabled && !lk, Modifier.weight(1f), lk) { dialog = 1 }
        SoundButton("Subsonic", Icons.Default.Waves, vm.subEnabled && !lk, Modifier.weight(1f), lk) { dialog = 2 }
        SoundButton("EQ", Icons.Default.Equalizer, vm.eqMode != EqMode.OFF && !lk, Modifier.weight(1f), lk) { vm.openPlayerEqualizer() }
        // The enabled speed is shown right on the tile ("1.5x")
        SoundButton(
            if (vm.speedEnabled && !lk) speedLabel(vm.speedValue) else "Speed",
            Icons.Default.Speed, vm.speedEnabled && !lk, Modifier.weight(1f), lk,
        ) { dialog = 3 }
    }
    dialog?.let { d ->
        AlertDialog(
            onDismissRequest = { dialog = null },
            confirmButton = { TextButton(onClick = { dialog = null }) { Text(stringResource(R.string.done)) } },
            text = {
                when (d) {
                    0 -> BassControl(vm)
                    1 -> TrebleControl(vm)
                    2 -> SubsonicControl(vm)
                    else -> SpeedControl(vm)
                }
            },
        )
    }
}

/**
 * Quick sound setting button in a minimalist style: no background or border, just an icon and a label.
 * Off is dimmed, on is tinted with the theme accent color and gets a small dot below.
 */
@Composable
private fun SoundButton(label: String, icon: ImageVector, active: Boolean, modifier: Modifier, locked: Boolean = false, onClick: () -> Unit) {
    val cs = MaterialTheme.colorScheme
    val fg by animateColorAsState(
        if (active) cs.primary else cs.onSurfaceVariant.copy(alpha = 0.6f),
        mtween(220), label = "soundTileFg",
    )
    val dot by animateColorAsState(
        if (active) cs.primary else Color.Transparent,
        mtween(220), label = "soundTileDot",
    )
    val source = remember { MutableInteractionSource() }
    Column(
        modifier
            .pressScale(source, pressedScale = 0.92f)
            .graphicsLayer { alpha = if (locked) 0.38f else 1f }
            .clickable(interactionSource = source, indication = null, enabled = !locked, onClick = onClick)
            .padding(vertical = 6.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Icon(icon, contentDescription = null, tint = fg, modifier = Modifier.size(22.dp))
        Spacer(Modifier.height(4.dp))
        Text(label, color = fg, fontSize = 11.sp, fontWeight = FontWeight.Medium, maxLines = 1, softWrap = false)
        Spacer(Modifier.height(5.dp))
        Box(Modifier.size(4.dp).background(dot, CircleShape))
    }
}

/** Common look of an effect setting: title, caption, switch and slider. The same for bass, treble and the subsonic filter. */
@Composable
private fun FxControl(
    title: String,
    enabled: Boolean,
    valueText: String,
    value: Float,
    range: ClosedFloatingPointRange<Float>,
    steps: Int,
    onToggle: (Boolean) -> Unit,
    onValue: (Float) -> Unit,
    onFinish: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val locked = PowerSave.intensive
    Column(modifier.fillMaxWidth()) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(title, style = MaterialTheme.typography.titleSmall)
                Text(
                    when {
                        locked -> stringResource(R.string.locked_by_intensive)
                        enabled -> valueText
                        else -> stringResource(R.string.fx_off)
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            AppSwitch(checked = enabled && !locked, onCheckedChange = onToggle, enabled = !locked)
        }
        Slider(
            value = value,
            onValueChange = onValue,
            onValueChangeFinished = onFinish,
            valueRange = range,
            steps = steps,
            enabled = enabled && !locked,
        )
    }
}

/** Bass boost: switch and a 0...+15 dB slider. Works independently of the equalizer. */
@Composable
private fun BassControl(vm: PlayerViewModel, modifier: Modifier = Modifier) = FxControl(
    title = stringResource(R.string.bass_title),
    enabled = vm.bassEnabled,
    valueText = stringResource(R.string.fmt_plus_db, vm.bassDb.roundToInt()),
    value = vm.bassDb,
    range = 0f..AudioFx.BASS_MAX_DB,
    steps = AudioFx.BASS_MAX_DB.toInt() - 1,
    onToggle = { vm.changeBassEnabled(it) },
    onValue = { vm.changeBassDb(it) },
    onFinish = { vm.commitSound() },
    modifier = modifier,
)

/** Treble (high frequency) boost: switch and a 0...+15 dB slider. */
@Composable
private fun TrebleControl(vm: PlayerViewModel, modifier: Modifier = Modifier) = FxControl(
    title = stringResource(R.string.treble_title),
    enabled = vm.trebleEnabled,
    valueText = stringResource(R.string.fmt_plus_db, vm.trebleDb.roundToInt()),
    value = vm.trebleDb,
    range = 0f..AudioFx.TREBLE_MAX_DB,
    steps = AudioFx.TREBLE_MAX_DB.toInt() - 1,
    onToggle = { vm.changeTrebleEnabled(it) },
    onValue = { vm.changeTrebleDb(it) },
    onFinish = { vm.commitSound() },
    modifier = modifier,
)

/**
 * Playback speed: switch and a slider from −3x (3 times slower) to 3x (3 times faster)
 * in steps of 0.1, plus fine-tuning buttons.
 */
@Composable
private fun SpeedControl(vm: PlayerViewModel, modifier: Modifier = Modifier) {
    Column(modifier.fillMaxWidth()) {
        FxControl(
            title = stringResource(R.string.speed_title),
            enabled = vm.speedEnabled,
            valueText = speedLabel(vm.speedValue) +
                when {
                    vm.speedValue > 0f -> " · " + stringResource(R.string.speed_faster_word)
                    vm.speedValue < 0f -> " · " + stringResource(R.string.speed_slower_word)
                    else -> " · " + stringResource(R.string.speed_normal_word)
                },
            value = vm.speedValue,
            range = AudioFx.SPEED_MIN..AudioFx.SPEED_MAX,
            steps = 39,
            onToggle = { vm.changeSpeedEnabled(it) },
            onValue = { vm.changeSpeedValue(it) },
            onFinish = { vm.commitSound() },
        )
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            TextButton(
                onClick = { vm.changeSpeedValue(vm.speedValue - 0.1f); vm.commitSound() },
                enabled = !PowerSave.intensive && vm.speedEnabled && vm.speedValue > AudioFx.SPEED_MIN + 0.05f,
            ) { Text(stringResource(R.string.speed_slower)) }
            TextButton(
                onClick = { vm.changeSpeedValue(0f); vm.commitSound() },
                enabled = !PowerSave.intensive && vm.speedEnabled && vm.speedValue != 0f,
            ) { Text("1x") }
            TextButton(
                onClick = { vm.changeSpeedValue(vm.speedValue + 0.1f); vm.commitSound() },
                enabled = !PowerSave.intensive && vm.speedEnabled && vm.speedValue < AudioFx.SPEED_MAX - 0.05f,
            ) { Text(stringResource(R.string.speed_faster)) }
        }
    }
}

/** "1.5x" means 1.5 times faster, "−1.5x" means 1.5 times slower. */
private fun speedLabel(pos: Float): String {
    val v = AudioFx.speedLabelValue(pos)
    val num = "%.1f".format(kotlin.math.abs(v))
    return if (v < 0f) "−${num}x" else "${num}x"
}

/** Subsonic filter (cutting infrasonic frequencies): switch and an intensity slider 0...100 %. */
@Composable
private fun SubsonicControl(vm: PlayerViewModel, modifier: Modifier = Modifier) = FxControl(
    title = stringResource(R.string.subsonic_title),
    enabled = vm.subEnabled,
    valueText = "${vm.subLevel.roundToInt()} %",
    value = vm.subLevel,
    range = 0f..AudioFx.SUB_MAX,
    steps = 9,
    onToggle = { vm.changeSubEnabled(it) },
    onValue = { vm.changeSubLevel(it) },
    onFinish = { vm.commitSound() },
    modifier = modifier,
)

@Composable
private fun eqModeLabel(mode: EqMode): String = stringResource(
    when (mode) {
        EqMode.OFF -> R.string.eqmode_off
        EqMode.GLOBAL -> R.string.eqmode_global
        EqMode.PER_TRACK -> R.string.eqmode_per_track
    },
)

/**
 * Progress bar. The position is read on every frame but drawn right in the draw phase (drawBehind):
 * the state is read inside the draw block, so per-frame updates cause no recomposition at all.
 * Only the time label is recomposed, and only once a second.
 */
@Composable
private fun SeekBar(vm: PlayerViewModel, durationMs: Long) {
    val posState = remember { mutableLongStateOf(0L) }
    var dragFraction by remember { mutableStateOf<Float?>(null) }
    val total = durationMs.coerceAtLeast(1L)

    LaunchedEffect(vm.currentId, vm.isPlaying) {
        posState.longValue = vm.controller?.currentPosition ?: 0L
        if (vm.isPlaying) {
            while (true) {
                // Normally the position is read on every frame; in power saving modes rarely (every 0.25 or 1 s)
                val tick = PowerSave.progressTickMs()
                if (tick == 0L) withFrameNanos { } else delay(tick)
                if (dragFraction == null) {
                    posState.longValue = vm.controller?.currentPosition ?: posState.longValue
                }
            }
        }
    }

    val elapsedSec by remember(total) {
        derivedStateOf { (dragFraction?.let { (it * total).toLong() } ?: posState.longValue) / 1000 }
    }
    val totalText = remember(durationMs) { formatTime(durationMs) }
    val active = MaterialTheme.colorScheme.primary
    val inactive = MaterialTheme.colorScheme.surfaceVariant

    Column(Modifier.fillMaxWidth()) {
        Box(
            Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp)
                .height(36.dp)
                .pointerInput(total) {
                    detectTapGestures { offset ->
                        val target = ((offset.x / size.width).coerceIn(0f, 1f) * total).toLong()
                        posState.longValue = target
                        vm.seekTo(target)
                    }
                }
                .pointerInput(total) {
                    detectHorizontalDragGestures(
                        onDragStart = { offset -> dragFraction = (offset.x / size.width).coerceIn(0f, 1f) },
                        onDragEnd = {
                            dragFraction?.let { f ->
                                val target = (f * total).toLong()
                                posState.longValue = target
                                vm.seekTo(target)
                            }
                            dragFraction = null
                        },
                        onDragCancel = { dragFraction = null },
                    ) { change, _ ->
                        change.consume()
                        dragFraction = (change.position.x / size.width).coerceIn(0f, 1f)
                    }
                }
                .drawBehind {
                    val f = dragFraction ?: (posState.longValue.toFloat() / total).coerceIn(0f, 1f)
                    val trackH = 4.dp.toPx()
                    val cy = size.height / 2
                    val corner = CornerRadius(trackH / 2)
                    drawRoundRect(
                        inactive, topLeft = Offset(0f, cy - trackH / 2),
                        size = Size(size.width, trackH), cornerRadius = corner,
                    )
                    drawRoundRect(
                        active, topLeft = Offset(0f, cy - trackH / 2),
                        size = Size(size.width * f, trackH), cornerRadius = corner,
                    )
                    drawCircle(active, radius = 8.dp.toPx(), center = Offset(size.width * f, cy))
                },
        )
        Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp), horizontalArrangement = Arrangement.SpaceBetween) {
            Text(formatTime(elapsedSec * 1000), style = MaterialTheme.typography.bodySmall)
            Text(totalText, style = MaterialTheme.typography.bodySmall)
        }
    }
}

@Composable
private fun PlayerControls(vm: PlayerViewModel) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly, verticalAlignment = Alignment.CenterVertically) {
        ToggleIconButton(active = vm.shuffle, stateKey = vm.shuffle, onClick = { vm.toggleShuffle() }) { tint ->
            Icon(Icons.Default.Shuffle, stringResource(R.string.cd_shuffle), tint = tint)
        }
        SkipButton(Icons.Default.SkipPrevious, stringResource(R.string.previous), -1, { vm.prev() })
        PlayPauseButton(vm.uiPlaying, { vm.togglePlay() }, buttonSize = 72.dp, iconSize = 34.dp)
        SkipButton(Icons.Default.SkipNext, stringResource(R.string.next), 1, { vm.next() })
        ToggleIconButton(active = vm.repeat != Player.REPEAT_MODE_OFF, stateKey = vm.repeat, onClick = { vm.cycleRepeat() }) { tint ->
            AnimatedContent(
                targetState = vm.repeat == Player.REPEAT_MODE_ONE,
                transitionSpec = {
                    (scaleIn(mspring(dampingRatio = 0.6f, stiffness = 500f)) + fadeIn(mtween(120))) togetherWith
                        (scaleOut(mtween(100)) + fadeOut(mtween(100)))
                },
                label = "repeatIcon",
            ) { one ->
                Icon(if (one) Icons.Default.RepeatOne else Icons.Default.Repeat, stringResource(R.string.cd_repeat), tint = tint)
            }
        }
    }
}

// =====================================================================
// Settings
// =====================================================================

@Composable
private fun SettingsScreen(vm: PlayerViewModel, pickFolder: () -> Unit) {
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
        // ----- Folder -----
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text(stringResource(R.string.music_folder), style = MaterialTheme.typography.titleMedium)
            Surface(color = MaterialTheme.colorScheme.surfaceContainer, shape = RoundedCornerShape(12.dp), modifier = Modifier.fillMaxWidth()) {
                Column(Modifier.padding(16.dp)) {
                    Text(
                        vm.folder?.let { folderLabel(it) } ?: stringResource(R.string.folder_not_selected),
                        style = MaterialTheme.typography.bodyLarge,
                    )
                    if (vm.folder != null) {
                        Spacer(Modifier.height(4.dp))
                        Text(
                            if (vm.scanning) stringResource(R.string.scanning) else stringResource(R.string.tracks_found, vm.tracks.size),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
            Button(onClick = pickFolder, modifier = Modifier.fillMaxWidth()) {
                Icon(Icons.Default.FolderOpen, null); Spacer(Modifier.width(8.dp)); Text(stringResource(R.string.choose_folder))
            }
            // One button. In intensive mode it is the only way to refresh the list (quick scan),
            // in the other modes it is a full rescan, as before.
            FilledTonalButton(
                onClick = { vm.rescan(force = !PowerSave.intensive) },
                enabled = vm.folder != null && !vm.scanning,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Icon(Icons.Default.Refresh, null); Spacer(Modifier.width(8.dp))
                Text(stringResource(if (PowerSave.intensive) R.string.scan_folder else R.string.rescan_folder))
            }
            Text(
                stringResource(if (PowerSave.intensive) R.string.scan_hint_intensive else R.string.scan_hint_normal),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            // Cloud download (Dropbox) into a separate folder inside the music folder
            CloudSection(vm, pickFolder)
        }

        HorizontalDivider()

        // ----- Stems (AI): Open-Unmix models -----
        StemSettingsSection()
        HorizontalDivider()

        // ----- Theme -----
        Text(
            stringResource(R.string.theme),
            style = MaterialTheme.typography.titleMedium,
            modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 16.dp, bottom = 4.dp),
        )
        val themeModes = ThemeMode.entries
        val themeLocked = PowerSave.intensive
        SlidingSelector(
            labels = themeModes.map { stringResource(it.label) },
            icons = listOf(Icons.Default.LightMode, Icons.Default.DarkMode, Icons.Default.SettingsBrightness),
            selected = themeModes.indexOf(if (themeLocked) ThemeMode.DARK else vm.themeMode),
            onSelect = { vm.changeTheme(themeModes[it]) },
            modifier = Modifier.padding(horizontal = 16.dp),
            enabled = !themeLocked,
        )
        SelectorCaption(
            stringResource(if (themeLocked) R.string.theme_locked_caption else vm.themeMode.description),
        )
        Spacer(Modifier.height(8.dp))
        HorizontalDivider()

        // ----- Power efficiency -----
        Text(
            stringResource(R.string.power_title),
            style = MaterialTheme.typography.titleMedium,
            modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 16.dp, bottom = 4.dp),
        )
        val powerModes = PowerMode.entries
        SlidingSelector(
            labels = powerModes.map { stringResource(it.label) },
            icons = listOf(Icons.Default.BatteryFull, Icons.Default.BatteryStd, Icons.Default.BatteryAlert),
            selected = powerModes.indexOf(vm.powerMode),
            onSelect = { vm.changePowerMode(powerModes[it]) },
            modifier = Modifier.padding(horizontal = 16.dp),
        )
        SelectorCaption(stringResource(vm.powerMode.description))
        Spacer(Modifier.height(8.dp))
        HorizontalDivider()

        // ----- Sound -----
        Text(
            stringResource(R.string.sound_title),
            style = MaterialTheme.typography.titleMedium,
            modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 16.dp, bottom = 4.dp),
        )
        if (PowerSave.intensive) {
            Surface(
                color = MaterialTheme.colorScheme.secondaryContainer,
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp),
            ) {
                Text(
                    stringResource(R.string.intensive_sound_notice),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSecondaryContainer,
                    modifier = Modifier.padding(12.dp),
                )
            }
        }
        SwitchRow(
            title = stringResource(R.string.mono),
            subtitle = when {
                PowerSave.intensive -> stringResource(R.string.mono_sub_intensive)
                vm.monoEnabled -> stringResource(R.string.mono_sub_on)
                else -> stringResource(R.string.mono_sub_off)
            },
            checked = vm.monoEnabled || PowerSave.intensive,
            onChange = { vm.changeMono(it) },
            enabled = !PowerSave.intensive,
        )
        SwitchRow(
            title = stringResource(R.string.normalize),
            subtitle = stringResource(if (PowerSave.intensive) R.string.locked_by_intensive else R.string.normalize_sub),
            checked = vm.normalizeEnabled && !PowerSave.intensive,
            onChange = { vm.changeNormalize(it) },
            enabled = !PowerSave.intensive,
        )
        BassControl(vm, Modifier.padding(horizontal = 16.dp, vertical = 8.dp))
        TrebleControl(vm, Modifier.padding(horizontal = 16.dp, vertical = 8.dp))
        SubsonicControl(vm, Modifier.padding(horizontal = 16.dp, vertical = 8.dp))
        SpeedControl(vm, Modifier.padding(horizontal = 16.dp, vertical = 8.dp))
        ListItem(
            modifier = Modifier.clickable(enabled = !PowerSave.intensive) { vm.push(Screen.Equalizer) },
            leadingContent = { Icon(Icons.Default.Equalizer, null) },
            headlineContent = { Text(stringResource(R.string.title_equalizer)) },
            supportingContent = {
                Text(
                    if (PowerSave.intensive) stringResource(R.string.locked_by_intensive)
                    else stringResource(R.string.eq_row_sub, eqModeLabel(vm.eqMode)),
                )
            },
        )
        Spacer(Modifier.height(8.dp))
        HorizontalDivider()

        // ----- App language -----
        val appCtx = LocalContext.current
        val currentLanguage = remember { AppLocale.saved(appCtx) }
        var showLanguage by remember { mutableStateOf(false) }
        ListItem(
            modifier = Modifier.clickable { showLanguage = true },
            leadingContent = { Icon(Icons.Default.Language, null) },
            headlineContent = { Text(stringResource(R.string.language_title)) },
            supportingContent = { Text(languageSummary(currentLanguage)) },
        )
        if (showLanguage) {
            LanguageDialog(
                current = currentLanguage,
                onSelect = { lang ->
                    showLanguage = false
                    if (lang != currentLanguage) {
                        // The new language is applied when the activity is recreated (attachBaseContext); music and the queue live in the ViewModel and are not interrupted
                        AppLocale.save(appCtx, lang)
                        appCtx.findActivity()?.recreate()
                    }
                },
                onDismiss = { showLanguage = false },
            )
        }
        HorizontalDivider()

        // ----- Security -----
        Text(
            stringResource(R.string.security_title),
            style = MaterialTheme.typography.titleMedium,
            modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 16.dp, bottom = 4.dp),
        )
        val lockType = AppLock.type
        var showLockType by remember { mutableStateOf(false) }
        SwitchRow(
            title = stringResource(R.string.lock_title),
            subtitle = stringResource(lockType.label),
            checked = lockType != LockType.NONE,
            // Enabling: first choose the lock type; disabling: the current code must be entered
            onChange = { on -> if (on) showLockType = true else AppLock.startDisable() },
        )
        if (lockType != LockType.NONE) {
            ListItem(
                modifier = Modifier.clickable { AppLock.startChange() },
                headlineContent = { Text(stringResource(R.string.lock_change)) },
            )
        }
        if (showLockType) {
            LockTypeDialog(
                onSelect = { type ->
                    showLockType = false
                    AppLock.startSetup(type)
                },
                onDismiss = { showLockType = false },
            )
        }
        Spacer(Modifier.height(8.dp))
        HorizontalDivider()

        // ----- Cache and reset -----
        var showReset by remember { mutableStateOf(false) }
        LaunchedEffect(Unit) { vm.refreshCacheSize() }
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            TwoStepButton(stringResource(R.string.clear_cache), stringResource(R.string.clear_cache_confirm)) {
                vm.clearAppCache()
                clearCoverMemoryCache()
            }
            Text(
                stringResource(R.string.cache_now, formatBytes(vm.cacheBytes)),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(Modifier.height(8.dp))
            OutlinedButton(
                onClick = { showReset = true },
                colors = ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.error),
                modifier = Modifier.fillMaxWidth(),
            ) { Text(stringResource(R.string.factory_reset)) }
        }
        if (showReset) {
            FactoryResetDialog(
                onConfirm = { clearCache ->
                    vm.factoryReset(clearCache)
                    if (clearCache) clearCoverMemoryCache()
                    showReset = false
                },
                onDismiss = { showReset = false },
            )
        }
        Spacer(Modifier.height(16.dp))
    }
}

/** A two-tap button: the first tap "arms" it (for 4 seconds), the second performs the action. */
@Composable
internal fun TwoStepButton(label: String, armedLabel: String, onConfirm: () -> Unit) {
    var armed by remember { mutableStateOf(false) }
    LaunchedEffect(armed) {
        if (armed) {
            delay(4000)
            armed = false
        }
    }
    if (armed) {
        Button(
            onClick = { armed = false; onConfirm() },
            colors = ButtonDefaults.buttonColors(
                containerColor = MaterialTheme.colorScheme.error,
                contentColor = MaterialTheme.colorScheme.onError,
            ),
            modifier = Modifier.fillMaxWidth(),
        ) { Text(armedLabel) }
    } else {
        OutlinedButton(onClick = { armed = true }, modifier = Modifier.fillMaxWidth()) { Text(label) }
    }
}

@Composable
private fun FactoryResetDialog(onConfirm: (clearCache: Boolean) -> Unit, onDismiss: () -> Unit) {
    var clearCache by remember { mutableStateOf(false) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.factory_reset_title)) },
        text = {
            Column {
                Text(
                    stringResource(R.string.factory_reset_body),
                    style = MaterialTheme.typography.bodyMedium,
                )
                Spacer(Modifier.height(12.dp))
                Row(
                    Modifier.fillMaxWidth().clickable { clearCache = false },
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    RadioButton(selected = !clearCache, onClick = null)
                    Spacer(Modifier.width(12.dp))
                    Text(stringResource(R.string.reset_only), Modifier.padding(vertical = 10.dp))
                }
                Row(
                    Modifier.fillMaxWidth().clickable { clearCache = true },
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    RadioButton(selected = clearCache, onClick = null)
                    Spacer(Modifier.width(12.dp))
                    Text(stringResource(R.string.reset_and_clear_cache), Modifier.padding(vertical = 10.dp))
                }
            }
        },
        confirmButton = {
            TextButton(onClick = { onConfirm(clearCache) }) {
                Text(stringResource(R.string.reset_confirm), color = MaterialTheme.colorScheme.error)
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel)) } },
    )
}

/** Resets the in-memory cover cache (together with clearing the disk cache). */
internal fun clearCoverMemoryCache() = coverCache.evictAll()

@Composable
private fun formatBytes(b: Long): String {
    val ui = uiLocale()
    return when {
        b < 1024 -> stringResource(R.string.fmt_bytes, b)
        b < 1024 * 1024 -> stringResource(R.string.fmt_kb, String.format(ui, "%.0f", b / 1024.0))
        else -> stringResource(R.string.fmt_mb, String.format(ui, "%.1f", b / 1024.0 / 1024.0))
    }
}

@Composable
private fun SwitchRow(title: String, subtitle: String, checked: Boolean, onChange: (Boolean) -> Unit, enabled: Boolean = true) {
    ListItem(
        modifier = Modifier.clickable(enabled = enabled) { onChange(!checked) },
        headlineContent = { Text(title) },
        supportingContent = { Text(subtitle) },
        trailingContent = { AppSwitch(checked = checked, onCheckedChange = onChange, enabled = enabled) },
    )
}

// =====================================================================
// Equalizer
// =====================================================================

/**
 * Equalizer screen. Opened from settings (fromPlayer = false) and from the player (fromPlayer = true).
 *
 *  - From settings: the mode can be chosen. Sliders are active only in "all tracks" mode.
 *    In "per track" mode they are locked (the saved global setting is shown).
 *  - From the player: the mode cannot be switched. Sliders are active both in "all tracks" mode (the global curve changes)
 *    and in "per track" mode (the playing track's curve changes).
 */
@Composable
private fun EqualizerScreen(vm: PlayerViewModel, fromPlayer: Boolean) {
    val gains = if (fromPlayer) vm.playerGains else vm.globalGains
    val editable = if (fromPlayer) vm.canEditInPlayer else vm.canEditInSettings

    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
        if (!fromPlayer) {
            Text(
                stringResource(R.string.eq_mode_title),
                style = MaterialTheme.typography.titleMedium,
                modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 16.dp, bottom = 4.dp),
            )
            val eqModes = listOf(EqMode.OFF, EqMode.GLOBAL, EqMode.PER_TRACK)
            SlidingSelector(
                labels = listOf(stringResource(R.string.eqsel_off), stringResource(R.string.eqsel_global), stringResource(R.string.eqsel_per_track)),
                icons = listOf(Icons.Default.PowerSettingsNew, Icons.Default.Equalizer, Icons.Default.MusicNote),
                selected = eqModes.indexOf(vm.eqMode),
                onSelect = { vm.changeEqMode(eqModes[it]) },
                modifier = Modifier.padding(horizontal = 16.dp),
            )
            SelectorCaption(
                when (vm.eqMode) {
                    EqMode.OFF -> stringResource(R.string.eqdesc_off)
                    EqMode.GLOBAL -> stringResource(R.string.eqdesc_global)
                    EqMode.PER_TRACK -> stringResource(R.string.eqdesc_per_track)
                },
            )
            HorizontalDivider(Modifier.padding(vertical = 8.dp))
        } else {
            Spacer(Modifier.height(8.dp))
        }

        // Explanation of the current mode: what exactly the sliders change right now
        val note = when (vm.eqMode) {
            EqMode.OFF ->
                if (fromPlayer) {
                    stringResource(R.string.eqnote_off_player)
                } else {
                    stringResource(R.string.eqnote_off_settings)
                }
            EqMode.GLOBAL ->
                if (fromPlayer) {
                    if (vm.currentExcludesGlobal) {
                        stringResource(R.string.eqnote_excluded)
                    } else {
                        stringResource(R.string.eqnote_global_player)
                    }
                } else stringResource(R.string.eqnote_global_settings)
            EqMode.PER_TRACK ->
                if (fromPlayer) {
                    vm.currentTrack?.let { stringResource(R.string.eqnote_per_track_player_track, it.title) }
                        ?: stringResource(R.string.eqnote_per_track_player_none)
                } else {
                    stringResource(R.string.eqnote_per_track_settings)
                }
        }
        Surface(
            color = MaterialTheme.colorScheme.secondaryContainer,
            shape = RoundedCornerShape(12.dp),
            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp),
        ) {
            Text(
                note,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSecondaryContainer,
                modifier = Modifier.padding(12.dp),
            )
        }

        // Excluding the current track from the global setting
        if (fromPlayer && vm.eqMode != EqMode.OFF) {
            val excluded = vm.currentExcludesGlobal
            Spacer(Modifier.height(4.dp))
            ListItem(
                modifier = Modifier.clickable(enabled = vm.currentId != null) { vm.changeGlobalExcluded(!excluded) },
                headlineContent = { Text(stringResource(R.string.eq_exclude_title)) },
                supportingContent = {
                    Text(
                        when {
                            vm.eqMode == EqMode.PER_TRACK && excluded ->
                                stringResource(R.string.eq_exclude_sub_pt_excluded)
                            vm.eqMode == EqMode.PER_TRACK ->
                                stringResource(R.string.eq_exclude_sub_pt)
                            excluded -> stringResource(R.string.eq_exclude_sub_on)
                            else -> stringResource(R.string.eq_exclude_sub_off)
                        },
                    )
                },
                trailingContent = {
                    AppSwitch(
                        checked = excluded,
                        onCheckedChange = { vm.changeGlobalExcluded(it) },
                        enabled = vm.currentId != null,
                    )
                },
            )
        } else {
            Spacer(Modifier.height(12.dp))
        }

        // Presets: work the same as manual adjustment (in "per track" mode only in the player)
        Text(
            stringResource(R.string.presets),
            style = MaterialTheme.typography.titleSmall,
            modifier = Modifier.padding(start = 16.dp, end = 16.dp, bottom = 4.dp),
        )
        Row(
            Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            EQ_PRESETS.forEach { p ->
                val selected = (0 until AudioFx.BANDS).all { abs(gains[it] - p.gains[it]) < 0.05f }
                FilterChip(
                    selected = selected,
                    onClick = { vm.applyEqPreset(p, fromPlayer) },
                    enabled = editable,
                    label = { Text(stringResource(p.name)) },
                )
            }
        }
        Spacer(Modifier.height(12.dp))

        // 12 vertical sliders
        Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp)) {
            for (i in 0 until AudioFx.BANDS) {
                Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(
                        formatDb(gains[i]),
                        style = MaterialTheme.typography.labelSmall,
                        color = if (editable) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    BandSlider(
                        value = gains[i],
                        enabled = editable,
                        onChange = { vm.setEqBand(i, it, fromPlayer) },
                        onFinish = { vm.commitSound() },
                        modifier = Modifier.fillMaxWidth().height(200.dp),
                    )
                    Text(bandLabel(i), style = MaterialTheme.typography.labelSmall)
                }
            }
        }
        Text(
            stringResource(R.string.eq_axis_caption),
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.fillMaxWidth().padding(top = 4.dp),
            textAlign = TextAlign.Center,
        )

        Spacer(Modifier.height(12.dp))
        OutlinedButton(
            onClick = { vm.resetEq(fromPlayer) },
            enabled = editable,
            modifier = Modifier.padding(horizontal = 16.dp),
        ) {
            Text(stringResource(if (vm.eqMode == EqMode.PER_TRACK) R.string.eq_reset_track else R.string.eq_reset))
        }
        if (vm.eqMode == EqMode.PER_TRACK) {
            Text(
                stringResource(R.string.eq_custom_count, vm.customTrackCount),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
            )
        }
        Text(
            stringResource(R.string.eq_modes_note),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
        )
        Spacer(Modifier.height(24.dp))
    }
}

/** Equalizer opened from the player: its own header with a "Back" arrow (returns to the player) and no mode choice. */
@Composable
private fun PlayerEqualizerScreen(vm: PlayerViewModel) {
    Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
        Column(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding()) {
            Row(Modifier.fillMaxWidth().height(56.dp), verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = { vm.pop() }) {
                    Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = stringResource(R.string.back))
                }
                Text(
                    stringResource(R.string.title_equalizer),
                    style = MaterialTheme.typography.titleMedium,
                    modifier = Modifier.padding(start = 8.dp),
                )
            }
            Box(Modifier.weight(1f).fillMaxWidth()) {
                EqualizerScreen(vm, fromPlayer = true)
            }
        }
    }
}

/**
 * Vertical slider of one equalizer band (−12...+12 dB, step 0.5 dB).
 * Drawn directly on a Canvas so that 12 sliders run fast.
 */
@Composable
private fun BandSlider(
    value: Float,
    enabled: Boolean,
    onChange: (Float) -> Unit,
    onFinish: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val changeNow by rememberUpdatedState(onChange)
    val finishNow by rememberUpdatedState(onFinish)
    val range = AudioFx.EQ_RANGE_DB
    val activeColor = if (enabled) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.38f)
    val trackColor = MaterialTheme.colorScheme.surfaceVariant
    val zeroColor = MaterialTheme.colorScheme.outline

    fun yToValue(y: Float, height: Float, pad: Float): Float {
        val h = (height - 2 * pad).coerceAtLeast(1f)
        val frac = ((y - pad) / h).coerceIn(0f, 1f)
        val v = range - frac * 2 * range
        return Math.round(v * 2) / 2f
    }

    Box(
        modifier
            .pointerInput(enabled) {
                if (!enabled) return@pointerInput
                val pad = 12.dp.toPx()
                detectTapGestures { offset ->
                    changeNow(yToValue(offset.y, size.height.toFloat(), pad))
                    finishNow()
                }
            }
            .pointerInput(enabled) {
                if (!enabled) return@pointerInput
                val pad = 12.dp.toPx()
                detectVerticalDragGestures(
                    onDragStart = { offset -> changeNow(yToValue(offset.y, size.height.toFloat(), pad)) },
                    onDragEnd = { finishNow() },
                    onDragCancel = { finishNow() },
                ) { change, _ ->
                    change.consume()
                    changeNow(yToValue(change.position.y, size.height.toFloat(), pad))
                }
            }
            .drawBehind {
                val pad = 12.dp.toPx()
                val h = size.height - 2 * pad
                val cx = size.width / 2
                val trackW = 4.dp.toPx()
                val corner = CornerRadius(trackW / 2)
                val y0 = pad + range / (2 * range) * h
                val y1 = pad + (range - value) / (2 * range) * h

                drawRoundRect(trackColor, Offset(cx - trackW / 2, pad), Size(trackW, h), corner)
                drawLine(zeroColor, Offset(cx - 8.dp.toPx(), y0), Offset(cx + 8.dp.toPx(), y0), strokeWidth = 1.dp.toPx())
                drawRoundRect(
                    activeColor, Offset(cx - trackW / 2, minOf(y0, y1)),
                    Size(trackW, abs(y1 - y0)), corner,
                )
                drawCircle(activeColor, 9.dp.toPx(), Offset(cx, y1))
            },
    )
}

/** Equalizer band label: "250", "1k", "3.5k" (the decimal separator and the "k" depend on the language). */
@Composable
private fun bandLabel(i: Int): String {
    val raw = AudioFx.BAND_LABELS[i]
    if (i < AudioFx.BAND_KHZ_FROM) return raw
    val sep = java.text.DecimalFormatSymbols.getInstance(uiLocale()).decimalSeparator
    return raw.replace('.', sep) + stringResource(R.string.eq_khz_suffix)
}

private fun formatDb(v: Float): String = when {
    v == 0f -> "0"
    v % 1f == 0f -> "%+d".format(v.toInt())
    else -> "%+.1f".format(v)
}

// =====================================================================
// Utilities
// =====================================================================

@Composable
private fun folderLabel(uri: Uri): String {
    val id = android.provider.DocumentsContract.getTreeDocumentId(uri) // "primary:Music/Rock"
    val (volume, path) = id.split(":", limit = 2).let { it[0] to it.getOrElse(1) { "" } }
    val root = if (volume == "primary") stringResource(R.string.storage_internal) else stringResource(R.string.storage_sd, volume)
    return if (path.isEmpty()) root else "$root / ${path.replace("/", " / ")}"
}

private fun formatTime(ms: Long): String {
    val s = (ms / 1000).coerceAtLeast(0)
    return "%d:%02d".format(s / 60, s % 60)
}
