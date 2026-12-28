package org.francestudent.melo

import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.net.Uri
import android.widget.Toast
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import kotlinx.coroutines.flow.first
import org.francestudent.melo.model.Route
import org.francestudent.melo.playback.AppShortcuts
import org.francestudent.melo.playback.PlayerState
import org.francestudent.melo.playback.PlayerViewModel
import org.francestudent.melo.playback.ShortcutRequest
import org.francestudent.melo.ui.CatalogScreen
import org.francestudent.melo.ui.CustomTheme
import org.francestudent.melo.ui.SettingsPage
import org.francestudent.melo.ui.FullPlayer
import org.francestudent.melo.ui.HomeScreen
import org.francestudent.melo.ui.LibraryScreen
import org.francestudent.melo.ui.LibraryViewModel
import org.francestudent.melo.ui.LocalBarSpace
import org.francestudent.melo.ui.LocalOpenPage
import org.francestudent.melo.ui.MarbleBackdrop
import org.francestudent.melo.ui.MeloTheme
import org.francestudent.melo.ui.MiniPlayer
import org.francestudent.melo.ui.Navigator
import org.francestudent.melo.ui.Onboarding
import org.francestudent.melo.ui.Palette
import org.francestudent.melo.ui.RadioScreen
import org.francestudent.melo.ui.ReceivedThemeDialog
import org.francestudent.melo.ui.SearchScreen
import org.francestudent.melo.ui.SearchViewModel
import org.francestudent.melo.ui.ThemeLinkResult
import org.francestudent.melo.ui.ThemeSharing
import org.francestudent.melo.ui.Type
import org.francestudent.melo.ui.UpdateDialog
import org.francestudent.melo.ui.glass
import org.francestudent.melo.ui.rememberNavigator

class MainActivity : ComponentActivity() {
    /** Set by an app shortcut; consumed once by the Compose content. */
    private var pendingShortcut by mutableStateOf<ShortcutRequest?>(null)

    /** Set by a `melo://theme` link; consumed once by the Compose content. */
    private var pendingThemeLink by mutableStateOf<Uri?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // The theme is always dark: light icons in the system bars.
        val bars = SystemBarStyle.dark(Color.TRANSPARENT)
        enableEdgeToEdge(bars, bars)
        if (savedInstanceState == null) graph.updates.checkSometimes()
        handleIntent(intent)
        setContent {
            MeloTheme {
                MeloApp(
                    pendingShortcut,
                    onShortcutConsumed = { pendingShortcut = null },
                    themeLink = pendingThemeLink,
                    onThemeLinkConsumed = { pendingThemeLink = null },
                )
            }
        }
    }

    // launchMode singleTask: a shortcut opened while the app runs arrives here.
    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleIntent(intent)
    }

    private fun handleIntent(intent: Intent?) {
        val data = intent?.data
        if (data != null && ThemeSharing.isThemeLink(data)) {
            pendingThemeLink = data
            setIntent(Intent(this, MainActivity::class.java))
            return
        }
        val request = AppShortcuts.resolve(intent) ?: return
        pendingShortcut = request
        // The shortcut must not run again on a configuration change.
        setIntent(Intent(this, MainActivity::class.java))
    }
}

enum class Tab(@DrawableRes val icon: Int, @StringRes val label: Int) {
    Home(R.drawable.ic_home, R.string.home),
    Live(R.drawable.ic_radio, R.string.live),
    Library(R.drawable.ic_library, R.string.library),
    Settings(R.drawable.ic_settings, R.string.settings),
    Search(R.drawable.ic_search, R.string.search),
}

private const val PREFS = "melo"
const val KEY_DISCLAIMER = "disclaimer.accepted"

