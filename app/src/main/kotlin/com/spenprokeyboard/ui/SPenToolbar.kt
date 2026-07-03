package com.spenprokeyboard.ui

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.height
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.PointerType
import com.spenprokeyboard.ui.theme.SPenProKeyboardTheme
import androidx.compose.animation.core.*
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.draw.drawBehind


/**
 * Callback interface for toolbar actions.
 * Decouples Compose UI from InputConnection logic — clean separation of concerns.
 */
interface ToolbarCallbacks {
    /** Called on Enter short-press (commit current text / send). */
    fun onEnterPress()

    /** Called on Enter long-press (insert newline character). */
    fun onEnterLongPress()

    /** Called on Backspace press (delete character before cursor). */
    fun onBackspacePress()

    /** Called when the user drags the drag handle. */
    fun onDrag(deltaX: Float, deltaY: Float)

    /** Called when the lock state is toggled. */
    fun onLockToggle(isLocked: Boolean)

    /** Called when the user resizes the window. */
    fun onResize(deltaX: Float, deltaY: Float)

    /** Called when a new cursor is selected. */
    fun onCursorChange(cursorType: Int)

    /** Called to dock the keyboard back to bottom. */
    fun onDock()

    /** Called when AI engine state is toggled. */
    fun onAiToggle(isActive: Boolean)

    /** Called when the language is toggled. */
    fun onLanguageToggle(languageTag: String)

    /** Called to clear the drawing canvas without recognition. */
    fun onClearCanvas()
}

/**
 * SPenToolbar — Jetpack Compose IME Toolbar overlay.
 *
 * Renders as a horizontal strip docked at the bottom of the keyboard panel.
 * Sits on top of the native SurfaceView (EGL canvas) without intercepting
 * stylus touch events that land outside its bounds.
 */
@Composable
fun SPenToolbar(
    callbacks: ToolbarCallbacks,
    modifier: Modifier = Modifier,
    isLocked: Boolean,
    isAiActive: Boolean,
    currentLanguage: String,
) {
    SPenProKeyboardTheme(darkTheme = true) {
        Box(
            modifier = modifier
                .fillMaxWidth()
                .wrapContentHeight()
                .padding(horizontal = 16.dp, vertical = 12.dp)
        ) {
            // "Fasolka" - centered drag handle
            DragHandle(
                callbacks = callbacks,
                modifier = Modifier.align(Alignment.Center)
            )

            // Left-aligned Buttons
            Row(
                modifier = Modifier.align(Alignment.CenterStart),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                LanguageButton(currentLanguage = currentLanguage) {
                    val nextLanguage = if (currentLanguage == "pl-PL") "en-US" else "pl-PL"
                    callbacks.onLanguageToggle(nextLanguage)
                }
                Spacer(modifier = Modifier.width(12.dp))
                AiPowerButton(isActive = isAiActive) {
                    callbacks.onAiToggle(!isAiActive)
                }
                Spacer(modifier = Modifier.width(12.dp))
                LockButton(isLocked = isLocked) {
                    callbacks.onLockToggle(!isLocked)
                }
                Spacer(modifier = Modifier.width(8.dp))
                DockButton { callbacks.onDock() }
                Spacer(modifier = Modifier.width(12.dp))
                // Cursor Selector (STEP 2 Roadmap 04)
                CursorSelector(callbacks)
            }

            // Right-aligned Buttons
            Row(
                modifier = Modifier.align(Alignment.CenterEnd),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                ClearButton(callbacks)
                Spacer(modifier = Modifier.width(8.dp))
                BackspaceButton(callbacks)
                Spacer(modifier = Modifier.width(12.dp))
                EnterButton(callbacks)
                Spacer(modifier = Modifier.width(12.dp))
                // Resize Handle
                ResizeHandle(isLocked = isLocked, callbacks = callbacks)
            }
        }
    }
}

@Composable
fun ResizeHandle(isLocked: Boolean, callbacks: ToolbarCallbacks) {
    Box(
        modifier = Modifier
            .size(32.dp)
            .pointerInput(isLocked) {
                if (!isLocked) {
                    detectDragGestures { change, dragAmount ->
                        change.consume()
                        callbacks.onResize(dragAmount.x, dragAmount.y)
                    }
                }
            },
        contentAlignment = Alignment.BottomEnd
    ) {
        // Draw a small triangle or icon for resize
        Text(
            text = "⌟",
            color = if (isLocked) Color.Transparent else MaterialTheme.colorScheme.onSurfaceVariant,
            fontSize = 24.sp,
            fontWeight = FontWeight.Bold
        )
    }
}

