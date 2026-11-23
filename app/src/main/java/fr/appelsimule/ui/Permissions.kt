package fr.appelsimule.ui

import android.Manifest
import android.app.AlarmManager
import android.app.NotificationManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.core.content.ContextCompat

data class PermissionStatus(
    val microphone: Boolean,
    val notifications: Boolean,
    val fullScreen: Boolean,
    val exactAlarm: Boolean,
) {
    val allGood get() = microphone && notifications && fullScreen && exactAlarm
}

fun readPermissions(context: Context): PermissionStatus {
    fun granted(p: String) = ContextCompat.checkSelfPermission(context, p) == PackageManager.PERMISSION_GRANTED
    val nm = context.getSystemService(NotificationManager::class.java)
    val am = context.getSystemService(AlarmManager::class.java)
    return PermissionStatus(
        microphone = granted(Manifest.permission.RECORD_AUDIO),
        notifications = (Build.VERSION.SDK_INT < 33 || granted(Manifest.permission.POST_NOTIFICATIONS)) && nm.areNotificationsEnabled(),
        fullScreen = Build.VERSION.SDK_INT < 34 || nm.canUseFullScreenIntent(),
        exactAlarm = Build.VERSION.SDK_INT < 31 || am.canScheduleExactAlarms(),
    )
}

fun runtimePermissionsToAsk(): Array<String> = buildList {
    add(Manifest.permission.RECORD_AUDIO)
    if (Build.VERSION.SDK_INT >= 33) add(Manifest.permission.POST_NOTIFICATIONS)
}.toTypedArray()

fun openFullScreenSettings(context: Context) {
    val intent = if (Build.VERSION.SDK_INT >= 34)
        Intent(Settings.ACTION_MANAGE_APP_USE_FULL_SCREEN_INTENT, Uri.parse("package:" + context.packageName))
    else appDetails(context)
    runCatching { context.startActivity(intent) }.onFailure { context.startActivity(appDetails(context)) }
}

fun openExactAlarmSettings(context: Context) {
    val intent = if (Build.VERSION.SDK_INT >= 31)
        Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM, Uri.parse("package:" + context.packageName))
    else appDetails(context)
    runCatching { context.startActivity(intent) }.onFailure { context.startActivity(appDetails(context)) }
}

fun appDetails(context: Context) =
    Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:" + context.packageName))
