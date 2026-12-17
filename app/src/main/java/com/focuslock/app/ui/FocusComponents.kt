package com.focuslock.app.ui

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.focuslock.app.R
import com.focuslock.app.lockdown.Mode
import com.focuslock.app.lockdown.Store
import com.focuslock.app.service.LockdownService
import com.focuslock.app.ui.theme.FocusColors
import kotlinx.coroutines.delay
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

// ============================================================== backdrop

/**
 * Deep-space backdrop: layered aurora glows (cyan / indigo / violet), a faint
 * engineering grid and a sparse starfield. Static Canvas: zero animation cost.
 */
@Composable
fun NebulaBackground(modifier: Modifier) {
    Canvas(modifier) {
        val w = size.width
        val h = size.height
        drawCircle(
            brush = Brush.radialGradient(
                listOf(FocusColors.Indigo.copy(alpha = 0.30f), Color.Transparent),
                center = Offset(w * 0.05f, h * 0.02f), radius = w * 0.95f
            ),
            radius = w * 0.95f, center = Offset(w * 0.05f, h * 0.02f)
        )
        drawCircle(
            brush = Brush.radialGradient(
                listOf(FocusColors.Cyan.copy(alpha = 0.15f), Color.Transparent),
                center = Offset(w * 0.98f, h * 0.20f), radius = w * 0.60f
            ),
            radius = w * 0.60f, center = Offset(w * 0.98f, h * 0.20f)
        )
        drawCircle(
            brush = Brush.radialGradient(
                listOf(FocusColors.Violet.copy(alpha = 0.20f), Color.Transparent),
                center = Offset(w * 0.86f, h * 0.98f), radius = w * 0.85f
            ),
            radius = w * 0.85f, center = Offset(w * 0.86f, h * 0.98f)
        )
        // Faint engineering grid
        val cols = 8
        for (i in 1 until cols) {
            val x = w * i / cols
            drawLine(Color.White.copy(alpha = 0.028f), Offset(x, 0f), Offset(x, h), strokeWidth = 1f)
        }
        val rows = 14
        for (i in 1 until rows) {
            val y = h * i / rows
            drawLine(Color.White.copy(alpha = 0.022f), Offset(0f, y), Offset(w, y), strokeWidth = 1f)
        }
        // Horizon scan line
        drawLine(
            brush = Brush.horizontalGradient(
                listOf(
                    Color.Transparent,
                    FocusColors.Cyan.copy(alpha = 0.28f),
                    Color.Transparent
                )
            ),
            start = Offset(0f, h * 0.26f),
            end = Offset(w, h * 0.26f),
            strokeWidth = 1.5f
        )
        val stars = listOf(
            Triple(0.07f, 0.30f, 0.75f), Triple(0.22f, 0.12f, 0.45f),
            Triple(0.34f, 0.42f, 0.30f), Triple(0.55f, 0.08f, 0.60f),
            Triple(0.68f, 0.30f, 0.38f), Triple(0.82f, 0.52f, 0.50f),
            Triple(0.15f, 0.62f, 0.40f), Triple(0.45f, 0.70f, 0.28f),
            Triple(0.62f, 0.58f, 0.45f), Triple(0.90f, 0.72f, 0.32f),
            Triple(0.28f, 0.85f, 0.36f), Triple(0.75f, 0.90f, 0.40f)
        )
        stars.forEach { (x, y, a) ->
            drawCircle(
                color = Color.White.copy(alpha = a),
                radius = w * 0.0016f,
                center = Offset(w * x, h * y)
            )
        }
    }
}

// ============================================================== brand mark

/** New Focus emblem (hex core + neon padlock) as a vector drawable. */
@Composable
fun BrandMark(modifier: Modifier = Modifier) {
    Image(
        painter = painterResource(id = R.drawable.ic_brand_mark),
        contentDescription = null,
        modifier = modifier
    )
}

