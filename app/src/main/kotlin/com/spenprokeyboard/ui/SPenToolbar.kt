package com.spenprokeyboard.ui

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.PointerType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

interface ToolbarCallbacks {
    fun onEnterPress()
    fun onEnterLongPress()
    fun onBackspacePress()
    fun onDrag(deltaX: Float, deltaY: Float)
    fun onLockToggle(locked: Boolean)
    fun onResize(deltaX: Float, deltaY: Float)
    fun onCursorChange(type: Int)
    fun onDock()
    fun onAiToggle(active: Boolean)
    fun onLanguageToggle(languageTag: String)
    fun onClearCanvas()
}

// ── VEXTRO aluminium plate palette ──────────────────────────────────────────
// Brushed dark aluminium, one cyan accent, nothing else.
private val PlateTop = Color(0xFF2A2E33)
private val PlateMid = Color(0xFF1B1E22)
private val PlateBottom = Color(0xFF121417)
private val Hairline = Color(0xFF3A4048)
private val Ink = Color(0xFFE8ECEF)
private val InkDim = Color(0xFF9AA3AD)
private val Accent = Color(0xFF35D6FF)
private val KeyFace = Color(0xFF262B31)
private val KeyEdge = Color(0xFF3D454F)

/**
 * SPenToolbar — the control strip of the aluminium plate.
 *
 * One row, fits a 360dp phone: language, AI, lock, dock | drag | clear,
 * backspace, enter, resize corner. No emoji, no floating buttons on the
 * canvas — the strip has its own brushed-metal surface and a cyan hairline.
 */
