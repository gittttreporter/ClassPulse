package com.example.viewmodel

import android.content.Context
import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.local.NetworkMonitor
import com.example.data.local.PreferencesManager
import com.example.data.model.Assignment
import com.example.data.model.Classroom
import com.example.data.model.Enrollment
import com.example.data.model.Evaluation
import com.example.data.model.EvaluationType
import com.example.data.model.HomeworkProgress
import com.example.data.model.ParentLink
import com.example.data.model.UiState
import com.example.data.model.UserProfile
import com.example.data.model.UserRole
import com.example.data.repository.ClassPulseRepository
import com.example.notifications.NotificationHelper
import com.example.ui.theme.ThemeMode
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.util.Calendar

data class TeacherAnalyticsSummary(
    val totalClassrooms: Int = 0,
    val totalStudents: Int = 0,
    val totalAssignments: Int = 0,
    val assignmentsWithAttachments: Int = 0,
    val upcomingAssignmentsCount: Int = 0,
    val myEvaluationsCount: Int = 0,
    val sharedOtherSubjectExamsProjectsCount: Int = 0,
    val examSamplesCount: Int = 0,
    val evaluationTypeCounts: List<Pair<String, Int>> = emptyList(),
    val classroomLoadBreakdowns: List<ClassroomWorkload> = emptyList()
)

data class ClassroomWorkload(
    val classroom: Classroom,
    val studentCount: Int,
    val assignmentCount: Int,
    val evaluationCount: Int,
    val attachmentsCount: Int
)

