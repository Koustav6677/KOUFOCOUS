package com.example.domain

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.util.concurrent.TimeUnit
import kotlin.math.roundToInt
import kotlin.math.sqrt

data class GoogleCitation(
    val title: String,
    val url: String
)

data class CoachReply(
    val text: String,
    val citations: List<GoogleCitation> = emptyList(),
    val searchQueries: List<String> = emptyList(),
    val modelUsed: String = ""
)

data class SuggestedStudyTask(
    val title: String,
    val subject: String,
    val estimatedMinutes: Int
)

data class DeepResearchResult(
    val missedByUser: List<String>,
    val improvedPlanMarkdown: String,
    val suggestedTasks: List<SuggestedStudyTask>,
    val citations: List<GoogleCitation>,
    val searchQueries: List<String>,
    val modelUsed: String
)

data class SemanticMatchResult(
    val item: SearchableStudyItem,
    val similarityPercent: Int
)

data class GeneratedJeeModule(
    val title: String,
    val subject: String,
    val topicsSummary: String,
    val dayLabel: String,
    val timeSlot: String,
    val durationMinutes: Int,
    val priority: String
)

data class GeneratedMockSchedule(
    val title: String,
    val scopeSubject: String,
    val analysisFocus: String,
    val dayLabel: String,
    val timeSlot: String,
    val durationMinutes: Int
)

data class JeePlannerGenerationResult(
    val coachNote: String,
    val revisionModules: List<GeneratedJeeModule>,
    val mockTests: List<GeneratedMockSchedule>,
    val citations: List<GoogleCitation>,
    val modelUsed: String
)

/**
 * Optional Gemini network client for Wren Coach, JEE Google Search Deep Research,
 * and Smart Semantic Search & Match.
 * - ONLY makes network calls when the user explicitly enters their own Gemini API key in Settings.
 * - Never sends background telemetry or alters Stillwater protection settings.
 */
class WrenCoachClient {
    private val json = Json { ignoreUnknownKeys = true }
    private val client = OkHttpClient.Builder()
        .connectTimeout(20, TimeUnit.SECONDS)
        .readTimeout(60, TimeUnit.SECONDS)
        .writeTimeout(20, TimeUnit.SECONDS)
        .build()

    private data class ModelAttempt(
        val model: String,
        val thinkingLevel: String? // "LOW", "MINIMAL", or null
    )

    private val modelChain = listOf(
        ModelAttempt("gemini-4-hydrogen", "LOW"),
        ModelAttempt("gemini-3.5-flash-lite", "MINIMAL"),
        ModelAttempt("gemini-2.5-flash", null)
    )

    suspend fun askWren(
        apiKey: String,
        userPrompt: String,
        contextSummary: String,
        useGoogleSearch: Boolean = true
    ): Result<CoachReply> = withContext(Dispatchers.IO) {
        if (apiKey.isBlank()) {
            return@withContext Result.failure(IllegalStateException("Add a Gemini API key in Settings to use Wren Coach."))
        }
        runCatching {
            val sysText = """
                You are Wren, a calm, practical study & digital-wellbeing coach inside KouFocus.
                Keep replies concise, encouraging, grounded, and never shaming.
                You cannot modify app settings; suggest concrete actions the student can run in KouFocus (Study Mode, Koustav Strict Mode, To-do, Classes).
                Student context: $contextSummary
            """.trimIndent()

            executeGenerateWithFailover(
                apiKey = apiKey.trim(),
                systemPrompt = sysText,
                userPrompt = userPrompt,
                useGoogleSearch = useGoogleSearch,
                maxOutputTokens = 2048
            )
        }
    }

