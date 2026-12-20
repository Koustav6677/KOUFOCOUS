package com.example.domain

import com.example.data.db.ClassSession
import com.example.data.db.StudySession
import com.example.data.db.StudySubject
import com.example.data.db.TaskItem
import com.example.service.ClassReminderNotifier
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.temporal.ChronoUnit

enum class GapSeverity { HIGH, MEDIUM, GOOD }

data class JeeGapFinding(
    val id: String,
    val title: String,
    val detail: String,
    val severity: GapSeverity,
    val suggestedTaskTitle: String? = null,
    val suggestedMinutes: Int = 45,
    val subjectHint: String = "Deep Work"
)

data class JeeLocalSnapshot(
    val daysRemaining: Int,
    val targetDateLabel: String,
    val physicsMinutes: Int,
    val chemistryMinutes: Int,
    val mathMinutes: Int,
    val mockMinutes: Int,
    val otherMinutes: Int,
    val totalStudyMinutes: Int,
    val scheduledClassCount: Int,
    val unscheduledClassCount: Int,
    val pendingTasksCount: Int,
    val completedTasksCount: Int,
    val todayBlocks: Int,
    val totalBlocks: Int,
    val freeStudyWindowsSummary: String,
    val gaps: List<JeeGapFinding>,
    val promptSummary: String
)

data class SearchableStudyItem(
    val id: String,
    val category: String,
    val title: String,
    val subtitle: String,
    val embeddingText: String,
    val subjectHint: String = "Deep Work",
    val suggestedMinutes: Int = 45
)