@Composable
fun DragHandle(callbacks: ToolbarCallbacks, modifier: Modifier = Modifier) {
    Box(
        modifier = modifier
            .width(64.dp)
            .height(8.dp)
            .clip(RoundedCornerShape(50))
            .background(MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f))
            .pointerInput(Unit) {
                detectDragGestures { change, dragAmount ->
                    // Handle only finger touches (PointerType.Touch == TOOL_TYPE_FINGER)
                    if (change.type == PointerType.Touch) {
                        change.consume()
                        callbacks.onDrag(dragAmount.x, dragAmount.y)
                    }
                }
            }
    )
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun EnterButton(callbacks: ToolbarCallbacks) {
    Surface(
        shape = RoundedCornerShape(20.dp),
        color = MaterialTheme.colorScheme.primaryContainer,
        modifier = Modifier
            .clip(RoundedCornerShape(20.dp))
            .combinedClickable(
                onClick = { callbacks.onEnterPress() },
                onLongClick = { callbacks.onEnterLongPress() }
            )
    ) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier.padding(horizontal = 24.dp, vertical = 12.dp)
        ) {
            Text(
                text = "Enter",
                color = MaterialTheme.colorScheme.onPrimaryContainer,
                fontWeight = FontWeight.Bold,
                fontSize = 16.sp
            )
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun ClearButton(callbacks: ToolbarCallbacks) {
    Surface(
        shape = CircleShape,
        color = MaterialTheme.colorScheme.tertiaryContainer,
        modifier = Modifier
            .size(48.dp)
            .clip(CircleShape)
            .combinedClickable(
                onClick = { callbacks.onClearCanvas() }
            )
    ) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier.size(48.dp)
        ) {
            Text(
                text = "🗑️",
                color = MaterialTheme.colorScheme.onTertiaryContainer,
                fontSize = 20.sp
            )
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun BackspaceButton(callbacks: ToolbarCallbacks) {
    Surface(
        shape = CircleShape,
        color = MaterialTheme.colorScheme.secondaryContainer,
        modifier = Modifier
            .size(48.dp)
            .clip(CircleShape)
            .combinedClickable(
                onClick = { callbacks.onBackspacePress() }
            )
    ) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier.size(48.dp)
        ) {
            Text(
                text = "⌫",
                color = MaterialTheme.colorScheme.onSecondaryContainer,
                fontWeight = FontWeight.Bold,
                fontSize = 20.sp
            )
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun LockButton(isLocked: Boolean, onToggle: () -> Unit) {
    Surface(
        shape = CircleShape,
        color = if (isLocked) MaterialTheme.colorScheme.errorContainer else MaterialTheme.colorScheme.surfaceVariant,
        modifier = Modifier
            .size(48.dp)
            .clip(CircleShape)
            .combinedClickable(
                onClick = onToggle
            )
    ) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier.size(48.dp)
        ) {
            Text(
                text = if (isLocked) "🔒" else "🔓",
                color = if (isLocked) MaterialTheme.colorScheme.onErrorContainer else MaterialTheme.colorScheme.onSurfaceVariant,
                fontSize = 20.sp
            )
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun CursorSelector(callbacks: ToolbarCallbacks) {
    val cursors = listOf(
        android.view.PointerIcon.TYPE_CROSSHAIR to "✛",
        android.view.PointerIcon.TYPE_HAND to "✋",
        android.view.PointerIcon.TYPE_ARROW to "🏹"
    )
    Row(verticalAlignment = Alignment.CenterVertically) {
        cursors.forEach { (type, icon) ->
            CursorButton(icon = icon) {
                callbacks.onCursorChange(type)
            }
            Spacer(modifier = Modifier.width(4.dp))
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun CursorButton(icon: String, onClick: () -> Unit) {
    Surface(
        shape = CircleShape,
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
        modifier = Modifier
            .size(36.dp)
            .clip(CircleShape)
            .combinedClickable(onClick = onClick)
    ) {
        Box(contentAlignment = Alignment.Center) {
            Text(text = icon, fontSize = 14.sp)
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun DockButton(onClick: () -> Unit) {
    Surface(
        shape = CircleShape,
        color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.8f),
        modifier = Modifier
            .size(36.dp)
            .clip(CircleShape)
            .combinedClickable(onClick = onClick)
    ) {
        Box(contentAlignment = Alignment.Center) {
            Text(text = "⚓", fontSize = 16.sp)
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun AiPowerButton(isActive: Boolean, onClick: () -> Unit) {
    val infiniteTransition = rememberInfiniteTransition(label = "Glow")
    val alpha by infiniteTransition.animateFloat(
        initialValue = 0.2f,
        targetValue = 0.6f,
        animationSpec = infiniteRepeatable(
            animation = tween(1000, easing = LinearEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "Alpha"
    )

    val glowColor = if (isActive) Color(0xFF64FFDA) else Color.Gray

    Surface(
        shape = CircleShape,
        color = MaterialTheme.colorScheme.surface,
        modifier = Modifier
            .size(48.dp)
            .clip(CircleShape)
            .drawBehind {
                if (isActive) {
                    drawCircle(
                        color = glowColor.copy(alpha = alpha),
                        radius = size.maxDimension / 2 + 8.dp.toPx()
                    )
                }
            }
            .combinedClickable(onClick = onClick)
    ) {
        Box(contentAlignment = Alignment.Center) {
            Text(
                text = if (isActive) "💡" else "🔌",
                fontSize = 20.sp
            )
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun LanguageButton(currentLanguage: String, onClick: () -> Unit) {
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.secondary,
        modifier = Modifier
            .height(36.dp)
            .clip(RoundedCornerShape(12.dp))
            .combinedClickable(onClick = onClick)
    ) {
        Box(contentAlignment = Alignment.Center, modifier = Modifier.padding(horizontal = 12.dp)) {
            Text(
                text = if (currentLanguage == "pl-PL") "PL" else "EN",
                color = MaterialTheme.colorScheme.onSecondary,
                fontSize = 14.sp,
                fontWeight = FontWeight.Bold
            )
        }
    }
}

