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
import androidx.compose.material.icons.rounded.CalendarToday
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.TaskAlt
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDatePickerState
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
import com.example.R
import com.example.data.ChecklistItem
import com.example.data.ChecklistPriority
import com.example.data.DateHelpers
import com.example.data.UiState
import com.example.ui.theme.PriorityHigh
import com.example.ui.theme.PriorityLow
import com.example.ui.theme.PriorityNormal
import com.example.viewmodel.ChecklistFilter
import java.util.Calendar
import java.util.TimeZone

private data class DayChecklistGroup(
    val key: String?,
    val title: String,
    val isPast: Boolean,
    val items: List<ChecklistItem>
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ChecklistScreen(
    checklistState: UiState<List<ChecklistItem>>,
    selectedFilter: ChecklistFilter,
    notificationPermissionMissing: Boolean,
    exactAlarmPermissionMissing: Boolean,
    onRequestNotifications: () -> Unit,
    onRequestExactAlarms: () -> Unit,
    onSelectFilter: (ChecklistFilter) -> Unit,
    onQuickAdd: (title: String, dueDate: String?) -> Unit,
    onAddForDay: (dueDate: String?) -> Unit,
    onToggleItem: (ChecklistItem) -> Unit,
    onEditItem: (ChecklistItem) -> Unit,
    onDeleteItem: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val todayIso = remember { DateHelpers.todayIso() }
    val tomorrowIso = remember(todayIso) { DateHelpers.addDays(todayIso, 1) }

    var quickInput by remember { mutableStateOf("") }
    var targetDate by remember { mutableStateOf<String?>(todayIso) }
    var showTargetDatePicker by remember { mutableStateOf(false) }

    val allItems = remember(checklistState) {
        (checklistState as? UiState.Success)?.data.orEmpty().filter { !it.dailyTask }
    }
    val doneCount = allItems.count { it.completed }
    val totalCount = allItems.size

    val filtered = remember(allItems, selectedFilter) {
        when (selectedFilter) {
            ChecklistFilter.ALL -> allItems
            ChecklistFilter.OPEN -> allItems.filter { !it.completed }
            ChecklistFilter.DONE -> allItems.filter { it.completed }
        }
    }

    val groupedByDay = remember(filtered, todayIso) {
        val buckets = filtered.groupBy { item ->
            item.dueDate?.takeIf { it.isNotBlank() }
        }
        val orderedKeys = buckets.keys.sortedWith(
            compareBy<String?>(
                { key ->
                    when {
                        key == null -> 2
                        key == todayIso -> 0
                        key > todayIso -> 1
                        else -> 3
                    }
                },
                { it ?: "" }
            )
        )
        orderedKeys.map { key ->
            DayChecklistGroup(
                key = key,
                title = DateHelpers.displayChecklistDayHeader(key),
                isPast = key != null && DateHelpers.isPastDate(key),
                items = buckets[key].orEmpty()
            )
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
                ProgressSummaryCard(
                    doneCount = doneCount,
                    totalCount = totalCount,
                    todayRemaining = allItems.count { !it.completed && it.dueDate == todayIso }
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
                QuickAddByDayCard(
                    value = quickInput,
                    targetDate = targetDate,
                    todayIso = todayIso,
                    tomorrowIso = tomorrowIso,
                    onValueChange = { if (it.length <= 160) quickInput = it },
                    onSelectTargetDate = { targetDate = it },
                    onPickCustomDate = { showTargetDatePicker = true },
                    onAdd = {
                        val trimmed = quickInput.trim()
                        if (trimmed.isNotEmpty()) {
                            onQuickAdd(trimmed, targetDate)
                            quickInput = ""
                        }
                    }
                )
            }

            item {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    ChecklistFilter.entries.forEach { filter ->
                        FilterChip(
                            selected = selectedFilter == filter,
                            onClick = { onSelectFilter(filter) },
                            label = {
                                Text(
                                    text = filter.label,
                                    style = MaterialTheme.typography.labelLarge
                                )
                            },
                            shape = RoundedCornerShape(50),
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = MaterialTheme.colorScheme.secondaryContainer,
                                selectedLabelColor = MaterialTheme.colorScheme.onSecondaryContainer
                            ),
                            modifier = Modifier.testTag("checklist_filter_${filter.name.lowercase()}")
                        )
                    }
                }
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
                    item {
                        ErrorBannerCard(message = checklistState.message)
                    }
                }

                is UiState.Success -> {
                    if (groupedByDay.isEmpty()) {
                        item {
                            EmptyChecklistCard()
                        }
                    } else {
                        groupedByDay.forEach { group ->
                            item(key = "header_${group.key ?: "anytime"}") {
                                DayGroupHeader(
                                    title = group.title,
                                    done = group.items.count { it.completed },
                                    total = group.items.size,
                                    isPast = group.isPast,
                                    onAddHere = { onAddForDay(group.key) }
                                )
                            }
                            items(group.items, key = { it.id }) { item ->
                                ChecklistCard(
                                    item = item,
                                    onToggle = { onToggleItem(item) },
                                    onClick = { onEditItem(item) },
                                    onDelete = { onDeleteItem(item.id) }
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    if (showTargetDatePicker) {
        val seedIso = targetDate ?: todayIso
        val utcCal = Calendar.getInstance(TimeZone.getTimeZone("UTC")).apply {
            val local = DateHelpers.parseIso(seedIso)
            set(local.get(Calendar.YEAR), local.get(Calendar.MONTH), local.get(Calendar.DAY_OF_MONTH), 12, 0, 0)
        }
        val pickerState = rememberDatePickerState(initialSelectedDateMillis = utcCal.timeInMillis)
        DatePickerDialog(
            onDismissRequest = { showTargetDatePicker = false },
            confirmButton = {
                TextButton(onClick = {
                    val millis = pickerState.selectedDateMillis
                    if (millis != null) {
                        val cal = Calendar.getInstance(TimeZone.getTimeZone("UTC")).apply {
                            timeInMillis = millis
                        }
                        val localCal = Calendar.getInstance().apply {
                            set(cal.get(Calendar.YEAR), cal.get(Calendar.MONTH), cal.get(Calendar.DAY_OF_MONTH))
                        }
                        targetDate = DateHelpers.formatIso(localCal)
                    }
                    showTargetDatePicker = false
                }) { Text("OK") }
            },
            dismissButton = {
                TextButton(onClick = { showTargetDatePicker = false }) {
                    Text(stringResource(R.string.action_cancel))
                }
            }
        ) {
            DatePicker(state = pickerState)
        }
    }
}

@Composable
fun PermissionsHelperCard(
    notificationMissing: Boolean,
    exactAlarmMissing: Boolean,
    onAllowNotifications: () -> Unit,
    onAllowExactAlarms: () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(18.dp),
        color = MaterialTheme.colorScheme.tertiaryContainer,
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            if (notificationMissing) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.NotificationsActive,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onTertiaryContainer,
                        modifier = Modifier.size(20.dp)
                    )
                    Text(
                        text = "Allow notifications for 10m reminders & birthdays",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onTertiaryContainer,
                        modifier = Modifier.weight(1f)
                    )
                    TextButton(
                        onClick = onAllowNotifications,
                        modifier = Modifier.testTag("allow_notifications_button")
                    ) {
                        Text("Allow", color = MaterialTheme.colorScheme.onTertiaryContainer)
                    }
                }
            }
            if (exactAlarmMissing) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Alarm,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onTertiaryContainer,
                        modifier = Modifier.size(20.dp)
                    )
                    Text(
                        text = "Allow exact alarms so task alarms ring right on time",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onTertiaryContainer,
                        modifier = Modifier.weight(1f)
                    )
                    TextButton(
                        onClick = onAllowExactAlarms,
                        modifier = Modifier.testTag("allow_exact_alarm_button")
                    ) {
                        Text("Enable", color = MaterialTheme.colorScheme.onTertiaryContainer)
                    }
                }
            }
        }
    }
}

