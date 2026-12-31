package com.alfrededison.aerolauncher.design

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/** Một mốc màu trên dải chuyển, `at` từ 0 đến 1. */
data class Stop(val at: Float, val color: Color)

/** Quầng sáng đều bốn phía, số đo hiểu như `box-shadow: 0 0 blur spread` của CSS. */
data class Glow(val color: Color, val blur: Dp, val spread: Dp)

/** Ba cỡ taskbar. Mọi thứ nằm trên taskbar phải lấy chiều cao từ đây. */
enum class TaskbarSize(
    val height: Dp,
    val start: Dp,
    val taskViewWidth: Dp,
    val cellWidth: Dp,
    val cellHeight: Dp,
    val icon: Dp,
    val iconRadius: Dp,
) {
    Small(64.dp, 46.dp, 40.dp, 44.dp, 46.dp, 33.dp, 8.dp),
    Medium(76.dp, 56.dp, 44.dp, 51.dp, 58.dp, 42.dp, 10.dp),
    Large(88.dp, 66.dp, 46.dp, 62.dp, 70.dp, 51.dp, 12.dp),
}

/**
 * Nơi duy nhất chứa số đo và màu của giao diện.
 *
 * Giá trị lấy từ `design/tokens.json`, được `TokensTest` đối chiếu lại với file đó.
 * Mục có ghi "Main.dc.html" là số có trong bản thiết kế nhưng tokens.json không nhắc tới.
 */
object Tokens {

    object Palette {
        val text = Color(0xFFFFFFFF)
        val textOnLight = Color(0xFF0D2133)
        val matchHighlight = Color(0xFFFFD3AE)
        val wallpaperFallback = Color(0xFF16305E)

        val accent = Color(0xFF5CC3EC)

        /** Chữ phụ trên kính. Main.dc.html. */
        val textSecondary = Color.White.copy(alpha = .86f)
    }

    object Glass {
        val tint = Color(0xFF0E1F4C)
        const val SATURATION = 1.2f

        const val SPECTRUM_ANGLE = 98f
        val widgetSpectrum = spectrum(.081f, .077f)
        val taskbarSpectrum = spectrum(.252f, .24f)
        val startMenuSpectrum = spectrum(.139f, .132f)

        /** `menu.spectrumFactor` 0.4 nhân dải màu của taskbar. */
        val contextMenuSpectrum = spectrum(.1008f, .096f)

        /** Đậm gấp 1,5 lần menu khi giữ. */
        val noticeSpectrum = spectrum(.1512f, .144f)
        val noticeTint = Color(0xFF0E1F4C).copy(alpha = .845f)

        const val STREAK_ANGLE = 118f
        val streak = listOf(
            0f to .18f, .14f to .06f, .146f to .18f, .31f to .12f, .316f to .012f, .37f to .012f,
            .376f to .12f, .43f to .084f, .436f to 0f, .7f to 0f, .706f to .072f, .84f to .036f,
            .846f to 0f, 1f to 0f,
        ).map { (at, alpha) -> Stop(at, Color.White.copy(alpha = alpha)) }

        val borderWidth = 1.dp
        val borderInner = Color.White.copy(alpha = .34f)
        val borderInnerTop = Color.White.copy(alpha = .4f)
        val borderOuter = Color(0xFF030E1A).copy(alpha = .42f)

        /** Taskbar chỉ có viền ở mép trên. Main.dc.html. */
        val taskbarEdgeInner = Color.White.copy(alpha = .5f)
        val taskbarEdgeOuter = Color(0xFF030E1A).copy(alpha = .55f)

        /** Lớp tối phủ desktop khi menu Start mở. */
        val desktopScrim = Color(0xFF05101C).copy(alpha = .3f)

        const val DEFAULT_CLEAR = 95
        const val DEFAULT_BLUR = 4
        const val DEFAULT_SHINE = 60
        const val DEFAULT_SPECTRUM = 60

        // Công thức độ đậm lớp phủ, mục userSettings.clear
        const val TINT_RANGE = .7f
        const val TINT_BASE = .03f
        const val TINT_MAX = .9f
        const val TASKBAR_EXTRA_TINT = .12f
        const val START_MENU_EXTRA_TINT = .30f
        const val START_MENU_EXTRA_BLUR = 13

