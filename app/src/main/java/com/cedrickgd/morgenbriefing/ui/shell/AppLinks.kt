package com.cedrickgd.morgenbriefing.ui.shell

/**
 * Intent extras that notifications and the home-screen widget put on the launch intent so
 * MainActivity can open the right page of the pager, or one story (handled in the shell).
 */
object AppLinks {
    const val EXTRA_OPEN_PAGE = "com.cedrickgd.morgenbriefing.OPEN_PAGE"
    const val PAGE_TODAY = "today"
    const val PAGE_SETTINGS = "settings"

    /** The id of the story to open (a headline on the widget), and the topic it stands under. */
    const val EXTRA_OPEN_STORY = "com.cedrickgd.morgenbriefing.OPEN_STORY"
    const val EXTRA_OPEN_STORY_TOPIC = "com.cedrickgd.morgenbriefing.OPEN_STORY_TOPIC"
}
