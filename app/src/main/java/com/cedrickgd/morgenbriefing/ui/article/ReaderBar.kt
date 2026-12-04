package com.cedrickgd.morgenbriefing.ui.article

import android.view.accessibility.AccessibilityManager
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animate
import androidx.compose.animation.core.spring
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import com.cedrickgd.morgenbriefing.ui.theme.rememberReduceMotion
import kotlinx.coroutines.flow.collectLatest

/**
 * Where the reader's bar sits while the article scrolls (pure, unit-tested). The bar leaves with
 * the text: scrolling down the article pushes it up by what the text moved, at most by its own
 * [height]; any scroll back up brings it down by as much, wherever in the article that is. Once
 * the scrolling has ended it does not stay half out ([rest]).
 *
 * @property height what leaves, in pixels: the controls' row. The status bar's part of the bar stays.
 * @property y the bar's translation in pixels: 0 fully shown, −[height] fully out of view.
 */
internal data class BarTravel(val height: Float, val y: Float = 0f) {

    /** The bar at [y], kept between fully out of view and fully shown. */
    fun at(y: Float): BarTravel = copy(y = if (height > 0f) y.coerceIn(-height, 0f) else 0f)

    /** After the text moved by [dy] pixels (negative: down the article). A pinned bar stays. */
    fun scrolled(dy: Float, hold: BarHold = BarHold()): BarTravel = if (hold.pinned) this else at(y + dy)

    /**
     * Where the bar comes to rest once the scrolling has ended: fully shown under any [hold],
     * else at whichever end is nearer (shown from exactly halfway).
     */
    fun rest(hold: BarHold = BarHold()): Float = if (hold.shown || -y <= height / 2f) 0f else -height
}

/**
 * What keeps the reader's bar fully shown whatever the scroll position. At the top of the article
 * ([atTop], which an article shorter than the screen never leaves) the bar still follows a scroll
 * that starts there; every other reason pins it: it does not move at all.
 */
internal data class BarHold(
    val atTop: Boolean = false,
    /** No article text on screen: it is still loading, or it could not be loaded. */
    val noText: Boolean = false,
    /** The ⋮ menu or "Darstellung" is open. */
    val overlayOpen: Boolean = false,
    /** TalkBack explores by touch: the controls stay where the finger finds them. */
    val touchExploration: Boolean = false,
    /** One of the bar's buttons has the keyboard focus. */
    val focused: Boolean = false,
) {
    val pinned: Boolean get() = noText || overlayOpen || touchExploration || focused

    val shown: Boolean get() = atTop || pinned
}

/**
 * [BarTravel] for the screen. [travel] is read where the bar is placed, never in composition, so
 * scrolling moves the bar without recomposing the reader.
 */
@Stable
internal class ReaderBarState(height: Float) {
    var travel by mutableStateOf(BarTravel(height))
        private set

    /** One of the bar's buttons has the keyboard focus (reported by the bar). */
    var focused by mutableStateOf(false)

    internal var hold = BarHold()

    /** Reports what the list really scrolled: the bar moves with the text, not with the finger. */
    val scrollConnection: NestedScrollConnection = object : NestedScrollConnection {
        override fun onPostScroll(consumed: Offset, available: Offset, source: NestedScrollSource): Offset {
            travel = travel.scrolled(consumed.y, hold)
            return Offset.Zero
        }
    }

    /** Brings the bar to where it rests under [hold]. */
    suspend fun settle(animated: Boolean) {
        val target = travel.rest(hold)
        if (target == travel.y) return
        if (animated) {
            animate(travel.y, target, animationSpec = BarSettle) { y, _ -> travel = travel.at(y) }
        } else {
            travel = travel.at(target)
        }
    }
}

/** No bounce: an overshoot would open a gap between the bar and the top of the screen. */
private val BarSettle = spring<Float>(stiffness = Spring.StiffnessMediumLow, visibilityThreshold = 0.5f)

/**
 * The reader's bar over the article in [listState], [height] of which can leave: it follows the
 * list's scrolling (attach [ReaderBarState.scrollConnection] to the list) and settles when the
 * scrolling ends, or as soon as something holds it ([BarHold]). With "remove animations" it
 * settles at once.
 */
@Composable
internal fun rememberReaderBar(listState: LazyListState, height: Dp, noText: Boolean, overlayOpen: Boolean): ReaderBarState {
    val heightPx = with(LocalDensity.current) { height.toPx() }
    val bar = remember(heightPx) { ReaderBarState(heightPx) }
    val atTop by remember(listState) { derivedStateOf { !listState.canScrollBackward } }
    val hold = BarHold(
        atTop = atTop,
        noText = noText,
        overlayOpen = overlayOpen,
        touchExploration = rememberTouchExploration(),
        focused = bar.focused,
    )
    val still = rememberReduceMotion()
    LaunchedEffect(bar, listState, hold, still) {
        bar.hold = hold
        snapshotFlow { listState.isScrollInProgress }.collectLatest { scrolling ->
            if (hold.shown || !scrolling) {
                // A fling begins a moment after its drag ends: the scrolling is over only if it is still over on the next frame.
                withFrameNanos { }
                bar.settle(animated = !still)
            }
        }
    }
    return bar
}

/** Whether TalkBack's touch exploration is on, followed while the screen is open. */
@Composable
private fun rememberTouchExploration(): Boolean {
    val context = LocalContext.current
    val manager = remember(context) { context.getSystemService(AccessibilityManager::class.java) }
    var exploring by remember(manager) { mutableStateOf(manager?.isTouchExplorationEnabled == true) }
    DisposableEffect(manager) {
        val listener = AccessibilityManager.TouchExplorationStateChangeListener { exploring = it }
        manager?.addTouchExplorationStateChangeListener(listener)
        // It may have changed between the first read and the registration.
        exploring = manager?.isTouchExplorationEnabled == true
        onDispose { manager?.removeTouchExplorationStateChangeListener(listener) }
    }
    return exploring
}
