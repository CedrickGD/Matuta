package com.cedrickgd.morgenbriefing.listen

import com.cedrickgd.morgenbriefing.data.model.ListenSettings

/** The two kinds of voice the app reads with. */
enum class VoiceKind {
    /** Microsoft's online voices: the most natural, need the internet. */
    ONLINE,

    /** The phone's own text-to-speech engine. */
    PHONE,
}

/** One way to read a language aloud. */
sealed interface VoiceRoute {
    val kind: VoiceKind

    data class Online(val voice: OnlineVoice) : VoiceRoute {
        override val kind get() = VoiceKind.ONLINE
    }

    /** The phone's engine with [voiceName], or with the voice it picks itself (null, see [VoiceChoice]). */
    data class Phone(val voiceName: String?) : VoiceRoute {
        override val kind get() = VoiceKind.PHONE
    }
}

/** What reads a language right now, and what takes over when that does not work. */
data class VoicePlan(
    /** In order: the first one reads; when it fails, the next one continues. Never empty, always ends with the phone. */
    val routes: List<VoiceRoute>,
    /** An online voice should read (chosen, or "Automatisch" with online voices allowed) but cannot right now. */
    val onlineMissed: Boolean,
) {
    val first: VoiceRoute get() = routes.first()
}

/** What the phone can do at this moment. */
data class VoiceMeans(
    /** There is a connection, and the service did not just fail. */
    val online: Boolean,
)

/**
 * Decides which voice reads a language. Pure.
 *
 * * "Automatisch" (nothing chosen): online when allowed and reachable, else the phone's own voice.
 * * A chosen online voice reads while it can be reached; else the phone's own voice reads.
 * * A chosen voice of the phone reads alone.
 * * "Nur offline" ([ListenSettings.offlineOnly]) takes every online voice out, also a chosen one.
 *   The phone's engine then reads only with a voice that works without the network ([VoiceChoice]).
 * * A voice an earlier version stored on the phone ([RetiredVoices]) counts as nothing chosen.
 */
internal object VoiceRoutes {
    fun plan(language: String, settings: ListenSettings, means: VoiceMeans, country: String? = null): VoicePlan {
        val stored = settings.voiceFor(language)?.takeUnless(RetiredVoices::isRetired)
        val onlineName = OnlineVoiceIds.nameOf(stored)
        val phoneName = stored?.takeIf { onlineName == null }

        val wantedOnline: OnlineVoice? = when {
            settings.offlineOnly -> null
            onlineName != null -> OnlineVoiceCatalog.find(language, onlineName)
            stored == null -> OnlineVoiceCatalog.default(language, settings.voicePreference.gender, country)
            else -> null
        }
        val routes = buildList {
            if (wantedOnline != null && means.online) add(VoiceRoute.Online(wantedOnline))
            add(VoiceRoute.Phone(phoneName))
        }
        return VoicePlan(routes, onlineMissed = wantedOnline != null && !means.online)
    }
}
