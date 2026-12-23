package com.example.viewmodel

import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.Alarm
import com.example.data.Birthday
import com.example.data.ChecklistItem
import com.example.data.ChecklistPriority
import com.example.data.DateHelpers
import com.example.data.MyDaysRepository
import com.example.data.Reminder
import com.example.data.ReminderCategory
import com.example.data.UiState
import com.example.notifications.AlarmScheduler
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

enum class ChecklistFilter(val label: String) {
    ALL("All"),
    OPEN("Open"),
    DONE("Done")
}

class MyDaysViewModel(
    private val repository: MyDaysRepository,
    private val currentUserId: String,
    private val alarmScheduler: AlarmScheduler,
    private val displayName: String = "",
    private val email: String = ""
) : ViewModel() {

    init {
        viewModelScope.launch {
            repository.ensureUserProfile(currentUserId, displayName, email)
        }
    }

    private val _selectedDate = MutableStateFlow(DateHelpers.todayIso())
    val selectedDate: StateFlow<String> = _selectedDate.asStateFlow()

    private val _checklistFilter = MutableStateFlow(ChecklistFilter.ALL)
    val checklistFilter: StateFlow<ChecklistFilter> = _checklistFilter.asStateFlow()

    private val _messages = MutableSharedFlow<String>(extraBufferCapacity = 4)
    val messages: SharedFlow<String> = _messages.asSharedFlow()

    val remindersState: StateFlow<UiState<List<Reminder>>> =
        repository.observeReminders(currentUserId)
            .onEach { list -> list.forEach { alarmScheduler.syncReminder(it) } }
            .map<List<Reminder>, UiState<List<Reminder>>> { UiState.Success(it) }
            .catch { error ->
                val firestoreError = generateSequence(error) { it.cause }
                    .filterIsInstance<FirebaseFirestoreException>()
                    .firstOrNull()
                if (firestoreError == null && error is CancellationException) throw error
                val root = firestoreError ?: error
                Log.w(TAG, "Error observing reminders", root)
                emit(UiState.Error(root.message ?: "Unable to sync reminders."))
            }
            .stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS),
                initialValue = UiState.Loading
            )

    val alarmsState: StateFlow<UiState<List<Alarm>>> =
        repository.observeAlarms(currentUserId)
            .onEach { list -> list.forEach { alarmScheduler.syncAlarm(it) } }
            .map<List<Alarm>, UiState<List<Alarm>>> { UiState.Success(it) }
            .catch { error ->
                val firestoreError = generateSequence(error) { it.cause }
                    .filterIsInstance<FirebaseFirestoreException>()
                    .firstOrNull()
                if (firestoreError == null && error is CancellationException) throw error
                val root = firestoreError ?: error
                Log.w(TAG, "Error observing alarms", root)
                emit(UiState.Error(root.message ?: "Unable to sync alarms."))
            }
            .stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS),
                initialValue = UiState.Loading
            )

    val checklistState: StateFlow<UiState<List<ChecklistItem>>> =
        repository.observeChecklist(currentUserId)
            .onEach { list -> list.forEach { alarmScheduler.syncChecklistItem(it) } }
            .map<List<ChecklistItem>, UiState<List<ChecklistItem>>> { UiState.Success(it) }
            .catch { error ->
                val firestoreError = generateSequence(error) { it.cause }
                    .filterIsInstance<FirebaseFirestoreException>()
                    .firstOrNull()
                if (firestoreError == null && error is CancellationException) throw error
                val root = firestoreError ?: error
                Log.w(TAG, "Error observing checklist", root)
                emit(UiState.Error(root.message ?: "Unable to sync checklist."))
            }
            .stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS),
                initialValue = UiState.Loading
            )

    val birthdaysState: StateFlow<UiState<List<Birthday>>> =
        repository.observeBirthdays(currentUserId)
            .onEach { list -> list.forEach { alarmScheduler.syncBirthday(it) } }
            .map<List<Birthday>, UiState<List<Birthday>>> { UiState.Success(it) }
            .catch { error ->
                val firestoreError = generateSequence(error) { it.cause }
                    .filterIsInstance<FirebaseFirestoreException>()
                    .firstOrNull()
                if (firestoreError == null && error is CancellationException) throw error
                val root = firestoreError ?: error
                Log.w(TAG, "Error observing birthdays", root)
                emit(UiState.Error(root.message ?: "Unable to sync birthdays."))
            }
            .stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS),
                initialValue = UiState.Loading
            )

    fun selectDate(isoDate: String) {
        if (DateHelpers.isValidIsoDate(isoDate)) {
            _selectedDate.value = isoDate
        }
    }

    fun shiftWeek(deltaDays: Int) {
        _selectedDate.value = DateHelpers.addDays(_selectedDate.value, deltaDays)
    }

    fun setChecklistFilter(filter: ChecklistFilter) {
        _checklistFilter.value = filter
    }

    fun saveReminder(
        existingId: String?,
        title: String,
        date: String,
        time: String,
        notes: String,
        category: ReminderCategory,
        notificationEnabled: Boolean,
        notifyMinutesBefore: Int = 10,
        completed: Boolean = false
    ) {
        viewModelScope.launch {
            repository.saveReminder(
                userId = currentUserId,
                existingId = existingId,
                title = title,
                date = date,
                time = time,
                notes = notes,
                category = category,
                notificationEnabled = notificationEnabled,
                notifyMinutesBefore = notifyMinutesBefore,
                completed = completed
            ).onFailure {
                _messages.tryEmit(it.message ?: "Couldn't save reminder.")
            }.onSuccess {
                _selectedDate.value = date
                _messages.tryEmit(if (existingId == null) "Reminder added" else "Reminder updated")
            }
        }
    }

    fun toggleReminderCompleted(reminder: Reminder) {
        viewModelScope.launch {
            repository.toggleReminderCompleted(currentUserId, reminder.id, !reminder.completed)
                .onFailure { _messages.tryEmit(it.message ?: "Couldn't update reminder.") }
        }
    }

    fun deleteReminder(reminderId: String) {
        viewModelScope.launch {
            alarmScheduler.cancelReminder(reminderId)
            repository.deleteReminder(currentUserId, reminderId)
                .onSuccess { _messages.tryEmit("Reminder removed") }
                .onFailure { _messages.tryEmit(it.message ?: "Couldn't delete reminder.") }
        }
    }

    fun saveAlarm(
        existingId: String?,
        label: String,
        hour: Int,
        minute: Int,
        repeatDays: List<Int>,
        active: Boolean,
        gentleChime: Boolean,
        vibrate: Boolean,
        notifyMinutesBefore: Int = 10
    ) {
        viewModelScope.launch {
            repository.saveAlarm(
                userId = currentUserId,
                existingId = existingId,
                label = label,
                hour = hour,
                minute = minute,
                repeatDays = repeatDays,
                active = active,
                gentleChime = gentleChime,
                vibrate = vibrate,
                notifyMinutesBefore = notifyMinutesBefore
            ).onSuccess {
                _messages.tryEmit(if (existingId == null) "Alarm set" else "Alarm updated")
            }.onFailure {
                _messages.tryEmit(it.message ?: "Couldn't save alarm.")
            }
        }
    }

    fun toggleAlarmActive(alarm: Alarm) {
        viewModelScope.launch {
            repository.toggleAlarmActive(currentUserId, alarm.id, !alarm.active)
                .onFailure { _messages.tryEmit(it.message ?: "Couldn't update alarm.") }
        }
    }

    fun deleteAlarm(alarmId: String) {
        viewModelScope.launch {
            alarmScheduler.cancelAlarm(alarmId)
            repository.deleteAlarm(currentUserId, alarmId)
                .onSuccess { _messages.tryEmit("Alarm removed") }
                .onFailure { _messages.tryEmit(it.message ?: "Couldn't delete alarm.") }
        }
    }

    fun saveChecklistItem(
        existingId: String?,
        title: String,
        priority: ChecklistPriority,
        dueDate: String?,
        reminderTime: String?,
        notifyTenMinBefore: Boolean = true,
        notifyMinutesBefore: Int = 10,
        dailyTask: Boolean = false,
        pausedDate: String? = null,
        lastCompletedDate: String? = null,
        alarmEnabled: Boolean = false,
        completed: Boolean = false
    ) {
        viewModelScope.launch {
            repository.saveChecklistItem(
                userId = currentUserId,
                existingId = existingId,
                title = title,
                priority = priority,
                dueDate = dueDate,
                reminderTime = reminderTime,
                notifyTenMinBefore = notifyTenMinBefore,
                notifyMinutesBefore = notifyMinutesBefore,
                dailyTask = dailyTask,
                pausedDate = pausedDate,
                lastCompletedDate = lastCompletedDate,
                alarmEnabled = alarmEnabled,
                completed = completed
            ).onSuccess {
                val leadText = if (notifyMinutesBefore > 0) DateHelpers.formatLeadTime(notifyMinutesBefore) else null
                val prefix = if (dailyTask) "Daily task saved" else "Saved"
                val msg = when {
                    reminderTime != null && alarmEnabled && notifyTenMinBefore && leadText != null ->
                        "$prefix · $leadText & alarm at ${DateHelpers.formatTime12(reminderTime)}"
                    reminderTime != null && alarmEnabled ->
                        "$prefix · alarm at ${DateHelpers.formatTime12(reminderTime)}"
                    reminderTime != null ->
                        "$prefix · alert at ${DateHelpers.formatTime12(reminderTime)}"
                    dailyTask -> if (existingId == null) "Daily task added" else "Daily task updated"
                    existingId == null -> "Task added"
                    else -> "Task updated"
                }
                _messages.tryEmit(msg)
            }.onFailure {
                _messages.tryEmit(it.message ?: "Couldn't save task.")
            }
        }
    }

    fun toggleChecklistCompleted(item: ChecklistItem) {
        val todayIso = DateHelpers.todayIso()
        viewModelScope.launch {
            if (item.dailyTask) {
                val newDate = if (item.lastCompletedDate == todayIso) null else todayIso
                repository.markDailyTaskCompletedDate(currentUserId, item.id, newDate)
                    .onFailure { _messages.tryEmit(it.message ?: "Couldn't update daily task.") }
            } else {
                repository.toggleChecklistCompleted(currentUserId, item.id, !item.completed)
                    .onFailure { _messages.tryEmit(it.message ?: "Couldn't update task.") }
            }
        }
    }

    fun toggleDailyPausedToday(item: ChecklistItem) {
        if (!item.dailyTask) return
        val todayIso = DateHelpers.todayIso()
        val pausing = item.pausedDate != todayIso
        viewModelScope.launch {
            repository.setDailyTaskPausedDate(
                userId = currentUserId,
                itemId = item.id,
                pausedDate = if (pausing) todayIso else null
            ).onSuccess {
                _messages.tryEmit(
                    if (pausing) "Alarm stopped for today · resumes tomorrow"
                    else "Daily alarm resumed for today"
                )
            }.onFailure {
                _messages.tryEmit(it.message ?: "Couldn't update daily task.")
            }
        }
    }

    fun deleteChecklistItem(itemId: String) {
        viewModelScope.launch {
            alarmScheduler.cancelChecklistItem(itemId)
            repository.deleteChecklistItem(currentUserId, itemId)
                .onSuccess { _messages.tryEmit("Task removed") }
                .onFailure { _messages.tryEmit(it.message ?: "Couldn't delete task.") }
        }
    }

    fun saveBirthday(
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
        notifyDaysBefore: Int = 2,
        notifyOnDay: Boolean
    ) {
        viewModelScope.launch {
            repository.saveBirthday(
                userId = currentUserId,
                existingId = existingId,
                personName = personName,
                birthMonth = birthMonth,
                birthDay = birthDay,
                birthYear = birthYear,
                relationship = relationship,
                notes = notes,
                notifyHour = notifyHour,
                notifyMinute = notifyMinute,
                notifyTwoDaysBefore = notifyTwoDaysBefore,
                notifyDaysBefore = notifyDaysBefore,
                notifyOnDay = notifyOnDay
            ).onSuccess {
                val notifyText = DateHelpers.formatTime12(notifyHour, notifyMinute)
                _messages.tryEmit(
                    if (existingId == null) "Birthday saved · alerts at $notifyText" else "Birthday updated"
                )
            }.onFailure {
                _messages.tryEmit(it.message ?: "Couldn't save birthday.")
            }
        }
    }

    fun deleteBirthday(birthdayId: String) {
        viewModelScope.launch {
            alarmScheduler.cancelBirthday(birthdayId)
            repository.deleteBirthday(currentUserId, birthdayId)
                .onSuccess { _messages.tryEmit("Birthday removed") }
                .onFailure { _messages.tryEmit(it.message ?: "Couldn't delete birthday.") }
        }
    }

    private companion object {
        const val TAG = "MyDaysVM"
        const val STOP_TIMEOUT_MS = 5000L
    }
}
