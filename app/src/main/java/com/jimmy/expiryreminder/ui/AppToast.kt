package com.jimmy.expiryreminder.ui

import android.content.Context
import android.graphics.PixelFormat
import android.view.Gravity
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Snackbar
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarVisuals
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.unit.dp
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import com.jimmy.expiryreminder.core.SettingsStore
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch

/**
 * 全站统一的顶部提示。承载在 WindowManager 直接添加的透明子窗口里
 * （TYPE_APPLICATION_PANEL，挂在 Activity window token 上），因此 AlertDialog /
 * 图片查看器这些独立窗口弹出时，只要提示是之后 add 的，就仍然盖在最上层。
 *
 * 窗口参数（关键，勿改）：
 *  - 不用 android.app.Dialog：Dialog 的 theme（哪怕 Translucent）会把系统状态栏
 *    染成黑边，且窗口定位与 decorFitsSystemWindows 纠缠不清。raw addView +
 *    PixelFormat.TRANSLUCENT 完全透明，没有任何系统栏染色。
 *  - gravity TOP + y=状态栏高度+8dp → 提示从状态栏下方开始，物理上不覆盖状态栏，
 *    状态栏永远可见；前置摄像头也不会被挡。
 *  - FLAG_NOT_FOCUSABLE | FLAG_NOT_TOUCH_MODAL → 不抢焦点、不拦下层触摸，
 *    提示卡片自身的 × 按钮仍可点（窗口区域内的触摸归自己）。
 *  - 每次 show 先移除旧 view 再 addView → 子窗口按添加顺序排 Z，新提示压顶。
 *
 * 用法：Composable 内 val toast = LocalAppToast.current，然后
 *   toast.show("已归档 3 件")
 *   toast.show("导出失败：xxx", isError = true)
 */
class AppToastState(private val activity: ComponentActivity) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var showJob: Job? = null
    private var attached: ComposeView? = null

    fun show(message: String, isError: Boolean = false) {
        // 覆盖式：取消上一条的等待，移除旧窗口，只显示最新一条（不排队）
        showJob?.cancel()
        removeAttached()
        showJob = scope.launch {
            val msg = AppToastMessage(message, isError)
            val density = activity.resources.displayMetrics.density
            // 状态栏真实高度：从 Activity decorView 的 insets 取，含挖孔机型
            val statusBarTop = ViewCompat.getRootWindowInsets(activity.window.decorView)
                ?.getInsets(WindowInsetsCompat.Type.statusBars())?.top ?: 0

            val params = WindowManager.LayoutParams(
                WindowManager.LayoutParams.MATCH_PARENT,
                WindowManager.LayoutParams.WRAP_CONTENT,
                WindowManager.LayoutParams.TYPE_APPLICATION_PANEL,
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                    WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL or
                    WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
                PixelFormat.TRANSLUCENT,
            )
            params.gravity = Gravity.TOP or Gravity.CENTER_HORIZONTAL
            params.y = statusBarTop + (8 * density).toInt()
            params.windowAnimations = 0

            val settings = SettingsStore.get()
            val themeMode = settings.themeMode.value.name
            val fontScale = settings.fontScale.value
            val composeView = ComposeView(activity).apply {
                // 独立窗口里的 ComposeView 不在 Activity view 树里，需手动注入三个
                // owner（Java helper：Kotlin 2.4 解析不到这些 KMP androidMain 类）；
                // Activity（ComponentActivity）本身就是三者的实现。
                ToastViewOwnerHelper.attach(this, activity)
                setContent {
                    AppTheme(themeMode, fontScale) {
                        AppToastContent(msg, onFinished = { detach(this@apply) })
                    }
                }
            }
            val wm = activity.getSystemService(Context.WINDOW_SERVICE) as WindowManager
            wm.addView(composeView, params)
            attached = composeView
        }
    }

    private fun detach(v: ComposeView) {
        if (attached === v) {
            removeAttached()
        }
    }

    private fun removeAttached() {
        attached?.let { v ->
            (v.parent as? WindowManager)?.removeView(v)
        }
        attached = null
    }

    fun dispose() {
        showJob?.cancel()
        removeAttached()
        scope.cancel()
    }
}

private data class AppToastMessage(
    val message: String,
    val isError: Boolean,
)

/** 数据载体：实现 M3 的 SnackbarVisuals，把 isError 与「可手动关闭」带进 Snackbar。 */
private data class AppToastVisuals(
    override val message: String,
    val isError: Boolean,
    override val duration: SnackbarDuration = SnackbarDuration.Short,
) : SnackbarVisuals {
    override val actionLabel: String? = null
    override val withDismissAction: Boolean = true
}

/** 品牌琥珀底（与归档滑色/RemindPicker 品牌黄同源）；错误态深红底。 */
private val AppToastColor = Color(0xFFE6A23C)
private val AppToastErrorColor = Color(0xFFB3261E)

/** Toast 窗口内的唯一内容：顶部居中（窗口 y 已偏移到状态栏下方），双色提示卡。 */
@Composable
private fun AppToastContent(msg: AppToastMessage, onFinished: () -> Unit) {
    Box(
        Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp),
    ) {
        val hostState = remember { SnackbarHostState() }
        LaunchedEffect(msg) {
            // 自动超时或点 × 关闭后返回 → 移除承载窗口
            hostState.showSnackbar(AppToastVisuals(msg.message, msg.isError))
            onFinished()
        }
        SnackbarHost(
            hostState = hostState,
            modifier = Modifier.align(Alignment.TopCenter),
        ) { data ->
            val error = (data.visuals as? AppToastVisuals)?.isError == true
            // 品牌琥珀底（与归档滑色/RemindPicker 同源 #E6A23C），错误态深红底；均白字
            Snackbar(
                snackbarData = data,
                shape = MaterialTheme.shapes.small,
                containerColor = if (error) AppToastErrorColor else AppToastColor,
                contentColor = Color.White,
                dismissActionContentColor = Color.White,
            )
        }
    }
}

val LocalAppToast = compositionLocalOf<AppToastState> {
    error("LocalAppToast 未提供：请在 MainActivity setContent 里提供 CompositionLocalProvider")
}

@Composable
fun rememberAppToast(): AppToastState = LocalAppToast.current
