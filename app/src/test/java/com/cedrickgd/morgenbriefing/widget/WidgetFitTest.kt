package com.cedrickgd.morgenbriefing.widget

import com.cedrickgd.morgenbriefing.domain.Condition
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class WidgetFitTest {

    private val weather = WidgetWeather(Condition.CLEAR, true, "9°", "Berlin · sonnig", "5° bis 10° · trocken", "Vor der Tür in Berlin")
    private val warning = WidgetWarning(2, "Frost · Markantes Wetter", "Amtliche Warnung")

    private fun stories(count: Int) = List(count) { WidgetStory("id-$it", "topic", "Eine Schlagzeile, die gut und gern zwei Zeilen füllt", "Quelle") }

    private fun content(
        weather: WidgetWeather? = this.weather,
        warning: WidgetWarning? = null,
        stories: Int = 3,
        weatherNote: String? = null,
        storiesNote: String? = null,
    ) = WidgetContent(weather, warning, stories(stories), weatherNote, storiesNote, null)

    private val empty = WidgetContent(null, null, emptyList(), null, null, WidgetEmpty("Noch nichts da", "Öffne Matuta einmal."))

    private fun plan(content: WidgetContent, width: Int, height: Int, fontScale: Float = 1f) =
        WidgetFit.plan(content, width.toFloat(), height.toFloat(), fontScale)

    @Test
    fun `a roomy widget shows the weather in one row and all three stories`() {
        val plan = plan(content(), width = 360, height = 300)

        assertTrue(plan.wide)
        assertTrue(plan.place && plan.summary)
        assertEquals(3, plan.stories)
        assertEquals(2, plan.headlineLines)
        assertFalse(plan.weatherAlone)
    }

    @Test
    fun `a lower widget drops headlines from the bottom, never the weather`() {
        val counts = listOf(300, 230, 160, 100).map { height -> plan(content(), width = 360, height = height).stories }

        assertEquals(listOf(3, 2, 1, 0), counts)
        assertTrue("alone, the weather takes the whole widget", plan(content(), width = 360, height = 100).weatherAlone)
    }

    @Test
    fun `headlines get a third line when the ones shown still fit with it`() {
        assertEquals(3, plan(content(), width = 360, height = 400).headlineLines)
        assertEquals(2, plan(content(), width = 360, height = 300).headlineLines)
        assertEquals("two stories reach the third line sooner", 3, plan(content(stories = 2), width = 360, height = 300).headlineLines)

        val twoOfThree = plan(content(), width = 360, height = 250)
        assertEquals("the third headline does not fit", 2, twoOfThree.stories)
        assertEquals("what is left goes to the two that do", 3, twoOfThree.headlineLines)
        assertEquals("a further headline comes before a longer one", 2, plan(content(), width = 360, height = 230).headlineLines)
    }

    @Test
    fun `a narrow widget stacks the weather and gives headlines a line more`() {
        val plan = plan(content(), width = 180, height = 360)

        assertFalse(plan.wide)
        assertTrue(plan.place)
        assertTrue(plan.headlineLines >= 3)
        assertTrue(plan.stories in 1..3)
    }

    @Test
    fun `narrow and low, the second weather line goes before a headline does`() {
        val heights = 120..360
        val tradedOnce = heights.any { height ->
            val plan = plan(content(), width = 180, height = height)
            plan.stories >= 1 && !plan.summary
        }
        assertTrue(tradedOnce)

        // The smallest size: the temperature stays, the lines under it go.
        val smallest = plan(content(), width = 150, height = 68)
        assertFalse(smallest.summary)
        assertEquals(0, smallest.stories)
    }

    @Test
    fun `a large font scale shows less instead of clipping`() {
        val normal = plan(content(), width = 360, height = 300)
        val large = plan(content(), width = 360, height = 300, fontScale = 2f)

        assertFalse("at twice the size the row no longer fits side by side", large.wide)
        assertTrue(large.stories < normal.stories)

        val larger = plan(content(), width = 360, height = 300, fontScale = 1.5f)
        assertTrue("the symbol and the gaps keep their size, so at one and a half times it still does", larger.wide)
        assertEquals(2, larger.stories)
    }

    @Test
    fun `the warning line comes before the headlines`() {
        val roomy = plan(content(warning = warning), width = 360, height = 330)
        assertTrue(roomy.warning)
        assertEquals(3, roomy.stories)

        val tight = plan(content(warning = warning), width = 360, height = 280)
        assertTrue(tight.warning)
        assertEquals("the line costs a headline where three no longer fit", 2, tight.stories)
        assertEquals(3, plan(content(), width = 360, height = 280).stories)

        val tiny = plan(content(warning = warning), width = 360, height = 94)
        assertTrue(tiny.warning)
        assertEquals(0, tiny.stories)

        assertFalse("no room even for that", plan(content(warning = warning), width = 360, height = 70).warning)
        assertFalse("nothing to warn of", plan(content(), width = 360, height = 330).warning)
    }

    @Test
    fun `notes stand in for a missing part when they fit`() {
        val noStories = plan(content(stories = 0, storiesNote = "Gerade keine Meldungen"), width = 360, height = 200)
        assertTrue(noStories.storiesNote)
        assertFalse(noStories.weatherAlone)
        assertFalse(plan(content(stories = 0, storiesNote = "Gerade keine Meldungen"), width = 360, height = 90).storiesNote)

        val noWeather = plan(content(weather = null, weatherNote = "Noch kein Wetter geladen"), width = 360, height = 300)
        assertEquals(3, noWeather.stories)
    }

    @Test
    fun `the empty state gives up its title before its sentence`() {
        val roomy = plan(empty, width = 360, height = 300)
        assertTrue(roomy.emptyTitle)
        assertEquals(WidgetFit.EMPTY_LINES, roomy.emptyLines)

        val low = plan(empty, width = 360, height = 80)
        assertFalse(low.emptyTitle)
        assertTrue(low.emptyLines in 1..3)
    }

    @Test
    fun `whatever the size and the font scale, the planned rows fit the widget`() {
        val contents = listOf(
            content(),
            content(warning = warning),
            content(stories = 1),
            content(stories = 0, storiesNote = "Gerade keine Meldungen"),
            content(weather = null, weatherNote = "Noch kein Wetter geladen"),
            content(weather = weather.copy(summary = "")),
            empty,
        )
        for (content in contents) for (scale in listOf(0.85f, 1f, 1.3f, 1.5f, 2f)) for (width in 150..420 step 30) for (height in 68..520 step 12) {
            val plan = WidgetFit.plan(content, width.toFloat(), height.toFloat(), scale)
            val needed = WidgetFit.height(content, plan, scale)
            // Below the least a widget can show (one line of the empty text, the bare weather) nothing more can be dropped.
            val bare = when {
                content.empty != null -> !plan.emptyTitle && plan.emptyLines == 1
                !plan.weatherAlone || plan.warning -> false
                content.weather == null || plan.wide -> true
                else -> !plan.place && !plan.summary
            }
            assertTrue("$width x $height at $scale needs $needed for $plan", needed <= height || bare)
        }
    }

    @Test
    fun `a taller widget never shows fewer stories`() {
        for (scale in listOf(1f, 1.3f, 2f)) for (width in listOf(180, 300, 400)) {
            var last = 0
            for (height in 68..520 step 4) {
                val stories = WidgetFit.plan(content(), width.toFloat(), height.toFloat(), scale).stories
                assertTrue("$width x $height at $scale", stories >= last)
                last = stories
            }
        }
    }
}
