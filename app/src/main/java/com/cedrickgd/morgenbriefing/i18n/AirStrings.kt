package com.cedrickgd.morgenbriefing.i18n

import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import com.cedrickgd.morgenbriefing.data.model.PollenKind
import com.cedrickgd.morgenbriefing.domain.AqiBand
import com.cedrickgd.morgenbriefing.domain.PollenLevel

/** Texts of the air quality and the pollen tile in the weather card (`ui/components/AirTiles.kt`). */
interface AirStrings {
    // Air quality
    val airLabel: String

    /** The band of the European index as the tile's value: "Gut", "Mäßig". */
    fun band(band: AqiBand): String

    /** Beside it, which index and its number: "Europäischer Index 18". */
    fun index(value: Int): String

    /** Over the four readings; names their unit once. */
    val pollutants: String

    /** "PM2,5" with the language's decimal sign. */
    val pm25: String

    /** For a screen reader: what the short labels stand for. */
    val pm25Spoken: String
    val pm10Spoken: String
    val no2Spoken: String
    val ozoneSpoken: String
    val unitSpoken: String

    // Pollen
    val pollenLabel: String

    /** The tile's value while nothing flies. */
    val noPollen: String

    /** The tile's value: the heaviest load of the day, "Starke Belastung". Never asked for [PollenLevel.NONE]. */
    fun load(level: PollenLevel): String

    /** The tile's value when only a species without classes flies. */
    val pollenInAir: String

    /** The same class as one word in a species' row: "stark". */
    fun level(level: PollenLevel): String

    fun species(kind: PollenKind): String

    /** A count for a species without classes: "23 je m³". */
    fun grains(count: Int): String

    companion object {
        fun of(lang: AppLanguage): AirStrings = when (lang) {
            AppLanguage.DE -> De
            AppLanguage.EN -> En
            AppLanguage.FR -> Fr
            AppLanguage.ES -> Es
            AppLanguage.IT -> It
        }
    }

    private object De : AirStrings {
        override val airLabel = "Luftqualität"
        override fun band(band: AqiBand) = when (band) {
            AqiBand.GOOD -> "Gut"
            AqiBand.FAIR -> "Akzeptabel"
            AqiBand.MODERATE -> "Mäßig"
            AqiBand.POOR -> "Schlecht"
            AqiBand.VERY_POOR -> "Sehr schlecht"
            AqiBand.EXTREMELY_POOR -> "Extrem schlecht"
        }
        override fun index(value: Int) = "Europäischer Index $value"
        override val pollutants = "Schadstoffe in µg/m³"
        override val pm25 = "PM2,5"
        override val pm25Spoken = "Feinstaub PM 2,5"
        override val pm10Spoken = "Feinstaub PM 10"
        override val no2Spoken = "Stickstoffdioxid"
        override val ozoneSpoken = "Ozon"
        override val unitSpoken = "Mikrogramm je Kubikmeter"
        override val pollenLabel = "Pollen"
        override val noPollen = "Kein Pollenflug"
        override fun load(level: PollenLevel) = when (level) {
            PollenLevel.NONE, PollenLevel.LOW -> "Schwache Belastung"
            PollenLevel.MODERATE -> "Mäßige Belastung"
            PollenLevel.HIGH -> "Starke Belastung"
            PollenLevel.VERY_HIGH -> "Sehr starke Belastung"
        }
        override val pollenInAir = "Pollen in der Luft"
        override fun level(level: PollenLevel) = when (level) {
            PollenLevel.NONE -> "keine"
            PollenLevel.LOW -> "schwach"
            PollenLevel.MODERATE -> "mäßig"
            PollenLevel.HIGH -> "stark"
            PollenLevel.VERY_HIGH -> "sehr stark"
        }
        override fun species(kind: PollenKind) = when (kind) {
            PollenKind.ALDER -> "Erle"
            PollenKind.BIRCH -> "Birke"
            PollenKind.GRASS -> "Gräser"
            PollenKind.MUGWORT -> "Beifuß"
            PollenKind.OLIVE -> "Olive"
            PollenKind.RAGWEED -> "Ambrosia"
        }
        override fun grains(count: Int) = "$count je m³"
    }

