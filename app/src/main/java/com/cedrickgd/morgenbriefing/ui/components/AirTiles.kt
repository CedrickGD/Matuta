package com.cedrickgd.morgenbriefing.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.BlurOn
import androidx.compose.material.icons.rounded.LocalFlorist
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.cedrickgd.morgenbriefing.data.model.AirQuality
import com.cedrickgd.morgenbriefing.data.model.PollenReading
import com.cedrickgd.morgenbriefing.domain.AirIndex
import com.cedrickgd.morgenbriefing.domain.AqiBand
import com.cedrickgd.morgenbriefing.domain.PollenLevel
import com.cedrickgd.morgenbriefing.domain.PollenRow
import com.cedrickgd.morgenbriefing.i18n.AirStrings
import com.cedrickgd.morgenbriefing.i18n.AppLanguage
import com.cedrickgd.morgenbriefing.i18n.LocalAppLanguage
import kotlin.math.roundToInt

/** One of the four concentrations under the index: its short label, what that stands for, and the number. */
internal data class AirReading(val label: String, val spoken: String, val value: Int)

/** PM2,5, PM10, NO₂ and O₃ in µg/m³, each only when the answer has it. Pure. */
internal fun airReadings(air: AirQuality, lang: AppLanguage): List<AirReading> {
    val strings = AirStrings.of(lang)
    return listOfNotNull(
        air.pm25?.let { AirReading(strings.pm25, strings.pm25Spoken, it.roundToInt()) },
        air.pm10?.let { AirReading("PM10", strings.pm10Spoken, it.roundToInt()) },
        air.nitrogenDioxide?.let { AirReading("NO₂", strings.no2Spoken, it.roundToInt()) },
        air.ozone?.let { AirReading("O₃", strings.ozoneSpoken, it.roundToInt()) },
    )
}

/** The air tile for a screen reader: "Luftqualität, Gut, Europäischer Index 18, Feinstaub PM 2,5 8, … Mikrogramm je Kubikmeter". Pure. */
internal fun airSpoken(air: AirQuality, lang: AppLanguage): String {
    val strings = AirStrings.of(lang)
    val readings = airReadings(air, lang)
    return buildList {
        add(strings.airLabel)
        air.europeanAqi?.let { aqi ->
            add(strings.band(AirIndex.band(aqi)))
            add(strings.index(aqi))
        }
        readings.forEachIndexed { i, reading ->
            add(if (i == readings.lastIndex) "${reading.spoken} ${reading.value} ${strings.unitSpoken}" else "${reading.spoken} ${reading.value}")
        }
    }.joinToString(", ")
}

/** What the pollen tile says in its large line: nothing flies, the day's heaviest class, or just that something flies. Pure. */
internal fun pollenValue(rows: List<PollenRow>, lang: AppLanguage): String {
    val strings = AirStrings.of(lang)
    val top = AirIndex.topLevel(rows)
    return when {
        rows.isEmpty() -> strings.noPollen
        top == null -> strings.pollenInAir
        else -> strings.load(top)
    }
}

/** The right-hand word of a species' row: its class, or its count where there are no classes. Pure. */
internal fun pollenRowWord(row: PollenRow, lang: AppLanguage): String {
    val strings = AirStrings.of(lang)
    return row.level?.let(strings::level) ?: strings.grains(row.grains)
}

/**
 * Air quality and pollen at home: two tiles of the detail grid's kind, each a whole row wide,
 * placed in the grid's column by the caller. The air tile shows the band of the European index
 * in words, where the index stands on its six bands, and the four concentrations behind it. The
 * pollen tile lists the species that fly today with their class. A tile without data is left
 * out: no index and no reading, no air tile; no pollen numbers (outside Europe), no pollen tile.
 */
@Composable
internal fun ColumnScope.AirTiles(air: AirQuality) {
    if (AirIndex.hasAir(air)) AirQualityTile(air)
    if (air.pollen.isNotEmpty()) PollenTile(air.pollen)
}

@Composable
private fun AirQualityTile(air: AirQuality) {
    val colors = MaterialTheme.colorScheme
    val typography = MaterialTheme.typography
    val language = LocalAppLanguage.current
    val strings = AirStrings.of(language)
    val readings = remember(air, language) { airReadings(air, language) }
    val spoken = remember(air, language) { airSpoken(air, language) }
    WideTile(Icons.Rounded.BlurOn, strings.airLabel, spoken) {
        air.europeanAqi?.let { aqi ->
            val dark = colors.background.luminance() < 0.5f
            val halo = colors.surfaceContainerHighest
            val marker = colors.onSurface
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = strings.band(AirIndex.band(aqi)),
                    style = typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                    color = colors.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                Spacer(Modifier.width(8.dp))
                Text(strings.index(aqi), style = typography.labelSmall, color = colors.onSurfaceVariant, maxLines = 1)
            }
            Spacer(Modifier.height(8.dp))
            Spacer(
                Modifier
                    .fillMaxWidth()
                    .height(ScaleRow)
                    .drawBehind { aqiScale(AirIndex.scaleFraction(aqi), dark, halo, marker) },
            )
        }
        if (readings.isNotEmpty()) {
            if (air.europeanAqi != null) Spacer(Modifier.height(10.dp))
            Text(strings.pollutants, style = typography.labelSmall, color = colors.onSurfaceVariant)
            Spacer(Modifier.height(2.dp))
            Row(Modifier.fillMaxWidth()) {
                for (reading in readings) {
                    Column(Modifier.weight(1f)) {
                        Text(
                            text = reading.value.toString(),
                            style = typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                            color = colors.onSurface,
                        )
                        Text(reading.label, style = typography.labelSmall, color = colors.onSurfaceVariant)
                    }
                }
            }
        }
    }
}

