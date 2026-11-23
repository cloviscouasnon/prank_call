package fr.appelsimule.call

import android.Manifest
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.BitmapFactory
import android.media.AudioAttributes
import android.provider.Settings
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.app.Person
import androidx.core.content.ContextCompat
import androidx.core.graphics.drawable.IconCompat
import fr.appelsimule.R
import fr.appelsimule.data.Character

/**
 * Notification d'appel entrant : sonnerie du téléphone en boucle, vibration,
 * style « appel » d'Android et ouverture plein écran quand l'écran est verrouillé.
 */
object CallNotifier {
    private const val CHANNEL_ID = "appels_entrants"
    private const val NOTIFICATION_ID = 4242
    const val RING_TIMEOUT_MS = 45_000L

    fun ensureChannel(context: Context) {
        val nm = context.getSystemService(NotificationManager::class.java)
        if (nm.getNotificationChannel(CHANNEL_ID) != null) return
        val channel = NotificationChannel(CHANNEL_ID, "Appels entrants", NotificationManager.IMPORTANCE_HIGH).apply {
            description = "Sonnerie des appels simulés"
            setSound(
                Settings.System.DEFAULT_RINGTONE_URI, // la sonnerie choisie sur le téléphone
                AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_NOTIFICATION_RINGTONE)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                    .build(),
            )
            enableVibration(true)
            vibrationPattern = longArrayOf(0, 1000, 1000)
            lockscreenVisibility = Notification.VISIBILITY_PUBLIC
            setBypassDnd(false)
        }
        nm.createNotificationChannel(channel)
    }

    fun showIncomingCall(context: Context, character: Character) {
        ensureChannel(context)
        if (ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED &&
            android.os.Build.VERSION.SDK_INT >= 33
        ) {
            // Sans notification, on tente au moins d'ouvrir l'écran d'appel.
            context.startActivity(IncomingCallActivity.intent(context, answer = false).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            return
        }

        val fullScreen = PendingIntent.getActivity(
            context, 1, IncomingCallActivity.intent(context, answer = false),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val answer = PendingIntent.getActivity(
            context, 2, IncomingCallActivity.intent(context, answer = true),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val decline = PendingIntent.getBroadcast(
            context, 3, Intent(context, DeclineReceiver::class.java),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

        val person = Person.Builder()
            .setName(character.name)
            .setImportant(true)
            .apply {
                character.photoPath?.let { path ->
                    BitmapFactory.decodeFile(path)?.let { setIcon(IconCompat.createWithBitmap(it)) }
                }
            }
            .build()

        val notification = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_call)
            .setContentTitle(character.name)
            .setContentText("Appel entrant")
            .setCategory(NotificationCompat.CATEGORY_CALL)
            .setPriority(NotificationCompat.PRIORITY_MAX)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setOngoing(true)
            .setAutoCancel(false)
            .setContentIntent(fullScreen)
            .setFullScreenIntent(fullScreen, true)
            .setStyle(NotificationCompat.CallStyle.forIncomingCall(person, decline, answer))
            .addPerson(person)
            .setTimeoutAfter(RING_TIMEOUT_MS)
            .build()
        notification.flags = notification.flags or Notification.FLAG_INSISTENT // sonne en boucle

        try {
            NotificationManagerCompat.from(context).notify(NOTIFICATION_ID, notification)
        } catch (e: SecurityException) {
            context.startActivity(IncomingCallActivity.intent(context, answer = false).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        }
    }

    fun cancel(context: Context) {
        NotificationManagerCompat.from(context).cancel(NOTIFICATION_ID)
    }
}
