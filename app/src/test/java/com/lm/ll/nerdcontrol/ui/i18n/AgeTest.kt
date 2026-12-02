package com.lm.ll.nerdcontrol.ui.i18n

import org.junit.Assert.assertEquals
import org.junit.Test

class AgeTest {

    private val en = stringsFor(Lang.English)
    private val zh = stringsFor(Lang.Chinese)

    @Test
    fun `anything under five seconds reads as just now`() {
        assertEquals("just now", formatAge(0L, en))
        assertEquals("just now", formatAge(4_999L, en))
        assertEquals("刚刚", formatAge(1_000L, zh))
    }

    @Test
    fun `seconds minutes hours and days use their own unit`() {
        assertEquals("12s ago", formatAge(12_000L, en))
        assertEquals("5m ago", formatAge(5L * 60_000L, en))
        assertEquals("3h ago", formatAge(3L * 3_600_000L, en))
        assertEquals("2d ago", formatAge(2L * 86_400_000L, en))
    }

    @Test
    fun `unit boundaries round down rather than up`() {
        // 59.9 s is still seconds: claiming "1m ago" for 59 s would overstate it.
        assertEquals("59s ago", formatAge(59_900L, en))
        assertEquals("59m ago", formatAge(59L * 60_000L + 59_000L, en))
        assertEquals("23h ago", formatAge(23L * 3_600_000L + 59L * 60_000L, en))
    }

    @Test
    fun `chinese puts the unit after the number and the suffix after that`() {
        assertEquals("12 秒前", formatAge(12_000L, zh))
        assertEquals("5 分钟前", formatAge(5L * 60_000L, zh))
        assertEquals("3 小时前", formatAge(3L * 3_600_000L, zh))
        assertEquals("2 天前", formatAge(2L * 86_400_000L, zh))
    }

    @Test
    fun `a future timestamp is clamped instead of printing a negative age`() {
        // Device clock skew after a panel response can put updatedAt slightly
        // ahead of now; "-3s ago" would look like a bug.
        assertEquals("just now", formatAge(-3_000L, en))
    }

    @Test
    fun `both languages define every age fragment`() {
        // The Strings table is hand-maintained, so a missing Zh entry would only
        // show up as an empty label in the UI.
        listOf(en, zh).forEach { s ->
            listOf(s.ageJustNow, s.ageSeconds, s.ageMinutes, s.ageHours, s.ageDays, s.ageAgo, s.updated)
                .forEach { assertEquals("", false, it.isEmpty()) }
        }
    }
}
