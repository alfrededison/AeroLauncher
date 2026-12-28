package com.alfrededison.aerolauncher.desktop

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.VectorConverter
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.State
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.unit.Density
import androidx.compose.ui.util.lerp
import com.alfrededison.aerolauncher.design.Tokens
import com.alfrededison.aerolauncher.glass.BackdropPose
import com.alfrededison.aerolauncher.model.LauncherModel
import kotlinx.coroutines.flow.filterNotNull

/** Chỗ của một trang hay một ô trên màn hình, px. */
data class Placement(val x: Float, val y: Float, val scale: Float) {
    fun inside(corner: Offset) = Placement(x + corner.x * scale, y + corner.y * scale, scale)
}

/** Hình thu nhỏ đang được kéo để đổi thứ tự desktop. */
data class DraggedThumb(val desktop: Long, val corner: Offset)

/**
 * Tính chỗ của mỗi trang: xếp ngang khi dùng, thu thành lưới khi xem tất cả. Cùng một nội dung
 * thật được dời và thu nhỏ, không có ảnh chụp thay thế. Chỉ đọc lúc vẽ.
 */
@Stable
class PagePlacer(private val state: DesktopState) {
    internal lateinit var geometry: DesktopGeometry
    internal lateinit var zoom: State<Float>
    internal lateinit var thumbScale: State<Float>
    internal val spots = mutableMapOf<Long, () -> Offset>()

    var dragged by mutableStateOf<DraggedThumb?>(null)

    /** Dời cả lưới lên khi bàn phím che mất tên đang sửa. */
    var overviewShift by mutableFloatStateOf(0f)

    /** 0 khi đang dùng, 1 khi xem tất cả. */
    val overview: Float get() = zoom.value

    fun place(index: Int, desktop: Long): Placement {
        val x = (index - state.position) * geometry.screen.width
        val zoom = zoom.value
        if (zoom == 0f) return Placement(x, 0f, 1f)
        val spot = spots[desktop]?.invoke() ?: Offset.Zero
        return Placement(lerp(x, spot.x, zoom), lerp(0f, spot.y - overviewShift, zoom), lerp(1f, thumbScale.value, zoom))
    }

    /** Trang này có phần nào nằm trên màn hình không. */
    fun isVisible(index: Int) = zoom.value > 0f || state.isVisible(index)

    /** Hình nền nằm ở đâu khi nhìn từ một ô đang ở [placement]. */
    fun backdrop(density: Density, placement: Placement): BackdropPose {
        val wallpaperX = with(density) { -Tokens.Desktop.wallpaperParallax.toPx() } * state.wallpaperProgress
        return BackdropPose(
            Offset(wallpaperX - placement.x, -placement.y) / placement.scale,
            1 / placement.scale,
        )
    }
}

@Composable
fun rememberPagePlacer(model: LauncherModel, geometry: DesktopGeometry): PagePlacer {
    val placer = remember { PagePlacer(model.desktop) }
    val desktops = model.layout.desktops
    val grid = geometry.overview(overviewSlots(desktops.size))
    placer.geometry = geometry
    placer.zoom = animateFloatAsState(if (model.overview) 1f else 0f, pageMotion(), label = "overview")
    placer.thumbScale = animateFloatAsState(grid.scale, pageMotion(), label = "thumbs")
    desktops.forEachIndexed { index, desktop ->
        key(desktop.id) {
            placer.spots[desktop.id] = rememberGlide(grid.spot(index)) {
                placer.dragged?.takeIf { it.desktop == desktop.id }?.corner
            }
        }
    }
    return placer
}

internal fun overviewSlots(desktops: Int) = if (desktops < Tokens.Desktop.MAX_DESKTOPS) desktops + 1 else desktops

/**
 * Vị trí trượt êm tới [target] mỗi khi [target] đổi. Trong lúc [held] khác null thì bám theo ngón
 * tay, và khi nhả ra thì trượt tiếp từ đúng chỗ đó.
 */
@Composable
internal fun rememberGlide(target: Offset, held: () -> Offset?): () -> Offset {
    val heldNow by rememberUpdatedState(held)
    val position = remember { Animatable(target, Offset.VectorConverter) }
    val isHeld by remember { derivedStateOf { heldNow() != null } }
    LaunchedEffect(target, isHeld) {
        if (isHeld) {
            snapshotFlow { heldNow() }.filterNotNull().collect(position::snapTo)
        } else {
            position.animateTo(target, pageMotion())
        }
    }
    return remember { { heldNow() ?: position.value } }
}
