package com.example.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Cake
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.Birthday
import com.example.data.DateHelpers
import com.example.data.TriggerMath
import com.example.data.UiState

@Composable
fun BirthdaysScreen(
    birthdaysState: UiState<List<Birthday>>,
    notificationPermissionMissing: Boolean,
    exactAlarmPermissionMissing: Boolean,
    onRequestNotifications: () -> Unit,
    onRequestExactAlarms: () -> Unit,
    onEditBirthday: (Birthday) -> Unit,
    onDeleteBirthday: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val birthdays = (birthdaysState as? UiState.Success)?.data.orEmpty()
    val nextBirthday = remember(birthdays) {
        birthdays.minByOrNull {
            TriggerMath.daysUntilNextBirthday(it.birthMonth.toInt(), it.birthDay.toInt())
        }
    }

    Box(modifier = modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 720.dp),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 104.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item {
                UpcomingBirthdayBanner(next = nextBirthday)
            }

            if (notificationPermissionMissing || exactAlarmPermissionMissing) {
                item {
                    PermissionsHelperCard(
                        notificationMissing = notificationPermissionMissing,
                        exactAlarmMissing = exactAlarmPermissionMissing,
                        onAllowNotifications = onRequestNotifications,
                        onAllowExactAlarms = onRequestExactAlarms
                    )
                }
            }

            when (birthdaysState) {
                UiState.Loading -> {
                    item {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 48.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            CircularProgressIndicator(color = MaterialTheme.colorScheme.primary)
                        }
                    }
                }

                is UiState.Error -> {
                    item { ErrorBannerCard(message = birthdaysState.message) }
                }

                is UiState.Success -> {
                    if (birthdays.isEmpty()) {
                        item { EmptyBirthdaysCard() }
                    } else {
                        items(birthdays, key = { it.id }) { birthday ->
                            BirthdayCard(
                                birthday = birthday,
                                onClick = { onEditBirthday(birthday) },
                                onDelete = { onDeleteBirthday(birthday.id) }
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun UpcomingBirthdayBanner(next: Birthday?) {
    val days = next?.let {
        TriggerMath.daysUntilNextBirthday(it.birthMonth.toInt(), it.birthDay.toInt())
    }
    Surface(
        shape = RoundedCornerShape(24.dp),
        color = MaterialTheme.colorScheme.primaryContainer,
        tonalElevation = 1.dp,
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(20.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            Surface(
                shape = CircleShape,
                color = MaterialTheme.colorScheme.primary.copy(alpha = 0.16f),
                modifier = Modifier.size(54.dp)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = Icons.Rounded.Cake,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(28.dp)
                    )
                }
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "Birthdays & Loved Ones",
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.8f)
                )
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = when {
                        next == null -> "Save birthdays so you never miss a wish"
                        days == 0 -> "Today is ${next.personName}'s birthday!"
                        days == 1 -> "${next.personName}'s birthday is tomorrow"
                        else -> "${next.personName} in $days days"
                    },
                    style = MaterialTheme.typography.headlineSmall,
                    color = MaterialTheme.colorScheme.onPrimaryContainer
                )
                if (next != null) {
                    val dateText = DateHelpers.displayMonthDay(next.birthMonth.toInt(), next.birthDay.toInt())
                    val alertTime = DateHelpers.formatTime12(next.notifyHour.toInt(), next.notifyMinute.toInt())
                    Text(
                        text = "$dateText · Alerts at $alertTime",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.78f)
                    )
                }
            }
        }
    }
}