    suspend fun runJeeDeepResearchAndPlan(
        apiKey: String,
        snapshot: JeeLocalSnapshot,
        focusQuestion: String,
        onStageChange: (String) -> Unit
    ): Result<DeepResearchResult> = withContext(Dispatchers.IO) {
        if (apiKey.isBlank()) {
            return@withContext Result.failure(IllegalStateException("Add your Gemini API key in Settings to run Google Search Deep Research."))
        }
        runCatching {
            onStageChange("Searching Google for latest JEE Main (${snapshot.targetDateLabel}) weightage & strategy…")

            val sysPrompt = """
                You are an expert JEE Main mentor and study-plan diagnostician inside the KouFocus app.
                Use Google Search grounding to verify current JEE Main exam pattern, high-weightage Physics/Chemistry/Mathematics chapters, and proven final-30-day revision/mock strategies for January 20.
                Critically audit the student's ACTUAL logged app data (classes, study hours, tasks, distractions) to point out WHAT THEY MISSED / HAVEN'T TOLD OR SCHEDULED YET.
                
                Format your response strictly using these three section tags so the app can display clickable tasks:
                
                [MISSED_GAPS]
                - Bullet points listing concrete things missing from their routine/tasks/subjects (e.g., missing full CBT mocks, zero Maths/Chem study hours logged, unscheduled board/English slots, NCERT gaps, distraction peaks).
                
                [IMPROVED_PLAN]
                Write a clear, realistic daily & weekly study plan built AROUND their offline/online classes (${snapshot.daysRemaining} days until ${snapshot.targetDateLabel}), including morning/evening PCM split, mock frequency, PYQ blocks, and when to turn on Study Mode or Koustav Strict Mode.
                
                [ACTION_TASKS]
                List 4 to 6 concrete tasks, one per line, formatted EXACTLY as:
                TASK: <Task Title> | <Subject: Physics / Chemistry / Mathematics / JEE Mock & PYQ> | <Minutes as integer 25..120>
            """.trimIndent()

            val effectiveQuestion = focusQuestion.trim().ifBlank {
                "What did I miss telling or doing for JEE Main on January 20, and how should I upgrade my study plan around my classes?"
            }

            val userPrompt = """
                STUDENT DATA FROM KOUFOCUS:
                ${snapshot.promptSummary}
                
                STUDENT QUESTION / GOAL:
                $effectiveQuestion
                
                Run web research via Google Search on high-ROI JEE Main Session 1 (January) topics, recent NTA trends, and time-management around coaching/school classes, then give the exact [MISSED_GAPS], [IMPROVED_PLAN], and [ACTION_TASKS].
            """.trimIndent()

            onStageChange("Synthesizing JEE gaps & personalized daily schedule…")
            val reply = executeGenerateWithFailover(
                apiKey = apiKey.trim(),
                systemPrompt = sysPrompt,
                userPrompt = userPrompt,
                useGoogleSearch = true,
                maxOutputTokens = 4096
            )

            onStageChange("Formatting citations & actionable To-Do tasks…")
            parseDeepResearchReply(reply)
        }
    }

