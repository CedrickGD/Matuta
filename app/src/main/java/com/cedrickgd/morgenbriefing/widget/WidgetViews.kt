package com.cedrickgd.morgenbriefing.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.os.Build
import android.os.Bundle
import android.util.SizeF
import android.util.TypedValue
import android.view.View
import android.widget.RemoteViews
import androidx.core.os.BundleCompat
import com.cedrickgd.morgenbriefing.R
import com.cedrickgd.morgenbriefing.ui.components.SkyKind
import com.cedrickgd.morgenbriefing.ui.components.weatherSymbolBitmap
import com.cedrickgd.morgenbriefing.ui.shell.AppLinks
import kotlin.math.roundToInt

/** What of the widget's look comes from the app's settings: the accent, for light and for dark. */
internal data class WidgetLook(val accentLight: Int, val accentDark: Int)

/**
 * Lays a [WidgetContent] out as the [RemoteViews] the launcher draws (docs/DESIGN.md §10). One
 * layout per size the launcher names, each planned by [WidgetFit]; light and dark are both in
 * every layout and the phone's theme picks (`widget.xml` in `res/values` and `res/values-night`).
 *
 * The launcher keeps the views it was given and draws them again whenever it likes, also after
 * the phone's font size changed. Text in sp would then outgrow the rows that were counted for
 * the old size and be cut, so every text size goes out in dp ([TextSizes]): the widget keeps its
 * fit, and takes the new font size with the next update.
 */
internal object WidgetViews {
    /**
     * Request codes of the widget's taps. The notifications open the app with 530, 532 and 540
     * (the update notice): a code shared with the same launch intent would hand that tap the
     * widget's extras, or the widget the notice's.
     */
    private const val REQUEST_TODAY = 550
    private const val REQUEST_STORY = 551

    /** The size assumed while the launcher has not named one (the provider's minimum). */
    private const val DEFAULT_WIDTH = 250f
    private const val DEFAULT_HEIGHT = 180f

    private const val SYMBOL_WIDE_DP = 40
    private const val SYMBOL_NARROW_DP = 32