@Composable
private fun ProgressSummaryCard(
    doneCount: Int,
    totalCount: Int,
    todayRemaining: Int
) {
    val targetProgress = if (totalCount == 0) 0f else doneCount.toFloat() / totalCount.toFloat()
    val progress by animateFloatAsState(
        targetValue = targetProgress,
        animationSpec = spring(),
        label = "checklistProgress"
    )
    Surface(
        shape = RoundedCornerShape(24.dp),
        color = MaterialTheme.colorScheme.secondaryContainer,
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
                    color = MaterialTheme.colorScheme.onSecondaryContainer.copy(alpha = 0.14f),
                    strokeWidth = 6.dp
                )
                CircularProgressIndicator(
                    progress = { progress },
                    modifier = Modifier.fillMaxSize(),
                    color = MaterialTheme.colorScheme.secondary,
                    strokeWidth = 6.dp
                )
                Text(
                    text = if (totalCount == 0) "0%" else "${(progress * 100).toInt()}%",
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSecondaryContainer
                )
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "Checklists by Day",
                    style = MaterialTheme.typography.headlineSmall,
                    color = MaterialTheme.colorScheme.onSecondaryContainer
                )
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = when {
                        totalCount == 0 -> "Create quick checklists for tasks & tests by day"
                        doneCount == totalCount -> "All $totalCount tasks completed — well done!"
                        todayRemaining > 0 -> "$todayRemaining left today · $doneCount of $totalCount done overall"
                        else -> "$doneCount of $totalCount completed across your days"
                    },
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSecondaryContainer.copy(alpha = 0.85f)
                )
            }
        }
    }
}