    suspend fun generateJeeRevisionAndMocks(
        apiKey: String,
        snapshot: JeeLocalSnapshot,
        completedModulesSummary: String,
        mockScoresSummary: String,
        strategyMode: String,
        customFocus: String,
        onStageChange: (String) -> Unit
    ): Result<JeePlannerGenerationResult> = withContext(Dispatchers.IO) {
        if (apiKey.isBlank()) {
            return@withContext Result.failure(
                IllegalStateException("Add your Gemini API key in Settings to generate daily revision modules and mock test schedules.")
            )
        }
        runCatching {
            onStageChange("Analyzing your PCM hours, completed modules & class routine…")

            val sysPrompt = """
                You are an elite JEE 2025 academic strategist building a personalized Daily Revision Modules & Mock Test Schedule.
                Use Google Search grounding for current JEE Main Session 1 (January 20) high-weightage chapters, NTA exam shifts (9 AM–12 PM / 3 PM–6 PM), and mock cadence.
                Adapt strictly to the student's REAL logged progress, weak subjects, and open slots between their Offline & Online classes. Never repeat topics they already marked completed.

                Output EXACTLY these three tagged blocks:

                [COACH_NOTE]
                1–2 concise, specific sentences explaining why these revision modules and mock intervals match their current PCM hours & class schedule.

                [REVISION_MODULES]
                Output 5 tailored daily revision modules, one per line, EXACT format:
                MODULE: <Title> | <Physics / Chemistry / Mathematics> | <Specific high-yield subtopics + active-recall method> | <Day label e.g. Today / Tomorrow / Sat> | <Time window around classes e.g. 6:30 PM - 7:30 PM> | <Minutes 40..90> | <HIGH or MEDIUM>

                [MOCK_SCHEDULE]
                Output 4 scheduled CBT mock tests + post-mock reviews leading up to Jan 20, one per line, EXACT format:
                MOCK: <Mock Title e.g. Full Syllabus CBT Mock #1> | <Scope e.g. Full PCM Syllabus / Electromagnetism + Calculus Part Test> | <Post-mock review focus e.g. Negative marking audit + formula sheet> | <Date/Day label e.g. Sun, Dec 20> | <NTA Shift e.g. 9:00 AM - 12:00 PM> | <Minutes e.g. 180>
            """.trimIndent()

            val userPrompt = """
                STUDENT PROGRESS SNAPSHOT:
                ${snapshot.promptSummary}
                ALREADY COMPLETED REVISION MODULES:
                ${completedModulesSummary.ifBlank { "None logged yet" }}
                PAST MOCK TEST SCORES:
                ${mockScoresSummary.ifBlank { "No mock scores recorded yet" }}
                SELECTED STRATEGY: $strategyMode
                CUSTOM REQUEST: ${customFocus.trim().ifBlank { "Prioritize highest-ROI chapters and balance weak subjects before Jan 20." }}
            """.trimIndent()

            onStageChange("Generating daily revision modules & CBT mock schedule…")
            val reply = executeGenerateWithFailover(
                apiKey = apiKey.trim(),
                systemPrompt = sysPrompt,
                userPrompt = userPrompt,
                useGoogleSearch = true,
                maxOutputTokens = 4096
            )

            onStageChange("Saving schedule to your KouFocus planner…")
            parsePlannerGenerationReply(reply)
        }
    }

    suspend fun smartSemanticMatch(
        apiKey: String,
        query: String,
        candidates: List<SearchableStudyItem>,
        topK: Int = 8
    ): Result<List<SemanticMatchResult>> = withContext(Dispatchers.IO) {
        if (apiKey.isBlank()) {
            return@withContext Result.failure(IllegalStateException("Add your Gemini API key in Settings to run Smart Semantic Search."))
        }
        val cleanQuery = query.trim()
        if (cleanQuery.isEmpty() || candidates.isEmpty()) {
            return@withContext Result.success(emptyList())
        }
        runCatching {
            val allTexts = listOf(cleanQuery) + candidates.map { it.embeddingText }
            val vectors = embedBatchWithFailover(apiKey.trim(), allTexts)
            val queryVec = vectors.firstOrNull() ?: throw IllegalStateException("Empty embedding returned for query")

            candidates.mapIndexedNotNull { idx, item ->
                val vec = vectors.getOrNull(idx + 1) ?: return@mapIndexedNotNull null
                val sim = cosineSimilarity(queryVec, vec).coerceIn(0.0, 1.0)
                SemanticMatchResult(
                    item = item,
                    similarityPercent = (sim * 100.0).roundToInt().coerceIn(0, 100)
                )
            }
                .sortedByDescending { it.similarityPercent }
                .take(topK)
        }
    }

