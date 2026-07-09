package com.spenprokeyboard.ime

import android.graphics.PixelFormat
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.inputmethodservice.InputMethodService
import android.util.Log
import android.view.Gravity
import android.view.MotionEvent
import android.view.PointerIcon
import android.view.SurfaceHolder
import android.view.SurfaceView
import android.view.View
import android.widget.FrameLayout
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.platform.ViewCompositionStrategy
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.LifecycleRegistry
import androidx.lifecycle.setViewTreeLifecycleOwner
import androidx.lifecycle.ViewModelStore
import androidx.lifecycle.ViewModelStoreOwner
import androidx.lifecycle.setViewTreeViewModelStoreOwner

import androidx.savedstate.SavedStateRegistry
import androidx.savedstate.SavedStateRegistryController
import androidx.savedstate.SavedStateRegistryOwner
import androidx.savedstate.setViewTreeSavedStateRegistryOwner
import com.spenprokeyboard.settings.SettingsStore
import com.spenprokeyboard.renderer.GlFrontBufferRendererNative
import com.spenprokeyboard.ui.SPenToolbar
import com.spenprokeyboard.ui.ToolbarCallbacks

/**
 * SPenInputMethodService — Core IME service for S Pen handwriting input.
 *
 * Architecture (post STEP 1 refactor):
 * ┌────────────────────────────────────────────────────────────────┐
 * │  InputMethodService (System)                                   │
 * │    └─ FrameLayout (root — MATCH_PARENT)                       │
 * │         ├─ SurfaceView [layer 0]                               │
 * │         │    └─ GlFrontBufferRendererNative (EGL + GLES3)      │
 * │         │         └─ Front Buffer (bypasses V-Sync)            │
 * │         └─ ComposeView [layer 1] (transparent overlay)         │
 * │              └─ SPenToolbar (gravity: bottom)                  │
 * └────────────────────────────────────────────────────────────────┘
 *
 * ComposeView requires a LifecycleOwner and SavedStateRegistryOwner.
 * InputMethodService is NOT a ComponentActivity, so we implement them inline
 * using LifecycleRegistry and SavedStateRegistryController — the canonical
 * approach for Compose in non-Activity contexts (e.g., Services, overlays).
 */