@Composable
private fun QuickAddByDayCard(
    value: String,
    targetDate: String?,
    todayIso: String,
    tomorrowIso: String,
    onValueChange: (String) -> Unit,
    onSelectTargetDate: (String?) -> Unit,
    onPickCustomDate: () -> Unit,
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
                    value = value,
                    onValueChange = onValueChange,
                    placeholder = { Text("Add a short-term task or test...") },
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
                        .testTag("quick_add_checklist_input")
                )
                Surface(
                    onClick = onAdd,
                    shape = RoundedCornerShape(16.dp),
                    color = MaterialTheme.colorScheme.secondary,
                    contentColor = MaterialTheme.colorScheme.onSecondary,
                    modifier = Modifier
                        .size(52.dp)
                        .testTag("quick_add_checklist_button")
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.Rounded.Add,
                            contentDescription = "Add checklist item"
                        )
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                FilterChip(
                    selected = targetDate == todayIso,
                    onClick = { onSelectTargetDate(todayIso) },
                    label = { Text("Today") },
                    shape = RoundedCornerShape(50)
                )
                FilterChip(
                    selected = targetDate == tomorrowIso,
                    onClick = { onSelectTargetDate(tomorrowIso) },
                    label = { Text("Tomorrow") },
                    shape = RoundedCornerShape(50)
                )
                FilterChip(
                    selected = targetDate != null && targetDate != todayIso && targetDate != tomorrowIso,
                    onClick = onPickCustomDate,
                    leadingIcon = {
                        Icon(
                            imageVector = Icons.Rounded.CalendarToday,
                            contentDescription = null,
                            modifier = Modifier.size(15.dp)
                        )
                    },
                    label = {
                        Text(
                            if (targetDate != null && targetDate != todayIso && targetDate != tomorrowIso) {
                                DateHelpers.displayShortDate(targetDate)
                            } else {
                                "Pick day"
                            }
                        )
                    },
                    shape = RoundedCornerShape(50),
                    modifier = Modifier.testTag("quick_add_pick_day_chip")
                )
            }
        }
    }
}

@Composable
private fun DayGroupHeader(
    title: String,
    done: Int,
    total: Int,
    isPast: Boolean,
    onAddHere: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = 4.dp, end = 0.dp, top = 8.dp, bottom = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                color = if (isPast) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onBackground
            )
            Surface(
                shape = RoundedCornerShape(50),
                color = if (isPast) MaterialTheme.colorScheme.errorContainer
                else MaterialTheme.colorScheme.surfaceContainerHigh
            ) {
                Text(
                    text = "$done/$total",
                    style = MaterialTheme.typography.labelSmall,
                    color = if (isPast) MaterialTheme.colorScheme.onErrorContainer
                    else MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                )
            }
        }
        IconButton(
            onClick = onAddHere,
            modifier = Modifier.testTag("add_task_for_day_button")
        ) {
            Icon(
                imageVector = Icons.Rounded.Add,
                contentDescription = "Add task for $title",
                tint = MaterialTheme.colorScheme.secondary,
                modifier = Modifier.size(20.dp)
            )
        }
    }
}

