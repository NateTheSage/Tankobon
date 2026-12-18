package me.devsaki.hentoid.util.notification

import android.app.Notification
import android.app.PendingIntent
import android.content.Context
import android.content.Intent

// Hendroid : immutable on every API level (FLAG_IMMUTABLE exists since API 23)
private const val pendingIntentActivityFlags: Int =
    PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE

private const val pendingIntentActionFlags: Int =
    PendingIntent.FLAG_CANCEL_CURRENT or PendingIntent.FLAG_IMMUTABLE

abstract class BaseNotification {
    abstract fun onCreateNotification(context: Context): Notification

    fun getPendingIntentForAction(context: Context, clazz: Class<out Any>): PendingIntent {
        val targetIntent = Intent(context, clazz)
        return PendingIntent.getBroadcast(context, 0, targetIntent, pendingIntentActionFlags)
    }

    fun getPendingIntentForActivity(context: Context, clazz: Class<out Any>): PendingIntent {
        val targetIntent = Intent(context, clazz)
        targetIntent.flags = Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP
        return PendingIntent.getActivity(context, 0, targetIntent, pendingIntentActivityFlags)
    }
}