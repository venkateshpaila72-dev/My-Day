package com.example.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Alarm
import androidx.compose.material.icons.rounded.CalendarToday
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.CloudDone
import androidx.compose.material.icons.rounded.DarkMode
import androidx.compose.material.icons.rounded.LightMode
import androidx.compose.material.icons.rounded.Logout
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.Repeat
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material3.Button
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TimePicker
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import com.example.R
import com.example.data.Alarm
import com.example.data.Birthday
import com.example.data.ChecklistItem
import com.example.data.ChecklistPriority
import com.example.data.DateHelpers
import com.example.data.Reminder
import com.example.data.ReminderCategory
import java.util.Calendar
import java.util.TimeZone

private val RELATIONSHIP_PRESETS = listOf("Family", "Friend", "Colleague", "Neighbor")

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ReminderEditorSheet(
    initial: Reminder?,
    defaultDate: String,
    defaultNotifyMinutes: Int = 10,
    onDismiss: () -> Unit,
    onSave: (
        existingId: String?,
        title: String,
        date: String,
        time: String,
        notes: String,
        category: ReminderCategory,
        notificationEnabled: Boolean,
        notifyMinutesBefore: Int,
        completed: Boolean
    ) -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var title by remember { mutableStateOf(initial?.title.orEmpty()) }
    var date by remember { mutableStateOf(initial?.date ?: defaultDate) }
    val initialTime = remember(initial) { DateHelpers.parseTime24(initial?.time ?: "09:00") }
    var hour by remember { mutableStateOf(initialTime.first) }
    var minute by remember { mutableStateOf(initialTime.second) }
    var notes by remember { mutableStateOf(initial?.notes.orEmpty()) }
    var category by remember { mutableStateOf(initial?.categoryEnum ?: ReminderCategory.PERSONAL) }
    var notify by remember { mutableStateOf(initial?.notificationEnabled ?: true) }
    var notifyMinutesBefore by remember {
        mutableStateOf(initial?.notifyMinutesBefore?.toInt() ?: defaultNotifyMinutes)
    }
    var showDatePicker by remember { mutableStateOf(false) }
    var showTimePicker by remember { mutableStateOf(false) }

    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = sheetState) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 24.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Text(
                text = if (initial == null) "New Reminder" else "Edit Reminder",
                style = MaterialTheme.typography.headlineSmall
            )
            OutlinedTextField(
                value = title,
                onValueChange = { if (it.length <= 120) title = it },
                label = { Text("What should I remind you?") },
                singleLine = true,
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("reminder_title_input")
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedButton(
                    onClick = { showDatePicker = true },
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(Icons.Rounded.CalendarToday, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(DateHelpers.displayShortDate(date))
                }
                OutlinedButton(
                    onClick = { showTimePicker = true },
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(Icons.Rounded.Schedule, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(DateHelpers.formatTime12(hour, minute))
                }
            }
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text("Category", style = MaterialTheme.typography.labelLarge)
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    ReminderCategory.entries.forEach { option ->
                        FilterChip(
                            selected = category == option,
                            onClick = { category = option },
                            label = { Text(option.label) }
                        )
                    }
                }
            }
            OutlinedTextField(
                value = notes,
                onValueChange = { if (it.length <= 500) notes = it },
                label = { Text("Notes (optional)") },
                minLines = 2,
                maxLines = 4,
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier.fillMaxWidth()
            )
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = MaterialTheme.colorScheme.surfaceContainerLow,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Gentle notification", style = MaterialTheme.typography.titleSmall)
                            Text(
                                text = if (notify) DateHelpers.formatLeadTime(notifyMinutesBefore) else "Notifications muted",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Switch(checked = notify, onCheckedChange = { notify = it })
                    }
                    if (notify) {
                        HorizontalDivider()
                        LeadTimeSelector(
                            minutesBefore = notifyMinutesBefore,
                            onSelectMinutes = { notifyMinutesBefore = it },
                            label = "Heads-up timing"
                        )
                    }
                }
            }
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 18.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedButton(onClick = onDismiss, modifier = Modifier.weight(1f)) {
                    Text(stringResource(R.string.action_cancel))
                }
                Button(
                    onClick = {
                        if (title.trim().isNotEmpty()) {
                            onSave(
                                initial?.id,
                                title,
                                date,
                                DateHelpers.formatTime24(hour, minute),
                                notes,
                                category,
                                notify,
                                notifyMinutesBefore,
                                initial?.completed ?: false
                            )
                            onDismiss()
                        }
                    },
                    enabled = title.trim().isNotEmpty(),
                    modifier = Modifier
                        .weight(1f)
                        .testTag("save_reminder_button")
                ) {
                    Text(stringResource(R.string.action_save))
                }
            }
        }
    }

    if (showDatePicker) {
        IsoDatePickerDialog(
            initialIso = date,
            onDismiss = { showDatePicker = false },
            onConfirm = { picked ->
                date = picked
                showDatePicker = false
            }
        )
    }

    if (showTimePicker) {
        SimpleTimePickerDialog(
            initialHour = hour,
            initialMinute = minute,
            onDismiss = { showTimePicker = false },
            onConfirm = { h, m ->
                hour = h
                minute = m
                showTimePicker = false
            }
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AlarmEditorSheet(
    initial: Alarm?,
    defaultNotifyMinutes: Int = 10,
    onDismiss: () -> Unit,
    onSave: (
        existingId: String?,
        label: String,
        hour: Int,
        minute: Int,
        repeatDays: List<Int>,
        active: Boolean,
        gentleChime: Boolean,
        vibrate: Boolean,
        notifyMinutesBefore: Int
    ) -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var label by remember { mutableStateOf(initial?.label.orEmpty()) }
    val timeState = rememberTimePickerState(
        initialHour = initial?.hour?.toInt() ?: 7,
        initialMinute = initial?.minute?.toInt() ?: 0,
        is24Hour = false
    )
    val selectedDays = remember {
        mutableStateListOf<Int>().apply {
            addAll(initial?.repeatDays?.map { it.toInt() }.orEmpty())
        }
    }
    var gentleChime by remember { mutableStateOf(initial?.gentleChime ?: true) }
    var vibrate by remember { mutableStateOf(initial?.vibrate ?: true) }
    var notifyMinutesBefore by remember {
        mutableStateOf(initial?.notifyMinutesBefore?.toInt() ?: defaultNotifyMinutes)
    }

    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = sheetState) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 24.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(
                text = if (initial == null) "New Alarm" else "Edit Alarm",
                style = MaterialTheme.typography.headlineSmall,
                modifier = Modifier.align(Alignment.Start)
            )
            TimePicker(state = timeState)
            OutlinedTextField(
                value = label,
                onValueChange = { if (it.length <= 80) label = it },
                label = { Text("Label (e.g. Morning walk)") },
                singleLine = true,
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("alarm_label_input")
            )
            Column(modifier = Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Repeat days", style = MaterialTheme.typography.labelLarge)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    (1..7).forEach { day ->
                        val active = day in selectedDays
                        Box(
                            modifier = Modifier
                                .size(48.dp)
                                .clip(CircleShape)
                                .background(
                                    if (active) MaterialTheme.colorScheme.tertiary
                                    else MaterialTheme.colorScheme.surfaceContainerHigh
                                )
                                .clickable {
                                    if (active) selectedDays.remove(day) else selectedDays.add(day)
                                },
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = DateHelpers.dayLabel(day.toLong()),
                                style = MaterialTheme.typography.labelLarge,
                                color = if (active) MaterialTheme.colorScheme.onTertiary
                                else MaterialTheme.colorScheme.onSurface
                            )
                        }
                    }
                }
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text("Gentle chime", style = MaterialTheme.typography.titleSmall)
                Switch(checked = gentleChime, onCheckedChange = { gentleChime = it })
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text("Vibrate", style = MaterialTheme.typography.titleSmall)
                Switch(checked = vibrate, onCheckedChange = { vibrate = it })
            }
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = MaterialTheme.colorScheme.surfaceContainerLow,
                modifier = Modifier.fillMaxWidth()
            ) {
                LeadTimeSelector(
                    minutesBefore = notifyMinutesBefore,
                    onSelectMinutes = { notifyMinutesBefore = it },
                    label = "Pre-alarm notification",
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp)
                )
            }
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 18.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedButton(onClick = onDismiss, modifier = Modifier.weight(1f)) {
                    Text(stringResource(R.string.action_cancel))
                }
                Button(
                    onClick = {
                        onSave(
                            initial?.id,
                            label,
                            timeState.hour,
                            timeState.minute,
                            selectedDays.toList().sorted(),
                            true,
                            gentleChime,
                            vibrate,
                            notifyMinutesBefore
                        )
                        onDismiss()
                    },
                    modifier = Modifier
                        .weight(1f)
                        .testTag("save_alarm_button")
                ) {
                    Text(stringResource(R.string.action_save))
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ChecklistEditorSheet(
    initial: ChecklistItem?,
    defaultDueDate: String? = null,
    defaultDailyTask: Boolean = false,
    defaultNotifyMinutes: Int = 10,
    onDismiss: () -> Unit,
    onSave: (
        existingId: String?,
        title: String,
        priority: ChecklistPriority,
        dueDate: String?,
        reminderTime: String?,
        notifyTenMinBefore: Boolean,
        notifyMinutesBefore: Int,
        dailyTask: Boolean,
        pausedDate: String?,
        lastCompletedDate: String?,
        alarmEnabled: Boolean,
        completed: Boolean
    ) -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var title by remember { mutableStateOf(initial?.title.orEmpty()) }
    var priority by remember { mutableStateOf(initial?.priorityEnum ?: ChecklistPriority.NORMAL) }
    var dailyTask by remember { mutableStateOf(initial?.dailyTask ?: defaultDailyTask) }
    var dueDate by remember {
        mutableStateOf(if (initial?.dailyTask ?: defaultDailyTask) null else (initial?.dueDate ?: defaultDueDate))
    }
    var reminderTime by remember { mutableStateOf(initial?.reminderTime) }
    var notifyTenMinBefore by remember { mutableStateOf(initial?.notifyTenMinBefore ?: true) }
    var notifyMinutesBefore by remember {
        mutableStateOf(initial?.notifyMinutesBefore?.toInt() ?: defaultNotifyMinutes)
    }
    var alarmEnabled by remember { mutableStateOf(initial?.alarmEnabled ?: (initial?.reminderTime != null)) }
    var showDatePicker by remember { mutableStateOf(false) }
    var showTimePicker by remember { mutableStateOf(false) }

    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = sheetState) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 24.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Text(
                text = when {
                    initial != null && dailyTask -> "Edit Daily Task"
                    initial != null -> "Edit Task"
                    dailyTask -> "New Daily Task"
                    else -> "New Checklist Task"
                },
                style = MaterialTheme.typography.headlineSmall
            )
            OutlinedTextField(
                value = title,
                onValueChange = { if (it.length <= 160) title = it },
                label = { Text(if (dailyTask) "Daily habit or task" else "Task or test title") },
                singleLine = true,
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("checklist_title_input")
            )
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = MaterialTheme.colorScheme.surfaceContainerLow,
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Repeat,
                        contentDescription = null,
                        tint = if (dailyTask) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(20.dp)
                    )
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Repeat daily", style = MaterialTheme.typography.titleSmall)
                        Text(
                            text = if (dailyTask) "No date needed · appears in Daily tab" else "One-time task grouped by day",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Switch(
                        checked = dailyTask,
                        onCheckedChange = { checked ->
                            dailyTask = checked
                            if (checked) dueDate = null
                        },
                        modifier = Modifier.testTag("checklist_daily_switch")
                    )
                }
            }
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text("Priority", style = MaterialTheme.typography.labelLarge)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    ChecklistPriority.entries.forEach { option ->
                        FilterChip(
                            selected = priority == option,
                            onClick = { priority = option },
                            label = { Text(option.label) }
                        )
                    }
                }
            }
            if (!dailyTask) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    OutlinedButton(
                        onClick = { showDatePicker = true },
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(Icons.Rounded.CalendarToday, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(dueDate?.let { DateHelpers.displayShortDate(it) } ?: "Pick day")
                    }
                    if (dueDate != null) {
                        IconButton(onClick = { dueDate = null }) {
                            Icon(Icons.Rounded.Close, contentDescription = "Clear due date")
                        }
                    }
                }
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                OutlinedButton(
                    onClick = { showTimePicker = true },
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .weight(1f)
                        .testTag("checklist_pick_time_button")
                ) {
                    Icon(Icons.Rounded.Schedule, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(reminderTime?.let { DateHelpers.formatTime12(it) } ?: "Set time for alert & alarm")
                }
                if (reminderTime != null) {
                    IconButton(onClick = {
                        reminderTime = null
                        alarmEnabled = false
                    }) {
                        Icon(Icons.Rounded.Close, contentDescription = "Clear reminder time")
                    }
                }
            }

            if (reminderTime != null) {
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text("Advance notification", style = MaterialTheme.typography.titleSmall)
                                Text(
                                    text = if (notifyTenMinBefore) {
                                        "${DateHelpers.formatLeadTime(notifyMinutesBefore)} ${DateHelpers.formatTime12(reminderTime!!)}"
                                    } else {
                                        "No advance heads-up"
                                    },
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Switch(
                                checked = notifyTenMinBefore,
                                onCheckedChange = { notifyTenMinBefore = it },
                                modifier = Modifier.testTag("checklist_notify_10m_switch")
                            )
                        }
                        if (notifyTenMinBefore) {
                            LeadTimeSelector(
                                minutesBefore = notifyMinutesBefore,
                                onSelectMinutes = { notifyMinutesBefore = it },
                                label = "Notification timing"
                            )
                        }
                        HorizontalDivider()
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text("Ring phone alarm at exact time", style = MaterialTheme.typography.titleSmall)
                                Text(
                                    "Full alarm ring & vibration at ${DateHelpers.formatTime12(reminderTime!!)}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Switch(
                                checked = alarmEnabled,
                                onCheckedChange = { alarmEnabled = it },
                                modifier = Modifier.testTag("checklist_alarm_switch")
                            )
                        }
                    }
                }
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 18.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedButton(onClick = onDismiss, modifier = Modifier.weight(1f)) {
                    Text(stringResource(R.string.action_cancel))
                }
                Button(
                    onClick = {
                        if (title.trim().isNotEmpty()) {
                            onSave(
                                initial?.id,
                                title,
                                priority,
                                if (dailyTask) null else dueDate,
                                reminderTime,
                                notifyTenMinBefore,
                                notifyMinutesBefore,
                                dailyTask,
                                if (dailyTask) initial?.pausedDate else null,
                                if (dailyTask) initial?.lastCompletedDate else null,
                                if (reminderTime != null) alarmEnabled else false,
                                if (dailyTask) false else (initial?.completed ?: false)
                            )
                            onDismiss()
                        }
                    },
                    enabled = title.trim().isNotEmpty(),
                    modifier = Modifier
                        .weight(1f)
                        .testTag("save_checklist_button")
                ) {
                    Text(stringResource(R.string.action_save))
                }
            }
        }
    }

    if (showDatePicker) {
        IsoDatePickerDialog(
            initialIso = dueDate ?: DateHelpers.todayIso(),
            onDismiss = { showDatePicker = false },
            onConfirm = { picked ->
                dueDate = picked
                showDatePicker = false
            }
        )
    }
    if (showTimePicker) {
        val nowCal = Calendar.getInstance().apply { add(Calendar.MINUTE, 15) }
        val (h, m) = if (reminderTime != null) {
            DateHelpers.parseTime24(reminderTime!!)
        } else {
            nowCal.get(Calendar.HOUR_OF_DAY) to nowCal.get(Calendar.MINUTE)
        }
        SimpleTimePickerDialog(
            initialHour = h,
            initialMinute = m,
            onDismiss = { showTimePicker = false },
            onConfirm = { hour, min ->
                reminderTime = DateHelpers.formatTime24(hour, min)
                notifyTenMinBefore = true
                alarmEnabled = true
                showTimePicker = false
            }
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BirthdayEditorSheet(
    initial: Birthday?,
    onDismiss: () -> Unit,
    onSave: (
        existingId: String?,
        personName: String,
        birthMonth: Int,
        birthDay: Int,
        birthYear: Int?,
        relationship: String,
        notes: String,
        notifyHour: Int,
        notifyMinute: Int,
        notifyTwoDaysBefore: Boolean,
        notifyDaysBefore: Int,
        notifyOnDay: Boolean
    ) -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val today = remember { Calendar.getInstance() }
    var personName by remember { mutableStateOf(initial?.personName.orEmpty()) }
    var birthMonth by remember { mutableStateOf(initial?.birthMonth?.toInt() ?: (today.get(Calendar.MONTH) + 1)) }
    var birthDay by remember { mutableStateOf(initial?.birthDay?.toInt() ?: today.get(Calendar.DAY_OF_MONTH)) }
    var birthYearText by remember { mutableStateOf(initial?.birthYear?.toString().orEmpty()) }
    var relationship by remember { mutableStateOf(initial?.relationship.orEmpty()) }
    var notes by remember { mutableStateOf(initial?.notes.orEmpty()) }
    var notifyHour by remember { mutableStateOf(initial?.notifyHour?.toInt() ?: 8) }
    var notifyMinute by remember { mutableStateOf(initial?.notifyMinute?.toInt() ?: 0) }
    var notifyTwoDaysBefore by remember { mutableStateOf(initial?.notifyTwoDaysBefore ?: true) }
    var notifyDaysBefore by remember { mutableStateOf(initial?.notifyDaysBefore?.toInt() ?: 2) }
    var notifyOnDay by remember { mutableStateOf(initial?.notifyOnDay ?: true) }
    var showDatePicker by remember { mutableStateOf(false) }
    var showTimePicker by remember { mutableStateOf(false) }

    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = sheetState) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 24.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Text(
                text = if (initial == null) "Add Birthday" else "Edit Birthday",
                style = MaterialTheme.typography.headlineSmall
            )
            OutlinedTextField(
                value = personName,
                onValueChange = { if (it.length <= 100) personName = it },
                label = { Text("Person's name") },
                singleLine = true,
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("birthday_name_input")
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedButton(
                    onClick = { showDatePicker = true },
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.weight(1.3f)
                ) {
                    Icon(Icons.Rounded.CalendarToday, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(DateHelpers.displayMonthDay(birthMonth, birthDay))
                }
                OutlinedTextField(
                    value = birthYearText,
                    onValueChange = { if (it.length <= 4 && it.all(Char::isDigit)) birthYearText = it },
                    label = { Text("Year") },
                    placeholder = { Text("Opt.") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.weight(0.9f)
                )
            }

            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text("Relationship", style = MaterialTheme.typography.labelLarge)
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    RELATIONSHIP_PRESETS.forEach { rel ->
                        FilterChip(
                            selected = relationship.equals(rel, ignoreCase = true),
                            onClick = { relationship = if (relationship == rel) "" else rel },
                            label = { Text(rel) }
                        )
                    }
                }
            }

            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text("Notification time", style = MaterialTheme.typography.labelLarge)
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    FilterChip(
                        selected = notifyHour == 7 && notifyMinute == 0,
                        onClick = {
                            notifyHour = 7
                            notifyMinute = 0
                        },
                        label = { Text("7:00 AM") },
                        modifier = Modifier.testTag("birthday_time_7am")
                    )
                    FilterChip(
                        selected = notifyHour == 8 && notifyMinute == 0,
                        onClick = {
                            notifyHour = 8
                            notifyMinute = 0
                        },
                        label = { Text("8:00 AM") },
                        modifier = Modifier.testTag("birthday_time_8am")
                    )
                    FilterChip(
                        selected = !(notifyMinute == 0 && (notifyHour == 7 || notifyHour == 8)),
                        onClick = { showTimePicker = true },
                        label = {
                            Text(
                                if (notifyMinute == 0 && (notifyHour == 7 || notifyHour == 8)) {
                                    "Custom"
                                } else {
                                    DateHelpers.formatTime12(notifyHour, notifyMinute)
                                }
                            )
                        },
                        modifier = Modifier.testTag("birthday_time_custom")
                    )
                }
            }

            Surface(
                shape = RoundedCornerShape(16.dp),
                color = MaterialTheme.colorScheme.surfaceContainerLow,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Advance notification", style = MaterialTheme.typography.titleSmall)
                            Text(
                                text = if (notifyTwoDaysBefore) {
                                    if (notifyDaysBefore == 1) "1 day before" else "$notifyDaysBefore days before"
                                } else {
                                    "Disabled"
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Switch(checked = notifyTwoDaysBefore, onCheckedChange = { notifyTwoDaysBefore = it })
                    }
                    if (notifyTwoDaysBefore) {
                        Row(
                            modifier = Modifier.horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            listOf(1, 2, 3, 7).forEach { days ->
                                FilterChip(
                                    selected = notifyDaysBefore == days,
                                    onClick = { notifyDaysBefore = days },
                                    label = { Text("${days}d before") },
                                    modifier = Modifier.testTag("birthday_days_before_$days")
                                )
                            }
                        }
                    }
                    HorizontalDivider()
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text("Notify on the birthday", style = MaterialTheme.typography.titleSmall)
                        Switch(checked = notifyOnDay, onCheckedChange = { notifyOnDay = it })
                    }
                }
            }

            OutlinedTextField(
                value = notes,
                onValueChange = { if (it.length <= 300) notes = it },
                label = { Text("Gift ideas or notes (optional)") },
                minLines = 2,
                maxLines = 3,
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier.fillMaxWidth()
            )

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 18.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedButton(onClick = onDismiss, modifier = Modifier.weight(1f)) {
                    Text(stringResource(R.string.action_cancel))
                }
                Button(
                    onClick = {
                        if (personName.trim().isNotEmpty()) {
                            val parsedYear = birthYearText.toIntOrNull()?.takeIf { it in 1900..2100 }
                            onSave(
                                initial?.id,
                                personName,
                                birthMonth,
                                birthDay,
                                parsedYear,
                                relationship,
                                notes,
                                notifyHour,
                                notifyMinute,
                                notifyTwoDaysBefore,
                                notifyDaysBefore,
                                notifyOnDay
                            )
                            onDismiss()
                        }
                    },
                    enabled = personName.trim().isNotEmpty(),
                    modifier = Modifier
                        .weight(1f)
                        .testTag("save_birthday_button")
                ) {
                    Text(stringResource(R.string.action_save))
                }
            }
        }
    }

    if (showDatePicker) {
        val seedIso = String.format(java.util.Locale.US, "%04d-%02d-%02d", today.get(Calendar.YEAR), birthMonth, birthDay)
        IsoDatePickerDialog(
            initialIso = seedIso,
            onDismiss = { showDatePicker = false },
            onConfirm = { iso ->
                val cal = DateHelpers.parseIso(iso)
                birthMonth = cal.get(Calendar.MONTH) + 1
                birthDay = cal.get(Calendar.DAY_OF_MONTH)
                showDatePicker = false
            }
        )
    }

    if (showTimePicker) {
        SimpleTimePickerDialog(
            initialHour = notifyHour,
            initialMinute = notifyMinute,
            onDismiss = { showTimePicker = false },
            onConfirm = { h, m ->
                notifyHour = h
                notifyMinute = m
                showTimePicker = false
            }
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AccountSheet(
    displayName: String,
    email: String,
    isDarkMode: Boolean,
    onToggleDarkMode: (Boolean) -> Unit,
    defaultNotifyMinutes: Int,
    onChangeDefaultNotifyMinutes: (Int) -> Unit,
    hasNotificationPermission: Boolean,
    hasExactAlarmPermission: Boolean,
    onRequestNotifications: () -> Unit,
    onRequestExactAlarms: () -> Unit,
    onSendTestNotification: () -> Unit,
    onSignOut: () -> Unit,
    onDismiss: () -> Unit
) {
    ModalBottomSheet(onDismissRequest = onDismiss) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 24.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                Surface(
                    shape = CircleShape,
                    color = MaterialTheme.colorScheme.primaryContainer,
                    modifier = Modifier.size(48.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Text(
                            text = displayName.firstOrNull()?.uppercase() ?: "M",
                            style = MaterialTheme.typography.titleLarge,
                            color = MaterialTheme.colorScheme.onPrimaryContainer
                        )
                    }
                }
                Column {
                    Text(displayName.ifBlank { "My Days Member" }, style = MaterialTheme.typography.titleMedium)
                    Text(
                        text = email,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(
                    imageVector = Icons.Rounded.CloudDone,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.secondary,
                    modifier = Modifier.size(18.dp)
                )
                Text(
                    text = "Synced privately with Firebase Cloud",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            HorizontalDivider()

            // Theme toggle switch
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = MaterialTheme.colorScheme.surfaceContainerLow,
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Icon(
                        imageVector = if (isDarkMode) Icons.Rounded.DarkMode else Icons.Rounded.LightMode,
                        contentDescription = null,
                        tint = if (isDarkMode) MaterialTheme.colorScheme.tertiary else MaterialTheme.colorScheme.primary
                    )
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Dark mode", style = MaterialTheme.typography.titleSmall)
                        Text(
                            text = if (isDarkMode) "Warm evening espresso" else "Sunlit linen daylight",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Switch(
                        checked = isDarkMode,
                        onCheckedChange = onToggleDarkMode,
                        modifier = Modifier.testTag("settings_dark_mode_switch")
                    )
                }
            }

            // Default notification lead time
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = MaterialTheme.colorScheme.surfaceContainerLow,
                modifier = Modifier.fillMaxWidth()
            ) {
                LeadTimeSelector(
                    minutesBefore = defaultNotifyMinutes,
                    onSelectMinutes = onChangeDefaultNotifyMinutes,
                    label = "Default alert timing",
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp)
                )
            }

            if (!hasExactAlarmPermission) {
                OutlinedButton(
                    onClick = onRequestExactAlarms,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("settings_exact_alarm_button")
                ) {
                    Icon(Icons.Rounded.Alarm, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text("Allow exact phone alarms")
                }
            }

            OutlinedButton(
                onClick = {
                    if (hasNotificationPermission) {
                        onSendTestNotification()
                    } else {
                        onRequestNotifications()
                    }
                },
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("test_notification_button")
            ) {
                Icon(Icons.Rounded.NotificationsActive, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text(
                    text = if (hasNotificationPermission) {
                        stringResource(R.string.action_test_alert)
                    } else {
                        stringResource(R.string.notif_permission_title)
                    }
                )
            }

            Button(
                onClick = {
                    onDismiss()
                    onSignOut()
                },
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 18.dp)
                    .testTag("sign_out_button")
            ) {
                Icon(Icons.Rounded.Logout, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text(stringResource(R.string.action_sign_out))
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun IsoDatePickerDialog(
    initialIso: String,
    onDismiss: () -> Unit,
    onConfirm: (String) -> Unit
) {
    val utcCal = Calendar.getInstance(TimeZone.getTimeZone("UTC")).apply {
        val local = DateHelpers.parseIso(initialIso)
        set(local.get(Calendar.YEAR), local.get(Calendar.MONTH), local.get(Calendar.DAY_OF_MONTH), 12, 0, 0)
    }
    val pickerState = rememberDatePickerState(initialSelectedDateMillis = utcCal.timeInMillis)
    DatePickerDialog(
        onDismissRequest = onDismiss,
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
                    onConfirm(DateHelpers.formatIso(localCal))
                } else {
                    onDismiss()
                }
            }) {
                Text("OK")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.action_cancel))
            }
        }
    ) {
        DatePicker(state = pickerState)
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun SimpleTimePickerDialog(
    initialHour: Int,
    initialMinute: Int,
    onDismiss: () -> Unit,
    onConfirm: (Int, Int) -> Unit
) {
    val state = rememberTimePickerState(
        initialHour = initialHour,
        initialMinute = initialMinute,
        is24Hour = false
    )
    Dialog(onDismissRequest = onDismiss) {
        Surface(
            shape = RoundedCornerShape(24.dp),
            color = MaterialTheme.colorScheme.surfaceContainerHigh
        ) {
            Column(
                modifier = Modifier.padding(20.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text("Select time", style = MaterialTheme.typography.titleMedium)
                TimePicker(state = state)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End
                ) {
                    TextButton(onClick = onDismiss) { Text(stringResource(R.string.action_cancel)) }
                    TextButton(onClick = { onConfirm(state.hour, state.minute) }) { Text("OK") }
                }
            }
        }
    }
}