@Composable
private fun ChecklistCard(
    item: ChecklistItem,
    onToggle: () -> Unit,
    onClick: () -> Unit,
    onDelete: () -> Unit
) {
    val priorityColor = when (item.priorityEnum) {
        ChecklistPriority.HIGH -> PriorityHigh
        ChecklistPriority.NORMAL -> PriorityNormal
        ChecklistPriority.LOW -> PriorityLow
    }

    Card(
        onClick = onClick,
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(
            containerColor = if (item.completed) {
                MaterialTheme.colorScheme.surfaceContainerLow
            } else {
                MaterialTheme.colorScheme.surfaceContainerLowest
            }
        ),
        elevation = CardDefaults.cardElevation(defaultElevation = if (item.completed) 0.dp else 1.dp),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("checklist_card_${item.id}")
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 6.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(
                onClick = onToggle,
                modifier = Modifier.testTag("checklist_toggle_${item.id}")
            ) {
                Box(
                    modifier = Modifier
                        .size(24.dp)
                        .clip(RoundedCornerShape(8.dp))
                        .background(
                            if (item.completed) MaterialTheme.colorScheme.secondary
                            else MaterialTheme.colorScheme.surfaceContainerHigh
                        ),
                    contentAlignment = Alignment.Center
                ) {
                    if (item.completed) {
                        Icon(
                            imageVector = Icons.Rounded.Check,
                            contentDescription = "Completed",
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
                    color = if (item.completed) {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    } else {
                        MaterialTheme.colorScheme.onSurface
                    },
                    textDecoration = if (item.completed) TextDecoration.LineThrough else TextDecoration.None,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(7.dp)
                                .clip(CircleShape)
                                .background(priorityColor)
                        )
                        Text(
                            text = item.priorityEnum.label,
                            style = MaterialTheme.typography.labelSmall,
                            color = priorityColor
                        )
                    }

                    if (!item.reminderTime.isNullOrBlank()) {
                        Surface(
                            shape = RoundedCornerShape(6.dp),
                            color = if (item.alarmEnabled) MaterialTheme.colorScheme.primaryContainer
                            else MaterialTheme.colorScheme.surfaceContainerHigh
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(3.dp)
                            ) {
                                Icon(
                                    imageVector = if (item.alarmEnabled) Icons.Rounded.Alarm else Icons.Rounded.Schedule,
                                    contentDescription = null,
                                    tint = if (item.alarmEnabled) MaterialTheme.colorScheme.primary
                                    else MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(12.dp)
                                )
                                Text(
                                    text = if (item.alarmEnabled) {
                                        "Alarm ${DateHelpers.formatTime12(item.reminderTime)}"
                                    } else {
                                        DateHelpers.formatTime12(item.reminderTime)
                                    },
                                    style = MaterialTheme.typography.labelSmall,
                                    color = if (item.alarmEnabled) MaterialTheme.colorScheme.primary
                                    else MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }

                        val leadMin = item.notifyMinutesBefore.toInt().coerceIn(0, 1440)
                        if (item.notifyTenMinBefore && leadMin > 0) {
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
                                    text = DateHelpers.formatLeadTime(leadMin, compact = true),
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
                modifier = Modifier.testTag("checklist_delete_${item.id}")
            ) {
                Icon(
                    imageVector = Icons.Rounded.DeleteOutline,
                    contentDescription = "Delete task",
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(20.dp)
                )
            }
        }
    }
}

@Composable
private fun EmptyChecklistCard() {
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
                color = MaterialTheme.colorScheme.secondaryContainer,
                modifier = Modifier.size(56.dp)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = Icons.Rounded.TaskAlt,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.secondary,
                        modifier = Modifier.size(28.dp)
                    )
                }
            }
            Text(
                text = stringResource(R.string.empty_checklist_title),
                style = MaterialTheme.typography.headlineSmall,
                color = MaterialTheme.colorScheme.onSurface
            )
            Text(
                text = stringResource(R.string.empty_checklist_body),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}
