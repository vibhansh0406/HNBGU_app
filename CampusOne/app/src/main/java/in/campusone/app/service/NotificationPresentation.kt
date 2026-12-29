package `in`.campusone.app.service

import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import `in`.campusone.app.MainActivity
import `in`.campusone.app.R
import java.util.UUID

/** Native system notification chrome; Android controls layout, permission and heads-up behavior. */
internal fun campusNotificationIntent(context: Context, key: String, type: String, id: String): PendingIntent {
    val intent = Intent(context, MainActivity::class.java).apply {
        action = "in.campusone.app.NOTIFICATION_CLICK"
        data = Uri.Builder().scheme("campusone").authority("inbox")
            .appendPath(UUID.nameUUIDFromBytes(key.toByteArray(Charsets.UTF_8)).toString()).build()
        putExtra("target_type", type)
        putExtra("target_id", id)
        flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
    }
    return PendingIntent.getActivity(context, 0, intent, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
}

internal fun NotificationCompat.Builder.campusPresentation(
    context: Context, channelId: String, title: String, body: String, categoryLabel: String, destination: PendingIntent
): NotificationCompat.Builder = setSmallIcon(R.drawable.ic_notification)
    .setColor(ContextCompat.getColor(context, R.color.campusone_primary))
    .setContentTitle(notificationLine(title).ifBlank { categoryLabel })
    .setContentText(notificationLine(body).ifBlank { context.getString(R.string.river_alert_title) })
    .setSubText(categoryLabel)
    .setStyle(NotificationCompat.BigTextStyle()
        .setBigContentTitle(notificationLine(title).ifBlank { categoryLabel })
        .bigText(body.trim().ifBlank { context.getString(R.string.river_alert_title) }))
    .setVisibility(NotificationCompat.VISIBILITY_PRIVATE)
    .setPublicVersion(NotificationCompat.Builder(context, channelId)
        .setSmallIcon(R.drawable.ic_notification)
        .setContentTitle(context.getString(R.string.notifications_title))
        .setContentText(context.getString(R.string.push_private_preview))
        .build())
    .setContentIntent(destination)
    .addAction(0, context.getString(R.string.push_open), destination)
    .setOnlyAlertOnce(true)
    .setAutoCancel(true)

private val lineBreaks = Regex("[\\s\\p{Z}]+")
/** Fold line breaks only for previews. Keep Hindi vowel signs and joiners attached. */
internal fun notificationLine(value: String): String = value.trim().replace(lineBreaks, " ")
