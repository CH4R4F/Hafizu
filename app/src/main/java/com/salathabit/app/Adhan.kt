package com.salathabit.app

import android.app.AlarmManager
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.media.MediaPlayer
import android.os.Build
import android.os.IBinder
import android.os.PowerManager
import android.util.Log
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import com.salathabit.core.PrayerId
import java.time.Duration
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

/** What happens when a prayer begins. */
enum class Alert { ADHAN, NOTIFICATION, OFF }

class PlayingAdhan(val id: PrayerId, val test: Boolean, private val player: MediaPlayer) {
    /** How much of the adhan has been heard, from 0 to 1. */
    fun progress(): Float = try {
        player.currentPosition.toFloat() / player.duration.coerceAtLeast(1)
    } catch (e: IllegalStateException) {
        1f
    }
}

/** Plays the adhan at prayer time, with the app closed, until it ends or is stopped. */
class AdhanService : Service() {
    private var player: MediaPlayer? = null
    private var focus: AudioFocusRequest? = null

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val id = intent?.getStringExtra(PRAYER)?.let(PrayerId::parse) ?: return START_NOT_STICKY.also { stopSelf() }
        val test = intent.getBooleanExtra(TEST, false)
        if (intent.action == STOP) return START_NOT_STICKY.also { finish(id, test) }
        // Android gives a service a few seconds to show its notification, so that comes first.
        val type = if (Build.VERSION.SDK_INT >= 29) ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK else 0
        ServiceCompat.startForeground(this, NOTIFICATION, notification(id, test), type)
        if (!play(id, test)) finish(id, test)
        return START_NOT_STICKY
    }

    private fun play(id: PrayerId, test: Boolean): Boolean {
        release()
        val audio = getSystemService(AudioManager::class.java)
        val request = AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN_TRANSIENT).setAudioAttributes(SOUND)
            .setOnAudioFocusChangeListener { if (it < 0) finish(id, test) } // A phone call, for example.
            .build()
        if (audio.requestAudioFocus(request) != AudioManager.AUDIOFOCUS_REQUEST_GRANTED) return false
        focus = request
        val made = Recording.of(id.prayer).open(this) ?: return false
        player = made
        made.setWakeMode(this, PowerManager.PARTIAL_WAKE_LOCK)
        made.setOnCompletionListener { finish(id, test) }
        made.start()
        flow.value = PlayingAdhan(id, test, made)
        return true
    }

    private fun finish(id: PrayerId, test: Boolean) {
        release()
        ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE)
        // Leave the usual notification behind, so "I prayed" stays one tap away.
        if (!test) Reminders.showQuietly(this, id)
        stopSelf()
    }

    private fun release() {
        flow.value = null
        player?.release()
        player = null
        focus?.let { getSystemService(AudioManager::class.java).abandonAudioFocusRequest(it) }
        focus = null
    }

    override fun onDestroy() {
        release()
        super.onDestroy()
    }

    private fun notification(id: PrayerId, test: Boolean): Notification {
        val c = inChosenLanguage()
        getSystemService(NotificationManager::class.java).createNotificationChannel(
            NotificationChannel(CHANNEL, c.getString(R.string.al_adhan), NotificationManager.IMPORTANCE_HIGH).apply {
                setSound(null, null) // The adhan itself is the sound.
                lockscreenVisibility = Notification.VISIBILITY_PUBLIC
            },
        )
        val flags = PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        val screen = PendingIntent.getActivity(this, 3, Intent(this, AdhanActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK), flags)
        val stop = PendingIntent.getService(this, 4, intent(this, id, test).setAction(STOP), flags)
        val name = c.getString(id.prayer.title)
        val builder = NotificationCompat.Builder(c, CHANNEL)
            .setSmallIcon(R.drawable.ic_notify)
            .setColor(ContextCompat.getColor(this, R.color.green))
            .setContentTitle(c.getString(R.string.n_begun, name))
            .setCategory(NotificationCompat.CATEGORY_ALARM)
            .setPriority(NotificationCompat.PRIORITY_MAX)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setForegroundServiceBehavior(NotificationCompat.FOREGROUND_SERVICE_IMMEDIATE)
            .setContentIntent(screen)
            .setFullScreenIntent(screen, true)
            .setDeleteIntent(stop)
            .setOngoing(true)
            .addAction(0, c.getString(R.string.stop_adhan), stop)
        store.tracker()?.let { builder.setContentText(c.getString(R.string.now_until, formatTime(c, it.clock.window(id).end))) }
        return builder.build()
    }

    companion object {
        private const val CHANNEL = "adhan"
        private const val NOTIFICATION = 2
        private const val PRAYER = "prayer"
        private const val TEST = "test"
        private const val STOP = "com.salathabit.app.STOP"
        const val TRY = "com.salathabit.app.TRY"
        val SOUND = AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_ALARM).setContentType(AudioAttributes.CONTENT_TYPE_SPEECH).build()
        private val flow = MutableStateFlow<PlayingAdhan?>(null)
        val playing: StateFlow<PlayingAdhan?> = flow

        private fun intent(c: Context, id: PrayerId, test: Boolean) =
            Intent(c, AdhanService::class.java).putExtra(PRAYER, id.toString()).putExtra(TEST, test)

        /** On silent, on Do Not Disturb or in a call. */
        fun phoneIsQuiet(c: Context): Boolean {
            val audio = c.getSystemService(AudioManager::class.java)
            return audio.ringerMode != AudioManager.RINGER_MODE_NORMAL || audio.mode != AudioManager.MODE_NORMAL ||
                c.getSystemService(NotificationManager::class.java).currentInterruptionFilter > NotificationManager.INTERRUPTION_FILTER_ALL
        }

        /** False when the adhan should not or cannot sound now, so the caller can send a plain notification instead. */
        fun start(c: Context, id: PrayerId, test: Boolean = false): Boolean {
            if (phoneIsQuiet(c) || !Reminders.canNotify(c)) return false
            return try {
                ContextCompat.startForegroundService(c, intent(c, id, test))
                true
            } catch (e: IllegalStateException) {
                Log.w("Hafizu", "Android did not allow the adhan to start", e)
                false
            }
        }

        fun stop(c: Context) {
            val now = flow.value ?: return
            c.startService(intent(c, now.id, now.test).setAction(STOP))
        }

        /** Ends it without leaving a notification, because the prayer has been recorded. */
        fun dismiss(c: Context) {
            if (flow.value != null) c.stopService(Intent(c, AdhanService::class.java))
        }

        /** Runs the real thing in ten seconds: the same alarm, screen and sound as at prayer time. */
        fun tryOut(c: Context) {
            val alarms = c.getSystemService(AlarmManager::class.java)
            val pending = PendingIntent.getBroadcast(
                c, 5, Intent(c, ReminderReceiver::class.java).setAction(TRY), PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
            )
            val at = System.currentTimeMillis() + Duration.ofSeconds(10).toMillis()
            if (Build.VERSION.SDK_INT < 31 || alarms.canScheduleExactAlarms()) alarms.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, pending)
            else alarms.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, pending)
        }
    }
}
