package com.example.services

import android.content.Context
import android.content.Intent
import android.graphics.PixelFormat
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.view.Gravity
import android.view.MotionEvent
import android.view.WindowManager
import android.widget.FrameLayout
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.platform.ViewCompositionStrategy
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.LifecycleRegistry
import androidx.lifecycle.ViewModelStore
import androidx.lifecycle.ViewModelStoreOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.setViewTreeLifecycleOwner
import androidx.lifecycle.setViewTreeViewModelStoreOwner
import androidx.savedstate.SavedStateRegistry
import androidx.savedstate.SavedStateRegistryController
import androidx.savedstate.SavedStateRegistryOwner
import androidx.savedstate.setViewTreeSavedStateRegistryOwner
import com.example.MainActivity
import com.example.ui.overlay.GeminiStyleHomeScreenOverlay
import com.example.ui.overlay.OverlaySheetState
import com.example.ui.theme.JarvisTheme
import kotlinx.coroutines.flow.StateFlow

/**
 * Manages the system-wide Gemini-style floating bottom overlay over the mobile Home Screen
 * and bottom navigation bar using WindowManager (TYPE_APPLICATION_OVERLAY).
 */
class JarvisOverlayController(
    private val context: Context,
    private val stateFlow: StateFlow<OverlaySheetState>,
    private val onSubmitText: (String) -> Unit,
    private val onMicClick: () -> Unit,
    private val onStopSpeaking: () -> Unit,
    private val onReplayVoice: () -> Unit,
    private val onRunPendingAction: () -> Unit,
    private val onCancelPendingAction: () -> Unit,
    private val onExpandPinnedBar: () -> Unit,
    private val onCycleVoiceProfile: () -> Unit,
    private val onDismissSheet: () -> Unit
) {
    private val mainHandler = Handler(Looper.getMainLooper())
    private val windowManager = context.getSystemService(Context.WINDOW_SERVICE) as WindowManager

    private var rootContainer: FrameLayout? = null
    private var lifecycleOwner: OverlayLifecycleOwner? = null
    private var layoutParams: WindowManager.LayoutParams? = null
    private var inputDraft by mutableStateOf("")
    private var isCurrentlyExpanded = false

    fun canDrawOverlays(): Boolean = Settings.canDrawOverlays(context)

    fun syncVisibility(showExpanded: Boolean, showPinnedBar: Boolean) {
        mainHandler.post {
            val shouldAttach = canDrawOverlays() && (showExpanded || showPinnedBar)
            if (!shouldAttach) {
                detachInternal()
                return@post
            }

            if (rootContainer == null) {
                attachInternal(expanded = showExpanded)
            } else if (isCurrentlyExpanded != showExpanded) {
                updateWindowMode(expanded = showExpanded)
            }
        }
    }

    fun destroy() {
        mainHandler.post { detachInternal() }
    }

    private fun attachInternal(expanded: Boolean) {
        if (rootContainer != null || !canDrawOverlays()) return

        val owner = OverlayLifecycleOwner()
        owner.onCreate()
        owner.onResume()
        lifecycleOwner = owner

        val params = buildLayoutParams(expanded)
        layoutParams = params
        isCurrentlyExpanded = expanded

        val container = object : FrameLayout(context) {
            override fun onTouchEvent(event: MotionEvent?): Boolean {
                if (event?.action == MotionEvent.ACTION_OUTSIDE && isCurrentlyExpanded) {
                    onDismissSheet()
                    return true
                }
                return super.onTouchEvent(event)
            }
        }

        val composeView = ComposeView(context).apply {
            setViewCompositionStrategy(ViewCompositionStrategy.DisposeOnDetachedFromWindow)
            setViewTreeLifecycleOwner(owner)
            setViewTreeSavedStateRegistryOwner(owner)
            setViewTreeViewModelStoreOwner(owner)
            setContent {
                val sheetState by stateFlow.collectAsStateWithLifecycle()
                JarvisTheme(themeColor = sheetState.themeColor) {
                    GeminiStyleHomeScreenOverlay(
                        state = sheetState,
                        inputDraft = inputDraft,
                        onInputDraftChange = { inputDraft = it },
                        onInputFocusChanged = { focused ->
                            if (focused && !isCurrentlyExpanded) {
                                updateWindowMode(expanded = true)
                            }
                        },
                        onSubmitText = {
                            val prompt = inputDraft.trim()
                            if (prompt.isNotEmpty()) {
                                inputDraft = ""
                                onSubmitText(prompt)
                            }
                        },
                        onMicClick = onMicClick,
                        onStopSpeaking = onStopSpeaking,
                        onReplayVoice = onReplayVoice,
                        onRunPendingAction = onRunPendingAction,
                        onCancelPendingAction = onCancelPendingAction,
                        onOpenFullApp = {
                            onDismissSheet()
                            val intent = Intent(context, MainActivity::class.java).apply {
                                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
                            }
                            runCatching { context.startActivity(intent) }
                        },
                        onOpenSettings = {
                            onDismissSheet()
                            val intent = Intent(context, MainActivity::class.java).apply {
                                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
                                putExtra(MainActivity.EXTRA_OPEN_SETTINGS, true)
                            }
                            runCatching { context.startActivity(intent) }
                        },
                        onExpandPinnedBar = onExpandPinnedBar,
                        onCycleVoiceProfile = onCycleVoiceProfile,
                        onDismiss = onDismissSheet,
                        includeScrimDismiss = false
                    )
                }
            }
        }

        container.addView(composeView)
        runCatching {
            windowManager.addView(container, params)
            rootContainer = container
        }.onFailure {
            owner.onDestroy()
            lifecycleOwner = null
            rootContainer = null
        }
    }

    private fun updateWindowMode(expanded: Boolean) {
        val container = rootContainer ?: return
        isCurrentlyExpanded = expanded
        val newParams = buildLayoutParams(expanded)
        layoutParams = newParams
        runCatching {
            windowManager.updateViewLayout(container, newParams)
        }
    }

    private fun buildLayoutParams(expanded: Boolean): WindowManager.LayoutParams {
        @Suppress("DEPRECATION")
        val type = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
        } else {
            WindowManager.LayoutParams.TYPE_PHONE
        }

        val flags = if (expanded) {
            WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
                WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL or
                WindowManager.LayoutParams.FLAG_WATCH_OUTSIDE_TOUCH
        } else {
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
                WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL
        }

        return WindowManager.LayoutParams(
            if (expanded) WindowManager.LayoutParams.MATCH_PARENT else WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.WRAP_CONTENT,
            type,
            flags,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.BOTTOM or Gravity.CENTER_HORIZONTAL
            @Suppress("DEPRECATION")
            softInputMode = WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE
        }
    }

    private fun detachInternal() {
        val container = rootContainer
        rootContainer = null
        isCurrentlyExpanded = false
        if (container != null) {
            runCatching { windowManager.removeViewImmediate(container) }
        }
        lifecycleOwner?.onDestroy()
        lifecycleOwner = null
        layoutParams = null
    }

    private class OverlayLifecycleOwner : LifecycleOwner, SavedStateRegistryOwner, ViewModelStoreOwner {
        private val registry = LifecycleRegistry(this)
        private val savedStateController = SavedStateRegistryController.create(this)
        private val store = ViewModelStore()

        override val lifecycle: Lifecycle get() = registry
        override val savedStateRegistry: SavedStateRegistry get() = savedStateController.savedStateRegistry
        override val viewModelStore: ViewModelStore get() = store

        fun onCreate() {
            savedStateController.performRestore(Bundle())
            registry.handleLifecycleEvent(Lifecycle.Event.ON_CREATE)
        }

        fun onResume() {
            registry.handleLifecycleEvent(Lifecycle.Event.ON_START)
            registry.handleLifecycleEvent(Lifecycle.Event.ON_RESUME)
        }

        fun onDestroy() {
            registry.handleLifecycleEvent(Lifecycle.Event.ON_PAUSE)
            registry.handleLifecycleEvent(Lifecycle.Event.ON_STOP)
            registry.handleLifecycleEvent(Lifecycle.Event.ON_DESTROY)
            store.clear()
        }
    }
}