        // Main.dc.html, khớp với menu.tintAlpha
        const val CONTEXT_MENU_EXTRA_TINT = .52f
        const val CONTEXT_MENU_TINT_MAX = .92f

        /** Lớp tối dưới menu khi giữ. Main.dc.html. */
        val contextMenuScrim = Color(0xFF05101C).copy(alpha = .22f)

        val tints = listOf(tint, Color(0xFF14607F), Color(0xFF5A2350), Color(0xFF30363D))
        const val MAX_PERCENT = 100
        const val MAX_BLUR = 40

        /** Chữ trắng trên kính phải đạt ít nhất mức này. */
        const val MIN_CONTRAST = 4.5f

        private fun spectrum(edge: Float, middle: Float) = listOf(
            Stop(0f, Color(0xFF28AAFF).copy(alpha = edge)),
            Stop(.32f, Color(0xFF6E6EFF).copy(alpha = middle)),
            Stop(.64f, Color(0xFFE150BE).copy(alpha = middle)),
            Stop(1f, Color(0xFFFF8C46).copy(alpha = edge)),
        )
    }

    object Radius {
        val widget = 10.dp
        val startMenuTop = 10.dp
        val button = 5.dp
        val listPane = 6.dp
        val searchField = 6.dp
        val desktopIcon = 12.dp
        val listIcon = 8.dp
        val pageThumbnail = 8.dp
        val contextMenu = 8.dp

        /** Nút to trên kính. Main.dc.html. */
        val largeButton = 6.dp
    }

    /** Cách vẽ lại icon của app cho đồng đều. */
    object Icon {
        /** Icon kiểu cũ nằm gọn trên nền trắng. */
        const val LEGACY_SCALE = .72f

        /** Kiểu icon kính. Main.dc.html. */
        const val GLASS_ANGLE = 150f
        val glass = listOf(
            Stop(0f, Color.White.copy(alpha = .4f)),
            Stop(.6f, Color.White.copy(alpha = .1f)),
            Stop(1f, Color.White.copy(alpha = .2f)),
        )
    }

    object Desktop {
        val wallpaperParallax = 180.dp

        val indicatorHeight = 3.dp
        val indicatorActive = 26.dp
        val indicatorInactive = 14.dp
        val indicatorGap = 5.dp

        /** Khoảng cách tới mép trên taskbar. */
        val indicatorAboveTaskbar = 10.dp

        /** Main.dc.html. */
        val indicatorInactiveColor = Color.White.copy(alpha = .42f)
        const val INDICATOR_MS = 250

        val icon = 56.dp

        // Main.dc.html
        val iconTop = 8.dp
        val iconLabelGap = 6.dp
        val iconGlyphRim = Color.White.copy(alpha = .26f)
        val labelShadow = Color(0xFF040E1A).copy(alpha = .75f)
        const val LABEL_SHADOW_Y = 1f
        const val LABEL_SHADOW_BLUR = 3f
        val emptyTextWidth = 270.dp
        const val MAX_DESKTOPS = 9
        const val MAX_NAME_LENGTH = 18
    }

    /** Lưới đặt icon và widget, trên khung 412 x 869. */
    object Grid {
        val cellWidth = 100.dp
        val halfRowHeight = 52.dp
        val originX = 6.dp
        val originY = 42.dp
        val widgetInset = 6.dp
        const val COLUMNS = 4

        /** Một icon chiếm một cột, hai nửa hàng. */
        const val ICON_HALF_ROWS = 2

        /** Số nửa hàng của khung thiết kế 412 x 869, dùng khi chưa đo được màn hình. */
        const val USUAL_HALF_ROWS = 14
    }

    /** Chế độ sắp xếp và kéo thả. */
    object Edit {
        val selection = Color(0xFF5CC3EC)
        val handle = 14.dp
        val handleTouch = 44.dp
        val handleRing = Color(0xFF1B6FA0)
        val remove = Color(0xFFC9403A)
        val configure = Color(0xFF1B6FA0)
        val dropTrashActive = Color(0xFFD6423C).copy(alpha = .85f)