@Composable
private fun MeloApp(
    shortcut: ShortcutRequest? = null,
    onShortcutConsumed: () -> Unit = {},
    themeLink: Uri? = null,
    onThemeLinkConsumed: () -> Unit = {},
    player: PlayerViewModel = viewModel(),
) {
    val state by player.state.collectAsStateWithLifecycle()
    var isPlayerOpen by rememberSaveable { mutableStateOf(false) }
    val showsPlayer = isPlayerOpen && state.track != null
    val library: LibraryViewModel = viewModel()
    val updates = LocalContext.current.graph.updates
    val update by updates.state.collectAsStateWithLifecycle()
    UpdateDialog(update, updates::install, updates::later)

    val navigator = rememberNavigator(Tab.Home)
    val context = LocalContext.current
    var receivedTheme by remember { mutableStateOf<CustomTheme?>(null) }
    val preferences = remember { context.getSharedPreferences(PREFS, Context.MODE_PRIVATE) }
    var isOnboarded by rememberSaveable { mutableStateOf(preferences.getBoolean(KEY_DISCLAIMER, false)) }

    // One launcher shortcut per playlist, kept up to date with the library.
    val playlists by library.playlists.collectAsStateWithLifecycle()
    LaunchedEffect(playlists) { AppShortcuts.update(context, playlists) }

    // Siri / Shortcuts equivalent: liked songs, a playlist, a radio or the library.
    LaunchedEffect(shortcut, isOnboarded) {
        val request = shortcut ?: return@LaunchedEffect
        if (!isOnboarded) return@LaunchedEffect
        onShortcutConsumed()
        when (request) {
            ShortcutRequest.Favorites -> {
                val tracks = context.graph.library.favorites().first()
                if (tracks.isEmpty()) navigator.select(Tab.Library) else player.shuffle(tracks)
            }
            is ShortcutRequest.Playlist -> {
                val dao = context.graph.library
                val tracks = dao.entries(request.playlistId)
                    .mapNotNull { entry -> dao.track(entry.trackId) }
                    .distinctBy { it.id }
                if (tracks.isNotEmpty()) player.play(tracks, 0)
            }
            ShortcutRequest.Radio -> {
                val current = player.state.value.track?.takeIf { !it.isLocal && !it.isLive }
                val track = current
                    ?: context.graph.library.allHistory().firstOrNull { !it.track.isLocal && !it.track.isLive }?.track
                if (track != null) player.startRadio(track) else navigator.select(Tab.Live)
            }
            ShortcutRequest.Library -> navigator.select(Tab.Library)
        }
    }

    // Theme link opened from a browser, a message or a QR code scanned by the camera app.
    LaunchedEffect(themeLink, isOnboarded) {
        val uri = themeLink ?: return@LaunchedEffect
        if (!isOnboarded) return@LaunchedEffect
        onThemeLinkConsumed()
        when (val result = ThemeSharing.readLink(uri)) {
            is ThemeLinkResult.Theme -> receivedTheme = result.theme
            is ThemeLinkResult.Error -> Toast.makeText(context, result.message, Toast.LENGTH_LONG).show()
        }
    }

    if (!isOnboarded) {
        // The first launch stays on the onboarding until the user has seen it.
        Box(Modifier.fillMaxSize().safeDrawingPadding()) {
            Onboarding { destination ->
                preferences.edit().putBoolean(KEY_DISCLAIMER, true).apply()
                isOnboarded = true
                if (destination == null) navigator.showRoot(Tab.Home) else navigator.select(destination)
            }
        }
        return
    }

    receivedTheme?.let { theme -> ReceivedThemeDialog(theme) { receivedTheme = null } }
    MainScreen(state, player, library, viewModel(), navigator = navigator, onOpenPlayer = { isPlayerOpen = true })
    AnimatedVisibility(showsPlayer, enter = slideInVertically { it }, exit = slideOutVertically { it }) {
        val openPage = { route: Route ->
            isPlayerOpen = false
            navigator.open(route)
        }
        CompositionLocalProvider(LocalOpenPage provides openPage) {
            FullPlayer(state, player, library, onClose = { isPlayerOpen = false })
        }
    }
    BackHandler(enabled = showsPlayer) { isPlayerOpen = false }
}

