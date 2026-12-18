package com.example.dynamicisland.overlay

import android.accessibilityservice.AccessibilityService
import android.content.Context
import android.content.res.Configuration
import android.graphics.PixelFormat
import android.view.Gravity
import android.view.MotionEvent
import android.view.WindowManager
import android.widget.FrameLayout
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.platform.ViewCompositionStrategy
import androidx.core.view.WindowInsetsCompat
import androidx.lifecycle.setViewTreeLifecycleOwner
import androidx.lifecycle.setViewTreeViewModelStoreOwner
import androidx.savedstate.setViewTreeSavedStateRegistryOwner
import com.example.dynamicisland.core.IslandBus
import com.example.dynamicisland.data.Cfg
import com.example.dynamicisland.data.IslandSettings
import com.example.dynamicisland.ui.IslandRoot
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

/** بيرسم الجزيرة فوق كل حاجة بـ TYPE_ACCESSIBILITY_OVERLAY (مش محتاج إذن Display over other apps). */
class OverlayController(private val service: AccessibilityService) {

    private val wm = service.getSystemService(Context.WINDOW_SERVICE) as WindowManager
    private val owner = OverlayLifecycleOwner()
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var root: FrameLayout? = null
    private var sawStatusBar = false

    private val lp = WindowManager.LayoutParams(
        WindowManager.LayoutParams.WRAP_CONTENT,
        WindowManager.LayoutParams.WRAP_CONTENT,
        WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
        WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
            WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL or
            WindowManager.LayoutParams.FLAG_WATCH_OUTSIDE_TOUCH or
            WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
            WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS or
            WindowManager.LayoutParams.FLAG_HARDWARE_ACCELERATED,
        PixelFormat.TRANSLUCENT
    ).apply {
        gravity = Gravity.TOP or Gravity.CENTER_HORIZONTAL
        layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS
    }

    fun show() {
        if (root != null) return
        owner.create()
        val compose = ComposeView(service).apply {
            setViewTreeLifecycleOwner(owner)
            setViewTreeViewModelStoreOwner(owner)
            setViewTreeSavedStateRegistryOwner(owner)
            setViewCompositionStrategy(ViewCompositionStrategy.DisposeOnViewTreeLifecycleDestroyed)
            setContent { IslandRoot() }
        }
        val frame = object : FrameLayout(service) {
            override fun dispatchTouchEvent(ev: MotionEvent): Boolean {
                if (ev.action == MotionEvent.ACTION_OUTSIDE) {
                    if (IslandBus.expanded.value || IslandBus.dashboard.value) IslandBus.collapse()
                    return true
                }
                return super.dispatchTouchEvent(ev)
            }
        }
        frame.setViewTreeLifecycleOwner(owner)
        frame.setViewTreeViewModelStoreOwner(owner)
        frame.setViewTreeSavedStateRegistryOwner(owner)
        frame.addView(
            compose,
            FrameLayout.LayoutParams(FrameLayout.LayoutParams.WRAP_CONTENT, FrameLayout.LayoutParams.WRAP_CONTENT)
        )
        owner.resume()
        applyPosition(Cfg.value, frame)
        try {
            wm.addView(frame, lp)
            root = frame
        } catch (_: Exception) {
            return
        }
        scope.launch { Cfg.flow.collect { applyPosition(it, root) } }
        scope.launch { hideWatcher() }
    }

    private fun applyPosition(s: IslandSettings, v: FrameLayout?) {
        val d = service.resources.displayMetrics.density
        lp.x = (s.offsetX * d).toInt()
        lp.y = if (s.shape == 3) 0 else (s.offsetY * d).toInt()
        if (v != null && v.isAttachedToWindow) {
            try {
                wm.updateViewLayout(v, lp)
            } catch (_: Exception) {
            }
        }
    }

    /** إخفاء تلقائي: فول سكرين / أفقي / قواعد التطبيقات. */
    private suspend fun hideWatcher() {
        while (scope.isActive) {
            val s = Cfg.value
            val v = root
            var hide = false
            if (s.hideLandscape &&
                service.resources.configuration.orientation == Configuration.ORIENTATION_LANDSCAPE
            ) hide = true
            if (!hide && s.hideFullscreen && v != null) {
                val ins = v.rootWindowInsets
                if (ins != null) {
                    val vis = WindowInsetsCompat.toWindowInsetsCompat(ins, v)
                        .isVisible(WindowInsetsCompat.Type.statusBars())
                    // نعتمد على الإشارة دي بس لو شفناها "ظاهرة" قبل كده (عشان منخبيش الجزيرة بالغلط)
                    if (vis) sawStatusBar = true else if (sawStatusBar) hide = true
                }
            }
            if (!hide && s.appRule != 0) {
                val pkg = IslandBus.foregroundPkg.value
                val list = s.appList.split(',').filter { it.isNotBlank() }
                hide = when (s.appRule) {
                    1 -> pkg in list
                    2 -> pkg.isNotEmpty() && pkg !in list
                    else -> false
                }
            }
            IslandBus.hidden.value = hide
            delay(600)
        }
    }

    fun hide() {
        scope.cancel()
        root?.let {
            try {
                wm.removeView(it)
            } catch (_: Exception) {
            }
        }
        root = null
        owner.destroy()
    }
}
