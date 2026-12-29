package com.alfrededison.aerolauncher.model

import androidx.compose.runtime.Stable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.alfrededison.aerolauncher.R
import com.alfrededison.aerolauncher.apps.AppEntry
import com.alfrededison.aerolauncher.data.AppCategory
import com.alfrededison.aerolauncher.data.LetterOrder
import com.alfrededison.aerolauncher.design.Tokens
import com.alfrededison.aerolauncher.layout.AppKey
import com.alfrededison.aerolauncher.layout.PinPlace
import com.alfrededison.aerolauncher.search.SearchMode
import com.alfrededison.aerolauncher.search.nextLetters
import com.alfrededison.aerolauncher.search.normalizeQuery
import com.alfrededison.aerolauncher.search.searchApps

/** Những gì đang hiện trong menu Start: nhóm, từ khóa và kết quả. */
@Stable
class StartMenuModel(private val launcher: LauncherModel) {
    var query by mutableStateOf("")
        private set
    private var mode by mutableStateOf(SearchMode.Tap)
    var group by mutableStateOf<StartGroup>(StartGroup.Frequent)

    /** Chốt mức hay dùng lúc mở menu, để thứ tự không đổi giữa chừng. */
    private var usage by mutableStateOf<Map<AppKey, Double>>(emptyMap())

    /** Lúc mới cài chưa có lịch sử, nên app ghim và app trên desktop đứng trước. */
    private val mostUsedFirst
        get() = compareByDescending<AppEntry> { usage[it.key] ?: 0.0 }.thenByDescending { it.key in favourites }
    private var favourites = emptySet<AppKey>()

    val searching by derivedStateOf { normalizeQuery(query).isNotEmpty() }

    val rows: List<StartRow> by derivedStateOf {
        val apps = launcher.apps
        if (searching) return@derivedStateOf find(query, mode)
        when (val group = group) {
            StartGroup.Frequent -> frequent(apps)
            StartGroup.All -> apps.plain()
            is StartGroup.Category -> apps.filter { launcher.categoryOf(it) == group.category }.plain()
        }
    }

    /** Các chữ còn bấm được. */
    val letters: Set<Char> by derivedStateOf {
        nextLetters(launcher.apps.map { it.name }, query)
    }

    private fun List<AppEntry>.plain() = map { StartRow(it) }

    /** App ghim đứng đầu, rồi tới vài app mới nhất, còn lại là app hay dùng cho đủ số dòng. */
    private fun frequent(apps: List<AppEntry>): List<StartRow> {
        val pinned = launcher.pinnedApps(PinPlace.Start)
        val new = launcher.newApps.filter { it !in pinned }
        // App có nhiều icon chỉ chiếm một chỗ
        val newest = new.distinctBy { it.key.owner }.take(Tokens.NewApp.MAX_FREQUENT)
        // App mới không lọt vào nhóm trên thì xuống cuối, chỉ hiện khi máy không đủ app khác
        val rest = apps.filter { it !in pinned && it !in newest }.sortedWith(compareBy<AppEntry> { it in new }.then(mostUsedFirst))
        return pinned.map { StartRow(it, pinned = true) } +
            (newest + rest).take(Tokens.StartMenu.FREQUENT_COUNT - pinned.size).plain()
    }

    /** Nhóm cần chấm báo có app mới. Nhóm đang chọn thì không, vì app mới đã sáng ngay trong danh sách. */
    fun hintsNew(group: StartGroup): Boolean = group != this.group && when (group) {
        StartGroup.Frequent -> false
        StartGroup.All -> launcher.newApps.isNotEmpty()
        is StartGroup.Category -> launcher.newApps.any { launcher.categoryOf(it) == group.category }
    }

    private fun find(query: String, mode: SearchMode): List<StartRow> =
        searchApps(launcher.apps, query, mode, { it.name }, { usage[it.key] ?: 0.0 })
            .mapIndexed { index, hit -> StartRow(hit.app, hit.matched, best = index == 0) }

    fun reset(group: StartGroup = StartGroup.Frequent) {
        usage = launcher.usageLevels()
        favourites = (launcher.layout.pins + launcher.layout.items.mapNotNull { it.app }).toSet()
        query = ""
        mode = SearchMode.Tap
        this.group = group
    }

    fun type(text: String) {
        query = text
        mode = SearchMode.Type
    }

    fun tapLetter(letter: Char) {
        val next = query + letter.uppercaseChar()
        val only = find(next, SearchMode.Tap).singleOrNull()
        if (launcher.settings.autoOpen && only != null) {
            launcher.open(only.app.key)
            return
        }
        query = next
        mode = SearchMode.Tap
    }

    fun backspace() {
        query = query.dropLast(1)
    }

    fun switchLetterOrder() {
        val next = when (launcher.settings.letterOrder) {
            LetterOrder.Abc -> LetterOrder.Qwerty
            LetterOrder.Qwerty -> LetterOrder.Abc
        }
        launcher.change(launcher.settings.copy(letterOrder = next))
    }

    fun openBest() {
        rows.firstOrNull { it.best }?.let { launcher.open(it.app.key) }
    }
}

val AppCategory.label: Int
    get() = when (this) {
        AppCategory.Contact -> R.string.category_contact
        AppCategory.Work -> R.string.category_work
        AppCategory.Money -> R.string.category_money
        AppCategory.Fun -> R.string.category_fun
        AppCategory.Travel -> R.string.category_travel
        AppCategory.Shopping -> R.string.category_shopping
        AppCategory.Photo -> R.string.category_photo
        AppCategory.Tool -> R.string.category_tool
    }

val StartGroup.label: Int
    get() = when (this) {
        StartGroup.Frequent -> R.string.group_frequent
        StartGroup.All -> R.string.group_all
        is StartGroup.Category -> category.label
    }
