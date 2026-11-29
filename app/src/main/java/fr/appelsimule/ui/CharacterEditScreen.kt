@file:OptIn(ExperimentalMaterial3Api::class)

package fr.appelsimule.ui

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.speech.tts.Voice
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import fr.appelsimule.call.Speaker
import fr.appelsimule.call.isLikelyMaleVoice
import fr.appelsimule.data.Character
import fr.appelsimule.data.Storage
import fr.appelsimule.llm.CallLanguage
import kotlinx.coroutines.launch
import java.io.File
import java.util.UUID

@Composable
fun CharacterEditScreen(storage: Storage, characterId: String?, onDone: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val original = remember(characterId) {
        characterId?.let { storage.character(it) }
            ?: Character(id = UUID.randomUUID().toString(), name = "", personality = "")
    }
    var name by remember { mutableStateOf(original.name) }
    var subtitle by remember { mutableStateOf(original.subtitle) }
    var personality by remember { mutableStateOf(original.personality) }
    var photoPath by remember { mutableStateOf(original.photoPath) }
    var photoVersion by remember { mutableIntStateOf(0) }
    var englishName by remember { mutableStateOf(original.englishName) }
    var voiceName by remember { mutableStateOf(original.voiceName) }
    var voiceNameEn by remember { mutableStateOf(original.voiceNameEn) }
    var pitch by remember { mutableFloatStateOf(original.pitch) }
    var rate by remember { mutableFloatStateOf(original.speechRate) }
    var preferMale by remember { mutableStateOf(original.preferMaleVoice) }
    var voicesFr by remember { mutableStateOf<List<Voice>>(emptyList()) }
    var voicesEn by remember { mutableStateOf<List<Voice>>(emptyList()) }

    val speaker = remember { Speaker(context) }
    DisposableEffect(Unit) { onDispose { speaker.shutdown() } }
    LaunchedEffect(Unit) {
        voicesFr = speaker.voicesFor(CallLanguage.FR)
        voicesEn = speaker.voicesFor(CallLanguage.EN)
    }

    fun current() = original.copy(
        name = name.trim(), englishName = englishName.trim(), subtitle = subtitle.trim().ifBlank { "Mobile" }, personality = personality.trim(),
        photoPath = photoPath, voiceName = voiceName, voiceNameEn = voiceNameEn, pitch = pitch, speechRate = rate,
        preferMaleVoice = preferMale,
    )

    val picker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) copyPhoto(context, uri, original.id)?.let { photoPath = it; photoVersion++ }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(if (characterId == null) "Nouveau personnage" else "Modifier") },
                navigationIcon = { IconButton(onClick = onDone) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Retour") } },
            )
        },
    ) { padding ->
        Column(
            Modifier.fillMaxSize().padding(padding).imePadding().verticalScroll(rememberScrollState()).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.clickable {
                    picker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                }) { Avatar(current().copy(name = name.ifBlank { "?" }), 72.dp, version = photoVersion) }
                Spacer(Modifier.width(12.dp))
                Column {
                    TextButton(onClick = {
                        picker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                    }) { Text("Choisir une photo") }
                    if (photoPath != null) TextButton(onClick = { photoPath = null; photoVersion++ }) { Text("Retirer la photo") }
                }
            }
            OutlinedTextField(name, { name = it }, Modifier.fillMaxWidth(), label = { Text("Nom affiché pendant l'appel") }, singleLine = true)
            OutlinedTextField(
                englishName, { englishName = it }, Modifier.fillMaxWidth(), singleLine = true,
                label = { Text("Nom dans les appels en anglais (ex : Santa Claus)") },
            )
            OutlinedTextField(subtitle, { subtitle = it }, Modifier.fillMaxWidth(), label = { Text("Ligne sous le nom (ex : Mobile)") }, singleLine = true)
            OutlinedTextField(
                personality, { personality = it }, Modifier.fillMaxWidth().height(160.dp),
                label = { Text("Personnalité, façon de parler, son univers") },
            )

            Text("Voix", style = MaterialTheme.typography.titleMedium)
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text("Voix d'homme automatique", Modifier.weight(1f))
                Switch(preferMale, { preferMale = it })
            }
            val auto = if (preferMale) "automatique (homme)" else "par défaut"
            VoicePicker("Voix française $auto", voicesFr, voiceName) { voiceName = it }
            VoicePicker("Voix anglaise $auto", voicesEn, voiceNameEn) { voiceNameEn = it }
            Text("Hauteur : ${"%.2f".format(pitch)} (plus petit = plus grave)")
            Slider(pitch, { pitch = it }, valueRange = 0.5f..2.0f)
            Text("Vitesse : ${"%.2f".format(rate)}")
            Slider(rate, { rate = it }, valueRange = 0.5f..1.5f)
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                OutlinedButton(onClick = {
                    scope.launch {
                        speaker.configure(current(), CallLanguage.FR, forCall = false)
                        speaker.speak("Allô ? Bonjour, c'est ${name.ifBlank { "moi" }}. Alors, vous avez été sages aujourd'hui ?")
                    }
                }) { Text("Écouter (FR)") }
                OutlinedButton(onClick = {
                    scope.launch {
                        val c = current()
                        speaker.configure(c, CallLanguage.EN, forCall = false)
                        speaker.speak("Hello? Hi, it's ${c.nameFor(CallLanguage.EN).ifBlank { "me" }}. So, have you been good today?")
                    }
                }) { Text("Listen (EN)") }
            }

            Spacer(Modifier.height(8.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Button(enabled = name.isNotBlank(), onClick = { storage.upsertCharacter(current()); onDone() }) { Text("Enregistrer") }
                if (characterId != null) {
                    TextButton(onClick = {
                        photoPath?.let { File(it).delete() }
                        storage.deleteCharacter(original.id)
                        onDone()
                    }) { Text("Supprimer", color = MaterialTheme.colorScheme.error) }
                }
            }
        }
    }
}

