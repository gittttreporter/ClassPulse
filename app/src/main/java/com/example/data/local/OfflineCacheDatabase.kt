package com.example.data.local

import android.content.Context
import androidx.room.Dao
import androidx.room.Database
import androidx.room.Entity
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.Transaction
import com.example.data.model.Assignment
import com.example.data.model.Classroom
import com.example.data.model.Enrollment
import com.example.data.model.Evaluation
import com.example.data.model.HomeworkProgress
import com.example.data.model.UserProfile
import kotlinx.coroutines.flow.Flow

private const val LIST_DELIM = "\n;;;\n"

private fun serializeList(items: List<String>): String =
    items.filter { it.isNotBlank() }.joinToString(LIST_DELIM)

private fun deserializeList(raw: String): List<String> =
    if (raw.isBlank()) emptyList() else raw.split(LIST_DELIM).filter { it.isNotBlank() }

@Entity(tableName = "cached_users")
data class CachedUserEntity(
    @PrimaryKey val ownerUid: String,
    val displayName: String,
    val email: String,
    val role: String,
    val studentCode: String?,
    val linkedStudentIdsCsv: String,
    val linkedParentIdsCsv: String
)

@Entity(tableName = "cached_classrooms")
data class CachedClassroomEntity(
    @PrimaryKey val compositeKey: String,
    val id: String,
    val ownerUid: String,
    val name: String,
    val subject: String,
    val section: String,
    val cohortGroup: String,
    val cohortKey: String,
    val classCode: String,
    val teacherId: String,
    val teacherName: String,
    val studentCount: Int
)

@Entity(tableName = "cached_assignments")
data class CachedAssignmentEntity(
    @PrimaryKey val compositeKey: String,
    val id: String,
    val ownerUid: String,
    val classroomId: String,
    val classroomName: String,
    val subject: String,
    val teacherId: String,
    val teacherName: String,
    val title: String,
    val description: String,
    val attachmentsSerialized: String,
    val dueDateMillis: Long
)

@Entity(tableName = "cached_evaluations")
data class CachedEvaluationEntity(
    @PrimaryKey val compositeKey: String,
    val id: String,
    val ownerUid: String,
    val classroomId: String,
    val classroomName: String,
    val subject: String,
    val teacherId: String,
    val teacherName: String,
    val cohortKey: String,
    val title: String,
    val evaluationType: String,
    val notes: String,
    val examSampleText: String,
    val examSampleAttachmentsSerialized: String,
    val scheduledDateMillis: Long,
    val durationMinutes: Long
)

@Entity(tableName = "cached_homework_progress")
data class CachedHomeworkProgressEntity(
    @PrimaryKey val compositeKey: String,
    val id: String,
    val ownerUid: String,
    val assignmentId: String,
    val classroomId: String,
    val studentId: String,
    val studentName: String,
    val completed: Boolean,
    val completedAtMillis: Long
)

@Entity(tableName = "cached_enrollments")
data class CachedEnrollmentEntity(
    @PrimaryKey val compositeKey: String,
    val id: String,
    val ownerUid: String,
    val classroomId: String,
    val classroomName: String,
    val subject: String,
    val classCode: String,
    val teacherId: String,
    val teacherName: String,
    val studentId: String,
    val studentName: String
)

@Dao
interface OfflineCacheDao {
    @Query("SELECT * FROM cached_users WHERE ownerUid = :uid LIMIT 1")
    fun observeUser(uid: String): Flow<CachedUserEntity?>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertUser(user: CachedUserEntity)

    @Query("SELECT * FROM cached_classrooms WHERE ownerUid = :uid ORDER BY name ASC")
    fun observeClassrooms(uid: String): Flow<List<CachedClassroomEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertClassrooms(items: List<CachedClassroomEntity>)

    @Query("DELETE FROM cached_classrooms WHERE ownerUid = :uid")
    suspend fun clearClassrooms(uid: String)

    @Transaction
    suspend fun replaceClassrooms(uid: String, items: List<CachedClassroomEntity>) {
        clearClassrooms(uid)
        if (items.isNotEmpty()) insertClassrooms(items)
    }

