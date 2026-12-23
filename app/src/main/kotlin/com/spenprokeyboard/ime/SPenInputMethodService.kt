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
import androidx.savedstate.SavedStateRegistry
import androidx.savedstate.SavedStateRegistryController
import androidx.savedstate.SavedStateRegistryOwner
import androidx.savedstate.setViewTreeSavedStateRegistryOwner
import com.spenprokeyboard.settings.SettingsStore
import com.spenprokeyboard.renderer.GlFrontBufferRendererNative
import com.spenprokeyboard.ui.SPenToolbar
import com.spenprokeyboard.ui.ToolbarCallbacks

class SPenInputMethodService :
    InputMethodService(),
    SurfaceHolder.Callback,
    LifecycleOwner,
    SavedStateRegistryOwner {

    private val lifecycleRegistry = LifecycleRegistry(this)
    private val savedStateRegistryController = SavedStateRegistryController.create(this)

    override val lifecycle: Lifecycle get() = lifecycleRegistry
    override val savedStateRegistry: SavedStateRegistry
        get() = savedStateRegistryController.savedStateRegistry

    private var renderer: GlFrontBufferRendererNative? = null
    private var surfaceView: SurfaceView? = null
    private var rootLayout: FrameLayout? = null
    private var inkView: InkOverlayView? = null
    // Plate geometry in px. Kept in our own state: WindowManager params use
    // MATCH_PARENT (-1) etc., and arithmetic on those made the window jump.
    private var plateX = 0
    private var plateY = -1 // -1 = docked at bottom, not yet placed
    private var plateWidth = -1
    private var plateHeight = -1
    private var surfaceReady = false
    private var isLocked by mutableStateOf(false)
    private var isAiActive by mutableStateOf(true) 
    private var currentCursorType = android.view.PointerIcon.TYPE_CROSSHAIR 
    private var strictStylusOnly = SettingsStore.DEFAULT_STRICT_STYLUS_ONLY
    private var hoverEnabled = SettingsStore.DEFAULT_HOVER_ENABLED
    private var useCustomHoverCursor = false
    private var hoverDotSizeDp = SettingsStore.DEFAULT_HOVER_DOT_SIZE_DP
    private var floatingDefaultWidth = SettingsStore.DEFAULT_FLOATING_WIDTH_PX
    private var floatingDefaultHeight = SettingsStore.DEFAULT_FLOATING_HEIGHT_PX
    private var defaultLanguageTag by mutableStateOf(SettingsStore.DEFAULT_LANGUAGE)
    private var customHoverPointerIcon: PointerIcon? = null
    // Created lazily in onCreate() inside try/catch: ML Kit init must not
    // be able to kill the service during field initialization.
    private var handwritingProcessor: com.spenprokeyboard.ml.HandwritingProcessor? = null
    private val recognizeHandler = android.os.Handler(android.os.Looper.getMainLooper())
    private var pendingRecognize: Runnable? = null

    override fun onCreate() {
        super.onCreate()
        try {
            handwritingProcessor = try {
                com.spenprokeyboard.ml.HandwritingProcessor()
            } catch (t: Throwable) {
                Log.e(TAG, "HandwritingProcessor init failed", t); null
            }
            savedStateRegistryController.performAttach()
            savedStateRegistryController.performRestore(null)
            loadRuntimeSettings()
            lifecycleRegistry.handleLifecycleEvent(Lifecycle.Event.ON_CREATE)
            Log.i(TAG, "IME Service created successfully.")
        } catch (e: Exception) {
            Log.e(TAG, "Error in onCreate: ${e.message}", e)
        }
    }

    override fun onBindInput() {
        super.onBindInput()
        try {
            lifecycleRegistry.handleLifecycleEvent(Lifecycle.Event.ON_START)
        } catch (e: Exception) {
            Log.e(TAG, "Error in onBindInput: ${e.message}")
        }
    }

    override fun onWindowShown() {
        super.onWindowShown()
        try {
            loadRuntimeSettings()
            lifecycleRegistry.handleLifecycleEvent(Lifecycle.Event.ON_RESUME)
        } catch (e: Exception) {
            Log.e(TAG, "Error in onWindowShown: ${e.message}")
        }
    }

    override fun onWindowHidden() {
        super.onWindowHidden()
        try {
            lifecycleRegistry.handleLifecycleEvent(Lifecycle.Event.ON_PAUSE)
        } catch (e: Exception) {
            Log.e(TAG, "Error in onWindowHidden: ${e.message}")
        }
    }

    override fun onUnbindInput() {
        super.onUnbindInput()
        try {
            lifecycleRegistry.handleLifecycleEvent(Lifecycle.Event.ON_STOP)
        } catch (e: Exception) {
            Log.e(TAG, "Error in onUnbindInput: ${e.message}")
        }
    }

    override fun onDestroy() {
        cancelPendingRecognize()
        try {
            lifecycleRegistry.handleLifecycleEvent(Lifecycle.Event.ON_DESTROY)
            renderer?.destroy()
            renderer = null
            Log.i(TAG, "SPenInputMethodService destroyed.")
        } catch (e: Exception) {
            Log.e(TAG, "Error in onDestroy: ${e.message}")
        }
        super.onDestroy()
    }

    override fun onStartInputView(info: android.view.inputmethod.EditorInfo?, restarting: Boolean) {
        super.onStartInputView(info, restarting)
        try {
            setupFloatingWindow()
        } catch (e: Exception) {
            Log.e(TAG, "Error in onStartInputView: ${e.message}")
        }
    }

    override fun onEvaluateInputViewShown(): Boolean = true

    private fun loadRuntimeSettings() {
        try {
            val prefs = SettingsStore.prefs(this)
            strictStylusOnly = prefs.getBoolean(SettingsStore.KEY_STRICT_STYLUS_ONLY, SettingsStore.DEFAULT_STRICT_STYLUS_ONLY)
            hoverEnabled = prefs.getBoolean(SettingsStore.KEY_HOVER_ENABLED, SettingsStore.DEFAULT_HOVER_ENABLED)
            useCustomHoverCursor = prefs.getString(SettingsStore.KEY_HOVER_CURSOR_MODE, SettingsStore.DEFAULT_HOVER_CURSOR_MODE) == SettingsStore.HOVER_CURSOR_CUSTOM_DOT
            hoverDotSizeDp = prefs.getInt(SettingsStore.KEY_HOVER_DOT_SIZE_DP, SettingsStore.DEFAULT_HOVER_DOT_SIZE_DP)
            isAiActive = prefs.getBoolean(SettingsStore.KEY_AI_ENABLED, SettingsStore.DEFAULT_AI_ENABLED)
            defaultLanguageTag = prefs.getString(SettingsStore.KEY_LANGUAGE, SettingsStore.DEFAULT_LANGUAGE) ?: SettingsStore.DEFAULT_LANGUAGE
            floatingDefaultWidth = prefs.getInt(SettingsStore.KEY_FLOATING_WIDTH_PX, SettingsStore.DEFAULT_FLOATING_WIDTH_PX)
            floatingDefaultHeight = prefs.getInt(SettingsStore.KEY_FLOATING_HEIGHT_PX, SettingsStore.DEFAULT_FLOATING_HEIGHT_PX)
            isLocked = prefs.getBoolean(SettingsStore.KEY_LOCK_ON_START, SettingsStore.DEFAULT_LOCK_ON_START)

            handwritingProcessor?.setLanguage(defaultLanguageTag)
            customHoverPointerIcon = if (useCustomHoverCursor && hoverEnabled) {
                buildCustomDotPointerIcon(hoverDotSizeDp)
            } else null
        } catch (e: Exception) {
            Log.e(TAG, "Error loading settings: ${e.message}")
        }
    }

    private fun buildCustomDotPointerIcon(sizeDp: Int): PointerIcon? {
        return try {
            val density = resources.displayMetrics.density
            val sizePx = (sizeDp * density).toInt().coerceAtLeast(8)
            val bitmap = Bitmap.createBitmap(sizePx, sizePx, Bitmap.Config.ARGB_8888)
            val canvas = Canvas(bitmap)
            val center = sizePx / 2f
            val glowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0x6600FFFF; style = Paint.Style.FILL }
            val corePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xFF00D7FF.toInt(); style = Paint.Style.FILL }
            canvas.drawCircle(center, center, sizePx * 0.48f, glowPaint)
            canvas.drawCircle(center, center, sizePx * 0.20f, corePaint)
            PointerIcon.create(bitmap, center, center)
        } catch (e: Exception) {
            Log.e(TAG, "Error building custom pointer icon: ${e.message}")
            null
        }
    }

    private fun setupFloatingWindow() {
        val dm = resources.displayMetrics
        if (plateWidth <= 0) plateWidth = dm.widthPixels
        if (plateHeight <= 0) plateHeight = (300 * dm.density).toInt()
        if (plateY < 0) plateY = dm.heightPixels - plateHeight
        plateX = plateX.coerceIn(0, (dm.widthPixels - plateWidth).coerceAtLeast(0))
        plateY = plateY.coerceIn(0, (dm.heightPixels - plateHeight).coerceAtLeast(0))
        applyPlateGeometry()
    }

    /** Windows-style geometry: plate is a child of a full-screen transparent
     *  IME window; drag/resize move the child, never the window itself. */
    private fun applyPlateGeometry() {
        window?.window?.let { win ->
            try {
                win.setFlags(
                    android.view.WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL,
                    android.view.WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL
                )
                win.clearFlags(android.view.WindowManager.LayoutParams.FLAG_DIM_BEHIND)
                val params = win.attributes
                params.gravity = Gravity.TOP or Gravity.START
                params.x = 0
                params.y = 0
                params.width = android.view.WindowManager.LayoutParams.MATCH_PARENT
                params.height = android.view.WindowManager.LayoutParams.MATCH_PARENT
                win.attributes = params
            } catch (e: Exception) {
                Log.e(TAG, "Error applying plate geometry: ${e.message}")
            }
        }
        rootLayout?.let { plate ->
            val lp = FrameLayout.LayoutParams(plateWidth, plateHeight, Gravity.TOP or Gravity.START)
            lp.leftMargin = plateX
            lp.topMargin = plateY
            plate.layoutParams = lp
        }
    }

    override fun onComputeInsets(outInsets: Insets) {
        super.onComputeInsets(outInsets)
        // Only the plate area is touchable / counts as keyboard;
        // the rest of the transparent window lets touches reach the app.
        outInsets.touchableInsets = Insets.TOUCHABLE_INSETS_REGION
        outInsets.touchableRegion.set(plateX, plateY, plateX + plateWidth, plateY + plateHeight)
        outInsets.contentTopInsets = plateY
        outInsets.visibleTopInsets = plateY
    }

    override fun onCreateInputView(): View {
        // Compose looks for ViewTreeLifecycleOwner on the window root
        // (parentPanel/decorView), not on the ComposeView itself.
        // Without this the IME crashes on show with:
        // "ViewTreeLifecycleOwner not found from ... parentPanel"
        window?.window?.decorView?.let { decor ->
            decor.setViewTreeLifecycleOwner(this)
            decor.setViewTreeSavedStateRegistryOwner(this)
        }
        return try {
            val surfaceView = SurfaceView(this).apply {
                // NOT on top: zOrderOnTop put the canvas above the Compose
                // toolbar, hiding the whole control strip (black box bug).
                setZOrderOnTop(false)
                holder.setFormat(PixelFormat.TRANSLUCENT)
                holder.addCallback(this@SPenInputMethodService)
                setOnTouchListener { _, event -> handleTouchEvent(event) }
                setOnHoverListener { view, event ->
                    if (!hoverEnabled) return@setOnHoverListener false
                    if (event.getToolType(0) == MotionEvent.TOOL_TYPE_STYLUS) {
                        when (event.actionMasked) {
                            MotionEvent.ACTION_HOVER_ENTER, MotionEvent.ACTION_HOVER_MOVE -> {
                                // Hover must never draw. Only the system pointer
                                // icon follows the pen; ink starts on contact.
                                view.pointerIcon = customHoverPointerIcon ?: PointerIcon.getSystemIcon(this@SPenInputMethodService, currentCursorType)
                                true
                            }
                            MotionEvent.ACTION_HOVER_EXIT -> { view.pointerIcon = null; true }
                            else -> false
                        }
                    } else false
                }
            }

            val composeView = ComposeView(this).apply {
                setViewTreeLifecycleOwner(this@SPenInputMethodService)
                setViewTreeSavedStateRegistryOwner(this@SPenInputMethodService)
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

            val rootLayout = FrameLayout(this).apply {
                // Explicit plate height: without it the IME window collapses
                // to the toolbar height and the canvas gets 0px.
                layoutParams = FrameLayout.LayoutParams(
                    if (plateWidth > 0) plateWidth else resources.displayMetrics.widthPixels,
                    if (plateHeight > 0) plateHeight else (300 * resources.displayMetrics.density).toInt(),
                )
                setViewTreeLifecycleOwner(this@SPenInputMethodService)
                setViewTreeSavedStateRegistryOwner(this@SPenInputMethodService)
                addView(surfaceView, FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT))
                // Guaranteed-visible ink layer above GL surface. If native
                // rendering fails on a device, handwriting still shows.
                val ink = InkOverlayView(this@SPenInputMethodService)
                ink.setOnTouchListener { _, event -> handleTouchEvent(event) }
                inkView = ink
                addView(ink, FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT))
                addView(composeView, FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.WRAP_CONTENT, Gravity.TOP))
            }

            // Big resize handle in the plate's bottom-right corner (Windows-style),
            // not the tiny toolbar corner.
            val handleSize = (96 * resources.displayMetrics.density).toInt()
            var lastRawX = 0f; var lastRawY = 0f
            val resizeHandle = android.widget.TextView(this).apply {
                text = "\u25E2"
                textSize = 44f
                setTextColor(0xFF35D6FF.toInt())
                gravity = Gravity.BOTTOM or Gravity.END
                setOnTouchListener { _, event ->
                    when (event.actionMasked) {
                        MotionEvent.ACTION_DOWN -> { lastRawX = event.rawX; lastRawY = event.rawY; true }
                        MotionEvent.ACTION_MOVE -> {
                            toolbarCallbacks.onResize(event.rawX - lastRawX, event.rawY - lastRawY)
                            lastRawX = event.rawX; lastRawY = event.rawY; true
                        }
                        else -> true
                    }
                }
            }
            rootLayout.addView(resizeHandle, FrameLayout.LayoutParams(handleSize, handleSize, Gravity.BOTTOM or Gravity.END))

            this.surfaceView = surfaceView
            this.rootLayout = rootLayout
            val outer = FrameLayout(this).apply {
                layoutParams = FrameLayout.LayoutParams(
                    FrameLayout.LayoutParams.MATCH_PARENT,
                    FrameLayout.LayoutParams.MATCH_PARENT,
                )
                setViewTreeLifecycleOwner(this@SPenInputMethodService)
                setViewTreeSavedStateRegistryOwner(this@SPenInputMethodService)
                addView(rootLayout)
            }
            applyPlateGeometry()
            outer
        } catch (e: Exception) {
            Log.e(TAG, "Error creating input view: ${e.message}", e)
            View(this) // Fallback to empty view to prevent crash
        }
    }

    private fun normX(px: Float): Float {
        val w = surfaceView?.width?.takeIf { it > 0 } ?: return 0.5f
        return (px / w).coerceIn(0f, 1f)
    }

    private fun normY(py: Float): Float {
        val h = surfaceView?.height?.takeIf { it > 0 } ?: return 0.5f
        return (py / h).coerceIn(0f, 1f)
    }

    private val toolbarCallbacks = object : ToolbarCallbacks {
        override fun onEnterPress() {
            val ic = currentInputConnection ?: return
            val editorInfo = currentInputEditorInfo
            val actionId = editorInfo?.imeOptions?.and(android.view.inputmethod.EditorInfo.IME_MASK_ACTION)
            if (actionId != null && actionId != android.view.inputmethod.EditorInfo.IME_ACTION_NONE && actionId != android.view.inputmethod.EditorInfo.IME_ACTION_UNSPECIFIED) {
                ic.performEditorAction(actionId)
            } else {
                ic.sendKeyEvent(android.view.KeyEvent(android.view.KeyEvent.ACTION_DOWN, android.view.KeyEvent.KEYCODE_ENTER))
                ic.sendKeyEvent(android.view.KeyEvent(android.view.KeyEvent.ACTION_UP, android.view.KeyEvent.KEYCODE_ENTER))
            }
        }
        override fun onEnterLongPress() { currentInputConnection?.commitText("\n", 1) }
        override fun onBackspacePress() {
            val ic = currentInputConnection ?: return
            if (ic.getTextBeforeCursor(1, 0).isNullOrEmpty()) {
                ic.sendKeyEvent(android.view.KeyEvent(android.view.KeyEvent.ACTION_DOWN, android.view.KeyEvent.KEYCODE_DEL))
                ic.sendKeyEvent(android.view.KeyEvent(android.view.KeyEvent.ACTION_UP, android.view.KeyEvent.KEYCODE_DEL))
            } else ic.deleteSurroundingText(1, 0)
        }
        override fun onDrag(deltaX: Float, deltaY: Float) {
            if (isLocked) return
            val dm = resources.displayMetrics
            plateX = (plateX + deltaX.toInt()).coerceIn(0, (dm.widthPixels - plateWidth).coerceAtLeast(0))
            plateY = (plateY + deltaY.toInt()).coerceIn(0, (dm.heightPixels - plateHeight).coerceAtLeast(0))
            applyPlateGeometry()
        }
        override fun onLockToggle(locked: Boolean) { isLocked = locked }
        override fun onResize(deltaX: Float, deltaY: Float) {
            if (isLocked) return
            val dm = resources.displayMetrics
            val minW = (240 * dm.density).toInt()
            val minH = (180 * dm.density).toInt()
            val bottom = plateY + plateHeight
            plateWidth = (plateWidth + deltaX.toInt()).coerceIn(minW, dm.widthPixels)
            // Drag up = taller, drag down = shorter; bottom edge stays put.
            plateHeight = (plateHeight - deltaY.toInt()).coerceIn(minH, (dm.heightPixels * 0.8f).toInt())
            plateX = plateX.coerceIn(0, (dm.widthPixels - plateWidth).coerceAtLeast(0))
            plateY = (bottom - plateHeight).coerceIn(0, (dm.heightPixels - plateHeight).coerceAtLeast(0))
            applyPlateGeometry()
        }
        override fun onCursorChange(type: Int) { currentCursorType = type }
        override fun onDock() {
            val dm = resources.displayMetrics
            plateWidth = dm.widthPixels
            plateHeight = (300 * dm.density).toInt()
            plateX = 0
            plateY = dm.heightPixels - plateHeight
            applyPlateGeometry()
        }
        override fun onAiToggle(active: Boolean) {
            isAiActive = active
            if (!active) handwritingProcessor?.clear()
            SettingsStore.prefs(this@SPenInputMethodService).edit().putBoolean(SettingsStore.KEY_AI_ENABLED, active).apply()
        }
        override fun onLanguageToggle(tag: String) {
            defaultLanguageTag = tag; handwritingProcessor?.setLanguage(tag)
            SettingsStore.prefs(this@SPenInputMethodService).edit().putString(SettingsStore.KEY_LANGUAGE, tag).apply()
        }
        override fun onClearCanvas() { renderer?.clear(); inkView?.clearInk(); handwritingProcessor?.clear() }
    }

    override fun surfaceCreated(holder: SurfaceHolder) {
        // Catch Throwable: UnsatisfiedLinkError is an Error and previously
        // escaped every catch (Exception), crashing the IME on selection.
        try {
            renderer = GlFrontBufferRendererNative(holder.surface).also { r ->
                surfaceReady = r.initialize()
            }
            if (!surfaceReady) Log.e(TAG, "Native renderer failed to initialize; canvas disabled.")
        } catch (t: Throwable) {
            surfaceReady = false
            Log.e(TAG, "Error in surfaceCreated", t)
        }
    }

    override fun surfaceChanged(holder: SurfaceHolder, format: Int, width: Int, height: Int) {
        if (surfaceReady) renderer?.resize(width, height)
    }

    override fun surfaceDestroyed(holder: SurfaceHolder) {
        surfaceReady = false; renderer?.destroy(); renderer = null
    }

    private fun handleTouchEvent(event: MotionEvent): Boolean {
        // Ink + recognition must work even if native GL failed to initialize.
        // Returning false here let the touch fall through and the system
        // hid the keyboard on first stylus contact.
        val toolType = event.getToolType(0)
        if (strictStylusOnly && toolType != MotionEvent.TOOL_TYPE_STYLUS) return true
        val r = renderer
        return when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                cancelPendingRecognize()
                inkView?.startStroke(event.x, event.y)
                handwritingProcessor?.startStroke(event.x, event.y, event.eventTime)
                if (surfaceReady) {
                    r?.recordEvent(event)
                    r?.processGesture(event.x, event.y, event.pressure, event.eventTime, event.actionMasked)
                    r?.drawPoint(normX(event.x), normY(event.y), event.pressure, event.getAxisValue(MotionEvent.AXIS_TILT, 0), 0f)
                    r?.flush()
                }
                true
            }
            MotionEvent.ACTION_MOVE -> {
                for (h in 0 until event.historySize) {
                    val hx = event.getHistoricalX(0, h); val hy = event.getHistoricalY(0, h)
                    inkView?.addPoint(hx, hy)
                    handwritingProcessor?.addPoint(hx, hy, event.getHistoricalEventTime(h))
                    if (surfaceReady) {
                        r?.drawPoint(normX(hx), normY(hy), event.getHistoricalPressure(0, h), event.getHistoricalAxisValue(MotionEvent.AXIS_TILT, 0, h), 0f)
                    }
                }
                inkView?.addPoint(event.x, event.y)
                handwritingProcessor?.addPoint(event.x, event.y, event.eventTime)
                if (surfaceReady) {
                    r?.recordEvent(event)
                    r?.drawPoint(normX(event.x), normY(event.y), event.pressure, event.getAxisValue(MotionEvent.AXIS_TILT, 0), 0f)
                    r?.processGesture(event.x, event.y, event.pressure, event.eventTime, event.actionMasked)
                    r?.flush()
                }
                true
            }
            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                handwritingProcessor?.finishStroke()
                val gesture = if (surfaceReady) {
                    r?.flush()
                    r?.processGesture(event.x, event.y, event.pressure, event.eventTime, event.actionMasked) ?: 0
                } else 0
                if (gesture == GlFrontBufferRendererNative.GESTURE_FLICK_LEFT) {
                    cancelPendingRecognize()
                    toolbarCallbacks.onBackspacePress(); handwritingProcessor?.clear(); inkView?.clearInk(); r?.clear()
                } else if (isAiActive) {
                    scheduleRecognize()
                }
                true
            }
            else -> true
        }
    }

    private fun scheduleRecognize() {
        cancelPendingRecognize()
        val task = Runnable {
            handwritingProcessor?.recognize { text ->
                if (text.isNotEmpty()) {
                    currentInputConnection?.commitText(text, 1)
                    handwritingProcessor?.clear()
                    inkView?.clearInk()
                    renderer?.clear()
                }
            }
        }
        pendingRecognize = task
        recognizeHandler.postDelayed(task, RECOGNIZE_DEBOUNCE_MS)
    }

    private fun cancelPendingRecognize() {
        pendingRecognize?.let { recognizeHandler.removeCallbacks(it) }
        pendingRecognize = null
    }

    companion object {
        private const val TAG = "SPenIME"
        private const val RECOGNIZE_DEBOUNCE_MS = 800L
    }
}


/** Simple, always-works ink layer drawn with Android Canvas. */
class InkOverlayView(context: android.content.Context) : View(context) {
    private val paths = mutableListOf<android.graphics.Path>()
    private var current: android.graphics.Path? = null
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = 0xFF35D6FF.toInt()
        style = Paint.Style.STROKE
        strokeWidth = 9f
        strokeCap = Paint.Cap.ROUND
        strokeJoin = Paint.Join.ROUND
    }
    init { setBackgroundColor(0xFF14171B.toInt()) }
    fun startStroke(x: Float, y: Float) {
        current = android.graphics.Path().apply { moveTo(x, y) }
        paths.add(current!!)
        invalidate()
    }
    fun addPoint(x: Float, y: Float) {
        current?.lineTo(x, y)
        invalidate()
    }
    fun clearInk() {
        paths.clear()
        current = null
        invalidate()
    }
    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        for (path in paths) canvas.drawPath(path, paint)
    }
}
