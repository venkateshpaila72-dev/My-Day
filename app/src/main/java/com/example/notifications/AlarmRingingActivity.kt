package com.example.notifications

import android.app.NotificationManager
import android.os.Build
import android.os.Bundle
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Alarm
import androidx.compose.material.icons.rounded.AlarmOff
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Snooze
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.example.data.DateHelpers
import com.example.ui.theme.MyApplicationTheme
import java.util.Calendar

class AlarmRingingActivity : ComponentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1) {
            setShowWhenLocked(true)
            setTurnScreenOn(true)
        } else {
            @Suppress("DEPRECATION")
            window.addFlags(
                WindowManager.LayoutParams.FLAG_SHOW_WHEN_LOCKED or
                    WindowManager.LayoutParams.FLAG_TURN_SCREEN_ON or
                    WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON
            )
        }

        val title = intent.getStringExtra(NotificationConstants.EXTRA_TITLE) ?: "My Days Alarm"
        val body = intent.getStringExtra(NotificationConstants.EXTRA_BODY) ?: "Time for your scheduled task."
        val notifId = intent.getIntExtra(NotificationConstants.EXTRA_NOTIF_ID, 7001)
        val taskType = intent.getStringExtra(NotificationConstants.EXTRA_TASK_TYPE)
        val itemId = intent.getStringExtra(NotificationConstants.EXTRA_ITEM_ID)
        val userId = intent.getStringExtra(NotificationConstants.EXTRA_USER_ID)
        val isDaily = intent.getBooleanExtra(NotificationConstants.EXTRA_IS_DAILY, false)
        val hasLinkedTask = !taskType.isNullOrBlank() && !itemId.isNullOrBlank()
        val now = Calendar.getInstance()
        val timeDisplay = DateHelpers.formatTime12(now.get(Calendar.HOUR_OF_DAY), now.get(Calendar.MINUTE))

        setContent {
            MyApplicationTheme(darkTheme = true) {
                val pulseTransition = rememberInfiniteTransition(label = "alarmPulse")
                val pulseScale by pulseTransition.animateFloat(
                    initialValue = 1f,
                    targetValue = 1.24f,
                    animationSpec = infiniteRepeatable(
                        animation = tween(900),
                        repeatMode = RepeatMode.Reverse
                    ),
                    label = "pulseScale"
                )

                val bg = Brush.verticalGradient(
                    colors = listOf(
                        MaterialTheme.colorScheme.background,
                        MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f),
                        MaterialTheme.colorScheme.background
                    )
                )

                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(bg)
                        .padding(32.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(20.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Box(
                                modifier = Modifier
                                    .size(160.dp)
                                    .scale(pulseScale)
                                    .background(
                                        MaterialTheme.colorScheme.primary.copy(alpha = 0.22f),
                                        shape = CircleShape
                                    )
                            )
                            Surface(
                                shape = CircleShape,
                                color = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(104.dp)
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Icon(
                                        imageVector = Icons.Rounded.Alarm,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.onPrimary,
                                        modifier = Modifier.size(52.dp)
                                    )
                                }
                            }
                        }

                        Spacer(modifier = Modifier.height(10.dp))

                        Text(
                            text = timeDisplay,
                            style = MaterialTheme.typography.displayLarge,
                            color = MaterialTheme.colorScheme.onBackground,
                            textAlign = TextAlign.Center
                        )

                        Text(
                            text = title,
                            style = MaterialTheme.typography.headlineMedium,
                            color = MaterialTheme.colorScheme.onBackground,
                            textAlign = TextAlign.Center
                        )

                        Text(
                            text = body,
                            style = MaterialTheme.typography.bodyLarge,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            textAlign = TextAlign.Center
                        )

                        if (hasLinkedTask) {
                            Text(
                                text = if (isDaily) {
                                    "Snooze or Stop keeps today's daily task open. It resets tomorrow."
                                } else {
                                    "Snooze or Stop keeps this task open until you mark it complete."
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.8f),
                                textAlign = TextAlign.Center
                            )
                        }

                        Spacer(modifier = Modifier.height(24.dp))

                        if (hasLinkedTask) {
                            Button(
                                onClick = {
                                    AlarmSoundPlayer.stop()
                                    getSystemService(NotificationManager::class.java)?.cancel(notifId)
                                    TaskCompletionHelper.markCompletedAsync(
                                        context = applicationContext,
                                        userId = userId,
                                        taskType = taskType,
                                        itemId = itemId,
                                        isDaily = isDaily
                                    )
                                    finish()
                                },
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = MaterialTheme.colorScheme.secondary,
                                    contentColor = MaterialTheme.colorScheme.onSecondary
                                ),
                                shape = RoundedCornerShape(18.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(58.dp)
                                    .testTag("alarm_complete_button")
                            ) {
                                Icon(Icons.Rounded.CheckCircle, contentDescription = null)
                                Spacer(Modifier.width(8.dp))
                                Text(if (isDaily) "Done for Today" else "Done · Mark Complete")
                            }
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(14.dp)
                        ) {
                            OutlinedButton(
                                onClick = {
                                    AlarmSoundPlayer.stop()
                                    getSystemService(NotificationManager::class.java)?.cancel(notifId)
                                    AlarmScheduler(applicationContext).scheduleSnooze(
                                        title = title,
                                        body = body,
                                        baseNotifId = notifId,
                                        taskType = taskType,
                                        itemId = itemId,
                                        userId = userId,
                                        isDaily = isDaily
                                    )
                                    finish()
                                },
                                shape = RoundedCornerShape(18.dp),
                                modifier = Modifier
                                    .weight(1f)
                                    .height(56.dp)
                                    .testTag("alarm_snooze_button")
                            ) {
                                Icon(Icons.Rounded.Snooze, contentDescription = null)
                                Spacer(Modifier.width(8.dp))
                                Text("Snooze 5m")
                            }

                            if (hasLinkedTask) {
                                OutlinedButton(
                                    onClick = {
                                        AlarmSoundPlayer.stop()
                                        getSystemService(NotificationManager::class.java)?.cancel(notifId)
                                        finish()
                                    },
                                    shape = RoundedCornerShape(18.dp),
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(56.dp)
                                        .testTag("alarm_stop_button")
                                ) {
                                    Icon(Icons.Rounded.AlarmOff, contentDescription = null)
                                    Spacer(Modifier.width(8.dp))
                                    Text("Stop")
                                }
                            } else {
                                Button(
                                    onClick = {
                                        AlarmSoundPlayer.stop()
                                        getSystemService(NotificationManager::class.java)?.cancel(notifId)
                                        finish()
                                    },
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = MaterialTheme.colorScheme.primary
                                    ),
                                    shape = RoundedCornerShape(18.dp),
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(56.dp)
                                        .testTag("alarm_stop_button")
                                ) {
                                    Icon(Icons.Rounded.AlarmOff, contentDescription = null)
                                    Spacer(Modifier.width(8.dp))
                                    Text("Stop")
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    override fun onDestroy() {
        super.onDestroy()
        if (isFinishing) {
            AlarmSoundPlayer.stop()
        }
    }
}
