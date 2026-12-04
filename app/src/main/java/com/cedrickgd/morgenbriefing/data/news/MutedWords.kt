package com.cedrickgd.morgenbriefing.data.news

import com.cedrickgd.morgenbriefing.data.model.NewsItem

/**
 * The words the reader muted ("Stummgeschaltete Wörter"): a story whose headline or teaser holds
 * one of them stays out of the feed, the discover lists, the search suggestions and the morning
 * notification. Pure, unit-tested.
 *
 * - A word is kept as typed (trimmed, single spaces): [MIN_LENGTH] to [MAX_LENGTH] characters, at
 *   most [MAX_WORDS] of them, each once ([check]). "Heidi Klum" is one word of the list.
 * - Text is compared folded ([SearchQuery.fold]): case and accents do not count, "ß" is "ss",
 *   punctuation and line breaks are single spaces. "Muller" finds "Müller".
 * - A word of [INSIDE_FROM] characters or more is found anywhere inside a word: "Fußball" also
 *   hides "Frauenfußball" and "Fußballspiel". A shorter one only as a whole word: "FC" does not
 *   hide "Effect".
 * - A phrase is found as a phrase, its words in a row. Its first and its last word follow the
 *   rule above on their outer side: "Heidi Klum" hides "Heidi Klums Show", "FC Bayern" does not
 *   hide "BFC Bayern".
 *
 * Every word is folded once, when the list is read ([of]); a story's text once per check.
 */
class MutedWords private constructor(
    /**
     * One folded word per entry, with a space where it must end at a word's edge: " fc " (whole
     * word), "fussball" (anywhere), " fc bayern" (a phrase that starts a word).
     */
    private val needles: List<String>,
) {
    /** Nothing is muted: every check is a no-op. */
    val isEmpty: Boolean get() = needles.isEmpty()

    /** True when [item]'s headline or teaser holds a muted word. */
    fun hides(item: NewsItem): Boolean = needles.isNotEmpty() && (hides(item.headline) || hides(item.summary))

    /** True when [text] (a headline, a search suggestion) holds a muted word. */
    fun hides(text: String): Boolean {
        if (needles.isEmpty() || text.isBlank()) return false
        val folded = SearchQuery.fold(text)
        if (folded.isEmpty()) return false
        val words = " $folded "
        return needles.any { it in words }
    }

    /** The same words in the same order mute the same stories: no rebuild of the feed for nothing. */
    override fun equals(other: Any?): Boolean = other is MutedWords && other.needles == needles

    override fun hashCode(): Int = needles.hashCode()

    override fun toString(): String = "MutedWords(${needles.size})"

    /** What [check] says about a word the reader wants to add. */
    sealed interface Entry {
        /** The word goes on the list, as [word] (trimmed, single spaces). */
        data class Accepted(val word: String) : Entry

        /** Fewer than [MIN_LENGTH] letters or digits. */
        data object TooShort : Entry

        /** More than [MAX_LENGTH] characters. */
        data object TooLong : Entry

        /** The list has it already, written [existing] ("Fussball" next to "Fußball"). */
        data class Duplicate(val existing: String) : Entry

        /** The list holds [MAX_WORDS] words. */
        data object ListFull : Entry
    }

    companion object {
        const val MIN_LENGTH = 2
        const val MAX_LENGTH = 40
        const val MAX_WORDS = 50

        /** Words of this many characters or more are found inside longer words. */
        const val INSIDE_FROM = 4

        val NONE = MutedWords(emptyList())

        /** The matcher for [words] as the settings hold them; what [check] would not accept is left out. */
        fun of(words: List<String>): MutedWords {
            if (words.isEmpty()) return NONE
            val needles = sanitize(words).map(::needleOf)
            return if (needles.isEmpty()) NONE else MutedWords(needles)
        }

        /** [input] as it is stored: trimmed, with single spaces. */
        fun clean(input: String): String = input.trim().replace(WHITESPACE, " ")

        /** What two spellings of the same word share: "Fußball", "FUSSBALL" and "fussball" are one word. */
        fun key(word: String): String = SearchQuery.fold(word)

        /** Whether [input] can join [words], and if not, why. */
        fun check(input: String, words: List<String>): Entry {
            val word = clean(input)
            val key = key(word)
            return when {
                // "C#" or "!!" fold to less than a word: such an entry would match half the feed or nothing.
                word.length < MIN_LENGTH || key.length < MIN_LENGTH -> Entry.TooShort
                word.length > MAX_LENGTH -> Entry.TooLong
                else -> {
                    val existing = words.firstOrNull { key(it) == key }
                    when {
                        existing != null -> Entry.Duplicate(existing)
                        words.size >= MAX_WORDS -> Entry.ListFull
                        else -> Entry.Accepted(word)
                    }
                }
            }
        }

        /** [words] with [input] at the end when [check] accepts it; [words] itself otherwise. */
        fun add(words: List<String>, input: String): List<String> =
            (check(input, words) as? Entry.Accepted)?.let { words + it.word } ?: words

        /** [words] without [word] (any spelling of it). */
        fun remove(words: List<String>, word: String): List<String> {
            val key = key(word)
            return words.filterNot { key(it) == key }
        }

        /** A stored list as the rules allow it: cleaned, without what is too short or too long, each word once, [MAX_WORDS] at most. */
        fun sanitize(stored: List<String>): List<String> {
            val seen = HashSet<String>()
            val kept = ArrayList<String>(minOf(stored.size, MAX_WORDS))
            for (raw in stored) {
                if (kept.size == MAX_WORDS) break
                val word = clean(raw)
                val key = key(word)
                if (word.length !in MIN_LENGTH..MAX_LENGTH || key.length < MIN_LENGTH) continue
                if (seen.add(key)) kept += word
            }
            return kept
        }

        private fun needleOf(word: String): String {
            // "ß" is compared as "ss" but counts as the one character the reader typed: "Fuß" is a short word.
            val typed = SearchQuery.fold(word.replace('ß', 's').replace('ẞ', 's')).split(' ')
            val startsInside = typed.first().length >= INSIDE_FROM
            val endsInside = typed.last().length >= INSIDE_FROM
            return (if (startsInside) "" else " ") + key(word) + (if (endsInside) "" else " ")
        }

        private val WHITESPACE = Regex("\\s+")
    }
}
