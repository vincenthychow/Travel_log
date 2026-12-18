package com.travellog.app

import com.travellog.app.domain.DiaryDateMatcher
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class DiaryDateMatcherTest {

    @Test
    fun matchesSupportedDatePatternsAndExtensions() {
        assertTrue(DiaryDateMatcher.matchesDate("2026-12-20.md", "2026-12-20"))
        assertTrue(DiaryDateMatcher.matchesDate("20261220_kyoto.docx", "2026-12-20"))
        assertTrue(DiaryDateMatcher.matchesDate("trip_2026_12_20.TXT", "2026-12-20"))
    }

    @Test
    fun rejectsUnrelatedDatesOrUnsupportedExtensions() {
        assertFalse(DiaryDateMatcher.matchesDate("2026-12-21.md", "2026-12-20"))
        assertFalse(DiaryDateMatcher.matchesDate("2026-12-20.jpg", "2026-12-20"))
        assertFalse(DiaryDateMatcher.matchesDate("notes.md", "2026-12-20"))
    }
}