@OptIn(ExperimentalCoroutinesApi::class)
class ClassPulseViewModel(
    private val repository: ClassPulseRepository,
    private val preferencesManager: PreferencesManager,
    networkMonitor: NetworkMonitor,
    private val appContext: Context,
    val currentUserId: String
) : ViewModel() {

    private companion object {
        const val TAG = "ClassPulseVM"
        const val STOP_TIMEOUT_MILLIS = 5000L
    }

    private val _actionMessage = MutableSharedFlow<String>(extraBufferCapacity = 8)
    val actionMessage: SharedFlow<String> = _actionMessage.asSharedFlow()

    private val _isBusy = MutableStateFlow(false)
    val isBusy: StateFlow<Boolean> = _isBusy.asStateFlow()

    val isOnline: StateFlow<Boolean> = networkMonitor.isOnlineFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS), true)

    val themeMode: StateFlow<ThemeMode> = preferencesManager.themeModeFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS), ThemeMode.SYSTEM)

    val deadlineAlertsEnabled: StateFlow<Boolean> = preferencesManager.deadlineAlertsEnabledFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS), true)

    val evaluationAlertsEnabled: StateFlow<Boolean> = preferencesManager.evaluationAlertsEnabledFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS), true)

    val profileState: StateFlow<UiState<UserProfile?>> = combine(
        repository.observeUserProfile(currentUserId)
            .map<UserProfile?, UiState<UserProfile?>> { UiState.Success(it) }
            .catch { error ->
                val firestoreError = unwrapFirestoreException(error)
                if (firestoreError == null && error is CancellationException) throw error
                val root = firestoreError ?: error
                Log.w(TAG, "Error observing profile", root)
                emit(UiState.Error(root.localizedMessage ?: "Failed to load profile"))
            },
        repository.observeCachedUserProfile(currentUserId),
        isOnline
    ) { remote, cached, online ->
        when {
            remote is UiState.Success && remote.data != null -> remote
            !online && cached != null -> UiState.Success(cached)
            remote is UiState.Error && cached != null -> UiState.Success(cached)
            else -> remote
        }
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
        initialValue = UiState.Loading
    )

    private val activeRoleFlow: Flow<UserRole?> = profileState
        .map { (it as? UiState.Success)?.data?.roleEnum() }
        .distinctUntilChanged()

    val classroomsState: StateFlow<UiState<List<Classroom>>> = roleScopedWithCache(
        liveFlow = { role -> repository.observeClassrooms(currentUserId, role) },
        cachedFlow = repository.observeCachedClassrooms(currentUserId),
        errorLabel = "classrooms"
    )

    val enrollmentsState: StateFlow<UiState<List<Enrollment>>> = roleScopedWithCache(
        liveFlow = { role -> repository.observeEnrollments(currentUserId, role) },
        cachedFlow = repository.observeCachedEnrollments(currentUserId),
        errorLabel = "enrollments"
    )

    val assignmentsState: StateFlow<UiState<List<Assignment>>> = roleScopedWithCache(
        liveFlow = { role -> repository.observeAssignments(currentUserId, role) },
        cachedFlow = repository.observeCachedAssignments(currentUserId),
        errorLabel = "assignments"
    )

    val evaluationsState: StateFlow<UiState<List<Evaluation>>> = roleScopedWithCache(
        liveFlow = { role -> repository.observeEvaluations(currentUserId, role) },
        cachedFlow = repository.observeCachedEvaluations(currentUserId),
        errorLabel = "evaluations"
    )

    val homeworkProgressState: StateFlow<UiState<List<HomeworkProgress>>> = roleScopedWithCache(
        liveFlow = { role -> repository.observeHomeworkProgress(currentUserId, role) },
        cachedFlow = repository.observeCachedHomeworkProgress(currentUserId),
        errorLabel = "homework progress"
    )

    val parentLinksState: StateFlow<List<ParentLink>> = activeRoleFlow
        .flatMapLatest { role ->
            when (role) {
                UserRole.STUDENT -> repository.observeParentLinksForStudent(currentUserId)
                UserRole.PARENT -> repository.observeParentLinksForParent(currentUserId)
                else -> flowOf(emptyList())
            }
        }
        .catch { error ->
            val firestoreError = unwrapFirestoreException(error)
            if (firestoreError == null && error is CancellationException) throw error
            emit(emptyList())
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS), emptyList())

    /**
     * Teacher analytics covers ONLY classroom workload, attachments, scheduled evaluations,
     * exam samples, and cross-subject exam/project calendar coordination.
     * Zero grading or student completion data is exposed to teachers.
     */
    val teacherAnalytics: StateFlow<TeacherAnalyticsSummary> = combine(
        classroomsState,
        enrollmentsState,
        assignmentsState,
        evaluationsState
    ) { clsState, enrState, asgState, evalState ->
        val classrooms = (clsState as? UiState.Success)?.data.orEmpty()
        val enrollments = (enrState as? UiState.Success)?.data.orEmpty()
        val assignments = (asgState as? UiState.Success)?.data.orEmpty()
        val evaluations = (evalState as? UiState.Success)?.data.orEmpty()

        val uniqueStudents = enrollments.map { it.studentId }.distinct().size
            .coerceAtLeast(classrooms.flatMap { it.studentUids }.filter { it.isNotBlank() }.distinct().size)

        val now = System.currentTimeMillis()
        val myEvaluations = evaluations.filter { it.teacherId == currentUserId }
        val otherSubjectEvaluations = evaluations.filter { it.teacherId != currentUserId }

        val typeCounts = EvaluationType.entries.map { type ->
            type.label to myEvaluations.count { it.typeEnum() == type }
        }

        val enrollmentsByClass = enrollments.groupBy { it.classroomId }
        val assignmentsByClass = assignments.groupBy { it.classroomId }
        val evaluationsByClass = myEvaluations.groupBy { it.classroomId }

        val breakdowns = classrooms.map { classroom ->
            val classAssignments = assignmentsByClass[classroom.id].orEmpty()
            val classEvaluations = evaluationsByClass[classroom.id].orEmpty()
            val studentCount = enrollmentsByClass[classroom.id]?.size
                ?: classroom.studentUids.count { it.isNotBlank() }
            ClassroomWorkload(
                classroom = classroom,
                studentCount = studentCount,
                assignmentCount = classAssignments.size,
                evaluationCount = classEvaluations.size,
                attachmentsCount = classAssignments.sumOf { it.attachments.size }
            )
        }

        TeacherAnalyticsSummary(
            totalClassrooms = classrooms.size,
            totalStudents = uniqueStudents,
            totalAssignments = assignments.size,
            assignmentsWithAttachments = assignments.count { it.attachments.isNotEmpty() },
            upcomingAssignmentsCount = assignments.count { it.dueDateMillis >= now },
            myEvaluationsCount = myEvaluations.size,
            sharedOtherSubjectExamsProjectsCount = otherSubjectEvaluations.size,
            examSamplesCount = myEvaluations.count { it.hasExamSample() },
            evaluationTypeCounts = typeCounts,
            classroomLoadBreakdowns = breakdowns
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS), TeacherAnalyticsSummary())

    init {
        observeNotificationTriggers()
    }

    @OptIn(FlowPreview::class)
    private fun observeNotificationTriggers() {
        viewModelScope.launch(Dispatchers.IO) {
            combine(
                activeRoleFlow,
                assignmentsState,
                evaluationsState,
                homeworkProgressState,
                deadlineAlertsEnabled,
                evaluationAlertsEnabled
            ) { values ->
                @Suppress("UNCHECKED_CAST")
                NotificationSnapshot(
                    role = values[0] as? UserRole,
                    assignments = (values[1] as? UiState.Success<List<Assignment>>)?.data.orEmpty(),
                    evaluations = (values[2] as? UiState.Success<List<Evaluation>>)?.data.orEmpty(),
                    progress = (values[3] as? UiState.Success<List<HomeworkProgress>>)?.data.orEmpty(),
                    deadlineAlerts = values[4] as Boolean,
                    evaluationAlerts = values[5] as Boolean
                )
            }
                .distinctUntilChanged()
                .debounce(250L)
                .collect { snap ->
                val role = snap.role ?: return@collect
                if (role == UserRole.STUDENT || role == UserRole.PARENT) {
                    if (snap.deadlineAlerts) {
                        NotificationHelper.scheduleDeadlineReminders(
                            appContext,
                            snap.assignments,
                            snap.evaluations
                        )
                        val now = System.currentTimeMillis()
                        val within24h = now + 24L * 60L * 60L * 1000L
                        val finishedIds = snap.progress.filter { it.completed }.map { it.assignmentId }.toSet()
                        snap.assignments
                            .filter { it.dueDateMillis in now..within24h && it.id !in finishedIds }
                            .forEach { asg ->
                                val key = "due_asg_${asg.id}"
                                if (!preferencesManager.hasNotified(key)) {
                                    preferencesManager.markNotified(key)
                                    NotificationHelper.showDeadlineNotification(
                                        appContext,
                                        key.hashCode(),
                                        "Deadline Soon: ${asg.title}",
                                        "${asg.subject} homework is due within 24 hours."
                                    )
                                }
                            }
                    }

                    if (snap.evaluationAlerts) {
                        snap.evaluations
                            .filter { it.hasExamSample() }
                            .forEach { eval ->
                                val key = "sample_${eval.id}"
                                if (!preferencesManager.hasNotified(key)) {
                                    preferencesManager.markNotified(key)
                                    NotificationHelper.showUpdateNotification(
                                        appContext,
                                        key.hashCode(),
                                        "Exam Sample Added: ${eval.title}",
                                        "${eval.subject} (${eval.typeEnum().label}) includes practice materials."
                                    )
                                }
                            }
                    }
                } else if (role == UserRole.TEACHER && snap.evaluationAlerts) {
                    // Alert teacher about upcoming other-subject exams/projects in shared cohorts
                    val now = System.currentTimeMillis()
                    val sevenDays = now + 7L * 24L * 60L * 60L * 1000L
                    snap.evaluations
                        .filter { it.teacherId != currentUserId && it.scheduledDateMillis in now..sevenDays }
                        .forEach { eval ->
                            val key = "cohort_eval_${eval.id}"
                            if (!preferencesManager.hasNotified(key)) {
                                preferencesManager.markNotified(key)
                                NotificationHelper.showUpdateNotification(
                                    appContext,
                                    key.hashCode(),
                                    "Class ${eval.typeEnum().label} in ${eval.subject}",
                                    "${eval.teacherName} scheduled \"${eval.title}\" on your shared class calendar."
                                )
                            }
                        }
                }
            }
        }
    }

    private data class NotificationSnapshot(
        val role: UserRole?,
        val assignments: List<Assignment>,
        val evaluations: List<Evaluation>,
        val progress: List<HomeworkProgress>,
        val deadlineAlerts: Boolean,
        val evaluationAlerts: Boolean
    )

    private fun <T> roleScopedWithCache(
        liveFlow: (UserRole) -> Flow<List<T>>,
        cachedFlow: Flow<List<T>>,
        errorLabel: String
    ): StateFlow<UiState<List<T>>> {
        val remoteStateFlow = activeRoleFlow.flatMapLatest { role ->
            if (role == null) {
                flowOf(UiState.Success(emptyList()))
            } else {
                liveFlow(role)
                    .map<List<T>, UiState<List<T>>> { UiState.Success(it) }
                    .catch { error ->
                        val firestoreError = unwrapFirestoreException(error)
                        if (firestoreError == null && error is CancellationException) throw error
                        val root = firestoreError ?: error
                        Log.w(TAG, "Error observing $errorLabel", root)
                        emit(UiState.Error(root.localizedMessage ?: "Failed to load $errorLabel"))
                    }
            }
        }
        return combine(remoteStateFlow, cachedFlow, isOnline) { remote, cached, online ->
            when {
                remote is UiState.Success -> remote
                !online -> UiState.Success(cached)
                remote is UiState.Loading && cached.isNotEmpty() -> UiState.Success(cached)
                remote is UiState.Error && cached.isNotEmpty() -> UiState.Success(cached)
                else -> remote
            }
        }.stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
            initialValue = UiState.Loading
        )
    }

    private fun unwrapFirestoreException(error: Throwable): FirebaseFirestoreException? =
        generateSequence(error) { it.cause }
            .filterIsInstance<FirebaseFirestoreException>()
            .firstOrNull()

    fun setThemeMode(mode: ThemeMode) {
        viewModelScope.launch { preferencesManager.setThemeMode(mode) }
    }

    fun toggleDarkTheme(currentlyDark: Boolean) {
        viewModelScope.launch {
            preferencesManager.setThemeMode(if (currentlyDark) ThemeMode.LIGHT else ThemeMode.DARK)
        }
    }

    fun setDeadlineAlertsEnabled(enabled: Boolean) {
        viewModelScope.launch { preferencesManager.setDeadlineAlertsEnabled(enabled) }
    }

    fun setEvaluationAlertsEnabled(enabled: Boolean) {
        viewModelScope.launch { preferencesManager.setEvaluationAlertsEnabled(enabled) }
    }

    fun sendTestDeadlineNotification() {
        NotificationHelper.showDeadlineNotification(
            appContext,
            9001,
            "ClassPulse Deadline Alert",
            "Notifications are active for upcoming deadlines, evaluations, and exam samples."
        )
    }

    fun createProfile(role: UserRole, displayName: String, email: String) {
        runAction("Welcome to ClassPulse as ${role.label}!") {
            repository.createUserProfile(role, displayName, email).map { }
        }
    }

    fun resetProfileRole() {
        runAction("Role reset — choose your workspace role.") {
            repository.resetProfileForRoleSwitch()
        }
    }

    fun createClassroom(
        name: String,
        subject: String,
        section: String,
        cohortGroup: String,
        teacherName: String
    ) {
        runAction("Classroom created! Share the join code with students.") {
            repository.createClassroom(name, subject, section, cohortGroup, teacherName).map { }
        }
    }

    fun joinClassroom(
        code: String,
        studentName: String,
        studentCode: String?,
        linkedParentIds: List<String>
    ) {
        runAction("Joined classroom!") {
            repository.joinClassroomByCode(code, studentName, studentCode, linkedParentIds).map { }
        }
    }

    fun linkStudent(code: String) {
        runAction("Linked student progress!") {
            repository.linkStudentByCode(code).map { }
        }
    }

    fun createAssignment(
        classroom: Classroom,
        teacherName: String,
        title: String,
        description: String,
        attachments: List<String>,
        dueDateMillis: Long
    ) {
        runAction("Homework assigned to ${classroom.name}") {
            repository.createAssignment(
                classroom = classroom,
                teacherName = teacherName,
                title = title,
                description = description,
                attachments = attachments,
                dueDateMillis = dueDateMillis
            ).map { }
        }
    }

    fun createEvaluation(
        classroom: Classroom,
        teacherName: String,
        title: String,
        type: EvaluationType,
        notes: String,
        examSampleText: String,
        examSampleAttachments: List<String>,
        scheduledDateMillis: Long,
        durationMinutes: Long
    ) {
        runAction("${type.label} added to class calendar") {
            repository.createEvaluation(
                classroom = classroom,
                teacherName = teacherName,
                title = title,
                evaluationType = type,
                notes = notes,
                examSampleText = examSampleText,
                examSampleAttachments = examSampleAttachments,
                scheduledDateMillis = scheduledDateMillis,
                durationMinutes = durationMinutes
            ).map { }
        }
    }

    fun toggleHomeworkFinished(
        assignment: Assignment,
        studentName: String,
        studentCode: String?,
        linkedParentIds: List<String>,
        completed: Boolean
    ) {
        val msg = if (completed) "Marked homework as finished" else "Marked homework as pending"
        runAction(msg) {
            repository.toggleHomeworkFinished(
                assignment = assignment,
                studentName = studentName,
                studentCode = studentCode,
                linkedParentIds = linkedParentIds,
                completed = completed
            )
        }
    }

    fun deleteAssignment(assignmentId: String) {
        runAction("Assignment removed") {
            repository.deleteAssignment(assignmentId)
        }
    }

    fun deleteEvaluation(evaluationId: String) {
        runAction("Evaluation removed") {
            repository.deleteEvaluation(evaluationId)
        }
    }

    private fun runAction(successMessage: String, block: suspend () -> Result<Unit>) {
        viewModelScope.launch {
            _isBusy.value = true
            try {
                val result = block()
                result.onSuccess {
                    _actionMessage.tryEmit(successMessage)
                }.onFailure { err ->
                    _actionMessage.tryEmit(err.localizedMessage ?: "Action failed")
                }
            } finally {
                _isBusy.value = false
            }
        }
    }
}
