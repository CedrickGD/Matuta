package com.cedrickgd.morgenbriefing.widget

import kotlin.math.max

/**
 * What of a [WidgetContent] one size of the widget shows. The launcher draws the widget at
 * whatever size the user drags it to, and a text that does not fit would be cut by the frame, so
 * the rows are counted here first: headlines are left out before a line is clipped.
 */
internal data class WidgetPlan(
    /** Symbol, temperature and the two lines side by side; false: the lines stand under the temperature. */
    val wide: Boolean = true,
    /** "Berlin · sonnig"; only ever dropped in the narrow layout when even the weather alone is too tall. */
    val place: Boolean = true,
    /** The second weather line. */
    val summary: Boolean = false,
    val warning: Boolean = false,
    /** How many of the stories are shown, 0 to all of them. */
    val stories: Int = 0,
    /** Lines a headline may take. */
    val headlineLines: Int = WidgetFit.HEADLINE_LINES,
    /** The note that stands in for the stories. */
    val storiesNote: Boolean = false,
    /** The empty state: its title, and the lines its sentence may take. */
    val emptyTitle: Boolean = true,
    val emptyLines: Int = WidgetFit.EMPTY_LINES,
) {
    /** Nothing follows the weather: its block takes the whole widget and centres itself. */
    val weatherAlone: Boolean get() = stories == 0 && !storiesNote
}

/**
 * Counts the rows that fit. The heights are those of `res/layout/widget_*.xml` (keep both in
 * step): fixed parts in dp, text in sp and so times the font scale. The text heights are what
 * the layouts measure on a Pixel, rounded up by about a twentieth, so a font that sets a little
 * taller costs a headline, not a clipped line. Pure, unit-tested.
 */
internal object WidgetFit {
    /** A headline's lines in the wide layout; the narrow one, where a line holds few words, gets one more. */
    const val HEADLINE_LINES = 2
    const val EMPTY_LINES = 4

    /** Padding of the frame on every side. */
    private const val FRAME = 6f

    /**
     * The weather stands in one row when, beside the symbol, its gaps and the row's padding (which
     * keep their size), this much is left for the temperature and its lines (which grow with the font).
     */
    private const val WIDE_FIXED = 82f
    private const val WIDE_TEXT = 154f

    /** Vertical padding of the weather block and of a story row. */
    private const val BLOCK_PADDING = 16f
    private const val STORY_PADDING = 10f

    private const val SYMBOL_WIDE = 40f
    private const val SYMBOL_NARROW = 32f
    private const val TEMP_WIDE = 42f
    private const val TEMP_NARROW = 37f
    private const val PLACE_LINE = 20.5f
    private const val SUMMARY_LINE = 18.5f
    private const val WARNING_GAP = 4f
    private const val WARNING_LINE = 18.5f
    private const val NOTE_LINE = 18.5f
    private const val HEADLINE_LINE = 18.2f

    /** The source's line and the gap over it. */
    private const val SOURCE_LINE = 17.5f
    private const val DIVIDER = 1f
    private const val TOUCH_TARGET = 48f
    private const val EMPTY_PADDING = 16f
    private const val EMPTY_TITLE = 28f

