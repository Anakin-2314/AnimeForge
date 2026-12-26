package com.example.data

/**
 * Offline rule-based fallback parser for AI Director so commands work with zero network or API errors.
 */
object RuleBasedDirectorParser {

    fun parseActions(prompt: String, existingCharacters: List<String> = emptyList()): List<DirectorAction> {
        val raw = prompt.trim()
        if (raw.isEmpty()) return emptyList()
        val low = raw.lowercase()
        val actions = mutableListOf<DirectorAction>()

        val detectedName = extractCharacterName(raw, existingCharacters)

        if (low.contains("add ") || low.contains("spawn ") || low.contains("new character") || low.contains("bring in")) {
            actions += DirectorAction(type = "addCharacter", character = detectedName, value = "sample")
        }
        if (low.contains("walk") || low.contains("enter") || low.contains("step") || low.contains("run") || low.contains("move")) {
            val dest = when {
                low.contains("table") -> "table"
                low.contains("window") -> "window"
                low.contains("door") -> "door"
                low.contains("left") -> "left"
                low.contains("right") -> "right"
                else -> "center"
            }
            actions += DirectorAction(type = "move", character = detectedName, value = dest)
        }
        if (low.contains("sit")) {
            actions += DirectorAction(type = "sit", character = detectedName, value = "chair")
        }
        if (low.contains("eat") || low.contains("ramen") || low.contains("lunch") || low.contains("tea") || low.contains("coffee")) {
            actions += DirectorAction(type = "eat", character = detectedName, value = "eat")
        }
        if (low.contains("wave") || low.contains("cheer") || low.contains("bow") || low.contains("jump") || low.contains("sword") || low.contains("slash") || low.contains("punch") || low.contains("kick")) {
            val pose = listOf("wave", "cheer", "bow", "jump", "slash", "punch", "kick", "swordReady")
                .firstOrNull { low.contains(it.lowercase()) } ?: "stand"
            actions += DirectorAction(type = "pose", character = detectedName, value = pose)
        }
        if (low.contains("talk") || low.contains("speak") || low.contains("chat")) {
            actions += DirectorAction(type = "talk", character = detectedName, value = "talk")
        }

        val quoteMatch = Regex("\"([^\"]+)\"").find(raw)
        if (quoteMatch != null) {
            actions += DirectorAction(type = "say", character = detectedName, value = quoteMatch.groupValues[1])
        } else if (low.contains("say ") || low.contains("says ")) {
            val spoken = raw.substringAfter("say ", "").substringAfter("says ", "").trim()
            if (spoken.isNotEmpty()) {
                actions += DirectorAction(type = "say", character = detectedName, value = spoken.take(120))
            }
        }

        when {
            low.contains("close-up") || low.contains("closeup") || low.contains("close up") || low.contains("face") -> {
                actions += DirectorAction(type = "lens", value = "85mm")
                actions += DirectorAction(type = "cameraMove", character = detectedName, value = "pushIn")
            }
            low.contains("whip") -> actions += DirectorAction(type = "cameraMove", character = detectedName, value = "whipPan")
            low.contains("dolly zoom") || low.contains("vertigo") -> actions += DirectorAction(type = "cameraMove", character = detectedName, value = "dollyZoom")
            low.contains("crane") -> actions += DirectorAction(type = "cameraMove", character = detectedName, value = "craneUp")
            low.contains("orbit") || low.contains("360") || low.contains("bullet") -> actions += DirectorAction(type = "cameraMove", character = detectedName, value = "orbit360")
            low.contains("handheld") -> actions += DirectorAction(type = "cameraMove", character = detectedName, value = "handheld")
            low.contains("wide") || low.contains("establish") -> {
                actions += DirectorAction(type = "lens", value = "24mm")
                actions += DirectorAction(type = "cameraMove", character = detectedName, value = "pullOut")
            }
            low.contains("crash zoom") -> actions += DirectorAction(type = "cameraMove", character = detectedName, value = "crashZoom")
            low.contains("push") -> actions += DirectorAction(type = "cameraMove", character = detectedName, value = "pushIn")
            low.contains("pull") -> actions += DirectorAction(type = "cameraMove", character = detectedName, value = "pullOut")
        }

        when {
            low.contains("night") || low.contains("moon") || low.contains("dark") ->
                actions += DirectorAction(type = "light", value = "night")
            low.contains("sunset") || low.contains("golden") || low.contains("dusk") ->
                actions += DirectorAction(type = "light", value = "sunset")
            low.contains("day") || low.contains("noon") || low.contains("bright") || low.contains("morning") ->
                actions += DirectorAction(type = "light", value = "day")
        }

        if (low.contains("cut")) {
            actions += DirectorAction(type = "cut", value = "hard")
        }

        if (actions.isEmpty()) {
            actions += DirectorAction(type = "pose", character = detectedName, value = "stand")
            actions += DirectorAction(type = "cameraMove", character = detectedName, value = "pushIn")
        }

        return actions.filter { it.type in ALLOWED_DIRECTOR_ACTIONS }
    }

