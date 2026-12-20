package com.example.ui.screens

import androidx.compose.foundation.background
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.example.ui.StillwaterUiState
import com.example.ui.components.AnimatedBarChart
import com.example.ui.components.AnimatedLineChart
import com.example.ui.components.BarDatum
import com.example.ui.components.CalendarHeatMap
import com.example.ui.components.FocusRing24Hour
import com.example.ui.components.StillwaterCard
import com.example.ui.components.StillwaterEmptyState
import com.example.ui.theme.StillwaterTokens
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter

@Composable
fun InsightsScreen(state: StillwaterUiState) {
    val palette = StillwaterTokens.palette
    var tab by remember { mutableIntStateOf(0) } // 0=Day, 1=Week, 2=Month
    val fmt = DateTimeFormatter.ISO_LOCAL_DATE
    val dayShort = DateTimeFormatter.ofPattern("EEE")
    val today = LocalDate.now()

    val last7Days = remember { (6L downTo 0L).map { today.minusDays(it) } }
    val last28Days = remember { (27L downTo 0L).map { today.minusDays(it) } }

    // 24-hour focus ring minutes from StudySessions
    val hourlyFocus = remember(state.studySessions, tab) {
        val arr = IntArray(24)
        val cutoffDays = when (tab) { 0 -> 0L; 1 -> 6L; else -> 29L }
        val minDate = today.minusDays(cutoffDays)
        state.studySessions.forEach { sess ->
            val dt = Instant.ofEpochMilli(sess.startAtMs).atZone(ZoneId.systemDefault())
            if (!dt.toLocalDate().isBefore(minDate)) {
                arr[dt.hour] += sess.completedMinutes
            }
        }
        arr.toList()
    }
    val totalFocusMins = hourlyFocus.sum()

    // Weekly focus bars
    val weeklyFocusData = remember(state.studySessions) {
        last7Days.map { d ->
            val key = d.format(fmt)
            val mins = state.studySessions.filter { it.dateKey == key }.sumOf { it.completedMinutes }
            BarDatum(d.format(dayShort).take(2), mins.toFloat())
        }
    }

    // Screen time trend (last 7 days)
    val screenTrendData = remember(state.allUsage) {
        last7Days.map { d ->
            val key = d.format(fmt)
            val mins = state.allUsage.filter { it.dateKey == key }.sumOf { it.totalMinutes }
            BarDatum(d.format(dayShort).take(2), mins.toFloat())
        }
    }

    // Feeds blocked trend (last 7 days)
    val blocksTrendData = remember(state.recentBlocks) {
        last7Days.map { d ->
            val key = d.format(fmt)
            val count = state.recentBlocks.count { it.dateKey == key }
            BarDatum(d.format(dayShort).take(2), count.toFloat())
        }
    }

    // 28-day calendar heat map
    val heatMapData = remember(state.studySessions, state.recentBlocks) {
        last28Days.map { d ->
            val key = d.format(fmt)
            val focusScore = state.studySessions.filter { it.dateKey == key }.sumOf { it.completedMinutes } / 60f
            val blockScore = state.recentBlocks.count { it.dateKey == key } / 10f
            (focusScore + blockScore).coerceIn(0f, 1f)
        }
    }

    // Loan reasons breakdown
    val loanReasons = remember(state.reelLoans) {
        val grouped = state.reelLoans.groupingBy { it.reason.ifBlank { "Unspecified" } }.eachCount()
        grouped.entries.sortedByDescending { it.value }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
    ) {
        Column(modifier = Modifier.padding(horizontal = 20.dp, vertical = 12.dp)) {
            Text("Insights", style = MaterialTheme.typography.headlineLarge, color = palette.onSurface)
            Text("Patterns noticed gently, stored only on this phone.", style = MaterialTheme.typography.bodySmall, color = palette.muted)
        }
        TabRow(selectedTabIndex = tab, containerColor = Color.Transparent) {
            Tab(selected = tab == 0, onClick = { tab = 0 }, text = { Text("Day") })
            Tab(selected = tab == 1, onClick = { tab = 1 }, text = { Text("Week") })
            Tab(selected = tab == 2, onClick = { tab = 2 }, text = { Text("Month") })
        }

        LazyColumn(
            contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 16.dp, bottom = 112.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
            modifier = Modifier.fillMaxSize()
        ) {
            // Daily Break Allowance summary
            item {
                val usedMin = (state.todayAllowance?.usedSeconds ?: 0) / 60
                val totalMin = state.settings.dailyBreakAllowanceMinutes
                StillwaterCard(modifier = Modifier.fillMaxWidth()) {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(18.dp)) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text("Daily Break Allowance", style = MaterialTheme.typography.titleMedium, color = palette.onSurface)
                            Text(
                                text = "${state.remainingBreakMinutes}m / ${totalMin}m left",
                                style = MaterialTheme.typography.labelMedium,
                                color = palette.primary
                            )
                        }
                        LinearProgressIndicator(
                            progress = {
                                if (totalMin <= 0) 1f else (usedMin.toFloat() / totalMin.toFloat()).coerceIn(0f, 1f)
                            },
                            color = palette.primary,
                            trackColor = palette.surfaceAlt,
                            modifier = Modifier.fillMaxWidth()
                        )
                        Text(
                            text = "Used today: ${usedMin}m • Mode: ${state.settings.breakCountingMode.label}",
                            style = MaterialTheme.typography.bodySmall,
                            color = palette.muted
                        )
                    }
                }
            }

            // 24-hour focus ring
            item {
                StillwaterCard(modifier = Modifier.fillMaxWidth()) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        modifier = Modifier.fillMaxWidth().padding(18.dp)
                    ) {
                        FocusRing24Hour(
                            hourlyMinutes = hourlyFocus,
                            totalMinutesLabel = "${totalFocusMins / 60}h ${totalFocusMins % 60}m"
                        )
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            text = "Shows when your study sessions naturally cluster.",
                            style = MaterialTheme.typography.bodySmall,
                            color = palette.muted
                        )
                    }
                }
            }

            // Weekly focus bars
            item {
                StillwaterCard(modifier = Modifier.fillMaxWidth()) {
                    Column(modifier = Modifier.padding(18.dp)) {
                        Text("Study minutes (7 days)", style = MaterialTheme.typography.titleMedium, color = palette.onSurface)
                        Spacer(modifier = Modifier.height(12.dp))
                        AnimatedBarChart(data = weeklyFocusData, barColor = palette.primary)
                    }
                }
            }

            // Calendar heat map (especially useful on Month/Week)
            item {
                StillwaterCard(modifier = Modifier.fillMaxWidth()) {
                    Column(modifier = Modifier.padding(18.dp)) {
                        Text("28-day stillness heat map", style = MaterialTheme.typography.titleMedium, color = palette.onSurface)
                        Spacer(modifier = Modifier.height(10.dp))
                        CalendarHeatMap(dayIntensities = heatMapData)
                    }
                }
            }

            // Top subjects
            item {
                StillwaterCard(modifier = Modifier.fillMaxWidth()) {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.padding(18.dp)) {
                        Text("Top subjects", style = MaterialTheme.typography.titleMedium, color = palette.onSurface)
                        val maxSubj = (state.studySubjects.maxOfOrNull { it.totalMinutes } ?: 1).coerceAtLeast(1)
                        state.studySubjects.sortedByDescending { it.totalMinutes }.forEach { subj ->
                            Column {
                                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                                    Box(modifier = Modifier.size(10.dp).clip(CircleShape).background(Color(subj.colorHex)))
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Text(subj.name, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
                                    Text("${subj.totalMinutes} min", style = MaterialTheme.typography.labelMedium, color = palette.muted)
                                }
                                Spacer(modifier = Modifier.height(4.dp))
                                LinearProgressIndicator(
                                    progress = { (subj.totalMinutes.toFloat() / maxSubj).coerceIn(0f, 1f) },
                                    color = Color(subj.colorHex),
                                    trackColor = palette.surfaceAlt,
                                    modifier = Modifier.fillMaxWidth()
                                )
                            }
                        }
                    }
                }
            }

            // Screen time trend & Feeds blocked trend
            item {
                StillwaterCard(modifier = Modifier.fillMaxWidth()) {
                    Column(modifier = Modifier.padding(18.dp)) {
                        Text("Screen-time trend (min/day)", style = MaterialTheme.typography.titleMedium, color = palette.onSurface)
                        Spacer(modifier = Modifier.height(10.dp))
                        AnimatedLineChart(data = screenTrendData, lineColor = palette.accent)
                    }
                }
            }

            item {
                StillwaterCard(modifier = Modifier.fillMaxWidth()) {
                    Column(modifier = Modifier.padding(18.dp)) {
                        Text("Feeds stopped trend", style = MaterialTheme.typography.titleMedium, color = palette.onSurface)
                        Spacer(modifier = Modifier.height(10.dp))
                        AnimatedLineChart(data = blocksTrendData, lineColor = palette.success)
                    }
                }
            }

            // Break reasons breakdown
            item {
                StillwaterCard(modifier = Modifier.fillMaxWidth()) {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.padding(18.dp)) {
                        Text("Break reasons", style = MaterialTheme.typography.titleMedium, color = palette.onSurface)
                        if (loanReasons.isEmpty()) {
                            StillwaterEmptyState(
                                title = "No breaks logged",
                                subtitle = "Your one-tap reasons when taking a short-video break appear here."
                            )
                        } else {
                            val totalLoans = state.reelLoans.size.coerceAtLeast(1)
                            loanReasons.forEach { (reason, count) ->
                                val pct = (count * 100) / totalLoans
                                Column {
                                    Row(modifier = Modifier.fillMaxWidth()) {
                                        Text(reason, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
                                        Text("$count ($pct%)", style = MaterialTheme.typography.labelMedium, color = palette.primary)
                                    }
                                    Spacer(modifier = Modifier.height(4.dp))
                                    LinearProgressIndicator(
                                        progress = { count.toFloat() / totalLoans.toFloat() },
                                        color = palette.primary,
                                        trackColor = palette.surfaceAlt,
                                        modifier = Modifier.fillMaxWidth()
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
