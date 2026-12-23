package com.autotap.app.backend

import android.Manifest
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Rect
import android.graphics.Typeface
import android.os.Build
import android.provider.Settings
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import androidx.core.graphics.drawable.IconCompat
import com.autotap.app.MainActivity
import com.autotap.app.R

class LiveUpdateNotifier(private val context: Context) {
    private val notificationManager =
        context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager

    init {
        ensureChannel()
    }

    private fun ensureChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val existing = notificationManager.getNotificationChannel(CHANNEL_ID)
            if (existing == null) {
                val channel = NotificationChannel(
                    CHANNEL_ID,
                    context.getString(R.string.notif_live_channel),
                    NotificationManager.IMPORTANCE_HIGH,
                ).apply {
                    description = context.getString(R.string.notif_live_desc)
                    setShowBadge(false)
                    enableVibration(false)
                    setSound(null, null)
                    lockscreenVisibility = Notification.VISIBILITY_PUBLIC
                }
                notificationManager.createNotificationChannel(channel)
            }
        }
    }

    fun hasNotificationPermission(): Boolean {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val granted = ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS,
            ) == PackageManager.PERMISSION_GRANTED
            if (!granted) return false
        }
        return NotificationManagerCompat.from(context).areNotificationsEnabled()
    }

    fun canPostPromoted(): Boolean {
        return if (Build.VERSION.SDK_INT >= 36) {
            runCatching { notificationManager.canPostPromotedNotifications() }.getOrDefault(false)
        } else {
            false
        }
    }

    fun openPromotionSettings() {
        val intent = if (Build.VERSION.SDK_INT >= 36) {
            Intent(Settings.ACTION_APP_NOTIFICATION_PROMOTION_SETTINGS).apply {
                putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
        } else {
            Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).apply {
                putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
        }
        runCatching { context.startActivity(intent) }
    }

    fun updateStep(
        flowName: String,
        stepIndex: Int,
        totalSteps: Int,
        stepLabel: String,
    ) {
        if (!hasNotificationPermission()) return

        val safeTotal = totalSteps.coerceAtLeast(1)
        val current = (stepIndex + 1).coerceIn(1, safeTotal)
        val progressText = "$current/$safeTotal"

        val progressIcon = IconCompat.createWithBitmap(createProgressBitmap(progressText))
        val badgeIcon = createProgressBitmap(progressText, sizePx = 192, badgeStyle = true)
        val launchIntent = PendingIntent.getActivity(
            context,
            0,
            Intent(context, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
            },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

        val progressValue = current * 100
        val segments = List(safeTotal) { idx ->
            NotificationCompat.ProgressStyle.Segment(100).setColor(
                if (idx < current) COLOR_SEGMENT_DONE else COLOR_SEGMENT_TODO,
            )
        }
        val style = NotificationCompat.ProgressStyle()
            .setProgressSegments(segments)
            .setProgress(progressValue)
            .setStyledByProgress(true)

        val builder = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(progressIcon)
            .setLargeIcon(badgeIcon)
            .setContentTitle(stepLabel)
            .setContentText("$progressText · $flowName")
            .setSubText(progressText)
            .setShortCriticalText(stepLabel)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setShowWhen(false)
            .setColor(COLOR_ACCENT)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setCategory(NotificationCompat.CATEGORY_PROGRESS)
            .setContentIntent(launchIntent)
            .setRequestPromotedOngoing(true)
            .setStyle(style)

        runCatching {
            notificationManager.notify(NOTIFICATION_ID, builder.build())
        }
    }

    fun finish(flowName: String, success: Boolean, totalSteps: Int, detail: String = "") {
        if (!hasNotificationPermission()) return

        val safeTotal = totalSteps.coerceAtLeast(1)
        val title = when {
            success -> context.getString(R.string.notif_done)
            detail.isNotBlank() -> detail
            else -> context.getString(R.string.notif_failed)
        }
        val badge = if (success) "$safeTotal/$safeTotal" else "!"
        val iconBitmap = createProgressBitmap(badge, badgeStyle = true, accentColor = if (success) COLOR_ACCENT else COLOR_ERROR)

        val launchIntent = PendingIntent.getActivity(
            context,
            0,
            Intent(context, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
            },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

        val builder = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(IconCompat.createWithBitmap(createProgressBitmap(badge)))
            .setLargeIcon(iconBitmap)
            .setContentTitle(title)
            .setContentText(flowName)
            .setShortCriticalText(title)
            .setOngoing(false)
            .setAutoCancel(true)
            .setOnlyAlertOnce(true)
            .setColor(if (success) COLOR_ACCENT else COLOR_ERROR)
            .setContentIntent(launchIntent)
            .setTimeoutAfter(8_000L)

        runCatching {
            notificationManager.notify(NOTIFICATION_ID, builder.build())
        }
    }

    fun cancel() {
        notificationManager.cancel(NOTIFICATION_ID)
    }

    private fun createProgressBitmap(
        text: String,
        sizePx: Int = 96,
        badgeStyle: Boolean = false,
        accentColor: Int = COLOR_ACCENT,
    ): Bitmap {
        val bitmap = Bitmap.createBitmap(sizePx, sizePx, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)

        if (badgeStyle) {
            val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = accentColor
                style = Paint.Style.FILL
            }
            val radius = sizePx * 0.24f
            canvas.drawRoundRect(0f, 0f, sizePx.toFloat(), sizePx.toFloat(), radius, radius, bgPaint)
        }

        val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            textAlign = Paint.Align.CENTER
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            textSize = when (text.length) {
                1 -> sizePx * 0.93f
                2 -> sizePx * 0.84f
                3 -> sizePx * 0.69f
                4 -> sizePx * 0.56f
                else -> sizePx * 0.45f
            }
        }

        val bounds = Rect()
        textPaint.getTextBounds(text, 0, text.length, bounds)
        val maxWidth = if (badgeStyle) sizePx * 0.90f else sizePx * 0.98f
        val maxHeight = if (badgeStyle) sizePx * 0.82f else sizePx * 0.92f
        if (bounds.width() > maxWidth || bounds.height() > maxHeight) {
            val scale = minOf(
                maxWidth / bounds.width().coerceAtLeast(1),
                maxHeight / bounds.height().coerceAtLeast(1),
            )
            textPaint.textSize *= scale
            textPaint.getTextBounds(text, 0, text.length, bounds)
        }

        val centerX = sizePx / 2f - bounds.exactCenterX()
        val centerY = sizePx / 2f - bounds.exactCenterY()
        canvas.textAlignLeftAndDraw(text, centerX, centerY, textPaint)
        return bitmap
    }

    private fun Canvas.textAlignLeftAndDraw(text: String, x: Float, y: Float, paint: Paint) {
        paint.textAlign = Paint.Align.LEFT
        drawText(text, x, y, paint)
    }

    companion object {
        const val CHANNEL_ID = "autotap_live_updates"
        const val NOTIFICATION_ID = 4201

        private val COLOR_ACCENT = Color.parseColor("#0F766E")
        private val COLOR_SEGMENT_DONE = Color.parseColor("#0F766E")
        private val COLOR_SEGMENT_TODO = Color.parseColor("#CBD5E1")
        private val COLOR_ERROR = Color.parseColor("#B91C1C")
    }
}
