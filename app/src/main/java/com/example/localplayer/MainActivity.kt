package com.example.localplayer

import android.Manifest
import android.content.Context
import android.content.Intent
import android.graphics.drawable.ColorDrawable
import android.os.Build
import android.os.Bundle
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.SystemBarStyle
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.SideEffect
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext

class MainActivity : ComponentActivity() {

    private val vm: PlayerViewModel by viewModels()

    /** Applies the language chosen in settings: every `stringResource` and `plurals` reads its translation from these resources. */
    override fun attachBaseContext(newBase: Context) {
        super.attachBaseContext(AppLocale.wrap(newBase))
    }

    private val notificationPermission =
        registerForActivityResult(ActivityResultContracts.RequestPermission()) { /* not critical */ }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        PowerSave.load(this)
        // Cold start with the lock enabled: the app is immediately covered by the code entry screen
        AppLock.init(this)
        applySecure(AppLock.locked)
        enableEdgeToEdge()
        // Return from the browser after Dropbox sign-in (if the app was evicted from memory)
        CloudAuth.handleRedirect(this, intent)

        if (Build.VERSION.SDK_INT >= 33) {
            notificationPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
        }

        setContent {
            // Screenshot and screen recording protection only on the code entry screen
            val secure = AppLock.locked
            SideEffect { applySecure(secure) }
            AppTheme(vm.themeMode) {
                Crossfade(
                    targetState = AppLock.locked,
                    animationSpec = if (PowerSave.reduceMotion) snap() else tween(250),
                    label = "appLock",
                ) { locked ->
                    if (locked) {
                        LockScreen()
                    } else {
                        Box(Modifier.fillMaxSize()) {
                            App(vm)
                            // Code creation / confirmation before disabling the lock: a layer over the whole app
                            AppLock.flow?.let { LockFlowOverlay(it) }
                        }
                    }
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        CloudAuth.handleRedirect(this, intent)
    }

    private fun applySecure(on: Boolean) {
        if (on) window.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
        else window.clearFlags(WindowManager.LayoutParams.FLAG_SECURE)
    }

    override fun onStart() {
        super.onStart()
        CloudSync.appVisible = true
        Stems.appVisible = true
        // Every entry into the app (launch or return from background): check the folder for new and deleted files
        vm.refresh()
    }

    override fun onStop() {
        super.onStop()
        CloudSync.appVisible = false
        Stems.appVisible = false
        CoverStore.flush()
        // Every trip to background locks the app. Activity recreation (language change, rotation)
        // and the system folder picker that we opened ourselves do not count as leaving.
        if (!isChangingConfigurations && !AppLock.consumeSkip()) AppLock.lockNow()
    }
}

/** Pure black dark scheme (like OLED themes): background and surfaces #000000, cards and dialogs slightly lighter so they stay readable on black. */
private fun ColorScheme.asOled(): ColorScheme = copy(
    background = Color.Black,
    surface = Color.Black,
    surfaceDim = Color.Black,
    surfaceBright = Color(0xFF2A2A2A),
    surfaceContainerLowest = Color.Black,
    surfaceContainerLow = Color(0xFF0A0A0A),
    surfaceContainer = Color(0xFF121212),
    surfaceContainerHigh = Color(0xFF1A1A1A),
    surfaceContainerHighest = Color(0xFF242424),
    // Tonal elevation must not tint black to gray
    surfaceTint = Color.Black,
)

@Composable
fun AppTheme(mode: ThemeMode, content: @Composable () -> Unit) {
    // Intensive power saving: the theme is always black, while the user's own choice is kept
    val dark = if (PowerSave.intensive) true else when (mode) {
        ThemeMode.LIGHT -> false
        ThemeMode.DARK -> true
        ThemeMode.SYSTEM -> isSystemInDarkTheme()
    }
    val ctx = LocalContext.current
    val target = when {
        Build.VERSION.SDK_INT >= 31 -> if (dark) dynamicDarkColorScheme(ctx).asOled() else dynamicLightColorScheme(ctx)
        dark -> darkColorScheme().asOled()
        else -> lightColorScheme()
    }
    // On theme change, colors blend smoothly instead of switching abruptly
    val scheme = target.animated()

    // Status bar and navigation bar icons and the window background must follow the app theme, not the system one
    // (otherwise with "Light" on a dark phone the icons would be white on a light background, and vice versa).
    val activity = ctx as? ComponentActivity
    val windowBg = scheme.background.toArgb()
    SideEffect {
        activity?.apply {
            enableEdgeToEdge(
                statusBarStyle = if (dark) SystemBarStyle.dark(Color.Transparent.toArgb())
                else SystemBarStyle.light(Color.Transparent.toArgb(), Color.Transparent.toArgb()),
                navigationBarStyle = if (dark) SystemBarStyle.dark(Color.Transparent.toArgb())
                else SystemBarStyle.light(Color.Transparent.toArgb(), 0x80_1B_1B_1B.toInt()),
            )
            window.setBackgroundDrawable(ColorDrawable(windowBg))
        }
    }

    MaterialTheme(colorScheme = scheme) {
        // Power saving: taps have no animated ripple
        CompositionLocalProvider(LocalIndication provides (if (PowerSave.reduceMotion) NoIndication else LocalIndication.current)) {
            content()
        }
    }
}
