package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Computer
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.School
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.data.db.ClassSession
import com.example.service.ClassReminderNotifier
import com.example.ui.StillwaterUiState
import com.example.ui.StillwaterViewModel
import com.example.ui.components.StillwaterCard
import com.example.ui.components.StillwaterEmptyState
import com.example.ui.theme.StillwaterTokens
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.format.TextStyle
import java.util.Locale

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ClassesContent(
    state: StillwaterUiState,
    vm: StillwaterViewModel
) {
    val palette = StillwaterTokens.palette
    val s = state.settings
    val todayDow = remember { LocalDate.now().dayOfWeek.value }

    var selectedDayFilter by remember { mutableIntStateOf(0) } // 0 = All week, 1..7 = Mon..Sun
    var selectedModeFilter by remember { mutableStateOf("ALL") } // "ALL", "OFFLINE", "ONLINE"
    var editingSession by remember { mutableStateOf<ClassSession?>(null) }
    var showAddDialog by remember { mutableStateOf(false) }
    var showCustomLeadDialog by remember { mutableStateOf(false) }
    var customLeadDraft by remember(s.classReminderMinutesBefore) {
        mutableStateOf(s.classReminderMinutesBefore.toString())
    }

    val filteredClasses = remember(state.classSessions, selectedDayFilter, selectedModeFilter) {
        state.classSessions.filter { c ->
            val dayOk = selectedDayFilter == 0 || c.dayOfWeek == selectedDayFilter
            val modeOk = selectedModeFilter == "ALL" || c.mode.equals(selectedModeFilter, ignoreCase = true)
            dayOk && modeOk
        }
    }

    val groupedByDay = remember(filteredClasses) {
        filteredClasses.groupBy { it.dayOfWeek }.toSortedMap()
    }

    LazyColumn(
        contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 14.dp, bottom = 112.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
        modifier = Modifier
            .fillMaxSize()
            .testTag("classes_routine_list")
    ) {
        // Gentle Notification Controls Card
        item {
            StillwaterCard(
                modifier = Modifier.fillMaxWidth(),
                containerColor = palette.surfaceAlt,
                borderColor = palette.primary.copy(alpha = 0.35f)
            ) {
                Column(
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.padding(16.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier
                                .size(38.dp)
                                .clip(CircleShape)
                                .background(palette.primary.copy(alpha = 0.16f))
                        ) {
                            Icon(
                                Icons.Rounded.NotificationsActive,
                                contentDescription = null,
                                tint = palette.primary,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                        Spacer(modifier = Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Gentle slide-down class alerts",
                                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                                color = palette.onSurface
                            )
                            Text(
                                text = "Notification banner only — never covers your screen",
                                style = MaterialTheme.typography.bodySmall,
                                color = palette.muted
                            )
                        }
                        Switch(
                            checked = s.classReminderEnabled,
                            onCheckedChange = { vm.setClassReminderConfig(enabled = it) },
                            modifier = Modifier.testTag("class_reminder_master_switch")
                        )
                    }

                    if (s.classReminderEnabled) {
                        Text(
                            text = "Remind me before class (${s.classReminderMinutesBefore} min):",
                            style = MaterialTheme.typography.labelMedium,
                            color = palette.muted
                        )
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            listOf(5, 10, 15, 20, 30).forEach { mins ->
                                FilterChip(
                                    selected = s.classReminderMinutesBefore == mins,
                                    onClick = { vm.setClassReminderConfig(minutesBefore = mins) },
                                    label = { Text("${mins}m") },
                                    modifier = Modifier.testTag("class_lead_${mins}m")
                                )
                            }
                            FilterChip(
                                selected = s.classReminderMinutesBefore !in listOf(5, 10, 15, 20, 30),
                                onClick = {
                                    customLeadDraft = s.classReminderMinutesBefore.toString()
                                    showCustomLeadDialog = true
                                },
                                label = {
                                    Text(
                                        if (s.classReminderMinutesBefore !in listOf(5, 10, 15, 20, 30)) {
                                            "${s.classReminderMinutesBefore}m"
                                        } else "Custom"
                                    )
                                },
                                modifier = Modifier.testTag("class_lead_custom")
                            )
                        }

                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                text = "Also remind when class starts",
                                style = MaterialTheme.typography.bodySmall,
                                color = palette.onSurface,
                                modifier = Modifier.weight(1f)
                            )
                            Switch(
                                checked = s.classReminderAtStart,
                                onCheckedChange = { vm.setClassReminderConfig(atStart = it) }
                            )
                        }

                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedButton(
                                onClick = vm::sendTestClassNotification,
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier.weight(1f).testTag("class_test_notif_button")
                            ) {
                                Text("Test slide notification")
                            }
                            Button(
                                onClick = { showAddDialog = true },
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier.testTag("class_add_button")
                            ) {
                                Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(4.dp))
                                Text("Add class")
                            }
                        }
                    }
                }
            }
        }

        // Mode Filter (All / Offline / Online)
        item {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf("ALL" to "All", "OFFLINE" to "Offline (at class)", "ONLINE" to "Online (home)").forEach { (key, label) ->
                    FilterChip(
                        selected = selectedModeFilter == key,
                        onClick = { selectedModeFilter = key },
                        label = { Text(label) }
                    )
                }
            }
        }

        // Day Filter Strip (All Week, Today, Mon..Sun)
        item {
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                item {
                    FilterChip(
                        selected = selectedDayFilter == 0,
                        onClick = { selectedDayFilter = 0 },
                        label = { Text("All Days") }
                    )
                }
                item {
                    FilterChip(
                        selected = selectedDayFilter == todayDow,
                        onClick = { selectedDayFilter = todayDow },
                        label = { Text("Today") }
                    )
                }
                items((1..7).toList()) { dow ->
                    val shortName = DayOfWeek.of(dow).getDisplayName(TextStyle.SHORT, Locale.getDefault())
                    FilterChip(
                        selected = selectedDayFilter == dow,
                        onClick = { selectedDayFilter = dow },
                        label = { Text(shortName) }
                    )
                }
            }
        }

        if (groupedByDay.isEmpty()) {
            item {
                StillwaterEmptyState(
                    title = "No classes match this filter",
                    subtitle = "Tap Add class to schedule a subject reminder."
                )
            }
        } else {
            groupedByDay.forEach { (dow, dayClasses) ->
                val dayLabel = DayOfWeek.of(dow).getDisplayName(TextStyle.FULL, Locale.getDefault())
                val isToday = dow == todayDow
                item(key = "day_header_$dow") {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 6.dp)
                    ) {
                        Text(
                            text = if (isToday) "$dayLabel (Today)" else dayLabel,
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                            color = if (isToday) palette.primary else palette.onSurface
                        )
                        Text(
                            text = "${dayClasses.size} class${if (dayClasses.size == 1) "" else "es"}",
                            style = MaterialTheme.typography.labelMedium,
                            color = palette.muted
                        )
                    }
                }

                items(dayClasses, key = { it.id }) { session ->
                    val isOffline = session.mode == "OFFLINE"
                    val timeLabel = ClassReminderNotifier.formatMinuteOfDay(session.startMinuteOfDay)
                    val unscheduled = session.startMinuteOfDay < 0

                    StillwaterCard(
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("class_item_${session.id}"),
                        containerColor = if (session.enabled) palette.surface else palette.surface.copy(alpha = 0.6f),
                        borderColor = if (isToday && session.enabled && !unscheduled) palette.primary.copy(alpha = 0.35f) else palette.hairline,
                        onClick = { editingSession = session }
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 14.dp, vertical = 12.dp)
                        ) {
                            Box(
                                contentAlignment = Alignment.Center,
                                modifier = Modifier
                                    .size(38.dp)
                                    .clip(CircleShape)
                                    .background(
                                        if (isOffline) palette.warning.copy(alpha = 0.16f)
                                        else palette.primary.copy(alpha = 0.16f)
                                    )
                            ) {
                                Icon(
                                    imageVector = if (isOffline) Icons.Rounded.School else Icons.Rounded.Computer,
                                    contentDescription = if (isOffline) "Offline class" else "Online class",
                                    tint = if (isOffline) palette.warning else palette.primary,
                                    modifier = Modifier.size(19.dp)
                                )
                            }
                            Spacer(modifier = Modifier.width(12.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Text(
                                        text = session.subject,
                                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                                        color = palette.onSurface
                                    )
                                    Surface(
                                        shape = RoundedCornerShape(999.dp),
                                        color = if (isOffline) palette.warning.copy(alpha = 0.16f) else palette.primary.copy(alpha = 0.16f)
                                    ) {
                                        Text(
                                            text = if (isOffline) "Offline" else "Online",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = if (isOffline) palette.warning else palette.primary,
                                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                                        )
                                    }
                                }
                                Spacer(modifier = Modifier.height(2.dp))
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Icon(
                                        Icons.Rounded.Schedule,
                                        contentDescription = null,
                                        tint = if (unscheduled) palette.muted else palette.primary,
                                        modifier = Modifier.size(14.dp)
                                    )
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text(
                                        text = timeLabel,
                                        style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Medium),
                                        color = if (unscheduled) palette.muted else palette.onSurface
                                    )
                                }
                                if (session.note.isNotBlank()) {
                                    Text(
                                        text = session.note,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = palette.muted
                                    )
                                }
                            }
                            IconButton(onClick = { editingSession = session }) {
                                Icon(Icons.Rounded.Edit, contentDescription = "Edit ${session.subject}", tint = palette.muted)
                            }
                            if (!unscheduled) {
                                Switch(
                                    checked = session.enabled,
                                    onCheckedChange = { vm.toggleClassSession(session, it) }
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    if (showCustomLeadDialog) {
        AlertDialog(
            onDismissRequest = { showCustomLeadDialog = false },
            title = { Text("Custom reminder time") },
            text = {
                OutlinedTextField(
                    value = customLeadDraft,
                    onValueChange = { customLeadDraft = it.filter(Char::isDigit).take(3) },
                    label = { Text("Minutes before class (1–120)") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    modifier = Modifier.fillMaxWidth()
                )
            },
            confirmButton = {
                Button(onClick = {
                    val mins = customLeadDraft.toIntOrNull()?.coerceIn(1, 120) ?: 10
                    vm.setClassReminderConfig(minutesBefore = mins)
                    showCustomLeadDialog = false
                }) { Text("Save") }
            },
            dismissButton = {
                TextButton(onClick = { showCustomLeadDialog = false }) { Text("Cancel") }
            }
        )
    }

    if (showAddDialog) {
        EditClassSessionDialog(
            initial = ClassSession(
                subject = "",
                mode = "ONLINE",
                dayOfWeek = todayDow,
                startMinuteOfDay = 18 * 60,
                note = "From home"
            ),
            isNew = true,
            onDismiss = { showAddDialog = false },
            onSave = {
                vm.saveClassSession(it)
                showAddDialog = false
            },
            onDelete = null
        )
    }

    editingSession?.let { target ->
        EditClassSessionDialog(
            initial = target,
            isNew = false,
            onDismiss = { editingSession = null },
            onSave = {
                vm.saveClassSession(it)
                editingSession = null
            },
            onDelete = {
                vm.deleteClassSession(target)
                editingSession = null
            }
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun EditClassSessionDialog(
    initial: ClassSession,
    isNew: Boolean,
    onDismiss: () -> Unit,
    onSave: (ClassSession) -> Unit,
    onDelete: (() -> Unit)?
) {
    val palette = StillwaterTokens.palette
    var subject by remember { mutableStateOf(initial.subject) }
    var mode by remember { mutableStateOf(initial.mode) }
    var dayOfWeek by remember { mutableIntStateOf(initial.dayOfWeek) }
    var hasFixedTime by remember { mutableStateOf(initial.startMinuteOfDay >= 0) }
    val initMin = if (initial.startMinuteOfDay >= 0) initial.startMinuteOfDay else 9 * 60
    var hour24 by remember { mutableIntStateOf(initMin / 60) }
    var minute by remember { mutableIntStateOf(initMin % 60) }
    var note by remember { mutableStateOf(initial.note) }

    val hour12 = when {
        hour24 == 0 -> 12
        hour24 > 12 -> hour24 - 12
        else -> hour24
    }
    val amPm = if (hour24 < 12) "AM" else "PM"

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (isNew) "Add Class" else "Edit ${initial.subject}") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = subject,
                    onValueChange = { subject = it },
                    label = { Text("Subject name") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf("OFFLINE" to "Offline (at class)", "ONLINE" to "Online (home)").forEach { (m, lbl) ->
                        FilterChip(
                            selected = mode == m,
                            onClick = {
                                mode = m
                                if (note.isBlank() || note == "At class" || note == "From home") {
                                    note = if (m == "OFFLINE") "At class" else "From home"
                                }
                            },
                            label = { Text(lbl) }
                        )
                    }
                }

                Text("Day of week", style = MaterialTheme.typography.labelMedium, color = palette.muted)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    (1..7).forEach { dow ->
                        val shortName = DayOfWeek.of(dow).getDisplayName(TextStyle.SHORT, Locale.getDefault())
                        FilterChip(
                            selected = dayOfWeek == dow,
                            onClick = { dayOfWeek = dow },
                            label = { Text(shortName) }
                        )
                    }
                }

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text("Fixed start time", style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
                    Switch(checked = hasFixedTime, onCheckedChange = { hasFixedTime = it })
                }

                if (hasFixedTime) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedButton(onClick = { hour24 = (hour24 + 1) % 24 }) {
                            Text("Hour: ${String.format(Locale.getDefault(), "%02d", hour12)}")
                        }
                        OutlinedButton(onClick = { minute = (minute + 15) % 60 }) {
                            Text("Min: ${String.format(Locale.getDefault(), "%02d", minute)}")
                        }
                        OutlinedButton(onClick = { hour24 = (hour24 + 12) % 24 }) {
                            Text(amPm)
                        }
                    }
                }

                OutlinedTextField(
                    value = note,
                    onValueChange = { note = it },
                    label = { Text("Note (optional)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                if (onDelete != null) {
                    TextButton(onClick = onDelete) {
                        Icon(Icons.Rounded.Delete, contentDescription = "Delete class", tint = palette.danger, modifier = Modifier.size(18.dp))
                    }
                }
                Button(
                    enabled = subject.isNotBlank(),
                    onClick = {
                        val finalMin = if (hasFixedTime) hour24 * 60 + minute else -1
                        onSave(
                            initial.copy(
                                subject = subject.trim(),
                                mode = mode,
                                dayOfWeek = dayOfWeek,
                                startMinuteOfDay = finalMin,
                                note = note.trim()
                            )
                        )
                    }
                ) { Text("Save") }
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}
