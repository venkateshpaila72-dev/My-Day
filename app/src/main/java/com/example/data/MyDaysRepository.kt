package com.example.data

import android.content.Context
import com.example.R
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await

class MyDaysRepository(
    private val db: FirebaseFirestore,
    private val auth: FirebaseAuth = Firebase.auth
) {
    constructor(context: Context) : this(
        FirebaseFirestore.getInstance(
            context.applicationContext.getString(R.string.firestore_database_id)
        )
    )

    private fun requireUserId(expectedUid: String? = null): String {
        val uid = auth.currentUser?.uid
            ?: throw IllegalStateException("Please sign in with Google before saving changes.")
        if (expectedUid != null) {
            check(uid == expectedUid) { "Account changed; refusing cross-user access." }
        }
        return uid
    }

    private fun userDocument(uid: String) =
        db.collection("users").document(uid)

    suspend fun ensureUserProfile(
        userId: String,
        displayName: String,
        email: String
    ): Result<Unit> {
        val docPath = "users/$userId"
        return try {
            val uid = requireUserId(userId)
            val cleanName = displayName.trim().take(120)
            val cleanEmail = email.trim().take(160)
            val docRef = userDocument(uid)
            val snapshot = docRef.get().await()
            if (!snapshot.exists()) {
                docRef.set(
                    mapOf(
                        "userId" to uid,
                        "displayName" to cleanName,
                        "email" to cleanEmail,
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            } else {
                docRef.update(
                    mapOf(
                        "displayName" to cleanName,
                        "email" to cleanEmail,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, docPath)
            Result.failure(e)
        }
    }

    private fun remindersCollection(uid: String) =
        userDocument(uid).collection("reminders")

    private fun alarmsCollection(uid: String) =
        db.collection("users").document(uid).collection("alarms")

    private fun checklistCollection(uid: String) =
        db.collection("users").document(uid).collection("checklist")

    private fun birthdaysCollection(uid: String) =
        db.collection("users").document(uid).collection("birthdays")

    private fun <T> Flow<T>.logAndRethrow(uid: String, operation: OperationType, path: String): Flow<T> =
        catch { error ->
            val firestoreError = generateSequence(error) { it.cause }
                .filterIsInstance<FirebaseFirestoreException>()
                .firstOrNull()
            if (firestoreError == null && error is CancellationException) throw error
            val toLog = firestoreError ?: (error as? Exception)
            if (toLog != null && auth.currentUser?.uid == uid) {
                handleFirestoreError(toLog, operation, path)
            }
            throw error
        }

    fun observeReminders(userId: String): Flow<List<Reminder>> = flow {
        val uid = requireUserId(userId)
        val path = "users/$uid/reminders"
        emitAll(
            remindersCollection(uid)
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(
                        Reminder::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    ).sortedWith(compareBy<Reminder>({ it.date }, { it.time }, { it.completed }))
                }
                .logAndRethrow(uid, OperationType.LIST, path)
        )
    }

    fun observeAlarms(userId: String): Flow<List<Alarm>> = flow {
        val uid = requireUserId(userId)
        val path = "users/$uid/alarms"
        emitAll(
            alarmsCollection(uid)
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(
                        Alarm::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    ).sortedWith(compareBy<Alarm>({ it.hour }, { it.minute }))
                }
                .logAndRethrow(uid, OperationType.LIST, path)
        )
    }

    fun observeChecklist(userId: String): Flow<List<ChecklistItem>> = flow {
        val uid = requireUserId(userId)
        val path = "users/$uid/checklist"
        emitAll(
            checklistCollection(uid)
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(
                        ChecklistItem::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    ).sortedWith(
                        compareBy<ChecklistItem>(
                            { it.completed },
                            { it.dueDate ?: "9999-12-31" },
                            { it.reminderTime ?: "99:99" },
                            { priorityRank(it.priorityEnum) }
                        )
                    )
                }
                .logAndRethrow(uid, OperationType.LIST, path)
        )
    }

    fun observeBirthdays(userId: String): Flow<List<Birthday>> = flow {
        val uid = requireUserId(userId)
        val path = "users/$uid/birthdays"
        emitAll(
            birthdaysCollection(uid)
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(
                        Birthday::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    ).sortedBy {
                        TriggerMath.daysUntilNextBirthday(it.birthMonth.toInt(), it.birthDay.toInt())
                    }
                }
                .logAndRethrow(uid, OperationType.LIST, path)
        )
    }

    private fun priorityRank(priority: ChecklistPriority): Int = when (priority) {
        ChecklistPriority.HIGH -> 0
        ChecklistPriority.NORMAL -> 1
        ChecklistPriority.LOW -> 2
    }

    // ---- REMINDERS ----

    suspend fun saveReminder(
        userId: String,
        existingId: String?,
        title: String,
        date: String,
        time: String,
        notes: String,
        category: ReminderCategory,
        notificationEnabled: Boolean,
        notifyMinutesBefore: Int = 10,
        completed: Boolean = false
    ): Result<String> {
        var docPath = "users/$userId/reminders"
        return try {
            val uid = requireUserId(userId)
            val cleanTitle = title.trim()
            val cleanNotes = notes.trim()
            val cleanLead = notifyMinutesBefore.coerceIn(0, 1440).toLong()
            require(cleanTitle.length in 1..120) { "Title must be between 1 and 120 characters." }
            require(DateHelpers.isValidIsoDate(date)) { "Choose a valid date." }
            require(DateHelpers.isValidTime24(time)) { "Choose a valid time." }
            require(cleanNotes.length <= 500) { "Notes must be 500 characters or fewer." }

            if (existingId.isNullOrBlank()) {
                val docRef = remindersCollection(uid).document()
                docPath = docRef.path
                val payload = mapOf(
                    "userId" to uid,
                    "title" to cleanTitle,
                    "date" to date,
                    "time" to time,
                    "notes" to cleanNotes,
                    "category" to category.name,
                    "notificationEnabled" to notificationEnabled,
                    "notifyMinutesBefore" to cleanLead,
                    "completed" to completed,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                docRef.set(payload).await()
                Result.success(docRef.id)
            } else {
                val docRef = remindersCollection(uid).document(existingId)
                docPath = docRef.path
                docRef.update(
                    mapOf(
                        "title" to cleanTitle,
                        "date" to date,
                        "time" to time,
                        "notes" to cleanNotes,
                        "category" to category.name,
                        "notificationEnabled" to notificationEnabled,
                        "notifyMinutesBefore" to cleanLead,
                        "completed" to completed,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
                Result.success(existingId)
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            val op = if (existingId.isNullOrBlank()) OperationType.CREATE else OperationType.UPDATE
            handleFirestoreError(e, op, docPath)
            Result.failure(e)
        }
    }

    suspend fun toggleReminderCompleted(userId: String, reminderId: String, completed: Boolean): Result<Unit> {
        var docPath = "users/$userId/reminders/$reminderId"
        return try {
            val uid = requireUserId(userId)
            require(reminderId.isNotBlank()) { "Reminder ID cannot be blank." }
            val docRef = remindersCollection(uid).document(reminderId)
            docPath = docRef.path
            docRef.update(
                mapOf(
                    "completed" to completed,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun deleteReminder(userId: String, reminderId: String): Result<Unit> {
        var docPath = "users/$userId/reminders/$reminderId"
        return try {
            val uid = requireUserId(userId)
            require(reminderId.isNotBlank()) { "Reminder ID cannot be blank." }
            val docRef = remindersCollection(uid).document(reminderId)
            docPath = docRef.path
            docRef.delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, docPath)
            Result.failure(e)
        }
    }

    // ---- ALARMS ----

    suspend fun saveAlarm(
        userId: String,
        existingId: String?,
        label: String,
        hour: Int,
        minute: Int,
        repeatDays: List<Int>,
        active: Boolean,
        gentleChime: Boolean,
        vibrate: Boolean,
        notifyMinutesBefore: Int = 10
    ): Result<String> {
        var docPath = "users/$userId/alarms"
        return try {
            val uid = requireUserId(userId)
            val cleanLabel = label.trim()
            val cleanDays = repeatDays.filter { it in 1..7 }.distinct().sorted().map { it.toLong() }
            val cleanLead = notifyMinutesBefore.coerceIn(0, 1440).toLong()
            require(cleanLabel.length <= 80) { "Label must be 80 characters or fewer." }
            require(hour in 0..23) { "Hour must be between 0 and 23." }
            require(minute in 0..59) { "Minute must be between 0 and 59." }
            require(cleanDays.size <= 7) { "Repeat days cannot exceed 7." }

            if (existingId.isNullOrBlank()) {
                val docRef = alarmsCollection(uid).document()
                docPath = docRef.path
                val payload = mapOf(
                    "userId" to uid,
                    "label" to cleanLabel,
                    "hour" to hour.toLong(),
                    "minute" to minute.toLong(),
                    "repeatDays" to cleanDays,
                    "active" to active,
                    "gentleChime" to gentleChime,
                    "vibrate" to vibrate,
                    "notifyMinutesBefore" to cleanLead,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                docRef.set(payload).await()
                Result.success(docRef.id)
            } else {
                val docRef = alarmsCollection(uid).document(existingId)
                docPath = docRef.path
                docRef.update(
                    mapOf(
                        "label" to cleanLabel,
                        "hour" to hour.toLong(),
                        "minute" to minute.toLong(),
                        "repeatDays" to cleanDays,
                        "active" to active,
                        "gentleChime" to gentleChime,
                        "vibrate" to vibrate,
                        "notifyMinutesBefore" to cleanLead,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
                Result.success(existingId)
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            val op = if (existingId.isNullOrBlank()) OperationType.CREATE else OperationType.UPDATE
            handleFirestoreError(e, op, docPath)
            Result.failure(e)
        }
    }

    suspend fun toggleAlarmActive(userId: String, alarmId: String, active: Boolean): Result<Unit> {
        var docPath = "users/$userId/alarms/$alarmId"
        return try {
            val uid = requireUserId(userId)
            require(alarmId.isNotBlank()) { "Alarm ID cannot be blank." }
            val docRef = alarmsCollection(uid).document(alarmId)
            docPath = docRef.path
            docRef.update(
                mapOf(
                    "active" to active,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun deleteAlarm(userId: String, alarmId: String): Result<Unit> {
        var docPath = "users/$userId/alarms/$alarmId"
        return try {
            val uid = requireUserId(userId)
            require(alarmId.isNotBlank()) { "Alarm ID cannot be blank." }
            val docRef = alarmsCollection(uid).document(alarmId)
            docPath = docRef.path
            docRef.delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, docPath)
            Result.failure(e)
        }
    }

    // ---- CHECKLIST ----

    suspend fun saveChecklistItem(
        userId: String,
        existingId: String?,
        title: String,
        priority: ChecklistPriority,
        dueDate: String?,
        reminderTime: String?,
        notifyTenMinBefore: Boolean,
        notifyMinutesBefore: Int = 10,
        dailyTask: Boolean = false,
        pausedDate: String? = null,
        lastCompletedDate: String? = null,
        alarmEnabled: Boolean,
        completed: Boolean = false
    ): Result<String> {
        var docPath = "users/$userId/checklist"
        return try {
            val uid = requireUserId(userId)
            val cleanTitle = title.trim()
            val cleanDue = if (dailyTask) null else dueDate?.trim()?.takeIf { it.isNotEmpty() }
            val cleanTime = reminderTime?.trim()?.takeIf { it.isNotEmpty() }
            val cleanLead = notifyMinutesBefore.coerceIn(0, 1440).toLong()
            val cleanPaused = if (dailyTask) pausedDate?.trim()?.takeIf { it.isNotEmpty() } else null
            val cleanLastDone = if (dailyTask) lastCompletedDate?.trim()?.takeIf { it.isNotEmpty() } else null
            require(cleanTitle.length in 1..160) { "Task must be between 1 and 160 characters." }
            if (cleanDue != null) require(DateHelpers.isValidIsoDate(cleanDue)) { "Invalid due date." }
            if (cleanTime != null) require(DateHelpers.isValidTime24(cleanTime)) { "Invalid reminder time." }
            if (cleanPaused != null) require(DateHelpers.isValidIsoDate(cleanPaused)) { "Invalid paused date." }
            if (cleanLastDone != null) require(DateHelpers.isValidIsoDate(cleanLastDone)) { "Invalid completed date." }

            if (existingId.isNullOrBlank()) {
                val docRef = checklistCollection(uid).document()
                docPath = docRef.path
                val payload = mutableMapOf<String, Any?>(
                    "userId" to uid,
                    "title" to cleanTitle,
                    "priority" to priority.name,
                    "dueDate" to cleanDue,
                    "reminderTime" to cleanTime,
                    "notifyTenMinBefore" to (notifyTenMinBefore && cleanLead > 0L),
                    "notifyMinutesBefore" to cleanLead,
                    "dailyTask" to dailyTask,
                    "pausedDate" to cleanPaused,
                    "lastCompletedDate" to cleanLastDone,
                    "alarmEnabled" to alarmEnabled,
                    "completed" to (if (dailyTask) false else completed),
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                ).filterValues { it != null }
                docRef.set(payload).await()
                Result.success(docRef.id)
            } else {
                val docRef = checklistCollection(uid).document(existingId)
                docPath = docRef.path
                val updates = mutableMapOf<String, Any>(
                    "title" to cleanTitle,
                    "priority" to priority.name,
                    "dueDate" to (cleanDue ?: FieldValue.delete()),
                    "reminderTime" to (cleanTime ?: FieldValue.delete()),
                    "notifyTenMinBefore" to (notifyTenMinBefore && cleanLead > 0L),
                    "notifyMinutesBefore" to cleanLead,
                    "dailyTask" to dailyTask,
                    "pausedDate" to (cleanPaused ?: FieldValue.delete()),
                    "lastCompletedDate" to (cleanLastDone ?: FieldValue.delete()),
                    "alarmEnabled" to alarmEnabled,
                    "completed" to (if (dailyTask) false else completed),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                docRef.update(updates).await()
                Result.success(existingId)
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            val op = if (existingId.isNullOrBlank()) OperationType.CREATE else OperationType.UPDATE
            handleFirestoreError(e, op, docPath)
            Result.failure(e)
        }
    }

    suspend fun setDailyTaskPausedDate(userId: String, itemId: String, pausedDate: String?): Result<Unit> {
        var docPath = "users/$userId/checklist/$itemId"
        return try {
            val uid = requireUserId(userId)
            require(itemId.isNotBlank()) { "Item ID cannot be blank." }
            if (pausedDate != null) require(DateHelpers.isValidIsoDate(pausedDate)) { "Invalid date." }
            val docRef = checklistCollection(uid).document(itemId)
            docPath = docRef.path
            docRef.update(
                mapOf(
                    "pausedDate" to (pausedDate ?: FieldValue.delete()),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun markDailyTaskCompletedDate(userId: String, itemId: String, completedDate: String?): Result<Unit> {
        var docPath = "users/$userId/checklist/$itemId"
        return try {
            val uid = requireUserId(userId)
            require(itemId.isNotBlank()) { "Item ID cannot be blank." }
            if (completedDate != null) require(DateHelpers.isValidIsoDate(completedDate)) { "Invalid date." }
            val docRef = checklistCollection(uid).document(itemId)
            docPath = docRef.path
            docRef.update(
                mapOf(
                    "lastCompletedDate" to (completedDate ?: FieldValue.delete()),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun toggleChecklistCompleted(userId: String, itemId: String, completed: Boolean): Result<Unit> {
        var docPath = "users/$userId/checklist/$itemId"
        return try {
            val uid = requireUserId(userId)
            require(itemId.isNotBlank()) { "Item ID cannot be blank." }
            val docRef = checklistCollection(uid).document(itemId)
            docPath = docRef.path
            docRef.update(
                mapOf(
                    "completed" to completed,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun deleteChecklistItem(userId: String, itemId: String): Result<Unit> {
        var docPath = "users/$userId/checklist/$itemId"
        return try {
            val uid = requireUserId(userId)
            require(itemId.isNotBlank()) { "Item ID cannot be blank." }
            val docRef = checklistCollection(uid).document(itemId)
            docPath = docRef.path
            docRef.delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, docPath)
            Result.failure(e)
        }
    }

    // ---- BIRTHDAYS ----

    suspend fun saveBirthday(
        userId: String,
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
    ): Result<String> {
        var docPath = "users/$userId/birthdays"
        return try {
            val uid = requireUserId(userId)
            val cleanName = personName.trim()
            val cleanRel = relationship.trim()
            val cleanNotes = notes.trim()
            val cleanYear = birthYear?.takeIf { it in 1900..2100 }
            val cleanDaysBefore = notifyDaysBefore.coerceIn(0, 30).toLong()
            require(cleanName.length in 1..100) { "Name must be between 1 and 100 characters." }
            require(birthMonth in 1..12) { "Month must be 1–12." }
            require(birthDay in 1..31) { "Day must be 1–31." }
            require(cleanRel.length <= 60) { "Relationship must be 60 characters or fewer." }
            require(cleanNotes.length <= 300) { "Notes must be 300 characters or fewer." }
            require(notifyHour in 0..23) { "Notify hour must be 0–23." }
            require(notifyMinute in 0..59) { "Notify minute must be 0–59." }

            if (existingId.isNullOrBlank()) {
                val docRef = birthdaysCollection(uid).document()
                docPath = docRef.path
                val payload = mutableMapOf<String, Any?>(
                    "userId" to uid,
                    "personName" to cleanName,
                    "birthMonth" to birthMonth.toLong(),
                    "birthDay" to birthDay.toLong(),
                    "birthYear" to cleanYear?.toLong(),
                    "relationship" to cleanRel,
                    "notes" to cleanNotes,
                    "notifyHour" to notifyHour.toLong(),
                    "notifyMinute" to notifyMinute.toLong(),
                    "notifyTwoDaysBefore" to notifyTwoDaysBefore,
                    "notifyDaysBefore" to cleanDaysBefore,
                    "notifyOnDay" to notifyOnDay,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                ).filterValues { it != null }
                docRef.set(payload).await()
                Result.success(docRef.id)
            } else {
                val docRef = birthdaysCollection(uid).document(existingId)
                docPath = docRef.path
                val updates = mutableMapOf<String, Any>(
                    "personName" to cleanName,
                    "birthMonth" to birthMonth.toLong(),
                    "birthDay" to birthDay.toLong(),
                    "birthYear" to (cleanYear?.toLong() ?: FieldValue.delete()),
                    "relationship" to cleanRel,
                    "notes" to cleanNotes,
                    "notifyHour" to notifyHour.toLong(),
                    "notifyMinute" to notifyMinute.toLong(),
                    "notifyTwoDaysBefore" to notifyTwoDaysBefore,
                    "notifyDaysBefore" to cleanDaysBefore,
                    "notifyOnDay" to notifyOnDay,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                docRef.update(updates).await()
                Result.success(existingId)
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            val op = if (existingId.isNullOrBlank()) OperationType.CREATE else OperationType.UPDATE
            handleFirestoreError(e, op, docPath)
            Result.failure(e)
        }
    }

    suspend fun deleteBirthday(userId: String, birthdayId: String): Result<Unit> {
        var docPath = "users/$userId/birthdays/$birthdayId"
        return try {
            val uid = requireUserId(userId)
            require(birthdayId.isNotBlank()) { "Birthday ID cannot be blank." }
            val docRef = birthdaysCollection(uid).document(birthdayId)
            docPath = docRef.path
            docRef.delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, docPath)
            Result.failure(e)
        }
    }
}
