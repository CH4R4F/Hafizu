package com.salathabit.app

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
import com.salathabit.core.AlarmKind
import com.salathabit.core.Cell
import com.salathabit.core.PrayerId
import com.salathabit.core.Status
import java.time.Duration

/** Keeps exactly one alarm set: the next reminder that matters. Each one sets the one after it. */
object Reminders {
    private const val CHANNEL = "prayers"
    private const val NOTIFICATION = 1
    const val FIRE = "com.salathabit.app.FIRE"
    const val PRAYED = "com.salathabit.app.PRAYED"
    private const val PRAYER = "prayer"
    private const val KIND = "kind"

    fun schedule(context: Context) {
        val alarms = context.getSystemService(AlarmManager::class.java)
        val state = context.store.state.value
        val next = if (state.settings.reminders && state.settings.onboarded) {
            context.store.tracker(state)?.nextAlarm(state.settings.snoozeAt)
        } else null
        val intent = Intent(context, ReminderReceiver::class.java).setAction(FIRE)
        if (next != null) intent.putExtra(PRAYER, next.id.toString()).putExtra(KIND, next.kind.name)
        val pending = PendingIntent.getBroadcast(
            context, 0, intent, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        if (next == null) return alarms.cancel(pending)
        val at = next.at.toEpochMilli()
        if (Build.VERSION.SDK_INT < 31 || alarms.canScheduleExactAlarms()) {
            alarms.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, pending)
        } else {
            alarms.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, pending)
        }
    }

    fun canNotify(context: Context): Boolean = NotificationManagerCompat.from(context).areNotificationsEnabled() &&
        (Build.VERSION.SDK_INT < 33 ||
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED)

    fun clear(context: Context) {
        AdhanService.dismiss(context)
        NotificationManagerCompat.from(context).cancel(NOTIFICATION)
    }

    fun handle(context: Context, intent: Intent) {
        if (intent.action == AdhanService.TRY) {
            val tracker = context.store.tracker() ?: return
            AdhanService.start(context, tracker.current ?: tracker.next, test = true)
            return
        }
        val id = intent.getStringExtra(PRAYER)?.let(PrayerId::parse) ?: return
        val store = context.store
        val tracker = store.tracker() ?: return
        when (intent.action) {
            PRAYED -> {
                clear(context)
                if (tracker.cell(id) == Cell.NOW) store.mark(id, Status.ON_TIME)
            }
            FIRE -> {
                val kind = AlarmKind.valueOf(intent.getStringExtra(KIND)!!)
                val alert = store.state.value.settings.alerts.getValue(id.prayer)
                when {
                    tracker.cell(id) != Cell.NOW -> Unit
                    kind == AlarmKind.SNOOZE -> show(context, id, kind) // Asked for by hand, so it always comes.
                    alert == Alert.OFF -> Unit
                    kind == AlarmKind.START && alert == Alert.ADHAN && AdhanService.start(context, id) -> Unit
                    else -> show(context, id, kind)
                }
                schedule(context)
            }
        }
    }

    fun showQuietly(context: Context, id: PrayerId) = show(context, id, AlarmKind.START, silent = true)

    private fun show(base: Context, id: PrayerId, kind: AlarmKind, silent: Boolean = false) {
        if (!canNotify(base)) return
        val context = base.inChosenLanguage()
        val end = base.store.tracker()!!.clock.window(id).end
        val name = context.getString(id.prayer.title)
        val nudge = kind == AlarmKind.NUDGE
        base.getSystemService(NotificationManager::class.java).createNotificationChannel(
            NotificationChannel(CHANNEL, context.getString(R.string.reminders), NotificationManager.IMPORTANCE_HIGH),
        )
        val open = PendingIntent.getActivity(
            base, 1, Intent(base, MainActivity::class.java), PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val prayed = PendingIntent.getBroadcast(
            base, 2, Intent(base, ReminderReceiver::class.java).setAction(PRAYED).putExtra(PRAYER, id.toString()),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val time = formatTime(context, end)
        val notification = NotificationCompat.Builder(context, CHANNEL)
            .setSmallIcon(R.drawable.ic_notify)
            .setColor(ContextCompat.getColor(base, R.color.green))
            .setContentTitle(if (nudge) context.getString(R.string.n_ends, name, time) else context.getString(R.string.n_begun, name))
            .setContentText(if (nudge) context.getString(R.string.n_still_time) else context.getString(R.string.now_until, time))
            .setContentIntent(open)
            .setAutoCancel(true)
            .setSilent(silent)
            .setCategory(NotificationCompat.CATEGORY_REMINDER)
            .setTimeoutAfter(Duration.between(base.store.now(), end).toMillis().coerceAtLeast(1))
            .addAction(0, context.getString(R.string.i_prayed_x, name), prayed)
            .build()
        try {
            NotificationManagerCompat.from(base).notify(NOTIFICATION, notification)
        } catch (e: SecurityException) {
            // The permission was taken away a moment ago. The settings screen shows how to turn it back on.
        }
    }
}

class ReminderReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) = Reminders.handle(context, intent)
}

/** Alarms are lost when the phone restarts, and wrong when its clock changes. */
class RescheduleReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) = Reminders.schedule(context)
}
