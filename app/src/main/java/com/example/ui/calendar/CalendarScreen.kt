package com.example.ui.calendar

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.outlined.KeyboardArrowRight
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.CalendarToday
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material.icons.outlined.Groups
import androidx.compose.material.icons.outlined.WarningAmber
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.example.data.model.Assignment
import com.example.data.model.Classroom
import com.example.data.model.Evaluation
import com.example.data.model.EvaluationType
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

private data class DayKey(val year: Int, val month: Int, val day: Int)

private fun millisToDayKey(millis: Long): DayKey {
    val cal = Calendar.getInstance().apply { timeInMillis = millis }
    return DayKey(
        cal.get(Calendar.YEAR),
        cal.get(Calendar.MONTH),
        cal.get(Calendar.DAY_OF_MONTH)
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CalendarScreen(
    profile: UserProfile,
    classrooms: List<Classroom>,
    assignments: List<Assignment>,
    evaluations: List<Evaluation>,
    onCreateEvaluation: (
        classroom: Classroom,
        title: String,
        type: EvaluationType,
        notes: String,
        examSampleText: String,
        examSampleAttachments: List<String>,
        scheduledDateMillis: Long,
        durationMinutes: Long
    ) -> Unit,
    onDeleteEvaluation: (String) -> Unit
) {
    val role = profile.roleEnum()
    val semantics = LocalSemanticColors.current
    val todayKey = remember { millisToDayKey(System.currentTimeMillis()) }

    var displayedMonthCal by remember {
        mutableStateOf(Calendar.getInstance().apply {
            set(Calendar.DAY_OF_MONTH, 1)
        })
    }
    var selectedDay by remember { mutableStateOf(todayKey) }
    var showCreateDialog by remember { mutableStateOf(false) }
    var activeEvaluation by remember { mutableStateOf<Evaluation?>(null) }

    val evalsByDay = remember(evaluations) {
        evaluations.groupBy { millisToDayKey(it.scheduledDateMillis) }
    }
    val assignmentsByDay = remember(assignments) {
        assignments.groupBy { millisToDayKey(it.dueDateMillis) }
    }

    val selectedDayEvals = evalsByDay[selectedDay].orEmpty()
    val selectedDayAssignments = assignmentsByDay[selectedDay].orEmpty()
    val hasSharedConflict = role == UserRole.TEACHER &&
        selectedDayEvals.count { it.typeEnum().isSharedAcrossSubjects() } >= 2 &&
        selectedDayEvals.any { it.teacherId != profile.userId }

    Scaffold(
        floatingActionButton = {
            if (role == UserRole.TEACHER && classrooms.isNotEmpty()) {
                ExtendedFloatingActionButton(
                    onClick = { showCreateDialog = true },
                    icon = { Icon(Icons.Outlined.Add, contentDescription = null) },
                    text = { Text("Schedule Evaluation") },
                    containerColor = MaterialTheme.colorScheme.tertiary,
                    contentColor = MaterialTheme.colorScheme.onTertiary,
                    modifier = Modifier.testTag("create_evaluation_fab")
                )
            }
        }
    ) { innerPadding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 92.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            item {
                Card(
                    shape = MaterialTheme.shapes.large,
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                ) {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            IconButton(
                                onClick = {
                                    displayedMonthCal = (displayedMonthCal.clone() as Calendar).apply {
                                        add(Calendar.MONTH, -1)
                                    }
                                },
                                modifier = Modifier.size(48.dp)
                            ) {
                                Icon(Icons.AutoMirrored.Outlined.KeyboardArrowLeft, contentDescription = "Previous month")
                            }

                            Text(
                                text = DateFormatters.formatMonthYear(displayedMonthCal),
                                style = MaterialTheme.typography.titleLarge,
                                fontWeight = FontWeight.Bold
                            )

                            IconButton(
                                onClick = {
                                    displayedMonthCal = (displayedMonthCal.clone() as Calendar).apply {
                                        add(Calendar.MONTH, 1)
                                    }
                                },
                                modifier = Modifier.size(48.dp)
                            ) {
                                Icon(Icons.AutoMirrored.Outlined.KeyboardArrowRight, contentDescription = "Next month")
                            }
                        }

                        Row(modifier = Modifier.fillMaxWidth()) {
                            listOf("S", "M", "T", "W", "T", "F", "S").forEach { dayName ->
                                Text(
                                    text = dayName,
                                    modifier = Modifier.weight(1f),
                                    textAlign = TextAlign.Center,
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }

                        val year = displayedMonthCal.get(Calendar.YEAR)
                        val month = displayedMonthCal.get(Calendar.MONTH)
                        val firstDayOfWeek = displayedMonthCal.get(Calendar.DAY_OF_WEEK) - 1
                        val daysInMonth = displayedMonthCal.getActualMaximum(Calendar.DAY_OF_MONTH)
                        val totalCells = ((firstDayOfWeek + daysInMonth + 6) / 7) * 7
                        val rows = totalCells / 7

                        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            for (row in 0 until rows) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    for (col in 0 until 7) {
                                        val index = row * 7 + col
                                        val dayNum = index - firstDayOfWeek + 1
                                        if (dayNum in 1..daysInMonth) {
                                            val cellKey = DayKey(year, month, dayNum)
                                            val isSelected = cellKey == selectedDay
                                            val isToday = cellKey == todayKey
                                            val dayEvals = evalsByDay[cellKey].orEmpty()
                                            val hasOwnEval = dayEvals.any {
                                                role != UserRole.TEACHER || it.teacherId == profile.userId
                                            }
                                            val hasOtherEval = role == UserRole.TEACHER &&
                                                dayEvals.any { it.teacherId != profile.userId }
                                            val hasHomework = assignmentsByDay.containsKey(cellKey)

                                            Surface(
                                                color = when {
                                                    isSelected -> MaterialTheme.colorScheme.primary
                                                    isToday -> MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f)
                                                    else -> MaterialTheme.colorScheme.surface
                                                },
                                                shape = RoundedCornerShape(10.dp),
                                                modifier = Modifier
                                                    .weight(1f)
                                                    .aspectRatio(1f)
                                                    .clip(RoundedCornerShape(10.dp))
                                                    .clickable { selectedDay = cellKey }
                                            ) {
                                                Column(
                                                    modifier = Modifier.fillMaxSize(),
                                                    horizontalAlignment = Alignment.CenterHorizontally,
                                                    verticalArrangement = Arrangement.Center
                                                ) {
                                                    Text(
                                                        text = "$dayNum",
                                                        style = MaterialTheme.typography.bodyMedium,
                                                        fontWeight = if (isSelected || isToday) FontWeight.Bold else FontWeight.Normal,
                                                        color = if (isSelected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface
                                                    )
                                                    Row(
                                                        horizontalArrangement = Arrangement.spacedBy(3.dp),
                                                        modifier = Modifier.padding(top = 2.dp)
                                                    ) {
                                                        if (hasOwnEval) {
                                                            Box(
                                                                modifier = Modifier
                                                                    .size(5.dp)
                                                                    .clip(CircleShape)
                                                                    .background(
                                                                        if (isSelected) MaterialTheme.colorScheme.onPrimary
                                                                        else MaterialTheme.colorScheme.tertiary
                                                                    )
                                                            )
                                                        }
                                                        if (hasOtherEval) {
                                                            Box(
                                                                modifier = Modifier
                                                                    .size(5.dp)
                                                                    .clip(CircleShape)
                                                                    .background(
                                                                        if (isSelected) MaterialTheme.colorScheme.onPrimary
                                                                        else semantics.pending
                                                                    )
                                                            )
                                                        }
                                                        if (hasHomework) {
                                                            Box(
                                                                modifier = Modifier
                                                                    .size(5.dp)
                                                                    .clip(CircleShape)
                                                                    .background(
                                                                        if (isSelected) MaterialTheme.colorScheme.onPrimary.copy(alpha = 0.7f)
                                                                        else MaterialTheme.colorScheme.secondary
                                                                    )
                                                            )
                                                        }
                                                    }
                                                }
                                            }
                                        } else {
                                            Spacer(modifier = Modifier.weight(1f).aspectRatio(1f))
                                        }
                                    }
                                }
                            }
                        }

                        Row(
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            LegendDot(
                                MaterialTheme.colorScheme.tertiary,
                                if (role == UserRole.TEACHER) "My Evals" else "Evaluations"
                            )
                            if (role == UserRole.TEACHER) {
                                LegendDot(semantics.pending, "Other Exams/Projects")
                            }
                            LegendDot(MaterialTheme.colorScheme.secondary, "Homework")
                        }
                    }
                }
            }

            if (hasSharedConflict) {
                item {
                    Surface(
                        color = semantics.pending.copy(alpha = 0.14f),
                        shape = MaterialTheme.shapes.medium,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.WarningAmber,
                                contentDescription = null,
                                tint = semantics.pending
                            )
                            Text(
                                text = "Multiple exams or projects are scheduled across subjects on this date.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        }
                    }
                }
            }

            item {
                val dayCal = Calendar.getInstance().apply {
                    set(selectedDay.year, selectedDay.month, selectedDay.day, 12, 0, 0)
                }
                Text(
                    text = "Agenda • ${DateFormatters.formatShortDate(dayCal.timeInMillis)}",
                    style = MaterialTheme.typography.titleLarge,
                    color = MaterialTheme.colorScheme.onBackground
                )
            }

            if (selectedDayEvals.isEmpty() && selectedDayAssignments.isEmpty()) {
                item {
                    EmptyStateCard(
                        title = "No evaluations or deadlines on this date",
                        subtitle = if (role == UserRole.TEACHER) {
                            "Tap 'Schedule Evaluation' to add a quiz, exam, project, or exam sample. Exams & projects automatically appear for other teachers in the same Class Group."
                        } else {
                            "Select a highlighted date to inspect evaluations, exam samples, and homework deadlines."
                        },
                        showIllustration = false
                    )
                }
            } else {
                items(selectedDayEvals, key = { "eval_${it.id}" }) { eval ->
                    val isOtherSubject = role == UserRole.TEACHER && eval.teacherId != profile.userId
                    val cardBorder = if (isOtherSubject) {
                        BorderStroke(1.5.dp, semantics.pending.copy(alpha = 0.7f))
                    } else {
                        BorderStroke(1.dp, MaterialTheme.colorScheme.tertiary.copy(alpha = 0.45f))
                    }

                    Card(
                        shape = MaterialTheme.shapes.medium,
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                        border = cardBorder,
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(MaterialTheme.shapes.medium)
                            .clickable { activeEvaluation = eval }
                            .testTag("eval_card_${eval.id}")
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Row(
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    StatusPill(
                                        text = eval.typeEnum().label,
                                        color = if (isOtherSubject) semantics.pending else MaterialTheme.colorScheme.tertiary
                                    )
                                    if (isOtherSubject) {
                                        StatusPill(
                                            text = "Other Subject",
                                            color = MaterialTheme.colorScheme.primary
                                        )
                                    } else if (eval.hasExamSample()) {
                                        StatusPill(
                                            text = "Sample Included",
                                            color = MaterialTheme.colorScheme.secondary
                                        )
                                    }
                                }
                                if (role == UserRole.TEACHER && eval.teacherId == profile.userId) {
                                    IconButton(
                                        onClick = { onDeleteEvaluation(eval.id) },
                                        modifier = Modifier.size(36.dp)
                                    ) {
                                        Icon(
                                            Icons.Outlined.DeleteOutline,
                                            contentDescription = "Delete evaluation",
                                            tint = MaterialTheme.colorScheme.error
                                        )
                                    }
                                }
                            }
                            Text(
                                text = eval.title,
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = buildString {
                                    append("${eval.subject} • ${eval.classroomName} • ${eval.durationMinutes} min")
                                    if (isOtherSubject && eval.teacherName.isNotBlank()) {
                                        append(" • Teacher: ${eval.teacherName}")
                                    }
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            if (eval.notes.isNotBlank()) {
                                Text(text = eval.notes, style = MaterialTheme.typography.bodyMedium)
                            }
                            if (eval.hasExamSample()) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Outlined.Description,
                                        contentDescription = null,
                                        modifier = Modifier.size(15.dp),
                                        tint = MaterialTheme.colorScheme.primary
                                    )
                                    Text(
                                        text = "Tap to view Exam Sample",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = MaterialTheme.colorScheme.primary
                                    )
                                }
                            }
                        }
                    }
                }

                items(selectedDayAssignments, key = { "asg_${it.id}" }) { asg ->
                    Card(
                        shape = MaterialTheme.shapes.medium,
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.secondary.copy(alpha = 0.45f))
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            StatusPill("Homework Due", MaterialTheme.colorScheme.secondary)
                            Text(
                                text = asg.title,
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = "${asg.subject} • ${asg.classroomName}",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }
        }
    }

    if (showCreateDialog) {
        CreateEvaluationDialog(
            classrooms = classrooms,
            initialDay = selectedDay,
            onDismiss = { showCreateDialog = false },
            onConfirm = { classroom, title, type, notes, sampleText, sampleAttachments, dateMillis, duration ->
                showCreateDialog = false
                onCreateEvaluation(
                    classroom,
                    title,
                    type,
                    notes,
                    sampleText,
                    sampleAttachments,
                    dateMillis,
                    duration
                )
            }
        )
    }

    val currentEval = activeEvaluation
    if (currentEval != null) {
        val isOwnTeacher = role == UserRole.TEACHER && currentEval.teacherId == profile.userId
        val isOtherSubject = role == UserRole.TEACHER && currentEval.teacherId != profile.userId
        ModalBottomSheet(
            onDismissRequest = { activeEvaluation = null },
            sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 20.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    StatusPill(currentEval.typeEnum().label, MaterialTheme.colorScheme.tertiary)
                    if (isOtherSubject) {
                        StatusPill("Other Subject", semantics.pending)
                    }
                }
                Text(
                    text = currentEval.title,
                    style = MaterialTheme.typography.headlineSmall
                )
                Text(
                    text = "${currentEval.subject} • ${currentEval.classroomName} • ${currentEval.durationMinutes} min",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Text(
                    text = "Teacher: ${currentEval.teacherName} • ${DateFormatters.formatDateTime(currentEval.scheduledDateMillis)}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                if (currentEval.notes.isNotBlank()) {
                    Text(
                        text = currentEval.notes,
                        style = MaterialTheme.typography.bodyMedium
                    )
                }

                HorizontalDivider()

                Text(
                    text = "Exam Sample & Practice Material",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold
                )

                if (!currentEval.hasExamSample()) {
                    Text(
                        text = "No exam sample was attached for this evaluation.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                } else {
                    if (currentEval.examSampleText.isNotBlank()) {
                        Card(
                            colors = CardDefaults.cardColors(
                                containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f)
                            ),
                            shape = MaterialTheme.shapes.medium,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                text = currentEval.examSampleText,
                                style = MaterialTheme.typography.bodyMedium,
                                modifier = Modifier.padding(14.dp)
                            )
                        }
                    }
                    AttachmentsList(
                        attachments = currentEval.sampleAttachmentItems(),
                        headerLabel = "Sample Files & Links"
                    )
                }

                if (isOwnTeacher) {
                    TextButton(
                        onClick = {
                            activeEvaluation = null
                            onDeleteEvaluation(currentEval.id)
                        }
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.DeleteOutline,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.error
                        )
                        Spacer(Modifier.size(6.dp))
                        Text("Remove Evaluation", color = MaterialTheme.colorScheme.error)
                    }
                }

                Spacer(Modifier.height(24.dp))
            }
        }
    }
}