class SPenInputMethodService :
    InputMethodService(),
    SurfaceHolder.Callback,
    LifecycleOwner,
    ViewModelStoreOwner,
    SavedStateRegistryOwner {

    // ── Lifecycle & SavedState (required by ComposeView) ──────────────────────

    private val lifecycleRegistry = LifecycleRegistry(this)
    private val savedStateRegistryController = SavedStateRegistryController.create(this)

    override val lifecycle: Lifecycle get() = lifecycleRegistry
    override val savedStateRegistry: SavedStateRegistry
        get() = savedStateRegistryController.savedStateRegistry
    // ── ViewModelStore ────────────────────────────────────────────────────────
    private val _viewModelStore = ViewModelStore()
    override val viewModelStore: ViewModelStore get() = _viewModelStore


    // ── Renderer state ────────────────────────────────────────────────────────

    private var renderer: GlFrontBufferRendererNative? = null
    private var surfaceView: SurfaceView? = null  // Kept for coordinate normalization
    private var surfaceReady = false
    private var isLocked by mutableStateOf(false)
    private var isAiActive by mutableStateOf(true) // STEP 2 Roadmap 06
    private var currentCursorType = android.view.PointerIcon.TYPE_CROSSHAIR // STEP 3 Roadmap 04
    private var strictStylusOnly = SettingsStore.DEFAULT_STRICT_STYLUS_ONLY
    private var hoverEnabled = SettingsStore.DEFAULT_HOVER_ENABLED
    private var useCustomHoverCursor = false
    private var hoverDotSizeDp = SettingsStore.DEFAULT_HOVER_DOT_SIZE_DP
    private var floatingDefaultWidth = SettingsStore.DEFAULT_FLOATING_WIDTH_PX
    private var floatingDefaultHeight = SettingsStore.DEFAULT_FLOATING_HEIGHT_PX
    private var defaultLanguageTag by mutableStateOf(SettingsStore.DEFAULT_LANGUAGE)
    private var customHoverPointerIcon: PointerIcon? = null
    private val handwritingProcessor = com.spenprokeyboard.ml.HandwritingProcessor() // STEP 3 Roadmap 05

    // ── Lifecycle overrides ───────────────────────────────────────────────────

    override fun onCreate() {
        super.onCreate()
        // Initialize SavedState before any view creation
        savedStateRegistryController.performAttach()
        savedStateRegistryController.performRestore(null)
        loadRuntimeSettings()
        lifecycleRegistry.handleLifecycleEvent(Lifecycle.Event.ON_CREATE)
        Log.i(TAG, "IME Service created.")
    }

    override fun onBindInput() {
        super.onBindInput()
        lifecycleRegistry.handleLifecycleEvent(Lifecycle.Event.ON_START)
    }

    override fun onWindowShown() {
        super.onWindowShown()
        loadRuntimeSettings()
        lifecycleRegistry.handleLifecycleEvent(Lifecycle.Event.ON_RESUME)
    }

    override fun onWindowHidden() {
        super.onWindowHidden()
        lifecycleRegistry.handleLifecycleEvent(Lifecycle.Event.ON_PAUSE)
    }

    override fun onUnbindInput() {
        super.onUnbindInput()
        lifecycleRegistry.handleLifecycleEvent(Lifecycle.Event.ON_STOP)
    }


    override fun onDestroy() {
        _viewModelStore.clear()
        lifecycleRegistry.handleLifecycleEvent(Lifecycle.Event.ON_DESTROY)
        renderer?.destroy()
        renderer = null
        Log.i(TAG, "SPenInputMethodService destroyed.")
        super.onDestroy()
    }

    override fun onStartInputView(info: android.view.inputmethod.EditorInfo?, restarting: Boolean) {
        super.onStartInputView(info, restarting)
        setupFloatingWindow()
    }

    private fun loadRuntimeSettings() {
        val prefs = SettingsStore.prefs(this)
        strictStylusOnly = prefs.getBoolean(
            SettingsStore.KEY_STRICT_STYLUS_ONLY,
            SettingsStore.DEFAULT_STRICT_STYLUS_ONLY
        )
        hoverEnabled = prefs.getBoolean(
            SettingsStore.KEY_HOVER_ENABLED,
            SettingsStore.DEFAULT_HOVER_ENABLED
        )
        useCustomHoverCursor = prefs.getString(
            SettingsStore.KEY_HOVER_CURSOR_MODE,
            SettingsStore.DEFAULT_HOVER_CURSOR_MODE
        ) == SettingsStore.HOVER_CURSOR_CUSTOM_DOT
        hoverDotSizeDp = prefs.getInt(
            SettingsStore.KEY_HOVER_DOT_SIZE_DP,
            SettingsStore.DEFAULT_HOVER_DOT_SIZE_DP
        )
        isAiActive = prefs.getBoolean(
            SettingsStore.KEY_AI_ENABLED,
            SettingsStore.DEFAULT_AI_ENABLED
        )
        defaultLanguageTag = prefs.getString(
            SettingsStore.KEY_LANGUAGE,
            SettingsStore.DEFAULT_LANGUAGE
        ) ?: SettingsStore.DEFAULT_LANGUAGE
        floatingDefaultWidth = prefs.getInt(
            SettingsStore.KEY_FLOATING_WIDTH_PX,
            SettingsStore.DEFAULT_FLOATING_WIDTH_PX
        )
        floatingDefaultHeight = prefs.getInt(
            SettingsStore.KEY_FLOATING_HEIGHT_PX,
            SettingsStore.DEFAULT_FLOATING_HEIGHT_PX
        )
        isLocked = prefs.getBoolean(
            SettingsStore.KEY_LOCK_ON_START,
            SettingsStore.DEFAULT_LOCK_ON_START
        )

        handwritingProcessor.setLanguage(defaultLanguageTag)
        customHoverPointerIcon = if (useCustomHoverCursor && hoverEnabled) {
            buildCustomDotPointerIcon(hoverDotSizeDp)
        } else {
            null
        }
    }

    private fun buildCustomDotPointerIcon(sizeDp: Int): PointerIcon {
        val density = resources.displayMetrics.density
        val sizePx = (sizeDp * density).toInt().coerceAtLeast(8)
        val bitmap = Bitmap.createBitmap(sizePx, sizePx, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        val center = sizePx / 2f

        val glowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = 0x6600FFFF
            style = Paint.Style.FILL
        }
        val corePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = 0xFF00D7FF.toInt()
            style = Paint.Style.FILL
        }

        canvas.drawCircle(center, center, sizePx * 0.48f, glowPaint)
        canvas.drawCircle(center, center, sizePx * 0.20f, corePaint)
        return PointerIcon.create(bitmap, center, center)
    }

    private fun setupFloatingWindow() {
        window?.window?.let { win ->
            val params = win.attributes
            
            // Zezwól na klikanie tła (przekazywanie touch eventów poza obszarem klawiatury)
            win.setFlags(
                android.view.WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL,
                android.view.WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL
            )
            win.clearFlags(android.view.WindowManager.LayoutParams.FLAG_DIM_BEHIND)
            
            // Wstępne ustawienie grawitacji dla okna pływającego
            params.gravity = Gravity.BOTTOM or Gravity.CENTER_HORIZONTAL
            
            // STEP 4: Ustawienie bazowego rozmiaru dla okna pływającego
            if (params.width <= 0) params.width = floatingDefaultWidth
            if (params.height <= 0) params.height = floatingDefaultHeight
            
            win.attributes = params
            
            Log.i(TAG, "Floating window mode enabled: FLAG_NOT_TOUCH_MODAL applied (Size: ${params.width}x${params.height}).")
        }
    }

    // ── IME View Creation ─────────────────────────────────────────────────────

    override fun onCreateInputView(): View {
        // ── Layer 0: Native EGL canvas ───────────────────────────────────────
        val surfaceView = SurfaceView(this).apply {
            setZOrderOnTop(true)
            holder.setFormat(PixelFormat.TRANSLUCENT)
            holder.addCallback(this@SPenInputMethodService)
            
            // Stylus drawing
            setOnTouchListener { _, event -> handleTouchEvent(event) }
            
            // STEP 4: Hover integration (visual feedback before touch)
            setOnHoverListener { view, event ->
                if (!hoverEnabled) return@setOnHoverListener false

                if (event.getToolType(0) == MotionEvent.TOOL_TYPE_STYLUS) {
                    when (event.actionMasked) {
                        MotionEvent.ACTION_HOVER_ENTER,
                        MotionEvent.ACTION_HOVER_MOVE -> {
                            // Notify native renderer for Hover effects — coordinates normalized
                            renderer?.hover(normX(event.x), normY(event.y))

                            // Cursor strategy:
                            // - Optional custom dot cursor from settings
                            // - Otherwise, system cursor icon selected from toolbar
                            view.pointerIcon = customHoverPointerIcon
                                ?: PointerIcon.getSystemIcon(this@SPenInputMethodService, currentCursorType)
                            true
                        }
                        MotionEvent.ACTION_HOVER_EXIT -> {
                            view.pointerIcon = null
                            true
                        }
                        else -> false
                    }
                } else {
                    false
                }
            }
        }

        // ── Layer 1: Jetpack Compose toolbar overlay ─────────────────────────
        val composeView = ComposeView(this).apply {
            // Wire up the required owners so Compose internals work correctly
            setViewTreeLifecycleOwner(this@SPenInputMethodService)
            setViewTreeSavedStateRegistryOwner(this@SPenInputMethodService)
            setViewTreeViewModelStoreOwner(this@SPenInputMethodService)
            setViewCompositionStrategy(ViewCompositionStrategy.DisposeOnViewTreeLifecycleDestroyed)

            setContent {
                SPenToolbar(
                    callbacks = toolbarCallbacks,
                    isLocked = isLocked,
                    isAiActive = isAiActive,
                    currentLanguage = defaultLanguageTag,
                )
            }
        }

        // ── Root container: FrameLayout stacks both layers ───────────────────
        val rootLayout = FrameLayout(this).apply {
            addView(
                surfaceView,
                FrameLayout.LayoutParams(
                    FrameLayout.LayoutParams.MATCH_PARENT,
                    FrameLayout.LayoutParams.MATCH_PARENT,
                )
            )
            addView(
                composeView,
                FrameLayout.LayoutParams(
                    FrameLayout.LayoutParams.MATCH_PARENT,
                    FrameLayout.LayoutParams.MATCH_PARENT,
                    Gravity.BOTTOM, // Toolbar anchors to bottom edge
                )
            )
        }

        // Save reference for coordinate normalization
        this.surfaceView = surfaceView

        Log.i(TAG, "IME view created: FrameLayout[SurfaceView + ComposeView]")
        return rootLayout
    }

    // ── Coordinate normalization helper ──────────────────────────────────────

    /**
     * Normalizes raw pixel X coordinate to [0.0, 1.0] relative to the SurfaceView.
     * The C++ renderer expects normalized input and performs its own NDC conversion.
     */
    private fun normX(px: Float): Float {
        val w = surfaceView?.width?.takeIf { it > 0 } ?: return 0.5f
        return (px / w).coerceIn(0f, 1f)
    }

    /**
     * Normalizes raw pixel Y coordinate to [0.0, 1.0] relative to the SurfaceView.
     */
    private fun normY(py: Float): Float {
        val h = surfaceView?.height?.takeIf { it > 0 } ?: return 0.5f
        return (py / h).coerceIn(0f, 1f)
    }

    // ── Toolbar Callbacks (InputConnection bridge — wired in STEP 3) ─────────

    /**
     * ToolbarCallbacks implementation.
     * Bridges Compose UI actions to the active Android InputConnection.
     */
    private val toolbarCallbacks = object : ToolbarCallbacks {
        override fun onEnterPress() {
            val ic = currentInputConnection ?: return
            val editorInfo = currentInputEditorInfo
            val actionId = editorInfo?.imeOptions?.and(android.view.inputmethod.EditorInfo.IME_MASK_ACTION)
            
            if (actionId != null && actionId != android.view.inputmethod.EditorInfo.IME_ACTION_NONE && actionId != android.view.inputmethod.EditorInfo.IME_ACTION_UNSPECIFIED) {
                // Target input field expects an action (e.g. Search, Send, Go)
                ic.performEditorAction(actionId)
                Log.d(TAG, "Toolbar: Performed editor action: $actionId")
            } else {
                // Standard multiline text field — send raw Enter key event
                ic.sendKeyEvent(android.view.KeyEvent(android.view.KeyEvent.ACTION_DOWN, android.view.KeyEvent.KEYCODE_ENTER))
                ic.sendKeyEvent(android.view.KeyEvent(android.view.KeyEvent.ACTION_UP, android.view.KeyEvent.KEYCODE_ENTER))
                Log.d(TAG, "Toolbar: Sent raw Enter key event")
            }
        }

        override fun onEnterLongPress() {
            // Force newline insertion
            currentInputConnection?.commitText("\n", 1)
            Log.d(TAG, "Toolbar: Committed newline via long-press")
        }

        override fun onBackspacePress() {
            val ic = currentInputConnection ?: return
            // Try standard deletion first
            val textBefore = ic.getTextBeforeCursor(1, 0)
            if (textBefore.isNullOrEmpty()) {
                // Empty text or unsupported InputConnection, fallback to raw DEL key event
                ic.sendKeyEvent(android.view.KeyEvent(android.view.KeyEvent.ACTION_DOWN, android.view.KeyEvent.KEYCODE_DEL))
                ic.sendKeyEvent(android.view.KeyEvent(android.view.KeyEvent.ACTION_UP, android.view.KeyEvent.KEYCODE_DEL))
                Log.d(TAG, "Toolbar: Sent raw DEL key event")
            } else {
                ic.deleteSurroundingText(1, 0)
                Log.d(TAG, "Toolbar: Deleted surrounding text")
            }
        }

        override fun onDrag(deltaX: Float, deltaY: Float) {
            if (isLocked) return // STEP 3: Blokada przesuwania
            
            val win = window?.window ?: return
            val params = win.attributes
            params.x += deltaX.toInt()
            params.y += deltaY.toInt()
            // Usunięcie flagi grawitacji pozwala na swobodne przemieszczanie
            params.gravity = Gravity.TOP or Gravity.START
            win.attributes = params
            // Wymuś aktualizację widoku w WindowManagerze
            getSystemService(android.view.WindowManager::class.java)
                ?.updateViewLayout(win.decorView, params)
        }

        override fun onLockToggle(isLocked: Boolean) {
            this@SPenInputMethodService.isLocked = isLocked
            Log.d(TAG, "Toolbar: Window lock state: $isLocked")
        }

        override fun onResize(deltaX: Float, deltaY: Float) {
            if (isLocked) return // STEP 4: Blokada zmiany rozmiaru
            
            val win = window?.window ?: return
            val params = win.attributes
            
            // Minimalne wymiary (Premium UX)
            val minWidth = 600
            val minHeight = 400
            
            params.width = (params.width + deltaX.toInt()).coerceAtLeast(minWidth)
            params.height = (params.height + deltaY.toInt()).coerceAtLeast(minHeight)
            
            win.attributes = params
            getSystemService(android.view.WindowManager::class.java)
                ?.updateViewLayout(win.decorView, params)
        }

        override fun onCursorChange(cursorType: Int) {
            currentCursorType = cursorType
            Log.d(TAG, "Toolbar: Selected cursor type: $cursorType")
        }

        override fun onDock() {
            val win = window?.window ?: return
            val params = win.attributes
            
            // Animacja "Genie Effect" (STEP 1 Roadmap 06)
            val startY = params.y
            val startX = params.x
            val startWidth = params.width
            
            val displayMetrics = resources.displayMetrics
            val targetY = displayMetrics.heightPixels
            
            val animator = android.animation.ValueAnimator.ofFloat(0f, 1f)
            animator.duration = 400
            animator.interpolator = android.view.animation.AccelerateInterpolator()
            animator.addUpdateListener { animation ->
                val fraction = animation.animatedFraction
                params.y = (startY + (targetY - startY) * fraction).toInt()
                // Efekt zasysania — zwężanie okna
                params.width = (startWidth * (1f - fraction * 0.5f)).toInt()
                
                try {
                    getSystemService(android.view.WindowManager::class.java)
                        ?.updateViewLayout(win.decorView, params)
                } catch (e: Exception) {
                    animator.cancel()
                }
            }
            animator.addListener(object : android.animation.AnimatorListenerAdapter() {
                override fun onAnimationEnd(animation: android.animation.Animator) {
                    params.gravity = Gravity.BOTTOM or Gravity.CENTER_HORIZONTAL
                    params.x = 0
                    params.y = 0
                    params.width = android.view.WindowManager.LayoutParams.MATCH_PARENT
                    try {
                        getSystemService(android.view.WindowManager::class.java)
                            ?.updateViewLayout(win.decorView, params)
                    } catch (e: Exception) {}
                }
            })
            animator.start()
            Log.d(TAG, "Toolbar: Initiated Genie Docking effect")
        }

        override fun onAiToggle(isActive: Boolean) {
            isAiActive = isActive
            if (!isActive) {
                handwritingProcessor.clear()
            }
            SettingsStore.prefs(this@SPenInputMethodService)
                .edit()
                .putBoolean(SettingsStore.KEY_AI_ENABLED, isActive)
                .apply()
            Log.d(TAG, "Toolbar: AI engine active: $isActive")
        }

        override fun onLanguageToggle(languageTag: String) {
            defaultLanguageTag = languageTag
            handwritingProcessor.setLanguage(languageTag)
            SettingsStore.prefs(this@SPenInputMethodService)
                .edit()
                .putString(SettingsStore.KEY_LANGUAGE, languageTag)
                .apply()
            Log.d(TAG, "Toolbar: Switched language to: $languageTag")
        }

        override fun onClearCanvas() {
            renderer?.clear()
            handwritingProcessor.clear()
            Log.d(TAG, "Toolbar: Canvas cleared manually by user")
        }
    }



    // ── SurfaceHolder.Callback ────────────────────────────────────────────────

    override fun surfaceCreated(holder: SurfaceHolder) {
        Log.i(TAG, "Surface created.")
        renderer = GlFrontBufferRendererNative(holder.surface).also { r ->
            val ok = r.initialize()
            surfaceReady = ok
            if (ok) {
                Log.i(TAG, "GLFrontBufferRenderer initialized — Zero Latency canvas READY.")
            } else {
                Log.e(TAG, "GLFrontBufferRenderer initialization FAILED.")
            }
        }
    }

    override fun surfaceChanged(holder: SurfaceHolder, format: Int, width: Int, height: Int) {
        Log.i(TAG, "Surface changed: ${width}x${height}, format=$format")
        if (surfaceReady) {
            renderer?.resize(width, height)
            renderer?.clear()
        }
    }

    override fun surfaceDestroyed(holder: SurfaceHolder) {
        Log.i(TAG, "Surface destroyed — releasing renderer.")
        surfaceReady = false
        renderer?.destroy()
        renderer = null
    }

    // ── Touch / Stylus Event Handling ─────────────────────────────────────────

    /**
     * Handles MotionEvents from the SurfaceView.
     * TOOL_TYPE_STYLUS filter — palm rejection at Kotlin layer.
     */
    private fun handleTouchEvent(event: MotionEvent): Boolean {
        if (!surfaceReady) return false

        // ── PALM REJECTION: Accept ONLY S Pen stylus events ─────────────────
        val toolType = event.getToolType(0)
        if (strictStylusOnly && toolType != MotionEvent.TOOL_TYPE_STYLUS) {
            return false // Finger/palm — pass through to system
        }

        val r = renderer ?: return false

        return when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                r.recordEvent(event) // For Motion Prediction (STEP 1 Roadmap 08)
                handwritingProcessor.startStroke(event.x, event.y, event.eventTime)
                r.processGesture(event.x, event.y, event.pressure, event.eventTime, event.actionMasked)

                val nx = normX(event.x)
                val ny = normY(event.y)
                val tiltX = event.getAxisValue(MotionEvent.AXIS_TILT, 0)
                val tiltY = 0f
                r.drawPoint(nx, ny, event.pressure, tiltX, tiltY)
                r.flush()
                true
            }
            MotionEvent.ACTION_MOVE -> {
                r.recordEvent(event) // For Motion Prediction
                // Process historical batched events first (critical for low latency)
                val historySize = event.historySize
                for (h in 0 until historySize) {
                    val hx = event.getHistoricalX(0, h)
                    val hy = event.getHistoricalY(0, h)
                    val hp = event.getHistoricalPressure(0, h)
                    val ht = event.getHistoricalEventTime(h)
                    val hTiltX = event.getHistoricalAxisValue(MotionEvent.AXIS_TILT, 0, h)

                    r.drawPoint(normX(hx), normY(hy), hp, hTiltX, 0f)
                    handwritingProcessor.addPoint(hx, hy, ht)
                    r.processGesture(hx, hy, hp, ht, event.actionMasked)
                }
                // Current sample
                val tiltX = event.getAxisValue(MotionEvent.AXIS_TILT, 0)
                r.drawPoint(normX(event.x), normY(event.y), event.pressure, tiltX, 0f)
                handwritingProcessor.addPoint(event.x, event.y, event.eventTime)
                r.processGesture(event.x, event.y, event.pressure, event.eventTime, event.actionMasked)
                r.flush()
                true
            }

            MotionEvent.ACTION_UP,
            MotionEvent.ACTION_CANCEL -> {
                r.flush()
                handwritingProcessor.finishStroke()
                
                // Process Gesture (STEP 4 Roadmap 07)
                val detectedGesture = r.processGesture(event.x, event.y, event.pressure, event.eventTime, event.actionMasked)
                if (detectedGesture == com.spenprokeyboard.renderer.GlFrontBufferRendererNative.GESTURE_FLICK_LEFT) {
                    Log.i(TAG, "Gesture Detected: FLICK_LEFT -> Triggering Backspace")
                    toolbarCallbacks.onBackspacePress()
                    r.clear() // Clear scratch trace
                } else if (isAiActive) {
                    // Trigger recognition only if AI is active (STEP 2/3 Roadmap 06)
                    handwritingProcessor.recognize { text ->
                        if (text.isNotEmpty()) {
                            currentInputConnection?.commitText(text, 1)
                            handwritingProcessor.clear()
                            r.clear() // Clear canvas after commit
                        }
                    }
                }
                
                Log.d(TAG, "Stroke ended: UP/CANCEL")
                true
            }

            else -> false
        }
    }

    // ── Constants ─────────────────────────────────────────────────────────────

    companion object {
        private const val TAG = "SPenIME"
    }
}