    private fun executeGenerateWithFailover(
        apiKey: String,
        systemPrompt: String,
        userPrompt: String,
        useGoogleSearch: Boolean,
        maxOutputTokens: Int
    ): CoachReply {
        var lastError: Throwable? = null

        for (attempt in modelChain) {
            val payload = buildJsonObject {
                put("system_instruction", buildJsonObject {
                    put("parts", buildJsonArray {
                        add(buildJsonObject { put("text", JsonPrimitive(systemPrompt)) })
                    })
                })
                put("contents", buildJsonArray {
                    add(buildJsonObject {
                        put("role", JsonPrimitive("user"))
                        put("parts", buildJsonArray {
                            add(buildJsonObject { put("text", JsonPrimitive(userPrompt)) })
                        })
                    })
                })
                if (useGoogleSearch) {
                    put("tools", buildJsonArray {
                        add(buildJsonObject {
                            put("google_search", buildJsonObject { })
                        })
                    })
                }
                put("generationConfig", buildJsonObject {
                    put("maxOutputTokens", JsonPrimitive(maxOutputTokens))
                    if (attempt.thinkingLevel != null) {
                        put("thinkingConfig", buildJsonObject {
                            put("thinkingLevel", JsonPrimitive(attempt.thinkingLevel))
                        })
                    }
                })
            }

            val url = "https://generativelanguage.googleapis.com/v1beta/models/${attempt.model}:generateContent?key=$apiKey"
            val body = payload.toString().toRequestBody("application/json; charset=utf-8".toMediaType())
            val req = Request.Builder().url(url).post(body).build()

            try {
                client.newCall(req).execute().use { resp ->
                    val raw = resp.body?.string().orEmpty()
                    if (!resp.isSuccessful) {
                        // Retry next model in failover chain for model/config incompatibilities or transient 5xx
                        if (resp.code in listOf(400, 404, 429, 500, 503)) {
                            lastError = IllegalStateException("Model ${attempt.model} HTTP ${resp.code}: ${extractErrorMessage(raw)}")
                            return@use
                        }
                        throw IllegalStateException("Gemini HTTP ${resp.code}: ${extractErrorMessage(raw)}")
                    }
                    return parseGenerateResponse(raw, attempt.model)
                }
            } catch (e: Exception) {
                if (lastError == null || e !is IllegalStateException) {
                    lastError = e
                }
                // Non-retryable auth errors should surface immediately
                if (e.message?.contains("HTTP 401") == true || e.message?.contains("HTTP 403") == true) {
                    throw e
                }
            }
        }
        throw lastError ?: IllegalStateException("Could not reach Gemini. Check your API key or internet connection.")
    }

    private fun embedBatchWithFailover(
        apiKey: String,
        texts: List<String>
    ): List<FloatArray> {
        val embeddingModels = listOf("gemini-embedding-001", "text-embedding-004")
        var lastError: Throwable? = null

        for (model in embeddingModels) {
            val payload = buildJsonObject {
                put("requests", buildJsonArray {
                    texts.forEach { t ->
                        add(buildJsonObject {
                            put("model", JsonPrimitive("models/$model"))
                            put("content", buildJsonObject {
                                put("parts", buildJsonArray {
                                    add(buildJsonObject { put("text", JsonPrimitive(t)) })
                                })
                            })
                        })
                    }
                })
            }

            val url = "https://generativelanguage.googleapis.com/v1beta/models/$model:batchEmbedContents?key=$apiKey"
            val body = payload.toString().toRequestBody("application/json; charset=utf-8".toMediaType())
            val req = Request.Builder().url(url).post(body).build()

            try {
                client.newCall(req).execute().use { resp ->
                    val raw = resp.body?.string().orEmpty()
                    if (!resp.isSuccessful) {
                        lastError = IllegalStateException("Embedding $model HTTP ${resp.code}: ${extractErrorMessage(raw)}")
                        return@use
                    }
                    val root = json.parseToJsonElement(raw).jsonObject
                    val embeddings = root["embeddings"]?.jsonArray
                        ?: throw IllegalStateException("No embeddings in response")
                    return embeddings.map { elem ->
                        val values = elem.jsonObject["values"]?.jsonArray ?: JsonArray(emptyList())
                        FloatArray(values.size) { i -> values[i].jsonPrimitive.doubleOrNull?.toFloat() ?: 0f }
                    }
                }
            } catch (e: Exception) {
                lastError = e
            }
        }
        throw lastError ?: IllegalStateException("Embedding call failed. Check your API key.")
    }

