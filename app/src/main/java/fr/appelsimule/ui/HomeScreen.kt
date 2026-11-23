@file:OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)

package fr.appelsimule.ui

import android.app.TimePickerDialog
import android.content.Context
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import fr.appelsimule.call.AlarmScheduler
import fr.appelsimule.call.CallNotifier
import fr.appelsimule.call.IncomingCallActivity
import fr.appelsimule.data.CallPlan
import fr.appelsimule.data.Storage
import fr.appelsimule.llm.CallLanguage
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

private data class When(val label: String, val delayMs: Long?)

private val whenOptions = listOf(
    When("Dans 10 s", 10_000L),
    When("Dans 1 min", 60_000L),
    When("Dans 5 min", 5 * 60_000L),
    When("Dans 15 min", 15 * 60_000L),
    When("À une heure précise", null),
)

@Composable
fun HomeScreen(
    storage: Storage,
    resumeTick: Int,
    onOpenSettings: () -> Unit,
    onEditCharacter: (String?) -> Unit,
) {
    val context = LocalContext.current
    var refresh by remember { mutableStateOf(0) }
    val characters = remember(resumeTick, refresh) { storage.characters() }
    val permissions = remember(resumeTick, refresh) { readPermissions(context) }
    val pending = remember(resumeTick, refresh) { storage.pendingCall?.takeIf { it.triggerAtMillis > System.currentTimeMillis() - 60_000 } }
    val hasKey = remember(resumeTick) { storage.apiKey.isNotBlank() }

    var characterId by rememberSaveable { mutableStateOf(characters.firstOrNull()?.id) }
    var plan by rememberSaveable { mutableStateOf("") }
    var kids by rememberSaveable { mutableStateOf(storage.lastKids) }
    var whenIndex by rememberSaveable { mutableStateOf(1) }
    var language by rememberSaveable { mutableStateOf(storage.lastLanguage) }
    var preciseAt by rememberSaveable { mutableLongStateOf(0L) }
    var message by remember { mutableStateOf<String?>(null) }

    val permissionLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { refresh++ }

    fun currentPlan(at: Long): CallPlan? {
        val id = characterId?.takeIf { id -> characters.any { it.id == id } } ?: return null
        return CallPlan(id, plan.trim(), kids.trim(), at, language)
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Appel Magique") },
                actions = { IconButton(onClick = onOpenSettings) { Icon(Icons.Filled.Settings, "Réglages") } },
            )
        },
    ) { padding ->
        Column(
            Modifier.fillMaxSize().padding(padding).imePadding().verticalScroll(rememberScrollState()).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            if (!permissions.allGood) {
                WarningCard("Autorisations à donner pour que l'appel sonne et que le personnage entende") {
                    if (!permissions.microphone || !permissions.notifications) {
                        Button(onClick = { permissionLauncher.launch(runtimePermissionsToAsk()) }) {
                            Text("Autoriser micro et notifications")
                        }
                    }
                    if (!permissions.fullScreen) {
                        OutlinedButton(onClick = { openFullScreenSettings(context) }) { Text("Autoriser l'affichage plein écran") }
                    }
                    if (!permissions.exactAlarm) {
                        OutlinedButton(onClick = { openExactAlarmSettings(context) }) { Text("Autoriser les alarmes exactes") }
                    }
                }
            }
            if (!hasKey) {
                WarningCard("Ajoute ta clé API Claude pour que les personnages puissent parler") {
                    Button(onClick = onOpenSettings) { Text("Ouvrir les réglages") }
                }
            }

            if (pending != null) {
                val who = characters.firstOrNull { it.id == pending.characterId }?.name ?: "?"
                Card(Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(16.dp)) {
                        Text("Appel prévu", fontWeight = FontWeight.Bold)
                        Text("$who à ${formatTime(pending.triggerAtMillis)} (${pending.language.label})")
                        TextButton(onClick = {
                            AlarmScheduler.cancel(context)
                            storage.pendingCall = null
                            refresh++
                        }) { Text("Annuler l'appel") }
                    }
                }
            }

            Section("Qui appelle ?") {
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    characters.forEach { c ->
                        FilterChip(
                            selected = c.id == characterId,
                            onClick = { characterId = c.id },
                            label = { Text(c.name) },
                        )
                    }
                }
            }

            Section("Langue de l'appel") {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    CallLanguage.entries.forEach { l ->
                        FilterChip(selected = l == language, onClick = { language = l }, label = { Text(l.label) })
                    }
                }
            }

            Section("Plan de l'appel") {
                OutlinedTextField(
                    value = plan, onValueChange = { plan = it },
                    modifier = Modifier.fillMaxWidth().height(150.dp),
                    placeholder = {
                        Text(
                            "Ex : Le Père Noël dit aux enfants qu'il les regarde depuis le Pôle Nord et qu'il faut " +
                                "être sages : ranger les jouets et aller au lit sans râler.",
                        )
                    },
                )
                Spacer(Modifier.height(8.dp))
                OutlinedTextField(
                    value = kids, onValueChange = { kids = it },
                    modifier = Modifier.fillMaxWidth(),
                    label = { Text("Les enfants (prénoms, âges, détails)") },
                    minLines = 2,
                )
            }

            Section("Quand ?") {
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    whenOptions.forEachIndexed { i, w ->
                        FilterChip(
                            selected = i == whenIndex,
                            onClick = {
                                whenIndex = i
                                if (w.delayMs == null) pickTime(context) { preciseAt = it }
                            },
                            label = {
                                Text(if (w.delayMs == null && preciseAt > 0) "À ${formatTime(preciseAt)}" else w.label)
                            },
                        )
                    }
                }
            }

            message?.let { Text(it, color = MaterialTheme.colorScheme.primary) }

            FlowRow(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(onClick = {
                    val opt = whenOptions[whenIndex]
                    val at = opt.delayMs?.let { System.currentTimeMillis() + it } ?: preciseAt
                    val call = currentPlan(at)
                    message = when {
                        call == null -> "Choisis un personnage."
                        plan.isBlank() -> "Écris le plan de l'appel."
                        at <= System.currentTimeMillis() -> "Choisis une heure."
                        else -> {
                            storage.pendingCall = call
                            storage.lastKids = kids
                            storage.lastLanguage = language
                            AlarmScheduler.schedule(context, at)
                            refresh++
                            "C'est programmé pour ${formatTime(at)}. Tu peux verrouiller le téléphone."
                        }
                    }
                }) { Text("Programmer l'appel") }

                OutlinedButton(onClick = {
                    val call = currentPlan(System.currentTimeMillis())
                    val character = call?.let { storage.character(it.characterId) }
                    if (call == null || character == null) { message = "Choisis un personnage."; return@OutlinedButton }
                    AlarmScheduler.cancel(context)
                    storage.pendingCall = call
                    storage.lastKids = kids
                    storage.lastLanguage = language
                    CallNotifier.showIncomingCall(context, character)
                    context.startActivity(IncomingCallActivity.intent(context, answer = false))
                }) { Text("Appeler maintenant") }
            }

            Section("Personnages") {
                characters.forEach { c ->
                    Row(
                        Modifier.fillMaxWidth().clickable { onEditCharacter(c.id) }.padding(vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Avatar(c, 44.dp)
                        Spacer(Modifier.width(12.dp))
                        Column(Modifier.weight(1f)) {
                            Text(c.name, fontWeight = FontWeight.Medium)
                            Text(c.subtitle, style = MaterialTheme.typography.bodySmall)
                        }
                        Icon(Icons.Filled.Edit, "Modifier")
                    }
                }
                TextButton(onClick = { onEditCharacter(null) }) {
                    Icon(Icons.Filled.Add, null)
                    Spacer(Modifier.width(6.dp))
                    Text("Ajouter un personnage")
                }
            }
        }
    }
}

