package com.cedrickgd.morgenbriefing.listen

import com.cedrickgd.morgenbriefing.data.local.ReadHistory
import com.cedrickgd.morgenbriefing.data.model.AppSettings
import com.cedrickgd.morgenbriefing.data.model.ArticleStatus
import com.cedrickgd.morgenbriefing.data.model.NewsEdition
import com.cedrickgd.morgenbriefing.data.model.NewsItem
import com.cedrickgd.morgenbriefing.data.model.TopicNews
import com.cedrickgd.morgenbriefing.data.model.WeatherCard
import com.cedrickgd.morgenbriefing.data.model.WeatherSnapshot
import com.cedrickgd.morgenbriefing.domain.SpokenWeather
import com.cedrickgd.morgenbriefing.i18n.BriefingStrings
import com.cedrickgd.morgenbriefing.notify.briefingStories
import com.cedrickgd.morgenbriefing.util.isOlderThan
import java.time.Duration
import java.time.ZonedDateTime

/*
 * "Briefing anhören": the weather and the top stories read back to back. What is read, in which
 * order and in which language is decided here, as pure values (unit-tested); ListenController
 * reads one stop after the other.
 */

/** The opening line and the weather, already in spoken sentences of one language. */
internal class BriefingIntro(
    /** What the players show while it is read ("Wetter in Leipzig"). */
    val title: String,
    /** The edition whose language the sentences are written in. */
    val edition: NewsEdition,
    val opening: String,
    val weather: List<String>,
)

/** One stop of the briefing: the opening with the weather, or one story. */
internal class BriefingStop(
    /** The story read here; null for the opening with the weather. */
    val story: NewsItem?,
    /** What the players show: the story's headline, or the intro's title. */
    val title: String,
    /** The edition whose language the text is written in; the voice follows it. */
    val edition: NewsEdition,
    val script: ListenScript,
)

/** The whole briefing, stop by stop. Empty when there is neither weather nor a story. */
internal class Briefing(val stops: List<BriefingStop>) {
    val isEmpty: Boolean get() = stops.isEmpty()

    /** The first stop is the opening with the weather. */
    val intro: Boolean get() = stops.firstOrNull()?.let { it.story == null } ?: false

    val stories: List<NewsItem> get() = stops.mapNotNull { it.story }

    /** Everything the voice says, in order (the pause between two stops is the player's). */
    val parts: List<SpeechPart> get() = stops.flatMap { it.script.parts }

    fun position(index: Int): BriefingPosition = BriefingPosition(index, stops.size, intro)

    /** What follows once stop [index] was read to its end. */
    fun after(index: Int): BriefingStep =
        BriefingStep(read = stops.getOrNull(index)?.story, next = position(index).next()?.index)

    companion object {
        val EMPTY = Briefing(emptyList())
    }
}

/**
 * The end of a stop: [read] is the story that now counts as read (null after the opening with
 * the weather), [next] the stop to go on with after the silence (null: the briefing is over).
 */
internal class BriefingStep(val read: NewsItem?, val next: Int?)

/** Builds the briefing's script: weather and stories in, ordered stops out. Pure. */
internal object BriefingScript {
    /** The briefing reads at most this many stories. */
    const val MAX_STORIES = 8

    /** Silence between two stops; nothing is said there. */
    const val PAUSE_BETWEEN_MS = 900L

    private const val PAUSE_OPENING_MS = 500
    private const val PAUSE_SENTENCE_MS = 350

