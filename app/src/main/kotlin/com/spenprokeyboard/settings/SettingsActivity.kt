package com.spenprokeyboard.settings

import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.provider.Settings
import android.view.inputmethod.InputMethodManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.google.mlkit.common.model.DownloadConditions
import com.google.mlkit.common.model.RemoteModelManager
import com.google.mlkit.vision.digitalink.DigitalInkRecognitionModel
import com.google.mlkit.vision.digitalink.DigitalInkRecognitionModelIdentifier
import com.spenprokeyboard.ime.SPenInputMethodService
import com.spenprokeyboard.ml.HandwritingProcessor
import com.spenprokeyboard.ui.theme.SPenProKeyboardTheme

/**
 * SettingsActivity - keyboard configuration screen.
 *
 * Enforces:
 * - Edge-to-Edge mode
 * - 120Hz preferred refresh rate
 * - Auto-download ML Kit handwriting models on first launch (KROK 3.2)
 */
class SettingsActivity : ComponentActivity() {

    // ML model download status map: languageTag -> isDownloaded
    private val mlModelStatus = mutableStateOf<Map<String, Boolean>>(emptyMap())

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        enableEdgeToEdge()

        // Request 120Hz refresh rate for smoother animations
        window.attributes = window.attributes.also { attrs ->
            attrs.preferredRefreshRate = 120f
        }

        // Auto-download required ML Kit models on activity start
        ensureMlModelsDownloaded(listOf("pl-PL", "en-US"))

        setContent {
            SPenProKeyboardTheme {
                Scaffold(modifier = Modifier.fillMaxSize()) { innerPadding ->
                    SettingsScreen(
                        modifier = Modifier.padding(innerPadding),
                        activity = this,
                        mlModelStatus = mlModelStatus.value,
                    )
                }
            }
        }
    }

    /**
     * For each language tag, checks if the ML Kit model is already downloaded.
     * If not — triggers download without blocking the UI.
     * Updates [mlModelStatus] reactively so the UI can reflect the state.
     */
    private fun ensureMlModelsDownloaded(languageTags: List<String>) {
        val remoteModelManager = RemoteModelManager.getInstance()
        val statusMap = mlModelStatus.value.toMutableMap()

        languageTags.forEach { tag ->
            val identifier = DigitalInkRecognitionModelIdentifier.fromLanguageTag(tag) ?: return@forEach
            val model = DigitalInkRecognitionModel.builder(identifier).build()

            remoteModelManager.isModelDownloaded(model)
                .addOnSuccessListener { isDownloaded ->
                    statusMap[tag] = isDownloaded
                    mlModelStatus.value = statusMap.toMap()

                    if (!isDownloaded) {
                        android.util.Log.i("SettingsActivity", "Model $tag not found. Starting download...")
                        val processor = HandwritingProcessor()
                        processor.downloadModel(tag)

                        // Re-check after download attempt to update UI status
                        remoteModelManager.download(
                            model,
                            DownloadConditions.Builder().build()
                        ).addOnSuccessListener {
                            statusMap[tag] = true
                            mlModelStatus.value = statusMap.toMap()
                            android.util.Log.i("SettingsActivity", "Model $tag downloaded successfully.")
                        }.addOnFailureListener { e ->
                            android.util.Log.e("SettingsActivity", "Model $tag download failed.", e)
                        }
                    }
                }
                .addOnFailureListener { e ->
                    android.util.Log.e("SettingsActivity", "isModelDownloaded check failed for $tag", e)
                }
        }
    }
}

