package com.example.notifications

import android.Manifest
import android.app.AlarmManager
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.media.AudioAttributes
import android.media.MediaPlayer
import android.media.RingtoneManager
import android.net.Uri
import android.os.Build
import android.os.PowerManager
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import android.provider.Settings
import android.util.Log
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.example.MainActivity
import com.example.R
import com.example.data.Alarm
import com.example.data.Birthday
import com.example.data.ChecklistItem
import com.example.data.DateHelpers
import com.example.data.Reminder
import com.example.data.TriggerMath
import java.util.Calendar

object NotificationConstants {
    const val CHANNEL_REMINDERS = "reminders_gentle"
    const val CHANNEL_ALARMS = "alarms_loud_v2"
    const val CHANNEL_BIRTHDAYS = "birthdays_gentle"

    const val ACTION_STOP_ALARM = "com.example.action.STOP_ALARM"
    const val ACTION_SNOOZE_ALARM = "com.example.action.SNOOZE_ALARM"

    const val EXTRA_TITLE = "extra_title"
    const val EXTRA_BODY = "extra_body"
    const val EXTRA_IS_ALARM = "extra_is_alarm"
    const val EXTRA_CHANNEL = "extra_channel"
    const val EXTRA_NOTIF_ID = "extra_notif_id"
    const val EXTRA_VIBRATE = "extra_vibrate"
}

object AlarmSoundPlayer {
    @Volatile
    private var mediaPlayer: MediaPlayer? = null
    @Volatile
    private var vibrator: Vibrator? = null

    fun start(context: Context, vibrate: Boolean) {
        stop()
        val appContext = context.applicationContext
        try {
            val uri = RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM)
                ?: RingtoneManager.getDefaultUri(RingtoneManager.TYPE_RINGTONE)
                ?: RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION)
            mediaPlayer = MediaPlayer().apply {
                setAudioAttributes(
                    AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_ALARM)
                        .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                        .build()
                )
                setDataSource(appContext, uri)
                isLooping = true
                prepare()
                start()
            }
        } catch (e: Exception) {
            Log.w("AlarmSoundPlayer", "Failed to start alarm MediaPlayer: ${e.message}")
        }

        if (vibrate) {
            try {
                val vib = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                    appContext.getSystemService(VibratorManager::class.java)?.defaultVibrator
                } else {
                    @Suppress("DEPRECATION")
                    appContext.getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
                }
                vibrator = vib
                val pattern = longArrayOf(0L, 600L, 400L, 600L)
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                    vib?.vibrate(VibrationEffect.createWaveform(pattern, 0))
                } else {
                    @Suppress("DEPRECATION")
                    vib?.vibrate(pattern, 0)
                }
            } catch (e: Exception) {
                Log.w("AlarmSoundPlayer", "Failed to vibrate: ${e.message}")
            }
        }
    }

    fun stop() {
        try {
            mediaPlayer?.let { mp ->
                if (mp.isPlaying) mp.stop()
                mp.release()
            }
        } catch (_: Exception) {
        } finally {
            mediaPlayer = null
        }
        try {
            vibrator?.cancel()
        } catch (_: Exception) {
        } finally {
            vibrator = null
        }
    }
}

class AlarmActionReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val notifId = intent.getIntExtra(NotificationConstants.EXTRA_NOTIF_ID, 7001)
        val title = intent.getStringExtra(NotificationConstants.EXTRA_TITLE) ?: "My Days Alarm"
        val body = intent.getStringExtra(NotificationConstants.EXTRA_BODY) ?: "Snoozed alarm"

        AlarmSoundPlayer.stop()
        context.getSystemService(NotificationManager::class.java)?.cancel(notifId)

        if (intent.action == NotificationConstants.ACTION_SNOOZE_ALARM) {
            AlarmScheduler(context).scheduleSnooze(title, body, notifId)
        }
    }
}

class ReminderReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        NotificationChannels.ensureCreated(context)
        val title = intent.getStringExtra(NotificationConstants.EXTRA_TITLE) ?: "My Days"
        val body = intent.getStringExtra(NotificationConstants.EXTRA_BODY) ?: "A gentle reminder for you."
        val isAlarm = intent.getBooleanExtra(NotificationConstants.EXTRA_IS_ALARM, false)
        val vibrate = intent.getBooleanExtra(NotificationConstants.EXTRA_VIBRATE, true)
        val channelId = intent.getStringExtra(NotificationConstants.EXTRA_CHANNEL)
            ?: if (isAlarm) NotificationConstants.CHANNEL_ALARMS else NotificationConstants.CHANNEL_REMINDERS
        val notifId = intent.getIntExtra(
            NotificationConstants.EXTRA_NOTIF_ID,
            (System.currentTimeMillis() and 0x7FFFFFFF).toInt()
        )

        if (isAlarm) {
            val pm = context.getSystemService(PowerManager::class.java)
            val wakeLock = pm?.newWakeLock(
                PowerManager.PARTIAL_WAKE_LOCK,
                "mydays:AlarmWakeLock"
            )
            wakeLock?.acquire(60_000L)
            try {
                AlarmSoundPlayer.start(context, vibrate)
                NotificationHelper.postAlarmNotification(context, notifId, title, body, vibrate)
                val fullScreen = Intent(context, AlarmRingingActivity::class.java).apply {
                    flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
                    putExtra(NotificationConstants.EXTRA_TITLE, title)
                    putExtra(NotificationConstants.EXTRA_BODY, body)
                    putExtra(NotificationConstants.EXTRA_NOTIF_ID, notifId)
                }
                context.startActivity(fullScreen)
            } catch (e: Exception) {
                Log.w("ReminderReceiver", "Could not directly start AlarmRingingActivity: ${e.message}")
            } finally {
                if (wakeLock?.isHeld == true) {
                    wakeLock.release()
                }
            }
        } else {
            NotificationHelper.postNotification(
                context = context,
                notificationId = notifId,
                title = title,
                body = body,
                channelId = channelId,
                vibrate = vibrate
            )
        }
    }
}

object NotificationChannels {
    fun ensureCreated(context: Context) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        val manager = context.getSystemService(NotificationManager::class.java) ?: return

        val reminderChannel = NotificationChannel(
            NotificationConstants.CHANNEL_REMINDERS,
            context.getString(R.string.notif_channel_reminders_name),
            NotificationManager.IMPORTANCE_HIGH
        ).apply {
            description = context.getString(R.string.notif_channel_reminders_desc)
            enableVibration(true)
            vibrationPattern = longArrayOf(0L, 160L, 100L, 160L)
        }

        val birthdayChannel = NotificationChannel(
            NotificationConstants.CHANNEL_BIRTHDAYS,
            "Birthday Wishes",
            NotificationManager.IMPORTANCE_HIGH
        ).apply {
            description = "Notifications 2 days before and on saved birthdays"
            enableVibration(true)
            vibrationPattern = longArrayOf(0L, 200L, 120L, 200L)
        }

        val alarmSound = RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM)
            ?: RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION)
        val alarmAttributes = AudioAttributes.Builder()
            .setUsage(AudioAttributes.USAGE_ALARM)
            .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
            .build()

        val alarmChannel = NotificationChannel(
            NotificationConstants.CHANNEL_ALARMS,
            context.getString(R.string.notif_channel_alarms_name),
            NotificationManager.IMPORTANCE_HIGH
        ).apply {
            description = context.getString(R.string.notif_channel_alarms_desc)
            setSound(alarmSound, alarmAttributes)
            enableVibration(true)
            setBypassDnd(true)
            lockscreenVisibility = NotificationCompat.VISIBILITY_PUBLIC
            vibrationPattern = longArrayOf(0L, 500L, 300L, 500L)
        }

        manager.createNotificationChannels(listOf(reminderChannel, birthdayChannel, alarmChannel))
    }
}

