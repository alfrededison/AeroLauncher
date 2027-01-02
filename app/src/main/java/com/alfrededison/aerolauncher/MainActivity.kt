package com.alfrededison.aerolauncher

import android.annotation.SuppressLint
import android.app.KeyguardManager
import android.app.StatusBarManager
import android.app.role.RoleManager
import android.content.ActivityNotFoundException
import android.content.ComponentName
import android.content.Intent
import android.graphics.Color
import android.hardware.biometrics.BiometricManager.Authenticators
import android.hardware.biometrics.BiometricPrompt
import android.os.Bundle
import android.os.CancellationSignal
import android.provider.Settings
import android.util.Log
import android.view.MotionEvent
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.view.ViewCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.lifecycle.lifecycleScope
import com.alfrededison.aerolauncher.badges.BadgeService
import com.alfrededison.aerolauncher.model.LauncherActions
import com.alfrededison.aerolauncher.widgets.WidgetBinder
import com.alfrededison.aerolauncher.widgets.WidgetRequest
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity(), LauncherActions {
    private val app get() = application as AeroApp
    private lateinit var binder: WidgetBinder
    private var unlocking: CancellationSignal? = null
    private val askHome = registerForActivityResult(ActivityResultContracts.StartActivityForResult()) {}

    override val pendingWidgetId: Int? get() = binder.pendingId

    override fun onCreate(savedInstanceState: Bundle?) {
        val transparent = SystemBarStyle.dark(Color.TRANSPARENT)
        enableEdgeToEdge(transparent, transparent)
        super.onCreate(savedInstanceState)
        window.isNavigationBarContrastEnforced = false
        binder = WidgetBinder(this, app.widgets, app.model::widgetBound, app.model::widgetFailed, app.model::widgetConfigureFailed)
        savedInstanceState?.let(binder::restore)
        app.model.actions = this
        app.catalog.onConfigurationChanged()
        setContent { AeroScreen(app.model) }
        if (savedInstanceState == null) lifecycleScope.launch { offerDefaultHome() }
    }

    /** Lần mở đầu tiên thì hỏi làm launcher mặc định. Từ chối thì không hỏi lại. */
    private suspend fun offerDefaultHome() {
        val roles = getSystemService(RoleManager::class.java)
        if (!roles.isRoleAvailable(RoleManager.ROLE_HOME) || roles.isRoleHeld(RoleManager.ROLE_HOME)) return
        if (app.store.takeFirstRun()) askHome.launch(roles.createRequestRoleIntent(RoleManager.ROLE_HOME))
    }

    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        if (hasFocus) hideGestureHandle()
    }

    /**
     * Ẩn thanh cử chỉ ở cạnh dưới khi đang ở launcher. Từ Android 12, vuốt về Home hay xem app gần đây
     * vẫn ăn ngay từ lần đầu dù thanh đã ẩn. Điều hướng 3 nút thì giữ nguyên, vì ẩn đi là mất nút.
     */
    private fun hideGestureHandle() {
        val insets = ViewCompat.getRootWindowInsets(window.decorView) ?: return
        val buttons = insets.getInsetsIgnoringVisibility(WindowInsetsCompat.Type.tappableElement()).bottom > 0
        val bars = WindowCompat.getInsetsController(window, window.decorView)
        bars.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_DEFAULT
        if (buttons) {
            bars.show(WindowInsetsCompat.Type.navigationBars())
        } else {
            bars.hide(WindowInsetsCompat.Type.navigationBars())
        }
    }

    override fun dispatchTouchEvent(event: MotionEvent): Boolean {
        app.model.grip.steady(event)
        return super.dispatchTouchEvent(event)
    }

    override fun onStart() {
        super.onStart()
        app.widgets.host.startListening()
    }

    override fun onResume() {
        super.onResume()
        app.badges.refresh()
        app.history.purge()
        app.catalog.retryShortcuts()
    }

    override fun onStop() {
        app.widgets.host.stopListening()
        unlocking?.cancel()
        app.model.lockHistory()
        super.onStop()
    }

    override fun onDestroy() {
        if (app.model.actions === this) app.model.actions = null
        super.onDestroy()
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        // Có cờ này là vừa từ app khác quay về, khi đó giữ nguyên desktop đang xem
        val fromElsewhere = intent.flags and Intent.FLAG_ACTIVITY_BROUGHT_TO_FRONT != 0 || !hasWindowFocus()
        if (intent.hasCategory(Intent.CATEGORY_HOME) && !fromElsewhere) app.model.home()
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        binder.save(outState)
    }

    override fun bindWidget(request: WidgetRequest) = binder.bind(request)

    override fun configureWidget(appWidgetId: Int) = binder.reconfigure(appWidgetId)

    override fun askNotificationAccess() {
        val listener = ComponentName(this, BadgeService::class.java).flattenToString()
        val detail = Intent(Settings.ACTION_NOTIFICATION_LISTENER_DETAIL_SETTINGS)
            .putExtra(Settings.EXTRA_NOTIFICATION_LISTENER_COMPONENT_NAME, listener)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        try {
            startActivity(detail)
        } catch (e: ActivityNotFoundException) {
            Log.w("AeroBadges", "Máy không có màn hình riêng cho từng app, mở danh sách chung", e)
            startActivity(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        }
    }

    override fun unlock(): Boolean {
        if (!getSystemService(KeyguardManager::class.java).isDeviceSecure) return false
        val prompt = BiometricPrompt.Builder(this)
            .setTitle(getString(R.string.history_title))
            .setAllowedAuthenticators(Authenticators.BIOMETRIC_WEAK or Authenticators.DEVICE_CREDENTIAL)
            // Nhận ra khuôn mặt là vào luôn, không bắt bấm thêm nút
            .setConfirmationRequired(false)
            .build()
        val signal = CancellationSignal()
        val result = object : BiometricPrompt.AuthenticationCallback() {
            // Kết quả có thể tới trễ, khi người dùng đã rời launcher
            override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult) {
                if (!signal.isCanceled) app.model.unlocked()
            }

            // Hộp thoại của máy đã tự báo lỗi cho người dùng
            override fun onAuthenticationError(code: Int, message: CharSequence) {
                Log.w("AeroHistory", "Không mở khóa: $code $message")
            }
        }
        unlocking = signal
        prompt.authenticate(signal, mainExecutor, result)
        return true
    }

    /** Android không có lệnh công khai cho việc này, nên mọi launcher đều phải gọi qua reflection. */
    @SuppressLint("DiscouragedPrivateApi")
    override fun openNotifications(): Boolean = try {
        StatusBarManager::class.java.getMethod("expandNotificationsPanel").invoke(getSystemService(StatusBarManager::class.java))
        true
    } catch (e: ReflectiveOperationException) {
        Log.w("AeroLauncher", "Không mở được bảng thông báo", e)
        false
    }

    @Deprecated("AppWidgetHost chỉ trả kết quả cấu hình qua đường này")
    @Suppress("DEPRECATION")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        if (!binder.onActivityResult(requestCode, resultCode)) super.onActivityResult(requestCode, resultCode, data)
    }
}
