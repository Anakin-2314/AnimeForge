package com.example.data

import android.util.Log
import com.google.firebase.Firebase
import com.google.firebase.ai.GenerativeModel
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.QuotaExceededException
import com.google.firebase.ai.type.RequestTimeoutException
import com.google.firebase.ai.type.Schema
import com.google.firebase.ai.type.ServerException
import com.google.firebase.ai.type.ThinkingLevel
import com.google.firebase.ai.type.content
import com.google.firebase.ai.type.generationConfig
import com.google.firebase.ai.type.thinkingConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withTimeout
import org.json.JSONArray
import org.json.JSONObject

private const val TAG = "AiDirectorRepository"
private const val PRIMARY_TIMEOUT_MS = 25_000L
private const val FALLBACK_TIMEOUT_MS = 35_000L

private val TRANSIENT_HTTP_REGEX = Regex("\\b(?:429|503|504)\\b")
private val NON_TRANSIENT_HTTP_REGEX = Regex("\\b(?:400|401|403)\\b")
private val TRANSIENT_PHRASES = listOf(
    "unavailable", "overloaded", "high demand", "resource exhausted",
    "resource_exhausted", "quota", "rate limit", "too many requests", "deadline exceeded"
)

data class DirectorResult<T>(
    val data: T,
    val source: String,
    val notice: String? = null
)

class AiDirectorRepository {

    private val actionsSchema = Schema.obj(
        properties = mapOf(
            "actions" to Schema.array(
                items = Schema.obj(
                    properties = mapOf(
                        "type" to Schema.enumeration(
                            values = ALLOWED_DIRECTOR_ACTIONS.toList(),
                            description = "Action verb from allowed AnimeForge studio verbs"
                        ),
                        "character" to Schema.string(description = "Character name if applicable", nullable = true),
                        "value" to Schema.string(description = "Pose, destination, spoken line, cameraMove name, lens mm (e.g. 85mm), or lighting preset", nullable = true),
                        "time" to Schema.double(description = "Optional timeline timestamp in seconds", nullable = true)
                    ),
                    optionalProperties = listOf("character", "value", "time")
                ),
                description = "Ordered list of scene direction actions"
            )
        )
    )

    private val shotListSchema = Schema.obj(
        properties = mapOf(
            "shots" to Schema.array(
                items = Schema.obj(
                    properties = mapOf(
                        "shotNumber" to Schema.integer(),
                        "size" to Schema.string(description = "WIDE, MEDIUM, MED-WIDE, CLOSE-UP, or EXTREME"),
                        "lensMm" to Schema.string(description = "Lens focal length e.g. 24mm, 50mm, 85mm"),
                        "cameraMove" to Schema.string(description = "Move key like pushIn, pullOut, drift, whipPan, dollyZoom, craneUp, handheld, orbit360"),
                        "action" to Schema.string(description = "Concise visual direction for this shot"),
                        "durationSec" to Schema.double(description = "Recommended hold duration in seconds")
                    )
                )
            )
        )
    )

    private val actingSchema = Schema.obj(
        properties = mapOf(
            "options" to Schema.array(
                items = Schema.obj(
                    properties = mapOf(
                        "style" to Schema.string(description = "Acting tone label"),
                        "pose" to Schema.string(description = "Matching pose name"),
                        "emotion" to Schema.string(description = "Expression e.g. happy, angry, sad, surprised, relaxed"),
                        "direction" to Schema.string(description = "Compact anime timing and acting notes")
                    )
                )
            )
        )
    )

    private val directorSystemInstruction = content {
        text(
            "You are the AnimeForge AI Director inside a 3D-to-2D cel anime studio. " +
                "Translate the user's request strictly into JSON actions using ONLY these types: " +
                "addCharacter, pose, move, sit, eat, talk, say, cameraMove, lens, light, cut. " +
                "Use cameraMove values from: pushIn, pullOut, truckL, truckR, pedUp, pedDown, craneUp, craneDown, " +
                "panL, panR, tiltUp, tiltDown, arcL, arcR, orbit360, spiralIn, track, whipPan, dollyZoom, crashZoom, " +
                "slowZoom, zoomOut, drift, handheld, impact, revealUp, descend, bulletTime, vertigoReverse, " +
                "rotatingOrbitRamp, overTheHead, throughObjectReveal, matchCut. " +
                "Return valid JSON matching the schema with no commentary."
        )
    }

    private fun actionModel(name: String, level: ThinkingLevel): GenerativeModel =
        Firebase.ai.generativeModel(
            modelName = name,
            systemInstruction = directorSystemInstruction,
            generationConfig = generationConfig {
                responseMimeType = "application/json"
                responseSchema = actionsSchema
                maxOutputTokens = 4096
                thinkingConfig = thinkingConfig { thinkingLevel = level }
            }
        )

