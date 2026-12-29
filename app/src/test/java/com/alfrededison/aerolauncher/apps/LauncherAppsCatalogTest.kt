package com.alfrededison.aerolauncher.apps

import android.content.Context
import android.content.pm.ActivityInfo
import android.content.pm.ApplicationInfo
import android.content.pm.LauncherActivityInfo
import android.content.pm.LauncherApps
import android.content.pm.PackageInfo
import android.os.Process
import android.os.UserHandle
import android.os.UserManager
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.cancel
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowLooper.idleMainLooper
import org.robolectric.util.ReflectionHelpers
import org.robolectric.util.ReflectionHelpers.ClassParameter.from

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33])
class LauncherAppsCatalogTest {
    private val context = RuntimeEnvironment.getApplication()
    private val scope = CoroutineScope(Dispatchers.Main)
    private val launcherApps = context.getSystemService(LauncherApps::class.java)

    @After
    fun tearDown() = scope.cancel()

    /** Lớp của hệ thống không cho tạo từ ngoài, nên phải qua reflection. */
    private fun activity(name: String, user: UserHandle): LauncherActivityInfo {
        val info = ActivityInfo().apply {
            packageName = name
            this.name = "Main"
            nonLocalizedLabel = name
            applicationInfo = ApplicationInfo().apply { packageName = name }
        }
        val states = Class.forName("android.content.pm.IncrementalStatesInfo")
        val internal = Class.forName("android.content.pm.LauncherActivityInfoInternal")
        val inside = ReflectionHelpers.callConstructor(internal, from(ActivityInfo::class.java, info), from(states, null))
        return ReflectionHelpers.callConstructor(
            LauncherActivityInfo::class.java,
            from(Context::class.java, context),
            from(UserHandle::class.java, user),
            from(internal, inside),
        )
    }

    private fun install(name: String, at: Long, updated: Long = at) {
        shadowOf(context.packageManager).installPackage(
            PackageInfo().apply {
                packageName = name
                firstInstallTime = at
                lastUpdateTime = updated
                applicationInfo = ApplicationInfo().apply { packageName = name }
            },
        )
    }

    @Test
    fun `doc gio cai lan dau, app o ho so khac thi khong tinh`() {
        val me = Process.myUserHandle()
        shadowOf(context.getSystemService(UserManager::class.java)).addProfile(0, WORK, "Công việc", 0)
        val work = UserHandle.getUserHandleForUid(WORK * 100_000)
        install("a", at = 1_000, updated = 9_000)
        shadowOf(launcherApps).addActivity(me, activity("a", me))
        shadowOf(launcherApps).addActivity(work, activity("a", work))

        val catalog = LauncherAppsCatalog(context, scope, Dispatchers.Unconfined)
        catalog.start()
        idleMainLooper()
        val times = catalog.apps.value!!.associate { it.key.user to it.firstInstallTime }
        val users = context.getSystemService(UserManager::class.java)
        assertEquals(mapOf(users.getSerialNumberForUser(me) to 1_000L, users.getSerialNumberForUser(work) to 0L), times)
    }

    private companion object {
        const val WORK = 10
    }
}