@Composable
private fun LegendDot(color: Color, label: String) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Box(
            modifier = Modifier
                .size(8.dp)
                .clip(CircleShape)
                .background(color)
        )
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun CreateEvaluationDialog(
    classrooms: List<Classroom>,
    initialDay: DayKey,
    onDismiss: () -> Unit,
    onConfirm: (Classroom, String, EvaluationType, String, String, List<String>, Long, Long) -> Unit
) {
    var selectedClass by remember(classrooms) { mutableStateOf(classrooms.first()) }
    var classMenuOpen by remember { mutableStateOf(false) }
    var title by remember { mutableStateOf("") }
    var selectedType by remember { mutableStateOf(EvaluationType.QUIZ) }
    var notes by remember { mutableStateOf("") }
    var examSampleText by remember { mutableStateOf("") }
    var examSampleAttachments by remember { mutableStateOf<List<String>>(emptyList()) }
    var durationText by remember { mutableStateOf("45") }
    var scheduledMillis by remember {
        mutableStateOf(
            Calendar.getInstance().apply {
                set(initialDay.year, initialDay.month, initialDay.day, 10, 0, 0)
            }.timeInMillis
        )
    }
    var showDatePicker by remember { mutableStateOf(false) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Schedule Evaluation") },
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
                    label = { Text("Evaluation Title") },
                    singleLine = true,
                    modifier = Modifier.testTag("eval_title_input")
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    EvaluationType.entries.take(3).forEach { type ->
                        FilterChip(
                            selected = selectedType == type,
                            onClick = { selectedType = type },
                            label = { Text(type.label) }
                        )
                    }
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    EvaluationType.entries.drop(3).forEach { type ->
                        FilterChip(
                            selected = selectedType == type,
                            onClick = { selectedType = type },
                            label = { Text(type.label) }
                        )
                    }
                }

                if (selectedType.isSharedAcrossSubjects() && selectedClass.cohortGroup.isNotBlank()) {
                    Surface(
                        color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f),
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.Groups,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp),
                                tint = MaterialTheme.colorScheme.primary
                            )
                            Text(
                                text = "Shared with other subject teachers in ${selectedClass.cohortGroup}.",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        }
                    }
                }

                OutlinedTextField(
                    value = durationText,
                    onValueChange = { durationText = it.filter { ch -> ch.isDigit() }.take(3) },
                    label = { Text("Duration (Minutes)") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

                OutlinedTextField(
                    value = notes,
                    onValueChange = { if (it.length <= 1000) notes = it },
                    label = { Text("Study topics / notes") },
                    minLines = 2
                )

                OutlinedTextField(
                    value = examSampleText,
                    onValueChange = { if (it.length <= 3000) examSampleText = it },
                    label = { Text("Exam Sample Questions / Guide (optional)") },
                    minLines = 3,
                    modifier = Modifier.testTag("eval_sample_input")
                )

                AttachmentPickerSection(
                    attachments = examSampleAttachments,
                    onAttachmentsChange = { examSampleAttachments = it },
                    sectionTitle = "Exam Sample Files / Links"
                )

                OutlinedButton(
                    onClick = { showDatePicker = true },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Icon(Icons.Outlined.CalendarToday, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.size(8.dp))
                    Text("Date: ${DateFormatters.formatDateTime(scheduledMillis)}")
                }
            }
        },
        confirmButton = {
            val dur = (durationText.toLongOrNull() ?: 45L).coerceIn(5L, 480L)
            Button(
                onClick = {
                    onConfirm(
                        selectedClass,
                        title,
                        selectedType,
                        notes,
                        examSampleText,
                        examSampleAttachments,
                        scheduledMillis,
                        dur
                    )
                },
                enabled = title.isNotBlank(),
                modifier = Modifier.testTag("eval_confirm_btn")
            ) {
                Text("Schedule")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )

    if (showDatePicker) {
        val pickerState = rememberDatePickerState(initialSelectedDateMillis = scheduledMillis)
        DatePickerDialog(
            onDismissRequest = { showDatePicker = false },
            confirmButton = {
                TextButton(onClick = {
                    pickerState.selectedDateMillis?.let { utc ->
                        val utcCal = Calendar.getInstance(TimeZone.getTimeZone("UTC")).apply { timeInMillis = utc }
                        val localCal = Calendar.getInstance().apply {
                            set(
                                utcCal.get(Calendar.YEAR),
                                utcCal.get(Calendar.MONTH),
                                utcCal.get(Calendar.DAY_OF_MONTH),
                                10,
                                0,
                                0
                            )
                        }
                        scheduledMillis = localCal.timeInMillis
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