@Composable
private fun SettingsScreen(
    modifier: Modifier = Modifier,
    activity: ComponentActivity,
    mlModelStatus: Map<String, Boolean> = emptyMap(),
) {
    val prefs = remember { SettingsStore.prefs(activity) }

    var strictStylusOnly by remember {
        mutableStateOf(
            prefs.getBoolean(
                SettingsStore.KEY_STRICT_STYLUS_ONLY,
                SettingsStore.DEFAULT_STRICT_STYLUS_ONLY,
            ),
        )
    }
    var hoverEnabled by remember {
        mutableStateOf(
            prefs.getBoolean(
                SettingsStore.KEY_HOVER_ENABLED,
                SettingsStore.DEFAULT_HOVER_ENABLED,
            ),
        )
    }
    var hoverCursorMode by remember {
        mutableStateOf(
            prefs.getString(
                SettingsStore.KEY_HOVER_CURSOR_MODE,
                SettingsStore.DEFAULT_HOVER_CURSOR_MODE,
            ) ?: SettingsStore.DEFAULT_HOVER_CURSOR_MODE,
        )
    }
    var hoverDotSizeDp by remember {
        mutableIntStateOf(
            prefs.getInt(
                SettingsStore.KEY_HOVER_DOT_SIZE_DP,
                SettingsStore.DEFAULT_HOVER_DOT_SIZE_DP,
            ),
        )
    }
    var aiEnabled by remember {
        mutableStateOf(
            prefs.getBoolean(
                SettingsStore.KEY_AI_ENABLED,
                SettingsStore.DEFAULT_AI_ENABLED,
            ),
        )
    }
    var language by remember {
        mutableStateOf(
            prefs.getString(
                SettingsStore.KEY_LANGUAGE,
                SettingsStore.DEFAULT_LANGUAGE,
            ) ?: SettingsStore.DEFAULT_LANGUAGE,
        )
    }
    var floatingWidthPx by remember {
        mutableIntStateOf(
            prefs.getInt(
                SettingsStore.KEY_FLOATING_WIDTH_PX,
                SettingsStore.DEFAULT_FLOATING_WIDTH_PX,
            ),
        )
    }
    var floatingHeightPx by remember {
        mutableIntStateOf(
            prefs.getInt(
                SettingsStore.KEY_FLOATING_HEIGHT_PX,
                SettingsStore.DEFAULT_FLOATING_HEIGHT_PX,
            ),
        )
    }
    var lockOnStart by remember {
        mutableStateOf(
            prefs.getBoolean(
                SettingsStore.KEY_LOCK_ON_START,
                SettingsStore.DEFAULT_LOCK_ON_START,
            ),
        )
    }

    fun saveBoolean(key: String, value: Boolean) {
        prefs.edit().putBoolean(key, value).apply()
    }

    fun saveInt(key: String, value: Int) {
        prefs.edit().putInt(key, value).apply()
    }

    fun saveString(key: String, value: String) {
        prefs.edit().putString(key, value).apply()
    }

    Surface(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState()),
        color = MaterialTheme.colorScheme.background,
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Text(
                text = "S Pen Pro Keyboard Settings",
                style = MaterialTheme.typography.headlineMedium,
                fontWeight = FontWeight.Bold,
            )

            // ── KROK 4.1: IME Activation Flow — step-by-step keyboard setup ──────
            ImeActivationSection(activity = activity)

            SettingsSection(title = "Input and Palm Rejection") {
                SettingsSwitchRow(
                    title = "Strict stylus-only input",
                    subtitle = "Ignore finger/palm events in drawing area",
                    checked = strictStylusOnly,
                ) {
                    strictStylusOnly = it
                    saveBoolean(SettingsStore.KEY_STRICT_STYLUS_ONLY, it)
                }

                HorizontalDivider(modifier = Modifier.padding(vertical = 8.dp))

                SettingsSwitchRow(
                    title = "Hover feedback enabled",
                    subtitle = "Show cursor while S Pen is hovering",
                    checked = hoverEnabled,
                ) {
                    hoverEnabled = it
                    saveBoolean(SettingsStore.KEY_HOVER_ENABLED, it)
                }
            }

            SettingsSection(title = "Hover Cursor") {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(
                        selected = hoverCursorMode == SettingsStore.HOVER_CURSOR_SYSTEM,
                        onClick = {
                            hoverCursorMode = SettingsStore.HOVER_CURSOR_SYSTEM
                            saveString(SettingsStore.KEY_HOVER_CURSOR_MODE, hoverCursorMode)
                        },
                        label = { Text("System") },
                    )
                    FilterChip(
                        selected = hoverCursorMode == SettingsStore.HOVER_CURSOR_CUSTOM_DOT,
                        onClick = {
                            hoverCursorMode = SettingsStore.HOVER_CURSOR_CUSTOM_DOT
                            saveString(SettingsStore.KEY_HOVER_CURSOR_MODE, hoverCursorMode)
                        },
                        label = { Text("Custom Dot") },
                    )
                }

                Spacer(modifier = Modifier.height(8.dp))

                Text("Dot size: ${hoverDotSizeDp}dp")
                Slider(
                    value = hoverDotSizeDp.toFloat(),
                    onValueChange = { value ->
                        hoverDotSizeDp = value.toInt()
                        saveInt(SettingsStore.KEY_HOVER_DOT_SIZE_DP, hoverDotSizeDp)
                    },
                    valueRange = 8f..36f,
                )
            }

            SettingsSection(title = "AI and Language") {
                SettingsSwitchRow(
                    title = "AI handwriting recognition",
                    subtitle = "Convert pen strokes into text",
                    checked = aiEnabled,
                ) {
                    aiEnabled = it
                    saveBoolean(SettingsStore.KEY_AI_ENABLED, it)
                }

                Spacer(modifier = Modifier.height(8.dp))

                // ── ML Model download status ─────────────────────────────────
                if (mlModelStatus.isNotEmpty()) {
                    Text(
                        text = "Model status:",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        mlModelStatus.forEach { (tag, ready) ->
                            FilterChip(
                                selected = ready,
                                onClick = {},
                                label = {
                                    Text(
                                        text = if (ready) "$tag ✓" else "$tag ↓",
                                        style = MaterialTheme.typography.labelSmall,
                                    )
                                },
                            )
                        }
                    }
                    Spacer(modifier = Modifier.height(6.dp))
                }

                Text("Default recognition language")
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf("pl-PL", "en-US", "de-DE").forEach { option ->
                        FilterChip(
                            selected = language == option,
                            onClick = {
                                language = option
                                saveString(SettingsStore.KEY_LANGUAGE, option)
                            },
                            label = { Text(option) },
                        )
                    }
                }
            }

            SettingsSection(title = "Floating Window Defaults") {
                Text("Default width: ${floatingWidthPx}px")
                Slider(
                    value = floatingWidthPx.toFloat(),
                    onValueChange = { value ->
                        floatingWidthPx = value.toInt()
                        saveInt(SettingsStore.KEY_FLOATING_WIDTH_PX, floatingWidthPx)
                    },
                    valueRange = 600f..1600f,
                )

                Spacer(modifier = Modifier.height(8.dp))

                Text("Default height: ${floatingHeightPx}px")
                Slider(
                    value = floatingHeightPx.toFloat(),
                    onValueChange = { value ->
                        floatingHeightPx = value.toInt()
                        saveInt(SettingsStore.KEY_FLOATING_HEIGHT_PX, floatingHeightPx)
                    },
                    valueRange = 400f..1200f,
                )

                HorizontalDivider(modifier = Modifier.padding(vertical = 8.dp))

                SettingsSwitchRow(
                    title = "Lock position on start",
                    subtitle = "Disable drag/resize until unlocked",
                    checked = lockOnStart,
                ) {
                    lockOnStart = it
                    saveBoolean(SettingsStore.KEY_LOCK_ON_START, it)
                }
            }

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(onClick = {
                    strictStylusOnly = SettingsStore.DEFAULT_STRICT_STYLUS_ONLY
                    hoverEnabled = SettingsStore.DEFAULT_HOVER_ENABLED
                    hoverCursorMode = SettingsStore.DEFAULT_HOVER_CURSOR_MODE
                    hoverDotSizeDp = SettingsStore.DEFAULT_HOVER_DOT_SIZE_DP
                    aiEnabled = SettingsStore.DEFAULT_AI_ENABLED
                    language = SettingsStore.DEFAULT_LANGUAGE
                    floatingWidthPx = SettingsStore.DEFAULT_FLOATING_WIDTH_PX
                    floatingHeightPx = SettingsStore.DEFAULT_FLOATING_HEIGHT_PX
                    lockOnStart = SettingsStore.DEFAULT_LOCK_ON_START

                    prefs.edit()
                        .putBoolean(SettingsStore.KEY_STRICT_STYLUS_ONLY, strictStylusOnly)
                        .putBoolean(SettingsStore.KEY_HOVER_ENABLED, hoverEnabled)
                        .putString(SettingsStore.KEY_HOVER_CURSOR_MODE, hoverCursorMode)
                        .putInt(SettingsStore.KEY_HOVER_DOT_SIZE_DP, hoverDotSizeDp)
                        .putBoolean(SettingsStore.KEY_AI_ENABLED, aiEnabled)
                        .putString(SettingsStore.KEY_LANGUAGE, language)
                        .putInt(SettingsStore.KEY_FLOATING_WIDTH_PX, floatingWidthPx)
                        .putInt(SettingsStore.KEY_FLOATING_HEIGHT_PX, floatingHeightPx)
                        .putBoolean(SettingsStore.KEY_LOCK_ON_START, lockOnStart)
                        .apply()
                }) {
                    Text("Reset Defaults")
                }

                Spacer(modifier = Modifier.width(6.dp))

                Button(onClick = { activity.finish() }) {
                    Text("Close")
                }
            }
        }
    }
}