@Composable
fun SPenToolbar(
    callbacks: ToolbarCallbacks,
    modifier: Modifier = Modifier,
    isLocked: Boolean,
    isAiActive: Boolean,
    currentLanguage: String,
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .background(
                Brush.verticalGradient(listOf(PlateTop, PlateMid, PlateBottom))
            )
            .drawBehind {
                // Cyan hairline on the top edge of the plate.
                drawLine(
                    color = Accent.copy(alpha = 0.55f),
                    start = Offset(0f, 0f),
                    end = Offset(size.width, 0f),
                    strokeWidth = 1.5f,
                )
                // Brushed-metal streaks.
                var y = 6f
                while (y < size.height) {
                    drawLine(
                        color = Color.White.copy(alpha = 0.018f),
                        start = Offset(0f, y),
                        end = Offset(size.width, y),
                        strokeWidth = 1f,
                    )
                    y += 5f
                }
            }
            .padding(horizontal = 10.dp, vertical = 8.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            PlateKey(label = if (currentLanguage == "pl-PL") "PL" else "EN", wide = true) {
                callbacks.onLanguageToggle(if (currentLanguage == "pl-PL") "en-US" else "pl-PL")
            }
            AiKey(isActive = isAiActive) { callbacks.onAiToggle(!isAiActive) }
            LockKey(isLocked = isLocked) { callbacks.onLockToggle(!isLocked) }
            PlateKey(label = "⌄") { callbacks.onDock() }

            DragHandle(
                callbacks = callbacks,
                enabled = !isLocked,
                modifier = Modifier.weight(1f),
            )

            PlateKey(label = "✕") { callbacks.onClearCanvas() }
            PlateKey(label = "⌫") { callbacks.onBackspacePress() }
            EnterKey(callbacks)
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun PlateKey(label: String, wide: Boolean = false, onClick: () -> Unit) {
    Box(
        modifier = Modifier
            .size(width = if (wide) 46.dp else 40.dp, height = 40.dp)
            .clip(RoundedCornerShape(10.dp))
            .background(Brush.verticalGradient(listOf(KeyFace, PlateBottom)))
            .border(1.dp, KeyEdge, RoundedCornerShape(10.dp))
            .combinedClickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Text(label, color = Ink, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun EnterKey(callbacks: ToolbarCallbacks) {
    Box(
        modifier = Modifier
            .size(width = 58.dp, height = 40.dp)
            .clip(RoundedCornerShape(10.dp))
            .background(Brush.verticalGradient(listOf(Color(0xFF12333D), Color(0xFF0B2229))))
            .border(1.dp, Accent.copy(alpha = 0.7f), RoundedCornerShape(10.dp))
            .combinedClickable(
                onClick = { callbacks.onEnterPress() },
                onLongClick = { callbacks.onEnterLongPress() },
            ),
        contentAlignment = Alignment.Center,
    ) {
        Text("⏎", color = Accent, fontSize = 18.sp, fontWeight = FontWeight.Bold)
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun LockKey(isLocked: Boolean, onToggle: () -> Unit) {
    Box(
        modifier = Modifier
            .size(40.dp)
            .clip(RoundedCornerShape(10.dp))
            .background(Brush.verticalGradient(listOf(KeyFace, PlateBottom)))
            .border(
                1.dp,
                if (isLocked) Accent.copy(alpha = 0.8f) else KeyEdge,
                RoundedCornerShape(10.dp),
            )
            .combinedClickable(onClick = onToggle),
        contentAlignment = Alignment.Center,
    ) {
        // Padlock drawn, not emoji: shackle + body; open shackle when unlocked.
        Box(
            modifier = Modifier.size(18.dp).drawBehind {
                val c = if (isLocked) Accent else InkDim
                val w = size.width
                val h = size.height
                // body
                drawRoundRect(
                    color = c,
                    topLeft = Offset(w * 0.18f, h * 0.45f),
                    size = androidx.compose.ui.geometry.Size(w * 0.64f, h * 0.48f),
                    cornerRadius = androidx.compose.ui.geometry.CornerRadius(3f, 3f),
                )
                // shackle
                drawArc(
                    color = c,
                    startAngle = 180f,
                    sweepAngle = if (isLocked) 180f else 120f,
                    useCenter = false,
                    topLeft = Offset(w * 0.28f, h * 0.08f),
                    size = androidx.compose.ui.geometry.Size(w * 0.44f, h * 0.5f),
                    style = androidx.compose.ui.graphics.drawscope.Stroke(width = 2.4f),
                )
            }
        )
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun AiKey(isActive: Boolean, onClick: () -> Unit) {
    val transition = rememberInfiniteTransition(label = "aiGlow")
    val alpha by transition.animateFloat(
        initialValue = 0.25f,
        targetValue = 0.75f,
        animationSpec = infiniteRepeatable(
            animation = tween(1400, easing = LinearEasing),
            repeatMode = RepeatMode.Reverse,
        ),
        label = "aiAlpha",
    )
    Box(
        modifier = Modifier
            .size(40.dp)
            .clip(RoundedCornerShape(10.dp))
            .background(Brush.verticalGradient(listOf(KeyFace, PlateBottom)))
            .border(1.dp, KeyEdge, RoundedCornerShape(10.dp))
            .combinedClickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Box(
            modifier = Modifier
                .size(9.dp)
                .clip(CircleShape)
                .background(if (isActive) Accent.copy(alpha = alpha) else InkDim.copy(alpha = 0.35f))
        )
        Spacer(Modifier.width(0.dp))
        Text(
            "AI",
            color = if (isActive) Ink else InkDim,
            fontSize = 11.sp,
            fontWeight = FontWeight.Bold,
            modifier = Modifier.padding(top = 22.dp),
        )
    }
}

@Composable
private fun DragHandle(callbacks: ToolbarCallbacks, enabled: Boolean, modifier: Modifier = Modifier) {
    Box(
        modifier = modifier
            .height(52.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(Color.White.copy(alpha = 0.05f))
            .pointerInput(enabled) {
                if (enabled) {
                    detectDragGestures { change, dragAmount ->
                        // Finger or stylus: grabbing the top bar moves the plate.
                        change.consume()
                        callbacks.onDrag(dragAmount.x, dragAmount.y)
                    }
                }
            },
        contentAlignment = Alignment.Center,
    ) {
        // Engraved grip: three short lines.
        Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
            repeat(3) {
                Box(
                    Modifier
                        .width(72.dp)
                        .height(4.dp)
                        .clip(RoundedCornerShape(50))
                        .background(if (enabled) InkDim.copy(alpha = 0.65f) else InkDim.copy(alpha = 0.2f))
                )
            }
        }
    }
}

@Composable
private fun ResizeCorner(isLocked: Boolean, callbacks: ToolbarCallbacks) {
    Box(
        modifier = Modifier
            .size(28.dp)
            .pointerInput(isLocked) {
                if (!isLocked) {
                    detectDragGestures { change, dragAmount ->
                        change.consume()
                        callbacks.onResize(dragAmount.x, dragAmount.y)
                    }
                }
            }
            .drawBehind {
                val c = if (isLocked) InkDim.copy(alpha = 0.25f) else Accent.copy(alpha = 0.8f)
                // Corner grip lines, bottom-right.
                for (i in 0..2) {
                    val inset = i * 6f
                    drawLine(
                        color = c,
                        start = Offset(size.width - 4f - inset, size.height - 4f),
                        end = Offset(size.width - 4f, size.height - 4f - inset),
                        strokeWidth = 2f,
                    )
                }
            }
    )
}
