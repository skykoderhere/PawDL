package meow.pawdl.pawjects.ui.theme

import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.SpringSpec
import androidx.compose.animation.core.spring

/**
 * Material Design 3 Expressive motion tokens for PawDL.
 *
 * Spatial springs allow controlled overshoot for layout, shape, position, and scale.
 * Effects springs are strictly critically damped (no overshoot) for color and alpha.
 * Built solely on stable Compose animation primitives for guaranteed compatibility
 * with Compose BOM 2025.05.00 / Material3 1.3.x.
 */
object PawDLMotion {
    /** Button press scale, chip morph, icon pop, toggle feedback. */
    fun <T> spatialFast(): SpringSpec<T> = spring(
        dampingRatio = 0.6f,
        stiffness = 800f
    )

    /** Expert mode reveal/collapse, preview cards, expandable logs, queue item motion. */
    fun <T> spatialDefault(): SpringSpec<T> = spring(
        dampingRatio = 0.7f,
        stiffness = 380f
    )

    /** Screen/tab transitions and larger container rearrangements. */
    fun <T> spatialSlow(): SpringSpec<T> = spring(
        dampingRatio = 0.75f,
        stiffness = 200f
    )

    /** Press tint and active color shifts (no overshoot). */
    fun <T> effectsFast(): SpringSpec<T> = spring(
        dampingRatio = Spring.DampingRatioNoBouncy,
        stiffness = 3800f
    )

    /** Fades, elevation tints, and surface color transitions (no overshoot). */
    fun <T> effectsDefault(): SpringSpec<T> = spring(
        dampingRatio = Spring.DampingRatioNoBouncy,
        stiffness = 1600f
    )
}