        // Main.dc.html
        val dropPinActive = Color(0xFF5CC3EC).copy(alpha = .55f)
        val dropIdle = Color.White.copy(alpha = .1f)
        val selectionWidth = 2.dp
        val selectionRadius = 12.dp
        val iconFrame = Color.White.copy(alpha = .22f)
        val ghostInset = 4.dp
        val ghostFill = Color(0xFF5CC3EC).copy(alpha = .18f)
        val handleRadius = 3.dp
        val handleRingWidth = 2.dp
        val removeButton = 28.dp
        val removeGlyph = 16.dp
        val removeRadius = 6.dp
        val removeBorder = Color.White.copy(alpha = .5f)

        /** Tâm nút gỡ, tính từ góc trên phải của ô. */
        val removeCenterX = 12.dp
        val removeCenterY = 8.dp
        const val LIFT_SCALE = 1.04f
        const val LIFT_ALPHA = .92f
        val dot = Color.White.copy(alpha = .5f)
        val dotRadius = 1.75.dp

        /** Vùng thả bắt đầu cao hơn taskbar một chút. */
        val dropMargin = 6.dp
        val barButtonHeight = 50.dp
        val barButtonPadding = 17.dp
        val barButtonGap = 9.dp
        val barGlyph = 21.dp

        /** Từ bề ngang này, tính ở cỡ chữ thường, thanh nút đủ chỗ cho mọi hình và nút Hoàn tác. */
        val roomyWidth = 400.dp
    }

    /** Màn hình xem tất cả desktop. Main.dc.html. */
    object Overview {
        val scrim = Color(0xFF05101C).copy(alpha = .42f)
        const val SCALE_FEW = .385f
        const val SCALE_MANY = .245f

        /** Nhiều hơn số ô này thì xếp 3 cột. */
        const val FEW_SLOTS = 4
        const val COLUMNS_FEW = 2
        const val COLUMNS_MANY = 3

        /** Tính từ gốc lưới, để lùi theo thanh trạng thái thật. */
        val top = 62.dp
        val labelStepFew = 42.dp
        val labelStepMany = 34.dp
        val labelGap = 6.dp
        val labelHeight = 28.dp
        val headerStart = 26.dp
        val headerEnd = 18.dp
        val headerHeight = 44.dp
        val buttonPadding = 18.dp
        val frameRadius = 20.dp
        val frameFill = Color.White.copy(alpha = .1f)
        val currentRing = 6.dp
        val currentRingColor = Color.White.copy(alpha = .92f)
        val otherRing = 3.dp
        val otherRingColor = Color.White.copy(alpha = .24f)
        val delete = 26.dp
        val deleteGlyph = 15.dp
        val deleteTouch = 44.dp
        val deleteX = (-26).dp
        val deleteY = (-18).dp
        val addFill = Color.White.copy(alpha = .07f)
        val addBorder = Color.White.copy(alpha = .55f)
        val addBorderWidth = 1.5.dp
        val addDash = 4.dp
        val addGlyph = 30.dp
        val addGap = 10.dp
        val nameFill = Color(0xFF04101C).copy(alpha = .6f)
        val namePadding = 8.dp
        val nameRadius = 5.dp
    }

    object Taskbar {
        val paddingHorizontal = 8.dp
        val defaultSize = TaskbarSize.Medium

        /** Chủ dự án chọn 2, tokens.json là 6. App ghim đứng yên, phần vừa mở cuộn ngang. */
        const val MAX_PINNED = 2
        val cellGap = 6.dp
        val recentLineWidth = 8.dp
        val recentLineHeight = 3.dp
        val recentLineBottom = 4.dp

        // Main.dc.html
        val startGap = 5.dp
        val separatorWidth = 1.dp
        val separatorStart = 4.dp
        val separatorEnd = 6.dp
        val separatorInset = 36.dp
        val separator = Color.White.copy(alpha = .32f)
        const val TASK_VIEW_GLYPH_RATIO = .72f
        val iconLift = 5.dp
        val recentLineRadius = 2.dp

        /** Không tính app đã ghim. Bản thiết kế là 7. */
        const val RECENT_LIMIT = 6
        val menuOffsetX = 60.dp
        val editGap = 8.dp
    }

    /** Số thông báo ở góc icon. Chưa có trong bản thiết kế, màu và viền theo nút gỡ. */
    object Badge {
        const val MAX = 99
        val fill = Edit.remove
        val border = Edit.removeBorder
        val height = 18.dp
        val paddingHorizontal = 5.dp

