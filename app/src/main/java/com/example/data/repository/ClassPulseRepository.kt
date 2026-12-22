package com.example.data.repository

import android.content.Context
import com.example.R
import com.example.data.local.OfflineCacheDao
import com.example.data.local.toCachedEntity
import com.example.data.local.toDomain
import com.example.data.model.Assignment
import com.example.data.model.Classroom
import com.example.data.model.Enrollment
import com.example.data.model.Evaluation
import com.example.data.model.EvaluationType
import com.example.data.model.HomeworkProgress
import com.example.data.model.ParentLink
import com.example.data.model.UserProfile
import com.example.data.model.UserRole
import com.example.data.remote.OperationType
import com.example.data.remote.handleFirestoreError
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.Query
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await
import kotlin.random.Random

class ClassPulseRepository(
    private val db: FirebaseFirestore,
    private val offlineDao: OfflineCacheDao,
    private val auth: FirebaseAuth = Firebase.auth
) {
    constructor(context: Context, offlineDao: OfflineCacheDao) : this(
        db = FirebaseFirestore.getInstance(
            context.applicationContext.getString(R.string.firestore_database_id)
        ),
        offlineDao = offlineDao
    )

    private fun requireUserId(): String {
        val uid = auth.currentUser?.uid
        if (uid.isNullOrBlank()) {
            throw IllegalStateException("User must be signed in with Google before accessing ClassPulse data.")
        }
        return uid
    }

    private fun unwrapFirestoreException(error: Throwable): FirebaseFirestoreException? =
        generateSequence(error) { it.cause }
            .filterIsInstance<FirebaseFirestoreException>()
            .firstOrNull()

    fun observeCachedUserProfile(uid: String): Flow<UserProfile?> =
        offlineDao.observeUser(uid).map { it?.toDomain() }

    fun observeCachedClassrooms(uid: String): Flow<List<Classroom>> =
        offlineDao.observeClassrooms(uid).map { list -> list.map { it.toDomain() } }

    fun observeCachedAssignments(uid: String): Flow<List<Assignment>> =
        offlineDao.observeAssignments(uid).map { list -> list.map { it.toDomain() } }

    fun observeCachedEvaluations(uid: String): Flow<List<Evaluation>> =
        offlineDao.observeEvaluations(uid).map { list -> list.map { it.toDomain() } }

    fun observeCachedHomeworkProgress(uid: String): Flow<List<HomeworkProgress>> =
        offlineDao.observeHomeworkProgress(uid).map { list -> list.map { it.toDomain() } }

    fun observeCachedEnrollments(uid: String): Flow<List<Enrollment>> =
        offlineDao.observeEnrollments(uid).map { list -> list.map { it.toDomain() } }

    fun observeUserProfile(userId: String): Flow<UserProfile?> = flow {
        require(userId.isNotBlank()) { "User ID must not be blank" }
        val docRef = db.collection("users").document(userId)
        emitAll(
            docRef.snapshots()
                .map { snap ->
                    if (snap.exists()) {
                        snap.toObject(UserProfile::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                            ?.also { profile ->
                                offlineDao.upsertUser(profile.toCachedEntity(userId))
                            }
                    } else {
                        null
                    }
                }
                .catch { error ->
                    val firestoreError = unwrapFirestoreException(error)
                    if (firestoreError == null && error is CancellationException) throw error
                    if (auth.currentUser?.uid == userId) {
                        handleFirestoreError(firestoreError ?: error, OperationType.GET, docRef.path)
                    }
                    throw error
                }
        )
    }.flowOn(Dispatchers.IO)

    fun observeParentLinksForStudent(studentId: String): Flow<List<ParentLink>> = flow {
        require(studentId.isNotBlank()) { "Student ID must not be blank" }
        val query = db.collection("parentLinks").whereEqualTo("studentId", studentId)
        emitAll(
            query.snapshots()
                .map { snap ->
                    snap.toObjects(ParentLink::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                }
                .catch { error ->
                    val firestoreError = unwrapFirestoreException(error)
                    if (firestoreError == null && error is CancellationException) throw error
                    if (auth.currentUser?.uid == studentId) {
                        handleFirestoreError(firestoreError ?: error, OperationType.LIST, "parentLinks")
                    }
                    throw error
                }
        )
    }.flowOn(Dispatchers.IO)

    fun observeParentLinksForParent(parentId: String): Flow<List<ParentLink>> = flow {
        require(parentId.isNotBlank()) { "Parent ID must not be blank" }
        val query = db.collection("parentLinks").whereEqualTo("parentId", parentId)
        emitAll(
            query.snapshots()
                .map { snap ->
                    snap.toObjects(ParentLink::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                }
                .catch { error ->
                    val firestoreError = unwrapFirestoreException(error)
                    if (firestoreError == null && error is CancellationException) throw error
                    if (auth.currentUser?.uid == parentId) {
                        handleFirestoreError(firestoreError ?: error, OperationType.LIST, "parentLinks")
                    }
                    throw error
                }
        )
    }.flowOn(Dispatchers.IO)

    private fun buildRoleQuery(collectionName: String, userId: String, role: UserRole): Query {
        val col = db.collection(collectionName)
        return when (role) {
            UserRole.TEACHER -> col.whereEqualTo("teacherId", userId)
            UserRole.STUDENT -> when (collectionName) {
                "enrollments", "homeworkProgress" -> col.whereEqualTo("studentId", userId)
                else -> col.whereArrayContains("studentUids", userId)
            }
            UserRole.PARENT -> col.whereArrayContains("parentUids", userId)
        }
    }

    fun observeClassrooms(userId: String, role: UserRole): Flow<List<Classroom>> = flow {
        require(userId.isNotBlank()) { "User ID must not be blank" }
        val query = buildRoleQuery("classrooms", userId, role)
        emitAll(
            query.snapshots()
                .map { snap ->
                    snap.toObjects(Classroom::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .sortedBy { it.name.lowercase() }
                        .also { items ->
                            offlineDao.replaceClassrooms(userId, items.map { it.toCachedEntity(userId) })
                        }
                }
                .catch { error ->
                    val firestoreError = unwrapFirestoreException(error)
                    if (firestoreError == null && error is CancellationException) throw error
                    if (auth.currentUser?.uid == userId) {
                        handleFirestoreError(firestoreError ?: error, OperationType.LIST, "classrooms")
                    }
                    throw error
                }
        )
    }.flowOn(Dispatchers.IO)

    fun observeEnrollments(userId: String, role: UserRole): Flow<List<Enrollment>> = flow {
        require(userId.isNotBlank()) { "User ID must not be blank" }
        val query = buildRoleQuery("enrollments", userId, role)
        emitAll(
            query.snapshots()
                .map { snap ->
                    snap.toObjects(Enrollment::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .also { items ->
                            offlineDao.replaceEnrollments(userId, items.map { it.toCachedEntity(userId) })
                        }
                }
                .catch { error ->
                    val firestoreError = unwrapFirestoreException(error)
                    if (firestoreError == null && error is CancellationException) throw error
                    if (auth.currentUser?.uid == userId) {
                        handleFirestoreError(firestoreError ?: error, OperationType.LIST, "enrollments")
                    }
                    throw error
                }
        )
    }.flowOn(Dispatchers.IO)

    fun observeAssignments(userId: String, role: UserRole): Flow<List<Assignment>> = flow {
        require(userId.isNotBlank()) { "User ID must not be blank" }
        val query = buildRoleQuery("assignments", userId, role)
        emitAll(
            query.snapshots()
                .map { snap ->
                    snap.toObjects(Assignment::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .sortedBy { it.dueDateMillis }
                        .also { items ->
                            offlineDao.replaceAssignments(userId, items.map { it.toCachedEntity(userId) })
                        }
                }
                .catch { error ->
                    val firestoreError = unwrapFirestoreException(error)
                    if (firestoreError == null && error is CancellationException) throw error
                    if (auth.currentUser?.uid == userId) {
                        handleFirestoreError(firestoreError ?: error, OperationType.LIST, "assignments")
                    }
                    throw error
                }
        )
    }.flowOn(Dispatchers.IO)

    /**
     * Teachers see:
     * 1) All evaluations in their own classes (`teacherId == userId`), AND
     * 2) Exams & Projects scheduled in OTHER subjects for the same class cohort (`examProjectTeacherUids array-contains userId`).
     */
    fun observeEvaluations(userId: String, role: UserRole): Flow<List<Evaluation>> = flow {
        require(userId.isNotBlank()) { "User ID must not be blank" }
        if (role == UserRole.TEACHER) {
            val ownFlow = db.collection("evaluations")
                .whereEqualTo("teacherId", userId)
                .snapshots()
                .map { snap ->
                    snap.toObjects(Evaluation::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                }
            val cohortFlow = db.collection("evaluations")
                .whereArrayContains("examProjectTeacherUids", userId)
                .snapshots()
                .map { snap ->
                    snap.toObjects(Evaluation::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                }
            emitAll(
                combine(ownFlow, cohortFlow) { own, cohort ->
                    (own + cohort)
                        .distinctBy { it.id }
                        .sortedBy { it.scheduledDateMillis }
                        .also { items ->
                            offlineDao.replaceEvaluations(userId, items.map { it.toCachedEntity(userId) })
                        }
                }.catch { error ->
                    val firestoreError = unwrapFirestoreException(error)
                    if (firestoreError == null && error is CancellationException) throw error
                    if (auth.currentUser?.uid == userId) {
                        handleFirestoreError(firestoreError ?: error, OperationType.LIST, "evaluations")
                    }
                    throw error
                }
            )
        } else {
            val query = buildRoleQuery("evaluations", userId, role)
            emitAll(
                query.snapshots()
                    .map { snap ->
                        snap.toObjects(Evaluation::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                            .sortedBy { it.scheduledDateMillis }
                            .also { items ->
                                offlineDao.replaceEvaluations(userId, items.map { it.toCachedEntity(userId) })
                            }
                    }
                    .catch { error ->
                        val firestoreError = unwrapFirestoreException(error)
                        if (firestoreError == null && error is CancellationException) throw error
                        if (auth.currentUser?.uid == userId) {
                            handleFirestoreError(firestoreError ?: error, OperationType.LIST, "evaluations")
                        }
                        throw error
                    }
            )
        }
    }.flowOn(Dispatchers.IO)

    /**
     * Strictly scoped to STUDENT and PARENT only.
     * Teachers are explicitly prevented from reading homework finished status.
     */
    fun observeHomeworkProgress(userId: String, role: UserRole): Flow<List<HomeworkProgress>> = flow {
        require(userId.isNotBlank()) { "User ID must not be blank" }
        if (role == UserRole.TEACHER) {
            offlineDao.clearHomeworkProgress(userId)
            emitAll(flowOf(emptyList()))
            return@flow
        }
        val query = buildRoleQuery("homeworkProgress", userId, role)
        emitAll(
            query.snapshots()
                .map { snap ->
                    snap.toObjects(HomeworkProgress::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .also { items ->
                            offlineDao.replaceHomeworkProgress(userId, items.map { it.toCachedEntity(userId) })
                        }
                }
                .catch { error ->
                    val firestoreError = unwrapFirestoreException(error)
                    if (firestoreError == null && error is CancellationException) throw error
                    if (auth.currentUser?.uid == userId) {
                        handleFirestoreError(firestoreError ?: error, OperationType.LIST, "homeworkProgress")
                    }
                    throw error
                }
        )
    }.flowOn(Dispatchers.IO)

    suspend fun createUserProfile(
        role: UserRole,
        displayName: String,
        email: String
    ): Result<UserProfile> {
        var path = "users"
        return try {
            val uid = requireUserId()
            val cleanName = displayName.trim().take(80)
            require(cleanName.isNotEmpty()) { "Display name is required" }
            val cleanEmail = email.trim().take(120)

            val studentCode = if (role == UserRole.STUDENT) {
                "STU" + randomUpperAlnum(5)
            } else {
                null
            }

            path = "users/$uid"
            val userPayload = mapOf(
                "userId" to uid,
                "displayName" to cleanName,
                "email" to cleanEmail,
                "role" to role.wireValue,
                "studentCode" to studentCode,
                "linkedStudentIds" to emptyList<String>(),
                "linkedParentIds" to emptyList<String>(),
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            ).filterValues { it != null }

            db.collection("users").document(uid).set(userPayload).await()

            if (studentCode != null) {
                val linkPath = "studentLinks/$studentCode"
                path = linkPath
                val linkPayload = mapOf(
                    "code" to studentCode,
                    "studentId" to uid,
                    "studentName" to cleanName,
                    "classroomIds" to emptyList<String>(),
                    "assignmentIds" to emptyList<String>(),
                    "evaluationIds" to emptyList<String>(),
                    "progressIds" to emptyList<String>(),
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                db.collection("studentLinks").document(studentCode).set(linkPayload).await()
            }

            val profile = UserProfile(
                id = uid,
                userId = uid,
                displayName = cleanName,
                email = cleanEmail,
                role = role.wireValue,
                studentCode = studentCode
            )
            offlineDao.upsertUser(profile.toCachedEntity(uid))
            Result.success(profile)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    suspend fun resetProfileForRoleSwitch(): Result<Unit> {
        var path = "users"
        return try {
            val uid = requireUserId()
            path = "users/$uid"
            db.collection("users").document(uid).delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }

    fun normalizeCohortKey(rawGroup: String): String =
        rawGroup.trim()
            .uppercase()
            .replace(Regex("[^A-Z0-9]+"), "_")
            .trim('_')
            .take(40)

    suspend fun createClassroom(
        name: String,
        subject: String,
        section: String,
        cohortGroup: String,
        teacherName: String
    ): Result<Classroom> {
        var path = "classrooms"
        return try {
            val uid = requireUserId()
            val cleanName = name.trim().take(80)
            val cleanSubject = subject.trim().take(60)
            val cleanSection = section.trim().take(40)
            val cleanCohortGroup = cohortGroup.trim().take(40)
            val cohortKey = normalizeCohortKey(cleanCohortGroup)
            val cleanTeacher = teacherName.trim().ifEmpty { "Teacher" }.take(80)
            require(cleanName.isNotEmpty()) { "Class name is required" }
            require(cleanSubject.isNotEmpty()) { "Subject is required" }

            val prefix = cleanSubject.uppercase().filter { it in 'A'..'Z' }.take(3).padEnd(3, 'C')
            val classCode = prefix + randomUpperAlnum(4)

            val classroomRef = db.collection("classrooms").document()
            path = classroomRef.path

            val classroomPayload = mutableMapOf<String, Any>(
                "name" to cleanName,
                "subject" to cleanSubject,
                "classCode" to classCode,
                "teacherId" to uid,
                "teacherName" to cleanTeacher,
                "studentUids" to emptyList<String>(),
                "parentUids" to emptyList<String>(),
                "assignmentIds" to emptyList<String>(),
                "evaluationIds" to emptyList<String>(),
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            if (cleanSection.isNotEmpty()) classroomPayload["section"] = cleanSection
            if (cleanCohortGroup.isNotEmpty() && cohortKey.isNotEmpty()) {
                classroomPayload["cohortGroup"] = cleanCohortGroup
                classroomPayload["cohortKey"] = cohortKey
            }

            classroomRef.set(classroomPayload).await()

            path = "classCodes/$classCode"
            val codePayload = mapOf(
                "code" to classCode,
                "classroomId" to classroomRef.id,
                "classroomName" to cleanName,
                "subject" to cleanSubject,
                "teacherId" to uid,
                "teacherName" to cleanTeacher,
                "createdAt" to FieldValue.serverTimestamp()
            )
            db.collection("classCodes").document(classCode).set(codePayload).await()

            if (cohortKey.isNotEmpty()) {
                joinCohortAndSubscribeToExams(
                    uid = uid,
                    cohortKey = cohortKey,
                    displayName = cleanCohortGroup
                )
            }

            Result.success(
                Classroom(
                    id = classroomRef.id,
                    name = cleanName,
                    subject = cleanSubject,
                    section = cleanSection,
                    cohortGroup = cleanCohortGroup,
                    cohortKey = cohortKey,
                    classCode = classCode,
                    teacherId = uid,
                    teacherName = cleanTeacher
                )
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    private suspend fun joinCohortAndSubscribeToExams(
        uid: String,
        cohortKey: String,
        displayName: String
    ) {
        val cohortRef = db.collection("cohorts").document(cohortKey)
        val snap = cohortRef.get().await()
        if (!snap.exists()) {
            cohortRef.set(
                mapOf(
                    "cohortKey" to cohortKey,
                    "displayName" to displayName.ifBlank { cohortKey }.take(40),
                    "teacherUids" to listOf(uid),
                    "examProjectEvalIds" to emptyList<String>(),
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
        } else {
            cohortRef.update(
                mapOf(
                    "teacherUids" to FieldValue.arrayUnion(uid),
                    "displayName" to (snap.getString("displayName") ?: displayName).take(40),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()

            val existingEvalIds = (snap.get("examProjectEvalIds") as? List<*>)
                ?.filterIsInstance<String>().orEmpty()
            for (evalId in existingEvalIds) {
                try {
                    db.collection("evaluations").document(evalId).update(
                        mapOf(
                            "examProjectTeacherUids" to FieldValue.arrayUnion(uid),
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    ).await()
                } catch (_: Exception) {
                }
            }
        }
    }

    suspend fun joinClassroomByCode(
        rawCode: String,
        studentName: String,
        studentCode: String?,
        linkedParentIds: List<String>
    ): Result<Enrollment> {
        var path = "classCodes"
        return try {
            val uid = requireUserId()
            val code = rawCode.trim().uppercase()
            require(code.length in 4..16 && code.all { it in 'A'..'Z' || it in '0'..'9' || it == '-' }) {
                "Enter a valid class code (letters & numbers, 4–16 chars)"
            }
            val cleanStudentName = studentName.trim().ifEmpty { "Student" }.take(80)

            path = "classCodes/$code"
            val codeSnap = db.collection("classCodes").document(code).get().await()
            if (!codeSnap.exists()) {
                return Result.failure(IllegalArgumentException("No class found for code $code"))
            }

            val classroomId = codeSnap.getString("classroomId")
                ?: return Result.failure(IllegalStateException("Invalid class code record"))
            val classroomName = codeSnap.getString("classroomName") ?: "Class"
            val subject = codeSnap.getString("subject") ?: "General"
            val teacherId = codeSnap.getString("teacherId") ?: ""
            val teacherName = codeSnap.getString("teacherName") ?: "Teacher"

            val enrollmentId = "${classroomId}_$uid"
            path = "enrollments/$enrollmentId"
            val enrollmentPayload = mapOf(
                "classroomId" to classroomId,
                "classroomName" to classroomName,
                "subject" to subject,
                "classCode" to code,
                "teacherId" to teacherId,
                "teacherName" to teacherName,
                "studentId" to uid,
                "studentName" to cleanStudentName,
                "parentUids" to linkedParentIds.take(5),
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            db.collection("enrollments").document(enrollmentId).set(enrollmentPayload).await()

            path = "classrooms/$classroomId"
            val classroomUpdate = mutableMapOf<String, Any>(
                "studentUids" to FieldValue.arrayUnion(uid),
                "lastJoinedClassCode" to code,
                "updatedAt" to FieldValue.serverTimestamp()
            )
            if (linkedParentIds.isNotEmpty()) {
                classroomUpdate["parentUids"] = FieldValue.arrayUnion(*linkedParentIds.toTypedArray())
            }
            db.collection("classrooms").document(classroomId).update(classroomUpdate).await()

            val classSnap = db.collection("classrooms").document(classroomId).get().await()
            val assignmentIds = (classSnap.get("assignmentIds") as? List<*>)
                ?.filterIsInstance<String>().orEmpty()
            val evaluationIds = (classSnap.get("evaluationIds") as? List<*>)
                ?.filterIsInstance<String>().orEmpty()

            for (asgId in assignmentIds) {
                path = "assignments/$asgId"
                try {
                    db.collection("assignments").document(asgId).update(
                        mapOf(
                            "studentUids" to FieldValue.arrayUnion(uid),
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    ).await()
                } catch (_: Exception) {
                }
            }

            for (evalId in evaluationIds) {
                path = "evaluations/$evalId"
                try {
                    db.collection("evaluations").document(evalId).update(
                        mapOf(
                            "studentUids" to FieldValue.arrayUnion(uid),
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    ).await()
                } catch (_: Exception) {
                }
            }

            if (!studentCode.isNullOrBlank()) {
                path = "studentLinks/$studentCode"
                val linkUpdates = mutableMapOf<String, Any>(
                    "classroomIds" to FieldValue.arrayUnion(classroomId),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                if (assignmentIds.isNotEmpty()) {
                    linkUpdates["assignmentIds"] = FieldValue.arrayUnion(*assignmentIds.toTypedArray())
                }
                if (evaluationIds.isNotEmpty()) {
                    linkUpdates["evaluationIds"] = FieldValue.arrayUnion(*evaluationIds.toTypedArray())
                }
                db.collection("studentLinks").document(studentCode).update(linkUpdates).await()
            }

            Result.success(
                Enrollment(
                    id = enrollmentId,
                    classroomId = classroomId,
                    classroomName = classroomName,
                    subject = subject,
                    classCode = code,
                    teacherId = teacherId,
                    teacherName = teacherName,
                    studentId = uid,
                    studentName = cleanStudentName,
                    parentUids = linkedParentIds
                )
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    suspend fun linkStudentByCode(rawCode: String): Result<ParentLink> {
        var path = "studentLinks"
        return try {
            val uid = requireUserId()
            val code = rawCode.trim().uppercase()
            require(code.length in 4..20 && code.all { it in 'A'..'Z' || it in '0'..'9' || it == '-' }) {
                "Enter a valid student link code"
            }

            path = "studentLinks/$code"
            val linkSnap = db.collection("studentLinks").document(code).get().await()
            if (!linkSnap.exists()) {
                return Result.failure(IllegalArgumentException("No student found for code $code"))
            }

            val studentId = linkSnap.getString("studentId")
                ?: return Result.failure(IllegalStateException("Invalid student link record"))
            val studentName = linkSnap.getString("studentName") ?: "Student"
            val classroomIds = (linkSnap.get("classroomIds") as? List<*>)
                ?.filterIsInstance<String>().orEmpty()
            val assignmentIds = (linkSnap.get("assignmentIds") as? List<*>)
                ?.filterIsInstance<String>().orEmpty()
            val evaluationIds = (linkSnap.get("evaluationIds") as? List<*>)
                ?.filterIsInstance<String>().orEmpty()
            val progressIds = (linkSnap.get("progressIds") as? List<*>)
                ?.filterIsInstance<String>().orEmpty()

            val parentLinkId = "${uid}_$studentId"
            path = "parentLinks/$parentLinkId"
            val parentLinkPayload = mapOf(
                "parentId" to uid,
                "studentId" to studentId,
                "studentName" to studentName,
                "code" to code,
                "createdAt" to FieldValue.serverTimestamp()
            )
            db.collection("parentLinks").document(parentLinkId).set(parentLinkPayload).await()

            path = "users/$uid"
            db.collection("users").document(uid).update(
                mapOf(
                    "linkedStudentIds" to FieldValue.arrayUnion(studentId),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()

            for (classId in classroomIds) {
                path = "enrollments/${classId}_$studentId"
                try {
                    db.collection("enrollments").document("${classId}_$studentId").update(
                        mapOf(
                            "parentUids" to FieldValue.arrayUnion(uid),
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    ).await()
                } catch (_: Exception) {
                }

                path = "classrooms/$classId"
                try {
                    db.collection("classrooms").document(classId).update(
                        mapOf(
                            "parentUids" to FieldValue.arrayUnion(uid),
                            "lastLinkedStudentId" to studentId,
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    ).await()
                } catch (_: Exception) {
                }
            }

            for (asgId in assignmentIds) {
                path = "assignments/$asgId"
                try {
                    db.collection("assignments").document(asgId).update(
                        mapOf(
                            "parentUids" to FieldValue.arrayUnion(uid),
                            "lastLinkedStudentId" to studentId,
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    ).await()
                } catch (_: Exception) {
                }
            }

            for (evalId in evaluationIds) {
                path = "evaluations/$evalId"
                try {
                    db.collection("evaluations").document(evalId).update(
                        mapOf(
                            "parentUids" to FieldValue.arrayUnion(uid),
                            "lastLinkedStudentId" to studentId,
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    ).await()
                } catch (_: Exception) {
                }
            }

            for (progId in progressIds) {
                path = "homeworkProgress/$progId"
                try {
                    db.collection("homeworkProgress").document(progId).update(
                        mapOf(
                            "parentUids" to FieldValue.arrayUnion(uid),
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    ).await()
                } catch (_: Exception) {
                }
            }

            Result.success(
                ParentLink(
                    id = parentLinkId,
                    parentId = uid,
                    studentId = studentId,
                    studentName = studentName,
                    code = code
                )
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    suspend fun createAssignment(
        classroom: Classroom,
        teacherName: String,
        title: String,
        description: String,
        attachments: List<String>,
        dueDateMillis: Long
    ): Result<String> {
        var path = "assignments"
        return try {
            val uid = requireUserId()
            val cleanTitle = title.trim().take(120)
            val cleanDesc = description.trim().take(2000)
            val cleanAttachments = attachments.map { it.trim().take(500) }.filter { it.isNotBlank() }.take(10)
            require(cleanTitle.isNotEmpty()) { "Assignment title is required" }
            require(dueDateMillis > 0L) { "Due date must be valid" }

            val enrollSnap = db.collection("enrollments")
                .whereEqualTo("teacherId", uid)
                .get()
                .await()
                .toObjects(Enrollment::class.java)
                .filter { it.classroomId == classroom.id }

            val studentUids = (classroom.studentUids + enrollSnap.map { it.studentId })
                .filter { it.isNotBlank() }.distinct().take(100)
            val parentUids = (classroom.parentUids + enrollSnap.flatMap { it.parentUids })
                .filter { it.isNotBlank() }.distinct().take(100)

            val docRef = db.collection("assignments").document()
            path = docRef.path
            val payload = mapOf(
                "classroomId" to classroom.id,
                "classroomName" to classroom.name.take(80),
                "subject" to classroom.subject.take(60),
                "teacherId" to uid,
                "teacherName" to teacherName.trim().ifEmpty { "Teacher" }.take(80),
                "title" to cleanTitle,
                "description" to cleanDesc,
                "attachments" to cleanAttachments,
                "dueDateMillis" to dueDateMillis,
                "studentUids" to studentUids,
                "parentUids" to parentUids,
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            docRef.set(payload).await()

            path = "classrooms/${classroom.id}"
            db.collection("classrooms").document(classroom.id).update(
                mapOf(
                    "assignmentIds" to FieldValue.arrayUnion(docRef.id),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()

            Result.success(docRef.id)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    suspend fun createEvaluation(
        classroom: Classroom,
        teacherName: String,
        title: String,
        evaluationType: EvaluationType,
        notes: String,
        examSampleText: String,
        examSampleAttachments: List<String>,
        scheduledDateMillis: Long,
        durationMinutes: Long
    ): Result<String> {
        var path = "evaluations"
        return try {
            val uid = requireUserId()
            val cleanTitle = title.trim().take(120)
            val cleanNotes = notes.trim().take(1000)
            val cleanSampleText = examSampleText.trim().take(3000)
            val cleanSampleAttachments = examSampleAttachments.map { it.trim().take(500) }
                .filter { it.isNotBlank() }
                .take(10)
            val cleanTeacher = teacherName.trim().ifEmpty { classroom.teacherName.ifEmpty { "Teacher" } }.take(80)

            require(cleanTitle.isNotEmpty()) { "Evaluation title is required" }
            require(scheduledDateMillis > 0L) { "Scheduled date must be valid" }
            require(durationMinutes in 5L..480L) { "Duration must be between 5 and 480 minutes" }

            val enrollSnap = db.collection("enrollments")
                .whereEqualTo("teacherId", uid)
                .get()
                .await()
                .toObjects(Enrollment::class.java)
                .filter { it.classroomId == classroom.id }

            val studentUids = (classroom.studentUids + enrollSnap.map { it.studentId })
                .filter { it.isNotBlank() }.distinct().take(100)
            val parentUids = (classroom.parentUids + enrollSnap.flatMap { it.parentUids })
                .filter { it.isNotBlank() }.distinct().take(100)

            val cohortKey = classroom.cohortKey.ifBlank { normalizeCohortKey(classroom.cohortGroup) }
            val sharedTeacherUids: List<String> = if (
                evaluationType.isSharedAcrossSubjects() && cohortKey.isNotBlank()
            ) {
                try {
                    val cohortSnap = db.collection("cohorts").document(cohortKey).get().await()
                    val members = (cohortSnap.get("teacherUids") as? List<*>)
                        ?.filterIsInstance<String>()
                        ?.filter { it.isNotBlank() && it != uid }
                        ?.distinct()
                        ?.take(50)
                        .orEmpty()
                    members
                } catch (_: Exception) {
                    emptyList()
                }
            } else {
                emptyList()
            }

            val docRef = db.collection("evaluations").document()
            path = docRef.path
            val payload = mutableMapOf<String, Any>(
                "classroomId" to classroom.id,
                "classroomName" to classroom.name.take(80),
                "subject" to classroom.subject.take(60),
                "teacherId" to uid,
                "teacherName" to cleanTeacher,
                "title" to cleanTitle,
                "evaluationType" to evaluationType.wireValue,
                "notes" to cleanNotes,
                "examSampleAttachments" to cleanSampleAttachments,
                "scheduledDateMillis" to scheduledDateMillis,
                "durationMinutes" to durationMinutes,
                "studentUids" to studentUids,
                "parentUids" to parentUids,
                "examProjectTeacherUids" to sharedTeacherUids,
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            if (cohortKey.isNotEmpty()) {
                payload["cohortKey"] = cohortKey
            }
            if (cleanSampleText.isNotEmpty()) {
                payload["examSampleText"] = cleanSampleText
            }
            docRef.set(payload).await()

            path = "classrooms/${classroom.id}"
            db.collection("classrooms").document(classroom.id).update(
                mapOf(
                    "evaluationIds" to FieldValue.arrayUnion(docRef.id),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()

            if (evaluationType.isSharedAcrossSubjects() && cohortKey.isNotBlank()) {
                path = "cohorts/$cohortKey"
                try {
                    val cohortRef = db.collection("cohorts").document(cohortKey)
                    val snap = cohortRef.get().await()
                    if (snap.exists()) {
                        cohortRef.update(
                            mapOf(
                                "teacherUids" to FieldValue.arrayUnion(uid),
                                "examProjectEvalIds" to FieldValue.arrayUnion(docRef.id),
                                "updatedAt" to FieldValue.serverTimestamp()
                            )
                        ).await()
                    } else {
                        cohortRef.set(
                            mapOf(
                                "cohortKey" to cohortKey,
                                "displayName" to classroom.cohortGroup.ifBlank { cohortKey }.take(40),
                                "teacherUids" to listOf(uid),
                                "examProjectEvalIds" to listOf(docRef.id),
                                "createdAt" to FieldValue.serverTimestamp(),
                                "updatedAt" to FieldValue.serverTimestamp()
                            )
                        ).await()
                    }
                } catch (_: Exception) {
                }
            }

            Result.success(docRef.id)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    /**
     * Marks a homework assignment as finished or pending for the current student.
     * Visible ONLY to the student and linked parents; teachers are blocked by Firestore rules.
     */
    suspend fun toggleHomeworkFinished(
        assignment: Assignment,
        studentName: String,
        studentCode: String?,
        linkedParentIds: List<String>,
        completed: Boolean
    ): Result<Unit> {
        var path = "homeworkProgress"
        return try {
            val uid = requireUserId()
            val cleanStudentName = studentName.trim().ifEmpty { "Student" }.take(80)
            val mergedParents = (assignment.parentUids + linkedParentIds)
                .filter { it.isNotBlank() }.distinct().take(5)

            val progressId = "${assignment.id}_$uid"
            val docRef = db.collection("homeworkProgress").document(progressId)
            path = docRef.path

            val now = if (completed) System.currentTimeMillis() else 0L
            val existing = docRef.get().await()
            if (existing.exists()) {
                docRef.update(
                    mapOf(
                        "completed" to completed,
                        "completedAtMillis" to now,
                        "parentUids" to mergedParents,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            } else {
                docRef.set(
                    mapOf(
                        "assignmentId" to assignment.id,
                        "classroomId" to assignment.classroomId,
                        "studentId" to uid,
                        "studentName" to cleanStudentName,
                        "parentUids" to mergedParents,
                        "completed" to completed,
                        "completedAtMillis" to now,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            }

            if (!studentCode.isNullOrBlank()) {
                path = "studentLinks/$studentCode"
                try {
                    val linkRef = db.collection("studentLinks").document(studentCode)
                    val linkSnap = linkRef.get().await()
                    if (linkSnap.exists()) {
                        linkRef.update(
                            mapOf(
                                "progressIds" to FieldValue.arrayUnion(progressId),
                                "assignmentIds" to FieldValue.arrayUnion(assignment.id),
                                "updatedAt" to FieldValue.serverTimestamp()
                            )
                        ).await()
                    }
                } catch (_: Exception) {
                }
            }

            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    suspend fun deleteAssignment(assignmentId: String): Result<Unit> {
        val path = "assignments/$assignmentId"
        return try {
            requireUserId()
            db.collection("assignments").document(assignmentId).delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }

    suspend fun deleteEvaluation(evaluationId: String): Result<Unit> {
        val path = "evaluations/$evaluationId"
        return try {
            requireUserId()
            db.collection("evaluations").document(evaluationId).delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }

    private fun randomUpperAlnum(length: Int): String {
        val chars = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789"
        return buildString(length) {
            repeat(length) {
                append(chars[Random.nextInt(chars.length)])
            }
        }
    }
}
