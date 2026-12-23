package com.example.ui.screens

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Alarm
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.PauseCircleOutline
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Repeat
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TimePicker
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import com.example.R
import com.example.data.ChecklistItem
import com.example.data.DateHelpers
import com.example.data.UiState
import java.util.Calendar

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DailyScreen(
    checklistState: UiState<List<ChecklistItem>>,
    defaultNotifyMinutes: Int,
    notificationPermissionMissing: Boolean,
    exactAlarmPermissionMissing: Boolean,
    onRequestNotifications: () -> Unit,
    onRequestExactAlarms: () -> Unit,
    onQuickAddDaily: (title: String, reminderTime: String?) -> Unit,
    onToggleDoneToday: (ChecklistItem) -> Unit,
    onTogglePauseToday: (ChecklistItem) -> Unit,
    onEditItem: (ChecklistItem) -> Unit,
    onDeleteItem: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val todayIso = remember { DateHelpers.todayIso() }
    var quickTitle by remember { mutableStateOf("") }
    var quickTime by remember { mutableStateOf<String?>(null) }
    var showTimePicker by remember { mutableStateOf(false) }

    val dailyItems = remember(checklistState) {
        (checklistState as? UiState.Success)?.data.orEmpty()
            .filter { it.dailyTask }
            .sortedWith(
                compareBy<ChecklistItem>(
                    { it.effectiveCompleted(todayIso) },
                    { it.pausedForDate(todayIso) },
                    { it.reminderTime ?: "99:99" },
                    { it.title.lowercase() }
                )
            )
    }

    val doneToday = dailyItems.count { it.effectiveCompleted(todayIso) }
    val pausedToday = dailyItems.count { it.pausedForDate(todayIso) && !it.effectiveCompleted(todayIso) }
    val totalCount = dailyItems.size

    Box(modifier = modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 720.dp),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 104.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item {
                DailySummaryHeroCard(
                    doneCount = doneToday,
                    pausedCount = pausedToday,
                    totalCount = totalCount
                )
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

            item {
                QuickAddDailyCard(
                    title = quickTitle,
                    time24 = quickTime,
                    defaultNotifyMinutes = defaultNotifyMinutes,
                    onTitleChange = { if (it.length <= 160) quickTitle = it },
                    onPickTime = { showTimePicker = true },
                    onClearTime = { quickTime = null },
                    onAdd = {
                        val trimmed = quickTitle.trim()
                        if (trimmed.isNotEmpty()) {
                            onQuickAddDaily(trimmed, quickTime)
                            quickTitle = ""
                            quickTime = null
                        }
                    }
                )
            }

            when (checklistState) {
                UiState.Loading -> {
                    item {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 48.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            CircularProgressIndicator(color = MaterialTheme.colorScheme.secondary)
                        }
                    }
                }

                is UiState.Error -> {
                    item { ErrorBannerCard(message = checklistState.message) }
                }

                is UiState.Success -> {
                    if (dailyItems.isEmpty()) {
                        item { EmptyDailyCard() }
                    } else {
                        items(dailyItems, key = { it.id }) { item ->
                            DailyTaskCard(
                                item = item,
                                todayIso = todayIso,
                                onToggleDoneToday = { onToggleDoneToday(item) },
                                onTogglePauseToday = { onTogglePauseToday(item) },
                                onClick = { onEditItem(item) },
                                onDelete = { onDeleteItem(item.id) }
                            )
                        }
                    }
                }
            }
        }
    }

    if (showTimePicker) {
        val nowCal = Calendar.getInstance().apply { add(Calendar.MINUTE, 15) }
        val (h, m) = if (quickTime != null) {
            DateHelpers.parseTime24(quickTime!!)
        } else {
            nowCal.get(Calendar.HOUR_OF_DAY) to nowCal.get(Calendar.MINUTE)
        }
        val state = rememberTimePickerState(initialHour = h, initialMinute = m, is24Hour = false)
        Dialog(onDismissRequest = { showTimePicker = false }) {
            Surface(
                shape = RoundedCornerShape(24.dp),
                color = MaterialTheme.colorScheme.surfaceContainerHigh
            ) {
                Column(
                    modifier = Modifier.padding(20.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Text("Daily alarm time", style = MaterialTheme.typography.titleMedium)
                    TimePicker(state = state)
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.End
                    ) {
                        TextButton(onClick = { showTimePicker = false }) {
                            Text(stringResource(R.string.action_cancel))
                        }
                        TextButton(onClick = {
                            quickTime = DateHelpers.formatTime24(state.hour, state.minute)
                            showTimePicker = false
                        }) { Text("OK") }
                    }
                }
            }
        }
    }
}

