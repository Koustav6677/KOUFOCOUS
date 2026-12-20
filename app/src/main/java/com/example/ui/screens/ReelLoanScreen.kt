package com.example.ui.screens

import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.data.prefs.BreakCountingMode
import com.example.ui.StillwaterUiState
import com.example.ui.StillwaterViewModel
import com.example.ui.components.BreathCircle
import com.example.ui.components.CountUpNumber
import com.example.ui.components.CreamPrimaryButton
import com.example.ui.components.ReelLoanBar
import com.example.ui.components.RulerScrubber
import com.example.ui.components.SentinelBackdrop
import com.example.ui.components.StateChip
import com.example.ui.components.StillwaterCard
import com.example.ui.components.StillwaterEmptyState
import com.example.ui.theme.StillwaterTokens
import kotlinx.coroutines.delay
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun ReelLoanScreen(
    state: StillwaterUiState,
    vm: StillwaterViewModel,
    onBack: () -> Unit
) {
    val palette = StillwaterTokens.palette
    val s = state.settings
    val todayKey = vm.container.repository.currentDateKey(s.newDayHour)
    val todayBreaks = state.reelLoans.filter { it.dateKey == todayKey }
    val todayUsedMin = (state.todayAllowance?.usedSeconds ?: 0) / 60
    val remainingMin = state.remainingBreakMinutes
    val debtMin = (state.todayAllowance?.debtSeconds ?: 0) / 60

    var dailyAllowance by remember(s.dailyBreakAllowanceMinutes) { mutableIntStateOf(s.dailyBreakAllowanceMinutes) }
    var countingMode by remember(s.breakCountingMode) { mutableStateOf(s.breakCountingMode) }
    var borrowEnabled by remember(s.borrowFromTomorrowEnabled) { mutableStateOf(s.borrowFromTomorrowEnabled) }
    var frictionEnabled by remember(s.breakFrictionEnabled) { mutableStateOf(s.breakFrictionEnabled) }

    var showBreakDialog by remember { mutableStateOf(false) }
    var requestedBreakMin by remember { mutableIntStateOf(5) }
    val fmt = remember { SimpleDateFormat("MMM d • HH:mm", Locale.getDefault()) }

    SentinelBackdrop {
        Scaffold(
            containerColor = Color.Transparent,
            topBar = {
                TopAppBar(
                    title = { Text("Break Allowance", style = MaterialTheme.typography.headlineSmall) },
                    navigationIcon = {
                        IconButton(onClick = onBack) {
                            Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back")
                        }
                    },
                    colors = TopAppBarDefaults.topAppBarColors(containerColor = Color.Transparent)
                )
            }
        ) { padding ->
            LazyColumn(
                contentPadding = PaddingValues(
                    start = 20.dp,
                    end = 20.dp,
                    top = padding.calculateTopPadding() + 8.dp,
                    bottom = 32.dp
                ),
                verticalArrangement = Arrangement.spacedBy(14.dp),
                modifier = Modifier.fillMaxSize()
            ) {
                state.activeReelLoan?.let { active ->
                    item {
                        StillwaterCard(modifier = Modifier.fillMaxWidth()) {
                            Column(modifier = Modifier.padding(18.dp)) {
                                Text("Active Break", style = MaterialTheme.typography.titleMedium, color = palette.onSurface)
                                Spacer(modifier = Modifier.height(6.dp))
                                Text(
                                    text = if (s.breakCountingMode == BreakCountingMode.WALL_CLOCK) {
                                        "Wall-clock countdown running. Feed Guard re-enables automatically at 0."
                                    } else {
                                        "Counts down only while Shorts/Reels/TikTok is on screen. Pauses when you leave."
                                    },
                                    style = MaterialTheme.typography.bodySmall,
                                    color = palette.muted
                                )
                                Spacer(modifier = Modifier.height(12.dp))
                                ReelLoanBar(
                                    grantedSeconds = active.grantedSeconds,
                                    usedSeconds = active.usedSeconds,
                                    isRunningOnFeed = state.liveLoanPill.isOnFeed || s.breakCountingMode == BreakCountingMode.WALL_CLOCK
                                )
                                Spacer(modifier = Modifier.height(12.dp))
                                OutlinedButton(
                                    onClick = vm::endActiveBreakEarly,
                                    shape = RoundedCornerShape(14.dp),
                                    modifier = Modifier.fillMaxWidth().testTag("reel_loan_return_early")
                                ) {
                                    Text("End break & re-enable Feed Guard")
                                }
                            }
                        }
                    }
                }

                if (debtMin > 0) {
                    item {
                        StillwaterCard(containerColor = palette.warning.copy(alpha = 0.14f)) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier.padding(16.dp)
                            ) {
                                Icon(Icons.Rounded.Schedule, contentDescription = null, tint = palette.warning)
                                Spacer(modifier = Modifier.width(12.dp))
                                Column {
                                    Text(
                                        text = "$debtMin min carried from earlier borrow",
                                        style = MaterialTheme.typography.titleSmall,
                                        color = palette.onSurface
                                    )
                                    Text(
                                        text = "Deducted automatically from today's break allowance.",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = palette.muted
                                    )
                                }
                            }
                        }
                    }
                }

                item {
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                        StillwaterCard(modifier = Modifier.weight(1f)) {
                            Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.fillMaxWidth().padding(14.dp)) {
                                CountUpNumber(target = remainingMin, suffix = "m", color = palette.primary)
                                Text("Left today", style = MaterialTheme.typography.labelSmall, color = palette.muted)
                            }
                        }
                        StillwaterCard(modifier = Modifier.weight(1f)) {
                            Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.fillMaxWidth().padding(14.dp)) {
                                CountUpNumber(target = todayUsedMin, suffix = "m", color = palette.warning)
                                Text("Used today", style = MaterialTheme.typography.labelSmall, color = palette.muted)
                            }
                        }
                        StillwaterCard(modifier = Modifier.weight(1f)) {
                            Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.fillMaxWidth().padding(14.dp)) {
                                CountUpNumber(target = todayBreaks.size, color = palette.accent)
                                Text("Breaks", style = MaterialTheme.typography.labelSmall, color = palette.muted)
                            }
                        }
                    }
                }

                item {
                    CreamPrimaryButton(
                        text = "Take a $requestedBreakMin min break",
                        onClick = { showBreakDialog = true },
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("reel_loan_borrow_button")
                    )
                }

                item {
                    StillwaterCard(modifier = Modifier.fillMaxWidth()) {
                        Column(
                            verticalArrangement = Arrangement.spacedBy(14.dp),
                            modifier = Modifier.padding(18.dp)
                        ) {
                            Text("Daily allowance rules", style = MaterialTheme.typography.titleLarge, color = palette.onSurface)
                            RulerScrubber(
                                value = dailyAllowance,
                                minValue = 0,
                                maxValue = 180,
                                step = 5,
                                unitLabel = "min / day",
                                onValueChange = { dailyAllowance = it },
                                testTagName = "loan_length_ruler"
                            )
                            Text("Counting mode", style = MaterialTheme.typography.titleSmall, color = palette.onSurface)
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                FilterChip(
                                    selected = countingMode == BreakCountingMode.WALL_CLOCK,
                                    onClick = { countingMode = BreakCountingMode.WALL_CLOCK },
                                    label = { Text("Wall-clock") }
                                )
                                FilterChip(
                                    selected = countingMode == BreakCountingMode.ONLY_WATCHING,
                                    onClick = { countingMode = BreakCountingMode.ONLY_WATCHING },
                                    label = { Text("Only while watching") }
                                )
                            }
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text("Borrow from tomorrow", style = MaterialTheme.typography.titleSmall, color = palette.onSurface)
                                    Text(
                                        text = "When today hits 0, allow borrowing and deduct it tomorrow.",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = palette.muted
                                    )
                                }
                                Switch(checked = borrowEnabled, onCheckedChange = { borrowEnabled = it })
                            }
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text("10s breath & reason check-in", style = MaterialTheme.typography.titleSmall, color = palette.onSurface)
                                    Text(
                                        text = "Pause for 10 calm seconds before a break starts.",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = palette.muted
                                    )
                                }
                                Switch(checked = frictionEnabled, onCheckedChange = { frictionEnabled = it })
                            }
                            CreamPrimaryButton(
                                text = "Save allowance settings",
                                onClick = {
                                    vm.setDailyBreakAllowance(dailyAllowance)
                                    vm.setBreakCountingMode(countingMode)
                                    vm.setBorrowFromTomorrow(borrowEnabled)
                                    vm.setBreakFriction(frictionEnabled)
                                },
                                modifier = Modifier.fillMaxWidth().testTag("reel_loan_save_rules")
                            )
                        }
                    }
                }

                item {
                    Text("Break history", style = MaterialTheme.typography.titleMedium, color = palette.onSurface)
                }

                if (state.reelLoans.isEmpty()) {
                    item {
                        StillwaterEmptyState(
                            title = "No breaks logged yet",
                            subtitle = "Breaks taken from the Home orb or Block Screen appear here with exact minutes."
                        )
                    }
                } else {
                    items(state.reelLoans) { loan ->
                        StillwaterCard(modifier = Modifier.fillMaxWidth()) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier.padding(14.dp)
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(loan.reason, style = MaterialTheme.typography.titleSmall, color = palette.onSurface)
                                    Text(
                                        text = "${fmt.format(Date(loan.startAt))} • Used ${loan.usedSeconds / 60}m ${loan.usedSeconds % 60}s / ${loan.grantedSeconds / 60}m",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = palette.muted
                                    )
                                }
                                StateChip(
                                    active = loan.active,
                                    activeLabel = "Live",
                                    inactiveLabel = "Done"
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    if (showBreakDialog) {
        var breathLeft by remember { mutableIntStateOf(if (s.breakFrictionEnabled) 10 else 0) }
        LaunchedEffect(Unit) {
            while (breathLeft > 0) {
                delay(1_000L)
                breathLeft--
            }
        }
        AlertDialog(
            onDismissRequest = { showBreakDialog = false },
            title = { Text(if (breathLeft > 0) "Take 10 quiet seconds" else "Choose length & reason") },
            text = {
                if (breathLeft > 0) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.fillMaxWidth()) {
                        BreathCircle(totalSeconds = 10, remainingSeconds = breathLeft, size = 180.dp)
                    }
                } else {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            listOf(1, 5, 10, 15).forEach { m ->
                                FilterChip(
                                    selected = requestedBreakMin == m,
                                    onClick = { requestedBreakMin = m },
                                    label = { Text("${m}m") }
                                )
                            }
                        }
                        val reasons = listOf("Bored", "Taking a break", "Looking for something specific", "Habit")
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            reasons.forEach { reason ->
                                FilterChip(
                                    selected = false,
                                    onClick = {
                                        vm.takeFeedGuardBreak(requestedBreakMin, reason, "com.google.android.youtube")
                                        showBreakDialog = false
                                    },
                                    label = { Text(reason) }
                                )
                            }
                        }
                    }
                }
            },
            confirmButton = {},
            dismissButton = {
                TextButton(onClick = { showBreakDialog = false }) { Text("Never mind") }
            }
        )
    }
}
