package com.cedrickgd.morgenbriefing.ui.components

import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.cedrickgd.morgenbriefing.data.model.AlertSeverity
import com.cedrickgd.morgenbriefing.data.model.OfficialAlert
import com.cedrickgd.morgenbriefing.domain.OfficialWarnings
import com.cedrickgd.morgenbriefing.i18n.LocalAppLanguage
import com.cedrickgd.morgenbriefing.i18n.alertStrings
import com.cedrickgd.morgenbriefing.ui.glass.GlassLevel
import com.cedrickgd.morgenbriefing.ui.glass.GlassShapes
import com.cedrickgd.morgenbriefing.ui.glass.glass
import com.cedrickgd.morgenbriefing.ui.glass.glassTint
import com.cedrickgd.morgenbriefing.ui.glass.isGlassDark
import com.cedrickgd.morgenbriefing.util.parseInstantOrNull
import java.time.ZonedDateTime

/** How much of the level's colour the glass of a warning takes on. */
private const val LEVEL_TINT = 0.16f

/**
 * The colour of a warning level as the DWD paints its map: yellow, orange, red, violet. They are
 * the upper four colours of the UV scale ([ScaleDark], [ScaleLight]), so the card keeps one palette.
 */
@Composable
internal fun severityColor(severity: AlertSeverity): Color =
    (if (isGlassDark()) ScaleDark else ScaleLight)[severity.level]

/**
 * The warnings of the Deutscher Wetterdienst that stand right now ([alerts], strongest first),
 * one glass tile each: what is warned of, the level in words and as a meter, and for how long.
 * A tap opens the DWD's own text under it. Renders nothing for an empty list.
 *
 * [fetchedAt] is when the app last asked (shown in the open warning), [now] the running minute.
 */
@Composable
fun OfficialWarningCards(alerts: List<OfficialAlert>, fetchedAt: String, now: ZonedDateTime, modifier: Modifier = Modifier) {
    if (alerts.isEmpty()) return
    Column(modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        for (alert in alerts) {
            key(alert.id) { OfficialWarningCard(alert, fetchedAt, now) }
        }
    }
}

@Composable
private fun OfficialWarningCard(alert: OfficialAlert, fetchedAt: String, now: ZonedDateTime) {
    val colors = MaterialTheme.colorScheme
    val typography = MaterialTheme.typography
    val language = LocalAppLanguage.current
    val strings = alertStrings()
    val still = motionDisabled()
    val levelColor = severityColor(alert.severity)
    val event = remember(alert, language) { OfficialWarnings.event(alert, language) }
    val validity = remember(alert, now, language) { OfficialWarnings.validity(alert, now, language) }
    val levels = AlertSeverity.entries.size
    var open by rememberSaveable(alert.id) { mutableStateOf(false) }
    val turn by animateFloatAsState(
        targetValue = if (open) 180f else 0f,
        animationSpec = if (still) snap() else tween(220, easing = Emphasized),
        label = "warning-chevron",
    )

    Column(
        Modifier
            .fillMaxWidth()
            .glass(shape = GlassShapes.tile, level = GlassLevel.Regular, tint = lerp(glassTint(), levelColor, LEVEL_TINT))
            .then(if (still) Modifier else Modifier.animateContentSize(tween(260, easing = Emphasized))),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clickable(role = Role.Button, onClickLabel = if (open) strings.close else strings.read) { open = !open }
                .padding(start = 16.dp, end = 12.dp, top = 14.dp, bottom = 14.dp),
            verticalAlignment = Alignment.Top,
        ) {
            Icon(
                imageVector = Icons.Rounded.WarningAmber,
                contentDescription = null,
                tint = levelColor,
                modifier = Modifier.padding(top = 2.dp).size(24.dp),
            )
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(strings.official, style = typography.labelMedium, color = colors.onSurfaceVariant)
                Text(
                    text = event,
                    style = typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                    color = colors.onSurface,
                )
                Spacer(Modifier.height(6.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    LevelMeter(filled = alert.severity.level, of = levels, color = levelColor)
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = "${strings.level(alert.severity.level, levels)} · ${strings.severity(alert.severity)}",
                        style = typography.labelMedium,
                        color = colors.onSurface,
                    )
                }
                Spacer(Modifier.height(2.dp))
                Text(validity, style = typography.bodySmall, color = colors.onSurfaceVariant)
            }
            Spacer(Modifier.width(8.dp))
            Icon(
                imageVector = Icons.Rounded.ExpandMore,
                contentDescription = null,
                tint = colors.onSurfaceVariant,
                modifier = Modifier.padding(top = 2.dp).size(24.dp).rotate(turn),
            )
        }
        if (open) WarningText(alert, fetchedAt, now)
    }
}

/** The open part: what the DWD expects, what it advises, and where and when the app read it. */
@Composable
private fun WarningText(alert: OfficialAlert, fetchedAt: String, now: ZonedDateTime) {
    val colors = MaterialTheme.colorScheme
    val typography = MaterialTheme.typography
    val language = LocalAppLanguage.current
    val strings = alertStrings()
    val description = remember(alert, language) { OfficialWarnings.description(alert, language) }
    val instruction = remember(alert, language) { OfficialWarnings.instruction(alert, language) }
    val asked = remember(fetchedAt, now.zone) { parseInstantOrNull(fetchedAt)?.let { OfficialWarnings.clock(it, now) } }
    Column(Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, bottom = 16.dp)) {
        Spacer(Modifier.fillMaxWidth().height(1.dp).background(colors.onSurface.copy(alpha = 0.10f)))
        Spacer(Modifier.height(12.dp))
        if (description.isNotEmpty()) {
            Text(description, style = typography.bodyMedium, color = colors.onSurface)
            Spacer(Modifier.height(12.dp))
        }
        if (instruction.isNotEmpty()) {
            Text(strings.whatToDo, style = typography.labelLarge.copy(fontWeight = FontWeight.SemiBold), color = colors.onSurface)
            Spacer(Modifier.height(2.dp))
            Text(instruction, style = typography.bodyMedium, color = colors.onSurface)
            Spacer(Modifier.height(12.dp))
        }
        Text(
            text = if (asked == null) strings.source else "${strings.source} · ${strings.asOf(asked)}",
            style = typography.bodySmall,
            color = colors.onSurfaceVariant,
        )
        strings.languageNote?.let { note ->
            Text(note, style = typography.bodySmall, color = colors.onSurfaceVariant)
        }
    }
}

private val MeterStep = 12.dp
private val MeterGap = 3.dp
private val MeterThickness = 6.dp

/**
 * A level as [of] short steps with the first [filled] in [color]: the warning level of the DWD,
 * the load of a pollen species. Decoration beside the words that say the same.
 */
@Composable
internal fun LevelMeter(filled: Int, of: Int, color: Color, modifier: Modifier = Modifier, step: Dp = MeterStep) {
    val rest = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.14f)
    Spacer(
        modifier
            .size(width = step * of + MeterGap * (of - 1), height = MeterThickness)
            .drawBehind {
                val width = step.toPx()
                val gap = MeterGap.toPx()
                for (i in 0 until of) {
                    drawRoundRect(
                        color = if (i < filled) color else rest,
                        topLeft = Offset(i * (width + gap), 0f),
                        size = Size(width, size.height),
                        cornerRadius = CornerRadius(size.height / 2f),
                    )
                }
            },
    )
}
