package com.cedrickgd.morgenbriefing.ui.article

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** The reader's bar leaves with the text, comes back on any scroll up and never rests half out. */
class ReaderBarTest {

    private val eps = 0.001f
    private val bar = BarTravel(height = 200f)

    /** Every reason that pins the bar, one at a time. */
    private val pins = listOf(
        BarHold(noText = true),
        BarHold(overlayOpen = true),
        BarHold(touchExploration = true),
        BarHold(focused = true),
    )

    @Test
    fun `the bar moves by what the text moved`() {
        assertEquals(0f, bar.y, eps)
        assertEquals(-40f, bar.scrolled(-40f).y, eps)
        assertEquals(-65f, bar.scrolled(-40f).scrolled(-25f).y, eps)
    }

    @Test
    fun `it never leaves by more than its height, nor comes down past the top`() {
        assertEquals(-200f, bar.scrolled(-5_000f).y, eps)
        assertEquals(-200f, bar.scrolled(-200f).scrolled(-1f).y, eps)
        assertEquals(0f, bar.scrolled(30f).y, eps)
        assertEquals(0f, bar.scrolled(-80f).scrolled(5_000f).y, eps)
        assertEquals(-200f, bar.at(-999f).y, eps)
        assertEquals(0f, bar.at(12f).y, eps)
    }

    @Test
    fun `any scroll up brings it back at once, wherever in the article`() {
        val out = bar.scrolled(-3_000f)
        assertEquals(-170f, out.scrolled(30f).y, eps)
        assertEquals(0f, out.scrolled(30f).scrolled(170f).y, eps)
        // And down again from there: it leaves again right away.
        assertEquals(-190f, out.scrolled(30f).scrolled(-20f).y, eps)
    }

    @Test
    fun `it comes to rest at the nearer end, shown from exactly halfway`() {
        assertEquals(0f, bar.rest(), eps)
        assertEquals(0f, bar.at(-99f).rest(), eps)
        assertEquals(0f, bar.at(-100f).rest(), eps)
        assertEquals(-200f, bar.at(-101f).rest(), eps)
        assertEquals(-200f, bar.at(-200f).rest(), eps)
    }

    @Test
    fun `at the top of the article it rests shown but follows a scroll that starts there`() {
        val top = BarHold(atTop = true)
        assertTrue(top.shown)
        assertFalse(top.pinned)
        assertEquals(0f, bar.at(-200f).rest(top), eps)
        assertEquals(-60f, bar.scrolled(-60f, top).y, eps)
    }

    @Test
    fun `loading, an open menu, TalkBack and keyboard focus each pin it fully shown`() {
        assertFalse(BarHold().pinned)
        assertFalse(BarHold().shown)
        pins.forEach { hold ->
            assertTrue("$hold", hold.pinned)
            assertTrue("$hold", hold.shown)
            // No scroll moves it, and from wherever it was it comes back.
            assertEquals("$hold", 0f, bar.scrolled(-500f, hold).y, eps)
            assertEquals("$hold", -120f, bar.at(-120f).scrolled(-50f, hold).y, eps)
            assertEquals("$hold", 0f, bar.at(-200f).rest(hold), eps)
        }
    }

    @Test
    fun `a bar without height stays where it is`() {
        val none = BarTravel(height = 0f)
        assertEquals(0f, none.scrolled(-50f).y, eps)
        assertEquals(0f, none.scrolled(50f).y, eps)
        assertEquals(0f, none.at(-10f).y, eps)
        assertEquals(0f, none.rest(), eps)
        assertEquals(BarTravel(height = 0f), none.scrolled(-50f))
    }
}
