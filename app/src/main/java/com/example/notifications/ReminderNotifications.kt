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
import com.example.data.MyDaysRepository
import com.example.data.Reminder
import com.example.data.TriggerMath
import com.google.firebase.Firebase
import com.google.firebase.auth.auth
import com.google.firebase.firestore.FirebaseFirestore
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import android.widget.Toast
import java.util.Calendar

object NotificationConstants {
    const val CHANNEL_REMINDERS = "reminders_gentle"
    const val CHANNEL_ALARMS = "alarms_loud_v2"
    const val CHANNEL_BIRTHDAYS = "birthdays_gentle"

    const val ACTION_STOP_ALARM = "com.example.action.STOP_ALARM"
    const val ACTION_SNOOZE_ALARM = "com.example.action.SNOOZE_ALARM"
    const val ACTION_COMPLETE_TASK = "com.example.action.COMPLETE_TASK"

    const val TASK_TYPE_CHECKLIST = "checklist"
    const val TASK_TYPE_REMINDER = "reminder"

    const val EXTRA_TITLE = "extra_title"
    const val EXTRA_BODY = "extra_body"
    const val EXTRA_IS_ALARM = "extra_is_alarm"
    const val EXTRA_CHANNEL = "extra_channel"
    const val EXTRA_NOTIF_ID = "extra_notif_id"
    const val EXTRA_VIBRATE = "extra_vibrate"
    const val EXTRA_TASK_TYPE = "extra_task_type"
    const val EXTRA_ITEM_ID = "extra_item_id"
    const val EXTRA_USER_ID = "extra_user_id"
    const val EXTRA_IS_DAILY = "extra_is_daily"
}

object TaskCompletionHelper {
    private val backgroundScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    suspend fun markCompleted(
        context: Context,
        userId: String?,
        taskType: String?,
        itemId: String?,
        isDaily: Boolean = false
    ): Boolean {
        if (taskType.isNullOrBlank() || itemId.isNullOrBlank()) return false
        val appContext = context.applicationContext
        val currentUid = Firebase.auth.currentUser?.uid ?: return false
        if (!userId.isNullOrBlank() && userId != currentUid) {
            Log.w("TaskCompletion", "Refusing completion for mismatched user")
            return false
        }
        return try {
            val databaseId = appContext.getString(R.string.firestore_database_id)
            val db = FirebaseFirestore.getInstance(databaseId)
            val repo = MyDaysRepository(db)
            val scheduler = AlarmScheduler(appContext)
            val result = when (taskType) {
                NotificationConstants.TASK_TYPE_CHECKLIST -> {
                    scheduler.cancelChecklistItem(itemId)
                    if (isDaily) {
                        val todayIso = DateHelpers.todayIso()
                        val updateResult = repo.markDailyTaskCompletedDate(currentUid, itemId, todayIso)
                        if (updateResult.isSuccess) {
                            // Re-read to immediately schedule tomorrow's occurrence in the background.
                            runCatching {
                                val doc = db.collection("users").document(currentUid)
                                    .collection("checklist").document(itemId).get().await()
                                doc.toObject(ChecklistItem::class.java)?.let { updated ->
                                    scheduler.syncChecklistItem(updated)
                                }
                            }
                        }
                        updateResult
                    } else {
                        repo.toggleChecklistCompleted(currentUid, itemId, true)
                    }
                }
                NotificationConstants.TASK_TYPE_REMINDER -> {
                    scheduler.cancelReminder(itemId)
                    repo.toggleReminderCompleted(currentUid, itemId, true)
                }
                else -> return false
            }
            val success = result.isSuccess
            withContext(Dispatchers.Main) {
                val msg = when {
                    success && isDaily -> "Done for today · resets tomorrow"
                    success -> "Marked complete in My Days"
                    else -> "Couldn't update task — open app to complete"
                }
                Toast.makeText(appContext, msg, Toast.LENGTH_SHORT).show()
            }
            success
        } catch (e: Exception) {
            Log.w("TaskCompletion", "Failed to complete task from alarm: ${e.message}", e)
            withContext(Dispatchers.Main) {
                Toast.makeText(
                    appContext,
                    "Couldn't update task — open app to complete",
                    Toast.LENGTH_SHORT
                ).show()
            }
            false
        }
    }

