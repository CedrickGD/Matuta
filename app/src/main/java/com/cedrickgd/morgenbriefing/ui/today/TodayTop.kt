package com.cedrickgd.morgenbriefing.ui.today

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.unit.dp
import com.cedrickgd.morgenbriefing.domain.Fmt
import com.cedrickgd.morgenbriefing.i18n.LocalAppLanguage
import com.cedrickgd.morgenbriefing.i18n.briefingStrings
import com.cedrickgd.morgenbriefing.ui.components.entrance
import com.cedrickgd.morgenbriefing.ui.components.headerOverlineColor
import com.cedrickgd.morgenbriefing.ui.components.pressScale
import com.cedrickgd.morgenbriefing.ui.components.rememberEntrance
import com.cedrickgd.morgenbriefing.ui.news.BriefingNow
import com.cedrickgd.morgenbriefing.ui.theme.OverlineLetterSpacing
import com.cedrickgd.morgenbriefing.ui.theme.rememberReduceMotion
import java.time.LocalDate

/**
 * The head of "Heute" (docs/DESIGN.md §4/§7), directly on the sky: the date overline and the
 * greeting in serif, and beside them the page's one button, "Briefing anhören" ([onBriefing]).
 * It is the first thing on screen however far the weather below is unfolded. Search and topics
 * live in the feed bar below the weather. Fades and slides in once.
 *
 * @param briefing the briefing being read or paused right now, null when none is loaded.
 */
@Composable
internal fun TodayTop(
    date: LocalDate,
    greeting: String,
    modifier: Modifier = Modifier,
    briefing: BriefingNow? = null,
    onBriefing: (() -> Unit)? = null,
) {
    val colors = MaterialTheme.colorScheme
    val typography = MaterialTheme.typography
    val language = LocalAppLanguage.current
    val entrance = rememberEntrance(durationMillis = 640)

    Row(modifier.entrance(entrance, distance = 20.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(
                text = Fmt.dateLine(date, language),
                style = typography.labelMedium.copy(letterSpacing = OverlineLetterSpacing),
                color = headerOverlineColor(colors.onSurfaceVariant, colors.onSurface),
            )
            if (greeting.isNotBlank()) {
                Spacer(Modifier.height(4.dp))
                Text(
                    text = greeting,
                    style = typography.headlineSmall,
                    color = colors.onSurface,
                    modifier = Modifier.semantics { heading() },
                )
            }
        }
        if (onBriefing != null) {
            Spacer(Modifier.width(12.dp))
            BriefingButton(now = briefing, onClick = onBriefing)
        }
    }
}

/**
 * "Briefing anhören": one tap reads the weather and the top stories back to back. A filled
 * accent circle, the look of the mini player's badge that takes over once it reads. Play while
 * nothing of the briefing is loaded or it is paused, pause while it is read; TalkBack also hears
 * which story it is at. The icons swap with a short fade, at once with "Animationen entfernen".
 */
@Composable
private fun BriefingButton(now: BriefingNow?, onClick: () -> Unit) {
    val strings = briefingStrings()
    val colors = MaterialTheme.colorScheme
    val reduceMotion = rememberReduceMotion()
    val interaction = remember { MutableInteractionSource() }
    val reading = now != null && !now.paused
    val label = when {
        now == null -> strings.play
        now.paused -> strings.resume
        else -> strings.pause
    }
    val where = now?.takeIf { it.story > 0 }?.let { strings.storyOf(it.story, it.stories) }
    Box(
        modifier = Modifier
            .size(48.dp)
            .then(if (reduceMotion) Modifier else Modifier.pressScale(interaction, pressedScale = 0.92f))
            .clip(CircleShape)
            .background(colors.primary)
            .clickable(
                interactionSource = interaction,
                indication = ripple(),
                role = Role.Button,
                onClickLabel = label,
                onClick = onClick,
            )
            .semantics {
                contentDescription = label
                if (where != null) stateDescription = where
            },
        contentAlignment = Alignment.Center,
    ) {
        AnimatedContent(
            targetState = reading,
            transitionSpec = {
                if (reduceMotion) {
                    EnterTransition.None togetherWith ExitTransition.None
                } else {
                    (fadeIn(tween(160)) + scaleIn(tween(160), initialScale = 0.8f)) togetherWith fadeOut(tween(100))
                }
            },
            label = "briefingButton",
        ) { pause ->
            Icon(
                imageVector = if (pause) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                contentDescription = null,
                tint = colors.onPrimary,
                modifier = Modifier.size(26.dp),
            )
        }
    }
}