object JeeLocalAnalyzer {
    fun analyze(
        today: LocalDate = LocalDate.now(),
        subjects: List<StudySubject>,
        sessions: List<StudySession>,
        tasks: List<TaskItem>,
        classSessions: List<ClassSession>,
        todayBlocks: Int,
        totalBlocks: Int
    ): JeeLocalSnapshot {
        val candidateJan20 = LocalDate.of(today.year, 1, 20)
        val targetDate = if (!today.isAfter(candidateJan20)) {
            candidateJan20
        } else {
            LocalDate.of(today.year + 1, 1, 20)
        }
        val daysRemaining = ChronoUnit.DAYS.between(today, targetDate).toInt().coerceAtLeast(0)
        val targetDateLabel = "${targetDate.month.name.lowercase().replaceFirstChar { it.uppercase() }} ${targetDate.dayOfMonth}, ${targetDate.year}"

        fun minutesMatching(predicate: (String) -> Boolean): Int {
            val fromSubjects = subjects.filter { predicate(it.name) }.sumOf { it.totalMinutes }
            val fromSessions = sessions.filter { predicate(it.subjectName) }.sumOf { it.completedMinutes }
            return maxOf(fromSubjects, fromSessions)
        }

        val physicsMin = minutesMatching { it.contains("phys", ignoreCase = true) }
        val chemMin = minutesMatching { it.contains("chem", ignoreCase = true) }
        val mathMin = minutesMatching { it.contains("math", ignoreCase = true) }
        val mockMin = minutesMatching {
            it.contains("mock", ignoreCase = true) ||
                it.contains("pyq", ignoreCase = true) ||
                it.contains("test", ignoreCase = true)
        }
        val totalMin = maxOf(
            subjects.sumOf { it.totalMinutes },
            sessions.sumOf { it.completedMinutes }
        )
        val otherMin = (totalMin - physicsMin - chemMin - mathMin - mockMin).coerceAtLeast(0)

        val pendingTasks = tasks.filter { !it.completed }
        val completedTasks = tasks.filter { it.completed }
        val allTaskTitles = tasks.joinToString(" | ") { it.title }

        val scheduledClasses = classSessions.filter { it.enabled && it.startMinuteOfDay >= 0 }
        val unscheduledClasses = classSessions.filter { it.enabled && it.startMinuteOfDay < 0 }

        val dayLoads = (1..7).map { dow ->
            val dowClasses = scheduledClasses.filter { it.dayOfWeek == dow }.sortedBy { it.startMinuteOfDay }
            val dayName = DayOfWeek.of(dow).name.take(3).lowercase().replaceFirstChar { it.uppercase() }
            if (dowClasses.isEmpty()) {
                "$dayName: Open full day for JEE mocks & deep revision"
            } else {
                val busy = dowClasses.joinToString(", ") {
                    "${it.subject} @ ${ClassReminderNotifier.formatMinuteOfDay(it.startMinuteOfDay)}"
                }
                "$dayName (${dowClasses.size} classes): $busy"
            }
        }
        val freeWindowsSummary = dayLoads.joinToString("; ")

        val gaps = mutableListOf<JeeGapFinding>()

        if (physicsMin < 60 || chemMin < 60 || mathMin < 60) {
            val zeroSubjects = buildList {
                if (physicsMin < 60) add("Physics (${physicsMin}m)")
                if (chemMin < 60) add("Chemistry (${chemMin}m)")
                if (mathMin < 60) add("Mathematics (${mathMin}m)")
            }
            gaps += JeeGapFinding(
                id = "gap_pcm_balance",
                title = "Missing Study Mode hours in ${zeroSubjects.joinToString(", ")}",
                detail = "With $daysRemaining days to Jan 20, JEE Main needs balanced daily PCM blocks logged so weak subjects don't slip.",
                severity = GapSeverity.HIGH,
                suggestedTaskTitle = "JEE Sprint: 60m Physics + Chemistry + Maths PYQ cycle",
                suggestedMinutes = 60,
                subjectHint = if (physicsMin <= chemMin && physicsMin <= mathMin) "Physics" else if (chemMin <= mathMin) "Chemistry" else "Mathematics"
            )
        }

        val hasMockTask = allTaskTitles.contains("mock", ignoreCase = true) ||
            allTaskTitles.contains("cbt", ignoreCase = true) ||
            mockMin > 0
        if (!hasMockTask) {
            gaps += JeeGapFinding(
                id = "gap_mock_test",
                title = "No 3-hour Full-Syllabus JEE CBT Mock scheduled",
                detail = "You haven't logged or queued a timed 3h full paper + error-log post-mortem. Mock stamina and negative-marking control decide Jan 20 rank.",
                severity = GapSeverity.HIGH,
                suggestedTaskTitle = "JEE Full Syllabus 3h Mock Test + 45m Mistake Analysis",
                suggestedMinutes = 90,
                subjectHint = "JEE Mock & PYQ"
            )
        }

        val hasPyqTask = allTaskTitles.contains("pyq", ignoreCase = true) ||
            allTaskTitles.contains("previous", ignoreCase = true) ||
            allTaskTitles.contains("2024", ignoreCase = true) ||
            allTaskTitles.contains("2025", ignoreCase = true)
        if (!hasPyqTask) {
            gaps += JeeGapFinding(
                id = "gap_pyq_drills",
                title = "Recent NTA JEE PYQs (2022–2025) not in To-Do",
                detail = "Solving timed chapter-wise PYQs reveals exact NTA trap patterns faster than rereading theory.",
                severity = GapSeverity.HIGH,
                suggestedTaskTitle = "Solve 30 NTA JEE PYQs (Physics + Maths high-weightage)",
                suggestedMinutes = 60,
                subjectHint = "JEE Mock & PYQ"
            )
        }

        val hasNcertChem = allTaskTitles.contains("ncert", ignoreCase = true) ||
            allTaskTitles.contains("inorganic", ignoreCase = true) ||
            allTaskTitles.contains("organic", ignoreCase = true)
        if (!hasNcertChem) {
            gaps += JeeGapFinding(
                id = "gap_ncert_chem",
                title = "No NCERT Inorganic / Organic Chemistry drill logged",
                detail = "JEE Main Chemistry tests direct NCERT lines (Coordination, Biomolecules, p/d-Block, Named Reactions) for high accuracy in <35 minutes.",
                severity = GapSeverity.MEDIUM,
                suggestedTaskTitle = "NCERT Chemistry Rapid Recall (Coordination + GOC + Biomolecules)",
                suggestedMinutes = 45,
                subjectHint = "Chemistry"
            )
        }

        if (unscheduledClasses.isNotEmpty()) {
            gaps += JeeGapFinding(
                id = "gap_unscheduled_class",
                title = "${unscheduledClasses.size} classes have no fixed clock slot",
                detail = "Recorded / unscheduled classes (e.g. ${unscheduledClasses.first().subject}) need a fixed off-peak slot so they don't steal morning PCM peak hours.",
                severity = GapSeverity.MEDIUM,
                suggestedTaskTitle = "Fix 30m evening slot for recorded English / board prep",
                suggestedMinutes = 30,
                subjectHint = "Deep Work"
            )
        }

        if (totalBlocks >= 5 || todayBlocks >= 2) {
            gaps += JeeGapFinding(
                id = "gap_distractions",
                title = "$totalBlocks short-video distractions caught by Feed Guard",
                detail = "Short-video urges spike between classes. Pair afternoon study blocks with Koustav Strict Mode or Study Mode to guard working memory.",
                severity = GapSeverity.MEDIUM,
                suggestedTaskTitle = "Lock phone in Study Mode for 90m evening problem set",
                suggestedMinutes = 90,
                subjectHint = "Physics"
            )
        }

        if (pendingTasks.isEmpty() && completedTasks.isNotEmpty()) {
            gaps += JeeGapFinding(
                id = "gap_good_todo",
                title = "All ${completedTasks.size} queued tasks finished!",
                detail = "Queue tomorrow's high-weightage mock & formula revision now so morning friction stays zero.",
                severity = GapSeverity.GOOD
            )
        }

        val promptSummary = buildString {
            appendLine("Exam Target: JEE Main on $targetDateLabel ($daysRemaining days remaining from $today).")
            appendLine("Logged Study Mode minutes: Total=${totalMin}m | Physics=${physicsMin}m | Chemistry=${chemMin}m | Math=${mathMin}m | Mock/PYQ=${mockMin}m | Other=${otherMin}m.")
            appendLine("Available Study Subjects in app: ${subjects.joinToString { "${it.name}(${it.totalMinutes}m)" }}.")
            appendLine("To-Do status: ${completedTasks.size} completed, ${pendingTasks.size} pending.")
            if (pendingTasks.isNotEmpty()) {
                appendLine("Pending tasks: ${pendingTasks.take(8).joinToString("; ") { "${it.title} (${it.estimatedMinutes}m)" }}.")
            }
            if (completedTasks.isNotEmpty()) {
                appendLine("Completed tasks: ${completedTasks.take(6).joinToString("; ") { it.title }}.")
            }
            appendLine("Weekly Class Routine (${scheduledClasses.size} timed + ${unscheduledClasses.size} unscheduled/recorded): $freeWindowsSummary.")
            appendLine("Distraction telemetry: $todayBlocks blocks today, $totalBlocks total short-video/app blocks.")
            appendLine("Unstated/missing items spotted locally: ${gaps.joinToString(" | ") { it.title }}.")
        }

        return JeeLocalSnapshot(
            daysRemaining = daysRemaining,
            targetDateLabel = targetDateLabel,
            physicsMinutes = physicsMin,
            chemistryMinutes = chemMin,
            mathMinutes = mathMin,
            mockMinutes = mockMin,
            otherMinutes = otherMin,
            totalStudyMinutes = totalMin,
            scheduledClassCount = scheduledClasses.size,
            unscheduledClassCount = unscheduledClasses.size,
            pendingTasksCount = pendingTasks.size,
            completedTasksCount = completedTasks.size,
            todayBlocks = todayBlocks,
            totalBlocks = totalBlocks,
            freeStudyWindowsSummary = freeWindowsSummary,
            gaps = gaps,
            promptSummary = promptSummary
        )
    }
}