@Composable
private fun DailySummaryHeroCard(
    doneCount: Int,
    pausedCount: Int,
    totalCount: Int
) {
    val activeTotal = (totalCount - pausedCount).coerceAtLeast(0)
    val targetProgress = if (activeTotal == 0) 0f else (doneCount.toFloat() / activeTotal.toFloat()).coerceIn(0f, 1f)
    val progress by animateFloatAsState(
        targetValue = targetProgress,
        animationSpec = spring(),
        label = "dailyProgress"
    )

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
            horizontalArrangement = Arrangement.spacedBy(18.dp)
        ) {
            Box(contentAlignment = Alignment.Center, modifier = Modifier.size(64.dp)) {
                CircularProgressIndicator(
                    progress = { 1f },
                    modifier = Modifier.fillMaxSize(),
                    color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.14f),
                    strokeWidth = 6.dp
                )
                CircularProgressIndicator(
                    progress = { progress },
                    modifier = Modifier.fillMaxSize(),
                    color = MaterialTheme.colorScheme.primary,
                    strokeWidth = 6.dp
                )
                Icon(
                    imageVector = Icons.Rounded.Repeat,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onPrimaryContainer,
                    modifier = Modifier.size(22.dp)
                )
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "Daily Routine",
                    style = MaterialTheme.typography.headlineSmall,
                    color = MaterialTheme.colorScheme.onPrimaryContainer
                )
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = when {
                        totalCount == 0 -> "No dates needed — repeats every single day"
                        pausedCount > 0 -> "$doneCount of $activeTotal done · $pausedCount stopped today"
                        doneCount == totalCount -> "All $totalCount daily tasks done for today!"
                        else -> "$doneCount of $totalCount done today · resets tomorrow"
                    },
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.85f)
                )
            }
        }
    }
}

@Composable
private fun QuickAddDailyCard(
    title: String,
    time24: String?,
    defaultNotifyMinutes: Int,
    onTitleChange: (String) -> Unit,
    onPickTime: () -> Unit,
    onClearTime: () -> Unit,
    onAdd: () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(20.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLowest,
        tonalElevation = 1.dp,
        shadowElevation = 1.dp,
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedTextField(
                    value = title,
                    onValueChange = onTitleChange,
                    placeholder = { Text("Add a daily habit or task...") },
                    singleLine = true,
                    shape = RoundedCornerShape(16.dp),
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                    keyboardActions = KeyboardActions(onDone = { onAdd() }),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedContainerColor = MaterialTheme.colorScheme.surfaceContainerLow,
                        unfocusedContainerColor = MaterialTheme.colorScheme.surfaceContainerLow,
                        unfocusedBorderColor = MaterialTheme.colorScheme.outlineVariant
                    ),
                    modifier = Modifier
                        .weight(1f)
                        .testTag("quick_add_daily_input")
                )
                Surface(
                    onClick = onAdd,
                    shape = RoundedCornerShape(16.dp),
                    color = MaterialTheme.colorScheme.primary,
                    contentColor = MaterialTheme.colorScheme.onPrimary,
                    modifier = Modifier
                        .size(52.dp)
                        .testTag("quick_add_daily_button")
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.Rounded.Add,
                            contentDescription = "Add daily task"
                        )
                    }
                }
            }

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Surface(
                    onClick = onPickTime,
                    shape = RoundedCornerShape(50),
                    color = if (time24 != null) MaterialTheme.colorScheme.secondaryContainer else MaterialTheme.colorScheme.surfaceContainerHigh,
                    modifier = Modifier.testTag("quick_add_daily_time_chip")
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(
                            imageVector = if (time24 != null) Icons.Rounded.Alarm else Icons.Rounded.Schedule,
                            contentDescription = null,
                            tint = if (time24 != null) MaterialTheme.colorScheme.onSecondaryContainer else MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(16.dp)
                        )
                        Text(
                            text = time24?.let { "Daily ${DateHelpers.formatTime12(it)}" } ?: "Set daily time",
                            style = MaterialTheme.typography.labelLarge,
                            color = if (time24 != null) MaterialTheme.colorScheme.onSecondaryContainer else MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                if (time24 != null) {
                    IconButton(onClick = onClearTime) {
                        Icon(
                            imageVector = Icons.Rounded.Close,
                            contentDescription = "Clear daily alarm time",
                            modifier = Modifier.size(18.dp)
                        )
                    }
                    Text(
                        text = DateHelpers.formatLeadTime(defaultNotifyMinutes, compact = true),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.secondary
                    )
                }
            }
        }
    }
}