@Composable
private fun PollenTile(pollen: List<PollenReading>) {
    val colors = MaterialTheme.colorScheme
    val typography = MaterialTheme.typography
    val language = LocalAppLanguage.current
    val strings = AirStrings.of(language)
    val rows = remember(pollen) { AirIndex.pollenRows(pollen) }
    val value = pollenValue(rows, language)
    val spoken = remember(rows, language) {
        (listOf(strings.pollenLabel, value) + rows.map { "${strings.species(it.kind)} ${pollenRowWord(it, language)}" }).joinToString(", ")
    }
    WideTile(Icons.Rounded.LocalFlorist, strings.pollenLabel, spoken) {
        Text(
            text = value,
            style = typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
            color = colors.onSurface,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        if (rows.isNotEmpty()) Spacer(Modifier.height(6.dp))
        for (row in rows) {
            Row(Modifier.fillMaxWidth().padding(vertical = 3.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = strings.species(row.kind),
                    style = typography.bodyMedium,
                    color = colors.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                row.level?.let { level ->
                    Spacer(Modifier.width(8.dp))
                    LevelMeter(filled = level.ordinal, of = PollenLevel.entries.size - 1, color = colors.primary)
                }
                Spacer(Modifier.width(10.dp))
                Text(
                    text = pollenRowWord(row, language),
                    style = typography.labelMedium,
                    color = colors.onSurfaceVariant,
                    textAlign = TextAlign.End,
                    maxLines = 1,
                    modifier = Modifier.widthIn(min = 76.dp),
                )
            }
        }
    }
}

/** A tile of the detail grid that takes the whole row: the same floor, icon and label, its body free. One item for a screen reader. */
@Composable
private fun WideTile(icon: ImageVector, label: String, spoken: String, content: @Composable ColumnScope.() -> Unit) {
    val colors = MaterialTheme.colorScheme
    val density = LocalDensity.current
    Column(
        Modifier
            .fillMaxWidth()
            .clip(TileShape)
            .background(colors.onSurface.copy(alpha = 0.06f))
            .padding(start = 12.dp, end = 12.dp, top = 10.dp, bottom = 12.dp)
            .clearAndSetSemantics { contentDescription = spoken },
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = colors.onSurfaceVariant,
                modifier = Modifier.size(with(density) { 16.sp.toDp() }),
            )
            Spacer(Modifier.width(6.dp))
            Text(label, style = MaterialTheme.typography.labelMedium, color = colors.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        Spacer(Modifier.height(4.dp))
        content()
    }
}

private val ScaleRow = 10.dp

/**
 * The six bands of the European index in the agency's colours (blue-green, green, yellow, red,
 * dark red, violet), light and dark; four of them are the UV scale's own.
 */
private val AqiDark = listOf(Color(0xFF5CCFD6), ScaleDark[0], ScaleDark[1], ScaleDark[3], Color(0xFFDD5C86), ScaleDark[4])
private val AqiLight = listOf(Color(0xFF0E8C96), ScaleLight[0], ScaleLight[1], ScaleLight[3], Color(0xFF8F1D3F), ScaleLight[4])

/** Six bands of equal width with a mark at [fraction] (0 to 1), built like the UV scale. */
private fun DrawScope.aqiScale(fraction: Float, dark: Boolean, halo: Color, marker: Color) {
    val thickness = BarThickness.toPx()
    val top = (size.height - thickness) / 2f
    val gap = 2.dp.toPx()
    val bands = if (dark) AqiDark else AqiLight
    val width = size.width / AqiBand.entries.size
    for (i in bands.indices) {
        val x0 = i * width + if (i == 0) 0f else gap / 2f
        val x1 = (i + 1) * width - if (i == bands.lastIndex) 0f else gap / 2f
        drawRoundRect(bands[i], Offset(x0, top), Size(x1 - x0, thickness), CornerRadius(thickness / 2f))
    }
    val center = Offset((fraction * size.width).coerceIn(thickness / 2f, size.width - thickness / 2f), size.height / 2f)
    drawCircle(halo, radius = thickness / 2f + 3.dp.toPx(), center = center)
    drawCircle(marker, radius = thickness / 2f + 1.dp.toPx(), center = center)
}
