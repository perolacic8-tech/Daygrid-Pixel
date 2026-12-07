package com.example.data.firestore

import android.content.Context
import com.example.R
import com.example.data.model.CalendarEvent
import com.example.data.model.ClassSlot
import com.example.data.model.GradeEntry
import com.example.data.model.Subject
import com.example.data.model.TaskItem
import com.example.data.model.UserSettings
import com.example.domain.ScheduledSlot
import com.google.firebase.Firebase
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentSnapshot.ServerTimestampBehavior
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

/**
 * Authenticated Firestore repository bound to the provisioned named database
 * (R.string.firestore_database_id). Never uses parameterless getInstance() or anonymous auth.
 */
class HubRepository(private val db: FirebaseFirestore) {

    constructor(context: Context) : this(
        FirebaseFirestore.getInstance(
            context.applicationContext.getString(R.string.firestore_database_id),
        ),
    )

    private val auth = Firebase.auth

    private fun requireUserId(): String {
        val uid = auth.currentUser?.uid
        if (uid.isNullOrBlank()) {
            throw IllegalStateException("User must be signed in with Google before accessing Firestore.")
        }
        return uid
    }

    private fun userDoc(uid: String) = db.collection("users").document(uid)

    // --- Real-Time Observation Streams ---

    fun observeSettings(): Flow<UserSettings> = flow {
        val uid = requireUserId()
        val path = "users/$uid/settings/preferences"
        emitAll(
            userDoc(uid).collection("settings").document("preferences")
                .snapshots()
                .map { snap ->
                    if (snap.exists()) {
                        snap.toObject(UserSettings::class.java, ServerTimestampBehavior.ESTIMATE)
                            ?: UserSettings()
                    } else {
                        UserSettings()
                    }
                }
                .catch { error -> logFlowErrorAndRethrow(error, uid, OperationType.GET, path) },
        )
    }

    fun observeEvents(): Flow<List<CalendarEvent>> = observeCollection("events") { snap ->
        snap.toObjects(CalendarEvent::class.java, ServerTimestampBehavior.ESTIMATE)
    }

    fun observeTasks(): Flow<List<TaskItem>> = observeCollection("tasks") { snap ->
        snap.toObjects(TaskItem::class.java, ServerTimestampBehavior.ESTIMATE)
    }

    fun observeSubjects(): Flow<List<Subject>> = observeCollection("subjects") { snap ->
        snap.toObjects(Subject::class.java, ServerTimestampBehavior.ESTIMATE)
    }

    fun observeGrades(): Flow<List<GradeEntry>> = observeCollection("grades") { snap ->
        snap.toObjects(GradeEntry::class.java, ServerTimestampBehavior.ESTIMATE)
    }

    fun observeClassSlots(): Flow<List<ClassSlot>> = observeCollection("classSlots") { snap ->
        snap.toObjects(ClassSlot::class.java, ServerTimestampBehavior.ESTIMATE)
    }

    private fun <T> observeCollection(
        collectionName: String,
        mapper: (com.google.firebase.firestore.QuerySnapshot) -> List<T>,
    ): Flow<List<T>> = flow {
        val uid = requireUserId()
        val path = "users/$uid/$collectionName"
        emitAll(
            userDoc(uid).collection(collectionName)
                .snapshots()
                .map(mapper)
                .catch { error -> logFlowErrorAndRethrow(error, uid, OperationType.LIST, path) },
        )
    }

    private fun logFlowErrorAndRethrow(
        error: Throwable,
        uid: String,
        op: OperationType,
        path: String,
    ): Nothing {
        val firestoreError = generateSequence(error) { it.cause }
            .filterIsInstance<FirebaseFirestoreException>()
            .firstOrNull()
        if (firestoreError == null && error is CancellationException) throw error
        val exceptionToLog = firestoreError ?: (error as? Exception)
        if (exceptionToLog != null && auth.currentUser?.uid == uid) {
            handleFirestoreError(exceptionToLog, op, path)
        }
        throw error
    }

    // --- Settings Mutations ---