    private fun parseGenerateResponse(raw: String, modelUsed: String): CoachReply {
        val root = json.parseToJsonElement(raw).jsonObject
        val firstCandidate = root["candidates"]?.jsonArray?.firstOrNull()?.jsonObject
            ?: return CoachReply("No response returned. Try again.", modelUsed = modelUsed)

        val parts = firstCandidate["content"]?.jsonObject?.get("parts")?.jsonArray
        val text = parts
            ?.mapNotNull { part ->
                val obj = part.jsonObject
                // Skip internal thought summaries if present and take answer text
                val isThought = obj["thought"]?.jsonPrimitive?.contentOrNull == "true"
                if (isThought) null else obj["text"]?.jsonPrimitive?.contentOrNull
            }
            ?.joinToString("\n")
            ?.trim()
            .orEmpty()

        val grounding = firstCandidate["groundingMetadata"]?.jsonObject
        val queries = grounding?.get("webSearchQueries")?.jsonArray
            ?.mapNotNull { it.jsonPrimitive.contentOrNull }
            ?.distinct()
            ?: emptyList()

        val citations = grounding?.get("groundingChunks")?.jsonArray
            ?.mapNotNull { chunk ->
                val web = chunk.jsonObject["web"]?.jsonObject ?: return@mapNotNull null
                val uri = web["uri"]?.jsonPrimitive?.contentOrNull?.takeIf { it.isNotBlank() } ?: return@mapNotNull null
                val title = web["title"]?.jsonPrimitive?.contentOrNull?.takeIf { it.isNotBlank() } ?: uri
                GoogleCitation(title = title, url = uri)
            }
            ?.distinctBy { it.url }
            ?: emptyList()

        return CoachReply(
            text = text.ifBlank { "Received an empty response. Try asking again." },
            citations = citations,
            searchQueries = queries,
            modelUsed = modelUsed
        )
    }

    private fun parseDeepResearchReply(reply: CoachReply): DeepResearchResult {
        val text = reply.text
        val missedSection = extractSection(text, "[MISSED_GAPS]", "[IMPROVED_PLAN]")
        val planSection = extractSection(text, "[IMPROVED_PLAN]", "[ACTION_TASKS]")
        val tasksSection = extractSection(text, "[ACTION_TASKS]", null)

        val missedList = missedSection
            .lines()
            .map { it.trim().removePrefix("-").removePrefix("•").removePrefix("*").trim() }
            .filter { it.isNotBlank() }

        val parsedTasks = tasksSection
            .lines()
            .mapNotNull { line ->
                val clean = line.trim().removePrefix("-").removePrefix("•").trim()
                if (!clean.contains("TASK:", ignoreCase = true) && !clean.contains("|")) return@mapNotNull null
                val afterPrefix = clean.substringAfter("TASK:", clean).trim()
                val cols = afterPrefix.split("|").map { it.trim() }
                if (cols.isEmpty() || cols[0].isBlank()) return@mapNotNull null
                val title = cols[0]
                val subject = cols.getOrNull(1)?.takeIf { it.isNotBlank() } ?: "JEE Mock & PYQ"
                val mins = cols.getOrNull(2)?.filter { it.isDigit() }?.toIntOrNull()?.coerceIn(15, 180) ?: 45
                SuggestedStudyTask(title = title, subject = subject, estimatedMinutes = mins)
            }

        val fallbackPlan = if (planSection.isNotBlank()) planSection else text
        return DeepResearchResult(
            missedByUser = missedList,
            improvedPlanMarkdown = fallbackPlan.trim(),
            suggestedTasks = parsedTasks,
            citations = reply.citations,
            searchQueries = reply.searchQueries,
            modelUsed = reply.modelUsed
        )
    }

