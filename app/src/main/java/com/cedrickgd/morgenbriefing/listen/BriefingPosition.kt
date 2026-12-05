package com.cedrickgd.morgenbriefing.listen

/**
 * Where the briefing is: at stop [index] of [size]. With [intro] the first stop is the opening
 * with the weather and the stories follow; without it every stop is a story. Pure, unit-tested.
 */
data class BriefingPosition(val index: Int, val size: Int, val intro: Boolean) {
    /** How many stories the briefing reads. */
    val stories: Int get() = if (intro) size - 1 else size

    /** The story being read, counted from 1; 0 while the opening and the weather are read. */
    val story: Int get() = if (intro) index else index + 1

    /** A stop follows this one. */
    val hasNext: Boolean get() = index < size - 1

    /** The stop after this one; null at the last one, where the briefing ends. */
    fun next(): BriefingPosition? = if (hasNext) copy(index = index + 1) else null

    /** The stop before this one; the first stop stays where it is (it is read from its start again). */
    fun previous(): BriefingPosition = copy(index = (index - 1).coerceAtLeast(0))
}
