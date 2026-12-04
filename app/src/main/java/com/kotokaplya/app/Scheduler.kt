package com.kotokaplya.app

import android.Manifest
import android.app.AlarmManager
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import androidx.core.graphics.drawable.toBitmap

object Scheduler {
    const val CHANNEL = "cat_reminders"
    const val ACTION_ALARM = "com.kotokaplya.app.ALARM"
    const val ACTION_DONE = "com.kotokaplya.app.DONE"
    const val ACTION_SNOOZE = "com.kotokaplya.app.SNOOZE"
    const val EXTRA_KIND = "kind"

    private const val FLAGS = PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE

    fun ensureChannel(ctx: Context) {
        val nm = ctx.getSystemService(NotificationManager::class.java) ?: return
        if (nm.getNotificationChannel(CHANNEL) == null) {
            val ch = NotificationChannel(CHANNEL, "Напоминания про водичку", NotificationManager.IMPORTANCE_HIGH)
            ch.description = "Замена воды и фильтров в поилке"
            ch.enableVibration(true)
            nm.createNotificationChannel(ch)
        }
    }

    private fun alarmIntent(ctx: Context, kind: Kind): PendingIntent {
        val i = Intent(ctx, AlarmReceiver::class.java)
            .setAction(ACTION_ALARM)
            .putExtra(EXTRA_KIND, kind.key)
        return PendingIntent.getBroadcast(ctx, 10 + kind.ordinal, i, FLAGS)
    }

    fun scheduleAll(ctx: Context) {
        Kind.entries.forEach { schedule(ctx, Store.load(ctx, it)) }
    }

    fun schedule(ctx: Context, r: Reminder) {
        val am = ctx.getSystemService(AlarmManager::class.java) ?: return
        val pi = alarmIntent(ctx, r.kind)
        am.cancel(pi)
        val at = r.nextAlarm(System.currentTimeMillis()) ?: return
        try {
            if (Build.VERSION.SDK_INT >= 31 && !am.canScheduleExactAlarms()) {
                am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, pi)
            } else {
                am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, pi)
            }
        } catch (e: SecurityException) {
            am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, pi)
        }
    }

    fun canNotify(ctx: Context): Boolean {
        if (Build.VERSION.SDK_INT >= 33 &&
            ContextCompat.checkSelfPermission(ctx, Manifest.permission.POST_NOTIFICATIONS) !=
            PackageManager.PERMISSION_GRANTED
        ) return false
        return NotificationManagerCompat.from(ctx).areNotificationsEnabled()
    }

    fun notificationId(kind: Kind) = 1000 + kind.ordinal

    fun showNotification(ctx: Context, r: Reminder) {
        ensureChannel(ctx)
        if (!canNotify(ctx)) return
        val kind = r.kind
        val now = System.currentTimeMillis()

        val open = PendingIntent.getActivity(
            ctx, 100 + kind.ordinal,
            Intent(ctx, MainActivity::class.java)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP),
            FLAGS,
        )
        val done = PendingIntent.getBroadcast(
            ctx, 200 + kind.ordinal,
            Intent(ctx, ActionReceiver::class.java).setAction(ACTION_DONE).putExtra(EXTRA_KIND, kind.key),
            FLAGS,
        )
        val snooze = PendingIntent.getBroadcast(
            ctx, 300 + kind.ordinal,
            Intent(ctx, ActionReceiver::class.java).setAction(ACTION_SNOOZE).putExtra(EXTRA_KIND, kind.key),
            FLAGS,
        )

        val text = "Мур! Последняя замена — ${Fmt.dateTime(r.lastDone, now)}."
        val builder = NotificationCompat.Builder(ctx, CHANNEL)
            .setSmallIcon(R.drawable.ic_stat_cat)
            .setContentTitle(kind.notifTitle)
            .setContentText(text)
            .setStyle(NotificationCompat.BigTextStyle().bigText(text))
            .setColor(kind.accent.toInt())
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setCategory(NotificationCompat.CATEGORY_REMINDER)
            .setAutoCancel(true)
            .setContentIntent(open)
            .addAction(0, "Готово ✓", done)
            .addAction(0, "Через час", snooze)

        try {
            ContextCompat.getDrawable(ctx, R.drawable.ic_launcher_foreground)
                ?.toBitmap(192, 192)
                ?.let { builder.setLargeIcon(it) }
        } catch (_: Exception) {
        }

        try {
            NotificationManagerCompat.from(ctx).notify(notificationId(kind), builder.build())
        } catch (_: SecurityException) {
        }
    }

    fun cancelNotification(ctx: Context, kind: Kind) {
        NotificationManagerCompat.from(ctx).cancel(notificationId(kind))
    }
}

/** Срабатывает будильник → показываем уведомление и планируем следующее. */
class AlarmReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val kind = Kind.of(intent.getStringExtra(Scheduler.EXTRA_KIND)) ?: return
        val now = System.currentTimeMillis()
        var r = Store.load(context, kind)
        if (r.enabled) {
            val snoozeFired = r.snoozeUntil in 1L..(now + 120_000L)
            val dueReached = now >= r.dueAt() - 120_000L
            if (snoozeFired || dueReached) {
                Scheduler.showNotification(context, r)
            }
            if (snoozeFired) {
                r = r.copy(snoozeUntil = 0L)
                Store.save(context, r)
            }
        }
        Scheduler.schedule(context, r)
    }
}

/** Кнопки в уведомлении: «Готово ✓» и «Через час». */
class ActionReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val kind = Kind.of(intent.getStringExtra(Scheduler.EXTRA_KIND)) ?: return
        val now = System.currentTimeMillis()
        val r = Store.load(context, kind)
        val updated = when (intent.action) {
            Scheduler.ACTION_DONE -> r.copy(lastDone = now, snoozeUntil = 0L)
            Scheduler.ACTION_SNOOZE -> r.copy(snoozeUntil = now + 60L * 60_000L)
            else -> return
        }
        Store.save(context, updated)
        Scheduler.cancelNotification(context, kind)
        Scheduler.schedule(context, updated)
    }
}

/** После перезагрузки телефона / смены времени — заново ставим все напоминания. */
class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        Scheduler.ensureChannel(context)
        Scheduler.scheduleAll(context)
    }
}