    @Query("SELECT * FROM cached_assignments WHERE ownerUid = :uid ORDER BY dueDateMillis ASC")
    fun observeAssignments(uid: String): Flow<List<CachedAssignmentEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAssignments(items: List<CachedAssignmentEntity>)

    @Query("DELETE FROM cached_assignments WHERE ownerUid = :uid")
    suspend fun clearAssignments(uid: String)

    @Transaction
    suspend fun replaceAssignments(uid: String, items: List<CachedAssignmentEntity>) {
        clearAssignments(uid)
        if (items.isNotEmpty()) insertAssignments(items)
    }

    @Query("SELECT * FROM cached_evaluations WHERE ownerUid = :uid ORDER BY scheduledDateMillis ASC")
    fun observeEvaluations(uid: String): Flow<List<CachedEvaluationEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertEvaluations(items: List<CachedEvaluationEntity>)

    @Query("DELETE FROM cached_evaluations WHERE ownerUid = :uid")
    suspend fun clearEvaluations(uid: String)

    @Transaction
    suspend fun replaceEvaluations(uid: String, items: List<CachedEvaluationEntity>) {
        clearEvaluations(uid)
        if (items.isNotEmpty()) insertEvaluations(items)
    }

    @Query("SELECT * FROM cached_homework_progress WHERE ownerUid = :uid")
    fun observeHomeworkProgress(uid: String): Flow<List<CachedHomeworkProgressEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertHomeworkProgress(items: List<CachedHomeworkProgressEntity>)

    @Query("DELETE FROM cached_homework_progress WHERE ownerUid = :uid")
    suspend fun clearHomeworkProgress(uid: String)

    @Transaction
    suspend fun replaceHomeworkProgress(uid: String, items: List<CachedHomeworkProgressEntity>) {
        clearHomeworkProgress(uid)
        if (items.isNotEmpty()) insertHomeworkProgress(items)
    }

    @Query("SELECT * FROM cached_enrollments WHERE ownerUid = :uid")
    fun observeEnrollments(uid: String): Flow<List<CachedEnrollmentEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertEnrollments(items: List<CachedEnrollmentEntity>)

    @Query("DELETE FROM cached_enrollments WHERE ownerUid = :uid")
    suspend fun clearEnrollments(uid: String)

    @Transaction
    suspend fun replaceEnrollments(uid: String, items: List<CachedEnrollmentEntity>) {
        clearEnrollments(uid)
        if (items.isNotEmpty()) insertEnrollments(items)
    }
}

@Database(
    entities = [
        CachedUserEntity::class,
        CachedClassroomEntity::class,
        CachedAssignmentEntity::class,
        CachedEvaluationEntity::class,
        CachedHomeworkProgressEntity::class,
        CachedEnrollmentEntity::class
    ],
    version = 2,
    exportSchema = false
)
abstract class OfflineCacheDatabase : RoomDatabase() {
    abstract fun offlineCacheDao(): OfflineCacheDao

    companion object {
        @Volatile
        private var INSTANCE: OfflineCacheDatabase? = null

        fun getInstance(context: Context): OfflineCacheDatabase =
            INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    OfflineCacheDatabase::class.java,
                    "classpulse_offline_cache.db"
                ).fallbackToDestructiveMigration(true).build().also { INSTANCE = it }
            }
    }
}

fun CachedUserEntity.toDomain(): UserProfile = UserProfile(
    id = ownerUid,
    userId = ownerUid,
    displayName = displayName,
    email = email,
    role = role,
    studentCode = studentCode,
    linkedStudentIds = linkedStudentIdsCsv.split(",").filter { it.isNotBlank() },
    linkedParentIds = linkedParentIdsCsv.split(",").filter { it.isNotBlank() }
)

fun UserProfile.toCachedEntity(uid: String): CachedUserEntity = CachedUserEntity(
    ownerUid = uid,
    displayName = displayName,
    email = email,
    role = role,
    studentCode = studentCode,
    linkedStudentIdsCsv = linkedStudentIds.joinToString(","),
    linkedParentIdsCsv = linkedParentIds.joinToString(",")
)

fun CachedClassroomEntity.toDomain(): Classroom = Classroom(
    id = id,
    name = name,
    subject = subject,
    section = section,
    cohortGroup = cohortGroup,
    cohortKey = cohortKey,
    classCode = classCode,
    teacherId = teacherId,
    teacherName = teacherName,
    studentUids = List(studentCount) { "" }
)

