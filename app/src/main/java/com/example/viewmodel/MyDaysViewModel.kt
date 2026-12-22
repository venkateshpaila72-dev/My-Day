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
    private val alarmScheduler: AlarmScheduler
) : ViewModel() {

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
        vibrate: Boolean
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
                vibrate = vibrate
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
                alarmEnabled = alarmEnabled,
                completed = completed
            ).onSuccess {
                val msg = when {
                    reminderTime != null && alarmEnabled && notifyTenMinBefore ->
                        "Saved · alert 10m before & alarm at ${DateHelpers.formatTime12(reminderTime)}"
                    reminderTime != null && alarmEnabled ->
                        "Saved · alarm set for ${DateHelpers.formatTime12(reminderTime)}"
                    reminderTime != null ->
                        "Saved · reminder at ${DateHelpers.formatTime12(reminderTime)}"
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
        viewModelScope.launch {
            repository.toggleChecklistCompleted(currentUserId, item.id, !item.completed)
                .onFailure { _messages.tryEmit(it.message ?: "Couldn't update task.") }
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
