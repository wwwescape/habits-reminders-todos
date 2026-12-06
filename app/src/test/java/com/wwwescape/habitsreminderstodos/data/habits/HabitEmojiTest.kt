package com.wwwescape.habitsreminderstodos.data.habits

import org.junit.Assert.assertEquals
import org.junit.Test

class HabitEmojiTest {
    @Test fun aNameSuggestsAnEmoji() {
        assertEquals("💧", HabitEmoji.guess("Drink water"))
        assertEquals("📚", HabitEmoji.guess("Read 10 pages"))
        assertEquals("🚭", HabitEmoji.guess("No smoking"))
        assertEquals("", HabitEmoji.guess("Something else"))
        assertEquals("", HabitEmoji.guess(""))
    }
}