        /** Nhô ra ngoài góc icon. */
        val overhang = 5.dp
    }

    /** Làm nổi app mới cài trong menu Start. Chưa có trong bản thiết kế. */
    object NewApp {
        /** Quá số ngày này thì thôi là mới, dù chưa mở. */
        const val DAYS = 7

        /** Số app mới được chen vào nhóm Hay dùng, ngay dưới app ghim. */
        const val MAX_FREQUENT = 2
        val iconGlow = Glow(Color(0xFFB2E2FF).copy(alpha = .9f), blur = 13.dp, spread = 3.dp)
        val iconRim = Color.White.copy(alpha = .55f)

        /** Dòng chữ dưới tên app. Màu ấm để nổi trên nền lạnh, nhất là khi icon trắng làm chìm quầng sáng. */
        val label = Color(0xFFFFD978)

        /** Chấm ở cuối dòng của nhóm có app mới. */
        val dot = 6.dp
        val dotFill = Color(0xFFE4F5FF)
        val dotGlow = Glow(Color(0xFFB2E2FF).copy(alpha = .8f), blur = 7.dp, spread = 3.dp)

        /** Khoảng hở ít nhất giữa tên nhóm và chấm. */
        val dotGap = 4.dp

        /** Tên nhóm dài thì chấm lùi ra tới sát mép này, để không chiếm chỗ của chữ. */
        val dotEnd = 2.dp
    }

    /** Menu hiện khi giữ. */
    object ContextMenu {
        val width = 226.dp
        val rowHeight = 44.dp
        val headHeight = 52.dp

        // Main.dc.html
        val padding = 4.dp
        val screenMargin = 8.dp
        val minTop = 48.dp
        val taskbarGap = 6.dp
        val rowPadding = 10.dp

        /** Hẹp hơn đầu dòng, để dòng dài nhất vừa đủ chỗ. */
        val rowEnd = 4.dp
        val rowGap = 13.dp
        val glyph = 20.dp
        val headGap = 11.dp
        val headIcon = 34.dp
        val itemOffsetX = 14.dp
        val separator = Color.White.copy(alpha = .22f)
        val popDistance = 8.dp
        const val POP_MS = 140
        const val MAX_SHORTCUTS = 4
    }

    /** Hộp hỏi khi app khác xin thêm lối tắt. Chưa có trong bản thiết kế. */
    object AddShortcut {
        val width = 340.dp
        val margin = 16.dp
        val padding = 18.dp
        val gap = 18.dp
        val iconGap = 14.dp
        val buttonGap = 8.dp
    }

    /** Thông báo ở góc trên phải, trượt vào từ mép phải. */
    object Toast {
        val height = 52.dp
        val margin = 8.dp

        /** Khoảng hở dưới thanh trạng thái. */
        val top = 11.dp
        val paddingHorizontal = 12.dp
        val paddingVertical = 4.dp
        val radius = 9.dp

        val icon = 30.dp
        val glyph = 24.dp
        val iconGap = 11.dp
        val textPadding = 6.dp
        val done = Color(0xFF5CC3EC)
        val error = Color(0xFFFFC35C)

        val undoGap = 16.dp
        val undoHeight = 34.dp
        val undoPadding = 13.dp

        /** Ánh sáng chạy ngang như thanh tiến trình của Windows 7: dải xanh rộng, giữa có quầng trắng. */
        val light = Color(0xFF5ABCF5).copy(alpha = .36f)
        val lightCore = Color.White.copy(alpha = .28f)

        /** Từ giữa dải sáng tới chỗ tắt hẳn: một phần bề ngang của thông báo, nhưng không hẹp quá. */
        const val LIGHT_REACH = .34f
        val lightMinReach = 90.dp

        /** Vuốt ngang quá quãng này rồi nhả tay thì thông báo bay đi. */
        val dismissDistance = 14.dp

        /** Bản thiết kế là 1800, thêm cho thời gian trượt vào. */
        const val SHORT_MS = 2500L
        const val UNDO_MS = 7000L
    }

