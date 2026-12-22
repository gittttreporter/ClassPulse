package com.example.ui.dashboard

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowForward
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.AttachFile
import androidx.compose.material.icons.outlined.CalendarMonth
import androidx.compose.material.icons.outlined.Class
import androidx.compose.material.icons.outlined.GroupAdd
import androidx.compose.material.icons.outlined.Link
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import com.example.data.model.Enrollment
import com.example.data.model.Evaluation
import com.example.data.model.HomeworkProgress
import com.example.data.model.ParentLink
import com.example.data.model.UserProfile
import com.example.data.model.UserRole
import com.example.ui.components.CopyableCodeChip
import com.example.ui.components.DateFormatters
import com.example.ui.components.EmptyStateCard
import com.example.ui.components.MetricTile
import com.example.ui.components.StatusPill
import com.example.ui.theme.LocalSemanticColors

@Composable
fun DashboardScreen(
    profile: UserProfile,
    classrooms: List<Classroom>,
    enrollments: List<Enrollment>,
    assignments: List<Assignment>,
    evaluations: List<Evaluation>,
    homeworkProgress: List<HomeworkProgress>,
    parentLinks: List<ParentLink>,
    onNavigateToAssignments: () -> Unit,
    onNavigateToCalendar: () -> Unit,
    onNavigateToAnalytics: () -> Unit,
    onCreateClassroom: (name: String, subject: String, section: String, cohortGroup: String) -> Unit,
    onJoinClassroom: (code: String) -> Unit,
    onLinkStudent: (code: String) -> Unit,
    onOpenAssignment: (Assignment) -> Unit,
    onCopiedCode: () -> Unit
) {
    val role = profile.roleEnum()
    val semantics = LocalSemanticColors.current

    var showCreateClassDialog by remember { mutableStateOf(false) }
    var showJoinClassDialog by remember { mutableStateOf(false) }
    var showLinkStudentDialog by remember { mutableStateOf(false) }
    var selectedChildId by remember(parentLinks) {
        mutableStateOf(parentLinks.firstOrNull()?.studentId)
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        item {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    text = "Hello, ${profile.displayName.substringBefore(" ")}",
                    style = MaterialTheme.typography.headlineLarge,
                    color = MaterialTheme.colorScheme.onBackground
                )
                Text(
                    text = when (role) {
                        UserRole.TEACHER -> "Your classes, homework attachments, and shared exam calendar"
                        UserRole.STUDENT -> "Upcoming homework, attachments, exam samples, and calendar dates"
                        UserRole.PARENT -> "Real-time view of your child's finished homework and upcoming exams"
                    },
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        if (role == UserRole.PARENT && parentLinks.isNotEmpty()) {
            item {
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(parentLinks, key = { it.id }) { link ->
                        FilterChip(
                            selected = selectedChildId == link.studentId,
                            onClick = { selectedChildId = link.studentId },
                            label = { Text(link.studentName) },
                            modifier = Modifier.testTag("child_chip_${link.studentId}")
                        )
                    }
                }
            }
        }

        // Quick KPI Row
        item {
            when (role) {
                UserRole.TEACHER -> {
                    val studentCount = enrollments.map { it.studentId }.distinct().size
                        .coerceAtLeast(classrooms.flatMap { it.studentUids }.filter { it.isNotBlank() }.distinct().size)
                    val sharedExamsProjects = evaluations.count { it.teacherId != profile.userId }
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            MetricTile("Classes", "${classrooms.size}", MaterialTheme.colorScheme.primary, Modifier.weight(1f))
                            MetricTile("Students", "$studentCount", MaterialTheme.colorScheme.secondary, Modifier.weight(1f))
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            MetricTile("Assigned Tasks", "${assignments.size}", MaterialTheme.colorScheme.tertiary, Modifier.weight(1f))
                            MetricTile("Other Exams", "$sharedExamsProjects", semantics.pending, Modifier.weight(1f))
                        }
                    }
                }
                UserRole.STUDENT -> {
                    val finishedIds = homeworkProgress.filter { it.completed }.map { it.assignmentId }.toSet()
                    val finishedCount = assignments.count { it.id in finishedIds }
                    val pendingCount = (assignments.size - finishedCount).coerceAtLeast(0)
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        MetricTile("Classes", "${classrooms.size}", MaterialTheme.colorScheme.primary, Modifier.weight(1f))
                        MetricTile("Pending", "$pendingCount", semantics.pending, Modifier.weight(1f))
                        MetricTile("Finished", "$finishedCount", semantics.graded, Modifier.weight(1f))
                    }
                }
                UserRole.PARENT -> {
                    val childProgress = if (selectedChildId != null) {
                        homeworkProgress.filter { it.studentId == selectedChildId && it.completed }
                    } else {
                        homeworkProgress.filter { it.completed }
                    }
                    val childAssignments = if (selectedChildId != null) {
                        val childClassIds = enrollments.filter { it.studentId == selectedChildId }.map { it.classroomId }.toSet()
                        if (childClassIds.isEmpty()) assignments else assignments.filter { it.classroomId in childClassIds }
                    } else assignments
                    val finishedIds = childProgress.map { it.assignmentId }.toSet()
                    val finishedCount = childAssignments.count { it.id in finishedIds }
                    val pendingCount = (childAssignments.size - finishedCount).coerceAtLeast(0)
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        MetricTile("Pending", "$pendingCount", semantics.pending, Modifier.weight(1f))
                        MetricTile("Finished", "$finishedCount", semantics.graded, Modifier.weight(1f))
                        MetricTile("Evaluations", "${evaluations.size}", MaterialTheme.colorScheme.tertiary, Modifier.weight(1f))
                    }
                }
            }
        }

        // Student link code sharing banner
        if (role == UserRole.STUDENT && !profile.studentCode.isNullOrBlank()) {
            item {
                Card(
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    shape = MaterialTheme.shapes.medium
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(14.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Parent Link Code",
                                style = MaterialTheme.typography.titleSmall,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = "Only linked parents can see which homework you mark finished.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        CopyableCodeChip(
                            label = "Code",
                            code = profile.studentCode,
                            onCopied = onCopiedCode
                        )
                    }
                }
            }
        }

        // Quick Actions Strip
        item {
            LazyRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                when (role) {
                    UserRole.TEACHER -> {
                        item {
                            Button(
                                onClick = { showCreateClassDialog = true },
                                modifier = Modifier.testTag("dashboard_create_class_btn")
                            ) {
                                Icon(Icons.Outlined.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.size(6.dp))
                                Text("New Class")
                            }
                        }
                        item {
                            OutlinedButton(onClick = onNavigateToAssignments) {
                                Text("Assign Homework")
                            }
                        }
                        item {
                            OutlinedButton(onClick = onNavigateToCalendar) {
                                Icon(Icons.Outlined.CalendarMonth, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.size(6.dp))
                                Text("Schedule Eval")
                            }
                        }
                        item {
                            OutlinedButton(onClick = onNavigateToAnalytics) {
                                Text("Analytics")
                            }
                        }
                    }
                    UserRole.STUDENT -> {
                        item {
                            Button(
                                onClick = { showJoinClassDialog = true },
                                modifier = Modifier.testTag("dashboard_join_class_btn")
                            ) {
                                Icon(Icons.Outlined.GroupAdd, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.size(6.dp))
                                Text("Join Class")
                            }
                        }
                        item {
                            OutlinedButton(onClick = onNavigateToAssignments) {
                                Text("View Homework")
                            }
                        }
                        item {
                            OutlinedButton(onClick = onNavigateToCalendar) {
                                Text("Exam Calendar")
                            }
                        }
                    }
                    UserRole.PARENT -> {
                        item {
                            Button(
                                onClick = { showLinkStudentDialog = true },
                                modifier = Modifier.testTag("dashboard_link_student_btn")
                            ) {
                                Icon(Icons.Outlined.Link, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.size(6.dp))
                                Text("Link Child")
                            }
                        }
                        item {
                            OutlinedButton(onClick = onNavigateToAssignments) {
                                Text("Homework Status")
                            }
                        }
                        item {
                            OutlinedButton(onClick = onNavigateToCalendar) {
                                Text("Exams & Samples")
                            }
                        }
                    }
                }
            }
        }

        // Classrooms Section
        item {
            SectionHeader(
                title = if (role == UserRole.PARENT) "Enrolled Classes" else "My Classes",
                actionLabel = null,
                onAction = null
            )
        }

        if (classrooms.isEmpty()) {
            item {
                when (role) {
                    UserRole.TEACHER -> EmptyStateCard(
                        title = "No classrooms yet",
                        subtitle = "Create a classroom to generate a join code and coordinate exams with other subject teachers.",
                        actionLabel = "Create Class",
                        onAction = { showCreateClassDialog = true }
                    )
                    UserRole.STUDENT -> EmptyStateCard(
                        title = "Join your first classroom",
                        subtitle = "Enter the class join code shared by your teacher to unlock homework, attachments, and exam samples.",
                        actionLabel = "Join with Code",
                        onAction = { showJoinClassDialog = true }
                    )
                    UserRole.PARENT -> EmptyStateCard(
                        title = "Link your child's account",
                        subtitle = "Ask your child for their ClassPulse Parent Link Code to see their finished homework and exam calendar.",
                        actionLabel = "Enter Student Code",
                        onAction = { showLinkStudentDialog = true }
                    )
                }
            }
        } else {
            item {
                LazyRow(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    items(classrooms, key = { it.id }) { classroom ->
                        ClassroomCard(
                            classroom = classroom,
                            showJoinCode = role == UserRole.TEACHER,
                            onCopiedCode = onCopiedCode
                        )
                    }
                }
            }
        }

        // Upcoming Homework Section
        item {
            SectionHeader(
                title = "Upcoming Homework",
                actionLabel = "See all",
                onAction = onNavigateToAssignments
            )
        }

        val upcomingAssignments = assignments.take(4)
        if (upcomingAssignments.isEmpty()) {
            item {
                EmptyStateCard(
                    title = "All caught up",
                    subtitle = "No upcoming homework posted yet.",
                    showIllustration = false
                )
            }
        } else {
            items(upcomingAssignments, key = { it.id }) { assignment ->
                val isFinished = homeworkProgress.any {
                    it.assignmentId == assignment.id &&
                        it.completed &&
                        (role != UserRole.PARENT || selectedChildId == null || it.studentId == selectedChildId)
                }
                Card(
                    shape = MaterialTheme.shapes.medium,
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(MaterialTheme.shapes.medium)
                        .clickable { onOpenAssignment(assignment) }
                        .testTag("dashboard_assignment_${assignment.id}")
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(14.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Text(
                                text = "${assignment.subject} • ${assignment.classroomName}",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.secondary
                            )
                            Text(
                                text = assignment.title,
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.onSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Text(
                                    text = DateFormatters.formatDueRelative(assignment.dueDateMillis),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                if (assignment.attachments.isNotEmpty()) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(2.dp)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Outlined.AttachFile,
                                            contentDescription = null,
                                            modifier = Modifier.size(13.dp),
                                            tint = MaterialTheme.colorScheme.primary
                                        )
                                        Text(
                                            text = "${assignment.attachments.size}",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.primary
                                        )
                                    }
                                }
                            }
                        }
                        Spacer(Modifier.size(8.dp))
                        when (role) {
                            UserRole.TEACHER -> {
                                val attachCount = assignment.attachments.size
                                StatusPill(
                                    text = if (attachCount > 0) "$attachCount attached" else "Assigned",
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
                }
            }
        }

        // Next Evaluations Section
        val upcomingEvals = evaluations.filter { it.scheduledDateMillis >= System.currentTimeMillis() - 86400000L }.take(3)
        if (upcomingEvals.isNotEmpty()) {
            item {
                SectionHeader(
                    title = "Next Evaluations",
                    actionLabel = "Calendar",
                    onAction = onNavigateToCalendar
                )
            }
            items(upcomingEvals, key = { it.id }) { eval ->
                val isOtherSubject = role == UserRole.TEACHER && eval.teacherId != profile.userId
                Card(
                    shape = MaterialTheme.shapes.medium,
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    border = BorderStroke(
                        1.dp,
                        if (isOtherSubject) MaterialTheme.colorScheme.primary.copy(alpha = 0.45f)
                        else MaterialTheme.colorScheme.outlineVariant
                    ),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(14.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text(
                                text = buildString {
                                    append("${eval.typeEnum().label} • ${eval.subject}")
                                    if (isOtherSubject) append(" (${eval.teacherName})")
                                },
                                style = MaterialTheme.typography.labelMedium,
                                color = if (isOtherSubject) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.tertiary
                            )
                            Text(
                                text = eval.title,
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = DateFormatters.formatDateTime(eval.scheduledDateMillis),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        StatusPill(
                            text = if (isOtherSubject) "Other Subject" else "${eval.durationMinutes} min",
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                }
            }
        }
    }

    if (showCreateClassDialog) {
        CreateClassroomDialog(
            onDismiss = { showCreateClassDialog = false },
            onConfirm = { name, subject, section, cohortGroup ->
                showCreateClassDialog = false
                onCreateClassroom(name, subject, section, cohortGroup)
            }
        )
    }

    if (showJoinClassDialog) {
        CodeEntryDialog(
            title = "Join Classroom",
            label = "Class Join Code (e.g. BIO4821)",
            confirmLabel = "Join Class",
            onDismiss = { showJoinClassDialog = false },
            onConfirm = { code ->
                showJoinClassDialog = false
                onJoinClassroom(code)
            }
        )
    }

    if (showLinkStudentDialog) {
        CodeEntryDialog(
            title = "Link Student Progress",
            label = "Student Link Code (e.g. STU7K4M9)",
            confirmLabel = "Link Child",
            onDismiss = { showLinkStudentDialog = false },
            onConfirm = { code ->
                showLinkStudentDialog = false
                onLinkStudent(code)
            }
        )
    }
}

@Composable
private fun SectionHeader(
    title: String,
    actionLabel: String?,
    onAction: (() -> Unit)?
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = title,
            style = MaterialTheme.typography.titleLarge,
            color = MaterialTheme.colorScheme.onBackground
        )
        if (actionLabel != null && onAction != null) {
            TextButton(onClick = onAction) {
                Text(actionLabel)
                Spacer(Modifier.size(4.dp))
                Icon(Icons.AutoMirrored.Outlined.ArrowForward, contentDescription = null, modifier = Modifier.size(16.dp))
            }
        }
    }
}