    private fun parsePlannerGenerationReply(reply: CoachReply): JeePlannerGenerationResult {
        val text = reply.text
        val coachNote = extractSection(text, "[COACH_NOTE]", "[REVISION_MODULES]")
            .ifBlank { "Generated your personalized daily revision modules and CBT mock schedule based on your PCM progress." }
        val modulesRaw = extractSection(text, "[REVISION_MODULES]", "[MOCK_SCHEDULE]")
        val mocksRaw = extractSection(text, "[MOCK_SCHEDULE]", null)

        val modules = modulesRaw.lines().mapNotNull { line ->
            val clean = line.trim().removePrefix("-").removePrefix("•").trim()
            if (!clean.contains("MODULE:", ignoreCase = true) && clean.count { it == '|' } < 3) return@mapNotNull null
            val body = clean.substringAfter("MODULE:", clean).trim()
            val cols = body.split("|").map { it.trim() }
            if (cols.isEmpty() || cols[0].isBlank()) return@mapNotNull null
            GeneratedJeeModule(
                title = cols[0],
                subject = cols.getOrNull(1)?.takeIf { it.isNotBlank() } ?: "Physics",
                topicsSummary = cols.getOrNull(2)?.takeIf { it.isNotBlank() } ?: "High-weightage PYQ drill & formula recall",
                dayLabel = cols.getOrNull(3)?.takeIf { it.isNotBlank() } ?: "Today",
                timeSlot = cols.getOrNull(4)?.takeIf { it.isNotBlank() } ?: "Evening slot",
                durationMinutes = cols.getOrNull(5)?.filter { it.isDigit() }?.toIntOrNull()?.coerceIn(25, 180) ?: 60,
                priority = if (cols.getOrNull(6)?.contains("MED", ignoreCase = true) == true) "MEDIUM" else "HIGH"
            )
        }

        val mocks = mocksRaw.lines().mapNotNull { line ->
            val clean = line.trim().removePrefix("-").removePrefix("•").trim()
            if (!clean.contains("MOCK:", ignoreCase = true) && clean.count { it == '|' } < 3) return@mapNotNull null
            val body = clean.substringAfter("MOCK:", clean).trim()
            val cols = body.split("|").map { it.trim() }
            if (cols.isEmpty() || cols[0].isBlank()) return@mapNotNull null
            GeneratedMockSchedule(
                title = cols[0],
                scopeSubject = cols.getOrNull(1)?.takeIf { it.isNotBlank() } ?: "Full PCM Syllabus",
                analysisFocus = cols.getOrNull(2)?.takeIf { it.isNotBlank() } ?: "45m error-log & negative-marking audit",
                dayLabel = cols.getOrNull(3)?.takeIf { it.isNotBlank() } ?: "Upcoming Sunday",
                timeSlot = cols.getOrNull(4)?.takeIf { it.isNotBlank() } ?: "9:00 AM – 12:00 PM",
                durationMinutes = cols.getOrNull(5)?.filter { it.isDigit() }?.toIntOrNull()?.coerceIn(60, 240) ?: 180
            )
        }

        return JeePlannerGenerationResult(
            coachNote = coachNote.trim(),
            revisionModules = modules,
            mockTests = mocks,
            citations = reply.citations,
            modelUsed = reply.modelUsed
        )
    }

    private fun extractSection(text: String, startTag: String, endTag: String?): String {
        val startIdx = text.indexOf(startTag, ignoreCase = true)
        if (startIdx == -1) return ""
        val afterStart = text.substring(startIdx + startTag.length)
        return if (endTag != null) {
            val endIdx = afterStart.indexOf(endTag, ignoreCase = true)
            if (endIdx == -1) afterStart.trim() else afterStart.substring(0, endIdx).trim()
        } else {
            afterStart.trim()
        }
    }

    private fun extractErrorMessage(raw: String): String {
        return try {
            val obj = json.parseToJsonElement(raw).jsonObject
            obj["error"]?.jsonObject?.get("message")?.jsonPrimitive?.contentOrNull
                ?: raw.take(160)
        } catch (_: Exception) {
            raw.take(160).ifBlank { "Unknown error" }
        }
    }

    private fun cosineSimilarity(a: FloatArray, b: FloatArray): Double {
        val n = minOf(a.size, b.size)
        if (n == 0) return 0.0
        var dot = 0.0
        var normA = 0.0
        var normB = 0.0
        for (i in 0 until n) {
            val va = a[i].toDouble()
            val vb = b[i].toDouble()
            dot += va * vb
            normA += va * va
            normB += vb * vb
        }
        val denom = sqrt(normA) * sqrt(normB)
        return if (denom <= 1e-12) 0.0 else (dot / denom)
    }
}
