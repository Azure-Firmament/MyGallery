package com.mygallery.offline.ui

import androidx.compose.animation.core.animate
import androidx.compose.animation.core.spring
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.unit.Velocity
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.min

fun rubber(distance: Float, limit: Float): Float =
    if (limit <= 0f) 0f else limit * (1f - exp(-distance * 1.1f / limit))

/** Elastic overscroll. pull is the finger distance past an edge: positive at the top, negative at the bottom. */
class Elastic(private val scope: CoroutineScope) : NestedScrollConnection {
    var pull by mutableFloatStateOf(0f)
        private set
    private var job: Job? = null

    private fun release(velocity: Float) {
        job?.cancel()
        job = scope.launch {
            animate(pull, 0f, velocity, spring(dampingRatio = .8f, stiffness = 190f)) { value, _ -> pull = value }
        }
    }

    override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset {
        if (source != NestedScrollSource.UserInput) return Offset.Zero
        job?.cancel()
        val old = pull
        if (old == 0f || old * available.y >= 0f) return Offset.Zero
        val next = old + available.y
        pull = if (next * old < 0f) 0f else next
        return Offset(0f, pull - old)
    }

    override fun onPostScroll(consumed: Offset, available: Offset, source: NestedScrollSource): Offset {
        if (source != NestedScrollSource.UserInput) return Offset.Zero
        // rounding leftovers from a normal scroll are not an overscroll
        if (abs(available.y) < .5f) {
            // the list itself is moving: drop any pull frozen by interrupting a bounce, or it would swallow the fling
            if (consumed.y != 0f && pull != 0f) { job?.cancel(); pull = 0f }
            return Offset.Zero
        }
        pull += available.y
        return Offset(0f, available.y)
    }

    override suspend fun onPreFling(available: Velocity): Velocity {
        // a sub-pixel pull must never swallow a fling
        if (abs(pull) < 1f) { job?.cancel(); pull = 0f; return Velocity.Zero }
        release(0f)
        return available
    }

    override suspend fun onPostFling(consumed: Velocity, available: Velocity): Velocity {
        if (available.y != 0f) release(available.y * .6f)
        return available
    }
}

@Composable
fun rememberElastic(): Elastic {
    val scope = rememberCoroutineScope()
    return remember { Elastic(scope) }
}

/** contentLeaves: at the top the content may go completely off screen (Photos and Albums tabs). */
fun Modifier.elastic(state: Elastic, contentLeaves: Boolean): Modifier =
    nestedScroll(state).graphicsLayer {
        val p = state.pull
        translationY = when {
            p > 0f -> if (contentLeaves) min(size.height, p * 1.25f) else rubber(p, size.height * .25f)
            p < 0f -> -rubber(-p, size.height * .33f)
            else -> 0f
        }
    }