@Composable
private fun Section(title: String, content: @Composable () -> Unit) {
    Column {
        Text(title, style = MaterialTheme.typography.titleMedium)
        Spacer(Modifier.height(8.dp))
        content()
    }
}

@Composable
private fun WarningCard(title: String, content: @Composable () -> Unit) {
    Card(
        Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.errorContainer),
    ) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(title, fontWeight = FontWeight.Bold)
            content()
        }
    }
}

private fun formatTime(ms: Long): String = SimpleDateFormat("HH:mm", Locale.FRANCE).format(Date(ms))

/** Heure précise : aujourd'hui, ou demain si l'heure est déjà passée. */
private fun pickTime(context: Context, onPicked: (Long) -> Unit) {
    val now = Calendar.getInstance()
    TimePickerDialog(context, { _, h, m ->
        val c = Calendar.getInstance().apply {
            set(Calendar.HOUR_OF_DAY, h); set(Calendar.MINUTE, m); set(Calendar.SECOND, 0); set(Calendar.MILLISECOND, 0)
            if (timeInMillis <= System.currentTimeMillis()) add(Calendar.DAY_OF_YEAR, 1)
        }
        onPicked(c.timeInMillis)
    }, now.get(Calendar.HOUR_OF_DAY), now.get(Calendar.MINUTE), true).show()
}