    fun markCompletedAsync(
        context: Context,
        userId: String?,
        taskType: String?,
        itemId: String?,
        isDaily: Boolean = false
    ) {
        val appContext = context.applicationContext
        backgroundScope.launch {
            markCompleted(appContext, userId, taskType, itemId, isDaily)
        }
    }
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
        val taskType = intent.getStringExtra(NotificationConstants.EXTRA_TASK_TYPE)
        val itemId = intent.getStringExtra(NotificationConstants.EXTRA_ITEM_ID)
        val userId = intent.getStringExtra(NotificationConstants.EXTRA_USER_ID)
        val isDaily = intent.getBooleanExtra(NotificationConstants.EXTRA_IS_DAILY, false)

        AlarmSoundPlayer.stop()
        context.getSystemService(NotificationManager::class.java)?.cancel(notifId)

        when (intent.action) {
            NotificationConstants.ACTION_SNOOZE_ALARM -> {
                // Keep task incomplete and carry its ID forward so the snoozed alarm also offers Mark Done.
                AlarmScheduler(context).scheduleSnooze(
                    title = title,
                    body = body,
                    baseNotifId = notifId,
                    taskType = taskType,
                    itemId = itemId,
                    userId = userId,
                    isDaily = isDaily
                )
            }
            NotificationConstants.ACTION_COMPLETE_TASK -> {
                val pendingResult = goAsync()
                CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
                    try {
                        TaskCompletionHelper.markCompleted(
                            context = context.applicationContext,
                            userId = userId,
                            taskType = taskType,
                            itemId = itemId,
                            isDaily = isDaily
                        )
                    } finally {
                        pendingResult.finish()
                    }
                }
            }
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
        val taskType = intent.getStringExtra(NotificationConstants.EXTRA_TASK_TYPE)
        val itemId = intent.getStringExtra(NotificationConstants.EXTRA_ITEM_ID)
        val userId = intent.getStringExtra(NotificationConstants.EXTRA_USER_ID)
        val isDaily = intent.getBooleanExtra(NotificationConstants.EXTRA_IS_DAILY, false)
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
                NotificationHelper.postAlarmNotification(
                    context = context,
                    notificationId = notifId,
                    title = title,
                    body = body,
                    vibrate = vibrate,
                    taskType = taskType,
                    itemId = itemId,
                    userId = userId,
                    isDaily = isDaily
                )
                val fullScreen = Intent(context, AlarmRingingActivity::class.java).apply {
                    flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
                    putExtra(NotificationConstants.EXTRA_TITLE, title)
                    putExtra(NotificationConstants.EXTRA_BODY, body)
                    putExtra(NotificationConstants.EXTRA_NOTIF_ID, notifId)
                    putExtra(NotificationConstants.EXTRA_TASK_TYPE, taskType)
                    putExtra(NotificationConstants.EXTRA_ITEM_ID, itemId)
                    putExtra(NotificationConstants.EXTRA_USER_ID, userId)
                    putExtra(NotificationConstants.EXTRA_IS_DAILY, isDaily)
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
                vibrate = vibrate,
                taskType = taskType,
                itemId = itemId,
                userId = userId,
                isDaily = isDaily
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
        vibrate: Boolean = true,
        taskType: String? = null,
        itemId: String? = null,
        userId: String? = null,
        isDaily: Boolean = false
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

        if (!taskType.isNullOrBlank() && !itemId.isNullOrBlank()) {
            val donePending = PendingIntent.getBroadcast(
                context,
                notificationId + 3,
                Intent(context, AlarmActionReceiver::class.java).apply {
                    action = NotificationConstants.ACTION_COMPLETE_TASK
                    putExtra(NotificationConstants.EXTRA_NOTIF_ID, notificationId)
                    putExtra(NotificationConstants.EXTRA_TASK_TYPE, taskType)
                    putExtra(NotificationConstants.EXTRA_ITEM_ID, itemId)
                    putExtra(NotificationConstants.EXTRA_USER_ID, userId)
                    putExtra(NotificationConstants.EXTRA_IS_DAILY, isDaily)
                },
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            builder.addAction(
                R.drawable.ic_stat_my_days,
                if (isDaily) "Done Today" else "Mark Done",
                donePending
            )
        }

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
        vibrate: Boolean = true,
        taskType: String? = null,
        itemId: String? = null,
        userId: String? = null,
        isDaily: Boolean = false
    ) {
        if (!hasNotificationPermission(context)) return
        NotificationChannels.ensureCreated(context)

        val hasTask = !taskType.isNullOrBlank() && !itemId.isNullOrBlank()

        val fullScreenIntent = Intent(context, AlarmRingingActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
            putExtra(NotificationConstants.EXTRA_TITLE, title)
            putExtra(NotificationConstants.EXTRA_BODY, body)
            putExtra(NotificationConstants.EXTRA_NOTIF_ID, notificationId)
            putExtra(NotificationConstants.EXTRA_TASK_TYPE, taskType)
            putExtra(NotificationConstants.EXTRA_ITEM_ID, itemId)
            putExtra(NotificationConstants.EXTRA_USER_ID, userId)
            putExtra(NotificationConstants.EXTRA_IS_DAILY, isDaily)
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
                putExtra(NotificationConstants.EXTRA_TASK_TYPE, taskType)
                putExtra(NotificationConstants.EXTRA_ITEM_ID, itemId)
                putExtra(NotificationConstants.EXTRA_USER_ID, userId)
                putExtra(NotificationConstants.EXTRA_IS_DAILY, isDaily)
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

        if (hasTask) {
            val donePending = PendingIntent.getBroadcast(
                context,
                notificationId + 3,
                Intent(context, AlarmActionReceiver::class.java).apply {
                    action = NotificationConstants.ACTION_COMPLETE_TASK
                    putExtra(NotificationConstants.EXTRA_NOTIF_ID, notificationId)
                    putExtra(NotificationConstants.EXTRA_TASK_TYPE, taskType)
                    putExtra(NotificationConstants.EXTRA_ITEM_ID, itemId)
                    putExtra(NotificationConstants.EXTRA_USER_ID, userId)
                    putExtra(NotificationConstants.EXTRA_IS_DAILY, isDaily)
                },
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            builder.addAction(
                R.drawable.ic_stat_my_days,
                if (isDaily) "Done Today" else "Mark Done",
                donePending
            )
        }

        builder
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
        val preCode = requestCodeFor("rem_pre_${reminder.id}")
        val requestCode = requestCodeFor("rem_${reminder.id}")
        if (!reminder.notificationEnabled || reminder.completed) {
            cancel(preCode)
            cancel(requestCode)
            return
        }
        val nowMillis = System.currentTimeMillis()
        val triggerMillis = TriggerMath.taskAlarmMillis(reminder.date, reminder.time)
        val leadMin = reminder.notifyMinutesBefore.toInt().coerceIn(0, 1440)
        val displayTime = DateHelpers.formatTime12(reminder.time)
        val body = reminder.notes.ifBlank { "Scheduled for $displayTime" }

        if (leadMin > 0) {
            val preMillis = TriggerMath.advanceNotificationMillis(triggerMillis, leadMin)
            if (preMillis > nowMillis) {
                schedule(
                    requestCode = preCode,
                    triggerAtMillis = preMillis,
                    title = "In ${DateHelpers.formatLeadTime(leadMin, compact = true).removePrefix("-")} · ${reminder.title}",
                    body = body,
                    isAlarm = false,
                    channelId = NotificationConstants.CHANNEL_REMINDERS,
                    vibrate = true,
                    taskType = NotificationConstants.TASK_TYPE_REMINDER,
                    itemId = reminder.id,
                    userId = reminder.userId
                )
            } else {
                cancel(preCode)
            }
        } else {
            cancel(preCode)
        }

        if (triggerMillis <= nowMillis) {
            cancel(requestCode)
            return
        }
        schedule(
            requestCode = requestCode,
            triggerAtMillis = triggerMillis,
            title = reminder.title,
            body = body,
            isAlarm = false,
            channelId = NotificationConstants.CHANNEL_REMINDERS,
            vibrate = true,
            taskType = NotificationConstants.TASK_TYPE_REMINDER,
            itemId = reminder.id,
            userId = reminder.userId
        )
    }

    fun cancelReminder(reminderId: String) {
        cancel(requestCodeFor("rem_pre_$reminderId"))
        cancel(requestCodeFor("rem_$reminderId"))
    }

    /**
     * Schedules both:
     * 1) A gentle advance notification [ChecklistItem.notifyMinutesBefore] minutes BEFORE [ChecklistItem.reminderTime]
     * 2) A real phone ALARM (or notification if alarmEnabled = false) AT exact [ChecklistItem.reminderTime]
     * For daily tasks, pausing today or completing today skips today and automatically schedules tomorrow.
     */
    fun syncChecklistItem(item: ChecklistItem) {
        val preNotifCode = requestCodeFor("chk_pre_${item.id}")
        val exactCode = requestCodeFor("chk_exact_${item.id}")
        val time = item.reminderTime?.takeIf { DateHelpers.isValidTime24(it) }

        if ((!item.dailyTask && item.completed) || time == null) {
            cancel(preNotifCode)
            cancel(exactCode)
            return
        }

        val now = Calendar.getInstance()
        val todayIso = DateHelpers.formatIso(now)
        val exactMillis = if (item.dailyTask) {
            val skipToday = item.pausedForDate(todayIso) || item.effectiveCompleted(todayIso)
            TriggerMath.nextDailyOccurrenceMillis(time, now, skipToday)
        } else {
            TriggerMath.taskAlarmMillis(item.dueDate, time, now)
        }
        val leadMin = item.notifyMinutesBefore.toInt().coerceIn(0, 1440)
        val preMillis = TriggerMath.advanceNotificationMillis(exactMillis, leadMin)
        val displayTime = DateHelpers.formatTime12(time)

        if (item.notifyTenMinBefore && leadMin > 0 && preMillis > now.timeInMillis) {
            val leadLabel = DateHelpers.formatLeadTime(leadMin, compact = true).removePrefix("-")
            schedule(
                requestCode = preNotifCode,
                triggerAtMillis = preMillis,
                title = "In $leadLabel · ${item.title}",
                body = if (item.dailyTask) "Daily task scheduled for $displayTime" else "Task scheduled for $displayTime",
                isAlarm = false,
                channelId = NotificationConstants.CHANNEL_REMINDERS,
                vibrate = true,
                taskType = NotificationConstants.TASK_TYPE_CHECKLIST,
                itemId = item.id,
                userId = item.userId,
                isDaily = item.dailyTask
            )
        } else {
            cancel(preNotifCode)
        }

        if (exactMillis > now.timeInMillis) {
            val body = when {
                item.dailyTask && item.alarmEnabled -> "Daily alarm · $displayTime"
                item.dailyTask -> "Daily task · $displayTime"
                item.alarmEnabled -> "Checklist alarm · $displayTime"
                else -> "Time for your task · $displayTime"
            }
            schedule(
                requestCode = exactCode,
                triggerAtMillis = exactMillis,
                title = item.title,
                body = body,
                isAlarm = item.alarmEnabled,
                channelId = if (item.alarmEnabled) NotificationConstants.CHANNEL_ALARMS else NotificationConstants.CHANNEL_REMINDERS,
                vibrate = true,
                taskType = NotificationConstants.TASK_TYPE_CHECKLIST,
                itemId = item.id,
                userId = item.userId,
                isDaily = item.dailyTask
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
        val preCode = requestCodeFor("alm_pre_${alarm.id}")
        val requestCode = requestCodeFor("alm_${alarm.id}")
        if (!alarm.active) {
            cancel(preCode)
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
        val leadMin = alarm.notifyMinutesBefore.toInt().coerceIn(0, 1440)
        if (leadMin > 0) {
            val preMillis = TriggerMath.advanceNotificationMillis(triggerMillis, leadMin)
            if (preMillis > System.currentTimeMillis()) {
                val leadLabel = DateHelpers.formatLeadTime(leadMin, compact = true).removePrefix("-")
                schedule(
                    requestCode = preCode,
                    triggerAtMillis = preMillis,
                    title = "In $leadLabel · $title",
                    body = "Alarm scheduled for $timeText",
                    isAlarm = false,
                    channelId = NotificationConstants.CHANNEL_REMINDERS,
                    vibrate = alarm.vibrate
                )
            } else {
                cancel(preCode)
            }
        } else {
            cancel(preCode)
        }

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
        cancel(requestCodeFor("alm_pre_$alarmId"))
        cancel(requestCodeFor("alm_$alarmId"))
    }

    /** Schedules birthday alerts [Birthday.notifyDaysBefore] days before and on the birthday at [Birthday.notifyHour]:[Birthday.notifyMinute]. */
    fun syncBirthday(birthday: Birthday) {
        val twoDayCode = requestCodeFor("bday_2d_${birthday.id}")
        val dayCode = requestCodeFor("bday_day_${birthday.id}")
        val month = birthday.birthMonth.toInt()
        val day = birthday.birthDay.toInt()
        val hour = birthday.notifyHour.toInt()
        val minute = birthday.notifyMinute.toInt()
        val daysBefore = birthday.notifyDaysBefore.toInt().coerceIn(0, 30)
        val now = Calendar.getInstance()
        val dateText = DateHelpers.displayMonthDay(month, day)
        val age = TriggerMath.turningAge(month, day, birthday.birthYear?.toInt(), now)
        val ageSuffix = age?.let { " (turning $it)" }.orEmpty()

        if (birthday.notifyTwoDaysBefore && daysBefore > 0) {
            val triggerAdvance = TriggerMath.birthdayDaysBeforeMillis(month, day, daysBefore, hour, minute, now)
            val daysLabel = if (daysBefore == 1) "1 day" else "$daysBefore days"
            schedule(
                requestCode = twoDayCode,
                triggerAtMillis = triggerAdvance,
                title = "Birthday in $daysLabel · ${birthday.personName}",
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

    fun scheduleSnooze(
        title: String,
        body: String,
        baseNotifId: Int,
        taskType: String? = null,
        itemId: String? = null,
        userId: String? = null,
        isDaily: Boolean = false
    ) {
        val triggerMillis = System.currentTimeMillis() + 5L * 60L * 1000L
        val cleanBody = if (body.endsWith("(snoozed)")) body else "$body (snoozed)"
        schedule(
            requestCode = baseNotifId,
            triggerAtMillis = triggerMillis,
            title = title,
            body = cleanBody,
            isAlarm = true,
            channelId = NotificationConstants.CHANNEL_ALARMS,
            vibrate = true,
            taskType = taskType,
            itemId = itemId,
            userId = userId,
            isDaily = isDaily
        )
    }

    private fun schedule(
        requestCode: Int,
        triggerAtMillis: Long,
        title: String,
        body: String,
        isAlarm: Boolean,
        channelId: String,
        vibrate: Boolean,
        taskType: String? = null,
        itemId: String? = null,
        userId: String? = null,
        isDaily: Boolean = false
    ) {
        val manager = alarmManager ?: return
        val pending = buildPendingIntent(
            requestCode = requestCode,
            title = title,
            body = body,
            isAlarm = isAlarm,
            channelId = channelId,
            vibrate = vibrate,
            taskType = taskType,
            itemId = itemId,
            userId = userId,
            isDaily = isDaily
        )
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
        vibrate: Boolean,
        taskType: String? = null,
        itemId: String? = null,
        userId: String? = null,
        isDaily: Boolean = false
    ): PendingIntent {
        val intent = Intent(appContext, ReminderReceiver::class.java).apply {
            putExtra(NotificationConstants.EXTRA_TITLE, title)
            putExtra(NotificationConstants.EXTRA_BODY, body)
            putExtra(NotificationConstants.EXTRA_IS_ALARM, isAlarm)
            putExtra(NotificationConstants.EXTRA_CHANNEL, channelId)
            putExtra(NotificationConstants.EXTRA_VIBRATE, vibrate)
            putExtra(NotificationConstants.EXTRA_NOTIF_ID, requestCode)
            putExtra(NotificationConstants.EXTRA_TASK_TYPE, taskType)
            putExtra(NotificationConstants.EXTRA_ITEM_ID, itemId)
            putExtra(NotificationConstants.EXTRA_USER_ID, userId)
            putExtra(NotificationConstants.EXTRA_IS_DAILY, isDaily)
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
