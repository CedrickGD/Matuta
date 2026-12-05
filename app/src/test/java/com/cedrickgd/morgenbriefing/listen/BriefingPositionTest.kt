package com.cedrickgd.morgenbriefing.listen

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class BriefingPositionTest {

    @Test
    fun `with the weather first the count starts at the first story`() {
        val weather = BriefingPosition(index = 0, size = 4, intro = true)
        assertEquals("three stories behind the weather", 3, weather.stories)
        assertEquals("the weather is no story", 0, weather.story)
        assertEquals(1, weather.next()?.story)
        assertEquals(3, BriefingPosition(index = 3, size = 4, intro = true).story)
    }

    @Test
    fun `without weather the first stop is story one`() {
        val first = BriefingPosition(index = 0, size = 3, intro = false)
        assertEquals(3, first.stories)
        assertEquals(1, first.story)
        assertEquals(2, first.next()?.story)
    }

    @Test
    fun `next walks to the last story and then the briefing ends`() {
        var at: BriefingPosition? = BriefingPosition(index = 0, size = 3, intro = false)
        val seen = ArrayList<Int>()
        while (at != null) {
            seen += at.story
            at = at.next()
        }
        assertEquals(listOf(1, 2, 3), seen)
        val last = BriefingPosition(index = 2, size = 3, intro = false)
        assertFalse(last.hasNext)
        assertNull("after the last story comes nothing", last.next())
        assertTrue(BriefingPosition(index = 1, size = 3, intro = false).hasNext)
    }

    @Test
    fun `previous steps back one stop and starts the first one over`() {
        val third = BriefingPosition(index = 2, size = 3, intro = false)
        assertEquals(1, third.previous().index)
        assertEquals(0, third.previous().previous().index)
        val first = BriefingPosition(index = 0, size = 3, intro = false)
        assertEquals("the first stop starts over", first, first.previous())
        // From the first story back to the weather.
        assertEquals(0, BriefingPosition(index = 1, size = 4, intro = true).previous().story)
    }

    @Test
    fun `a single story has nothing after it and starts over`() {
        val only = BriefingPosition(index = 0, size = 1, intro = false)
        assertEquals(1, only.story)
        assertEquals(1, only.stories)
        assertFalse(only.hasNext)
        assertNull(only.next())
        assertEquals(only, only.previous())
    }

    @Test
    fun `the weather alone is one stop without a story`() {
        val weather = BriefingPosition(index = 0, size = 1, intro = true)
        assertEquals(0, weather.stories)
        assertEquals(0, weather.story)
        assertNull(weather.next())
        assertEquals(weather, weather.previous())
    }
}