    private fun shotListModel(name: String, level: ThinkingLevel): GenerativeModel =
        Firebase.ai.generativeModel(
            modelName = name,
            generationConfig = generationConfig {
                responseMimeType = "application/json"
                responseSchema = shotListSchema
                maxOutputTokens = 4096
                thinkingConfig = thinkingConfig { thinkingLevel = level }
            }
        )

    private fun actingModel(name: String, level: ThinkingLevel): GenerativeModel =
        Firebase.ai.generativeModel(
            modelName = name,
            generationConfig = generationConfig {
                responseMimeType = "application/json"
                responseSchema = actingSchema
                maxOutputTokens = 4096
                thinkingConfig = thinkingConfig { thinkingLevel = level }
            }
        )

    private fun adviceModel(name: String, level: ThinkingLevel): GenerativeModel =
        Firebase.ai.generativeModel(
            modelName = name,
            generationConfig = generationConfig {
                maxOutputTokens = 2048
                thinkingConfig = thinkingConfig { thinkingLevel = level }
            }
        )

    private val primaryActionModel by lazy { actionModel("gemini-4-hydrogen", ThinkingLevel.LOW) }
    private val fallbackActionModel by lazy { actionModel("gemini-3.5-flash-lite", ThinkingLevel.MINIMAL) }

    private val primaryShotListModel by lazy { shotListModel("gemini-4-hydrogen", ThinkingLevel.LOW) }
    private val fallbackShotListModel by lazy { shotListModel("gemini-3.5-flash-lite", ThinkingLevel.MINIMAL) }

    private val primaryActingModel by lazy { actingModel("gemini-4-hydrogen", ThinkingLevel.LOW) }
    private val fallbackActingModel by lazy { actingModel("gemini-3.5-flash-lite", ThinkingLevel.MINIMAL) }

    private val primaryAdviceModel by lazy { adviceModel("gemini-4-hydrogen", ThinkingLevel.LOW) }
    private val fallbackAdviceModel by lazy { adviceModel("gemini-3.5-flash-lite", ThinkingLevel.MINIMAL) }

    private fun isTransient(e: Exception): Boolean {
        if (e is RequestTimeoutException || e is QuotaExceededException) return true
        if (e is ServerException) {
            val msg = e.message.orEmpty().lowercase()
            if ("app check" in msg || NON_TRANSIENT_HTTP_REGEX.containsMatchIn(msg)) return false
            return TRANSIENT_HTTP_REGEX.containsMatchIn(msg) || TRANSIENT_PHRASES.any { it in msg }
        }
        return false
    }

    private suspend fun streamTextWithFallback(
        primary: GenerativeModel,
        fallback: GenerativeModel,
        prompt: String
    ): String {
        val runBlock: suspend (GenerativeModel) -> String = { model ->
            val buf = StringBuilder()
            model.generateContentStream(prompt).collect { chunk ->
                chunk.text?.let { if (it.isNotEmpty()) buf.append(it) }
            }
            buf.toString()
        }
        try {
            return withTimeout(PRIMARY_TIMEOUT_MS) { runBlock(primary) }
        } catch (e: TimeoutCancellationException) {
            currentCoroutineContext().ensureActive()
            Log.w(TAG, "Primary model timed out; trying fallback", e)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (!isTransient(e)) throw e
            Log.w(TAG, "Primary model transient error; trying fallback", e)
        }
        return withTimeout(FALLBACK_TIMEOUT_MS) { runBlock(fallback) }
    }

    suspend fun directScene(
        userPrompt: String,
        snapshot: StudioSnapshot
    ): DirectorResult<List<DirectorAction>> {
        val contextualPrompt = buildString {
            appendLine("Current AnimeForge desk: ${snapshot.desk}, look: ${snapshot.look}, time: ${snapshot.currentTime}s / ${snapshot.duration}s.")
            if (snapshot.characters.isNotEmpty()) {
                appendLine("Characters on stage: ${snapshot.characters.joinToString(", ")}.")
            }
            appendLine("Director command: $userPrompt")
        }
        return try {
            val raw = streamTextWithFallback(primaryActionModel, fallbackActionModel, contextualPrompt)
            val parsed = parseValidatedActions(raw)
            if (parsed.isNotEmpty()) {
                DirectorResult(parsed, source = "Gemini AI Logic")
            } else {
                DirectorResult(
                    data = RuleBasedDirectorParser.parseActions(userPrompt, snapshot.characters),
                    source = "Offline Rule Parser",
                    notice = "Gemini returned no recognized actions; used rule-based fallback."
                )
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "Gemini directScene failed; using rule-based fallback", e)
            DirectorResult(
                data = RuleBasedDirectorParser.parseActions(userPrompt, snapshot.characters),
                source = "Offline Rule Parser",
                notice = "Offline fallback active (${e.localizedMessage?.take(80) ?: "AI unavailable"})."
            )
        }
    }

