package com.alfrededison.aerolauncher.apps

import android.content.ActivityNotFoundException
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.LauncherActivityInfo
import android.content.pm.LauncherApps
import android.content.pm.PackageManager.NameNotFoundException
import android.content.pm.ShortcutInfo
import android.graphics.Rect
import android.os.Process
import android.os.UserHandle
import android.os.UserManager
import android.provider.MediaStore
import android.provider.Settings
import android.util.Log
import com.alfrededison.aerolauncher.data.IconStyle
import com.alfrededison.aerolauncher.design.Tokens
import com.alfrededison.aerolauncher.layout.AppKey
import com.alfrededison.aerolauncher.layout.ShortcutKey
import java.text.Collator
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.roundToInt

class LauncherAppsCatalog(
    private val context: Context,
    private val scope: CoroutineScope,
    private val background: CoroutineDispatcher = Dispatchers.Default,
) : AppCatalog {
    private val launcherApps = context.getSystemService(LauncherApps::class.java)
    private val users = context.getSystemService(UserManager::class.java)
    private val iconSize = (Tokens.Desktop.icon.value * context.resources.displayMetrics.density).roundToInt()

    private val state = MutableStateFlow<List<AppEntry>?>(null)
    override val apps: StateFlow<List<AppEntry>?> = state.asStateFlow()

    private val pinned = MutableStateFlow<Map<ShortcutKey, PinnedShortcut>>(emptyMap())
    override val pinnedShortcuts: StateFlow<Map<ShortcutKey, PinnedShortcut>> = pinned.asStateFlow()

    /** False khi có hồ sơ chưa cho đọc lối tắt, vì đang khóa hoặc launcher chưa được đặt làm mặc định. */
    private var pinnedComplete = false

    private sealed interface Change {
        data class Packages(val names: Set<String>, val user: UserHandle) : Change

        /** Chỉ lối tắt đổi, không phải đọc lại app. Rỗng là mọi gói. */
        data class Shortcuts(val names: Set<String> = emptySet(), val user: UserHandle? = null) : Change
        data object Everything : Change
    }

    private val changes = Channel<Change>(Channel.UNLIMITED)
    private var locale = context.resources.configuration.locales

    override var iconStyle = IconStyle.Original
        set(value) {
            if (field == value) return
            field = value
            if (started) changes.trySend(Change.Everything)
        }

    private var started = false

    override fun start() {
        if (started) return
        started = true
        launcherApps.registerCallback(object : LauncherApps.Callback() {
            override fun onPackageRemoved(packageName: String, user: UserHandle) = changed(user, packageName)
            override fun onPackageAdded(packageName: String, user: UserHandle) = changed(user, packageName)
            override fun onPackageChanged(packageName: String, user: UserHandle) = changed(user, packageName)
            override fun onPackagesAvailable(names: Array<String>, user: UserHandle, replacing: Boolean) =
                changed(user, *names)
            override fun onPackagesUnavailable(names: Array<String>, user: UserHandle, replacing: Boolean) =
                changed(user, *names)
            override fun onShortcutsChanged(packageName: String, shortcuts: List<ShortcutInfo>, user: UserHandle) {
                // App nhắn tin đổi lối tắt liên tục, chỉ quan tâm app có lối tắt đang ghim
                val serial = users.getSerialNumberForUser(user)
                if (pinned.value.keys.any { it.packageName == packageName && it.user == serial }) {
                    changes.trySend(Change.Shortcuts(setOf(packageName), user))
                }
            }
        })
        // Xử lý lần lượt, nên không bao giờ có hai lượt đọc ghi đè nhau
        scope.launch {
            reload(Change.Everything)
            for (change in changes) reload(change)
        }
    }

    private fun changed(user: UserHandle, vararg names: String) {
        changes.trySend(Change.Packages(names.toSet(), user))
    }

    /** Gọi khi cấu hình máy đổi. Đổi ngôn ngữ thì tên app cũng đổi. */
    fun onConfigurationChanged() {
        val now = context.resources.configuration.locales
        if (now == locale) return
        locale = now
        changes.trySend(Change.Everything)
    }

    /** Gọi khi quay lại launcher. Lần trước chưa đọc đủ lối tắt thì thử lại. */
    fun retryShortcuts() {
        if (started && !pinnedComplete) changes.trySend(Change.Shortcuts())
    }

    private suspend fun reload(change: Change) {
        if (change is Change.Shortcuts) {
            reloadPinned(change.names, change.user)
            return
        }
        val style = iconStyle
        val stale = mutableListOf<Pair<AppEntry, LauncherActivityInfo>>()
        val known = state.value.orEmpty().associateBy { it.key }
        val entries = withContext(background) {
            val collator = Collator.getInstance(context.resources.configuration.locales[0])
            launcherApps.profiles
                .flatMap { user -> activities(null, user) }
                .filter { it.componentName.packageName != context.packageName }
                .map { info ->
                    val key = info.key()
                    val old = known[key]
                    val touched = when (change) {
                        Change.Everything -> true
                        is Change.Packages -> info.user == change.user && key.packageName in change.names
                        is Change.Shortcuts -> false
                    }
                    if (old != null && !touched) return@map old
                    val label = info.label?.toString()?.trim().orEmpty().ifEmpty { key.packageName }
                    val category = guessCategory(key.packageName, info.applicationInfo.category)
                    // Android trả về giờ cài ở hồ sơ của launcher, sai với app thuộc hồ sơ khác, nên coi như không biết
                    val installed = if (info.user == Process.myUserHandle()) info.firstInstallTime else 0
                    AppEntry(key, label, category, installed).also {
                        // Giữ icon cũ cho tới khi có icon mới, để không nháy
                        it.icon = old?.icon
                        stale += it to info
                    }
                }
                .sortedWith { a, b -> collator.compare(a.label, b.label) }
        }
        state.value = entries
        if (change is Change.Packages) reloadPinned(change.names, change.user) else reloadPinned()
        // Icon hiện dần. Danh sách thì dùng được ngay, không phải chờ
        withContext(background) {
            for ((entry, info) in stale) {
                try {
                    val icon = context.packageManager.getUserBadgedIcon(info.getIcon(0), info.user)
                    // Có huy hiệu hồ sơ công việc thì không còn là icon thích ứng, nên vẽ từ icon gốc
                    val source = if (info.user == Process.myUserHandle()) info.getIcon(0) else icon
                    entry.icon = renderIcon(source, style, iconSize)
                } catch (e: RuntimeException) {
                    Log.w(TAG, "Không vẽ được icon của ${entry.key}", e)
                }
            }
        }
    }

    /** Đọc lại lối tắt của [names] trong hồ sơ [user], hoặc của mọi app khi để trống. */
    private suspend fun reloadPinned(names: Set<String> = emptySet(), user: UserHandle? = null) {
        val (read, complete) = withContext(background) {
            val lists = if (user == null) {
                launcherApps.profiles.map { pinnedInfos(null, it) }
            } else {
                names.map { pinnedInfos(it, user) }
            }
            lists.filterNotNull().flatten().associate { keyOf(it) to describe(it) } to (null !in lists)
        }
        if (user == null) {
            pinnedComplete = complete
            pinned.value = read
        } else {
            pinnedComplete = pinnedComplete && complete
            val serial = users.getSerialNumberForUser(user)
            pinned.value = pinned.value.filterKeys { it.user != serial || it.packageName !in names } + read
        }
    }

    /** Null khi hệ thống chưa cho đọc. */
    private fun pinnedInfos(packageName: String?, user: UserHandle): List<ShortcutInfo>? {
        if (!launcherApps.hasShortcutHostPermission()) return null
        val query = LauncherApps.ShortcutQuery()
            .setPackage(packageName)
            .setQueryFlags(LauncherApps.ShortcutQuery.FLAG_MATCH_PINNED)
        return try {
            launcherApps.getShortcuts(query, user).orEmpty()
        } catch (e: IllegalStateException) {
            Log.w(TAG, "Không đọc được lối tắt đã ghim của $user", e)
            null
        } catch (e: SecurityException) {
            Log.w(TAG, "Không đọc được lối tắt đã ghim của $user", e)
            null
        }
    }

    /** Tên và icon của một lối tắt, kể cả khi nó còn đang chờ người dùng đồng ý ghim. */
    fun describe(info: ShortcutInfo): PinnedShortcut {
        val icon = try {
            val drawable = if (info.userHandle == Process.myUserHandle()) {
                launcherApps.getShortcutIconDrawable(info, 0)
            } else {
                launcherApps.getShortcutBadgedIconDrawable(info, 0)
            }
            drawable?.let { renderIcon(it, iconStyle, iconSize) }
        } catch (e: RuntimeException) {
            Log.w(TAG, "Không vẽ được icon của lối tắt ${info.id}", e)
            null
        }
        return PinnedShortcut(labelOf(info), icon)
    }

    fun keyOf(info: ShortcutInfo) = ShortcutKey(info.`package`, info.id, users.getSerialNumberForUser(info.userHandle))

    fun labelOf(info: ShortcutInfo) = (info.shortLabel ?: info.longLabel ?: info.id).toString()

    override fun pin(shortcuts: Collection<ShortcutKey>) = editPins(shortcuts) { now, ids -> now + ids }

    override fun unpin(shortcuts: Collection<ShortcutKey>) = editPins(shortcuts) { now, ids -> now - ids }

    override fun unpinAllExcept(shortcuts: Set<ShortcutKey>) =
        unpin(launcherApps.profiles.flatMap { pinnedInfos(null, it).orEmpty() }.map(::keyOf) - shortcuts)

    /** Hệ thống chỉ nhận cả danh sách ghim của từng app, nên phải đọc danh sách hiện có trước. */
    private fun editPins(shortcuts: Collection<ShortcutKey>, edit: (Set<String>, Set<String>) -> Set<String>) {
        for ((owner, keys) in shortcuts.groupBy { it.owner }) {
            attempt(owner) { user ->
                val now = pinnedInfos(owner.packageName, user)?.map { it.id }?.toSet() ?: return@attempt
                val next = edit(now, keys.map { it.id }.toSet())
                if (next != now) launcherApps.pinShortcuts(owner.packageName, next.toList(), user)
                changes.trySend(Change.Shortcuts(setOf(owner.packageName), user))
            }
        }
    }

    private fun activities(packageName: String?, user: UserHandle): List<LauncherActivityInfo> = try {
        launcherApps.getActivityList(packageName, user)
    } catch (e: SecurityException) {
        // Hồ sơ vừa bị xóa hoặc đang khóa
        Log.w(TAG, "Không đọc được app của $user", e)
        emptyList()
    }

    private fun LauncherActivityInfo.key() =
        AppKey(componentName.packageName, componentName.className, users.getSerialNumberForUser(user))

    private fun AppKey.userHandle(): UserHandle? = users.getUserForSerialNumber(user)

    private fun AppKey.component() = ComponentName(packageName, className)

    override fun isInstalled(key: AppKey): Boolean {
        val user = key.userHandle() ?: return false
        return try {
            launcherApps.getApplicationInfo(key.packageName, 0, user).enabled
        } catch (_: NameNotFoundException) {
            false
        } catch (_: SecurityException) {
            true
        }
    }

    override fun launch(key: AppKey, source: Rect?): Boolean = attempt(key) { user ->
        launcherApps.startMainActivity(key.component(), user, source, null)
    }

    override fun openInfo(key: AppKey) {
        attempt(key) { user -> launcherApps.startAppDetailsActivity(key.component(), user, null, null) }
    }

    private val deviceCare = Intent(DEVICE_CARE_ACTION).setPackage(DEVICE_CARE_PACKAGE).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)

    override val hasDeviceCare: Boolean by lazy { deviceCare.resolveActivity(context.packageManager) != null }

    override fun openDeviceCare() {
        try {
            context.startActivity(deviceCare)
        } catch (e: ActivityNotFoundException) {
            Log.w(TAG, "Không mở được Chăm sóc thiết bị", e)
        } catch (e: SecurityException) {
            Log.w(TAG, "Không mở được Chăm sóc thiết bị", e)
        }
    }

    override suspend fun shortcuts(key: AppKey): List<AppShortcut> = withContext(background) {
        val user = key.userHandle() ?: return@withContext emptyList()
        if (!launcherApps.hasShortcutHostPermission()) return@withContext emptyList()
        val query = LauncherApps.ShortcutQuery()
            .setPackage(key.packageName)
            .setQueryFlags(
                LauncherApps.ShortcutQuery.FLAG_MATCH_DYNAMIC or LauncherApps.ShortcutQuery.FLAG_MATCH_MANIFEST,
            )
        try {
            launcherApps.getShortcuts(query, user).orEmpty()
                .filter { it.isEnabled && (it.activity == null || it.activity?.className == key.className) }
                .sortedWith(compareBy<ShortcutInfo> { !it.isDeclaredInManifest }.thenBy { it.rank })
                .take(Tokens.ContextMenu.MAX_SHORTCUTS)
                .map { AppShortcut(key, it.id, labelOf(it)) }
        } catch (e: IllegalStateException) {
            // Hồ sơ đang khóa
            Log.w(TAG, "Không đọc được lối tắt của $key", e)
            emptyList()
        }
    }

    override fun launch(shortcut: AppShortcut, source: Rect?): Boolean = attempt(shortcut.key) { user ->
        launcherApps.startShortcut(shortcut.key.packageName, shortcut.id, source, null, user)
    }

    override fun troubleWith(shortcut: ShortcutKey): ShortcutTrouble? {
        val user = shortcut.owner.userHandle() ?: return null
        val info = (pinnedInfos(shortcut.packageName, user) ?: return null).find { it.id == shortcut.id }
        Log.w(TAG, "Lối tắt $shortcut: còn ghim=${info != null}, bật=${info?.isEnabled}, lý do tắt=${info?.disabledReason}")
        return when {
            info == null -> ShortcutTrouble.Gone
            !info.isEnabled -> ShortcutTrouble.Disabled
            else -> null
        }
    }

    private inline fun attempt(key: AppKey, action: (UserHandle) -> Unit): Boolean {
        val user = key.userHandle() ?: return false
        return try {
            action(user)
            true
        } catch (e: ActivityNotFoundException) {
            Log.w(TAG, "Không mở được $key", e)
            false
        } catch (e: SecurityException) {
            Log.w(TAG, "Không mở được $key", e)
            false
        } catch (e: IllegalStateException) {
            Log.w(TAG, "Không mở được $key", e)
            false
        }
    }

    override fun defaultShortcuts(): List<AppKey> = resolve(
        Intent(MediaStore.INTENT_ACTION_STILL_IMAGE_CAMERA),
        appOf(Intent.CATEGORY_APP_GALLERY),
        appOf(Intent.CATEGORY_APP_MAPS),
        appOf(Intent.CATEGORY_APP_EMAIL),
        appOf(Intent.CATEGORY_APP_CALENDAR),
        appOf(Intent.CATEGORY_APP_MARKET),
        Intent(Settings.ACTION_SETTINGS),
    )

    override fun defaultPins(): List<AppKey> = resolve(
        Intent(Intent.ACTION_DIAL),
        appOf(Intent.CATEGORY_APP_MESSAGING),
        appOf(Intent.CATEGORY_APP_BROWSER),
    )

    private fun appOf(category: String) = Intent.makeMainSelectorActivity(Intent.ACTION_MAIN, category)

    /** App mặc định của từng việc, đổi về đúng màn hình mở từ launcher của app đó. */
    private fun resolve(vararg intents: Intent): List<AppKey> {
        val me = Process.myUserHandle()
        return intents
            .mapNotNull { it.resolveActivity(context.packageManager)?.packageName }
            .distinct()
            .mapNotNull { activities(it, me).firstOrNull()?.key() }
    }

    private companion object {
        const val TAG = "AeroApps"
        const val DEVICE_CARE_ACTION = "com.samsung.android.sm.ACTION_DASHBOARD"
        const val DEVICE_CARE_PACKAGE = "com.samsung.android.lool"
    }
}