    fun plan(content: WidgetContent, widthDp: Float, heightDp: Float, fontScale: Float): WidgetPlan {
        val scale = scale(fontScale)
        val room = heightDp - 2 * FRAME
        if (content.empty != null) return empty(room, scale)
        val wide = widthDp - 2 * FRAME - WIDE_FIXED >= WIDE_TEXT * scale
        val weather = content.weather

        // The narrow layout gives up its lines from the bottom when even the weather alone is too tall.
        var place = true
        var summary = weather != null && weather.summary.isNotEmpty()
        if (weather != null && !wide) {
            if (summary && header(false, true, true, scale) > room) summary = false
            if (header(false, true, summary, scale) > room) place = false
        }
        fun top(withSummary: Boolean): Float =
            if (weather != null) header(wide, place, withSummary, scale) else note(1, scale)

        val warning = content.warning != null && weather != null && top(summary) + warning(scale) <= room
        fun left(withSummary: Boolean): Float = room - top(withSummary) - (if (warning) warning(scale) else 0f)
        fun storiesIn(withSummary: Boolean, lines: Int): Int =
            (left(withSummary) / (story(lines, scale) + DIVIDER)).toInt().coerceIn(0, content.stories.size)

        // Narrow: a headline is worth more than the second weather line, and one headline of two
        // lines more than none of three.
        var lines = if (wide) HEADLINE_LINES else HEADLINE_LINES + 1
        val tradesSummary = !wide && summary
        if (!wide && storiesIn(summary, lines) == 0 && !(tradesSummary && storiesIn(false, lines) > 0)) lines = HEADLINE_LINES
        var stories = storiesIn(summary, lines)
        if (tradesSummary && storiesIn(false, lines) > stories) {
            summary = false
            stories = storiesIn(false, lines)
        }
        // The count stands (a further headline is worth more than a longer one); room that is
        // left after it lets a long headline run one line further.
        val roomy = stories > 0 && stories * (story(lines + 1, scale) + DIVIDER) <= left(summary)
        return WidgetPlan(
            wide = wide,
            place = place,
            summary = summary,
            warning = warning,
            stories = stories,
            headlineLines = if (roomy) lines + 1 else lines,
            storiesNote = content.storiesNote != null && left(summary) >= DIVIDER + note(2, scale),
        )
    }

    /** The height the rows of [plan] take with every line full, frame included: what [plan] keeps within the widget. */
    fun height(content: WidgetContent, plan: WidgetPlan, fontScale: Float): Float {
        val scale = scale(fontScale)
        if (content.empty != null) {
            return 2 * FRAME + EMPTY_PADDING + ((if (plan.emptyTitle) EMPTY_TITLE else 0f) + plan.emptyLines * NOTE_LINE) * scale
        }
        val top = if (content.weather != null) header(plan.wide, plan.place, plan.summary, scale) else note(1, scale)
        return 2 * FRAME + top +
            (if (plan.warning) warning(scale) else 0f) +
            plan.stories * (story(plan.headlineLines, scale) + DIVIDER) +
            (if (plan.storiesNote) DIVIDER + note(2, scale) else 0f)
    }

    private fun scale(fontScale: Float): Float = fontScale.coerceIn(0.8f, 2.5f)

    /** The empty state keeps its sentence and gives up the title first. */
    private fun empty(room: Float, scale: Float): WidgetPlan {
        val text = room - EMPTY_PADDING
        val title = text >= (EMPTY_TITLE + 3 * NOTE_LINE) * scale
        val lines = ((text - if (title) EMPTY_TITLE * scale else 0f) / (NOTE_LINE * scale)).toInt()
        return WidgetPlan(emptyTitle = title, emptyLines = lines.coerceIn(1, EMPTY_LINES))
    }

    /** The weather block: one row when [wide], else the temperature over its lines. */
    private fun header(wide: Boolean, place: Boolean, summary: Boolean, scale: Float): Float {
        val content = if (wide) {
            max(max(SYMBOL_WIDE, TEMP_WIDE * scale), (PLACE_LINE + if (summary) SUMMARY_LINE else 0f) * scale)
        } else {
            max(SYMBOL_NARROW, TEMP_NARROW * scale) +
                (if (place) PLACE_LINE * scale else 0f) +
                (if (summary) SUMMARY_LINE * scale else 0f)
        }
        return max(TOUCH_TARGET, BLOCK_PADDING + content)
    }

    private fun warning(scale: Float): Float = WARNING_GAP + WARNING_LINE * scale

    private fun note(lines: Int, scale: Float): Float = max(TOUCH_TARGET, BLOCK_PADDING + lines * NOTE_LINE * scale)

    private fun story(lines: Int, scale: Float): Float =
        max(TOUCH_TARGET, STORY_PADDING + (lines * HEADLINE_LINE + SOURCE_LINE) * scale)
}