fun Classroom.toCachedEntity(ownerUid: String): CachedClassroomEntity = CachedClassroomEntity(
    compositeKey = "${ownerUid}_$id",
    id = id,
    ownerUid = ownerUid,
    name = name,
    subject = subject,
    section = section,
    cohortGroup = cohortGroup,
    cohortKey = cohortKey,
    classCode = classCode,
    teacherId = teacherId,
    teacherName = teacherName,
    studentCount = studentUids.size
)

fun CachedAssignmentEntity.toDomain(): Assignment = Assignment(
    id = id,
    classroomId = classroomId,
    classroomName = classroomName,
    subject = subject,
    teacherId = teacherId,
    teacherName = teacherName,
    title = title,
    description = description,
    attachments = deserializeList(attachmentsSerialized),
    dueDateMillis = dueDateMillis
)

fun Assignment.toCachedEntity(ownerUid: String): CachedAssignmentEntity = CachedAssignmentEntity(
    compositeKey = "${ownerUid}_$id",
    id = id,
    ownerUid = ownerUid,
    classroomId = classroomId,
    classroomName = classroomName,
    subject = subject,
    teacherId = teacherId,
    teacherName = teacherName,
    title = title,
    description = description,
    attachmentsSerialized = serializeList(attachments),
    dueDateMillis = dueDateMillis
)

fun CachedEvaluationEntity.toDomain(): Evaluation = Evaluation(
    id = id,
    classroomId = classroomId,
    classroomName = classroomName,
    subject = subject,
    teacherId = teacherId,
    teacherName = teacherName,
    cohortKey = cohortKey,
    title = title,
    evaluationType = evaluationType,
    notes = notes,
    examSampleText = examSampleText,
    examSampleAttachments = deserializeList(examSampleAttachmentsSerialized),
    scheduledDateMillis = scheduledDateMillis,
    durationMinutes = durationMinutes
)

fun Evaluation.toCachedEntity(ownerUid: String): CachedEvaluationEntity = CachedEvaluationEntity(
    compositeKey = "${ownerUid}_$id",
    id = id,
    ownerUid = ownerUid,
    classroomId = classroomId,
    classroomName = classroomName,
    subject = subject,
    teacherId = teacherId,
    teacherName = teacherName,
    cohortKey = cohortKey,
    title = title,
    evaluationType = evaluationType,
    notes = notes,
    examSampleText = examSampleText,
    examSampleAttachmentsSerialized = serializeList(examSampleAttachments),
    scheduledDateMillis = scheduledDateMillis,
    durationMinutes = durationMinutes
)

fun CachedHomeworkProgressEntity.toDomain(): HomeworkProgress = HomeworkProgress(
    id = id,
    assignmentId = assignmentId,
    classroomId = classroomId,
    studentId = studentId,
    studentName = studentName,
    completed = completed,
    completedAtMillis = completedAtMillis
)

fun HomeworkProgress.toCachedEntity(ownerUid: String): CachedHomeworkProgressEntity = CachedHomeworkProgressEntity(
    compositeKey = "${ownerUid}_$id",
    id = id,
    ownerUid = ownerUid,
    assignmentId = assignmentId,
    classroomId = classroomId,
    studentId = studentId,
    studentName = studentName,
    completed = completed,
    completedAtMillis = completedAtMillis
)

fun CachedEnrollmentEntity.toDomain(): Enrollment = Enrollment(
    id = id,
    classroomId = classroomId,
    classroomName = classroomName,
    subject = subject,
    classCode = classCode,
    teacherId = teacherId,
    teacherName = teacherName,
    studentId = studentId,
    studentName = studentName
)

fun Enrollment.toCachedEntity(ownerUid: String): CachedEnrollmentEntity = CachedEnrollmentEntity(
    compositeKey = "${ownerUid}_$id",
    id = id,
    ownerUid = ownerUid,
    classroomId = classroomId,
    classroomName = classroomName,
    subject = subject,
    classCode = classCode,
    teacherId = teacherId,
    teacherName = teacherName,
    studentId = studentId,
    studentName = studentName
)
