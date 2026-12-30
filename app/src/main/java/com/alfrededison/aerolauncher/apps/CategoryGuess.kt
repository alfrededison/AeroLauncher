package com.alfrededison.aerolauncher.apps

import android.content.pm.ApplicationInfo
import com.alfrededison.aerolauncher.data.AppCategory

// Nhiều app không khai báo danh mục, nên nhìn thêm tên gói của các app phổ biến ở Việt Nam
private val packageHints = listOf(
    AppCategory.Money to listOf(
        "bank", "momo", "wallet", "zalopay", "vnpay", "viettelpay", "viettelmoney", "vietcombank", "vcb",
        "bidv", "vietinbank", "cake", "timo", "tpb", "payment", "samsungpay", "spay", "stock", "finance",
    ),
    AppCategory.Travel to listOf(
        "grab", "gsm.customer", "xanhsm", "ahamove", "apps.maps", "vietmap", "waze", "booking", "agoda",
        "airbnb", "traveloka", "vietnamairlines", "vietjet", "gojek", "tada", "uber", "be",
    ),
    AppCategory.Shopping to listOf(
        "shopee", "lazada", "tiki", "sendo", "amazon", "ebay", "uniqlo", "winmart", "bachhoaxanh", "alibaba",
        "foody", "shopping", "vending",
    ),
    AppCategory.Contact to listOf(
        "zing.zalo", "messenger", "facebook.orca", "telegram", "whatsapp", "viber", "skype", "dialer", "contacts",
        "messaging", ".mms", "instagram", "facebook.katana", "discord", "jp.naver.line", "tencent.mm", "signal",
        "incallui", "telecom", "threads", "linkedin",
    ),
    AppCategory.Photo to listOf("camera", "gallery", "photos", "capcut", "lightroom", "snapseed", "picsart", "photo"),
    AppCategory.Work to listOf(
        "slack", "teams", "zoom", "outlook", "office", "docs", "sheets", "slides", "drive", "calendar", "gm",
        "mail", "notion", "trello", "jira", "atlassian", "github", "meet", "asana", "keep",
    ),
    AppCategory.Fun to listOf(
        "youtube", "spotify", "netflix", "musically", "tiktok", "trill", "zingmp3", "zing.mp3", "nhaccuatui",
        "twitch", "game", "vtv", "fptplay", "vieon", "reddit", "music", "video", "soundcloud", "kindle",
    ),
)

/** Null khi tên gói và danh mục app khai báo đều không cho biết gì. */
internal fun guessCategory(packageName: String, declared: Int): AppCategory? {
    val parts = packageName.lowercase()
    for ((category, hints) in packageHints) {
        // Gợi ý rất ngắn chỉ tính khi đứng riêng giữa hai dấu chấm
        if (hints.any { if (it.length <= 3) it in parts.split('.') else it in parts }) return category
    }
    return when (declared) {
        ApplicationInfo.CATEGORY_SOCIAL -> AppCategory.Contact
        ApplicationInfo.CATEGORY_PRODUCTIVITY -> AppCategory.Work
        ApplicationInfo.CATEGORY_GAME,
        ApplicationInfo.CATEGORY_AUDIO,
        ApplicationInfo.CATEGORY_VIDEO,
        ApplicationInfo.CATEGORY_NEWS,
        -> AppCategory.Fun
        ApplicationInfo.CATEGORY_MAPS -> AppCategory.Travel
        ApplicationInfo.CATEGORY_IMAGE -> AppCategory.Photo
        else -> null
    }
}
