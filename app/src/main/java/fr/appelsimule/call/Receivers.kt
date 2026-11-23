package fr.appelsimule.call

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import fr.appelsimule.data.Storage

/** L'heure est venue : on fait « sonner » le téléphone. */
class AlarmReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val storage = Storage(context)
        val call = storage.pendingCall ?: return
        val character = storage.character(call.characterId) ?: return
        CallNotifier.showIncomingCall(context, character)
    }
}

/** Bouton « Refuser » de la notification. */
class DeclineReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        CallNotifier.cancel(context)
        Storage(context).pendingCall = null
        CallEvents.declinedFromNotification.tryEmit(Unit)
    }
}

/** Après un redémarrage, les alarmes sont perdues : on reprogramme l'appel s'il est encore à venir. */
class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != Intent.ACTION_BOOT_COMPLETED) return
        val storage = Storage(context)
        val call = storage.pendingCall ?: return
        if (call.triggerAtMillis > System.currentTimeMillis()) AlarmScheduler.schedule(context, call.triggerAtMillis)
        else storage.pendingCall = null
    }
}

object CallEvents {
    val declinedFromNotification = kotlinx.coroutines.flow.MutableSharedFlow<Unit>(extraBufferCapacity = 1)
}