/** The tabs, with the mini player and the tab bar floating above them. */
@Composable
fun MainScreen(
    state: PlayerState,
    player: PlayerViewModel,
    library: LibraryViewModel,
    search: SearchViewModel,
    initialTab: Tab = Tab.Home,
    navigator: Navigator = rememberNavigator(initialTab),
    onOpenPlayer: () -> Unit,
) {
    val tab = navigator.tab
    val page = navigator.page
    // Always present, so that closing the full player keeps the priority.
    BackHandler(enabled = page != null) { navigator.back() }
    val tabStates = rememberSaveableStateHolder()
    Box(Modifier.fillMaxSize()) {
        MarbleBackdrop()
        CompositionLocalProvider(
            LocalBarSpace provides if (state.track != null) 140.dp else 80.dp,
            LocalOpenPage provides navigator::open,
        ) {
            Box(Modifier.fillMaxSize().safeDrawingPadding()) {
                tabStates.SaveableStateProvider(navigator.key) {
                    if (page != null) {
                        CatalogScreen(page, player, library, state, onBack = navigator::back)
                        return@SaveableStateProvider
                    }
                    when (tab) {
                        Tab.Home -> HomeScreen(
                            library,
                            player,
                            state,
                            onSearch = {
                                if (it.isNotEmpty()) search.search(it)
                                navigator.showRoot(Tab.Search)
                            },
                            onLibrary = { navigator.showRoot(Tab.Library) },
                        )
                        Tab.Live -> RadioScreen(player)
                        Tab.Library -> LibraryScreen(library, player, state)
                        Tab.Settings -> SettingsPage(library, player)
                        Tab.Search -> SearchScreen(search, player, library, state)
                    }
                }
            }
        }
        Column(
            Modifier.align(Alignment.BottomCenter).navigationBarsPadding().padding(horizontal = 20.dp, vertical = 8.dp),
            Arrangement.spacedBy(8.dp),
        ) {
            MiniPlayer(state, player, onOpenPlayer)
            TabBar(tab, navigator::select)
        }
    }
}

/** Floating bar, with the search apart like on iOS 26. */
@Composable
private fun TabBar(selected: Tab, onSelect: (Tab) -> Unit) {
    Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(8.dp), Alignment.CenterVertically) {
        Row(Modifier.weight(1f).glass().padding(4.dp)) {
            for (tab in listOf(Tab.Home, Tab.Live, Tab.Library, Tab.Settings)) {
                val isSelected = tab == selected
                val color = if (isSelected) Palette.accent else Palette.text
                // Equal width, so every point of the bar belongs to one tab: no dead gap between buttons.
                Column(
                    Modifier
                        .weight(1f)
                        .clip(CircleShape)
                        .selectable(isSelected, role = Role.Tab) { onSelect(tab) }
                        .background(if (isSelected) Palette.elevated else androidx.compose.ui.graphics.Color.Transparent)
                        .height(54.dp)
                        .padding(horizontal = 2.dp),
                    Arrangement.Center,
                    Alignment.CenterHorizontally,
                ) {
                    Icon(painterResource(tab.icon), null, Modifier.size(26.dp), color)
                    Text(stringResource(tab.label), color = color, style = Type.body(10.sp, FontWeight.SemiBold), maxLines = 1)
                }
            }
        }
        val isSelected = selected == Tab.Search
        Box(
            Modifier.size(62.dp).glass().selectable(isSelected, role = Role.Tab) { onSelect(Tab.Search) },
            Alignment.Center,
        ) {
            Icon(
                painterResource(Tab.Search.icon),
                stringResource(Tab.Search.label),
                Modifier.size(28.dp),
                if (isSelected) Palette.accent else Palette.text,
            )
        }
    }
}