    private object En : AirStrings {
        override val airLabel = "Air quality"
        override fun band(band: AqiBand) = when (band) {
            AqiBand.GOOD -> "Good"
            AqiBand.FAIR -> "Fair"
            AqiBand.MODERATE -> "Moderate"
            AqiBand.POOR -> "Poor"
            AqiBand.VERY_POOR -> "Very poor"
            AqiBand.EXTREMELY_POOR -> "Extremely poor"
        }
        override fun index(value: Int) = "European index $value"
        override val pollutants = "Pollutants in µg/m³"
        override val pm25 = "PM2.5"
        override val pm25Spoken = "fine particles PM 2.5"
        override val pm10Spoken = "particles PM 10"
        override val no2Spoken = "nitrogen dioxide"
        override val ozoneSpoken = "ozone"
        override val unitSpoken = "micrograms per cubic metre"
        override val pollenLabel = "Pollen"
        override val noPollen = "No pollen in the air"
        override fun load(level: PollenLevel) = when (level) {
            PollenLevel.NONE, PollenLevel.LOW -> "Low levels"
            PollenLevel.MODERATE -> "Moderate levels"
            PollenLevel.HIGH -> "High levels"
            PollenLevel.VERY_HIGH -> "Very high levels"
        }
        override val pollenInAir = "Pollen in the air"
        override fun level(level: PollenLevel) = when (level) {
            PollenLevel.NONE -> "none"
            PollenLevel.LOW -> "low"
            PollenLevel.MODERATE -> "moderate"
            PollenLevel.HIGH -> "high"
            PollenLevel.VERY_HIGH -> "very high"
        }
        override fun species(kind: PollenKind) = when (kind) {
            PollenKind.ALDER -> "Alder"
            PollenKind.BIRCH -> "Birch"
            PollenKind.GRASS -> "Grasses"
            PollenKind.MUGWORT -> "Mugwort"
            PollenKind.OLIVE -> "Olive"
            PollenKind.RAGWEED -> "Ragweed"
        }
        override fun grains(count: Int) = "$count per m³"
    }

    private object Fr : AirStrings {
        override val airLabel = "Qualité de l'air"
        override fun band(band: AqiBand) = when (band) {
            AqiBand.GOOD -> "Bonne"
            AqiBand.FAIR -> "Moyenne"
            AqiBand.MODERATE -> "Dégradée"
            AqiBand.POOR -> "Mauvaise"
            AqiBand.VERY_POOR -> "Très mauvaise"
            AqiBand.EXTREMELY_POOR -> "Extrêmement mauvaise"
        }
        override fun index(value: Int) = "Indice européen $value"
        override val pollutants = "Polluants en µg/m³"
        override val pm25 = "PM2,5"
        override val pm25Spoken = "particules fines PM 2,5"
        override val pm10Spoken = "particules PM 10"
        override val no2Spoken = "dioxyde d'azote"
        override val ozoneSpoken = "ozone"
        override val unitSpoken = "microgrammes par mètre cube"
        override val pollenLabel = "Pollens"
        override val noPollen = "Pas de pollen dans l'air"
        override fun load(level: PollenLevel) = when (level) {
            PollenLevel.NONE, PollenLevel.LOW -> "Niveau faible"
            PollenLevel.MODERATE -> "Niveau modéré"
            PollenLevel.HIGH -> "Niveau élevé"
            PollenLevel.VERY_HIGH -> "Niveau très élevé"
        }
        override val pollenInAir = "Du pollen dans l'air"
        override fun level(level: PollenLevel) = when (level) {
            PollenLevel.NONE -> "aucun"
            PollenLevel.LOW -> "faible"
            PollenLevel.MODERATE -> "modéré"
            PollenLevel.HIGH -> "élevé"
            PollenLevel.VERY_HIGH -> "très élevé"
        }
        override fun species(kind: PollenKind) = when (kind) {
            PollenKind.ALDER -> "Aulne"
            PollenKind.BIRCH -> "Bouleau"
            PollenKind.GRASS -> "Graminées"
            PollenKind.MUGWORT -> "Armoise"
            PollenKind.OLIVE -> "Olivier"
            PollenKind.RAGWEED -> "Ambroisie"
        }
        override fun grains(count: Int) = "$count par m³"
    }

