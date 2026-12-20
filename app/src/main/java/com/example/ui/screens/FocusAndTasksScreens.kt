package com.example.ui.screens

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Apps
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material.icons.rounded.TaskAlt
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.ScrollableTabRow
import androidx.compose.material3.Switch
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import com.example.data.db.ActiveDeepSessionState
import com.example.data.db.StudySubject
import com.example.data.db.TaskItem
import com.example.ui.StillwaterUiState
import com.example.ui.StillwaterViewModel
import com.example.ui.components.CreamPrimaryButton
import com.example.ui.components.RulerScrubber
import com.example.ui.components.SparkleBadgeIcon
import com.example.ui.components.StillwaterCard
import com.example.ui.components.StillwaterEmptyState
import com.example.ui.theme.StillwaterTokens
import com.example.ui.theme.SubjectSwatchColors
import com.example.ui.theme.TabularTimerStyle
import java.time.LocalDate
import java.time.format.DateTimeFormatter

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun FocusScreen(
    state: StillwaterUiState,
    vm: StillwaterViewModel,
    initialTab: Int = 0,
    onOpenSettings: () -> Unit = {}
) {
    val palette = StillwaterTokens.palette
    var tab by remember(initialTab) { mutableIntStateOf(initialTab.coerceIn(0, 3)) }
    val activeSession = state.settings.activeDeepSession

    if (activeSession != null && activeSession.isRunning) {
        ActiveDeepSessionView(
            session = activeSession,
            state = state,
            vm = vm
        )
        return
    }

    if (activeSession != null && !activeSession.isRunning && activeSession.remainingSeconds == 0) {
        DeepSessionCompletedView(
            session = activeSession,
            onDone = vm::dismissCompletedDeepSession
        )
        return
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
    ) {
        Column(modifier = Modifier.padding(horizontal = 20.dp, vertical = 12.dp)) {
            Text("Study", style = MaterialTheme.typography.headlineLarge, color = palette.onSurface)
            Text("Study Mode, To-do, Classes & JEE Jan 20 Analyzer.", style = MaterialTheme.typography.bodySmall, color = palette.muted)
        }
        ScrollableTabRow(
            selectedTabIndex = tab.coerceIn(0, 3),
            containerColor = Color.Transparent,
            edgePadding = 16.dp
        ) {
            Tab(selected = tab == 0, onClick = { tab = 0 }, text = { Text("Study Mode") })
            Tab(selected = tab == 1, onClick = { tab = 1 }, text = { Text("To-do (${state.tasks.count { !it.completed }})") })
            Tab(selected = tab == 2, onClick = { tab = 2 }, text = { Text("Classes (${state.classSessions.count { it.enabled && it.startMinuteOfDay >= 0 }})") })
            Tab(selected = tab == 3, onClick = { tab = 3 }, text = { Text("JEE Plan") }, modifier = Modifier.testTag("study_tab_jee"))
        }

        when (tab) {
            0 -> DeepSessionSetupContent(state = state, vm = vm)
            1 -> TasksContent(
                state = state,
                vm = vm,
                onStartTaskSession = { task ->
                    val subject = state.studySubjects.firstOrNull { it.id == task.subjectId }
                        ?: state.studySubjects.firstOrNull()
                        ?: StudySubject(id = 1, name = "Deep Work", colorHex = SubjectSwatchColors[0])
                    vm.startDeepSession(
                        subject = subject,
                        plannedMinutes = task.estimatedMinutes.coerceIn(10, 120),
                        blockApps = true,
                        blockNotifications = true,
                        keepScreenOn = false,
                        task = task
                    )
                }
            )
            2 -> ClassesContent(state = state, vm = vm)
            else -> JeePlannerContent(
                state = state,
                vm = vm,
                onOpenSettings = onOpenSettings,
                onOpenStudyMode = { tab = 0 }
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun DeepSessionSetupContent(
    state: StillwaterUiState,
    vm: StillwaterViewModel
) {
    val palette = StillwaterTokens.palette
    val subjects = state.studySubjects
    var selectedSubjectId by remember(subjects) { mutableLongStateOf(subjects.firstOrNull()?.id ?: 0L) }
    var plannedMinutes by remember { mutableIntStateOf(25) }
    var showCustomRuler by remember { mutableStateOf(false) }
    var blockApps by remember { mutableStateOf(true) }
    var blockNotifications by remember { mutableStateOf(true) }
    var keepScreenOn by remember { mutableStateOf(false) }
    var showAddSubject by remember { mutableStateOf(false) }

    val selectedSubject = subjects.firstOrNull { it.id == selectedSubjectId }
        ?: subjects.firstOrNull()
        ?: StudySubject(name = "Deep Work", colorHex = SubjectSwatchColors[0])

    LazyColumn(
        contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 16.dp, bottom = 112.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
        modifier = Modifier.fillMaxSize()
    ) {
        // Duration picker
        item {
            StillwaterCard(modifier = Modifier.fillMaxWidth()) {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp), modifier = Modifier.padding(18.dp)) {
                    Text("Session length", style = MaterialTheme.typography.titleMedium, color = palette.onSurface)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf(25, 45, 60).forEach { mins ->
                            FilterChip(
                                selected = !showCustomRuler && plannedMinutes == mins,
                                onClick = { plannedMinutes = mins; showCustomRuler = false },
                                label = { Text("${mins}m") },
                                modifier = Modifier.testTag("focus_chip_${mins}m")
                            )
                        }
                        FilterChip(
                            selected = showCustomRuler,
                            onClick = { showCustomRuler = !showCustomRuler },
                            label = { Text("Custom") }
                        )
                    }
                    if (showCustomRuler) {
                        RulerScrubber(
                            value = plannedMinutes,
                            minValue = 5,
                            maxValue = 180,
                            step = 5,
                            unitLabel = "min",
                            onValueChange = { plannedMinutes = it },
                            testTagName = "focus_custom_ruler"
                        )
                    }
                }
            }
        }

        // Subjects selector + totals
        item {
            StillwaterCard(modifier = Modifier.fillMaxWidth()) {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.padding(18.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                        Text("Subject", style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
                        TextButton(onClick = { showAddSubject = true }) {
                            Icon(Icons.Rounded.Add, contentDescription = null)
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("New")
                        }
                    }
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        subjects.forEach { subj ->
                            FilterChip(
                                selected = subj.id == selectedSubject.id,
                                onClick = { selectedSubjectId = subj.id },
                                leadingIcon = {
                                    Box(
                                        modifier = Modifier
                                            .size(10.dp)
                                            .clip(CircleShape)
                                            .background(Color(subj.colorHex))
                                    )
                                },
                                label = { Text("${subj.name} (${subj.totalMinutes}m)") }
                            )
                        }
                    }
                }
            }
        }

        // Guard toggles
        item {
            StillwaterCard(modifier = Modifier.fillMaxWidth()) {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.padding(16.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                        Text("Block distracting apps", style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
                        Switch(checked = blockApps, onCheckedChange = { blockApps = it })
                    }
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                        Text("Quiet notifications", style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
                        Switch(checked = blockNotifications, onCheckedChange = { blockNotifications = it })
                    }
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                        Text("Keep screen on", style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
                        Switch(checked = keepScreenOn, onCheckedChange = { keepScreenOn = it })
                    }
                }
            }
        }

        // Start CTA
        item {
            CreamPrimaryButton(
                text = "Start ${plannedMinutes}m Study Session",
                leadingIcon = Icons.Rounded.PlayArrow,
                onClick = {
                    vm.startDeepSession(
                        subject = selectedSubject,
                        plannedMinutes = plannedMinutes,
                        blockApps = blockApps,
                        blockNotifications = blockNotifications,
                        keepScreenOn = keepScreenOn
                    )
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("focus_start_deep_session")
            )
        }

        // Daily Goal ruler + New-Day Hour
        item {
            StillwaterCard(modifier = Modifier.fillMaxWidth()) {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp), modifier = Modifier.padding(18.dp)) {
                    Text("Daily focus goal", style = MaterialTheme.typography.titleMedium)
                    RulerScrubber(
                        value = state.settings.dailyGoalHours,
                        minValue = 1,
                        maxValue = 12,
                        step = 1,
                        unitLabel = "hours / day",
                        onValueChange = vm::setDailyGoalHours,
                        testTagName = "daily_goal_ruler"
                    )
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                        Text("New day starts at", style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
                        OutlinedButton(onClick = { vm.setNewDayHour((state.settings.newDayHour + 1) % 7) }) {
                            Text("${String.format("%02d:00", state.settings.newDayHour)}")
                        }
                    }
                }
            }
        }
    }

    if (showAddSubject) {
        var name by remember { mutableStateOf("") }
        var colorHex by remember { mutableLongStateOf(SubjectSwatchColors.first()) }
        AlertDialog(
            onDismissRequest = { showAddSubject = false },
            title = { Text("Add subject") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    OutlinedTextField(
                        value = name,
                        onValueChange = { name = it },
                        placeholder = { Text("e.g. Organic Chemistry") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        SubjectSwatchColors.take(6).forEach { hex ->
                            Box(
                                modifier = Modifier
                                    .size(if (colorHex == hex) 32.dp else 26.dp)
                                    .clip(CircleShape)
                                    .background(Color(hex))
                                    .clickable { colorHex = hex }
                            )
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    vm.saveSubject(name, colorHex)
                    showAddSubject = false
                }) { Text("Save") }
            },
            dismissButton = {
                TextButton(onClick = { showAddSubject = false }) { Text("Cancel") }
            }
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ActiveDeepSessionView(
    session: ActiveDeepSessionState,
    state: StillwaterUiState,
    vm: StillwaterViewModel
) {
    val palette = StillwaterTokens.palette
    val view = LocalView.current
    var showAllowedSheet by remember { mutableStateOf(false) }

    DisposableEffect(session.keepScreenOn) {
        val prev = view.keepScreenOn
        view.keepScreenOn = session.keepScreenOn
        onDispose { view.keepScreenOn = prev }
    }

    val totalSec = (session.plannedMinutes * 60).coerceAtLeast(1)
    val progress = 1f - (session.remainingSeconds.toFloat() / totalSec.toFloat())
    val mins = session.remainingSeconds / 60
    val secs = session.remainingSeconds % 60

    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.SpaceBetween,
        modifier = Modifier
            .fillMaxSize()
            .background(palette.bg)
            .padding(24.dp)
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(session.subjectName, style = MaterialTheme.typography.headlineLarge, color = palette.onSurface)
            if (!session.taskTitle.isNullOrBlank()) {
                Text("Task: ${session.taskTitle}", style = MaterialTheme.typography.bodyMedium, color = palette.muted)
            }
        }

        Box(contentAlignment = Alignment.Center, modifier = Modifier.size(240.dp)) {
            Canvas(modifier = Modifier.matchParentSize()) {
                val stroke = 12.dp.toPx()
                val inset = stroke
                val arcSize = Size(size.width - inset * 2, size.height - inset * 2)
                drawArc(
                    color = palette.surfaceAlt,
                    startAngle = -90f,
                    sweepAngle = 360f,
                    useCenter = false,
                    topLeft = Offset(inset, inset),
                    size = arcSize,
                    style = Stroke(stroke, cap = StrokeCap.Round)
                )
                drawArc(
                    color = Color(session.subjectColorHex),
                    startAngle = -90f,
                    sweepAngle = 360f * progress.coerceIn(0f, 1f),
                    useCenter = false,
                    topLeft = Offset(inset, inset),
                    size = arcSize,
                    style = Stroke(stroke, cap = StrokeCap.Round)
                )
            }
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text(
                    text = String.format("%02d:%02d", mins, secs),
                    style = TabularTimerStyle.copy(fontSize = MaterialTheme.typography.displayLarge.fontSize),
                    color = palette.onSurface
                )
                Text(
                    text = if (session.isPaused) "Paused" else "Deep Focus",
                    style = MaterialTheme.typography.labelMedium,
                    color = palette.muted
                )
            }
        }

        Column(verticalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                Button(
                    onClick = vm::toggleDeepSessionPause,
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier.weight(1f).height(52.dp).testTag("focus_pause_resume")
                ) {
                    Icon(if (session.isPaused) Icons.Rounded.PlayArrow else Icons.Rounded.Pause, contentDescription = null)
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(if (session.isPaused) "Resume" else "Pause")
                }
                OutlinedButton(
                    onClick = vm::finishDeepSessionEarly,
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier.weight(1f).height(52.dp).testTag("focus_finish_early")
                ) {
                    Icon(Icons.Rounded.Stop, contentDescription = null)
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Finish")
                }
            }
            OutlinedButton(
                onClick = { showAllowedSheet = true },
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Icon(Icons.Rounded.Apps, contentDescription = null)
                Spacer(modifier = Modifier.width(6.dp))
                Text("Allowed apps during session")
            }
            StillwaterCard(modifier = Modifier.fillMaxWidth()) {
                Row(
                    horizontalArrangement = Arrangement.SpaceEvenly,
                    modifier = Modifier.fillMaxWidth().padding(10.dp)
                ) {
                    FilterChip(
                        selected = session.blockApps,
                        onClick = { vm.updateActiveDeepSessionToggles(!session.blockApps, session.blockNotifications, session.keepScreenOn) },
                        label = { Text("App block") }
                    )
                    FilterChip(
                        selected = session.blockNotifications,
                        onClick = { vm.updateActiveDeepSessionToggles(session.blockApps, !session.blockNotifications, session.keepScreenOn) },
                        label = { Text("Quiet") }
                    )
                    FilterChip(
                        selected = session.keepScreenOn,
                        onClick = { vm.updateActiveDeepSessionToggles(session.blockApps, session.blockNotifications, !session.keepScreenOn) },
                        label = { Text("Screen on") }
                    )
                }
            }
        }
    }

    if (showAllowedSheet) {
        ModalBottomSheet(onDismissRequest = { showAllowedSheet = false }) {
            Column(modifier = Modifier.padding(horizontal = 20.dp, vertical = 12.dp)) {
                Text("Allowed apps during Deep Session", style = MaterialTheme.typography.titleLarge)
                Spacer(modifier = Modifier.height(10.dp))
                LazyColumn(modifier = Modifier.height(280.dp)) {
                    items(state.protectedApps, key = { it.packageName }) { app ->
                        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                            Checkbox(
                                checked = app.deepSessionAllowed,
                                onCheckedChange = { vm.toggleDeepSessionAllowedApp(app, it) }
                            )
                            Text(app.displayName, style = MaterialTheme.typography.bodyMedium)
                        }
                    }
                }
                Spacer(modifier = Modifier.height(16.dp))
            }
        }
    }
}