@Composable
private fun ClassroomCard(
    classroom: Classroom,
    showJoinCode: Boolean,
    onCopiedCode: () -> Unit
) {
    Card(
        shape = MaterialTheme.shapes.medium,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier.size(width = 238.dp, height = 160.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(14.dp),
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Class,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.secondary,
                        modifier = Modifier.size(16.dp)
                    )
                    Text(
                        text = classroom.subject,
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.secondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Text(
                    text = classroom.name,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                val subtitle = listOfNotNull(
                    classroom.cohortGroup.takeIf { it.isNotBlank() },
                    classroom.section.takeIf { it.isNotBlank() }
                ).joinToString(" • ").ifBlank { classroom.teacherName }
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            if (showJoinCode) {
                CopyableCodeChip(
                    label = "Join",
                    code = classroom.classCode,
                    onCopied = onCopiedCode
                )
            } else {
                Surface(
                    color = MaterialTheme.colorScheme.surfaceVariant,
                    shape = MaterialTheme.shapes.extraSmall
                ) {
                    Text(
                        text = "Teacher: ${classroom.teacherName}",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
    }
}

@Composable
private fun CreateClassroomDialog(
    onDismiss: () -> Unit,
    onConfirm: (name: String, subject: String, section: String, cohortGroup: String) -> Unit
) {
    var name by remember { mutableStateOf("") }
    var subject by remember { mutableStateOf("") }
    var section by remember { mutableStateOf("") }
    var cohortGroup by remember { mutableStateOf("") }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Create Classroom") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { if (it.length <= 80) name = it },
                    label = { Text("Class Name (e.g. Biology 10A)") },
                    singleLine = true,
                    modifier = Modifier.testTag("create_class_name_input")
                )
                OutlinedTextField(
                    value = subject,
                    onValueChange = { if (it.length <= 60) subject = it },
                    label = { Text("Subject (e.g. Biology)") },
                    singleLine = true,
                    modifier = Modifier.testTag("create_class_subject_input")
                )
                OutlinedTextField(
                    value = cohortGroup,
                    onValueChange = { if (it.length <= 40) cohortGroup = it },
                    label = { Text("Class Group / Cohort (e.g. Grade 10-A)") },
                    supportingText = {
                        Text("Teachers using the same Class Group see each other's exams & projects on their calendar.")
                    },
                    singleLine = true,
                    modifier = Modifier.testTag("create_class_cohort_input")
                )
                OutlinedTextField(
                    value = section,
                    onValueChange = { if (it.length <= 40) section = it },
                    label = { Text("Room / Period (optional)") },
                    singleLine = true,
                    modifier = Modifier.testTag("create_class_section_input")
                )
            }
        },
        confirmButton = {
            Button(
                onClick = { onConfirm(name, subject, section, cohortGroup) },
                enabled = name.isNotBlank() && subject.isNotBlank(),
                modifier = Modifier.testTag("create_class_confirm_btn")
            ) {
                Text("Create")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}

@Composable
private fun CodeEntryDialog(
    title: String,
    label: String,
    confirmLabel: String,
    onDismiss: () -> Unit,
    onConfirm: (String) -> Unit
) {
    var code by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            OutlinedTextField(
                value = code,
                onValueChange = { if (it.length <= 20) code = it.uppercase() },
                label = { Text(label) },
                singleLine = true,
                modifier = Modifier.testTag("code_entry_input")
            )
        },
        confirmButton = {
            Button(
                onClick = { onConfirm(code) },
                enabled = code.trim().length >= 4,
                modifier = Modifier.testTag("code_entry_confirm_btn")
            ) {
                Text(confirmLabel)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}
