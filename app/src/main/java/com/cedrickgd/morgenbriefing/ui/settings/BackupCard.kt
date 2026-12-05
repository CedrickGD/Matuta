package com.cedrickgd.morgenbriefing.ui.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.FileOpen
import androidx.compose.material.icons.rounded.SaveAlt
import androidx.compose.material.icons.rounded.SettingsBackupRestore
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.cedrickgd.morgenbriefing.data.backup.BackupPlan
import com.cedrickgd.morgenbriefing.i18n.AppLanguage
import com.cedrickgd.morgenbriefing.i18n.LocalAppLanguage
import com.cedrickgd.morgenbriefing.i18n.backupStrings
import com.cedrickgd.morgenbriefing.i18n.commonStrings
import com.cedrickgd.morgenbriefing.ui.glass.GlassCard
import java.text.NumberFormat
import java.time.OffsetDateTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle

/**
 * Settings → "Über & Updates" → "Sicherung": the setup as one file and back. Built like the update
 * card above it (badge, overline, a title that says what is happening, pills); the title becomes
 * the progress line while a file is written or read.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun BackupCard(
    work: BackupWork,
    onSave: () -> Unit,
    onLoad: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = MaterialTheme.colorScheme
    val strings = backupStrings()
    val busy = work != BackupWork.IDLE
    GlassCard(modifier.fillMaxWidth(), contentPadding = SettingsCardPadding) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconBadge(Icons.Rounded.SettingsBackupRestore, tint = colors.secondary)
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Overline(strings.overline)
                Text(
                    text = when (work) {
                        BackupWork.IDLE -> strings.title
                        BackupWork.SAVING -> strings.saving
                        BackupWork.READING -> strings.reading
                        BackupWork.RESTORING -> strings.restoring
                    },
                    style = MaterialTheme.typography.titleMedium,
                    color = colors.onSurface,
                    modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
                )
            }
            if (busy) {
                Spacer(Modifier.width(8.dp))
                CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.dp)
            }
        }
        Text(
            text = strings.intro,
            style = MaterialTheme.typography.bodySmall,
            color = colors.onSurfaceVariant,
            modifier = Modifier.padding(top = 8.dp),
        )
        FlowRow(
            modifier = Modifier.padding(top = 12.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            GlassPillButton(text = strings.save, onClick = onSave, icon = Icons.Rounded.SaveAlt, style = PillStyle.Filled, enabled = !busy, maxLines = 2)
            GlassPillButton(text = strings.load, onClick = onLoad, icon = Icons.Rounded.FileOpen, enabled = !busy, maxLines = 2)
        }
    }
}

/**
 * Before a backup replaces anything: when and by which version the file was written, what it
 * holds (home place, topics, places, favourites, muted words), what of it is invalid, and that
 * the setup on this phone is replaced. Only "Ersetzen" loads it.
 */
@Composable
internal fun BackupPreviewDialog(plan: BackupPlan, onConfirm: () -> Unit, onDismiss: () -> Unit) {
    val strings = backupStrings()
    val colors = MaterialTheme.colorScheme
    val lang = LocalAppLanguage.current
    val written = remember(plan, lang) {
        strings.written(plan.exportedAt?.let { BackupDates.format(it, lang) }, plan.appVersion?.removeSuffix("-debug"))
    }
    val facts = remember(plan, lang) {
        val numbers = NumberFormat.getIntegerInstance(lang.locale)
        listOfNotNull(
            plan.home?.let { strings.home to it },
            plan.topics?.let { strings.topics to numbers.format(it) },
            plan.places?.let { strings.places to numbers.format(it) },
            plan.favoriteCount?.let { strings.favorites to numbers.format(it) },
            plan.mutedWords?.let { strings.mutedWords to numbers.format(it) },
        )
    }
    GlassDialog(
        onDismissRequest = onDismiss,
        title = strings.previewTitle,
        icon = Icons.Rounded.SettingsBackupRestore,
        buttons = {
            DialogButton(commonStrings().cancel, onDismiss)
            DialogButton(strings.replace, onConfirm, enabled = !plan.isEmpty)
        },
    ) {
        Text(written, style = MaterialTheme.typography.bodyMedium, color = colors.onSurfaceVariant)
        if (facts.isNotEmpty()) {
            Column(
                Modifier
                    .padding(top = 14.dp)
                    .fillMaxWidth()
                    .lamina(RoundedCornerShape(16.dp))
                    .padding(horizontal = 14.dp, vertical = 2.dp),
            ) {
                facts.forEachIndexed { index, (label, value) ->
                    if (index > 0) RowDivider()
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 44.dp)
                            .padding(vertical = 6.dp)
                            .semantics(mergeDescendants = true) { },
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(label, style = MaterialTheme.typography.bodyMedium, color = colors.onSurfaceVariant, modifier = Modifier.weight(1f))
                        Spacer(Modifier.width(12.dp))
                        Text(
                            text = value,
                            style = MaterialTheme.typography.titleSmall,
                            color = colors.onSurface,
                            textAlign = TextAlign.End,
                            modifier = Modifier.widthIn(max = 180.dp),
                        )
                    }
                }
            }
        }
        if (plan.rejected.isNotEmpty()) {
            val attention = StatusPalette.attention()
            Row(
                modifier = Modifier
                    .padding(top = 14.dp)
                    .semantics(mergeDescendants = true) { },
                verticalAlignment = Alignment.Top,
            ) {
                Icon(Icons.Rounded.ErrorOutline, contentDescription = null, tint = attention, modifier = Modifier.size(20.dp))
                Spacer(Modifier.width(8.dp))
                Text(
                    text = strings.invalid(plan.rejected.size, BackupNames.list(plan.rejected)),
                    style = MaterialTheme.typography.bodyMedium,
                    color = attention,
                )
            }
        }
        Text(
            text = if (plan.isEmpty) strings.nothingToLoad else strings.replaces,
            style = MaterialTheme.typography.bodyMedium,
            color = colors.onSurface,
            modifier = Modifier.padding(top = 14.dp),
        )
    }
}

/** When a backup was written, in the phone's time zone and the interface language: "5. Dezember 2026, 14:02". */
internal object BackupDates {
    fun format(at: OffsetDateTime, lang: AppLanguage, zone: ZoneId = ZoneId.systemDefault()): String {
        val local = at.atZoneSameInstant(zone)
        // Date and time apart: the combined pattern runs them together in German ("2026 22:16").
        val date = local.format(DateTimeFormatter.ofLocalizedDate(FormatStyle.LONG).withLocale(lang.locale))
        val time = local.format(DateTimeFormatter.ofLocalizedTime(FormatStyle.SHORT).withLocale(lang.locale))
        return "$date, $time"
    }
}