    /**
     * The opening line and the weather first (left out without weather: the briefing then starts
     * with the stories), then every story with its headline and its teaser, in its own language
     * ([editionOf], as "Zuhören" picks the voice of an article). At most [MAX_STORIES] stories.
     */
    fun build(
        intro: BriefingIntro?,
        stories: List<NewsItem>,
        editionOf: (NewsItem) -> NewsEdition,
        maxLength: Int = ListenScript.DEFAULT_MAX_LENGTH,
    ): Briefing {
        val stops = ArrayList<BriefingStop>()
        if (intro != null && intro.weather.isNotEmpty()) {
            val lines = listOf(SpeechPart(intro.opening, PAUSE_OPENING_MS)) + intro.weather.map { SpeechPart(it, PAUSE_SENTENCE_MS) }
            val script = ListenScript.spoken(lines, maxLength)
            if (!script.isEmpty) stops += BriefingStop(story = null, title = intro.title, edition = intro.edition, script = script)
        }
        for (story in stories.take(MAX_STORIES)) {
            val script = storyScript(story, maxLength)
            if (!script.isEmpty) stops += BriefingStop(story, title = cleanForSpeech(story.headline), edition = editionOf(story), script = script)
        }
        return Briefing(stops)
    }

    /** The headline, a breath, the teaser. No source and no word of the briefing's own. */
    private fun storyScript(story: NewsItem, maxLength: Int): ListenScript {
        val headline = cleanForSpeech(story.headline)
        if (headline.isEmpty()) return ListenScript(emptyList())
        val lines = listOfNotNull(
            SpeechPart(headline, ListenScript.PAUSE_HEADLINE_MS),
            teaserAfter(headline, cleanForSpeech(story.summary))?.let { SpeechPart(it) },
        )
        return ListenScript.spoken(lines, maxLength)
    }

    /**
     * The teaser as read after [headline]: null when it only says the headline again, and
     * without the headline when it starts with it (feeds that repeat the title in the summary).
     */
    internal fun teaserAfter(headline: String, teaser: String): String? {
        if (teaser.isEmpty() || letters(teaser) == letters(headline)) return null
        if (teaser.startsWith(headline, ignoreCase = true)) {
            return teaser.substring(headline.length).trimStart { !it.isLetterOrDigit() }.takeIf { it.isNotEmpty() }
        }
        return teaser
    }

    private fun letters(text: String): String = text.filter { it.isLetterOrDigit() }.lowercase()
}

/** Puts the briefing together from what the app already holds; nothing is fetched. Pure. */
internal object BriefingContent {
    /** Weather fetched longer ago is not read out as the weather of this moment. */
    val WEATHER_MAX_AGE: Duration = Duration.ofHours(3)

    /**
     * @param weather the snapshot "Heute" shows, null when there is none.
     * @param news the topics' stories as the feed holds them.
     * @param history hidden stories are never read; read ones are passed over with "Gelesene Artikel ausblenden".
     * @param status what is known about an article's full text: with "nur vollständige Artikel"
     *   only stories already verified complete are read (the briefing checks none itself).
     */
    fun build(
        weather: WeatherSnapshot?,
        news: Map<String, TopicNews>,
        settings: AppSettings,
        history: ReadHistory,
        status: (String) -> ArticleStatus,
        now: ZonedDateTime,
        maxLength: Int = ListenScript.DEFAULT_MAX_LENGTH,
    ): Briefing {
        val lang = ListenLanguages.briefingLanguage(settings.language, settings.listen.language)
        val intro = weather
            ?.takeIf { !isOlderThan(it.fetchedAt, now.toInstant(), WEATHER_MAX_AGE) }
            ?.let { snapshot ->
                BriefingIntro(
                    title = BriefingStrings.of(lang).weatherTitle(snapshot.home.place.name),
                    edition = ListenLanguages.editionFor(lang, settings.edition),
                    opening = SpokenWeather.opening(now.toLocalDate(), lang),
                    weather = SpokenWeather.sentences(snapshot, lang, clothingTip = WeatherCard.CLOTHING in settings.weatherCards),
                )
            }
        val stories = briefingStories(news, settings, BriefingScript.MAX_STORIES) { item ->
            !history.isHidden(item) &&
                !(settings.hideRead && history.isRead(item)) &&
                (!settings.readableOnly || status(item.id) == ArticleStatus.READABLE)
        }
        return BriefingScript.build(intro, stories, editionOf = { ListenLanguages.editionOf(it, settings, settings.edition) }, maxLength = maxLength)
    }
}
