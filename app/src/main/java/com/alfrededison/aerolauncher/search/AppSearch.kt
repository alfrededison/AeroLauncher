package com.alfrededison.aerolauncher.search

import java.text.Normalizer

/** Tên app đã chuẩn hóa sẵn một lần, để lọc không phải làm lại ở mỗi phím bấm. */
class SearchName(name: String) {
    /** Dạng ghép sẵn (NFC). Mọi vị trí khớp tính theo chuỗi này. */
    val display: String = Normalizer.normalize(name, Normalizer.Form.NFC)

    /** Bỏ dấu, chữ thường, dài đúng bằng [display]. */
    val low: String

    /** Vị trí các đầu từ: ký tự đầu, sau khoảng trắng, và chữ hoa đứng sau chữ thường. */
    val heads: IntArray

    init {
        val plain = plain(display)
        low = plain.lowercaseEach()
        heads = plain.indices.filter { i ->
            i == 0 || plain[i - 1] == ' ' || (plain[i] in 'A'..'Z' && plain[i - 1] in 'a'..'z')
        }.toIntArray()
    }
}

enum class SearchMode {
    /** Gõ bàn phím: khớp mờ theo thứ tự ký tự. */
    Type,

    /** Bấm bảng chữ cái: mỗi chữ phải liền sau chữ trước hoặc mở đầu một từ phía sau. */
    Tap,
}

/** [matched] là vị trí các ký tự khớp trong [SearchName.display], để tô đậm. */
class SearchHit<T>(val app: T, val matched: List<Int>)

fun normalizeQuery(query: String): String =
    plain(Normalizer.normalize(query, Normalizer.Form.NFC)).lowercaseEach().filterNot { it.isWhitespace() }

/** Kết quả tốt nhất đứng đầu. [usage] là mức hay dùng, từ 0 đến 9. */
fun <T> searchApps(
    apps: List<T>,
    query: String,
    mode: SearchMode,
    name: (T) -> SearchName,
    usage: (T) -> Double,
): List<SearchHit<T>> {
    val q = normalizeQuery(query)
    if (q.isEmpty()) return emptyList()
    return apps
        .mapNotNull { app ->
            val match = fuzzy(name(app), q) ?: return@mapNotNull null
            if (mode == SearchMode.Tap && ends(name(app), q).isEmpty()) return@mapNotNull null
            SearchHit(app, match.positions()) to match.score + usage(app) * USAGE_WEIGHT
        }
        .sortedByDescending { it.second }
        .map { it.first }
}

/** Các chữ còn dẫn tới ít nhất một app sau từ khóa hiện tại, chữ thường không dấu. */
fun nextLetters(names: List<SearchName>, query: String): Set<Char> {
    val q = normalizeQuery(query)
    val letters = mutableSetOf<Char>()
    for (name in names) {
        if (q.isEmpty()) {
            name.heads.forEach { letters += name.low[it] }
            continue
        }
        for (end in ends(name, q)) {
            name.low.getOrNull(end + 1)?.takeIf { it != ' ' }?.let { letters += it }
            name.heads.forEach { if (it > end) letters += name.low[it] }
        }
    }
    return letters
}

private const val USAGE_WEIGHT = .15

/** Các vị trí có thể của chữ cuối cùng khi bấm chữ. Rỗng nghĩa là không khớp. */
private fun ends(name: SearchName, q: String): Set<Int> {
    var set = name.heads.filter { name.low[it] == q[0] }.toSet()
    for (k in 1 until q.length) {
        val next = mutableSetOf<Int>()
        for (p in set) {
            if (name.low.getOrNull(p + 1) == q[k]) next += p + 1
            name.heads.forEach { if (it > p && name.low[it] == q[k]) next += it }
        }
        set = next
    }
    return set
}

private class Match(val score: Double, val at: Int, val rest: Match?) {
    fun positions(): List<Int> = generateSequence(this) { it.rest }.filter { it.at >= 0 }.map { it.at }.toList()
}

private fun fuzzy(name: SearchName, q: String): Match? {
    val low = name.low
    if (q.length > low.length) return null
    val isHead = BooleanArray(low.length).also { heads -> name.heads.forEach { heads[it] = true } }
    val end = Match(0.0, -1, null)
    val width = low.length + 1
    val known = BooleanArray(q.length * width)
    val memo = arrayOfNulls<Match>(q.length * width)

    // [from] luôn là vị trí ngay sau ký tự vừa khớp
    fun go(k: Int, from: Int): Match? {
        if (k == q.length) return end
        val id = k * width + from
        if (known[id]) return memo[id]
        var best: Match? = null
        for (i in from until low.length) {
            if (low[i] != q[k]) continue
            val rest = go(k + 1, i + 1) ?: continue
            val adjacent = k > 0 && i == from
            val score = rest.score + 1 + (if (isHead[i]) 4 else 0) + (if (adjacent) 3 else 0) - i * .05
            if (best == null || score > best.score) best = Match(score, i, rest)
        }
        known[id] = true
        memo[id] = best
        return best
    }
    return go(0, 0)
}

/** Bỏ dấu từng ký tự một, để độ dài không đổi và vị trí khớp dùng được trên tên gốc. */
private fun plain(text: String): String = buildString(text.length) {
    for (c in text) {
        when (c) {
            'đ' -> append('d')
            'Đ' -> append('D')
            else -> append(if (c.code < 0x80) c else Normalizer.normalize(c.toString(), Normalizer.Form.NFD)[0])
        }
    }
}

private fun String.lowercaseEach() = String(CharArray(length) { this[it].lowercaseChar() })