object NotificationHelper {
    fun hasNotificationPermission(context: Context): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
        } else {
            true
        }
    }

    fun canScheduleExactAlarms(context: Context): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            context.getSystemService(AlarmManager::class.java)?.canScheduleExactAlarms() ?: true
        } else {
            true
        }
    }

    fun openExactAlarmSettings(context: Context) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            val intent = Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM).apply {
                data = Uri.parse("package:${context.packageName}")
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            try {
                context.startActivity(intent)
            } catch (e: Exception) {
                Log.w("Notifications", "Unable to open exact alarm settings: ${e.message}")
            }
        }
    }

    fun postNotification(
        context: Context,
        notificationId: Int,
        title: String,
        body: String,
        channelId: String = NotificationConstants.CHANNEL_REMINDERS,
        vibrate: Boolean = true
    ) {
        if (!hasNotificationPermission(context)) return
        NotificationChannels.ensureCreated(context)

        val openIntent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val contentPending = PendingIntent.getActivity(
            context,
            notificationId,
            openIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val builder = NotificationCompat.Builder(context, channelId)
            .setSmallIcon(R.drawable.ic_stat_my_days)
            .setContentTitle(title)
            .setContentText(body)
            .setStyle(NotificationCompat.BigTextStyle().bigText(body))
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setCategory(NotificationCompat.CATEGORY_REMINDER)
            .setAutoCancel(true)
            .setContentIntent(contentPending)

        if (!vibrate) {
            builder.setVibrate(longArrayOf(0L))
        }

        try {
            NotificationManagerCompat.from(context).notify(notificationId, builder.build())
        } catch (e: SecurityException) {
            Log.w("Notifications", "Notification permission missing: ${e.message}")
        }
    }

    fun postAlarmNotification(
        context: Context,
        notificationId: Int,
        title: String,
        body: String,
        vibrate: Boolean = true
    ) {
        if (!hasNotificationPermission(context)) return
        NotificationChannels.ensureCreated(context)

        val fullScreenIntent = Intent(context, AlarmRingingActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
            putExtra(NotificationConstants.EXTRA_TITLE, title)
            putExtra(NotificationConstants.EXTRA_BODY, body)
            putExtra(NotificationConstants.EXTRA_NOTIF_ID, notificationId)
        }
        val fullScreenPending = PendingIntent.getActivity(
            context,
            notificationId,
            fullScreenIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val stopPending = PendingIntent.getBroadcast(
            context,
            notificationId + 1,
            Intent(context, AlarmActionReceiver::class.java).apply {
                action = NotificationConstants.ACTION_STOP_ALARM
                putExtra(NotificationConstants.EXTRA_NOTIF_ID, notificationId)
            },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val snoozePending = PendingIntent.getBroadcast(
            context,
            notificationId + 2,
            Intent(context, AlarmActionReceiver::class.java).apply {
                action = NotificationConstants.ACTION_SNOOZE_ALARM
                putExtra(NotificationConstants.EXTRA_NOTIF_ID, notificationId)
                putExtra(NotificationConstants.EXTRA_TITLE, title)
                putExtra(NotificationConstants.EXTRA_BODY, body)
            },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val builder = NotificationCompat.Builder(context, NotificationConstants.CHANNEL_ALARMS)
            .setSmallIcon(R.drawable.ic_stat_my_days)
            .setContentTitle(title)
            .setContentText(body)
            .setPriority(NotificationCompat.PRIORITY_MAX)
            .setCategory(NotificationCompat.CATEGORY_ALARM)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setOngoing(true)
            .setAutoCancel(false)
            .setFullScreenIntent(fullScreenPending, true)
            .setContentIntent(fullScreenPending)
            .addAction(R.drawable.ic_stat_my_days, "Snooze 5m", snoozePending)
            .addAction(R.drawable.ic_stat_my_days, "Stop", stopPending)

        if (!vibrate) {
            builder.setVibrate(longArrayOf(0L))
        }

        try {
            NotificationManagerCompat.from(context).notify(notificationId, builder.build())
        } catch (e: SecurityException) {
            Log.w("Notifications", "Notification permission missing: ${e.message}")
        }
    }

    fun sendGentleTest(context: Context) {
        postNotification(
            context = context,
            notificationId = 9001,
            title = "My Days · Gentle check-in",
            body = "Notifications and alarms are ready to reach you on time.",
            channelId = NotificationConstants.CHANNEL_REMINDERS,
            vibrate = true
        )
    }
}

class AlarmScheduler(context: Context) {
    private val appContext = context.applicationContext
    private val alarmManager = appContext.getSystemService(AlarmManager::class.java)

    fun syncReminder(reminder: Reminder) {
        val requestCode = requestCodeFor("rem_${reminder.id}")
        if (!reminder.notificationEnabled || reminder.completed) {
            cancel(requestCode)
            return
        }
        val triggerMillis = TriggerMath.taskAlarmMillis(reminder.date, reminder.time)
        if (triggerMillis <= System.currentTimeMillis()) {
            cancel(requestCode)
            return
        }
        val body = reminder.notes.ifBlank { "Scheduled for ${DateHelpers.formatTime12(reminder.time)}" }
        schedule(
            requestCode = requestCode,
            triggerAtMillis = triggerMillis,
            title = reminder.title,
            body = body,
            isAlarm = false,
            channelId = NotificationConstants.CHANNEL_REMINDERS,
            vibrate = true
        )
    }

    fun cancelReminder(reminderId: String) {
        cancel(requestCodeFor("rem_$reminderId"))
    }

    /**
     * Schedules both:
     * 1) A gentle notification 10 minutes BEFORE [ChecklistItem.reminderTime] (when notifyTenMinBefore = true)
     * 2) A real phone ALARM (or notification if alarmEnabled = false) AT exact [ChecklistItem.reminderTime]
     */
    fun syncChecklistItem(item: ChecklistItem) {
        val preNotifCode = requestCodeFor("chk_pre_${item.id}")
        val exactCode = requestCodeFor("chk_exact_${item.id}")
        val time = item.reminderTime?.takeIf { DateHelpers.isValidTime24(it) }

        if (item.completed || time == null) {
            cancel(preNotifCode)
            cancel(exactCode)
            return
        }

        val now = Calendar.getInstance()
        val exactMillis = TriggerMath.taskAlarmMillis(item.dueDate, time, now)
        val preMillis = exactMillis - TriggerMath.TEN_MINUTES_MILLIS
        val displayTime = DateHelpers.formatTime12(time)

        if (item.notifyTenMinBefore && preMillis > now.timeInMillis) {
            schedule(
                requestCode = preNotifCode,
                triggerAtMillis = preMillis,
                title = "In 10 minutes · ${item.title}",
                body = "Task scheduled for $displayTime",
                isAlarm = false,
                channelId = NotificationConstants.CHANNEL_REMINDERS,
                vibrate = true
            )
        } else {
            cancel(preNotifCode)
        }

        if (exactMillis > now.timeInMillis) {
            schedule(
                requestCode = exactCode,
                triggerAtMillis = exactMillis,
                title = item.title,
                body = if (item.alarmEnabled) "Checklist alarm · $displayTime" else "Time for your task · $displayTime",
                isAlarm = item.alarmEnabled,
                channelId = if (item.alarmEnabled) NotificationConstants.CHANNEL_ALARMS else NotificationConstants.CHANNEL_REMINDERS,
                vibrate = true
            )
        } else {
            cancel(exactCode)
        }
    }

    fun cancelChecklistItem(itemId: String) {
        cancel(requestCodeFor("chk_pre_$itemId"))
        cancel(requestCodeFor("chk_exact_$itemId"))
    }

    fun syncAlarm(alarm: Alarm) {
        val requestCode = requestCodeFor("alm_${alarm.id}")
        if (!alarm.active) {
            cancel(requestCode)
            return
        }
        val triggerMillis = DateHelpers.nextAlarmTriggerMillis(
            alarm.hour.toInt(),
            alarm.minute.toInt(),
            alarm.repeatDays
        )
        val title = alarm.label.ifBlank { "My Days Alarm" }
        val timeText = DateHelpers.formatTime12(alarm.hour.toInt(), alarm.minute.toInt())
        val chimeNote = if (alarm.gentleChime) "Gentle chime · $timeText" else timeText
        schedule(
            requestCode = requestCode,
            triggerAtMillis = triggerMillis,
            title = title,
            body = chimeNote,
            isAlarm = true,
            channelId = NotificationConstants.CHANNEL_ALARMS,
            vibrate = alarm.vibrate
        )
    }

    fun cancelAlarm(alarmId: String) {
        cancel(requestCodeFor("alm_$alarmId"))
    }

    /** Schedules birthday alerts 2 days before and on the birthday at [Birthday.notifyHour]:[Birthday.notifyMinute]. */
    fun syncBirthday(birthday: Birthday) {
        val twoDayCode = requestCodeFor("bday_2d_${birthday.id}")
        val dayCode = requestCodeFor("bday_day_${birthday.id}")
        val month = birthday.birthMonth.toInt()
        val day = birthday.birthDay.toInt()
        val hour = birthday.notifyHour.toInt()
        val minute = birthday.notifyMinute.toInt()
        val now = Calendar.getInstance()
        val dateText = DateHelpers.displayMonthDay(month, day)
        val age = TriggerMath.turningAge(month, day, birthday.birthYear?.toInt(), now)
        val ageSuffix = age?.let { " (turning $it)" }.orEmpty()

        if (birthday.notifyTwoDaysBefore) {
            val trigger2d = TriggerMath.birthdayTwoDaysBeforeMillis(month, day, hour, minute, now)
            schedule(
                requestCode = twoDayCode,
                triggerAtMillis = trigger2d,
                title = "Birthday in 2 days · ${birthday.personName}",
                body = "${birthday.personName}'s birthday is on $dateText$ageSuffix.",
                isAlarm = false,
                channelId = NotificationConstants.CHANNEL_BIRTHDAYS,
                vibrate = true
            )
        } else {
            cancel(twoDayCode)
        }

        if (birthday.notifyOnDay) {
            val triggerDay = TriggerMath.birthdayOnDayMillis(month, day, hour, minute, now)
            schedule(
                requestCode = dayCode,
                triggerAtMillis = triggerDay,
                title = "Happy Birthday, ${birthday.personName}!",
                body = "Wish ${birthday.personName} a wonderful day$ageSuffix.",
                isAlarm = false,
                channelId = NotificationConstants.CHANNEL_BIRTHDAYS,
                vibrate = true
            )
        } else {
            cancel(dayCode)
        }
    }

    fun cancelBirthday(birthdayId: String) {
        cancel(requestCodeFor("bday_2d_$birthdayId"))
        cancel(requestCodeFor("bday_day_$birthdayId"))
    }

    fun scheduleSnooze(title: String, body: String, baseNotifId: Int) {
        val triggerMillis = System.currentTimeMillis() + 5L * 60L * 1000L
        schedule(
            requestCode = baseNotifId,
            triggerAtMillis = triggerMillis,
            title = title,
            body = "$body (snoozed)",
            isAlarm = true,
            channelId = NotificationConstants.CHANNEL_ALARMS,
            vibrate = true
        )
    }

    private fun schedule(
        requestCode: Int,
        triggerAtMillis: Long,
        title: String,
        body: String,
        isAlarm: Boolean,
        channelId: String,
        vibrate: Boolean
    ) {
        val manager = alarmManager ?: return
        val pending = buildPendingIntent(requestCode, title, body, isAlarm, channelId, vibrate)
        try {
            if (isAlarm && NotificationHelper.canScheduleExactAlarms(appContext)) {
                val showIntent = PendingIntent.getActivity(
                    appContext,
                    requestCode,
                    Intent(appContext, MainActivity::class.java),
                    PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
                )
                val info = AlarmManager.AlarmClockInfo(triggerAtMillis, showIntent)
                manager.setAlarmClock(info, pending)
            } else if (NotificationHelper.canScheduleExactAlarms(appContext)) {
                manager.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAtMillis, pending)
            } else {
                manager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAtMillis, pending)
            }
        } catch (e: SecurityException) {
            Log.w("AlarmScheduler", "Falling back to inexact alarm: ${e.message}")
            manager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAtMillis, pending)
        }
    }

    private fun cancel(requestCode: Int) {
        val manager = alarmManager ?: return
        val intent = Intent(appContext, ReminderReceiver::class.java)
        val pending = PendingIntent.getBroadcast(
            appContext,
            requestCode,
            intent,
            PendingIntent.FLAG_NO_CREATE or PendingIntent.FLAG_IMMUTABLE
        )
        if (pending != null) {
            manager.cancel(pending)
            pending.cancel()
        }
    }

    private fun buildPendingIntent(
        requestCode: Int,
        title: String,
        body: String,
        isAlarm: Boolean,
        channelId: String,
        vibrate: Boolean
    ): PendingIntent {
        val intent = Intent(appContext, ReminderReceiver::class.java).apply {
            putExtra(NotificationConstants.EXTRA_TITLE, title)
            putExtra(NotificationConstants.EXTRA_BODY, body)
            putExtra(NotificationConstants.EXTRA_IS_ALARM, isAlarm)
            putExtra(NotificationConstants.EXTRA_CHANNEL, channelId)
            putExtra(NotificationConstants.EXTRA_VIBRATE, vibrate)
            putExtra(NotificationConstants.EXTRA_NOTIF_ID, requestCode)
        }
        return PendingIntent.getBroadcast(
            appContext,
            requestCode,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }

    private fun requestCodeFor(key: String): Int = key.hashCode() and 0x7FFFFFFF
}
