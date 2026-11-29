@file:OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)

package fr.appelsimule.call

import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AddIcCall
import androidx.compose.material.icons.filled.Call
import androidx.compose.material.icons.filled.CallEnd
import androidx.compose.material.icons.filled.Dialpad
import androidx.compose.material.icons.automirrored.filled.Message
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.MicOff
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.Videocam
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import fr.appelsimule.data.Character
import fr.appelsimule.ui.Avatar

private val Green = Color(0xFF1E8E3E)
private val Red = Color(0xFFD93025)
private val Grey = Color(0xFFBDC1C6)
private val ButtonBg = Color(0xFF3C4043)
private val Background = Brush.verticalGradient(listOf(Color(0xFF202124), Color(0xFF2B2F3A), Color(0xFF15171A)))

@Composable
fun CallScreen(
    character: Character,
    state: CallUiState,
    onAnswer: () -> Unit,
    onDecline: () -> Unit,
    onHangUp: () -> Unit,
    onToggleMute: () -> Unit,
    onToggleSpeaker: () -> Unit,
) {
    // Appui long sur le nom : affiche la transcription (pour le parent).
    var showTranscript by remember { mutableStateOf(false) }

    Box(Modifier.fillMaxSize().background(Background).statusBarsPadding().navigationBarsPadding()) {
        Column(Modifier.fillMaxSize(), horizontalAlignment = Alignment.CenterHorizontally) {
            Spacer(Modifier.height(56.dp))
            Text(
                when (state.phase) {
                    Phase.RINGING -> "Appel entrant"
                    Phase.TALKING -> formatDuration(state.seconds)
                    Phase.ENDED -> "Appel terminé"
                },
                color = Grey, fontSize = 16.sp,
            )
            Spacer(Modifier.height(12.dp))
            Text(
                character.name,
                color = Color.White, fontSize = 34.sp, fontWeight = FontWeight.Normal,
                modifier = Modifier.combinedClickable(onClick = {}, onLongClick = { showTranscript = !showTranscript }),
            )
            Spacer(Modifier.height(6.dp))
            Text(character.subtitle, color = Grey, fontSize = 16.sp)
            Spacer(Modifier.height(48.dp))
            Avatar(character, 136.dp)

            Spacer(Modifier.weight(1f))
            when (state.phase) {
                Phase.RINGING -> RingingButtons(onAnswer, onDecline)
                Phase.TALKING -> InCallButtons(state, onHangUp, onToggleMute, onToggleSpeaker)
                Phase.ENDED -> {
                    state.error?.let { Text(it, color = Grey, fontSize = 13.sp, modifier = Modifier.padding(24.dp)) }
                    Spacer(Modifier.height(120.dp))
                }
            }
        }

        if (showTranscript) {
            Column(
                Modifier.align(Alignment.Center).fillMaxWidth().padding(16.dp)
                    .clip(RoundedCornerShape(16.dp)).background(Color(0xE6000000)).padding(16.dp)
                    .height(320.dp).verticalScroll(rememberScrollState()),
            ) {
                Text("État : ${state.doing}", color = Grey, fontSize = 12.sp)
                state.error?.let { Text(it, color = Color(0xFFF28B82), fontSize = 12.sp) }
                state.transcript.forEach { t ->
                    Text(
                        (if (t.fromCharacter) "${character.name} : " else "Enfant : ") + t.text,
                        color = if (t.fromCharacter) Color.White else Color(0xFF8AB4F8),
                        fontSize = 13.sp, modifier = Modifier.padding(top = 6.dp),
                    )
                }
            }
        }
    }
}

@Composable
private fun RingingButtons(onAnswer: () -> Unit, onDecline: () -> Unit) {
    val pulse by rememberInfiniteTransition(label = "pulse").animateFloat(
        initialValue = 1f, targetValue = 1.12f,
        animationSpec = infiniteRepeatable(tween(700), RepeatMode.Reverse), label = "scale",
    )
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.AutoMirrored.Filled.Message, null, tint = Grey, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(6.dp))
            Text("Répondre par message", color = Grey, fontSize = 13.sp)
        }
        Spacer(Modifier.height(36.dp))
        Row(Modifier.fillMaxWidth().padding(horizontal = 56.dp), horizontalArrangement = Arrangement.SpaceBetween) {
            RoundAction(Icons.Filled.CallEnd, Red, "Refuser", onDecline)
            RoundAction(Icons.Filled.Call, Green, "Répondre", onAnswer, Modifier.scale(pulse))
        }
        Spacer(Modifier.height(64.dp))
    }
}

@Composable
private fun InCallButtons(state: CallUiState, onHangUp: () -> Unit, onToggleMute: () -> Unit, onToggleSpeaker: () -> Unit) {
    // Boutons décoratifs comme sur un vrai appel ; seuls Muet et Haut-parleur agissent.
    var keypad by remember { mutableStateOf(false) }
    var hold by remember { mutableStateOf(false) }
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 32.dp), horizontalArrangement = Arrangement.SpaceEvenly) {
            SmallAction(if (state.muted) Icons.Filled.MicOff else Icons.Filled.Mic, "Muet", state.muted, onToggleMute)
            SmallAction(Icons.Filled.Dialpad, "Clavier", keypad) { keypad = !keypad }
            SmallAction(Icons.AutoMirrored.Filled.VolumeUp, "Haut-parleur", state.speaker, onToggleSpeaker)
        }
        Spacer(Modifier.height(20.dp))
        Row(Modifier.fillMaxWidth().padding(horizontal = 32.dp), horizontalArrangement = Arrangement.SpaceEvenly) {
            SmallAction(Icons.Filled.AddIcCall, "Ajouter", false) {}
            SmallAction(Icons.Filled.Videocam, "Vidéo", false) {}
            SmallAction(Icons.Filled.Pause, "Attente", hold) { hold = !hold }
        }
        Spacer(Modifier.height(40.dp))
        RoundAction(Icons.Filled.CallEnd, Red, null, onHangUp)
        Spacer(Modifier.height(48.dp))
    }
}

@Composable
private fun RoundAction(icon: ImageVector, color: Color, label: String?, onClick: () -> Unit, modifier: Modifier = Modifier) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Box(
            modifier.size(72.dp).clip(CircleShape).background(color)
                .combinedClickable(onClick = onClick),
            contentAlignment = Alignment.Center,
        ) { Icon(icon, label, tint = Color.White, modifier = Modifier.size(32.dp)) }
        if (label != null) {
            Spacer(Modifier.height(8.dp))
            Text(label, color = Grey, fontSize = 13.sp)
        }
    }
}

@Composable
private fun SmallAction(icon: ImageVector, label: String, active: Boolean, onClick: () -> Unit) {
    Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.width(88.dp)) {
        Box(
            Modifier.size(60.dp).clip(CircleShape).background(if (active) Color(0xFFE8EAED) else ButtonBg)
                .combinedClickable(onClick = onClick),
            contentAlignment = Alignment.Center,
        ) { Icon(icon, label, tint = if (active) Color(0xFF202124) else Color.White, modifier = Modifier.size(26.dp)) }
        Spacer(Modifier.height(6.dp))
        Text(label, color = Grey, fontSize = 12.sp)
    }
}

private fun formatDuration(s: Int) = "%02d:%02d".format(s / 60, s % 60)
