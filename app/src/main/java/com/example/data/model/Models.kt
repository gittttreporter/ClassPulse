package com.example.data.model

import androidx.annotation.Keep
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp

enum class UserRole(val wireValue: String, val label: String) {
    TEACHER("teacher", "Teacher"),
    STUDENT("student", "Student"),
    PARENT("parent", "Parent");

    companion object {
        fun fromWire(raw: String?): UserRole =
            entries.firstOrNull { it.wireValue.equals(raw, ignoreCase = true) } ?: STUDENT
    }
}

enum class EvaluationType(val wireValue: String, val label: String) {
    QUIZ("quiz", "Quiz"),
    EXAM("exam", "Exam"),
    PROJECT("project", "Project"),
    LAB("lab", "Lab"),
    PRESENTATION("presentation", "Presentation");

    fun isSharedAcrossSubjects(): Boolean = this == EXAM || this == PROJECT

    companion object {
        fun fromWire(raw: String?): EvaluationType =
            entries.firstOrNull { it.wireValue.equals(raw, ignoreCase = true) } ?: QUIZ
    }
}

data class AttachmentItem(
    val title: String,
    val uri: String,
    val raw: String
) {
    val isWebLink: Boolean
        get() = uri.startsWith("http://", ignoreCase = true) || uri.startsWith("https://", ignoreCase = true)
}

object AttachmentCodec {
    fun encode(title: String, uri: String): String {
        val cleanUri = uri.trim().take(420)
        val cleanTitle = title.trim()
            .replace("|", " ")
            .ifEmpty {
                cleanUri.substringAfterLast('/').substringBefore('?').ifBlank { "Attachment" }
            }
            .take(75)
        return "$cleanTitle|$cleanUri"
    }

    fun decode(raw: String): AttachmentItem {
        val trimmed = raw.trim()
        val sepIndex = trimmed.indexOf('|')
        return if (sepIndex > 0 && sepIndex < trimmed.length - 1) {
            AttachmentItem(
                title = trimmed.substring(0, sepIndex).trim().ifEmpty { "Attachment" },
                uri = trimmed.substring(sepIndex + 1).trim(),
                raw = trimmed
            )
        } else {
            AttachmentItem(
                title = trimmed.substringAfterLast('/').substringBefore('?').ifBlank { "Attachment" },
                uri = trimmed,
                raw = trimmed
            )
        }
    }

    fun decodeList(rawList: List<String>): List<AttachmentItem> =
        rawList.filter { it.isNotBlank() }.map { decode(it) }
}

sealed interface UiState<out T> {
    data object Loading : UiState<Nothing>
    data class Success<T>(val data: T) : UiState<T>
    data class Error(val message: String) : UiState<Nothing>
}

@Keep
@IgnoreExtraProperties
data class UserProfile(
    @DocumentId val id: String = "",
    val userId: String = "",
    val displayName: String = "",
    val email: String = "",
    val role: String = UserRole.STUDENT.wireValue,
    val studentCode: String? = null,
    val linkedStudentIds: List<String> = emptyList(),
    val linkedParentIds: List<String> = emptyList(),
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    fun roleEnum(): UserRole = UserRole.fromWire(role)
}

@Keep
@IgnoreExtraProperties
data class Cohort(
    @DocumentId val id: String = "",
    val cohortKey: String = "",
    val displayName: String = "",
    val teacherUids: List<String> = emptyList(),
    val examProjectEvalIds: List<String> = emptyList(),
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class Classroom(
    @DocumentId val id: String = "",
    val name: String = "",
    val subject: String = "",
    val section: String = "",
    val cohortGroup: String = "",
    val cohortKey: String = "",
    val classCode: String = "",
    val teacherId: String = "",
    val teacherName: String = "",
    val studentUids: List<String> = emptyList(),
    val parentUids: List<String> = emptyList(),
    val assignmentIds: List<String> = emptyList(),
    val evaluationIds: List<String> = emptyList(),
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class Enrollment(
    @DocumentId val id: String = "",
    val classroomId: String = "",
    val classroomName: String = "",
    val subject: String = "",
    val classCode: String = "",
    val teacherId: String = "",
    val teacherName: String = "",
    val studentId: String = "",
    val studentName: String = "",
    val parentUids: List<String> = emptyList(),
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class Assignment(
    @DocumentId val id: String = "",
    val classroomId: String = "",
    val classroomName: String = "",
    val subject: String = "",
    val teacherId: String = "",
    val teacherName: String = "",
    val title: String = "",
    val description: String = "",
    val attachments: List<String> = emptyList(),
    val dueDateMillis: Long = 0L,
    val studentUids: List<String> = emptyList(),
    val parentUids: List<String> = emptyList(),
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    fun attachmentItems(): List<AttachmentItem> = AttachmentCodec.decodeList(attachments)
}

@Keep
@IgnoreExtraProperties
data class Evaluation(
    @DocumentId val id: String = "",
    val classroomId: String = "",
    val classroomName: String = "",
    val subject: String = "",
    val teacherId: String = "",
    val teacherName: String = "",
    val cohortKey: String = "",
    val title: String = "",
    val evaluationType: String = EvaluationType.QUIZ.wireValue,
    val notes: String = "",
    val examSampleText: String = "",
    val examSampleAttachments: List<String> = emptyList(),
    val scheduledDateMillis: Long = 0L,
    val durationMinutes: Long = 45L,
    val studentUids: List<String> = emptyList(),
    val parentUids: List<String> = emptyList(),
    val examProjectTeacherUids: List<String> = emptyList(),
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    fun typeEnum(): EvaluationType = EvaluationType.fromWire(evaluationType)
    fun sampleAttachmentItems(): List<AttachmentItem> = AttachmentCodec.decodeList(examSampleAttachments)
    fun hasExamSample(): Boolean = examSampleText.isNotBlank() || examSampleAttachments.isNotEmpty()
}

@Keep
@IgnoreExtraProperties
data class HomeworkProgress(
    @DocumentId val id: String = "",
    val assignmentId: String = "",
    val classroomId: String = "",
    val studentId: String = "",
    val studentName: String = "",
    val parentUids: List<String> = emptyList(),
    val completed: Boolean = false,
    val completedAtMillis: Long = 0L,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class ParentLink(
    @DocumentId val id: String = "",
    val parentId: String = "",
    val studentId: String = "",
    val studentName: String = "",
    val code: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null
)
