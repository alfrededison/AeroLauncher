package com.alfrededison.aerolauncher.apps

import com.alfrededison.aerolauncher.design.Tokens
import java.util.concurrent.TimeUnit

/**
 * App là mới khi cài sau mốc [since], cài chưa quá [Tokens.NewApp.DAYS] ngày, và chưa mở từ launcher kể từ lúc cài.
 * Giờ cài nằm sau [now] là do đồng hồ máy từng chạy sai, khi đó không tính, vì mở app rồi cũng không hết mới.
 */
internal fun isNewApp(installed: Long, lastOpened: Long, since: Long, now: Long): Boolean =
    installed > since && now - installed in 0..NEW_FOR_MS && lastOpened < installed

private val NEW_FOR_MS = TimeUnit.DAYS.toMillis(Tokens.NewApp.DAYS.toLong())