@Composable
private fun DeepSessionCompletedView(
    session: ActiveDeepSessionState,
    onDone: () -> Unit
) {
    val palette = StillwaterTokens.palette
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
        modifier = Modifier
            .fillMaxSize()
            .background(palette.bg)
            .padding(28.dp)
    ) {
        SparkleBadgeIcon(unlocked = true, tint = palette.success, size = 84.dp) {
            Icon(Icons.Rounded.CheckCircle, contentDescription = "Session complete", tint = palette.success, modifier = Modifier.size(54.dp))
        }
        Spacer(modifier = Modifier.height(16.dp))
        Text("Session complete", style = MaterialTheme.typography.displayMedium, color = palette.onSurface)
        Spacer(modifier = Modifier.height(8.dp))
        Text(
            text = "${session.plannedMinutes} calm minutes logged for ${session.subjectName}.",
            style = MaterialTheme.typography.bodyLarge,
            color = palette.muted
        )
        Spacer(modifier = Modifier.height(28.dp))
        Button(
            onClick = onDone,
            shape = RoundedCornerShape(16.dp),
            modifier = Modifier.fillMaxWidth().height(52.dp).testTag("focus_completed_done")
        ) {
            Text("Back to Focus")
        }
    }
}

@Composable
fun TasksContent(
    state: StillwaterUiState,
    vm: StillwaterViewModel,
    onStartTaskSession: (TaskItem) -> Unit
) {
    val palette = StillwaterTokens.palette
    val today = LocalDate.now()
    val fmt = DateTimeFormatter.ISO_LOCAL_DATE
    val dayFmt = DateTimeFormatter.ofPattern("EEE")
    val dates = remember { (-1L..5L).map { today.plusDays(it) } }
    var selectedDateKey by remember { mutableStateOf(today.format(fmt)) }
    var newTaskTitle by remember { mutableStateOf("") }
    var newTaskMinutes by remember { mutableIntStateOf(25) }

    val dayTasks = state.tasks.filter { it.dateKey == selectedDateKey }

    LazyColumn(
        contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 16.dp, bottom = 112.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
        modifier = Modifier.fillMaxSize()
    ) {
        // Day strip
        item {
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(dates) { date ->
                    val key = date.format(fmt)
                    val selected = key == selectedDateKey
                    StillwaterCard(
                        containerColor = if (selected) palette.primary else palette.surface,
                        onClick = { selectedDateKey = key }
                    ) {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp)
                        ) {
                            Text(
                                text = date.format(dayFmt),
                                style = MaterialTheme.typography.labelSmall,
                                color = if (selected) Color.White.copy(alpha = 0.85f) else palette.muted
                            )
                            Text(
                                text = "${date.dayOfMonth}",
                                style = MaterialTheme.typography.titleMedium,
                                color = if (selected) Color.White else palette.onSurface
                            )
                        }
                    }
                }
            }
        }

        // To-Do Scroll Reminder & Progress Banner
        item {
            val doneToday = dayTasks.count { it.completed }
            val leftToday = dayTasks.size - doneToday
            StillwaterCard(
                modifier = Modifier.fillMaxWidth(),
                containerColor = palette.surfaceAlt
            ) {
                Column(
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.padding(14.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Remind me while scrolling",
                                style = MaterialTheme.typography.titleSmall,
                                color = palette.onSurface
                            )
                            Text(
                                text = "Shows what's completed ($doneToday) & not completed ($leftToday) during pauses and while scrolling.",
                                style = MaterialTheme.typography.bodySmall,
                                color = palette.muted
                            )
                        }
                        Switch(
                            checked = state.settings.todoScrollReminderEnabled,
                            onCheckedChange = { vm.setTodoScrollReminder(it) },
                            modifier = Modifier.testTag("todo_scroll_reminder_switch")
                        )
                    }
                    if (state.settings.todoScrollReminderEnabled) {
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text("Every:", style = MaterialTheme.typography.labelMedium, color = palette.muted)
                            listOf(5, 10, 15, 30).forEach { mins ->
                                FilterChip(
                                    selected = state.settings.todoScrollReminderIntervalMin == mins,
                                    onClick = { vm.setTodoScrollReminder(true, mins) },
                                    label = { Text("${mins}m") }
                                )
                            }
                        }
                    }
                }
            }
        }

        // Add task card
        item {
            StillwaterCard(modifier = Modifier.fillMaxWidth()) {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.padding(14.dp)) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                        OutlinedTextField(
                            value = newTaskTitle,
                            onValueChange = { newTaskTitle = it },
                            placeholder = { Text("Add a focus task") },
                            singleLine = true,
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier.weight(1f).testTag("task_title_input")
                        )
                        Button(
                            onClick = {
                                if (newTaskTitle.isNotBlank()) {
                                    vm.addTask(newTaskTitle, selectedDateKey, newTaskMinutes, state.studySubjects.firstOrNull()?.id)
                                    newTaskTitle = ""
                                }
                            },
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier.testTag("task_add_button")
                        ) { Text("Add") }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        listOf(15, 25, 45, 60).forEach { m ->
                            FilterChip(selected = newTaskMinutes == m, onClick = { newTaskMinutes = m }, label = { Text("${m}m") })
                        }
                    }
                }
            }
        }

        if (dayTasks.isEmpty()) {
            item {
                StillwaterEmptyState(
                    title = "Clear slate for this day",
                    subtitle = "Add a task and launch a Deep Session straight from it."
                )
            }
        } else {
            items(dayTasks, key = { it.id }) { task ->
                StillwaterCard(modifier = Modifier.fillMaxWidth()) {
                    Column(modifier = Modifier.padding(12.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Checkbox(checked = task.completed, onCheckedChange = { vm.toggleTaskCompleted(task) })
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = task.title,
                                    style = MaterialTheme.typography.titleSmall.copy(
                                        textDecoration = if (task.completed) TextDecoration.LineThrough else TextDecoration.None
                                    ),
                                    color = if (task.completed) palette.muted else palette.onSurface
                                )
                                Text("${task.estimatedMinutes} min planned", style = MaterialTheme.typography.labelSmall, color = palette.muted)
                            }
                            IconButton(onClick = { vm.deleteTask(task) }) {
                                Icon(Icons.Rounded.Delete, contentDescription = "Delete task", tint = palette.muted)
                            }
                        }
                        if (!task.completed) {
                            OutlinedButton(
                                onClick = { onStartTaskSession(task) },
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier.fillMaxWidth().testTag("task_start_focus_${task.id}")
                            ) {
                                Icon(Icons.Rounded.TaskAlt, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("Start Deep Session for this task")
                            }
                        }
                    }
                }
            }
        }
    }
}
