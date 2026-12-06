package com.wwwescape.habitsreminderstodos.data.habits

/** Emoji for habits: a short palette to pick from, and a guess from the name. Pure. */
object HabitEmoji {

    /** What the editor offers; any other emoji can be typed. */
    val palette: List<String> = listOf(
        "💧", "🏃", "🏋️", "🚶", "🧘", "😴", "📚", "📓", "✍️", "🎓",
        "💊", "🦷", "🥦", "🍎", "🍳", "☕", "🚭", "🍺", "📵", "💻",
        "🎸", "🎨", "🪴", "🧹", "🐕", "💰", "📞", "🙏", "🗣️", "🚴",
        "🏊", "☀️", "🌙", "❤️", "🧠", "⭐",
    )

    private val guesses: List<Pair<List<String>, String>> = listOf(
        listOf("water", "hydrat", "drink water") to "💧",
        listOf("run", "jog") to "🏃",
        listOf("gym", "lift", "weights", "workout", "push-up", "pushup", "squat") to "🏋️",
        listOf("walk", "steps") to "🚶",
        listOf("meditat", "yoga", "stretch", "breath") to "🧘",
        listOf("sleep", "bed", "nap") to "😴",
        listOf("read", "book") to "📚",
        listOf("journal", "diary", "gratitude") to "📓",
        listOf("write", "blog") to "✍️",
        listOf("study", "learn", "course", "homework") to "🎓",
        listOf("vitamin", "pill", "medic", "supplement") to "💊",
        listOf("floss", "teeth", "brush") to "🦷",
        listOf("veg", "salad", "greens") to "🥦",
        listOf("fruit", "apple") to "🍎",
        listOf("cook", "meal", "breakfast", "lunch", "dinner") to "🍳",
        listOf("coffee", "caffeine") to "☕",
        listOf("smok", "cigarette", "vape") to "🚭",
        listOf("alcohol", "beer", "wine", "booze") to "🍺",
        listOf("phone", "screen", "social media", "instagram", "tiktok", "doomscroll") to "📵",
        listOf("code", "coding", "program") to "💻",
        listOf("guitar", "piano", "music", "practice", "sing") to "🎸",
        listOf("draw", "paint", "sketch", "art") to "🎨",
        listOf("plant", "garden") to "🪴",
        listOf("clean", "tidy", "chore", "dishes", "laundry") to "🧹",
        listOf("dog", "pet") to "🐕",
        listOf("save", "money", "budget", "spend") to "💰",
        listOf("call", "mum", "mom", "dad", "family", "friend") to "📞",
        listOf("pray") to "🙏",
        listOf("spanish", "french", "german", "language", "duolingo") to "🗣️",
        listOf("bike", "cycl") to "🚴",
        listOf("swim") to "🏊",
    )

    /** A fitting emoji for a habit called [name], or empty if nothing fits. */
    fun guess(name: String): String {
        val text = name.lowercase()
        if (text.isBlank()) return ""
        return guesses.firstOrNull { (keys, _) -> keys.any { text.contains(it) } }?.second.orEmpty()
    }
}
