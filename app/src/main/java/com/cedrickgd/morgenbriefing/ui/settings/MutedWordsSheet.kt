package com.cedrickgd.morgenbriefing.ui.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.error
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.cedrickgd.morgenbriefing.data.news.MutedWords
import com.cedrickgd.morgenbriefing.i18n.SettingsStrings
import com.cedrickgd.morgenbriefing.i18n.commonStrings
import com.cedrickgd.morgenbriefing.i18n.settingsStrings
import com.cedrickgd.morgenbriefing.i18n.sourcesStrings
import com.cedrickgd.morgenbriefing.ui.components.GlassSheet
import com.cedrickgd.morgenbriefing.ui.glass.GlassShapes
import com.cedrickgd.morgenbriefing.ui.glass.isGlassDark

/** What the field takes before it stops: room to see that an entry is too long, not a paste of a whole article. */
private const val MAX_TYPED = MutedWords.MAX_LENGTH * 2

/**
 * "Stummgeschaltete Wörter" as a glass sheet: one sentence on what the list does, the field to
 * add a word (why an entry is not taken stands under the field, [MutedWords.check]) and the words
 * the reader muted, newest first, each with its remove button. Empty: the sentence and the field.
 *
 * @param words the stored list, oldest first ([com.cedrickgd.morgenbriefing.data.model.AppSettings.mutedWords]).
 */