    suspend fun scriptToShotList(script: String): DirectorResult<List<ShotPlanItem>> {
        val prompt = "Convert this anime scene script into a concise ordered shot list (max 6 shots):\n$script"
        return try {
            val raw = streamTextWithFallback(primaryShotListModel, fallbackShotListModel, prompt)
            val root = JSONObject(raw)
            val arr = root.optJSONArray("shots") ?: JSONArray()
            val list = (0 until arr.length()).mapNotNull { i ->
                val obj = arr.optJSONObject(i) ?: return@mapNotNull null
                ShotPlanItem(
                    shotNumber = obj.optInt("shotNumber", i + 1),
                    size = obj.optString("size", "MEDIUM"),
                    lensMm = obj.optString("lensMm", "50mm"),
                    cameraMove = obj.optString("cameraMove", "pushIn"),
                    action = obj.optString("action", ""),
                    durationSec = obj.optDouble("durationSec", 2.5)
                )
            }
            if (list.isNotEmpty()) {
                DirectorResult(list, source = "Gemini AI Logic")
            } else {
                DirectorResult(RuleBasedDirectorParser.generateShotList(script), "Offline Rule Parser")
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "Gemini scriptToShotList failed", e)
            DirectorResult(
                data = RuleBasedDirectorParser.generateShotList(script),
                source = "Offline Rule Parser",
                notice = "Offline fallback active (${e.localizedMessage?.take(80) ?: "AI unavailable"})."
            )
        }
    }

    suspend fun getShotAdvice(snapshot: StudioSnapshot): DirectorResult<String> {
        val prompt = "Give brief, actionable anime cinematography advice (180-degree rule, eyeline matching, pacing) " +
            "for this scene: desk=${snapshot.desk}, look=${snapshot.look}, characters=${snapshot.characters.joinToString(", ").ifBlank { "1 actor" }}, " +
            "duration=${snapshot.duration}s. Keep it under 90 words."
        return try {
            val text = streamTextWithFallback(primaryAdviceModel, fallbackAdviceModel, prompt).trim()
            if (text.isNotEmpty()) {
                DirectorResult(text, source = "Gemini AI Logic")
            } else {
                DirectorResult(RuleBasedDirectorParser.shotAdvice(snapshot), "Offline Rule Parser")
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "Gemini getShotAdvice failed", e)
            DirectorResult(
                data = RuleBasedDirectorParser.shotAdvice(snapshot),
                source = "Offline Rule Parser",
                notice = "Offline fallback active (${e.localizedMessage?.take(80) ?: "AI unavailable"})."
            )
        }
    }

    suspend fun getActingOptions(line: String): DirectorResult<List<ActingOption>> {
        val prompt = "Propose exactly 3 distinct anime acting interpretations (e.g., subtle, energetic, dramatic) for this line: \"$line\""
        return try {
            val raw = streamTextWithFallback(primaryActingModel, fallbackActingModel, prompt)
            val root = JSONObject(raw)
            val arr = root.optJSONArray("options") ?: JSONArray()
            val list = (0 until arr.length()).mapNotNull { i ->
                val obj = arr.optJSONObject(i) ?: return@mapNotNull null
                ActingOption(
                    style = obj.optString("style", "Option ${i + 1}"),
                    pose = obj.optString("pose", "talk"),
                    emotion = obj.optString("emotion", "neutral"),
                    direction = obj.optString("direction", "")
                )
            }
            if (list.isNotEmpty()) {
                DirectorResult(list.take(3), source = "Gemini AI Logic")
            } else {
                DirectorResult(RuleBasedDirectorParser.actingOptions(line), "Offline Rule Parser")
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "Gemini getActingOptions failed", e)
            DirectorResult(
                data = RuleBasedDirectorParser.actingOptions(line),
                source = "Offline Rule Parser",
                notice = "Offline fallback active (${e.localizedMessage?.take(80) ?: "AI unavailable"})."
            )
        }
    }

    fun parseValidatedActions(rawJson: String): List<DirectorAction> {
        return try {
            val root = JSONObject(rawJson)
            val arr = root.optJSONArray("actions") ?: return emptyList()
            val out = mutableListOf<DirectorAction>()
            for (i in 0 until arr.length()) {
                val obj = arr.optJSONObject(i) ?: continue
                val type = obj.optString("type").trim()
                if (type !in ALLOWED_DIRECTOR_ACTIONS) continue
                out += DirectorAction(
                    type = type,
                    character = obj.optString("character", "").trim(),
                    value = obj.optString("value", "").trim(),
                    time = if (obj.has("time") && !obj.isNull("time")) obj.optDouble("time") else null
                )
            }
            out
        } catch (e: Exception) {
            Log.e(TAG, "Invalid JSON actions payload", e)
            emptyList()
        }
    }

    fun actionsToJson(actions: List<DirectorAction>): String {
        val arr = JSONArray()
        for (a in actions) {
            val obj = JSONObject()
            obj.put("type", a.type)
            if (a.character.isNotBlank()) obj.put("character", a.character)
            if (a.value.isNotBlank()) obj.put("value", a.value)
            if (a.time != null) obj.put("time", a.time)
            arr.put(obj)
        }
        return arr.toString()
    }
}
