package com.example.ui.assignments

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.AttachFile
import androidx.compose.material.icons.outlined.CalendarToday
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.RadioButtonUnchecked
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.model.Assignment
import com.example.data.model.Classroom
import com.example.data.model.HomeworkProgress
import com.example.data.model.UserProfile
import com.example.data.model.UserRole
import com.example.ui.components.AttachmentPickerSection
import com.example.ui.components.AttachmentsList
import com.example.ui.components.DateFormatters
import com.example.ui.components.EmptyStateCard
import com.example.ui.components.StatusPill
import com.example.ui.theme.LocalSemanticColors
import java.util.Calendar
import java.util.TimeZone

enum class AssignmentFilter(val label: String) {
    ALL("All"),
    PENDING("Pending"),
    FINISHED("Finished")
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AssignmentsScreen(
    profile: UserProfile,
    classrooms: List<Classroom>,
    assignments: List<Assignment>,
    homeworkProgress: List<HomeworkProgress>,
    initialSelectedAssignment: Assignment? = null,
    onClearInitialAssignment: () -> Unit = {},
    onCreateAssignment: (Classroom, String, String, List<String>, Long) -> Unit,
    onDeleteAssignment: (String) -> Unit,
    onToggleHomeworkFinished: (Assignment, Boolean) -> Unit
) {
    val role = profile.roleEnum()
    val semantics = LocalSemanticColors.current

    var selectedFilter by remember { mutableStateOf(AssignmentFilter.ALL) }
    var selectedClassroomId by remember { mutableStateOf<String?>(null) }
    var showCreateDialog by remember { mutableStateOf(false) }
    var activeAssignment by remember(initialSelectedAssignment) { mutableStateOf(initialSelectedAssignment) }

    val finishedAssignmentIds = remember(homeworkProgress) {
        homeworkProgress.filter { it.completed }.map { it.assignmentId }.toSet()
    }

    val filteredAssignments = remember(assignments, finishedAssignmentIds, selectedFilter, selectedClassroomId, role) {
        assignments.filter { asg ->
            val classMatch = selectedClassroomId == null || asg.classroomId == selectedClassroomId
            if (!classMatch) return@filter false
            if (role == UserRole.TEACHER || selectedFilter == AssignmentFilter.ALL) return@filter true

            val isFinished = asg.id in finishedAssignmentIds
            when (selectedFilter) {
                AssignmentFilter.PENDING -> !isFinished
                AssignmentFilter.FINISHED -> isFinished
                AssignmentFilter.ALL -> true
            }
        }
    }

    Scaffold(
        floatingActionButton = {
            if (role == UserRole.TEACHER && classrooms.isNotEmpty()) {
                ExtendedFloatingActionButton(
                    onClick = { showCreateDialog = true },
                    icon = { Icon(Icons.Outlined.Add, contentDescription = null) },
                    text = { Text("Assign Homework") },
                    containerColor = MaterialTheme.colorScheme.primary,
                    contentColor = MaterialTheme.colorScheme.onPrimary,
                    modifier = Modifier.testTag("create_assignment_fab")
                )
            }
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
        ) {
            Column(
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                if (classrooms.size > 1) {
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        item {
                            FilterChip(
                                selected = selectedClassroomId == null,
                                onClick = { selectedClassroomId = null },
                                label = { Text("All Classes") }
                            )
                        }
                        items(classrooms, key = { it.id }) { cls ->
                            FilterChip(
                                selected = selectedClassroomId == cls.id,
                                onClick = {
                                    selectedClassroomId = if (selectedClassroomId == cls.id) null else cls.id
                                },
                                label = { Text(cls.name) }
                            )
                        }
                    }
                }

                if (role != UserRole.TEACHER) {
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(AssignmentFilter.entries) { filter ->
                            FilterChip(
                                selected = selectedFilter == filter,
                                onClick = { selectedFilter = filter },
                                label = { Text(filter.label) },
                                modifier = Modifier.testTag("filter_${filter.name.lowercase()}")
                            )
                        }
                    }
                }
            }

            if (filteredAssignments.isEmpty()) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(16.dp),
                    contentAlignment = Alignment.Center
                ) {
                    EmptyStateCard(
                        title = "No assignments here",
                        subtitle = when (role) {
                            UserRole.TEACHER -> if (classrooms.isEmpty()) {
                                "Create a classroom on the Dashboard first, then assign homework."
                            } else {
                                "Tap 'Assign Homework' to publish tasks and attachments."
                            }
                            UserRole.STUDENT -> "You have no homework matching this filter."
                            UserRole.PARENT -> "No assignments found for this filter."
                        },
                        actionLabel = if (role == UserRole.TEACHER && classrooms.isNotEmpty()) "Assign Homework" else null,
                        onAction = if (role == UserRole.TEACHER && classrooms.isNotEmpty()) {
                            { showCreateDialog = true }
                        } else null
                    )
                }
            } else {
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 92.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    items(filteredAssignments, key = { it.id }) { assignment ->
                        val progressItems = homeworkProgress.filter { it.assignmentId == assignment.id }
                        val myProgress = progressItems.firstOrNull()
                        val isFinished = progressItems.any { it.completed }

                        Card(
                            shape = MaterialTheme.shapes.medium,
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(MaterialTheme.shapes.medium)
                                .clickable { activeAssignment = assignment }
                                .testTag("assignment_card_${assignment.id}")
                        ) {
                            Column(
                                modifier = Modifier.padding(16.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = "${assignment.subject} • ${assignment.classroomName}",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = MaterialTheme.colorScheme.secondary
                                    )
                                    when (role) {
                                        UserRole.TEACHER -> {
                                            StatusPill(
                                                text = if (assignment.attachments.isNotEmpty()) {
                                                    "${assignment.attachments.size} attachment(s)"
                                                } else {
                                                    "Published"
                                                },
                                                color = MaterialTheme.colorScheme.primary
                                            )
                                        }
                                        UserRole.STUDENT, UserRole.PARENT -> {
                                            when {
                                                isFinished -> StatusPill("Finished", semantics.graded)
                                                assignment.dueDateMillis < System.currentTimeMillis() -> StatusPill("Overdue", semantics.overdue)
                                                else -> StatusPill("Pending", semantics.pending)
                                            }
                                        }
                                    }
                                }

                                Text(
                                    text = assignment.title,
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.onSurface
                                )

                                if (assignment.description.isNotBlank()) {
                                    Text(
                                        text = assignment.description,
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }

                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = DateFormatters.formatDueRelative(assignment.dueDateMillis),
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )

                                    if (role == UserRole.STUDENT) {
                                        val completed = myProgress?.completed == true
                                        TextButton(
                                            onClick = { onToggleHomeworkFinished(assignment, !completed) },
                                            modifier = Modifier.testTag("toggle_finished_${assignment.id}")
                                        ) {
                                            Icon(
                                                imageVector = if (completed) Icons.Outlined.CheckCircle else Icons.Outlined.RadioButtonUnchecked,
                                                contentDescription = null,
                                                tint = if (completed) semantics.graded else MaterialTheme.colorScheme.primary,
                                                modifier = Modifier.size(18.dp)
                                            )
                                            Spacer(Modifier.size(6.dp))
                                            Text(if (completed) "Finished" else "Mark Finished")
                                        }
                                    } else if (assignment.attachments.isNotEmpty()) {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                                        ) {
                                            Icon(
                                                imageVector = Icons.Outlined.AttachFile,
                                                contentDescription = null,
                                                modifier = Modifier.size(15.dp),
                                                tint = MaterialTheme.colorScheme.primary
                                            )
                                            Text(
                                                text = "${assignment.attachments.size} file(s)",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.primary
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (showCreateDialog) {
        CreateAssignmentDialog(
            classrooms = classrooms,
            onDismiss = { showCreateDialog = false },
            onConfirm = { classroom, title, desc, attachments, dueMillis ->
                showCreateDialog = false
                onCreateAssignment(classroom, title, desc, attachments, dueMillis)
            }
        )
    }

    val currentAsg = activeAssignment
    if (currentAsg != null) {
        val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        val progressList = homeworkProgress.filter { it.assignmentId == currentAsg.id }

        ModalBottomSheet(
            onDismissRequest = {
                activeAssignment = null
                onClearInitialAssignment()
            },
            sheetState = sheetState
        ) {
            when (role) {
                UserRole.TEACHER -> TeacherAssignmentDetailSheet(
                    assignment = currentAsg,
                    onDeleteAssignment = {
                        activeAssignment = null
                        onClearInitialAssignment()
                        onDeleteAssignment(currentAsg.id)
                    }
                )
                UserRole.STUDENT -> StudentAssignmentDetailSheet(
                    assignment = currentAsg,
                    progress = progressList.firstOrNull(),
                    onToggleFinished = { completed ->
                        onToggleHomeworkFinished(currentAsg, completed)
                    }
                )
                UserRole.PARENT -> ParentAssignmentDetailSheet(
                    assignment = currentAsg,
                    progressList = progressList
                )
            }
        }
    }
}

@Composable
private fun TeacherAssignmentDetailSheet(
    assignment: Assignment,
    onDeleteAssignment: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "${assignment.subject} • ${assignment.classroomName}",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.secondary
                )
                Text(
                    text = assignment.title,
                    style = MaterialTheme.typography.headlineSmall
                )
            }
            IconButton(onClick = onDeleteAssignment) {
                Icon(
                    imageVector = Icons.Outlined.DeleteOutline,
                    contentDescription = "Delete assignment",
                    tint = MaterialTheme.colorScheme.error
                )
            }
        }

        Text(
            text = DateFormatters.formatDateTime(assignment.dueDateMillis),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        if (assignment.description.isNotBlank()) {
            Text(text = assignment.description, style = MaterialTheme.typography.bodyMedium)
        }

        AttachmentsList(attachments = assignment.attachmentItems())

        HorizontalDivider()

        Surface(
            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
            shape = MaterialTheme.shapes.medium,
            modifier = Modifier.fillMaxWidth()
        ) {
            Row(
                modifier = Modifier.padding(14.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Icon(
                    imageVector = Icons.Outlined.Lock,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(18.dp)
                )
                Text(
                    text = "Students mark homework finished privately for their parents only. Teachers do not view student completion status.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        Spacer(Modifier.height(24.dp))
    }
}

@Composable
private fun StudentAssignmentDetailSheet(
    assignment: Assignment,
    progress: HomeworkProgress?,
    onToggleFinished: (Boolean) -> Unit
) {
    val semantics = LocalSemanticColors.current
    val isFinished = progress?.completed == true

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Text(
            text = "${assignment.subject} • ${assignment.classroomName}",
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.secondary
        )
        Text(text = assignment.title, style = MaterialTheme.typography.headlineSmall)
        Text(
            text = "Teacher: ${assignment.teacherName} • ${DateFormatters.formatDateTime(assignment.dueDateMillis)}",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        if (assignment.description.isNotBlank()) {
            Text(text = assignment.description, style = MaterialTheme.typography.bodyMedium)
        }

        AttachmentsList(attachments = assignment.attachmentItems())

        HorizontalDivider()

        if (isFinished && (progress?.completedAtMillis ?: 0L) > 0L) {
            Text(
                text = "Marked finished on ${DateFormatters.formatDateTime(progress!!.completedAtMillis)}. Visible only to you and linked parents.",
                style = MaterialTheme.typography.bodySmall,
                color = semantics.graded
            )
        } else {
            Text(
                text = "Only you and your linked parents can see when you mark this finished.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }

        Button(
            onClick = { onToggleFinished(!isFinished) },
            colors = ButtonDefaults.buttonColors(
                containerColor = if (isFinished) semantics.graded else MaterialTheme.colorScheme.primary
            ),
            modifier = Modifier
                .fillMaxWidth()
                .height(50.dp)
                .testTag("sheet_mark_finished_btn")
        ) {
            Icon(
                imageVector = if (isFinished) Icons.Outlined.CheckCircle else Icons.Outlined.RadioButtonUnchecked,
                contentDescription = null,
                modifier = Modifier.size(18.dp)
            )
            Spacer(Modifier.size(8.dp))
            Text(if (isFinished) "Finished (Tap to Undo)" else "Mark as Finished")
        }

        Spacer(Modifier.height(24.dp))
    }
}

@Composable
private fun ParentAssignmentDetailSheet(
    assignment: Assignment,
    progressList: List<HomeworkProgress>
) {
    val semantics = LocalSemanticColors.current
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Text(
            text = "${assignment.subject} • ${assignment.classroomName}",
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.secondary
        )
        Text(text = assignment.title, style = MaterialTheme.typography.headlineSmall)
        Text(
            text = "Teacher: ${assignment.teacherName} • ${DateFormatters.formatDateTime(assignment.dueDateMillis)}",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        if (assignment.description.isNotBlank()) {
            Text(text = assignment.description, style = MaterialTheme.typography.bodyMedium)
        }

        AttachmentsList(attachments = assignment.attachmentItems())

        HorizontalDivider()

        Text(
            text = "Student Completion Status",
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Bold
        )

        val finishedEntries = progressList.filter { it.completed }
        if (finishedEntries.isEmpty()) {
            StatusPill("Not marked finished yet", semantics.pending)
        } else {
            finishedEntries.forEach { prog ->
                Card(
                    colors = CardDefaults.cardColors(containerColor = semantics.graded.copy(alpha = 0.12f)),
                    shape = MaterialTheme.shapes.medium
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(14.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column {
                            Text(
                                text = prog.studentName,
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold
                            )
                            if (prog.completedAtMillis > 0L) {
                                Text(
                                    text = "Finished ${DateFormatters.formatDateTime(prog.completedAtMillis)}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                        StatusPill("Finished", semantics.graded)
                    }
                }
            }
        }
        Spacer(Modifier.height(24.dp))
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun CreateAssignmentDialog(
    classrooms: List<Classroom>,
    onDismiss: () -> Unit,
    onConfirm: (Classroom, String, String, List<String>, Long) -> Unit
) {
    var selectedClass by remember(classrooms) { mutableStateOf(classrooms.first()) }
    var classMenuOpen by remember { mutableStateOf(false) }
    var title by remember { mutableStateOf("") }
    var description by remember { mutableStateOf("") }
    var attachments by remember { mutableStateOf<List<String>>(emptyList()) }
    var dueDateMillis by remember {
        mutableStateOf(System.currentTimeMillis() + 2L * 24L * 60L * 60L * 1000L)
    }
    var showDatePicker by remember { mutableStateOf(false) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Assign Homework") },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Box {
                    OutlinedButton(
                        onClick = { classMenuOpen = true },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text("Class: ${selectedClass.name}")
                    }
                    DropdownMenu(
                        expanded = classMenuOpen,
                        onDismissRequest = { classMenuOpen = false }
                    ) {
                        classrooms.forEach { cls ->
                            DropdownMenuItem(
                                text = { Text("${cls.name} (${cls.subject})") },
                                onClick = {
                                    selectedClass = cls
                                    classMenuOpen = false
                                }
                            )
                        }
                    }
                }

                OutlinedTextField(
                    value = title,
                    onValueChange = { if (it.length <= 120) title = it },
                    label = { Text("Homework Title") },
                    singleLine = true,
                    modifier = Modifier.testTag("assignment_title_input")
                )

                OutlinedTextField(
                    value = description,
                    onValueChange = { if (it.length <= 2000) description = it },
                    label = { Text("Instructions") },
                    minLines = 3,
                    modifier = Modifier.testTag("assignment_desc_input")
                )

                AttachmentPickerSection(
                    attachments = attachments,
                    onAttachmentsChange = { attachments = it },
                    sectionTitle = "Homework Attachments"
                )

                OutlinedButton(
                    onClick = { showDatePicker = true },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Icon(Icons.Outlined.CalendarToday, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.size(8.dp))
                    Text("Due: ${DateFormatters.formatDateTime(dueDateMillis)}")
                }
            }
        },
        confirmButton = {
            Button(
                onClick = { onConfirm(selectedClass, title, description, attachments, dueDateMillis) },
                enabled = title.isNotBlank(),
                modifier = Modifier.testTag("assignment_confirm_btn")
            ) {
                Text("Assign")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )

    if (showDatePicker) {
        val pickerState = rememberDatePickerState(initialSelectedDateMillis = dueDateMillis)
        DatePickerDialog(
            onDismissRequest = { showDatePicker = false },
            confirmButton = {
                TextButton(onClick = {
                    pickerState.selectedDateMillis?.let { utc ->
                        dueDateMillis = utcDateMillisToLocalEndOfDay(utc)
                    }
                    showDatePicker = false
                }) { Text("OK") }
            },
            dismissButton = {
                TextButton(onClick = { showDatePicker = false }) { Text("Cancel") }
            }
        ) {
            DatePicker(state = pickerState)
        }
    }
}

fun utcDateMillisToLocalEndOfDay(utcMillis: Long): Long {
    val utcCal = Calendar.getInstance(TimeZone.getTimeZone("UTC")).apply { timeInMillis = utcMillis }
    val localCal = Calendar.getInstance().apply {
        set(
            utcCal.get(Calendar.YEAR),
            utcCal.get(Calendar.MONTH),
            utcCal.get(Calendar.DAY_OF_MONTH),
            23,
            59,
            0
        )
        set(Calendar.MILLISECOND, 0)
    }
    return localCal.timeInMillis
}