@Composable
internal fun MutedWordsSheet(words: List<String>, onAdd: (String) -> Unit, onRemove: (String) -> Unit, onDismiss: () -> Unit) {
    val strings = settingsStrings()
    val colors = MaterialTheme.colorScheme
    val focusRequester = remember { FocusRequester() }
    var input by rememberSaveable { mutableStateOf("") }
    // Why the last entry was not taken; gone as soon as the reader types on.
    var rejected by remember { mutableStateOf<MutedWords.Entry?>(null) }

    val full = words.size >= MutedWords.MAX_WORDS
    // Too long shows while typing, the rest when the reader asks to add the word.
    val tooLong = MutedWords.clean(input).length > MutedWords.MAX_LENGTH
    val problem = when {
        full -> null
        tooLong -> strings.rejection(MutedWords.Entry.TooLong)
        // "Steht schon auf der Liste" stops being true when the reader takes that word off the list.
        else -> strings.rejection(rejected.takeUnless { it is MutedWords.Entry.Duplicate && it.existing !in words })
    }

    fun submit() {
        if (input.isBlank() || full) return
        when (val entry = MutedWords.check(input, words)) {
            is MutedWords.Entry.Accepted -> {
                onAdd(entry.word)
                input = ""
                rejected = null
            }
            else -> rejected = entry
        }
    }

    GlassSheet(onDismissRequest = onDismiss) {
        Column(
            Modifier
                .fillMaxWidth()
                .imePadding()
                .verticalScroll(rememberScrollState())
                // Text and fields stand free here (no cards): a little inside the gutter.
                .padding(horizontal = SettingsGutter + 4.dp)
                .padding(bottom = 8.dp),
        ) {
            Overline(strings.inTheFeed)
            Spacer(Modifier.height(4.dp))
            Text(
                text = strings.mutedWordsTitle,
                style = MaterialTheme.typography.headlineSmall,
                color = colors.onSurface,
                modifier = Modifier.semantics { heading() },
            )
            Text(
                text = strings.mutedWordsIntro,
                style = MaterialTheme.typography.bodyMedium,
                color = colors.onSurfaceVariant,
                modifier = Modifier.padding(top = 4.dp),
            )
            Spacer(Modifier.height(14.dp))

            // An empty list asks for its first word; a filled one shows the words before the keyboard covers them.
            LaunchedEffect(focusRequester) { if (words.isEmpty()) runCatching { focusRequester.requestFocus() } }
            Column(Modifier.keepInViewWhileTyping(problem)) {
                OutlinedTextField(
                    value = input,
                    onValueChange = {
                        input = it.take(MAX_TYPED)
                        rejected = null
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .focusRequester(focusRequester)
                        .semantics { if (problem != null) error(problem) },
                    enabled = !full,
                    label = { Text(strings.mutedWordsFieldLabel) },
                    isError = problem != null,
                    singleLine = true,
                    shape = GlassShapes.chip,
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedContainerColor = colors.surface.copy(alpha = if (isGlassDark()) 0.18f else 0.55f),
                        unfocusedContainerColor = colors.surface.copy(alpha = if (isGlassDark()) 0.12f else 0.4f),
                        errorContainerColor = colors.surface.copy(alpha = if (isGlassDark()) 0.18f else 0.55f),
                    ),
                    keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Words, imeAction = ImeAction.Done),
                    keyboardActions = KeyboardActions(onDone = { submit() }),
                )
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 8.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalAlignment = Alignment.Top,
                ) {
                    val note = Modifier
                        .weight(1f)
                        .padding(start = 4.dp, top = 4.dp)
                    when {
                        // Said aloud when it appears: the field alone only turns red.
                        problem != null -> Text(
                            text = problem,
                            style = MaterialTheme.typography.bodySmall,
                            color = colors.error,
                            modifier = note.semantics { liveRegion = LiveRegionMode.Polite },
                        )
                        full -> Text(
                            text = strings.mutedWordsFull(MutedWords.MAX_WORDS),
                            style = MaterialTheme.typography.bodySmall,
                            color = colors.onSurface,
                            modifier = note.semantics { liveRegion = LiveRegionMode.Polite },
                        )
                        else -> Text(
                            text = strings.mutedWordsHint,
                            style = MaterialTheme.typography.bodySmall,
                            color = colors.onSurfaceVariant,
                            modifier = note,
                        )
                    }
                    GlassPillButton(
                        text = sourcesStrings().add,
                        onClick = { submit() },
                        icon = Icons.Rounded.Add,
                        style = PillStyle.Filled,
                        enabled = input.isNotBlank() && !full,
                    )
                }
            }

            if (words.isNotEmpty()) {
                val count = strings.mutedWordsCount(words.size, MutedWords.MAX_WORDS)
                Overline(
                    text = count,
                    // Read as written, and again whenever a word comes or goes.
                    modifier = Modifier
                        .padding(start = 4.dp, top = 20.dp, bottom = 8.dp)
                        .semantics {
                            contentDescription = count
                            liveRegion = LiveRegionMode.Polite
                        },
                )
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    words.asReversed().forEach { word ->
                        key(word) { MutedWordRow(word = word, removeLabel = strings.mutedWordsRemove(word), onRemove = { onRemove(word) }) }
                    }
                }
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 16.dp),
                horizontalArrangement = Arrangement.End,
            ) {
                GlassPillButton(text = commonStrings().done, onClick = onDismiss, style = PillStyle.Quiet)
            }
        }
    }
}

/** One muted word as the reader typed it, and the button that takes it off the list. */
@Composable
private fun MutedWordRow(word: String, removeLabel: String, onRemove: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .lamina(RoundedCornerShape(18.dp))
            .heightIn(min = SettingsRowHeight)
            .padding(start = 14.dp, end = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = word,
            style = MaterialTheme.typography.titleMedium,
            color = colors.onSurface,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier
                .weight(1f)
                .padding(vertical = 6.dp),
        )
        IconButton(onClick = onRemove) {
            Icon(Icons.Rounded.Close, contentDescription = removeLabel, tint = colors.onSurfaceVariant)
        }
    }
}

/** Why [entry] was not taken, in the reader's words; null for an accepted one. */
private fun SettingsStrings.rejection(entry: MutedWords.Entry?): String? = when (entry) {
    MutedWords.Entry.TooShort -> mutedWordsTooShort(MutedWords.MIN_LENGTH)
    MutedWords.Entry.TooLong -> mutedWordsTooLong(MutedWords.MAX_LENGTH)
    is MutedWords.Entry.Duplicate -> mutedWordsDuplicate(entry.existing)
    MutedWords.Entry.ListFull -> mutedWordsFull(MutedWords.MAX_WORDS)
    is MutedWords.Entry.Accepted, null -> null
}