@Composable
private fun DailyTaskCard(
    item: ChecklistItem,
    todayIso: String,
    onToggleDoneToday: () -> Unit,
    onTogglePauseToday: () -> Unit,
    onClick: () -> Unit,
    onDelete: () -> Unit
) {
    val doneToday = item.effectiveCompleted(todayIso)
    val pausedToday = item.pausedForDate(todayIso)
    val leadMinutes = item.notifyMinutesBefore.toInt().coerceIn(0, 1440)

    Card(
        onClick = onClick,
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(
            containerColor = when {
                doneToday || pausedToday -> MaterialTheme.colorScheme.surfaceContainerLow
                else -> MaterialTheme.colorScheme.surfaceContainerLowest
            }
        ),
        elevation = CardDefaults.cardElevation(defaultElevation = if (doneToday || pausedToday) 0.dp else 1.5.dp),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("daily_card_${item.id}")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 6.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(
                    onClick = onToggleDoneToday,
                    modifier = Modifier.testTag("daily_toggle_done_${item.id}")
                ) {
                    Box(
                        modifier = Modifier
                            .size(24.dp)
                            .clip(RoundedCornerShape(8.dp))
                            .background(
                                if (doneToday) MaterialTheme.colorScheme.secondary
                                else MaterialTheme.colorScheme.surfaceContainerHigh
                            ),
                        contentAlignment = Alignment.Center
                    ) {
                        if (doneToday) {
                            Icon(
                                imageVector = Icons.Rounded.Check,
                                contentDescription = "Done today",
                                tint = MaterialTheme.colorScheme.onSecondary,
                                modifier = Modifier.size(16.dp)
                            )
                        }
                    }
                }

                Column(
                    modifier = Modifier
                        .weight(1f)
                        .padding(end = 4.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Text(
                        text = item.title,
                        style = MaterialTheme.typography.titleMedium,
                        color = if (doneToday || pausedToday) {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        } else {
                            MaterialTheme.colorScheme.onSurface
                        },
                        textDecoration = if (doneToday) TextDecoration.LineThrough else TextDecoration.None,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )

                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Surface(
                            shape = RoundedCornerShape(6.dp),
                            color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.65f)
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(3.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Repeat,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.onSecondaryContainer,
                                    modifier = Modifier.size(12.dp)
                                )
                                Text(
                                    text = "Every day",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSecondaryContainer
                                )
                            }
                        }

                        if (!item.reminderTime.isNullOrBlank()) {
                            Surface(
                                shape = RoundedCornerShape(6.dp),
                                color = when {
                                    pausedToday -> MaterialTheme.colorScheme.surfaceContainerHigh
                                    item.alarmEnabled -> MaterialTheme.colorScheme.primaryContainer
                                    else -> MaterialTheme.colorScheme.surfaceContainerHigh
                                }
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(3.dp)
                                ) {
                                    Icon(
                                        imageVector = if (item.alarmEnabled) Icons.Rounded.Alarm else Icons.Rounded.Schedule,
                                        contentDescription = null,
                                        tint = if (!pausedToday && item.alarmEnabled) MaterialTheme.colorScheme.primary
                                        else MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.size(12.dp)
                                    )
                                    Text(
                                        text = DateHelpers.formatTime12(item.reminderTime),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = if (!pausedToday && item.alarmEnabled) MaterialTheme.colorScheme.primary
                                        else MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }

                            if (item.notifyTenMinBefore && leadMinutes > 0 && !pausedToday) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(2.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.NotificationsActive,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.secondary,
                                        modifier = Modifier.size(12.dp)
                                    )
                                    Text(
                                        text = DateHelpers.formatLeadTime(leadMinutes, compact = true),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.secondary
                                    )
                                }
                            }
                        }
                    }
                }

                IconButton(
                    onClick = onDelete,
                    modifier = Modifier.testTag("daily_delete_${item.id}")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.DeleteOutline,
                        contentDescription = "Delete daily task",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(20.dp)
                    )
                }
            }

            if (!doneToday && !item.reminderTime.isNullOrBlank()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 52.dp, end = 10.dp, bottom = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = if (pausedToday) "Stopped for today · resumes tomorrow" else "Alarm active today",
                        style = MaterialTheme.typography.labelSmall,
                        color = if (pausedToday) MaterialTheme.colorScheme.tertiary else MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Surface(
                        onClick = onTogglePauseToday,
                        shape = RoundedCornerShape(50),
                        color = if (pausedToday) MaterialTheme.colorScheme.secondaryContainer
                        else MaterialTheme.colorScheme.tertiaryContainer,
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .height(36.dp)
                            .testTag("daily_pause_today_${item.id}")
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(5.dp)
                        ) {
                            Icon(
                                imageVector = if (pausedToday) Icons.Rounded.PlayArrow else Icons.Rounded.PauseCircleOutline,
                                contentDescription = if (pausedToday) "Resume today" else "Stop today",
                                tint = if (pausedToday) MaterialTheme.colorScheme.onSecondaryContainer
                                else MaterialTheme.colorScheme.onTertiaryContainer,
                                modifier = Modifier.size(16.dp)
                            )
                            Text(
                                text = if (pausedToday) "Resume today" else "Stop today",
                                style = MaterialTheme.typography.labelMedium,
                                color = if (pausedToday) MaterialTheme.colorScheme.onSecondaryContainer
                                else MaterialTheme.colorScheme.onTertiaryContainer
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun EmptyDailyCard() {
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
                        imageVector = Icons.Rounded.Repeat,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(28.dp)
                    )
                }
            }
            Text(
                text = stringResource(R.string.empty_daily_title),
                style = MaterialTheme.typography.headlineSmall,
                color = MaterialTheme.colorScheme.onSurface
            )
            Text(
                text = stringResource(R.string.empty_daily_body),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}