    /** Bảng trượt lên từ taskbar: thêm widget và cài đặt. Main.dc.html. */
    object Sheet {
        val headerHeight = 44.dp
        val headerStart = 14.dp
        val closeWidth = 52.dp
        val closeHeight = 34.dp
        val closeGlyph = 18.dp
        val closeRadius = 6.dp
        val closeFill = Color(0xFFC9403A).copy(alpha = .92f)
        val closeBorder = Color.White.copy(alpha = .42f)
        val gap = 6.dp
    }

    object WidgetSheet {
        val height = 560.dp
        val ownersWidth = 118.dp
        val ownerHeight = 78.dp
        val ownerIcon = 36.dp
        val ownerGap = 6.dp
        val ownerSpacing = 2.dp
        val panePadding = 10.dp
        val shelfSpacing = 18.dp
        val previewGap = 9.dp
        val previewMaxWidth = 250.dp
        val previewMaxHeight = 300.dp
        val addPadding = 16.dp
    }

    /** Bảng xếp nhiều app vào danh mục cùng lúc. Theo ảnh chủ dự án vẽ, không có trong Main.dc.html. */
    object SortSheet {
        val height = 744.dp

        /** Hai dòng chữ kèm nút: trên lưới app và trên các nhóm. */
        val rowHeight = 32.dp
        val statusGap = 6.dp
        val hintGap = 8.dp
        val rowStart = 8.dp
        val rowEnd = 4.dp
        val buttonPadding = 12.dp
        val buttonGap = 6.dp
        val renameGlyph = 16.dp
        const val MAX_NAME_LENGTH = 18

        const val COLUMNS = 4
        val cellHeight = 86.dp
        val cellGap = 4.dp
        val panePadding = 6.dp
        val icon = 48.dp
        val iconRadius = 10.dp
        val iconTop = 8.dp
        val labelGap = 5.dp
        val cellRadius = 6.dp
        val chosenFill = Palette.accent.copy(alpha = .45f)
        val chosenBorder = Color(0xFF94D6FF)
        val chosenBorderWidth = 1.5.dp
        val check = 24.dp
        val checkGlyph = 14.dp

        /** Tâm dấu chọn, tính từ góc trên phải của icon. */
        val checkX = (-2.5).dp
        val checkY = 5.dp
        val markRing = Palette.wallpaperFallback
        val markRingWidth = 2.dp

        /** App đang được nhấc lên thì mờ đi ở chỗ cũ. */
        const val LIFTED_ALPHA = .35f

        const val TILE_COLUMNS = 3
        val tileHeight = 64.dp
        val tileGap = 6.dp
        val tilePadding = 9.dp
        val tileIcon = 19.dp
        val tileIconRadius = 5.dp
        val tileIconGap = 3.dp
        const val MAX_TILE_ICONS = 5
        val nameMin = 9.sp
        val nameStep = .5.sp
        val viewedBorder = Color.White.copy(alpha = .9f)
        val viewedBorderWidth = 1.5.dp

        /** Nhóm nhận thả được, và nhóm đang ở dưới ngón tay. */
        val readyFill = Palette.accent.copy(alpha = .16f)
        val readyBorder = Color(0xFF7CC4F0)
        val overFill = Palette.accent.copy(alpha = .62f)
        val overBorderWidth = 2.dp
        val overGrow = 3.dp
        const val CLOSED_ALPHA = .45f

        /** Chồng app đang kéo, đáy nằm trên ngón tay chừng này. */
        val pileAbove = 22.dp
        val pileIcon = 52.dp
        val pileStepX = 9.dp
        val pileStepY = 5.dp
        const val PILE_SHOWN = 3
        val pileCount = 28.dp
    }

    /** Lịch sử thông báo. Chưa có trong bản thiết kế. */
    object HistorySheet {
        val groupingBottom = 6.dp
        val titleTop = 12.dp
        val titleBottom = 4.dp
        val rowPadding = 8.dp
        val rowGap = 12.dp
        val icon = 36.dp

        /** Đủ đọc một tin nhắn vừa phải mà một thông báo dài không chiếm hết bảng. */
        const val MAX_LINES = 6
    }

