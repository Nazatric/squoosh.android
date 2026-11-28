package app.squoosh.android

import android.graphics.Bitmap
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * Before/after slider. The drag is only captured when it starts on the round
 * handle, so vertical scrolling and the system back gesture keep working
 * everywhere else on the image.
 */
@Composable
fun CompareView(
    before: Bitmap,
    after: Bitmap?,
    modifier: Modifier = Modifier,
    beforeLabel: String? = null,
    afterLabel: String? = null,
) {
    var fraction by remember(after) { mutableStateOf(0.5f) }
    val beforeImg = remember(before) { before.asImageBitmap() }
    val afterImg = remember(after) { after?.asImageBitmap() }

    val dragModifier = if (after != null && afterImg != null) {
        Modifier.pointerInput(after) {
            val grabRadius = 64.dp.toPx()
            awaitEachGesture {
                val down = awaitFirstDown(requireUnconsumed = false)
                if (abs(down.position.x - size.width * fraction) > grabRadius) {
                    return@awaitEachGesture
                }
                down.consume()
                while (true) {
                    val event = awaitPointerEvent()
                    val change = event.changes.firstOrNull { it.id == down.id } ?: break
                    if (!change.pressed) break
                    fraction = (change.position.x / size.width).coerceIn(0f, 1f)
                    change.consume()
                }
            }
        }
    } else {
        Modifier
    }

    val a11yModifier = Modifier.semantics {
        if (after != null) {
            contentDescription = "Before and after comparison"
            stateDescription = "${(fraction * 100).roundToInt()} percent of the original shown"
            customActions = listOf(
                CustomAccessibilityAction("Show more of the compressed image") {
                    fraction = (fraction - 0.1f).coerceAtLeast(0f)
                    true
                },
                CustomAccessibilityAction("Show more of the original image") {
                    fraction = (fraction + 0.1f).coerceAtMost(1f)
                    true
                },
            )
        } else {
            contentDescription = "Original image preview"
        }
    }

    Box(modifier = modifier.then(a11yModifier).then(dragModifier)) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val rectBefore = fitRect(before.width, before.height, size.width, size.height)
            if (after != null && afterImg != null) {
                val rectAfter = fitRect(after.width, after.height, size.width, size.height)
                drawImage(
                    image = afterImg,
                    dstOffset = IntOffset(rectAfter.left.roundToInt(), rectAfter.top.roundToInt()),
                    dstSize = IntSize(rectAfter.width.roundToInt(), rectAfter.height.roundToInt()),
                )
                val split = size.width * fraction
                clipRect(left = 0f, top = 0f, right = split, bottom = size.height) {
                    drawImage(
                        image = beforeImg,
                        dstOffset = IntOffset(
                            rectBefore.left.roundToInt(),
                            rectBefore.top.roundToInt(),
                        ),
                        dstSize = IntSize(
                            rectBefore.width.roundToInt(),
                            rectBefore.height.roundToInt(),
                        ),
                    )
                }
                drawLine(
                    color = Color.White.copy(alpha = 0.9f),
                    start = Offset(split, 0f),
                    end = Offset(split, size.height),
                    strokeWidth = 3f,
                )
                val cy = size.height / 2f
                drawCircle(Color.White, radius = 22f, center = Offset(split, cy))
                drawCircle(Color(0xFF5B4DF6), radius = 17f, center = Offset(split, cy))
                drawLine(Color.White, Offset(split - 9f, cy), Offset(split - 4f, cy - 5f), 2f)
                drawLine(Color.White, Offset(split - 9f, cy), Offset(split - 4f, cy + 5f), 2f)
                drawLine(Color.White, Offset(split + 9f, cy), Offset(split + 4f, cy - 5f), 2f)
                drawLine(Color.White, Offset(split + 9f, cy), Offset(split + 4f, cy + 5f), 2f)
            } else {
                drawImage(
                    image = beforeImg,
                    dstOffset = IntOffset(
                        rectBefore.left.roundToInt(),
                        rectBefore.top.roundToInt(),
                    ),
                    dstSize = IntSize(
                        rectBefore.width.roundToInt(),
                        rectBefore.height.roundToInt(),
                    ),
                )
            }
        }
        if (beforeLabel != null) {
            ImageBadge(beforeLabel, Modifier.align(Alignment.TopStart).padding(12.dp))
        }
        if (after != null && afterLabel != null) {
            ImageBadge(afterLabel, Modifier.align(Alignment.TopEnd).padding(12.dp))
        }
    }
}
