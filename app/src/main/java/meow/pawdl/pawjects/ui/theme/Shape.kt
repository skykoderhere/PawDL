package meow.pawdl.pawjects.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Shapes
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

val PawDLShapes = Shapes(
    extraSmall = RoundedCornerShape(6.dp),
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(20.dp),
    extraLarge = RoundedCornerShape(24.dp)
)

/**
 * Connected / grouped card shape helper for M3 Expressive stacked surfaces.
 *
 * - Single item: [outer] on all four corners.
 * - First item: [outer] on top, [inner] on bottom.
 * - Middle items: [inner] on all four corners.
 * - Last item: [inner] on top, [outer] on bottom.
 */
fun groupedItemShape(
    index: Int,
    count: Int,
    outer: Dp = 24.dp,
    inner: Dp = 6.dp
): RoundedCornerShape = when {
    count <= 1 -> RoundedCornerShape(outer)
    index <= 0 -> RoundedCornerShape(
        topStart = outer,
        topEnd = outer,
        bottomStart = inner,
        bottomEnd = inner
    )
    index >= count - 1 -> RoundedCornerShape(
        topStart = inner,
        topEnd = inner,
        bottomStart = outer,
        bottomEnd = outer
    )
    else -> RoundedCornerShape(inner)
}