// ============================================================== surfaces

/**
 * Signature glass card: deep navy vertical gradient, luminous accent rim and
 * a soft coloured glow. Optional click turns the whole card into a tile.
 */
@Composable
fun FocusCard(
    modifier: Modifier = Modifier,
    accent: Color = FocusColors.Cyan,
    accentEnd: Color = FocusColors.Indigo,
    padding: Dp = 18.dp,
    onClick: (() -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit
) {
    val shape = RoundedCornerShape(24.dp)
    val base = modifier
        .shadow(
            elevation = 14.dp,
            shape = shape,
            clip = false,
            ambientColor = accent.copy(alpha = 0.20f),
            spotColor = accent.copy(alpha = 0.14f)
        )
        .clip(shape)
        .background(
            Brush.verticalGradient(
                listOf(Color(0xFF16243F), Color(0xFF0A1325))
            )
        )
        .then(
            if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier
        )
        .border(
            width = 1.dp,
            brush = Brush.linearGradient(
                listOf(
                    accent.copy(alpha = 0.55f),
                    Color.White.copy(alpha = 0.10f),
                    accentEnd.copy(alpha = 0.38f)
                )
            ),
            shape = shape
        )
    Column(modifier = base.padding(padding), content = content)
}

/** Inner glass inset (timer readout, confirm previews, read-only panels). */
@Composable
fun GlowPanel(
    modifier: Modifier = Modifier,
    accent: Color = FocusColors.Cyan,
    padding: Dp = 14.dp,
    content: @Composable androidx.compose.foundation.layout.BoxScope.() -> Unit
) {
    val shape = RoundedCornerShape(18.dp)
    Box(
        modifier = modifier
            .clip(shape)
            .background(
                Brush.verticalGradient(
                    listOf(accent.copy(alpha = 0.14f), Color(0xFF091224))
                )
            )
            .border(1.dp, accent.copy(alpha = 0.34f), shape)
            .padding(padding),
        content = content
    )
}

/** Big mono timer readout with a small caption, used inside timer cards. */
@Composable
fun TimerReadout(
    label: String,
    durationMs: Long,
    modifier: Modifier = Modifier,
    accent: Color = FocusColors.Cyan
) {
    GlowPanel(modifier = modifier.fillMaxWidth(), accent = accent, padding = 14.dp) {
        Column(Modifier.fillMaxWidth()) {
            Text(
                label,
                style = MaterialTheme.typography.labelMedium,
                color = FocusColors.TextSecondary,
                letterSpacing = 1.4.sp
            )
            Spacer(Modifier.height(4.dp))
            Text(
                LockdownService.formatDuration(durationMs),
                fontFamily = FontFamily.Monospace,
                fontWeight = FontWeight.Bold,
                fontSize = 34.sp,
                color = accent,
                maxLines = 1
            )
        }
    }
}

// ============================================================== buttons

enum class PremiumButtonStyle { Primary, Violet, Danger, Muted }

/**
 * Full-width premium action button: glossy gradient fill, luminous rim,
 * coloured glow, press-scale animation and a disabled state that stays legible.
 */
@Composable
fun PremiumButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    style: PremiumButtonStyle = PremiumButtonStyle.Primary,
    height: Dp = 54.dp,
    leading: (@Composable () -> Unit)? = null
) {
    val gradient: List<Color>
    val glow: Color
    val borderTop: Color
    when (style) {
        PremiumButtonStyle.Primary -> {
            gradient = FocusColors.PrimaryGradient
            glow = FocusColors.Cyan
            borderTop = Color.White.copy(alpha = 0.55f)
        }
        PremiumButtonStyle.Violet -> {
            gradient = FocusColors.VioletGradient
            glow = FocusColors.Violet
            borderTop = Color.White.copy(alpha = 0.45f)
        }
        PremiumButtonStyle.Danger -> {
            gradient = FocusColors.DangerGradient
            glow = FocusColors.Red
            borderTop = Color.White.copy(alpha = 0.40f)
        }
        PremiumButtonStyle.Muted -> {
            gradient = listOf(Color(0xFF1C2B48), Color(0xFF111B31))
            glow = FocusColors.Indigo
            borderTop = Color.White.copy(alpha = 0.22f)
        }
    }
    val fill = if (enabled) gradient else listOf(Color(0xFF172035), Color(0xFF0F1729))
    val textColor = when {
        !enabled -> FocusColors.TextMuted
        style == PremiumButtonStyle.Muted -> FocusColors.TextPrimary
        else -> Color.White
    }
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (pressed && enabled) 0.97f else 1f,
        animationSpec = tween(90), label = "premiumBtnScale"
    )
    val shape = RoundedCornerShape(18.dp)
    Box(
        modifier = modifier
            .height(height)
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .shadow(
                elevation = if (enabled) 12.dp else 0.dp,
                shape = shape,
                clip = false,
                ambientColor = glow.copy(alpha = 0.45f),
                spotColor = glow.copy(alpha = 0.40f)
            )
            .clip(shape)
            .background(Brush.verticalGradient(fill))
            .border(
                1.dp,
                Brush.verticalGradient(
                    listOf(
                        borderTop,
                        if (enabled) glow.copy(alpha = 0.35f) else Color.White.copy(alpha = 0.08f)
                    )
                ),
                shape
            )
            .clickable(
                interactionSource = interaction,
                indication = LocalIndication.current,
                enabled = enabled,
                onClick = onClick
            ),
        contentAlignment = Alignment.Center
    ) {
        // Glossy top half
        Box(
            Modifier
                .align(Alignment.TopCenter)
                .fillMaxWidth()
                .height(height * 0.5f)
                .background(
                    Brush.verticalGradient(
                        listOf(
                            Color.White.copy(alpha = if (enabled) 0.20f else 0.05f),
                            Color.Transparent
                        )
                    )
                )
        )
        Row(
            modifier = Modifier.padding(horizontal = 18.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center
        ) {
            if (leading != null) {
                leading()
                Spacer(Modifier.width(8.dp))
            }
            Text(
                text,
                color = textColor,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
                letterSpacing = 0.3.sp,
                textAlign = TextAlign.Center,
                maxLines = 2
            )
        }
    }
}

