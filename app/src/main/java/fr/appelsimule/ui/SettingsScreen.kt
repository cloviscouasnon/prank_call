@file:OptIn(ExperimentalMaterial3Api::class)

package fr.appelsimule.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import fr.appelsimule.data.Storage
import fr.appelsimule.llm.ClaudeClient
import fr.appelsimule.llm.ClaudeResult
import fr.appelsimule.llm.Turn
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Composable
fun SettingsScreen(storage: Storage, onBack: () -> Unit) {
    val scope = rememberCoroutineScope()
    var key by remember { mutableStateOf(storage.apiKey) }
    var showKey by remember { mutableStateOf(false) }
    var model by remember { mutableStateOf(storage.model) }
    var speaker by remember { mutableStateOf(storage.speakerByDefault) }
    var testResult by remember { mutableStateOf<String?>(null) }

    fun save() { storage.apiKey = key; storage.model = model; storage.speakerByDefault = speaker }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Réglages") },
                navigationIcon = { IconButton(onClick = { save(); onBack() }) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Retour") } },
            )
        },
    ) { padding ->
        Column(
            Modifier.fillMaxSize().padding(padding).imePadding().verticalScroll(rememberScrollState()).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text("Clé API Claude", style = MaterialTheme.typography.titleMedium)
            Text("À créer sur console.anthropic.com, rubrique API Keys. Elle reste sur ce téléphone.", style = MaterialTheme.typography.bodySmall)
            OutlinedTextField(
                value = key, onValueChange = { key = it }, singleLine = true,
                modifier = Modifier.fillMaxWidth(),
                placeholder = { Text("sk-ant-…") },
                visualTransformation = if (showKey) VisualTransformation.None else PasswordVisualTransformation(),
                trailingIcon = {
                    IconButton(onClick = { showKey = !showKey }) {
                        Icon(if (showKey) Icons.Filled.VisibilityOff else Icons.Filled.Visibility, "Afficher")
                    }
                },
            )

            Text("Modèle", style = MaterialTheme.typography.titleMedium)
            Storage.MODELS.forEach { (id, label) ->
                Row(Modifier.fillMaxWidth().clickable { model = id }, verticalAlignment = Alignment.CenterVertically) {
                    RadioButton(selected = model == id, onClick = { model = id })
                    Text(label)
                }
            }

            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("Haut-parleur au décroché")
                    Text("Pratique si l'enfant ne colle pas le téléphone à l'oreille.", style = MaterialTheme.typography.bodySmall)
                }
                Spacer(Modifier.width(8.dp))
                Switch(checked = speaker, onCheckedChange = { speaker = it })
            }

            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Button(onClick = { save(); onBack() }) { Text("Enregistrer") }
                OutlinedButton(enabled = key.isNotBlank(), onClick = {
                    save()
                    testResult = "Test en cours…"
                    scope.launch {
                        val r = withContext(Dispatchers.IO) {
                            runCatching {
                                ClaudeClient(key.trim(), model).use {
                                    it.reply("Tu es le Père Noël au téléphone. Réponds en une phrase courte.", listOf(Turn(false, "Allô ?")))
                                }
                            }.getOrElse { ClaudeResult.Failure("Erreur : ${it.message}") }
                        }
                        testResult = when (r) {
                            is ClaudeResult.Reply -> "Ça marche ! Réponse : « ${r.text} »"
                            is ClaudeResult.Failure -> r.userMessage
                        }
                    }
                }) { Text("Tester") }
            }
            testResult?.let { Text(it) }
        }
    }
}