@Composable
private fun BirthdayCard(
    birthday: Birthday,
    onClick: () -> Unit,
    onDelete: () -> Unit
) {
    val daysAway = remember(birthday.birthMonth, birthday.birthDay) {
        TriggerMath.daysUntilNextBirthday(birthday.birthMonth.toInt(), birthday.birthDay.toInt())
    }
    val age = remember(birthday.birthMonth, birthday.birthDay, birthday.birthYear) {
        TriggerMath.turningAge(
            birthday.birthMonth.toInt(),
            birthday.birthDay.toInt(),
            birthday.birthYear?.toInt()
        )
    }
    val dateText = DateHelpers.displayMonthDay(birthday.birthMonth.toInt(), birthday.birthDay.toInt())
    val timeText = DateHelpers.formatTime12(birthday.notifyHour.toInt(), birthday.notifyMinute.toInt())
    val daysBefore = birthday.notifyDaysBefore.toInt().coerceIn(0, 30)
    val scheduleText = when {
        birthday.notifyTwoDaysBefore && daysBefore > 0 && birthday.notifyOnDay -> "${daysBefore}d before & day · $timeText"
        birthday.notifyTwoDaysBefore && daysBefore > 0 -> "${daysBefore}d before · $timeText"
        birthday.notifyOnDay -> "On day · $timeText"
        else -> "Alerts muted"
    }

    Card(
        onClick = onClick,
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLowest),
        elevation = CardDefaults.cardElevation(defaultElevation = if (daysAway <= 2) 2.dp else 1.dp),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("birthday_card_${birthday.id}")
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 16.dp, end = 6.dp, top = 14.dp, bottom = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(46.dp)
                    .clip(CircleShape)
                    .background(
                        if (daysAway <= 2) MaterialTheme.colorScheme.primary
                        else MaterialTheme.colorScheme.secondaryContainer
                    ),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = birthday.personName.trim().firstOrNull()?.uppercase() ?: "?",
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                    color = if (daysAway <= 2) MaterialTheme.colorScheme.onPrimary
                    else MaterialTheme.colorScheme.onSecondaryContainer
                )
            }

            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(3.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = birthday.personName,
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false)
                    )
                    if (birthday.relationship.isNotBlank()) {
                        Surface(
                            shape = RoundedCornerShape(50),
                            color = MaterialTheme.colorScheme.surfaceContainerHigh
                        ) {
                            Text(
                                text = birthday.relationship,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                            )
                        }
                    }
                }

                Text(
                    text = buildString {
                        append(dateText)
                        if (age != null) append(" · Turning $age")
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                if (birthday.notes.isNotBlank()) {
                    Text(
                        text = birthday.notes,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.85f),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.NotificationsActive,
                        contentDescription = null,
                        tint = if (birthday.notifyTwoDaysBefore || birthday.notifyOnDay) {
                            MaterialTheme.colorScheme.primary
                        } else {
                            MaterialTheme.colorScheme.outline
                        },
                        modifier = Modifier.size(13.dp)
                    )
                    Text(
                        text = scheduleText,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            Column(horizontalAlignment = Alignment.End) {
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = when {
                        daysAway == 0 -> MaterialTheme.colorScheme.primary
                        daysAway <= 2 -> MaterialTheme.colorScheme.tertiaryContainer
                        else -> MaterialTheme.colorScheme.surfaceContainer
                    }
                ) {
                    Text(
                        text = when (daysAway) {
                            0 -> "Today!"
                            1 -> "Tomorrow"
                            else -> "${daysAway}d"
                        },
                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                        color = when {
                            daysAway == 0 -> MaterialTheme.colorScheme.onPrimary
                            daysAway <= 2 -> MaterialTheme.colorScheme.onTertiaryContainer
                            else -> MaterialTheme.colorScheme.onSurfaceVariant
                        },
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                    )
                }
                IconButton(
                    onClick = onDelete,
                    modifier = Modifier.testTag("birthday_delete_${birthday.id}")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.DeleteOutline,
                        contentDescription = "Delete birthday",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(20.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun EmptyBirthdaysCard() {
    Surface(
        shape = RoundedCornerShape(22.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 24.dp, vertical = 36.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Surface(
                shape = CircleShape,
                color = MaterialTheme.colorScheme.primaryContainer,
                modifier = Modifier.size(56.dp)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = Icons.Rounded.Cake,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(28.dp)
                    )
                }
            }
            Text(
                text = "No birthdays saved yet",
                style = MaterialTheme.typography.headlineSmall,
                color = MaterialTheme.colorScheme.onSurface
            )
            Text(
                text = "Tap + to add family and friends. You'll be notified 2 days before and on the day at 7 AM, 8 AM, or your chosen time.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}