/**
 * Compact pill action for inline controls (Choose apps, Remove, Grant, OPEN).
 * `filled = true` is the primary gradient; otherwise it is a tinted glass pill.
 */
@Composable
fun PremiumPillButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    accent: Color = FocusColors.Cyan,
    filled: Boolean = false,
    enabled: Boolean = true,
    danger: Boolean = false,
    filledStyle: PremiumButtonStyle = PremiumButtonStyle.Primary
) {
    val tone = if (danger) FocusColors.Rose else accent
    val shape = RoundedCornerShape(50)
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (pressed && enabled) 0.95f else 1f,
        animationSpec = tween(80), label = "pillScale"
    )
    val bgBrush = when {
        !enabled -> Brush.horizontalGradient(listOf(Color(0xFF172035), Color(0xFF101829)))
        filled && danger -> Brush.horizontalGradient(FocusColors.DangerGradient)
        filled && filledStyle == PremiumButtonStyle.Violet -> Brush.horizontalGradient(FocusColors.VioletGradient)
        filled -> Brush.horizontalGradient(FocusColors.PrimaryGradient)
        else -> Brush.horizontalGradient(
            listOf(tone.copy(alpha = 0.16f), tone.copy(alpha = 0.08f))
        )
    }
    val borderColor = when {
        !enabled -> Color.White.copy(alpha = 0.08f)
        filled -> Color.White.copy(alpha = 0.30f)
        else -> tone.copy(alpha = 0.55f)
    }
    val textColor = when {
        !enabled -> FocusColors.TextMuted
        filled -> Color.White
        else -> tone
    }
    Box(
        modifier = modifier
            .heightIn(min = 36.dp)
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .clip(shape)
            .background(bgBrush)
            .border(1.dp, borderColor, shape)
            .clickable(
                interactionSource = interaction,
                indication = LocalIndication.current,
                enabled = enabled,
                onClick = onClick
            )
            .padding(horizontal = 14.dp, vertical = 8.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text,
            color = textColor,
            style = MaterialTheme.typography.labelLarge,
            fontWeight = FontWeight.Bold,
            textAlign = TextAlign.Center,
            maxLines = 2
        )
    }
}

