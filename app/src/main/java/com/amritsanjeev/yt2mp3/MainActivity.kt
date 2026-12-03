package com.amritsanjeev.yt2mp3

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.foundation.clickable
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.DrawerValue
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalDrawerSheet
import androidx.compose.material3.ModalNavigationDrawer
import androidx.compose.material3.NavigationDrawerItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.material3.rememberDrawerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.media3.common.Player
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.io.File

/** The modes in the side panel. */
enum class Screen(val title: String, val icon: ImageVector) {
    Download("Download", AppIcons.Download),
    Library("Library", AppIcons.Library),
    Find("Find MP3s on phone", AppIcons.Search),
    Update("Update yt-dlp", AppIcons.Update),
}

class MainActivity : ComponentActivity() {
    private val downloads: MainViewModel by viewModels()
    private val library: LibraryViewModel by viewModels()
    private var screen by mutableStateOf(Screen.Download)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        if (savedInstanceState == null) handleIntent(intent)
        setContent {
            AppTheme {
                App(downloads, library, screen, onScreen = { screen = it })
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        handleIntent(intent)
    }

    private fun handleIntent(intent: Intent?) {
        intent ?: return
        if (intent.action == Intent.ACTION_SEND) {
            intent.getStringExtra(Intent.EXTRA_TEXT)?.let(downloads::onShared)
            screen = Screen.Download
        }
        intent.getStringExtra(EXTRA_SCREEN)?.let { name ->
            Screen.entries.find { it.name == name }?.let { screen = it }
        }
    }

    companion object {
        /** Opens a given screen, e.g. from the media notification. */
        const val EXTRA_SCREEN = "screen"
    }
}

@Composable
private fun AppTheme(content: @Composable () -> Unit) {
    val context = LocalContext.current
    val dark = isSystemInDarkTheme()
    val colors = when {
        android.os.Build.VERSION.SDK_INT >= 31 ->
            if (dark) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
        dark -> darkColorScheme()
        else -> lightColorScheme()
    }
    MaterialTheme(colorScheme = colors, content = content)
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun App(
    downloads: MainViewModel,
    library: LibraryViewModel,
    screen: Screen,
    onScreen: (Screen) -> Unit,
) {
    val drawer = rememberDrawerState(DrawerValue.Closed)
    val scope = rememberCoroutineScope()
    val snackbar = remember { SnackbarHostState() }

    library.message?.let { msg ->
        LaunchedEffect(msg) {
            snackbar.showSnackbar(msg)
            library.message = null
        }
    }
    BackHandler(enabled = drawer.isOpen) { scope.launch { drawer.close() } }

    ModalNavigationDrawer(
        drawerState = drawer,
        drawerContent = {
            ModalDrawerSheet {
                Text(
                    "YouTube to MP3",
                    style = MaterialTheme.typography.titleLarge,
                    modifier = Modifier.padding(horizontal = 28.dp, vertical = 20.dp),
                )
                for (s in Screen.entries) {
                    NavigationDrawerItem(
                        label = { Text(s.title) },
                        icon = { Icon(s.icon, contentDescription = null) },
                        selected = s == screen,
                        onClick = {
                            onScreen(s)
                            scope.launch { drawer.close() }
                        },
                        modifier = Modifier.padding(horizontal = 12.dp),
                    )
                }
            }
        },
    ) {
        Scaffold(
            topBar = {
                TopAppBar(
                    title = { Text(screen.title) },
                    navigationIcon = {
                        IconButton(onClick = { scope.launch { drawer.open() } }) {
                            Icon(AppIcons.Menu, contentDescription = "Open menu")
                        }
                    },
                )
            },
            bottomBar = {
                if (library.currentSong != null) NowPlayingBar(library, onOpen = { onScreen(Screen.Library) })
            },
            snackbarHost = { SnackbarHost(snackbar) },
        ) { padding ->
            val content = Modifier.padding(padding).imePadding()
            when (screen) {
                Screen.Download -> DownloadScreen(downloads, onOpenLibrary = { onScreen(Screen.Library) }, content)
                Screen.Library -> LibraryScreen(library, onFind = { onScreen(Screen.Find) }, content)
                Screen.Find -> FindScreen(library, content)
                Screen.Update -> UpdateScreen(downloads, content)
            }
        }
    }
}

/** The current song with play/pause, skip and a seek bar, shown on every screen. */
@Composable
private fun NowPlayingBar(vm: LibraryViewModel, onOpen: () -> Unit) {
    var position by remember { mutableFloatStateOf(0f) }
    var dragging by remember { mutableStateOf(false) }
    LaunchedEffect(vm.isPlaying, vm.currentSong) {
        while (true) {
            if (!dragging) position = vm.positionMs().toFloat()
            if (!vm.isPlaying) break
            delay(500)
        }
    }
    val duration = vm.durationMs.toFloat()

    Surface(tonalElevation = 3.dp) {
        Column(Modifier.navigationBarsPadding()) {
            HorizontalDivider()
            if (duration > 0) {
                Slider(
                    value = position.coerceIn(0f, duration),
                    onValueChange = { dragging = true; position = it },
                    onValueChangeFinished = { vm.seekTo(position.toLong()); dragging = false },
                    valueRange = 0f..duration,
                    modifier = Modifier.fillMaxWidth().height(24.dp).padding(horizontal = 12.dp),
                )
            }
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable(onClick = onOpen)
                    .padding(horizontal = 16.dp),
            ) {
                val file = vm.songs.find { it.name == vm.currentSong }?.file
                    ?: vm.currentSong?.let { File(Library.get(LocalContext.current).dir, it) }
                CoverArt(file, 44.dp)
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    Text(vm.currentTitle ?: vm.currentSong.orEmpty(), maxLines = 1, overflow = TextOverflow.Ellipsis)
                    val time = if (duration > 0) {
                        "${formatDuration(position.toLong() / 1000)} / ${formatDuration(vm.durationMs / 1000)}"
                    } else null
                    Text(
                        listOfNotNull(vm.currentArtist, time).joinToString(" · "),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            PlayerControls(vm)
        }
    }
}

/** Loop, previous, play/pause, next and speed, in a row like YouTube Music's. */
@Composable
private fun PlayerControls(vm: LibraryViewModel) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceEvenly,
        modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 4.dp),
    ) {
        val (repeatIcon, repeatLabel) = when (vm.repeatMode) {
            Player.REPEAT_MODE_ALL -> AppIcons.Repeat to "Looping the queue"
            Player.REPEAT_MODE_ONE -> AppIcons.RepeatOne to "Looping this song"
            else -> AppIcons.Repeat to "Loop off"
        }
        IconButton(onClick = vm::cycleRepeat) {
            Icon(
                repeatIcon,
                contentDescription = repeatLabel,
                tint = if (vm.repeatMode == Player.REPEAT_MODE_OFF) {
                    MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f)
                } else {
                    MaterialTheme.colorScheme.primary
                },
            )
        }
        IconButton(onClick = { vm.previous() }, enabled = vm.hasPrevious) {
            Icon(AppIcons.Previous, contentDescription = "Previous")
        }
        FilledIconButton(onClick = vm::togglePlay, modifier = Modifier.size(52.dp)) {
            Icon(
                if (vm.isPlaying) AppIcons.Pause else AppIcons.Play,
                contentDescription = if (vm.isPlaying) "Pause" else "Play",
            )
        }
        IconButton(onClick = { vm.next() }, enabled = vm.hasNext) {
            Icon(AppIcons.Next, contentDescription = "Next")
        }
        Box {
            var menu by remember { mutableStateOf(false) }
            TextButton(onClick = { menu = true }) {
                Text(
                    speedLabel(vm.speed),
                    color = if (vm.speed == 1f) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.primary,
                )
            }
            DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                for (s in SPEEDS) {
                    DropdownMenuItem(
                        text = { Text(if (s == 1f) "1× (normal)" else speedLabel(s)) },
                        onClick = {
                            vm.changeSpeed(s)
                            menu = false
                        },
                        trailingIcon = if (s == vm.speed) {
                            { Text("✓", color = MaterialTheme.colorScheme.primary) }
                        } else null,
                    )
                }
            }
        }
    }
}