    fun generateShotList(script: String): List<ShotPlanItem> {
        val lines = script.lines().map { it.trim() }.filter { it.isNotBlank() }.ifEmpty {
            listOf(
                "Establishing shot of the anime classroom at sunset.",
                "Ren enters through the sliding door and glances across the desks.",
                "Close-up as she smiles and speaks quietly."
            )
        }
        return lines.take(6).mapIndexed { index, line ->
            when {
                index == 0 -> ShotPlanItem(index + 1, "WIDE", "24mm", "drift", line, 3.5)
                line.lowercase().contains("run") || line.lowercase().contains("hit") || line.lowercase().contains("slash") ->
                    ShotPlanItem(index + 1, "MED-WIDE", "35mm", "whipPan", line, 1.8)
                index == lines.lastIndex -> ShotPlanItem(index + 1, "CLOSE-UP", "85mm", "pushIn", line, 2.8)
                else -> ShotPlanItem(index + 1, "MEDIUM", "50mm", "handheld", line, 2.4)
            }
        }
    }

    fun shotAdvice(snapshot: StudioSnapshot): String {
        val castCount = snapshot.characters.size
        val axisNote = if (castCount >= 2) {
            "180° Axis: Keep the camera on one side of the line connecting ${snapshot.characters.take(2).joinToString(" & ")} so eyelines match across cuts."
        } else {
            "180° Axis: When adding a second actor, lock your master camera on one side and use over-the-shoulder cuts to preserve screen direction."
        }
        val pacingNote = if (snapshot.duration <= 10.0) {
            "Pacing: Short ${snapshot.duration.toInt()}s beat—open with a 2s wide, snap to an 85mm close-up, and hold the final reaction frame."
        } else {
            "Pacing: Alternate 3–4s dialogue holds with 1.5s reaction inserts; reserve crash zoom and whip pan for story peaks."
        }
        return "$axisNote\n\n$pacingNote\n\nLook Tip: Switch to Cel 2D + 2.39:1 guide for cinematic anime framing."
    }

    fun actingOptions(line: String): List<ActingOption> {
        val clean = line.trim().ifEmpty { "Wait... don't leave yet." }
        return listOf(
            ActingOption(
                style = "Subtle / Held Back",
                pose = "think",
                emotion = "sad",
                direction = "Eyes drift downward on the pause before \"$clean\"; slow inhale, 85mm static close-up, hold 2 frames."
            ),
            ActingOption(
                style = "Energetic / Shonen",
                pose = "point",
                emotion = "happy",
                direction = "Forward weight shift with overshoot on \"$clean\"; 35mm low angle + quick pushIn and speedlines."
            ),
            ActingOption(
                style = "Dramatic / Confrontational",
                pose = "bow",
                emotion = "angry",
                direction = "Sharp head turn into eyeline on \"$clean\"; rim light raised, crashZoom to 100mm with a 3-frame anticipation hold."
            )
        )
    }

    private fun extractCharacterName(text: String, existing: List<String>): String {
        val low = text.lowercase()
        existing.firstOrNull { it.isNotBlank() && low.contains(it.lowercase()) }?.let { return it }
        val known = listOf("Ren", "Aoi", "Hana", "Kaito", "Yuki", "Sora", "Mina", "Akira")
        known.firstOrNull { low.contains(it.lowercase()) }?.let { return it }
        return existing.firstOrNull()?.ifBlank { "Ren" } ?: "Ren"
    }
}