    fun build(context: Context, content: WidgetContent, look: WidgetLook, options: Bundle?): RemoteViews {
        val fontScale = context.resources.configuration.fontScale
        val symbols = Symbols(context, content.weather)
        val sizes = TextSizes(context)
        fun at(width: Float, height: Float): RemoteViews =
            layout(context, content, look, WidgetFit.plan(content, width, height, fontScale), symbols, sizes)

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            val named = options
                ?.let { BundleCompat.getParcelableArrayList(it, AppWidgetManager.OPTION_APPWIDGET_SIZES, SizeF::class.java) }
                ?.distinct()
            if (!named.isNullOrEmpty()) return RemoteViews(named.associateWith { at(it.width, it.height) })
        }
        val minWidth = options?.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH) ?: 0
        val minHeight = options?.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_HEIGHT) ?: 0
        if (minWidth <= 0 || minHeight <= 0) return at(DEFAULT_WIDTH, DEFAULT_HEIGHT)
        val maxWidth = options?.getInt(AppWidgetManager.OPTION_APPWIDGET_MAX_WIDTH)?.takeIf { it > 0 } ?: minWidth
        val maxHeight = options?.getInt(AppWidgetManager.OPTION_APPWIDGET_MAX_HEIGHT)?.takeIf { it > 0 } ?: minHeight
        // Upright the widget is as narrow and as tall as it gets, on its side the other way round.
        val portrait = at(minWidth.toFloat(), maxHeight.toFloat())
        if (maxWidth == minWidth && maxHeight == minHeight) return portrait
        return RemoteViews(at(maxWidth.toFloat(), minHeight.toFloat()), portrait)
    }

    private fun layout(
        context: Context,
        content: WidgetContent,
        look: WidgetLook,
        plan: WidgetPlan,
        symbols: Symbols,
        sizes: TextSizes,
    ): RemoteViews {
        val pkg = context.packageName
        val root = RemoteViews(pkg, R.layout.widget_root)
        root.removeAllViews(R.id.widget_content)
        root.setInt(R.id.widget_content, "setBackgroundResource", wash(content.weather))
        val openToday = todayIntent(context)

        content.empty?.let { empty ->
            val views = RemoteViews(pkg, R.layout.widget_empty)
            views.setTextViewText(R.id.widget_empty_title, empty.title)
            sizes.set(views, R.id.widget_empty_title, R.dimen.widget_text_empty_title)
            sizes.set(views, R.id.widget_empty_text, R.dimen.widget_text_line)
            views.setViewVisibility(R.id.widget_empty_title, if (plan.emptyTitle) View.VISIBLE else View.GONE)
            views.setTextViewText(R.id.widget_empty_text, empty.text)
            views.setInt(R.id.widget_empty_text, "setMaxLines", plan.emptyLines)
            views.setContentDescription(R.id.widget_empty, "${empty.title}. ${empty.text}")
            openToday?.let { views.setOnClickPendingIntent(R.id.widget_empty, it) }
            root.addView(R.id.widget_content, views)
            return root
        }

        val weather = content.weather
        if (weather != null) {
            val block = RemoteViews(pkg, if (plan.weatherAlone) R.layout.widget_weather_alone else R.layout.widget_weather)
            val row = RemoteViews(pkg, if (plan.wide) R.layout.widget_weather_wide else R.layout.widget_weather_narrow)
            row.setImageViewBitmap(R.id.widget_symbol_day, symbols.get(plan.wide, dark = false))
            row.setImageViewBitmap(R.id.widget_symbol_night, symbols.get(plan.wide, dark = true))
            row.setTextViewText(R.id.widget_temp, weather.temperature)
            sizes.set(row, R.id.widget_temp, if (plan.wide) R.dimen.widget_text_temp else R.dimen.widget_text_temp_narrow)
            row.setTextViewText(R.id.widget_place, weather.place)
            sizes.set(row, R.id.widget_place, R.dimen.widget_text_place)
            sizes.set(row, R.id.widget_summary, R.dimen.widget_text_line)
            row.setViewVisibility(R.id.widget_place, if (plan.place) View.VISIBLE else View.GONE)
            row.setTextViewText(R.id.widget_summary, weather.summary)
            row.setViewVisibility(R.id.widget_summary, if (plan.summary) View.VISIBLE else View.GONE)
            block.addView(R.id.widget_weather, row)
            val warning = content.warning?.takeIf { plan.warning }
            if (warning != null) {
                val line = RemoteViews(pkg, R.layout.widget_warning)
                line.setImageViewResource(R.id.widget_warning_sign, warningSign(warning.level))
                line.setTextViewText(R.id.widget_warning_text, warning.text)
                sizes.set(line, R.id.widget_warning_text, R.dimen.widget_text_line)
                block.addView(R.id.widget_weather, line)
            }
            block.setContentDescription(
                R.id.widget_weather,
                listOfNotNull(weather.description, warning?.description).joinToString(". "),
            )
            openToday?.let { block.setOnClickPendingIntent(R.id.widget_weather, it) }
            root.addView(R.id.widget_content, block)
        } else {
            content.weatherNote?.let { note ->
                val views = RemoteViews(pkg, R.layout.widget_note)
                views.setTextViewText(R.id.widget_note, note)
                sizes.set(views, R.id.widget_note, R.dimen.widget_text_line)
                openToday?.let { views.setOnClickPendingIntent(R.id.widget_note, it) }
                root.addView(R.id.widget_content, views)
            }
        }

        content.stories.take(plan.stories).forEachIndexed { slot, story ->
            root.addView(R.id.widget_content, RemoteViews(pkg, R.layout.widget_divider))
            val row = RemoteViews(pkg, R.layout.widget_story)
            row.setTextViewText(R.id.widget_headline, story.headline)
            sizes.set(row, R.id.widget_headline, R.dimen.widget_text_headline)
            row.setInt(R.id.widget_headline, "setMaxLines", plan.headlineLines)
            val sourceShown = if (story.source.isEmpty()) View.GONE else null
            for ((id, color) in listOf(R.id.widget_source_day to look.accentLight, R.id.widget_source_night to look.accentDark)) {
                row.setTextViewText(id, story.source)
                sizes.set(row, id, R.dimen.widget_text_source)
                row.setTextColor(id, color)
                sourceShown?.let { row.setViewVisibility(id, it) }
            }
            row.setContentDescription(R.id.widget_story, story.description)
            storyIntent(context, slot, story)?.let { row.setOnClickPendingIntent(R.id.widget_story, it) }
            root.addView(R.id.widget_content, row)
        }
        if (plan.storiesNote) {
            content.storiesNote?.let { note ->
                root.addView(R.id.widget_content, RemoteViews(pkg, R.layout.widget_divider))
                val views = RemoteViews(pkg, R.layout.widget_stories_note)
                views.setTextViewText(R.id.widget_stories_note, note)
                sizes.set(views, R.id.widget_stories_note, R.dimen.widget_text_line)
                openToday?.let { views.setOnClickPendingIntent(R.id.widget_stories_note, it) }
                root.addView(R.id.widget_content, views)
            }
        }
        return root
    }

    /** The sky behind the weather, as the app's backdrop groups it; the app's morning tone without weather. */
    private fun wash(weather: WidgetWeather?): Int = when {
        weather == null -> R.drawable.widget_wash_sun
        !weather.isDay -> R.drawable.widget_wash_night
        else -> when (SkyKind.of(weather.condition)) {
            SkyKind.CLEAR, SkyKind.FEW_CLOUDS -> R.drawable.widget_wash_sun
            SkyKind.DRIZZLE, SkyKind.RAIN, SkyKind.HEAVY_RAIN, SkyKind.THUNDER -> R.drawable.widget_wash_rain
            SkyKind.CLOUDY, SkyKind.OVERCAST, SkyKind.FOG, SkyKind.SNOW -> R.drawable.widget_wash_cloud
        }
    }

    private fun warningSign(level: Int): Int = when (level) {
        1 -> R.drawable.widget_warning_1
        2 -> R.drawable.widget_warning_2
        3 -> R.drawable.widget_warning_3
        else -> R.drawable.widget_warning_4
    }

    /** Opens the app on "Heute", as the morning notification does. */
    private fun todayIntent(context: Context): PendingIntent? {
        val launch = launchIntent(context) ?: return null
        return PendingIntent.getActivity(context, REQUEST_TODAY, launch, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
    }

    /**
     * Opens [story] in the reader. The intent names the story by its id; MainActivity looks it up
     * in the feed. One request code per row, since the intents differ in their extras only.
     */
    private fun storyIntent(context: Context, slot: Int, story: WidgetStory): PendingIntent? {
        val launch = launchIntent(context) ?: return null
        launch.putExtra(AppLinks.EXTRA_OPEN_STORY, story.id)
        launch.putExtra(AppLinks.EXTRA_OPEN_STORY_TOPIC, story.topicId)
        return PendingIntent.getActivity(context, REQUEST_STORY + slot, launch, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
    }

    private fun launchIntent(context: Context): Intent? =
        context.packageManager.getLaunchIntentForPackage(context.packageName)?.apply {
            addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP)
            putExtra(AppLinks.EXTRA_OPEN_PAGE, AppLinks.PAGE_TODAY)
        }

    /** The text sizes of `res/values/widget.xml`, in dp at the phone's font size of this moment. */
    private class TextSizes(context: Context) {
        private val resources = context.resources

        fun set(views: RemoteViews, viewId: Int, dimen: Int) {
            val dp = resources.getDimension(dimen) / resources.displayMetrics.density
            views.setTextViewTextSize(viewId, TypedValue.COMPLEX_UNIT_DIP, dp)
        }
    }

    /**
     * The weather symbol as bitmaps, drawn once per size and ink and shared by every layout of
     * one update (the launcher's parcel then carries each only once).
     */
    private class Symbols(private val context: Context, private val weather: WidgetWeather?) {
        private val drawn = HashMap<Pair<Int, Boolean>, Bitmap>()

        fun get(wide: Boolean, dark: Boolean): Bitmap? {
            val weather = weather ?: return null
            val dp = if (wide) SYMBOL_WIDE_DP else SYMBOL_NARROW_DP
            return drawn.getOrPut(dp to dark) {
                val px = (dp * context.resources.displayMetrics.density).roundToInt().coerceAtLeast(1)
                weatherSymbolBitmap(weather.condition, weather.isDay, px, dark)
            }
        }
    }
}
