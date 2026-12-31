package com.alfrededison.aerolauncher.model

import androidx.compose.runtime.Stable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.geometry.Offset
import com.alfrededison.aerolauncher.apps.AppEntry
import com.alfrededison.aerolauncher.data.AppCategory
import com.alfrededison.aerolauncher.design.Tokens
import com.alfrededison.aerolauncher.layout.AppKey

/** Chồng app đang kéo. [front] là app được giữ, [over] là nhóm sẽ nhận nếu thả lúc này. */
data class SortLift(val front: AppKey, val over: AppCategory? = null)

/** Lần chuyển gần nhất, còn hoàn tác được. [before] là danh mục tự chọn trước đó của từng app, null là chưa chọn. */
class SortMove(val before: Map<AppKey, AppCategory?>, val to: AppCategory)

/** Bảng sắp xếp danh mục: nhóm đang xem, các app đang chọn và chồng app đang kéo. Nhóm null là ô Chưa rõ. */
@Stable
class SortModel(private val launcher: LauncherModel) {
    var group by mutableStateOf<AppCategory?>(null)
        private set
    private var chosen by mutableStateOf<Set<AppKey>>(emptySet())
    var lift by mutableStateOf<SortLift?>(null)
        private set
    /** Chỗ ngón tay đang kéo, tính trong màn hình. Tách khỏi [lift] để cả bảng không phải dựng lại theo từng nhích tay. */
    var finger by mutableStateOf(Offset.Zero)
        private set
    var lastMove by mutableStateOf<SortMove?>(null)
        private set

    /** Tên đang gõ cho nhóm đang xem. Null khi không đổi tên. */
    var newName by mutableStateOf<String?>(null)
        private set

    /** Chốt mức hay dùng lúc mở bảng, giống menu Start. */
    private var usage by mutableStateOf<Map<AppKey, Double>>(emptyMap())

    /** Danh sách app của launcher đã xếp theo tên, nên mỗi nhóm cũng vậy. */
    private val members by derivedStateOf { launcher.apps.groupBy(launcher::knownCategoryOf) }

    /** Các app đang hiện trong lưới. */
    val apps: List<AppEntry> get() = appsIn(group)

    /** Chỉ gồm app còn trong nhóm đang xem, vì app có thể bị gỡ khỏi máy trong lúc chọn. */
    val selected: List<AppEntry> by derivedStateOf { apps.filter { it.key in chosen } }

    fun appsIn(group: AppCategory?): List<AppEntry> = members[group].orEmpty()

    /** Vài app hay dùng nhất, để nhận ra nhóm. */
    fun topApps(group: AppCategory?): List<AppEntry> =
        appsIn(group).sortedByDescending { usage[it.key] ?: 0.0 }.take(Tokens.SortSheet.MAX_TILE_ICONS)

    fun nameOf(category: AppCategory) = launcher.nameOf(category)

    fun isSelected(app: AppEntry) = app.key in chosen

    fun reset(app: AppEntry? = null) {
        usage = launcher.usageLevels()
        group = app?.let(launcher::knownCategoryOf)
        chosen = setOfNotNull(app?.key)
        lift = null
        lastMove = null
        newName = null
    }

    fun select(app: AppEntry, on: Boolean) {
        finishRename()
        if (isSelected(app) == on) return
        chosen = if (on) chosen + app.key else chosen - app.key
        lastMove = null
    }

    fun toggle(app: AppEntry) = select(app, !isSelected(app))

    /** Đang chọn app thì bỏ chọn, chưa chọn thì chọn hết nhóm đang xem. */
    fun toggleAll() {
        if (lift != null) return
        finishRename()
        chosen = if (selected.isEmpty()) apps.mapTo(mutableSetOf()) { it.key } else emptySet()
        lastMove = null
    }

    /** Đang chọn app thì chạm nhóm chỉ bỏ chọn, để không lỡ tay chuyển nhầm. Muốn chuyển thì phải kéo thả. */
    fun tapGroup(tapped: AppCategory?) {
        finishRename()
        when {
            lift != null -> Unit
            selected.isNotEmpty() -> chosen = emptySet()
            tapped != group -> {
                group = tapped
                chosen = emptySet()
                lastMove = null
            }
        }
    }

    /** Ô Chưa rõ không phải danh mục nên không đổi tên được. */
    fun startRename() {
        newName = nameOf(group ?: return)
    }

    fun typeName(name: String) {
        if (newName != null) newName = name
    }

    /** Lưu tên đang gõ. Làm việc khác trong bảng hay đóng bảng cũng là lưu, chỉ nút Back mới bỏ. */
    fun finishRename() {
        val name = newName ?: return
        newName = null
        group?.let { launcher.renameCategory(it, name) }
    }

    fun cancelRename() {
        newName = null
    }

    /** Ô Chưa rõ và nhóm đang xem không nhận thả. */
    fun accepts(target: AppCategory?) = target != null && target != group

    /** Nhấc cả chồng đang chọn. [app] chưa được chọn thì thêm vào chồng. */
    fun startLift(app: AppEntry, finger: Offset) {
        select(app, true)
        this.finger = finger
        lift = SortLift(app.key)
    }

    /** [over] là nhóm dưới ngón tay, null khi không ở trên nhóm nào. */
    fun moveLift(finger: Offset, over: AppCategory?) {
        val current = lift ?: return
        this.finger = finger
        lift = current.copy(over = over?.takeIf(::accepts))
    }

    /** Thả ngoài nhóm thì giữ nguyên lựa chọn. */
    fun dropLift() {
        val target = lift?.over
        lift = null
        if (target != null) moveSelected(target)
    }

    fun cancelLift() {
        lift = null
    }

    /** Chuyển không cần kéo, cho trình đọc màn hình. Cũng gồm cả chồng đang chọn như khi giữ [app]. */
    fun move(app: AppEntry, to: AppCategory) {
        select(app, true)
        moveSelected(to)
    }

    private fun moveSelected(to: AppCategory) {
        val keys = selected.map { it.key }
        chosen = emptySet()
        if (keys.isEmpty() || !accepts(to)) return
        lastMove = SortMove(keys.associateWith(launcher::chosenCategory), to)
        launcher.setCategories(keys.associateWith { to })
    }

    /** App đã được đổi danh mục ở chỗ khác sau lần chuyển này thì để yên. */
    fun undo() {
        finishRename()
        val move = lastMove ?: return
        lastMove = null
        launcher.setCategories(move.before.filterKeys { launcher.chosenCategory(it) == move.to })
    }

    companion object {
        /** Theo thứ tự các ô: Chưa rõ rồi tới các danh mục. */
        val groups: List<AppCategory?> = listOf(null) + AppCategory.entries
    }
}
