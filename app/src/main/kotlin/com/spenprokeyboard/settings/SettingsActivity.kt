package com.spenprokeyboard.settings

import android.os.Bundle
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.spenprokeyboard.ui.theme.SPenProKeyboardTheme

/**
 * SettingsActivity — keyboard configuration screen.
 *
 * Enforces:
 * - Edge-to-Edge mode (API 36 WindowCompat)
 * - 120Hz preferred refresh rate
 * - Hardware-accelerated rendering
 */
class SettingsActivity : ComponentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        // Edge-to-Edge: removes system bar insets from our layout
        enableEdgeToEdge()

        // Prefer 120Hz refresh rate (system will choose closest available)
        window.attributes = window.attributes.also { attrs ->
            attrs.preferredRefreshRate = 120f
            attrs.preferredMinDisplayRefreshRate = 60f
        }

        setContent {
            SPenProKeyboardTheme {
                Scaffold(modifier = Modifier.fillMaxSize()) { innerPadding ->
                    SettingsScreen(modifier = Modifier.padding(innerPadding))
                }
            }
        }
    }
}

@Composable
private fun SettingsScreen(modifier: Modifier = Modifier) {
    Surface(
        modifier = modifier.fillMaxSize(),
        color = MaterialTheme.colorScheme.background
    ) {
        // TODO (STEP 2 extension): Full settings UI with Compose
        Text(
            text = "S Pen Pro Keyboard — Settings",
            modifier = Modifier.padding(24.dp),
            style = MaterialTheme.typography.headlineMedium
        )
    }
}