    private object Es : AirStrings {
        override val airLabel = "Calidad del aire"
        override fun band(band: AqiBand) = when (band) {
            AqiBand.GOOD -> "Buena"
            AqiBand.FAIR -> "Razonablemente buena"
            AqiBand.MODERATE -> "Regular"
            AqiBand.POOR -> "Desfavorable"
            AqiBand.VERY_POOR -> "Muy desfavorable"
            AqiBand.EXTREMELY_POOR -> "Extremadamente desfavorable"
        }
        override fun index(value: Int) = "Índice europeo $value"
        override val pollutants = "Contaminantes en µg/m³"
        override val pm25 = "PM2,5"
        override val pm25Spoken = "partículas finas PM 2,5"
        override val pm10Spoken = "partículas PM 10"
        override val no2Spoken = "dióxido de nitrógeno"
        override val ozoneSpoken = "ozono"
        override val unitSpoken = "microgramos por metro cúbico"
        override val pollenLabel = "Polen"
        override val noPollen = "Sin polen en el aire"
        override fun load(level: PollenLevel) = when (level) {
            PollenLevel.NONE, PollenLevel.LOW -> "Nivel bajo"
            PollenLevel.MODERATE -> "Nivel moderado"
            PollenLevel.HIGH -> "Nivel alto"
            PollenLevel.VERY_HIGH -> "Nivel muy alto"
        }
        override val pollenInAir = "Polen en el aire"
        override fun level(level: PollenLevel) = when (level) {
            PollenLevel.NONE -> "ninguno"
            PollenLevel.LOW -> "bajo"
            PollenLevel.MODERATE -> "moderado"
            PollenLevel.HIGH -> "alto"
            PollenLevel.VERY_HIGH -> "muy alto"
        }
        override fun species(kind: PollenKind) = when (kind) {
            PollenKind.ALDER -> "Aliso"
            PollenKind.BIRCH -> "Abedul"
            PollenKind.GRASS -> "Gramíneas"
            PollenKind.MUGWORT -> "Artemisa"
            PollenKind.OLIVE -> "Olivo"
            PollenKind.RAGWEED -> "Ambrosía"
        }
        override fun grains(count: Int) = "$count por m³"
    }

    private object It : AirStrings {
        override val airLabel = "Qualità dell'aria"
        override fun band(band: AqiBand) = when (band) {
            AqiBand.GOOD -> "Buona"
            AqiBand.FAIR -> "Discreta"
            AqiBand.MODERATE -> "Mediocre"
            AqiBand.POOR -> "Scadente"
            AqiBand.VERY_POOR -> "Molto scadente"
            AqiBand.EXTREMELY_POOR -> "Pessima"
        }
        override fun index(value: Int) = "Indice europeo $value"
        override val pollutants = "Inquinanti in µg/m³"
        override val pm25 = "PM2,5"
        override val pm25Spoken = "polveri sottili PM 2,5"
        override val pm10Spoken = "polveri PM 10"
        override val no2Spoken = "biossido di azoto"
        override val ozoneSpoken = "ozono"
        override val unitSpoken = "microgrammi per metro cubo"
        override val pollenLabel = "Pollini"
        override val noPollen = "Niente pollini nell'aria"
        override fun load(level: PollenLevel) = when (level) {
            PollenLevel.NONE, PollenLevel.LOW -> "Livello basso"
            PollenLevel.MODERATE -> "Livello medio"
            PollenLevel.HIGH -> "Livello alto"
            PollenLevel.VERY_HIGH -> "Livello molto alto"
        }
        override val pollenInAir = "Pollini nell'aria"
        override fun level(level: PollenLevel) = when (level) {
            PollenLevel.NONE -> "nessuno"
            PollenLevel.LOW -> "basso"
            PollenLevel.MODERATE -> "medio"
            PollenLevel.HIGH -> "alto"
            PollenLevel.VERY_HIGH -> "molto alto"
        }
        override fun species(kind: PollenKind) = when (kind) {
            PollenKind.ALDER -> "Ontano"
            PollenKind.BIRCH -> "Betulla"
            PollenKind.GRASS -> "Graminacee"
            PollenKind.MUGWORT -> "Artemisia"
            PollenKind.OLIVE -> "Olivo"
            PollenKind.RAGWEED -> "Ambrosia"
        }
        override fun grains(count: Int) = "$count per m³"
    }
}

@Composable
@ReadOnlyComposable
fun airStrings(): AirStrings = AirStrings.of(LocalAppLanguage.current)