object JeeSyllabusCorpus {
    fun buildCorpus(
        tasks: List<TaskItem>,
        classSessions: List<ClassSession>,
        subjects: List<StudySubject>,
        sessions: List<StudySession>
    ): List<SearchableStudyItem> {
        val personal = buildList {
            tasks.forEach { t ->
                add(
                    SearchableStudyItem(
                        id = "task_${t.id}",
                        category = if (t.completed) "Completed Task" else "Pending To-Do",
                        title = t.title,
                        subtitle = "${t.estimatedMinutes}m • Date ${t.dateKey}",
                        embeddingText = "Student to-do task: ${t.title}. Status: ${if (t.completed) "completed" else "pending"}. Duration ${t.estimatedMinutes} minutes.",
                        suggestedMinutes = t.estimatedMinutes
                    )
                )
            }
            classSessions.forEach { c ->
                val day = DayOfWeek.of(c.dayOfWeek.coerceIn(1, 7)).name.lowercase().replaceFirstChar { it.uppercase() }
                val time = if (c.startMinuteOfDay >= 0) ClassReminderNotifier.formatMinuteOfDay(c.startMinuteOfDay) else "Recorded / unscheduled"
                add(
                    SearchableStudyItem(
                        id = "class_${c.id}",
                        category = "${c.mode} Class",
                        title = "${c.subject} ($day $time)",
                        subtitle = c.note.ifBlank { "${c.mode.lowercase()} routine" },
                        embeddingText = "Scheduled class routine: ${c.subject} ${c.mode} on $day at $time. ${c.note}",
                        subjectHint = c.subject,
                        suggestedMinutes = 45
                    )
                )
            }
            subjects.forEach { s ->
                add(
                    SearchableStudyItem(
                        id = "subj_${s.id}",
                        category = "Study Subject",
                        title = s.name,
                        subtitle = "${s.totalMinutes} min logged in Study Mode",
                        embeddingText = "Study subject ${s.name} with ${s.totalMinutes} total deep focus minutes logged.",
                        subjectHint = s.name,
                        suggestedMinutes = 45
                    )
                )
            }
            sessions.take(12).forEach { st ->
                add(
                    SearchableStudyItem(
                        id = "session_${st.id}",
                        category = "Study Log",
                        title = "${st.subjectName} — ${st.completedMinutes}m",
                        subtitle = "Logged focus block (${st.dateKey})",
                        embeddingText = "Completed focus session on ${st.subjectName} for ${st.completedMinutes} minutes on ${st.dateKey}.",
                        subjectHint = st.subjectName,
                        suggestedMinutes = st.plannedMinutes
                    )
                )
            }
        }

        val jeeTopics = listOf(
            SearchableStudyItem("jee_phy_1", "JEE Physics High-Yield", "Modern Physics & Dual Nature", "High ROI (8–12 marks): Photoelectric effect, Bohr model, nuclear decay, de Broglie wavelength.", "JEE Main Physics chapter Modern Physics, Photoelectric effect, Atomic structure, Nuclear physics, high weightage easy scoring PYQs", "Physics", 60),
            SearchableStudyItem("jee_phy_2", "JEE Physics High-Yield", "Current Electricity & Circuits", "Kirchhoff laws, Wheatstone bridge, meter bridge, RC charging, potentiometer & instruments.", "JEE Main Physics Current Electricity, Ohm law, circuits, capacitor RC circuit, voltmeter ammeter, high weightage", "Physics", 60),
            SearchableStudyItem("jee_phy_3", "JEE Physics High-Yield", "Electrostatics & Capacitance", "Gauss law, electric dipole, potential energy, dielectric slabs in parallel plate capacitors.", "JEE Main Physics Electrostatics, Gauss law, electric field, potential, capacitor dielectrics", "Physics", 60),
            SearchableStudyItem("jee_phy_4", "JEE Physics High-Yield", "Magnetic Effects & EMI", "Biot-Savart, Ampere law, Lorentz force, Faraday induction, Lenz law, AC RLC resonance.", "JEE Main Physics Magnetism, moving charges, electromagnetic induction, alternating current RLC", "Physics", 60),
            SearchableStudyItem("jee_phy_5", "JEE Physics High-Yield", "Ray & Wave Optics", "Lens maker formula, prism, TIR, Young's double slit interference, diffraction & polarization.", "JEE Main Physics Optics, mirrors, lenses, refraction, YDSE interference, diffraction", "Physics", 45),
            SearchableStudyItem("jee_phy_6", "JEE Physics High-Yield", "Thermodynamics & KTG", "First law, Carnot engine efficiency, Cp/Cv degrees of freedom, isothermal & adiabatic work.", "JEE Main Physics Heat Thermodynamics, Kinetic Theory of Gases, isothermal adiabatic process", "Physics", 45),
            SearchableStudyItem("jee_phy_7", "JEE Physics High-Yield", "Semiconductors & Logic Gates", "Zener diode voltage regulator, p-n junction, AND/OR/NAND/NOR truth tables — fast 4 marks.", "JEE Main Physics Semiconductors, diodes, Zener, logic gates, electronics", "Physics", 40),
            SearchableStudyItem("jee_phy_8", "JEE Physics High-Yield", "Rotational Motion & Gravitation", "Moment of inertia, rolling without slipping, angular momentum conservation, orbital velocity.", "JEE Main Physics Rotation mechanics torque moment of inertia gravitation satellite", "Physics", 60),

            SearchableStudyItem("jee_chem_1", "JEE Chemistry High-Yield", "Coordination Compounds (NCERT)", "Crystal field splitting, hybridization, magnetic moment, isomerism — frequent 2-question chapter.", "JEE Main Inorganic Chemistry Coordination compounds, CFT, IUPAC naming, magnetic moment, ligands", "Chemistry", 45),
            SearchableStudyItem("jee_chem_2", "JEE Chemistry High-Yield", "Chemical Bonding & VSEPR", "Hybridization, MOT bond order, dipole moment, hydrogen bonding, Fajan rules.", "JEE Main Chemistry Chemical Bonding, Molecular Orbital Theory, VSEPR geometry, dipole moment", "Chemistry", 45),
            SearchableStudyItem("jee_chem_3", "JEE Chemistry High-Yield", "GOC, Isomerism & Named Reactions", "Inductive/resonance/hyperconjugation stability, SN1/SN2/E1/E2, Aldol, Cannizzaro, Haloalkanes.", "JEE Main Organic Chemistry General Organic Chemistry, acidity basicity, reaction mechanisms, Aldol Cannizzaro", "Chemistry", 60),
            SearchableStudyItem("jee_chem_4", "JEE Chemistry High-Yield", "Electrochemistry & Kinetics", "Nernst equation, conductance, Kohlrausch law, first-order half-life & Arrhenius equation.", "JEE Main Physical Chemistry Electrochemistry Nernst equation Chemical Kinetics half life rate constant", "Chemistry", 45),
            SearchableStudyItem("jee_chem_5", "JEE Chemistry High-Yield", "Thermodynamics & Equilibrium", "Hess law, Gibbs free energy ΔG, Kp/Kc shift, pH buffer & solubility product Ksp.", "JEE Main Physical Chemistry Thermodynamics enthalpy entropy Ionic Chemical Equilibrium pH buffer Ksp", "Chemistry", 45),
            SearchableStudyItem("jee_chem_6", "JEE Chemistry High-Yield", "d & f-Block, p-Block & Biomolecules", "KMnO4/K2Cr2O7 oxidizing reactions, lanthanide contraction, glucose/amino acid structures from NCERT.", "JEE Main Chemistry d and f block elements, p block trends, Biomolecules carbohydrates proteins NCERT memorization", "Chemistry", 40),

            SearchableStudyItem("jee_math_1", "JEE Math High-Yield", "Matrices & Determinants", "Cramer's rule, system of linear equations consistency, adjoint & inverse properties — guaranteed marks.", "JEE Main Mathematics Matrices Determinants system of equations adjoint inverse", "Mathematics", 50),
            SearchableStudyItem("jee_math_2", "JEE Math High-Yield", "Vectors & 3D Geometry", "Shortest distance between skew lines, plane/line intersections, dot & cross product.", "JEE Main Mathematics Vectors 3D Geometry shortest distance skew lines planes direction cosines", "Mathematics", 60),
            SearchableStudyItem("jee_math_3", "JEE Math High-Yield", "Definite Integration & Area", "King's property, Newton-Leibniz differentiation under integral, area bounded by curves.", "JEE Main Mathematics Calculus Definite Integration King property Area under curves", "Mathematics", 60),
            SearchableStudyItem("jee_math_4", "JEE Math High-Yield", "Differential Equations & AOD", "Linear differential equations integrating factor, maxima/minima, monotonicity, tangent.", "JEE Main Mathematics Differential equations Applications of Derivatives maxima minima increasing decreasing", "Mathematics", 50),
            SearchableStudyItem("jee_math_5", "JEE Math High-Yield", "Sequences, Binomial & Quadratic", "AGP, telescoping series, middle/independent term in binomial, Vieta relations & location of roots.", "JEE Main Mathematics Sequence Series AP GP Binomial Theorem Quadratic equations", "Mathematics", 50),
            SearchableStudyItem("jee_math_6", "JEE Math High-Yield", "Probability, P&C & Statistics", "Bayes theorem, distribution variance/mean, standard deviation, arrangement constraints.", "JEE Main Mathematics Probability Bayes theorem Permutations Combinations Statistics variance mean", "Mathematics", 45),
            SearchableStudyItem("jee_math_7", "JEE Math High-Yield", "Conic Sections & Straight Lines", "Tangent conditions, focal chord properties of parabola, ellipse eccentricity & hyperbola.", "JEE Main Mathematics Coordinate Geometry Straight Lines Circles Parabola Ellipse Hyperbola", "Mathematics", 60),

            SearchableStudyItem("jee_strat_1", "JEE Jan 20 Strategy", "3-Hour Mock Test Simulation (9 AM / 3 PM)", "Practice writing full papers in exact NTA exam shift timings with 15-min Chemistry-first sweep.", "JEE Main exam simulation mock test time management 3 hours accuracy speed negative marking", "JEE Mock & PYQ", 90),
            SearchableStudyItem("jee_strat_2", "JEE Jan 20 Strategy", "Error Notebook & Formula Active Recall", "Review every silly calculation mistake and forgotten formula before sleeping — boosts +25 marks.", "JEE mistake error notebook revision active recall formulas weak chapters improvement", "JEE Mock & PYQ", 30),
            SearchableStudyItem("jee_strat_3", "JEE Jan 20 Strategy", "Balancing School/Board Classes & JEE", "Keep Computer Science / Bengali / English compact in short slots so Physics/Chem/Math get 75%+ deep hours.", "Balance Computer Science Bengali English board classes with JEE Main Physics Chemistry Math routine", "Deep Work", 45)
        )

        return (personal + jeeTopics).take(60)
    }
}