@Composable
private fun SettingsSection(title: String, content: @Composable () -> Unit) {
    Card(modifier = Modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
            )
            content()
        }
    }
}

@Composable
private fun SettingsSwitchRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(text = title, style = MaterialTheme.typography.bodyLarge)
            Spacer(modifier = Modifier.height(2.dp))
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Spacer(modifier = Modifier.width(10.dp))
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}

/**
 * ImeActivationSection — KROK 4.1
 *
 * Guides the user through the 2-step IME activation process:
 *   1. Enable S Pen Keyboard in system settings (ACTION_INPUT_METHOD_SETTINGS)
 *   2. Set it as the default input method (InputMethodManager.showInputMethodPicker)
 *
 * Uses DisposableEffect on Lifecycle.ON_RESUME to auto-refresh status after
 * the user returns from the system settings screen.
 */
@Composable
private fun ImeActivationSection(activity: ComponentActivity) {
    val imm = remember {
        activity.getSystemService(Context.INPUT_METHOD_SERVICE) as InputMethodManager
    }
    val imeId = remember { activity.packageName + "/.ime.SPenInputMethodService" }

    // Reactive status — refreshed every time the activity comes back to foreground
    var isImeEnabled by remember { mutableStateOf(false) }
    var isImeDefault by remember { mutableStateOf(false) }

    fun refreshStatus() {
        val enabledIds = imm.enabledInputMethodList.map { it.id }
        isImeEnabled = enabledIds.any { it == imeId }
        val defaultId = Settings.Secure.getString(
            activity.contentResolver,
            Settings.Secure.DEFAULT_INPUT_METHOD
        )
        isImeDefault = defaultId == imeId
    }

    // Auto-refresh on resume (user may have changed settings in system Settings app)
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    DisposableEffect(lifecycle) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) refreshStatus()
        }
        lifecycle.addObserver(observer)
        onDispose { lifecycle.removeObserver(observer) }
    }

    SettingsSection(title = "🔑 Keyboard Activation") {
        // Step 1 — Enable IME
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = androidx.compose.ui.Alignment.CenterVertically,
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "Step 1: Enable keyboard",
                    style = MaterialTheme.typography.bodyLarge,
                    fontWeight = FontWeight.SemiBold,
                )
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = if (isImeEnabled) "✅ Enabled" else "❌ Not enabled",
                    style = MaterialTheme.typography.bodySmall,
                    color = if (isImeEnabled) Color(0xFF4CAF50) else MaterialTheme.colorScheme.error,
                )
            }
            Spacer(modifier = Modifier.width(8.dp))
            OutlinedButton(
                onClick = {
                    activity.startActivity(Intent(Settings.ACTION_INPUT_METHOD_SETTINGS))
                },
                enabled = !isImeEnabled,
            ) {
                Text("Open Settings")
            }
        }

        HorizontalDivider(modifier = Modifier.padding(vertical = 8.dp))

        // Step 2 — Set as default
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = androidx.compose.ui.Alignment.CenterVertically,
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "Step 2: Set as default",
                    style = MaterialTheme.typography.bodyLarge,
                    fontWeight = FontWeight.SemiBold,
                )
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = if (isImeDefault) "✅ Active" else "⚠️ Not default",
                    style = MaterialTheme.typography.bodySmall,
                    color = if (isImeDefault) Color(0xFF4CAF50) else MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Spacer(modifier = Modifier.width(8.dp))
            Button(
                onClick = { imm.showInputMethodPicker() },
                enabled = isImeEnabled && !isImeDefault,
            ) {
                Text("Set Default")
            }
        }
    }
}