    object SettingsSheet {
        /** Bản thiết kế là 372, thêm chỗ cho dòng tên trên bốn ô hình nền. */
        val contentHeight = 396.dp
        val bottomPadding = 12.dp
        val contentTop = 10.dp
        val contentSide = 16.dp
        val tabHeight = 44.dp
        val tabLine = 3.dp
        val tabBorder = Color.White.copy(alpha = .22f)
        val labelWidth = 84.dp
        val valueWidth = 46.dp
        val rowGap = 10.dp
        val sliderRow = 44.dp
        val choiceRow = 50.dp
        val wallpaperTitle = 28.dp
        val toggleRow = 52.dp
        val pinRow = 48.dp
        val pinIcon = 34.dp
        val tintWidth = 50.dp
        val tintSwatchWidth = 42.dp
        val tintSwatchHeight = 30.dp
        val wallpaperHeight = 46.dp
        val wallpaperGap = 5.dp

        /** Số ô thấy được khi đã có ảnh riêng. Ló một phần ô sau để biết còn vuốt được. */
        const val WALLPAPERS_SHOWN = 4.1f
        val photoRemoveTouch = 32.dp
        val photoRemove = 20.dp

        /** Nút xóa nhô ra ngoài góc ô ảnh. */
        val photoRemoveOverhang = 7.dp
        val photoRemoveGlyph = 12.dp
        val pickedRing = 2.dp
        val sectionTop = 10.dp
        val sectionBottom = 8.dp

        /** Đường kẻ chia các nhóm trong một tab. */
        val groupLine = Color.White.copy(alpha = .22f)
        val groupLineGap = 8.dp
        val sliderTrack = 6.dp
        val sliderThumb = 16.dp
        val sliderRest = Color(0xFF3B3B3B)
        val segmentPadding = 16.dp
        val segmentGap = 4.dp
        const val DISABLED_ALPHA = .35f
        val switchWidth = 48.dp
        val switchHeight = 28.dp
        val switchPadding = 4.dp
        val switchRadius = 7.dp
        val switchKnob = 20.dp
        val switchKnobRadius = 4.dp
        val switchOff = Color.White.copy(alpha = .16f)
        const val SWITCH_MS = 150
    }

    object Start {
        val ring = 2.5.dp
        const val RING_START_ANGLE = 210f
        val ringColors = listOf(
            Color(0xFF4CC4FF), Color(0xFF8F8BFF), Color(0xFFEE6CC0), Color(0xFFFFA257),
            Color(0xFFFFE08A), Color(0xFF7FE6D0), Color(0xFF4CC4FF),
        )
        const val FILL_CENTER_X = .5f
        const val FILL_CENTER_Y = 1.04f
        val fill = listOf(
            Stop(0f, Color(0xFF5CCDF5).copy(alpha = .95f)),
            Stop(.42f, Color(0xFF2C64CD).copy(alpha = .85f)),
            Stop(.88f, Color(0xFF102058).copy(alpha = .9f)),
        )
        val fillOpen = listOf(
            Stop(0f, Color(0xFF96ECFF)),
            Stop(.48f, Color(0xFF3A8CF0).copy(alpha = .95f)),
            Stop(1f, Color(0xFF263EA0).copy(alpha = .95f)),
        )

        // Main.dc.html
        const val GLYPH_RATIO = .64f
        val innerRing = 1.dp
        val innerRingColor = Color.White.copy(alpha = .3f)
        val innerRingOpenColor = Color.White.copy(alpha = .5f)
        val outerRingOpen = 2.dp
        val outerRingOpenColor = Color.White.copy(alpha = .55f)
    }

    object StartMenu {
        val marginHorizontal = 4.dp
        val padding = 8.dp
        val height = 660.dp
        val rowHeight = 48.dp
        val bestRowHeight = 54.dp
        val listIcon = 36.dp
        val categoryWidth = 112.dp
        val categoryHeight = 44.dp
        val letterHeight = 44.dp
        const val LETTER_COLUMNS = 9
        val letterGapX = 4.dp
        val letterGapY = 5.dp
        const val LETTER_DISABLED_ALPHA = .32f
        val searchHeight = 46.dp

        // Main.dc.html
        val gap = 8.dp
        val riseDistance = 36.dp
        val riseEasing = listOf(.2f, .8f, .2f, 1f)
        val columnGap = 6.dp
        val panePadding = 4.dp
        val rowStart = 7.dp
        val rowEnd = 12.dp
        val rowGap = 12.dp
        val pickTitleHeight = 32.dp
        val pickHeight = 700.dp
        val keyboardHeight = 430.dp
        /** Số dòng của nhóm Hay dùng, gồm cả app ghim. */
        const val FREQUENT_COUNT = 9

