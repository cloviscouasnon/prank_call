package fr.appelsimule

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color
import fr.appelsimule.call.CallNotifier
import fr.appelsimule.data.Storage
import fr.appelsimule.ui.CharacterEditScreen
import fr.appelsimule.ui.HomeScreen
import fr.appelsimule.ui.SettingsScreen

class MainActivity : ComponentActivity() {
    /** Incrémenté à chaque retour dans l'appli, pour relire l'état des autorisations. */
    private var resumeTick by mutableIntStateOf(0)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        CallNotifier.ensureChannel(this)
        val storage = Storage(this)

        setContent {
            val colors = if (isSystemInDarkTheme()) darkColorScheme(primary = Color(0xFF81C995))
            else lightColorScheme(primary = Color(0xFF1E8E3E))
            MaterialTheme(colorScheme = colors) {
                // "home", "settings", "edit:<id>" ou "edit:" pour un nouveau personnage
                var screen by rememberSaveable { mutableStateOf("home") }
                if (screen != "home") BackHandler { screen = "home" }
                when {
                    screen == "settings" -> SettingsScreen(storage, onBack = { screen = "home" })
                    screen.startsWith("edit:") -> CharacterEditScreen(
                        storage = storage,
                        characterId = screen.removePrefix("edit:").ifBlank { null },
                        onDone = { screen = "home" },
                    )
                    else -> HomeScreen(
                        storage = storage,
                        resumeTick = resumeTick,
                        onOpenSettings = { screen = "settings" },
                        onEditCharacter = { id -> screen = "edit:" + (id ?: "") },
                    )
                }
            }
        }
    }

    override fun onResume() {
        super.onResume()
        resumeTick++
    }
}