@Composable
private fun VoicePicker(defaultLabel: String, voices: List<Voice>, selected: String?, onSelect: (String?) -> Unit) {
    var open by remember { mutableStateOf(false) }
    Box {
        OutlinedButton(onClick = { open = true }) {
            Text(selected?.let { n -> voiceLabel(voices.indexOfFirst { it.name == n }, voices.firstOrNull { it.name == n }) } ?: defaultLabel)
        }
        DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
            DropdownMenuItem(text = { Text(defaultLabel) }, onClick = { onSelect(null); open = false })
            voices.forEachIndexed { i, v ->
                DropdownMenuItem(text = { Text(voiceLabel(i, v)) }, onClick = { onSelect(v.name); open = false })
            }
        }
    }
}

private fun voiceLabel(index: Int, v: Voice?): String {
    if (v == null) return "Voix inconnue"
    val where = if (v.isNetworkConnectionRequired) "en ligne" else "hors ligne"
    val who = if (isLikelyMaleVoice(v)) ", homme" else ""
    return "Voix ${index + 1} (${v.locale.toLanguageTag()}, $where$who)"
}

/** Copie la photo choisie dans l'appli, réduite à 512 px. */
private fun copyPhoto(context: Context, uri: Uri, id: String): String? = runCatching {
    val bitmap = context.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it) } ?: return null
    val scale = 512f / maxOf(bitmap.width, bitmap.height)
    val scaled = if (scale < 1f) Bitmap.createScaledBitmap(bitmap, (bitmap.width * scale).toInt(), (bitmap.height * scale).toInt(), true) else bitmap
    val dir = File(context.filesDir, "photos").apply { mkdirs() }
    val file = File(dir, "$id.jpg")
    file.outputStream().use { scaled.compress(Bitmap.CompressFormat.JPEG, 90, it) }
    file.absolutePath
}.getOrNull()
