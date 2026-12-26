package com.example.data

enum class StudioDesk(val id: String, val label: String) {
    CAST("cast", "Cast"),
    SET("world", "Set"),
    ANIMATE("animate", "Animate"),
    VOICE("voice", "Voice"),
    CEL("cel", "Cel 2D"),
    EXPORT("export", "Export")
}

enum class PerformanceTier(val id: String, val label: String, val summary: String) {
    LOW("low", "Low (540p)", "Reduced shadows, no bloom, battery-safe preview"),
    MEDIUM("medium", "Medium (720p)", "Balanced mobile quality and frame pacing"),
    HIGH("high", "High (1080p)", "Full resolution cel render and effects")
}

enum class CelPreset(val id: String, val label: String) {
    STANDARD("standard", "Standard"),
    FILM_80S("80s", "80s Film"),
    TV_90S("90s", "90s TV"),
    MODERN("modern", "Modern"),
    WATERCOLOUR("watercolour", "Watercolour"),
    NOIR("noir", "Noir")
}

enum class AspectGuide(val id: String, val label: String) {
    OFF("off", "Off"),
    WIDE_16_9("16:9", "16:9"),
    SCOPE_239("2.39:1", "2.39:1"),
    VERTICAL_9_16("9:16", "9:16"),
    CLASSIC_4_3("4:3", "4:3")
}

data class CameraMoveShortcut(
    val key: String,
    val label: String,
    val tag: String
)

val EXTRA_CAMERA_MOVES = listOf(
    CameraMoveShortcut("bulletTime", "Bullet-time", "NEW"),
    CameraMoveShortcut("vertigoReverse", "Vertigo Rev", "NEW"),
    CameraMoveShortcut("rotatingOrbitRamp", "Orbit Ramp", "NEW"),
    CameraMoveShortcut("overTheHead", "Over-Head", "NEW"),
    CameraMoveShortcut("throughObjectReveal", "Reveal Pull", "NEW"),
    CameraMoveShortcut("matchCut", "Match Cut", "NEW"),
    CameraMoveShortcut("pushIn", "Push In", "RIG"),
    CameraMoveShortcut("pullOut", "Pull Out", "RIG"),
    CameraMoveShortcut("whipPan", "Whip Pan", "FX"),
    CameraMoveShortcut("dollyZoom", "Dolly Zoom", "FX"),
    CameraMoveShortcut("crashZoom", "Crash Zoom", "ANIME"),
    CameraMoveShortcut("orbit360", "Orbit 360°", "RIG"),
    CameraMoveShortcut("craneUp", "Crane Up", "RIG"),
    CameraMoveShortcut("handheld", "Handheld", "CAM"),
    CameraMoveShortcut("revealUp", "Hero Reveal", "ANIME")
)

val ALLOWED_DIRECTOR_ACTIONS = setOf(
    "addCharacter",
    "pose",
    "move",
    "sit",
    "eat",
    "talk",
    "say",
    "cameraMove",
    "lens",
    "light",
    "cut"
)

data class DirectorAction(
    val type: String,
    val character: String = "",
    val value: String = "",
    val time: Double? = null
)

data class ShotPlanItem(
    val shotNumber: Int,
    val size: String,
    val lensMm: String,
    val cameraMove: String,
    val action: String,
    val durationSec: Double
)

data class ActingOption(
    val style: String,
    val pose: String,
    val emotion: String,
    val direction: String
)

data class DirectorMessage(
    val id: Long,
    val isUser: Boolean,
    val text: String,
    val source: String = "",
    val actions: List<DirectorAction> = emptyList(),
    val applied: Boolean = false
)

data class StudioSnapshot(
    val desk: String = "animate",
    val look: String = "3d",
    val playing: Boolean = false,
    val characters: List<String> = emptyList(),
    val duration: Double = 20.0,
    val currentTime: Double = 0.0
)

data class ExportNotification(
    val fileName: String,
    val location: String,
    val uriString: String,
    val mimeType: String
)