    suspend fun saveSettings(settings: UserSettings): Result<Unit> {
        var path = "users/${auth.currentUser?.uid ?: "unauth"}/settings/preferences"
        return try {
            val uid = requireUserId()
            val ref = userDoc(uid).collection("settings").document("preferences")
            path = ref.path
            val startMin = settings.workDayStartMin.coerceIn(0L, 1410L)
            val endMin = settings.workDayEndMin.coerceIn(startMin + 30L, 1440L)
            val buffer = settings.bufferMin.coerceIn(0L, 60L)
            val semester = settings.activeSemester.trim().ifBlank { "2026/27 Term 1" }.take(60)
            val city = settings.weatherCity.trim().ifBlank { "Berlin" }.take(100)
            val lat = settings.weatherLat.coerceIn(-90.0, 90.0)
            val lon = settings.weatherLon.coerceIn(-180.0, 180.0)

            val calConsumed = settings.dailyCaloriesConsumed.coerceIn(0L, 25000L)
            val calGoal = settings.dailyCaloriesGoal.coerceIn(500L, 15000L)
            val calDay = settings.caloriesDateEpochDay?.coerceIn(0L, 100000L)

            val existing = ref.get().await()
            if (existing.exists()) {
                val updateMap = mutableMapOf<String, Any>(
                    "gradingScale" to settings.scaleEnum.name,
                    "activeSemester" to semester,
                    "workDayStartMin" to startMin,
                    "workDayEndMin" to endMin,
                    "bufferMin" to buffer,
                    "weatherCity" to city,
                    "weatherLat" to lat,
                    "weatherLon" to lon,
                    "useFahrenheit" to settings.useFahrenheit,
                    "useDynamicColor" to settings.useDynamicColor,
                    "themeMode" to settings.themeEnum.name,
                    "weekParityMode" to if (settings.weekParityMode == "B") "B" else "A",
                    "dailyCaloriesConsumed" to calConsumed,
                    "dailyCaloriesGoal" to calGoal,
                    "updatedAt" to FieldValue.serverTimestamp(),
                )
                if (calDay != null) {
                    updateMap["caloriesDateEpochDay"] = calDay
                }
                ref.update(updateMap).await()
            } else {
                val createMap = mutableMapOf<String, Any>(
                    "gradingScale" to settings.scaleEnum.name,
                    "activeSemester" to semester,
                    "workDayStartMin" to startMin,
                    "workDayEndMin" to endMin,
                    "bufferMin" to buffer,
                    "weatherCity" to city,
                    "weatherLat" to lat,
                    "weatherLon" to lon,
                    "useFahrenheit" to settings.useFahrenheit,
                    "useDynamicColor" to settings.useDynamicColor,
                    "themeMode" to settings.themeEnum.name,
                    "weekParityMode" to if (settings.weekParityMode == "B") "B" else "A",
                    "dailyCaloriesConsumed" to calConsumed,
                    "dailyCaloriesGoal" to calGoal,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp(),
                )
                if (calDay != null) {
                    createMap["caloriesDateEpochDay"] = calDay
                }
                ref.set(createMap).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    // --- Task Mutations ---

    suspend fun addTask(task: TaskItem): Result<String> {
        var path = "users/${auth.currentUser?.uid ?: "unauth"}/tasks"
        return try {
            val uid = requireUserId()
            val title = task.title.trim().take(160)
            require(title.isNotEmpty()) { "Task title cannot be empty." }
            val ref = userDoc(uid).collection("tasks").document()
            path = ref.path
            val payload = mapOf<String, Any?>(
                "title" to title,
                "notes" to task.notes?.trim()?.take(500)?.ifBlank { null },
                "priority" to task.priorityEnum.name,
                "durationMin" to task.durationMin.coerceIn(10L, 480L),
                "dueEpochDay" to task.dueEpochDay?.coerceIn(0L, 100000L),
                "subjectId" to task.subjectId?.takeIf { it.isNotBlank() },
                "autoSchedule" to task.autoSchedule,
                "pinned" to task.pinned,
                "completed" to task.completed,
                "scheduledDateEpochDay" to task.scheduledDateEpochDay?.coerceIn(0L, 100000L),
                "scheduledStartMin" to task.scheduledStartMin?.coerceIn(0L, 1439L),
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp(),
            ).filterValues { it != null }
            ref.set(payload).await()
            Result.success(ref.id)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    suspend fun updateTask(task: TaskItem): Result<Unit> {
        var path = "users/${auth.currentUser?.uid ?: "unauth"}/tasks/${task.id}"
        return try {
            val uid = requireUserId()
            require(task.id.isNotBlank()) { "Task ID required for update." }
            val title = task.title.trim().take(160)
            require(title.isNotEmpty()) { "Task title cannot be empty." }
            val ref = userDoc(uid).collection("tasks").document(task.id)
            path = ref.path
            val payload = mapOf<String, Any?>(
                "title" to title,
                "notes" to task.notes?.trim()?.take(500)?.ifBlank { null },
                "priority" to task.priorityEnum.name,
                "durationMin" to task.durationMin.coerceIn(10L, 480L),
                "dueEpochDay" to task.dueEpochDay?.coerceIn(0L, 100000L),
                "subjectId" to task.subjectId?.takeIf { it.isNotBlank() },
                "autoSchedule" to task.autoSchedule,
                "pinned" to task.pinned,
                "completed" to task.completed,
                "scheduledDateEpochDay" to task.scheduledDateEpochDay?.coerceIn(0L, 100000L),
                "scheduledStartMin" to task.scheduledStartMin?.coerceIn(0L, 1439L),
                "updatedAt" to FieldValue.serverTimestamp(),
            )
            ref.update(payload).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun setTaskCompleted(taskId: String, completed: Boolean): Result<Unit> {
        var path = "users/${auth.currentUser?.uid ?: "unauth"}/tasks/$taskId"
        return try {
            val uid = requireUserId()
            require(taskId.isNotBlank())
            val ref = userDoc(uid).collection("tasks").document(taskId)
            path = ref.path
            ref.update(
                mapOf(
                    "completed" to completed,
                    "updatedAt" to FieldValue.serverTimestamp(),
                ),
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun setTaskPinned(taskId: String, pinned: Boolean): Result<Unit> {
        var path = "users/${auth.currentUser?.uid ?: "unauth"}/tasks/$taskId"
        return try {
            val uid = requireUserId()
            require(taskId.isNotBlank())
            val ref = userDoc(uid).collection("tasks").document(taskId)
            path = ref.path
            ref.update(
                mapOf(
                    "pinned" to pinned,
                    "updatedAt" to FieldValue.serverTimestamp(),
                ),
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun batchUpdateTaskSlots(updates: Map<String, ScheduledSlot?>): Result<Unit> {
        if (updates.isEmpty()) return Result.success(Unit)
        var path = "users/${auth.currentUser?.uid ?: "unauth"}/tasks"
        return try {
            val uid = requireUserId()
            path = "users/$uid/tasks"
            val batch = db.batch()
            updates.forEach { (taskId, slot) ->
                if (taskId.isNotBlank()) {
                    val ref = userDoc(uid).collection("tasks").document(taskId)
                    batch.update(
                        ref,
                        mapOf<String, Any?>(
                            "scheduledDateEpochDay" to slot?.dateEpochDay?.coerceIn(0L, 100000L),
                            "scheduledStartMin" to slot?.startMin?.toLong()?.coerceIn(0L, 1439L),
                            "updatedAt" to FieldValue.serverTimestamp(),
                        ),
                    )
                }
            }
            batch.commit().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun deleteTask(taskId: String): Result<Unit> = deleteDocument("tasks", taskId)

    // --- Event Mutations ---

    suspend fun addEvent(event: CalendarEvent): Result<String> {
        var path = "users/${auth.currentUser?.uid ?: "unauth"}/events"
        return try {
            val uid = requireUserId()
            val title = event.title.trim().take(120)
            require(title.isNotEmpty()) { "Event title cannot be empty." }
            val start = event.startMin.coerceIn(0L, 1439L)
            val end = event.endMin.coerceIn(start + 1L, 1440L)
            val ref = userDoc(uid).collection("events").document()
            path = ref.path
            val payload = mapOf<String, Any?>(
                "title" to title,
                "notes" to event.notes?.trim()?.take(500)?.ifBlank { null },
                "location" to event.location?.trim()?.take(120)?.ifBlank { null },
                "dateEpochDay" to event.dateEpochDay.coerceIn(0L, 100000L),
                "startMin" to start,
                "endMin" to end,
                "eventType" to event.typeEnum.name,
                "subjectId" to event.subjectId?.takeIf { it.isNotBlank() },
                "colorIndex" to event.colorIndex.coerceIn(0L, 7L),
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp(),
            ).filterValues { it != null }
            ref.set(payload).await()
            Result.success(ref.id)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    suspend fun updateEvent(event: CalendarEvent): Result<Unit> {
        var path = "users/${auth.currentUser?.uid ?: "unauth"}/events/${event.id}"
        return try {
            val uid = requireUserId()
            require(event.id.isNotBlank())
            val title = event.title.trim().take(120)
            require(title.isNotEmpty()) { "Event title cannot be empty." }
            val start = event.startMin.coerceIn(0L, 1439L)
            val end = event.endMin.coerceIn(start + 1L, 1440L)
            val ref = userDoc(uid).collection("events").document(event.id)
            path = ref.path
            val payload = mapOf<String, Any?>(
                "title" to title,
                "notes" to event.notes?.trim()?.take(500)?.ifBlank { null },
                "location" to event.location?.trim()?.take(120)?.ifBlank { null },
                "dateEpochDay" to event.dateEpochDay.coerceIn(0L, 100000L),
                "startMin" to start,
                "endMin" to end,
                "eventType" to event.typeEnum.name,
                "subjectId" to event.subjectId?.takeIf { it.isNotBlank() },
                "colorIndex" to event.colorIndex.coerceIn(0L, 7L),
                "updatedAt" to FieldValue.serverTimestamp(),
            )
            ref.update(payload).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun deleteEvent(eventId: String): Result<Unit> = deleteDocument("events", eventId)

    // --- Subject, Grade & ClassSlot Mutations ---

    suspend fun addSubject(subject: Subject): Result<String> {
        var path = "users/${auth.currentUser?.uid ?: "unauth"}/subjects"
        return try {
            val uid = requireUserId()
            val name = subject.name.trim().take(80)
            require(name.isNotEmpty()) { "Subject name cannot be empty." }
            val (w, o, h) = normalizeWeights(subject.writtenWeight, subject.oralWeight, subject.homeworkWeight)
            val ref = userDoc(uid).collection("subjects").document()
            path = ref.path
            val payload = mapOf<String, Any?>(
                "name" to name,
                "semester" to subject.semester.trim().ifBlank { "2026/27 Term 1" }.take(60),
                "teacher" to subject.teacher?.trim()?.take(80)?.ifBlank { null },
                "room" to subject.room?.trim()?.take(60)?.ifBlank { null },
                "colorIndex" to subject.colorIndex.coerceIn(0L, 7L),
                "creditWeight" to subject.creditWeight.coerceIn(0.1, 20.0),
                "targetGrade" to subject.targetGrade.coerceIn(0.0, 100.0),
                "writtenWeight" to w,
                "oralWeight" to o,
                "homeworkWeight" to h,
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp(),
            ).filterValues { it != null }
            ref.set(payload).await()
            Result.success(ref.id)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    suspend fun updateSubject(subject: Subject): Result<Unit> {
        var path = "users/${auth.currentUser?.uid ?: "unauth"}/subjects/${subject.id}"
        return try {
            val uid = requireUserId()
            require(subject.id.isNotBlank())
            val name = subject.name.trim().take(80)
            require(name.isNotEmpty()) { "Subject name cannot be empty." }
            val (w, o, h) = normalizeWeights(subject.writtenWeight, subject.oralWeight, subject.homeworkWeight)
            val ref = userDoc(uid).collection("subjects").document(subject.id)
            path = ref.path
            val payload = mapOf<String, Any?>(
                "name" to name,
                "semester" to subject.semester.trim().ifBlank { "2026/27 Term 1" }.take(60),
                "teacher" to subject.teacher?.trim()?.take(80)?.ifBlank { null },
                "room" to subject.room?.trim()?.take(60)?.ifBlank { null },
                "colorIndex" to subject.colorIndex.coerceIn(0L, 7L),
                "creditWeight" to subject.creditWeight.coerceIn(0.1, 20.0),
                "targetGrade" to subject.targetGrade.coerceIn(0.0, 100.0),
                "writtenWeight" to w,
                "oralWeight" to o,
                "homeworkWeight" to h,
                "updatedAt" to FieldValue.serverTimestamp(),
            )
            ref.update(payload).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun deleteSubjectCascade(
        subjectId: String,
        gradeIds: List<String>,
        slotIds: List<String>,
    ): Result<Unit> {
        var path = "users/${auth.currentUser?.uid ?: "unauth"}/subjects/$subjectId"
        return try {
            val uid = requireUserId()
            require(subjectId.isNotBlank())
            path = "users/$uid/subjects/$subjectId"
            val batch = db.batch()
            gradeIds.forEach { gid ->
                batch.delete(userDoc(uid).collection("grades").document(gid))
            }
            slotIds.forEach { sid ->
                batch.delete(userDoc(uid).collection("classSlots").document(sid))
            }
            batch.delete(userDoc(uid).collection("subjects").document(subjectId))
            batch.commit().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }

    suspend fun addGrade(grade: GradeEntry): Result<String> {
        var path = "users/${auth.currentUser?.uid ?: "unauth"}/grades"
        return try {
            val uid = requireUserId()
            require(grade.subjectId.isNotBlank()) { "Select a subject first." }
            val title = grade.title.trim().take(120)
            require(title.isNotEmpty()) { "Assessment title cannot be empty." }
            val ref = userDoc(uid).collection("grades").document()
            path = ref.path
            val payload = mapOf<String, Any?>(
                "subjectId" to grade.subjectId,
                "title" to title,
                "category" to grade.categoryEnum.name,
                "score" to grade.score.coerceIn(0.0, 100.0),
                "entryWeight" to grade.entryWeight.coerceIn(0.1, 10.0),
                "dateEpochDay" to grade.dateEpochDay.coerceIn(0L, 100000L),
                "notes" to grade.notes?.trim()?.take(400)?.ifBlank { null },
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp(),
            ).filterValues { it != null }
            ref.set(payload).await()
            Result.success(ref.id)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    suspend fun deleteGrade(gradeId: String): Result<Unit> = deleteDocument("grades", gradeId)

    suspend fun addClassSlot(slot: ClassSlot): Result<String> {
        var path = "users/${auth.currentUser?.uid ?: "unauth"}/classSlots"
        return try {
            val uid = requireUserId()
            require(slot.subjectId.isNotBlank()) { "Select a subject first." }
            val start = slot.startMin.coerceIn(0L, 1439L)
            val end = slot.endMin.coerceIn(start + 1L, 1440L)
            val ref = userDoc(uid).collection("classSlots").document()
            path = ref.path
            val payload = mapOf<String, Any?>(
                "subjectId" to slot.subjectId,
                "dayOfWeek" to slot.dayOfWeek.coerceIn(1L, 6L),
                "startMin" to start,
                "endMin" to end,
                "room" to slot.room?.trim()?.take(60)?.ifBlank { null },
                "weekParity" to slot.parityEnum.name,
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp(),
            ).filterValues { it != null }
            ref.set(payload).await()
            Result.success(ref.id)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    suspend fun deleteClassSlot(slotId: String): Result<Unit> = deleteDocument("classSlots", slotId)

    private suspend fun deleteDocument(collection: String, docId: String): Result<Unit> {
        var path = "users/${auth.currentUser?.uid ?: "unauth"}/$collection/$docId"
        return try {
            val uid = requireUserId()
            require(docId.isNotBlank())
            val ref = userDoc(uid).collection(collection).document(docId)
            path = ref.path
            ref.delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }

    private fun normalizeWeights(written: Long, oral: Long, homework: Long): Triple<Long, Long, Long> {
        val w = written.coerceIn(0L, 100L)
        val o = oral.coerceIn(0L, 100L)
        val h = homework.coerceIn(0L, 100L)
        val sum = w + o + h
        if (sum == 0L) return Triple(50L, 30L, 20L)
        if (sum <= 100L) return Triple(w, o, h)
        val scaledW = (w * 100L) / sum
        val scaledO = (o * 100L) / sum
        val scaledH = (100L - scaledW - scaledO).coerceAtLeast(0L)
        return Triple(scaledW, scaledO, scaledH)
    }
}
