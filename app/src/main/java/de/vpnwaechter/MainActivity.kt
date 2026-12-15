package de.vpnwaechter

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight

enum class Screen(val title: String) {
    HOME("VPN Warden"),
    PROFILES("Verbindungen"),
    PROFILE("Verbindung"),
    RULES("Automatik"),
    TRUSTED("Vertrauenswürdige WLANs"),
    UNTRUSTED("Unsichere WLANs"),
    PERSIST("Dauerbetrieb"),
    PERMS("Berechtigungen"),
    LOG("Protokoll"),
}

/** Ein Eintrag im Navigations-Stapel; arg z. B. die Verbindungs-ID. */
data class Route(val screen: Screen, val arg: String? = null)

class MainActivity : ComponentActivity() {
    private lateinit var state: AppState

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        state = AppState(this)
        if (Prefs(this).serviceEnabled) MonitorService.start(this)
        setContent {
            val scheme = if (isSystemInDarkTheme()) dynamicDarkColorScheme(this) else dynamicLightColorScheme(this)
            MaterialTheme(colorScheme = scheme) { AppRoot(state) }
        }
    }

    override fun onResume() {
        super.onResume()
        state.refreshPerms()
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AppRoot(state: AppState) {
    val stack = remember { mutableStateListOf(Route(Screen.HOME)) }
    var forward by remember { mutableStateOf(true) }
    val route = stack.last()
    val current = route.screen
    val open: (Screen, String?) -> Unit = { s, arg -> forward = true; stack.add(Route(s, arg)) }
    val back: () -> Unit = { forward = false; if (stack.size > 1) stack.removeAt(stack.lastIndex) }
    BackHandler(enabled = stack.size > 1, onBack = back)

    Scaffold(
        topBar = {
            if (current == Screen.HOME) {
                LargeTopAppBar(title = { Text(current.title, fontWeight = FontWeight.Bold) })
            } else {
                TopAppBar(
                    title = {
                        Text(if (current == Screen.PROFILE) state.profile(route.arg)?.name ?: current.title else current.title)
                    },
                    navigationIcon = {
                        IconButton(onClick = back) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Zurück") }
                    },
                    actions = {
                        if (current == Screen.LOG) TextButton(onClick = { EventLog.clear() }) { Text("Leeren") }
                    }
                )
            }
        }
    ) { pad ->
        AnimatedContent(
            targetState = route,
            transitionSpec = {
                if (forward) (slideInHorizontally { it } + fadeIn()) togetherWith (slideOutHorizontally { -it / 4 } + fadeOut())
                else (slideInHorizontally { -it / 4 } + fadeIn()) togetherWith (slideOutHorizontally { it } + fadeOut())
            },
            label = "nav"
        ) { r ->
            Box(Modifier.fillMaxSize().padding(pad)) {
                when (r.screen) {
                    Screen.HOME -> HomeScreen(state, open)
                    Screen.PROFILES -> ProfilesScreen(state, open)
                    Screen.PROFILE -> ProfileScreen(state, r.arg, back)
                    Screen.RULES -> RulesScreen(state, open)
                    Screen.TRUSTED -> SsidScreen(state, trusted = true)
                    Screen.UNTRUSTED -> SsidScreen(state, trusted = false)
                    Screen.PERSIST -> PersistScreen(state)
                    Screen.PERMS -> PermsScreen(state)
                    Screen.LOG -> LogScreen()
                }
            }
        }
    }
}
