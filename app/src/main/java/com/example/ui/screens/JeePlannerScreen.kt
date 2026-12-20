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
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.rounded.AddTask
import androidx.compose.material.icons.rounded.Assessment
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Insights
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Psychology
import androidx.compose.material.icons.rounded.Public
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.School
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.db.JeePlanItem
import com.example.domain.GapSeverity
import com.example.domain.JeeLocalAnalyzer
import com.example.ui.StillwaterUiState
import com.example.ui.StillwaterViewModel
import com.example.ui.components.CreamPrimaryButton
import com.example.ui.components.SentinelBackdrop
import com.example.ui.components.StillwaterCard
import com.example.ui.components.StillwaterEmptyState
import com.example.ui.theme.StillwaterTokens
import com.example.ui.theme.TabularTimerStyle
import java.time.LocalDate
import kotlin.math.roundToInt

/**
 * Full standalone JEE 2025 Study Planner Dashboard screen reachable from Home, Study, and You.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun JeeDashboardScreen(
    state: StillwaterUiState,
    vm: StillwaterViewModel,
    onBack: () -> Unit,
    onOpenSettings: () -> Unit,
    onOpenStudyMode: () -> Unit
) {
    val palette = StillwaterTokens.palette
    SentinelBackdrop {
        Scaffold(
            containerColor = Color.Transparent,
            topBar = {
                TopAppBar(
                    title = {
                        Column {
                            Text("JEE 2025 Study Planner", style = MaterialTheme.typography.headlineSmall)
                            Text("Revision modules, mock schedules & progress audit", style = MaterialTheme.typography.labelSmall, color = palette.muted)
                        }
                    },
                    navigationIcon = {
                        IconButton(onClick = onBack, modifier = Modifier.testTag("jee_dashboard_back")) {
                            Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back")
                        }
                    },
                    actions = {
                        IconButton(onClick = onOpenSettings, modifier = Modifier.testTag("jee_dashboard_settings")) {
                            Icon(Icons.Rounded.Settings, contentDescription = "Open Settings")
                        }
                    },
                    colors = TopAppBarDefaults.topAppBarColors(containerColor = Color.Transparent)
                )
            }
        ) { padding ->
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(top = padding.calculateTopPadding())
            ) {
                JeePlannerContent(
                    state = state,
                    vm = vm,
                    onOpenSettings = onOpenSettings,
                    onOpenStudyMode = onOpenStudyMode
                )
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun JeePlannerContent(
    state: StillwaterUiState,
    vm: StillwaterViewModel,
    onOpenSettings: () -> Unit,
    onOpenStudyMode: () -> Unit = {}
) {
    val palette = StillwaterTokens.palette
    val jeeUi by vm.jeeUi.collectAsStateWithLifecycle()
    val uriHandler = LocalUriHandler.current

    val snapshot = remember(
        state.studySubjects,
        state.studySessions,
        state.tasks,
        state.classSessions,
        state.todayBlockCount,
        state.totalBlockCount
    ) {
        JeeLocalAnalyzer.analyze(
            today = LocalDate.now(),
            subjects = state.studySubjects,
            sessions = state.studySessions,
            tasks = state.tasks,
            classSessions = state.classSessions,
            todayBlocks = state.todayBlockCount,
            totalBlocks = state.totalBlockCount
        )
    }

    val revisionModules = remember(state.jeePlanItems) {
        state.jeePlanItems.filter { it.kind == "REVISION_MODULE" }
    }
    val mockTests = remember(state.jeePlanItems) {
        state.jeePlanItems.filter { it.kind == "MOCK_TEST" }
    }

    val modulesDone = revisionModules.count { it.completed }
    val mocksDone = mockTests.count { it.completed }
    val avgMockScore = remember(mockTests) {
        val scores = mockTests.mapNotNull { it.mockScoreOutOf300 }
        if (scores.isEmpty()) null else scores.average().roundToInt()
    }

    // Progress readiness metric computed strictly from real Room progress
    val readinessPercent = remember(snapshot, revisionModules, mockTests) {
        val pcmScore = (
            minOf(snapshot.physicsMinutes, 180) +
                minOf(snapshot.chemistryMinutes, 180) +
                minOf(snapshot.mathMinutes, 180)
            ) / 540f * 45f
        val moduleScore = if (revisionModules.isEmpty()) 0f else (modulesDone.toFloat() / revisionModules.size) * 25f
        val mockScore = if (mockTests.isEmpty()) 0f else (mocksDone.toFloat() / mockTests.size) * 20f
        val taskTotal = snapshot.completedTasksCount + snapshot.pendingTasksCount
        val taskScore = if (taskTotal == 0) 0f else (snapshot.completedTasksCount.toFloat() / taskTotal) * 10f
        (pcmScore + moduleScore + mockScore + taskScore).roundToInt().coerceIn(0, 100)
    }

    var dashboardSection by remember { mutableIntStateOf(0) } // 0 = Revision & Mocks, 1 = Google Search & Smart Match
    var selectedStrategy by remember { mutableStateOf("Balanced PCM") }
    var customFocusInput by remember { mutableStateOf("") }
    var researchPrompt by remember { mutableStateOf("") }
    var semanticQuery by remember { mutableStateOf(jeeUi.semanticQuery) }
    var mockScoreTarget by remember { mutableStateOf<JeePlanItem?>(null) }
    var mockScoreDraft by remember { mutableStateOf("") }
    val hasKey = state.settings.geminiApiKey.isNotBlank()

    LazyColumn(
        contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 12.dp, bottom = 112.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
        modifier = Modifier
            .fillMaxSize()
            .testTag("jee_planner_screen")
    ) {
        // 1. JEE 2025 Readiness & Progress Overview Card
        item {
            StillwaterCard(
                modifier = Modifier.fillMaxWidth(),
                containerColor = palette.surfaceAlt,
                borderColor = palette.primary.copy(alpha = 0.38f)
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp), modifier = Modifier.padding(16.dp)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "JEE 2025 DASHBOARD · ${snapshot.daysRemaining}D TO EXAM",
                                style = MaterialTheme.typography.labelMedium,
                                color = palette.primary
                            )
                            Text(
                                text = snapshot.targetDateLabel,
                                style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.Bold),
                                color = palette.onSurface
                            )
                            Text(
                                text = "Modules: $modulesDone/${revisionModules.size} · Mocks: $mocksDone/${mockTests.size}" +
                                    (avgMockScore?.let { " · Avg: $it/300" } ?: ""),
                                style = MaterialTheme.typography.bodySmall,
                                color = palette.muted
                            )
                        }
                        Surface(
                            shape = RoundedCornerShape(16.dp),
                            color = palette.primary.copy(alpha = 0.16f),
                            border = BorderStroke(1.dp, palette.primary.copy(alpha = 0.45f))
                        ) {
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp)
                            ) {
                                Text(
                                    text = "$readinessPercent%",
                                    style = TabularTimerStyle.copy(
                                        fontSize = MaterialTheme.typography.headlineMedium.fontSize,
                                        fontWeight = FontWeight.ExtraBold
                                    ),
                                    color = palette.primary
                                )
                                Text("readiness", style = MaterialTheme.typography.labelSmall, color = palette.onSurface)
                            }
                        }
                    }

                    LinearProgressIndicator(
                        progress = { readinessPercent / 100f },
                        color = palette.primary,
                        trackColor = palette.surface,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(7.dp)
                            .clip(RoundedCornerShape(999.dp))
                    )

                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        JeeMetricPill("Physics", "${snapshot.physicsMinutes}m", Modifier.weight(1f))
                        JeeMetricPill("Chemistry", "${snapshot.chemistryMinutes}m", Modifier.weight(1f))
                        JeeMetricPill("Maths", "${snapshot.mathMinutes}m", Modifier.weight(1f))
                        JeeMetricPill("Mocks", "${snapshot.mockMinutes}m", Modifier.weight(1f))
                    }
                }
            }
        }

        // Section switcher: Modules & Mocks vs Google Search & Smart Match
        item {
            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                FilterChip(
                    selected = dashboardSection == 0,
                    onClick = { dashboardSection = 0 },
                    leadingIcon = { Icon(Icons.Rounded.School, contentDescription = null, modifier = Modifier.size(16.dp)) },
                    label = { Text("Modules & Mocks (${revisionModules.size + mockTests.size})") },
                    modifier = Modifier
                        .weight(1f)
                        .defaultMinSize(minHeight = 48.dp)
                        .testTag("jee_tab_modules_mocks")
                )
                FilterChip(
                    selected = dashboardSection == 1,
                    onClick = { dashboardSection = 1 },
                    leadingIcon = { Icon(Icons.Rounded.Public, contentDescription = null, modifier = Modifier.size(16.dp)) },
                    label = { Text("Search & Gaps") },
                    modifier = Modifier
                        .weight(1f)
                        .defaultMinSize(minHeight = 48.dp)
                        .testTag("jee_tab_search_gaps")
                )
            }
        }

        // Missing Gemini API key banner
        if (!hasKey) {
            item {
                StillwaterCard(
                    modifier = Modifier.fillMaxWidth(),
                    containerColor = palette.warning.copy(alpha = 0.12f),
                    borderColor = palette.warning.copy(alpha = 0.35f)
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.padding(16.dp)) {
                        Text(
                            text = "Paste your Gemini API Key to unlock AI Planning",
                            style = MaterialTheme.typography.titleMedium,
                            color = palette.onSurface
                        )
                        Text(
                            text = "KouFocus is 100% local and never uses an external server. Add your Gemini key in Settings to generate tailored revision modules, mock schedules, Google Search insights, and semantic matching.",
                            style = MaterialTheme.typography.bodySmall,
                            color = palette.muted
                        )
                        OutlinedButton(
                            onClick = onOpenSettings,
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .defaultMinSize(minHeight = 48.dp)
                                .testTag("jee_open_settings")
                        ) {
                            Icon(Icons.Rounded.Settings, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("Open Settings to Add Key")
                        }
                    }
                }
            }
        }

        if (dashboardSection == 0) {
            // 2. Gemini AI Planner Generator Card
            item {
                StillwaterCard(modifier = Modifier.fillMaxWidth()) {
                    Column(verticalArrangement = Arrangement.spacedBy(12.dp), modifier = Modifier.padding(16.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Rounded.AutoAwesome, contentDescription = null, tint = palette.primary)
                            Spacer(modifier = Modifier.width(8.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text("Gemini AI Schedule Generator", style = MaterialTheme.typography.titleMedium)
                                Text(
                                    text = "Builds 5 daily revision modules & 4 CBT mock test shifts around your progress and classes.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = palette.muted
                                )
                            }
                        }

                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            listOf(
                                "Balanced PCM",
                                "Boost Weakest Subject",
                                "High-Weightage Sprint",
                                "3h Mock Intensive"
                            ).forEach { mode ->
                                FilterChip(
                                    selected = selectedStrategy == mode,
                                    onClick = { selectedStrategy = mode },
                                    label = { Text(mode) },
                                    modifier = Modifier.defaultMinSize(minHeight = 48.dp)
                                )
                            }
                        }

                        OutlinedTextField(
                            value = customFocusInput,
                            onValueChange = { customFocusInput = it },
                            placeholder = { Text("Optional focus: e.g. Electrostatics, GOC mechanisms, Sundays 9 AM mocks") },
                            shape = RoundedCornerShape(14.dp),
                            maxLines = 2,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("jee_planner_custom_input")
                        )

                        CreamPrimaryButton(
                            text = if (jeeUi.isGeneratingPlan) "Generating Plan…" else "Generate Daily Modules & Mock Schedule",
                            enabled = !jeeUi.isGeneratingPlan,
                            onClick = { vm.generateJeeModulesAndMocks(selectedStrategy, customFocusInput) },
                            modifier = Modifier.testTag("jee_generate_plan_button")
                        )

                        if (jeeUi.isGeneratingPlan) {
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = palette.primary.copy(alpha = 0.1f),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(verticalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(12.dp)) {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                                        Spacer(modifier = Modifier.width(10.dp))
                                        Text(
                                            text = jeeUi.plannerStage.ifBlank { "Generating your personalized JEE schedule…" },
                                            style = MaterialTheme.typography.bodySmall,
                                            color = palette.onSurface
                                        )
                                    }
                                    LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                                }
                            }
                        }

                        jeeUi.plannerError?.let { err ->
                            Text(err, style = MaterialTheme.typography.bodySmall, color = palette.danger)
                        }

                        if (jeeUi.plannerCoachNote.isNotBlank()) {
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = palette.surfaceAlt,
                                border = BorderStroke(1.dp, palette.hairline),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(verticalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.padding(12.dp)) {
                                    if (jeeUi.plannerModelUsed.isNotBlank()) {
                                        Text(
                                            text = "Strategy Note · ${jeeUi.plannerModelUsed}",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = palette.primary
                                        )
                                    }
                                    Text(jeeUi.plannerCoachNote, style = MaterialTheme.typography.bodySmall, color = palette.onSurface)
                                }
                            }
                        }
                    }
                }
            }

            // 3. Daily Revision Modules Section
            item {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = "Daily Revision Modules ($modulesDone/${revisionModules.size})",
                        style = MaterialTheme.typography.titleMedium,
                        color = palette.onSurface
                    )
                    Text("Saved locally", style = MaterialTheme.typography.labelSmall, color = palette.muted)
                }
            }

            if (revisionModules.isEmpty()) {
                item {
                    StillwaterEmptyState(
                        title = "No revision modules generated yet",
                        subtitle = "Tap \"Generate Daily Modules & Mock Schedule\" above so Gemini AI creates focused modules around your classes and study hours."
                    )
                }
            } else {
                items(revisionModules, key = { it.id }) { mod ->
                    JeeModuleCard(
                        item = mod,
                        onToggleDone = { vm.toggleJeePlanItemCompleted(mod) },
                        onStartStudy = {
                            vm.startDeepSessionForJeeItem(mod)
                            onOpenStudyMode()
                        },
                        onAddToTodo = {
                            vm.addSuggestedJeeTaskToTodo(mod.title, mod.subject, mod.durationMinutes)
                        },
                        onDelete = { vm.deleteJeePlanItem(mod) }
                    )
                }
            }

            // 4. Mock Test Schedule Section
            item {
                Spacer(modifier = Modifier.height(4.dp))
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = "Mock Test Schedule ($mocksDone/${mockTests.size})",
                        style = MaterialTheme.typography.titleMedium,
                        color = palette.onSurface
                    )
                    avgMockScore?.let {
                        Text("Avg Score: $it / 300", style = MaterialTheme.typography.labelMedium, color = palette.primary)
                    }
                }
            }

            if (mockTests.isEmpty()) {
                item {
                    StillwaterEmptyState(
                        title = "No CBT mock test schedule yet",
                        subtitle = "Generate a schedule above to map 3-hour NTA shifts and post-mock mistake analysis up to January 20."
                    )
                }
            } else {
                items(mockTests, key = { it.id }) { mock ->
                    JeeMockCard(
                        item = mock,
                        onToggleDone = { vm.toggleJeePlanItemCompleted(mock) },
                        onLogScore = {
                            mockScoreTarget = mock
                            mockScoreDraft = mock.mockScoreOutOf300?.toString().orEmpty()
                        },
                        onStartTimer = {
                            vm.startDeepSessionForJeeItem(mock)
                            onOpenStudyMode()
                        },
                        onAddToTodo = {
                            vm.addSuggestedJeeTaskToTodo("${mock.title} + Analysis", "JEE Mock & PYQ", mock.durationMinutes)
                        },
                        onDelete = { vm.deleteJeePlanItem(mock) }
                    )
                }
            }
        } else {
            // ==================== TAB 2: GOOGLE SEARCH, AUDIT GAPS & SMART MATCH ====================
            // Local Audit: What you haven't told / tracked yet
            item {
                StillwaterCard(modifier = Modifier.fillMaxWidth()) {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.padding(16.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Rounded.Insights, contentDescription = null, tint = palette.warning)
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = "What you haven't added or logged yet",
                                style = MaterialTheme.typography.titleMedium,
                                color = palette.onSurface
                            )
                        }
                        Text(
                            text = "Checked directly from your Study Mode hours, To-Do tasks, and weekly Class Routine.",
                            style = MaterialTheme.typography.bodySmall,
                            color = palette.muted
                        )

                        snapshot.gaps.forEach { gap ->
                            val tint = when (gap.severity) {
                                GapSeverity.HIGH -> palette.danger
                                GapSeverity.MEDIUM -> palette.warning
                                GapSeverity.GOOD -> palette.success
                            }
                            Surface(
                                shape = RoundedCornerShape(14.dp),
                                color = tint.copy(alpha = 0.09f),
                                border = BorderStroke(1.dp, tint.copy(alpha = 0.28f)),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(
                                    verticalArrangement = Arrangement.spacedBy(6.dp),
                                    modifier = Modifier.padding(12.dp)
                                ) {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Icon(
                                            imageVector = if (gap.severity == GapSeverity.GOOD) Icons.Rounded.CheckCircle else Icons.Rounded.WarningAmber,
                                            contentDescription = null,
                                            tint = tint,
                                            modifier = Modifier.size(18.dp)
                                        )
                                        Spacer(modifier = Modifier.width(8.dp))
                                        Text(
                                            text = gap.title,
                                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                                            color = palette.onSurface
                                        )
                                    }
                                    Text(
                                        text = gap.detail,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = palette.muted
                                    )
                                    gap.suggestedTaskTitle?.let { taskTitle ->
                                        OutlinedButton(
                                            onClick = {
                                                vm.addSuggestedJeeTaskToTodo(
                                                    title = taskTitle,
                                                    subjectHint = gap.subjectHint,
                                                    estimatedMinutes = gap.suggestedMinutes
                                                )
                                            },
                                            shape = RoundedCornerShape(12.dp),
                                            modifier = Modifier
                                                .defaultMinSize(minHeight = 48.dp)
                                                .testTag("jee_gap_add_${gap.id}")
                                        ) {
                                            Icon(Icons.Rounded.AddTask, contentDescription = null, modifier = Modifier.size(16.dp))
                                            Spacer(modifier = Modifier.width(6.dp))
                                            Text("Add ${gap.suggestedMinutes}m to To-Do", maxLines = 1, overflow = TextOverflow.Ellipsis)
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // Google Search Deep Research & Study Plan Analyzer
            item {
                StillwaterCard(modifier = Modifier.fillMaxWidth()) {
                    Column(verticalArrangement = Arrangement.spacedBy(12.dp), modifier = Modifier.padding(16.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Rounded.Public, contentDescription = null, tint = palette.primary)
                            Spacer(modifier = Modifier.width(8.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text("Google Search & Deep Plan Audit", style = MaterialTheme.typography.titleMedium)
                                Text(
                                    text = "Researches JEE Jan 20 high-weightage chapters & rebuilds your plan around your classes.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = palette.muted
                                )
                            }
                        }

                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            val presets = listOf(
                                "Spot what I missed for Jan 20",
                                "High-weightage Physics & Chem plan",
                                "Schedule 3h mocks around my classes"
                            )
                            presets.forEach { preset ->
                                FilterChip(
                                    selected = researchPrompt == preset,
                                    onClick = { researchPrompt = preset },
                                    label = { Text(preset) },
                                    modifier = Modifier.defaultMinSize(minHeight = 48.dp)
                                )
                            }
                        }

                        OutlinedTextField(
                            value = researchPrompt,
                            onValueChange = { researchPrompt = it },
                            placeholder = { Text("Ask e.g. \"How should I revise Maths & Physics before Jan 20?\"") },
                            shape = RoundedCornerShape(14.dp),
                            maxLines = 3,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("jee_research_input")
                        )

                        CreamPrimaryButton(
                            text = if (jeeUi.isResearchRunning) "Researching with Google…" else "Search Google & Improve My Plan",
                            enabled = !jeeUi.isResearchRunning,
                            onClick = { vm.runJeeDeepResearch(researchPrompt) },
                            modifier = Modifier.testTag("jee_run_research")
                        )

                        if (jeeUi.isResearchRunning) {
                            Surface(
                                shape = RoundedCornerShape(14.dp),
                                color = palette.primary.copy(alpha = 0.1f),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(
                                    verticalArrangement = Arrangement.spacedBy(8.dp),
                                    modifier = Modifier.padding(12.dp)
                                ) {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                                        Spacer(modifier = Modifier.width(10.dp))
                                        Text(
                                            text = jeeUi.researchStage.ifBlank { "Running deep research…" },
                                            style = MaterialTheme.typography.bodySmall,
                                            color = palette.onSurface
                                        )
                                    }
                                    LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                                }
                            }
                        }

                        jeeUi.researchError?.let { err ->
                            Text(err, style = MaterialTheme.typography.bodySmall, color = palette.danger)
                        }

                        jeeUi.researchResult?.let { result ->
                            Surface(
                                shape = RoundedCornerShape(14.dp),
                                color = palette.surfaceAlt,
                                border = BorderStroke(1.dp, palette.hairline),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(verticalArrangement = Arrangement.spacedBy(12.dp), modifier = Modifier.padding(14.dp)) {
                                    if (result.modelUsed.isNotBlank()) {
                                        Text(
                                            text = "Grounded via Google Search · ${result.modelUsed}",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = palette.primary
                                        )
                                    }

                                    if (result.missedByUser.isNotEmpty()) {
                                        Text("What was missing in your plan", style = MaterialTheme.typography.titleSmall, color = palette.warning)
                                        result.missedByUser.forEach { bullet ->
                                            Text("• $bullet", style = MaterialTheme.typography.bodySmall, color = palette.onSurface)
                                        }
                                    }

                                    Text("Improved Jan 20 Study Plan", style = MaterialTheme.typography.titleSmall, color = palette.primary)
                                    Text(
                                        text = result.improvedPlanMarkdown,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = palette.onSurface
                                    )

                                    if (result.suggestedTasks.isNotEmpty()) {
                                        Text("Tap to add directly to To-Do", style = MaterialTheme.typography.titleSmall, color = palette.onSurface)
                                        result.suggestedTasks.forEachIndexed { idx, task ->
                                            Surface(
                                                shape = RoundedCornerShape(12.dp),
                                                color = palette.surface,
                                                border = BorderStroke(1.dp, palette.hairline),
                                                modifier = Modifier.fillMaxWidth()
                                            ) {
                                                Row(
                                                    verticalAlignment = Alignment.CenterVertically,
                                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
                                                ) {
                                                    Column(modifier = Modifier.weight(1f)) {
                                                        Text(task.title, style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Medium))
                                                        Text("${task.subject} · ${task.estimatedMinutes}m", style = MaterialTheme.typography.labelSmall, color = palette.muted)
                                                    }
                                                    TextButton(
                                                        onClick = {
                                                            vm.addSuggestedJeeTaskToTodo(
                                                                title = task.title,
                                                                subjectHint = task.subject,
                                                                estimatedMinutes = task.estimatedMinutes
                                                            )
                                                        },
                                                        modifier = Modifier
                                                            .defaultMinSize(minHeight = 48.dp)
                                                            .testTag("jee_add_ai_task_$idx")
                                                    ) {
                                                        Text("+ To-Do", color = palette.primary)
                                                    }
                                                }
                                            }
                                        }
                                    }

                                    if (result.searchQueries.isNotEmpty()) {
                                        Text(
                                            text = "Google searches: ${result.searchQueries.joinToString(" · ")}",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = palette.muted
                                        )
                                    }

                                    if (result.citations.isNotEmpty()) {
                                        Text("Google Search Sources", style = MaterialTheme.typography.titleSmall, color = palette.onSurface)
                                        result.citations.take(6).forEachIndexed { cIdx, cite ->
                                            Surface(
                                                shape = RoundedCornerShape(10.dp),
                                                color = palette.surface,
                                                border = BorderStroke(1.dp, palette.hairline),
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .defaultMinSize(minHeight = 48.dp)
                                                    .clickable {
                                                        runCatching { uriHandler.openUri(cite.url) }
                                                    }
                                                    .testTag("jee_citation_$cIdx")
                                            ) {
                                                Row(
                                                    verticalAlignment = Alignment.CenterVertically,
                                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp)
                                                ) {
                                                    Icon(Icons.Rounded.Public, contentDescription = null, tint = palette.primary, modifier = Modifier.size(16.dp))
                                                    Spacer(modifier = Modifier.width(8.dp))
                                                    Text(
                                                        text = cite.title,
                                                        style = MaterialTheme.typography.labelMedium,
                                                        color = palette.onSurface,
                                                        maxLines = 1,
                                                        overflow = TextOverflow.Ellipsis,
                                                        modifier = Modifier.weight(1f)
                                                    )
                                                    Icon(Icons.AutoMirrored.Rounded.OpenInNew, contentDescription = "Open source", tint = palette.muted, modifier = Modifier.size(16.dp))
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

            // Smart Semantic Search & Match (Gemini Embeddings + Cosine Similarity)
            item {
                StillwaterCard(modifier = Modifier.fillMaxWidth()) {
                    Column(verticalArrangement = Arrangement.spacedBy(12.dp), modifier = Modifier.padding(16.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Rounded.Psychology, contentDescription = null, tint = palette.primary)
                            Spacer(modifier = Modifier.width(8.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text("Smart Semantic Search & Match", style = MaterialTheme.typography.titleMedium)
                                Text(
                                    text = "Matches your query by meaning across your tasks, classes, study logs & high-yield JEE syllabus using Gemini embeddings.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = palette.muted
                                )
                            }
                        }

                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            listOf("easy scoring physics", "NCERT memorization chemistry", "evening free slots", "calculus weightage").forEach { chip ->
                                FilterChip(
                                    selected = semanticQuery == chip,
                                    onClick = {
                                        semanticQuery = chip
                                        vm.runSmartSemanticSearch(chip)
                                    },
                                    label = { Text(chip) },
                                    modifier = Modifier.defaultMinSize(minHeight = 48.dp)
                                )
                            }
                        }

                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            OutlinedTextField(
                                value = semanticQuery,
                                onValueChange = { semanticQuery = it },
                                placeholder = { Text("Search by concept or goal…") },
                                singleLine = true,
                                shape = RoundedCornerShape(14.dp),
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("jee_semantic_input")
                            )
                            OutlinedButton(
                                onClick = { vm.runSmartSemanticSearch(semanticQuery) },
                                enabled = !jeeUi.isSearchingSemantic && semanticQuery.isNotBlank(),
                                shape = RoundedCornerShape(14.dp),
                                modifier = Modifier
                                    .defaultMinSize(minHeight = 52.dp)
                                    .testTag("jee_semantic_search_btn")
                            ) {
                                if (jeeUi.isSearchingSemantic) {
                                    CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                                } else {
                                    Icon(Icons.Rounded.Search, contentDescription = "Run semantic search")
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text("Match")
                                }
                            }
                        }

                        jeeUi.semanticError?.let { err ->
                            Text(err, style = MaterialTheme.typography.bodySmall, color = palette.danger)
                        }

                        if (jeeUi.semanticMatches.isNotEmpty()) {
                            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                jeeUi.semanticMatches.forEachIndexed { idx, match ->
                                    Surface(
                                        shape = RoundedCornerShape(12.dp),
                                        color = palette.surfaceAlt,
                                        border = BorderStroke(1.dp, palette.hairline),
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .testTag("jee_semantic_result_$idx")
                                    ) {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            modifier = Modifier.padding(12.dp)
                                        ) {
                                            Box(
                                                contentAlignment = Alignment.Center,
                                                modifier = Modifier
                                                    .size(44.dp)
                                                    .clip(CircleShape)
                                                    .background(palette.primary.copy(alpha = 0.16f))
                                            ) {
                                                Text(
                                                    text = "${match.similarityPercent}%",
                                                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                                                    color = palette.primary
                                                )
                                            }
                                            Spacer(modifier = Modifier.width(12.dp))
                                            Column(modifier = Modifier.weight(1f)) {
                                                Text(
                                                    text = match.item.category.uppercase(),
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = palette.primary
                                                )
                                                Text(
                                                    text = match.item.title,
                                                    style = MaterialTheme.typography.titleSmall,
                                                    color = palette.onSurface
                                                )
                                                Text(
                                                    text = match.item.subtitle,
                                                    style = MaterialTheme.typography.bodySmall,
                                                    color = palette.muted
                                                )
                                            }
                                            TextButton(
                                                onClick = {
                                                    vm.addSuggestedJeeTaskToTodo(
                                                        title = match.item.title,
                                                        subjectHint = match.item.subjectHint,
                                                        estimatedMinutes = match.item.suggestedMinutes
                                                    )
                                                },
                                                modifier = Modifier.defaultMinSize(minHeight = 48.dp)
                                            ) {
                                                Icon(Icons.Rounded.AutoAwesome, contentDescription = "Queue task", modifier = Modifier.size(16.dp))
                                                Spacer(modifier = Modifier.width(4.dp))
                                                Text("Queue")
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
    }

    mockScoreTarget?.let { targetMock ->
        AlertDialog(
            onDismissRequest = { mockScoreTarget = null },
            title = { Text("Record Mock Score") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(targetMock.title, style = MaterialTheme.typography.titleSmall)
                    OutlinedTextField(
                        value = mockScoreDraft,
                        onValueChange = { s -> mockScoreDraft = s.filter { it.isDigit() }.take(3) },
                        label = { Text("Score out of 300") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        val score = mockScoreDraft.toIntOrNull() ?: 0
                        vm.recordJeeMockScore(targetMock, score)
                        mockScoreTarget = null
                    }
                ) { Text("Save") }
            },
            dismissButton = {
                TextButton(onClick = { mockScoreTarget = null }) { Text("Cancel") }
            }
        )
    }
}

@Composable
private fun JeeModuleCard(
    item: JeePlanItem,
    onToggleDone: () -> Unit,
    onStartStudy: () -> Unit,
    onAddToTodo: () -> Unit,
    onDelete: () -> Unit
) {
    val palette = StillwaterTokens.palette
    StillwaterCard(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("jee_module_card_${item.id}"),
        containerColor = if (item.completed) palette.surfaceAlt.copy(alpha = 0.65f) else palette.surface
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(14.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                Checkbox(checked = item.completed, onCheckedChange = { onToggleDone() })
                Column(modifier = Modifier.weight(1f)) {
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            text = item.subject.uppercase(),
                            style = MaterialTheme.typography.labelSmall,
                            color = palette.primary
                        )
                        Text(
                            text = "• ${item.scheduledDayLabel} (${item.scheduledTimeSlot}) • ${item.durationMinutes}m",
                            style = MaterialTheme.typography.labelSmall,
                            color = palette.muted,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    Text(
                        text = item.title,
                        style = MaterialTheme.typography.titleSmall.copy(
                            textDecoration = if (item.completed) TextDecoration.LineThrough else TextDecoration.None
                        ),
                        color = if (item.completed) palette.muted else palette.onSurface
                    )
                }
                IconButton(onClick = onDelete) {
                    Icon(Icons.Rounded.Delete, contentDescription = "Delete module", tint = palette.muted)
                }
            }
            Text(
                text = item.topicsSummary,
                style = MaterialTheme.typography.bodySmall,
                color = palette.muted
            )
            if (!item.completed) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                    OutlinedButton(
                        onClick = onStartStudy,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .weight(1f)
                            .defaultMinSize(minHeight = 48.dp)
                    ) {
                        Icon(Icons.Rounded.PlayArrow, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Start ${item.durationMinutes}m")
                    }
                    OutlinedButton(
                        onClick = onAddToTodo,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.defaultMinSize(minHeight = 48.dp)
                    ) {
                        Text("+ To-Do")
                    }
                }
            }
        }
    }
}

@Composable
private fun JeeMockCard(
    item: JeePlanItem,
    onToggleDone: () -> Unit,
    onLogScore: () -> Unit,
    onStartTimer: () -> Unit,
    onAddToTodo: () -> Unit,
    onDelete: () -> Unit
) {
    val palette = StillwaterTokens.palette
    StillwaterCard(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("jee_mock_card_${item.id}"),
        containerColor = if (item.completed) palette.surfaceAlt.copy(alpha = 0.7f) else palette.surface,
        borderColor = if (item.completed) palette.success.copy(alpha = 0.35f) else palette.warning.copy(alpha = 0.35f)
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(14.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                Checkbox(checked = item.completed, onCheckedChange = { onToggleDone() })
                Column(modifier = Modifier.weight(1f)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Icon(Icons.Rounded.Schedule, contentDescription = null, tint = palette.warning, modifier = Modifier.size(14.dp))
                        Text(
                            text = "${item.scheduledDayLabel} · ${item.scheduledTimeSlot} · ${item.durationMinutes}m",
                            style = MaterialTheme.typography.labelSmall,
                            color = palette.warning
                        )
                    }
                    Text(
                        text = item.title,
                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                        color = palette.onSurface
                    )
                    Text(
                        text = "Scope: ${item.subject}",
                        style = MaterialTheme.typography.labelSmall,
                        color = palette.primary
                    )
                }
                item.mockScoreOutOf300?.let { score ->
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = palette.success.copy(alpha = 0.16f)
                    ) {
                        Text(
                            text = "$score/300",
                            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                            color = palette.success,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                        )
                    }
                }
                IconButton(onClick = onDelete) {
                    Icon(Icons.Rounded.Delete, contentDescription = "Delete mock schedule", tint = palette.muted)
                }
            }
            Text(
                text = "Post-mock review: ${item.topicsSummary}",
                style = MaterialTheme.typography.bodySmall,
                color = palette.muted
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                OutlinedButton(
                    onClick = onLogScore,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .weight(1f)
                        .defaultMinSize(minHeight = 48.dp)
                ) {
                    Icon(Icons.Rounded.Assessment, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(if (item.mockScoreOutOf300 != null) "Edit Score" else "Log Score")
                }
                if (!item.completed) {
                    OutlinedButton(
                        onClick = onStartTimer,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.defaultMinSize(minHeight = 48.dp)
                    ) {
                        Icon(Icons.Rounded.PlayArrow, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Start")
                    }
                }
                OutlinedButton(
                    onClick = onAddToTodo,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.defaultMinSize(minHeight = 48.dp)
                ) {
                    Text("+ To-Do")
                }
            }
        }
    }
}

@Composable
private fun JeeMetricPill(label: String, value: String, modifier: Modifier = Modifier) {
    val palette = StillwaterTokens.palette
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = palette.surface,
        border = BorderStroke(1.dp, palette.hairline),
        modifier = modifier
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier.padding(horizontal = 6.dp, vertical = 8.dp)
        ) {
            Text(
                text = value,
                style = MaterialTheme.typography.titleSmall.copy(
                    fontWeight = FontWeight.Bold,
                    fontFeatureSettings = "tnum"
                ),
                color = palette.onSurface
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = palette.muted,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}