/** Round glass icon button (back, gear): luminous accent ring + soft glow. */
@Composable
fun PremiumIconButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    size: Dp = 46.dp,
    accent: Color = FocusColors.Cyan,
    content: @Composable () -> Unit
) {
    val shape = CircleShape
    Box(
        modifier = modifier
            .size(size)
            .shadow(
                elevation = 10.dp, shape = shape, clip = false,
                ambientColor = accent.copy(alpha = 0.45f),
                spotColor = accent.copy(alpha = 0.45f)
            )
            .clip(shape)
            .background(
                Brush.verticalGradient(
                    listOf(Color(0xFF1B2C4E), Color(0xFF0C162B))
                )
            )
            .border(
                1.2.dp,
                Brush.verticalGradient(
                    listOf(
                        accent.copy(alpha = 0.85f),
                        accent.copy(alpha = 0.25f),
                        Color.White.copy(alpha = 0.25f)
                    )
                ),
                shape
            )
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        content()
    }
}

// ============================================================== dialogs / inputs

/** Futuristic dialog panel that replaces the stock Material AlertDialog. */
@Composable
fun FocusDialog(
    onDismissRequest: () -> Unit,
    title: String,
    accent: Color = FocusColors.Cyan,
    accentEnd: Color = FocusColors.Indigo,
    icon: (@Composable () -> Unit)? = null,
    confirmText: String? = null,
    onConfirm: (() -> Unit)? = null,
    confirmEnabled: Boolean = true,
    confirmDanger: Boolean = false,
    dismissText: String? = null,
    onDismiss: (() -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit
) {
    Dialog(
        onDismissRequest = onDismissRequest,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .navigationBarsPadding()
                .imePadding()
                .padding(18.dp),
            contentAlignment = Alignment.Center
        ) {
            val shape = RoundedCornerShape(28.dp)
            Column(
                modifier = Modifier
                    .widthIn(max = 460.dp)
                    .fillMaxWidth()
                    .shadow(
                        elevation = 26.dp, shape = shape, clip = false,
                        ambientColor = accent.copy(alpha = 0.35f),
                        spotColor = accent.copy(alpha = 0.30f)
                    )
                    .clip(shape)
                    .background(
                        Brush.verticalGradient(
                            listOf(Color(0xFF182744), Color(0xFF0A1222))
                        )
                    )
                    .border(
                        1.dp,
                        Brush.linearGradient(
                            listOf(
                                accent.copy(alpha = 0.75f),
                                Color.White.copy(alpha = 0.12f),
                                accentEnd.copy(alpha = 0.45f)
                            )
                        ),
                        shape
                    )
                    .verticalScroll(rememberScrollState())
                    .padding(22.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    if (icon != null) {
                        Box(
                            Modifier
                                .size(42.dp)
                                .clip(RoundedCornerShape(14.dp))
                                .background(
                                    Brush.verticalGradient(
                                        listOf(
                                            accent.copy(alpha = 0.28f),
                                            accentEnd.copy(alpha = 0.18f)
                                        )
                                    )
                                )
                                .border(1.dp, accent.copy(alpha = 0.50f), RoundedCornerShape(14.dp)),
                            contentAlignment = Alignment.Center
                        ) { icon() }
                    }
                    Text(
                        title,
                        style = MaterialTheme.typography.titleLarge,
                        color = FocusColors.TextPrimary
                    )
                }
                Column(
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                    content = content
                )
                if (confirmText != null || dismissText != null) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 4.dp),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        if (dismissText != null) {
                            PremiumButton(
                                text = dismissText,
                                onClick = { onDismiss?.invoke() ?: onDismissRequest() },
                                modifier = Modifier.weight(1f),
                                style = PremiumButtonStyle.Muted,
                                height = 48.dp
                            )
                        }
                        if (confirmText != null) {
                            PremiumButton(
                                text = confirmText,
                                onClick = { onConfirm?.invoke() },
                                modifier = Modifier.weight(1f),
                                enabled = confirmEnabled,
                                style = if (confirmDanger) PremiumButtonStyle.Danger else PremiumButtonStyle.Primary,
                                height = 48.dp
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun FocusTextField(
    value: String,
    onValueChange: (String) -> Unit,
    label: String,
    modifier: Modifier = Modifier,
    keyboardType: KeyboardType = KeyboardType.Text,
    textAlign: TextAlign = TextAlign.Start
) {
    OutlinedTextField(
        value = value,
        onValueChange = onValueChange,
        label = { Text(label) },
        singleLine = true,
        modifier = modifier,
        shape = RoundedCornerShape(16.dp),
        textStyle = MaterialTheme.typography.bodyLarge.copy(
            color = FocusColors.TextPrimary,
            textAlign = textAlign
        ),
        keyboardOptions = KeyboardOptions(keyboardType = keyboardType),
        colors = OutlinedTextFieldDefaults.colors(
            focusedBorderColor = FocusColors.Cyan,
            unfocusedBorderColor = FocusColors.Outline,
            focusedLabelColor = FocusColors.Cyan,
            unfocusedLabelColor = FocusColors.TextSecondary,
            cursorColor = FocusColors.Cyan,
            focusedContainerColor = Color(0xFF0C162B),
            unfocusedContainerColor = Color(0xFF0A1325),
            focusedTextColor = FocusColors.TextPrimary,
            unfocusedTextColor = FocusColors.TextPrimary
        )
    )
}

// ============================================================== timer HUD

/**
 * Circular HUD timer: tick ring, glass core, glowing progress arc and
 * auto-scaled monospace digits. Scales smoothly down to compact screens.
 */
@Composable
fun TimerHud(
    label: String,
    durationText: String,
    progress: Float,
    active: Boolean,
    modifier: Modifier = Modifier,
    accent: Color = FocusColors.Cyan,
    accentEnd: Color = FocusColors.Indigo
) {
    val safeProgress = progress.coerceIn(0f, 1f)
    BoxWithConstraints(modifier = modifier, contentAlignment = Alignment.Center) {
        val ring = minOf(maxWidth, maxHeight)
        val scale = (ring.value / 236f).coerceIn(0.55f, 1.4f)
        val digitSp = when {
            durationText.length <= 5 -> 48f
            durationText.length <= 6 -> 42f
            durationText.length <= 7 -> 37f
            else -> 30f
        } * scale
        Canvas(Modifier.size(ring)) {
            val w = size.width
            val cx = w / 2f
            val cy = w / 2f
            val radius = w / 2f - w * 0.11f
            // Tick ring
            for (i in 0 until 60) {
                val a = (i * 6f - 90f) * PI / 180.0
                val major = i % 5 == 0
                val r1 = radius + w * 0.028f
                val r2 = r1 + if (major) w * 0.032f else w * 0.016f
                val lit = active && ((i + 1) / 60f) <= safeProgress + 0.001f
                val color = when {
                    lit -> accent.copy(alpha = 0.85f)
                    active -> Color.White.copy(alpha = if (major) 0.16f else 0.08f)
                    else -> Color.White.copy(alpha = if (major) 0.38f else 0.13f)
                }
                drawLine(
                    color = color,
                    start = Offset(cx + cos(a).toFloat() * r1, cy + sin(a).toFloat() * r1),
                    end = Offset(cx + cos(a).toFloat() * r2, cy + sin(a).toFloat() * r2),
                    strokeWidth = w * 0.008f,
                    cap = StrokeCap.Round
                )
            }
            // Track
            drawCircle(
                color = Color.White.copy(alpha = 0.08f),
                radius = radius,
                center = Offset(cx, cy),
                style = Stroke(width = w * 0.040f)
            )
            // Glass core
            drawCircle(
                brush = Brush.radialGradient(
                    listOf(Color.White.copy(alpha = 0.07f), Color.Transparent),
                    center = Offset(cx, cy * 0.78f),
                    radius = radius * 0.9f
                ),
                radius = radius * 0.88f,
                center = Offset(cx, cy)
            )
            drawCircle(
                color = Color.White.copy(alpha = 0.07f),
                radius = radius * 0.88f,
                center = Offset(cx, cy),
                style = Stroke(width = w * 0.006f)
            )
            // Progress arc
            val sweep = 360f * safeProgress
            if (sweep > 0.5f) {
                val sweepBrush = Brush.sweepGradient(
                    listOf(accent, accentEnd, accent, accent, accentEnd, accent),
                    center = Offset(cx, cy)
                )
                val topLeft = Offset(cx - radius, cy - radius)
                val arcSize = Size(radius * 2f, radius * 2f)
                drawArc(
                    brush = sweepBrush,
                    startAngle = -90f,
                    sweepAngle = sweep,
                    useCenter = false,
                    topLeft = topLeft,
                    size = arcSize,
                    style = Stroke(width = w * 0.062f, cap = StrokeCap.Round),
                    alpha = 0.22f
                )
                drawArc(
                    brush = sweepBrush,
                    startAngle = -90f,
                    sweepAngle = sweep,
                    useCenter = false,
                    topLeft = topLeft,
                    size = arcSize,
                    style = Stroke(width = w * 0.032f, cap = StrokeCap.Round)
                )
                val endAngle = (-90f + sweep) * PI / 180.0
                val ex = cx + cos(endAngle).toFloat() * radius
                val ey = cy + sin(endAngle).toFloat() * radius
                drawCircle(accent.copy(alpha = 0.35f), radius = w * 0.036f, center = Offset(ex, ey))
                drawCircle(Color.White, radius = w * 0.020f, center = Offset(ex, ey))
            }
        }
        Column(
            modifier = Modifier
                .size(ring)
                .padding(ring * 0.15f),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            Text(
                label,
                style = MaterialTheme.typography.labelSmall,
                fontSize = maxOf(8.2f, 9.5f * scale).sp,
                letterSpacing = (1.2f * scale).sp,
                color = if (active) accent else FocusColors.TextSecondary,
                fontWeight = FontWeight.Bold,
                textAlign = TextAlign.Center,
                maxLines = 2,
                lineHeight = (12f * scale).sp
            )
            Spacer(Modifier.height((3f * scale).dp))
            Text(
                durationText,
                fontFamily = FontFamily.Monospace,
                fontWeight = FontWeight.Bold,
                fontSize = digitSp.sp,
                color = Color.White,
                maxLines = 1,
                softWrap = false,
                textAlign = TextAlign.Center
            )
        }
    }
}

/** Live countdown for the running session (updates every 500 ms). */
@Composable
fun ActiveCountdownHud(mode: Mode?, modifier: Modifier = Modifier) {
    val initialSession = Store.session.value
    var remaining by remember {
        mutableLongStateOf(
            initialSession?.let { Store.remainingMs(it) } ?: 0L
        )
    }
    var total by remember {
        mutableLongStateOf(
            initialSession?.durationMs?.coerceAtLeast(1L) ?: 1L
        )
    }
    LaunchedEffect(Unit) {
        while (true) {
            val session = Store.session.value
            if (session == null) {
                remaining = 0L
                break
            }
            total = session.durationMs.coerceAtLeast(1L)
            remaining = Store.remainingMs(session)
            if (remaining <= 0L) break
            delay(500)
        }
    }
    val progress = remaining.toFloat() / total.toFloat()
    TimerHud(
        modifier = modifier,
        label = if (mode == Mode.FULL) stringResource(R.string.active_full)
        else stringResource(R.string.active_block),
        durationText = LockdownService.formatDuration(remaining),
        progress = progress,
        active = true,
        accent = FocusColors.Amber,
        accentEnd = FocusColors.Orange
    )
}

// ============================================================== glyphs

/** White padlock: shackle arc + body + keyhole punched in holeColor. */
@Composable
fun LockGlyph(modifier: Modifier, tint: Color, holeColor: Color) {
    Canvas(modifier) {
        val w = size.width
        val h = size.height
        val stroke = Stroke(width = w * 0.11f, cap = StrokeCap.Round)
        drawArc(
            color = tint,
            startAngle = 180f,
            sweepAngle = 180f,
            useCenter = false,
            topLeft = Offset(w * 0.24f, h * 0.10f),
            size = Size(w * 0.52f, w * 0.52f),
            style = stroke
        )
        drawRoundRect(
            color = tint,
            topLeft = Offset(w * 0.16f, h * 0.40f),
            size = Size(w * 0.68f, h * 0.50f),
            cornerRadius = CornerRadius(w * 0.12f, w * 0.12f)
        )
        drawCircle(
            color = holeColor,
            radius = w * 0.075f,
            center = Offset(w * 0.5f, h * 0.58f)
        )
        drawRect(
            color = holeColor,
            topLeft = Offset(w * 0.475f, h * 0.58f),
            size = Size(w * 0.05f, h * 0.14f)
        )
    }
}

/** Four app squares with a slash = "apps blocked". */
@Composable
fun AppsBlockGlyph(modifier: Modifier, tint: Color) {
    Canvas(modifier) {
        val w = size.width
        val cell = w * 0.34f
        val gap = w * 0.10f
        val r = CornerRadius(w * 0.08f, w * 0.08f)
        val positions = listOf(
            Offset(gap, gap),
            Offset(w - gap - cell, gap),
            Offset(gap, w - gap - cell),
            Offset(w - gap - cell, w - gap - cell)
        )
        positions.forEach { p ->
            drawRoundRect(
                color = tint,
                topLeft = p,
                size = Size(cell, cell),
                cornerRadius = r
            )
        }
        drawLine(
            color = tint,
            start = Offset(w * 0.16f, w * 0.16f),
            end = Offset(w * 0.84f, w * 0.84f),
            strokeWidth = w * 0.10f,
            cap = StrokeCap.Round
        )
    }
}

@Composable
fun GearGlyph(modifier: Modifier, tint: Color = Color.White) {
    Canvas(modifier) {
        val w = size.width
        val cx = w / 2f
        val cy = w / 2f
        val teeth = 8
        val inner = w * 0.17f
        for (i in 0 until teeth) {
            val angle = (i * 360f / teeth - 90f) * PI / 180.0
            val ox = cx + cos(angle).toFloat() * w * 0.34f
            val oy = cy + sin(angle).toFloat() * w * 0.34f
            drawCircle(tint, radius = w * 0.105f, center = Offset(ox, oy))
        }
        drawCircle(tint, radius = w * 0.29f, center = Offset(cx, cy))
        drawCircle(Color(0xFF0E1930), radius = inner, center = Offset(cx, cy))
    }
}

@Composable
fun BackGlyph(modifier: Modifier, tint: Color = Color.White) {
    Canvas(modifier) {
        val w = size.width
        val h = size.height
        val stroke = w * 0.11f
        drawLine(tint, Offset(w * 0.72f, h * 0.5f), Offset(w * 0.26f, h * 0.5f), stroke, StrokeCap.Round)
        drawLine(tint, Offset(w * 0.26f, h * 0.5f), Offset(w * 0.50f, h * 0.24f), stroke, StrokeCap.Round)
        drawLine(tint, Offset(w * 0.26f, h * 0.5f), Offset(w * 0.50f, h * 0.76f), stroke, StrokeCap.Round)
    }
}

@Composable
fun ChevronGlyph(modifier: Modifier, tint: Color) {
    Canvas(modifier) {
        val w = size.width
        val h = size.height
        val stroke = w * 0.16f
        drawLine(tint, Offset(w * 0.34f, h * 0.22f), Offset(w * 0.66f, h * 0.5f), stroke, StrokeCap.Round)
        drawLine(tint, Offset(w * 0.66f, h * 0.5f), Offset(w * 0.34f, h * 0.78f), stroke, StrokeCap.Round)
    }
}

@Composable
fun CheckGlyph(modifier: Modifier, tint: Color = Color.White) {
    Canvas(modifier) {
        val w = size.width
        val h = size.height
        val stroke = w * 0.16f
        drawLine(tint, Offset(w * 0.20f, h * 0.52f), Offset(w * 0.42f, h * 0.74f), stroke, StrokeCap.Round)
        drawLine(tint, Offset(w * 0.42f, h * 0.74f), Offset(w * 0.80f, h * 0.28f), stroke, StrokeCap.Round)
    }
}

@Composable
fun ClockGlyph(modifier: Modifier, tint: Color = Color.White) {
    Canvas(modifier) {
        val w = size.width
        val c = w / 2f
        val stroke = w * 0.11f
        drawCircle(tint, radius = w * 0.40f, center = Offset(c, c), style = Stroke(width = stroke))
        drawLine(tint, Offset(c, c), Offset(c, c - w * 0.22f), stroke, StrokeCap.Round)
        drawLine(tint, Offset(c, c), Offset(c + w * 0.17f, c + w * 0.10f), stroke, StrokeCap.Round)
    }
}

/** Circular pass/fail badge replacing the old ✅ / ❌ text emojis. */
@Composable
fun StatusBadge(ok: Boolean, modifier: Modifier = Modifier, size: Dp = 26.dp) {
    val tone = if (ok) FocusColors.Emerald else FocusColors.Rose
    Canvas(modifier.size(size)) {
        val w = this.size.width
        val h = this.size.height
        drawCircle(tone.copy(alpha = 0.16f), radius = w / 2f, center = Offset(w / 2f, h / 2f))
        drawCircle(
            tone.copy(alpha = 0.65f), radius = w / 2f - Dp(1f).toPx(),
            center = Offset(w / 2f, h / 2f), style = Stroke(width = w * 0.07f)
        )
        val sw = w * 0.12f
        if (ok) {
            drawLine(tone, Offset(w * 0.28f, h * 0.52f), Offset(w * 0.44f, h * 0.68f), sw, StrokeCap.Round)
            drawLine(tone, Offset(w * 0.44f, h * 0.68f), Offset(w * 0.73f, h * 0.34f), sw, StrokeCap.Round)
        } else {
            drawLine(tone, Offset(w * 0.32f, h * 0.32f), Offset(w * 0.68f, h * 0.68f), sw, StrokeCap.Round)
            drawLine(tone, Offset(w * 0.68f, h * 0.32f), Offset(w * 0.32f, h * 0.68f), sw, StrokeCap.Round)
        }
    }
}

/** Slow breathing glow factor (0..1) for active status indicators. */
@Composable
fun rememberPulseFactor(label: String = "pulse"): Float {
    val transition = rememberInfiniteTransition(label = label)
    val pulse by transition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(1500, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = label
    )
    return pulse
}