        /** App ghim đứng đầu nhóm Hay dùng. Chưa có trong bản thiết kế. */
        const val MAX_PINNED = 3
        val pinnedLine = Color.White.copy(alpha = .22f)

        /** Tiêu đề nhóm kết quả kiểu Windows 7. */
        val resultHeaderHeight = 28.dp
        val resultHeaderGap = 10.dp
        val emptyPadding = 14.dp
        val rowBest = Color.White.copy(alpha = .15f)
        val letterFill = Color.White.copy(alpha = .15f)
        val letterOffBorder = Color.White.copy(alpha = .08f)
        val backspaceFill = Color(0xFF05101C).copy(alpha = .42f)
        val backspaceGlyph = 22.dp
        val fieldFill = Color(0xFF04101C).copy(alpha = .46f)
        val fieldBorder = Color.White.copy(alpha = .24f)
        val fieldLine = 2.dp
        val fieldStart = 14.dp
        val fieldEnd = 44.dp
        val fieldGlyph = 21.dp
        val fieldGlyphEnd = 13.dp
        val placeholder = Color.White.copy(alpha = .8f)
        val settingsFill = Color.White.copy(alpha = .1f)
        val settingsGlyph = 24.dp

        /** Nút lịch sử thông báo. Chưa có trong bản thiết kế. */
        val historyPadding = 10.dp
        val historyGap = 7.dp
    }

    /** Nút và khung nhỏ đặt trên kính. Main.dc.html. */
    object Control {
        val fill = Color.White.copy(alpha = .13f)
        val fillSelected = Color.White.copy(alpha = .2f)
        val border = Color.White.copy(alpha = .3f)
        val paneFill = Color.White.copy(alpha = .08f)
        val paneBorder = Color.White.copy(alpha = .2f)
        val borderWidth = 1.dp
        val fillPressed = Color.White.copy(alpha = .24f)
        val headerFill = Color.White.copy(alpha = .16f)
        val headerBorder = Color.White.copy(alpha = .26f)
        val solid = Color.White.copy(alpha = .94f)
        val touch = 44.dp
        val clear = Color.Transparent
    }

    object Type {
        val heading = 22.sp
        val letter = 18.sp
        val title = 16.sp
        val row = 15.sp
        val body = 14.sp
        val small = 13.sp
        val label = 12.sp
        val badge = 11.sp
        val labelLine = 16.sp
        val noteLine = 19.sp
        val emptyLine = 25.sp
    }

    object Motion {
        const val START_MENU_ENTER_MS = 200
        const val PAGE_MS = 380

        /** Thông báo trượt vào và trượt ra. */
        const val NOTICE_ENTER_MS = 260
        const val NOTICE_EXIT_MS = 220

        /** Một lượt ánh sáng chạy qua thông báo, và quãng nghỉ trước lượt sau. */
        const val NOTICE_LIGHT_MS = 1500
        const val NOTICE_LIGHT_REST_MS = 600

        /** Danh sách và cột nhóm mờ đi, để lộ khung kết quả khi bắt đầu tìm. Đo từ Windows 7. */
        const val SEARCH_MS = 200

        /** Gõ thêm chữ thì dòng cũ mờ đi, dòng mới hiện lên muộn hơn một chút để chữ không đè lên nhau. */
        const val ROW_EXIT_MS = 100
        const val ROW_ENTER_MS = 120
        const val ROW_ENTER_DELAY_MS = 40
        val pageEasing = listOf(.2f, .85f, .25f, 1f)
    }

    object Gesture {
        val pageSwipeDistance = 50.dp
        val swipeUpDistance = 50.dp

        /** Mở ngay khi đủ quãng này, không chờ nhấc tay. */
        val swipeDownDistance = 40.dp
        const val EDGE_RESISTANCE = .25f

        /** Quãng di trước khi biết là vuốt ngang hay dọc. Main.dc.html. */
        val axisLockDistance = 10.dp

        const val LONG_PRESS_MS = 420L
        val longPressSlop = 10.dp
        val dragEdgeWidth = 16.dp
        const val DRAG_EDGE_DWELL_MS = 550L
    }
}
