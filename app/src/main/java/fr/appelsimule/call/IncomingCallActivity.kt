package fr.appelsimule.call

import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.os.PowerManager
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.lifecycle.lifecycleScope
import fr.appelsimule.data.CallPlan
import fr.appelsimule.data.Storage
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

/** Écran d'appel : s'affiche par-dessus l'écran verrouillé et allume l'écran. */
class IncomingCallActivity : ComponentActivity() {

    private var session: CallSession? = null
    private var proximityLock: PowerManager.WakeLock? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        showOverLockScreen()
        enableEdgeToEdge()

        val storage = Storage(this)
        val plan: CallPlan? = storage.pendingCall
        val character = plan?.let { storage.character(it.characterId) }
        if (plan == null || character == null) {
            CallNotifier.cancel(this); finish(); return
        }
        // L'appel est « consommé » : il ne sonnera pas deux fois.
        storage.pendingCall = null

        val s = CallSession(this, lifecycleScope, character, plan, storage)
        session = s
        s.prefetchOpener()

        setContent {
            val state by s.state.collectAsState()
            CallScreen(
                character = character,
                state = state,
                onAnswer = { answer() },
                onDecline = { end() },
                onHangUp = { end() },
                onToggleMute = s::toggleMute,
                onToggleSpeaker = s::toggleSpeaker,
            )
        }

        // Pas de réponse au bout de 45 s : appel manqué.
        lifecycleScope.launch {
            delay(CallNotifier.RING_TIMEOUT_MS)
            if (s.state.value.phase == Phase.RINGING) end()
        }
        // Le personnage (ou une erreur) a raccroché : on ferme l'écran après un instant.
        lifecycleScope.launch {
            s.state.first { it.phase == Phase.ENDED }
            CallNotifier.cancel(this@IncomingCallActivity)
            releaseProximity()
            delay(2500)
            finishAndRemoveTask()
        }
        lifecycleScope.launch {
            CallEvents.declinedFromNotification.first()
            end()
        }

        if (intent.getBooleanExtra(EXTRA_ANSWER, false)) answer()
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        if (intent.getBooleanExtra(EXTRA_ANSWER, false)) answer()
    }

    private fun answer() {
        val s = session ?: return
        CallNotifier.cancel(this) // coupe la sonnerie
        acquireProximity()
        s.answer()
    }

    private fun end() {
        CallNotifier.cancel(this)
        session?.hangUp()
    }

    override fun onDestroy() {
        releaseProximity()
        session?.release()
        CallNotifier.cancel(this)
        super.onDestroy()
    }

    private fun showOverLockScreen() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1) {
            setShowWhenLocked(true)
            setTurnScreenOn(true)
        } else {
            @Suppress("DEPRECATION")
            window.addFlags(
                WindowManager.LayoutParams.FLAG_SHOW_WHEN_LOCKED or WindowManager.LayoutParams.FLAG_TURN_SCREEN_ON,
            )
        }
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
    }

    /** Comme un vrai appel : l'écran s'éteint contre la joue (évite de raccrocher par erreur). */
    private fun acquireProximity() {
        val pm = getSystemService(PowerManager::class.java)
        if (proximityLock == null && pm.isWakeLockLevelSupported(PowerManager.PROXIMITY_SCREEN_OFF_WAKE_LOCK)) {
            proximityLock = pm.newWakeLock(PowerManager.PROXIMITY_SCREEN_OFF_WAKE_LOCK, "appelmagique:proximity")
                .also { it.acquire(10 * 60 * 1000L) }
        }
    }

    private fun releaseProximity() {
        proximityLock?.takeIf { it.isHeld }?.release()
        proximityLock = null
    }

    companion object {
        private const val EXTRA_ANSWER = "answer"
        fun intent(context: Context, answer: Boolean) =
            Intent(context, IncomingCallActivity::class.java)
                .putExtra(EXTRA_ANSWER, answer)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_NO_USER_ACTION)
    }
}
