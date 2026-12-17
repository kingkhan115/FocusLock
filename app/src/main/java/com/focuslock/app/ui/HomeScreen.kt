package com.focuslock.app.ui

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.focuslock.app.R
import com.focuslock.app.lockdown.Mode
import com.focuslock.app.lockdown.SessionManager
import com.focuslock.app.lockdown.Store
import com.focuslock.app.service.LockdownService
import com.focuslock.app.ui.theme.FocusColors
import kotlinx.coroutines.delay
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

// Mode orb palettes (light, mid, dark) on the Deep Orbit theme.
private val PHONE_LIGHT = Color(0xFFA5F3FC)
private val PHONE_MID = Color(0xFF0EA5E9)
private val PHONE_DARK = Color(0xFF1D4ED8)
private val APP_LIGHT = Color(0xFFF0ABFC)
private val APP_MID = Color(0xFFA855F7)
private val APP_DARK = Color(0xFF6B21A8)
private val LOCKED_LIGHT = Color(0xFFFDE68A)
private val LOCKED_MID = Color(0xFFF59E0B)
private val LOCKED_DARK = Color(0xFFB45309)
private val DEAD_LIGHT = Color(0xFF64748B)
private val DEAD_MID = Color(0xFF3B4A63)
private val DEAD_DARK = Color(0xFF1E293B)

/**
 * Front page: brand lockup, circular HUD timer, timer presets, two premium
 * orb buttons (Phone Lock / App Lock) and a gear for Settings.
 */
@Composable
fun HomeScreen(onOpenSettings: () -> Unit) {
    var appBlockOpen by remember { mutableStateOf(false) }
    if (appBlockOpen) {
        AppBlockScreen(onBack = { appBlockOpen = false })
    } else {
        HomeContent(
            onOpenSettings = onOpenSettings,
            onOpenAppBlock = { appBlockOpen = true }
        )
    }
}

@Composable
private fun HomeContent(onOpenSettings: () -> Unit, onOpenAppBlock: () -> Unit) {
    val context = LocalContext.current
    val session by Store.session.collectAsState()
    val whitelist by Store.whitelist.collectAsState()

    // Permission/heartbeat states re-read on a slow poll so captions stay
    // truthful after coming back from system Settings.
    var tick by remember { mutableIntStateOf(0) }
    LaunchedEffect(Unit) {
        while (true) {
            tick++
            delay(2000)
        }
    }
    @Suppress("UNUSED_EXPRESSION") tick

    var timerMs by remember { mutableLongStateOf(30L * 60_000L) }
    var confirmFull by remember { mutableStateOf(false) }
    var customTimerOpen by remember { mutableStateOf(false) }
    var message by remember { mutableStateOf<String?>(null) }

    val shieldOk = SessionManager.isShieldEnabled(context)
    val shieldAlive = SessionManager.isShieldAlive(context)
    val phoneStateOk = androidx.core.content.ContextCompat.checkSelfPermission(
        context, android.Manifest.permission.READ_PHONE_STATE
    ) == android.content.pm.PackageManager.PERMISSION_GRANTED
    val numbersOk = whitelist.size >= SessionManager.requiredWhitelistSize
    val idle = session == null

    val fullReady = idle && shieldOk && shieldAlive && numbersOk && phoneStateOk
    // Right button only opens the panel — app selection happens inside it —
    // so it needs just the shield, not a pre-selected app list.
    val appReady = idle && shieldOk && shieldAlive

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(FocusColors.Deep)
    ) {
        NebulaBackground(Modifier.fillMaxSize())

        BoxWithConstraints(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
                .padding(horizontal = 18.dp, vertical = 10.dp)
        ) {
            val compact = maxHeight < 640.dp
            val baseRing = when {
                compact -> 164.dp
                maxHeight < 760.dp -> 196.dp
                else -> 226.dp
            }
            val ringSize = minOf(baseRing, maxWidth * 0.68f)
            val baseOrb = when {
                compact -> 108.dp
                maxHeight < 760.dp -> 120.dp
                else -> 132.dp
            }
            val orbSize = minOf(baseOrb, (maxWidth - 16.dp) / 2f)

            Column(modifier = Modifier.fillMaxSize()) {
                // ------------------------------------------------------ top bar
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    BrandMark(Modifier.size(38.dp))
                    Spacer(Modifier.width(10.dp))
                    Column {
                        Text(
                            "FOCUS",
                            style = MaterialTheme.typography.titleMedium,
                            color = FocusColors.TextPrimary,
                            fontWeight = FontWeight.Bold,
                            letterSpacing = 4.5.sp
                        )
                        Box(
                            Modifier
                                .padding(top = 3.dp)
                                .width(30.dp)
                                .height(2.5.dp)
                                .clip(RoundedCornerShape(50))
                                .background(
                                    Brush.horizontalGradient(
                                        listOf(FocusColors.Cyan, FocusColors.Violet)
                                    )
                                )
                        )
                    }
                    Spacer(Modifier.weight(1f))
                    PremiumIconButton(
                        onClick = onOpenSettings,
                        size = 44.dp,
                        accent = FocusColors.Cyan
                    ) {
                        GearGlyph(Modifier.size(19.dp), Color.White)
                    }
                }

                // ------------------------------------------- timer / status
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth(),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center
                ) {
                    if (idle) {
                        TimerHud(
                            modifier = Modifier.size(ringSize),
                            label = stringResource(R.string.home_focus_timer),
                            durationText = LockdownService.formatDuration(timerMs),
                            progress = 1f,
                            active = false,
                            accent = FocusColors.Cyan,
                            accentEnd = FocusColors.Indigo
                        )
                        Spacer(Modifier.height(if (compact) 8.dp else 14.dp))
                        TimerPresetsRow(
                            selectedMs = timerMs,
                            onSelect = { timerMs = it },
                            onCustom = { customTimerOpen = true }
                        )
                        Spacer(Modifier.height(if (compact) 8.dp else 12.dp))
                        StatusLine(
                            shieldOk = shieldOk,
                            shieldAlive = shieldAlive,
                            phoneStateOk = phoneStateOk,
                            numbersOk = numbersOk
                        )
                    } else {
                        ActiveCountdownHud(
                            modifier = Modifier.size(ringSize),
                            mode = session?.mode
                        )
                        Spacer(Modifier.height(if (compact) 8.dp else 14.dp))
                        Text(
                            stringResource(R.string.active_no_stop),
                            style = MaterialTheme.typography.bodyMedium,
                            color = FocusColors.TextSecondary,
                            textAlign = TextAlign.Center
                        )
                    }
                }

                // -------------------------------------------- the two orb buttons
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(16.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    RoundModeButton(
                        modifier = Modifier.weight(1f),
                        size = orbSize,
                        light = PHONE_LIGHT, mid = PHONE_MID, dark = PHONE_DARK,
                        label = stringResource(R.string.btn_phone_lock),
                        glyph = Glyph.PHONE,
                        ready = fullReady,
                        active = session?.mode == Mode.FULL,
                        onClick = { confirmFull = true }
                    )
                    RoundModeButton(
                        modifier = Modifier.weight(1f),
                        size = orbSize,
                        light = APP_LIGHT, mid = APP_MID, dark = APP_DARK,
                        label = stringResource(R.string.btn_app_lock),
                        glyph = Glyph.APPS,
                        ready = appReady,
                        active = session?.mode == Mode.APPBLOCK,
                        onClick = onOpenAppBlock
                    )
                }

                Spacer(Modifier.height(10.dp))
                Text(
                    when {
                        !idle -> stringResource(R.string.home_hint_locked)
                        !shieldOk -> stringResource(R.string.home_hint_shield_off)
                        !shieldAlive -> stringResource(R.string.home_hint_shield_not_running)
                        else -> stringResource(R.string.home_hint_ready)
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = if (idle && (!shieldOk || !shieldAlive))
                        FocusColors.Rose
                    else FocusColors.TextMuted,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(Modifier.height(4.dp))
            }
        }
    }

    // ------------------------------------------------------------- dialogs
    message?.let { msg ->
        FocusDialog(
            onDismissRequest = { message = null },
            title = "Focus",
            accent = FocusColors.Cyan,
            accentEnd = FocusColors.Indigo,
            confirmText = stringResource(android.R.string.ok),
            onConfirm = { message = null }
        ) {
            Text(
                msg,
                style = MaterialTheme.typography.bodyMedium,
                color = FocusColors.TextSecondary
            )
        }
    }

    if (confirmFull) {
        FocusDialog(
            onDismissRequest = { confirmFull = false },
            title = stringResource(R.string.home_confirm_title),
            accent = FocusColors.Amber,
            accentEnd = FocusColors.Orange,
            icon = {
                LockGlyph(
                    Modifier.size(22.dp),
                    tint = FocusColors.Amber,
                    holeColor = Color(0xFF1A1205)
                )
            },
            confirmText = stringResource(R.string.dialog_start),
            onConfirm = {
                confirmFull = false
                SessionManager.start(context, Mode.FULL, timerMs, emptySet())
                    ?.let { message = it }
            },
            dismissText = stringResource(android.R.string.cancel),
            onDismiss = { confirmFull = false }
        ) {
            Text(
                stringResource(
                    R.string.home_confirm_body,
                    LockdownService.formatDuration(timerMs),
                    whitelist.size
                ),
                style = MaterialTheme.typography.bodyMedium,
                color = FocusColors.TextSecondary
            )
        }
    }

    if (customTimerOpen) {
        CustomTimerDialog(
            onDone = { ms ->
                timerMs = ms
                customTimerOpen = false
            },
            onDismiss = { customTimerOpen = false }
        )
    }
}

@Composable
private fun StatusLine(
    shieldOk: Boolean,
    shieldAlive: Boolean,
    phoneStateOk: Boolean,
    numbersOk: Boolean
) {
    val text = when {
        !shieldOk -> stringResource(R.string.home_status_shield_off)
        !shieldAlive -> stringResource(R.string.home_status_shield_not_running)
        !numbersOk && !phoneStateOk -> stringResource(
            R.string.home_status_numbers_and_call,
            SessionManager.requiredWhitelistSize
        )
        !numbersOk -> stringResource(
            R.string.home_status_numbers_only,
            SessionManager.requiredWhitelistSize
        )
        !phoneStateOk -> stringResource(R.string.home_status_call_only)
        else -> stringResource(R.string.home_status_ready)
    }
    val error = !shieldOk || !shieldAlive
    val allReady = shieldOk && shieldAlive && phoneStateOk && numbersOk
    val tone = when {
        error -> FocusColors.Rose
        allReady -> FocusColors.Emerald
        else -> FocusColors.Amber
    }
    val chipShape = RoundedCornerShape(16.dp)
    Row(
        modifier = Modifier
            .clip(chipShape)
            .background(Color.White.copy(alpha = 0.04f))
            .border(1.dp, tone.copy(alpha = 0.28f), chipShape)
            .padding(horizontal = 12.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Box(
            Modifier
                .size(7.dp)
                .clip(CircleShape)
                .background(tone)
        )
        Text(
            text,
            style = MaterialTheme.typography.bodySmall,
            color = if (error) FocusColors.Rose else FocusColors.TextSecondary,
            textAlign = TextAlign.Start,
            lineHeight = 16.sp
        )
    }
}

// ------------------------------------------------------------- mode orb buttons

private enum class Glyph { PHONE, APPS }

/**
 * Premium spherical mode button: glowing outer tick ring, radial-lit glass
 * sphere, neon rim highlight, animated press squash and a glass label pill.
 * Greyed until ready, amber while its session runs.
 */
@Composable
private fun RoundModeButton(
    modifier: Modifier,
    size: Dp,
    light: Color,
    mid: Color,
    dark: Color,
    label: String,
    glyph: Glyph,
    ready: Boolean,
    active: Boolean,
    onClick: () -> Unit
) {
    val enabled = ready || active
    val (l, m, d) = when {
        active -> Triple(LOCKED_LIGHT, LOCKED_MID, LOCKED_DARK)
        ready -> Triple(light, mid, dark)
        else -> Triple(DEAD_LIGHT, DEAD_MID, DEAD_DARK)
    }
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (pressed && ready) 0.93f else 1f,
        animationSpec = tween(110), label = "orbScale"
    )
    val transition = rememberInfiniteTransition(label = "orbPulse")
    val pulse by transition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(1600, easing = LinearEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "orbPulseValue"
    )
    val glowBoost = if (active) 0.15f + 0.25f * pulse else 0f

    Column(modifier = modifier, horizontalAlignment = Alignment.CenterHorizontally) {
        Box(
            modifier = Modifier
                .size(size)
                .graphicsLayer {
                    scaleX = scale
                    scaleY = scale
                }
                .shadow(
                    elevation = if (pressed && ready) 6.dp else 18.dp,
                    shape = CircleShape,
                    clip = false,
                    ambientColor = m.copy(alpha = 0.55f + glowBoost),
                    spotColor = m.copy(alpha = 0.55f + glowBoost)
                )
                .clip(CircleShape)
                .clickable(
                    interactionSource = interaction,
                    indication = null,
                    enabled = ready,
                    onClick = onClick
                ),
            contentAlignment = Alignment.Center
        ) {
            Canvas(Modifier.fillMaxSize()) {
                val w = this.size.width
                val cx = w / 2f
                val cy = w / 2f
                // Outer HUD tick ring
                for (i in 0 until 48) {
                    val a = (i * 7.5f - 90f) * PI / 180.0
                    val major = i % 4 == 0
                    val r1 = w * 0.452f
                    val r2 = r1 + if (major) w * 0.034f else w * 0.017f
                    val alpha = when {
                        !enabled -> 0.10f
                        major -> 0.45f
                        else -> 0.18f
                    }
                    drawLine(
                        color = Color.White.copy(alpha = alpha),
                        start = Offset(cx + cos(a).toFloat() * r1, cy + sin(a).toFloat() * r1),
                        end = Offset(cx + cos(a).toFloat() * r2, cy + sin(a).toFloat() * r2),
                        strokeWidth = w * 0.008f,
                        cap = StrokeCap.Round
                    )
                }
                val sphereR = w * 0.400f
                // Sphere body
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(l, m, d),
                        center = Offset(cx - sphereR * 0.35f, cy - sphereR * 0.40f),
                        radius = sphereR * 2.05f
                    ),
                    radius = sphereR,
                    center = Offset(cx, cy)
                )
                // Neon rim
                drawCircle(
                    brush = Brush.sweepGradient(
                        listOf(
                            Color.White.copy(alpha = 0.70f),
                            l.copy(alpha = 0.35f),
                            Color.White.copy(alpha = 0.14f),
                            Color.White.copy(alpha = 0.70f)
                        ),
                        center = Offset(cx, cy)
                    ),
                    radius = sphereR - w * 0.012f,
                    center = Offset(cx, cy),
                    style = Stroke(width = w * 0.014f)
                )
                // Bottom rim shadow crescent
                drawArc(
                    color = Color.Black.copy(alpha = 0.30f),
                    startAngle = 25f,
                    sweepAngle = 130f,
                    useCenter = false,
                    topLeft = Offset(cx - sphereR * 0.93f, cy - sphereR * 0.93f),
                    size = Size(sphereR * 1.86f, sphereR * 1.86f),
                    style = Stroke(width = w * 0.038f, cap = StrokeCap.Round)
                )
                // Top gloss arc
                drawArc(
                    color = Color.White.copy(alpha = 0.38f),
                    startAngle = 200f,
                    sweepAngle = 110f,
                    useCenter = false,
                    topLeft = Offset(cx - sphereR * 0.82f, cy - sphereR * 0.86f),
                    size = Size(sphereR * 1.64f, sphereR * 1.64f),
                    style = Stroke(width = w * 0.022f, cap = StrokeCap.Round)
                )
            }
            if (active) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(
                        stringResource(R.string.btn_locked),
                        color = Color.White,
                        style = MaterialTheme.typography.labelLarge,
                        letterSpacing = 2.sp,
                        fontWeight = FontWeight.Bold
                    )
                    Spacer(Modifier.height(5.dp))
                    Box(
                        Modifier
                            .width(size * 0.22f)
                            .height(2.dp)
                            .clip(RoundedCornerShape(50))
                            .background(Color.White.copy(alpha = 0.65f))
                    )
                }
            } else if (glyph == Glyph.PHONE) {
                LockGlyph(
                    modifier = Modifier.size(size * 0.36f),
                    tint = if (ready) Color.White else Color(0xFFB6C3E0),
                    holeColor = if (ready) m else Color(0xFF475569)
                )
            } else {
                AppsBlockGlyph(
                    modifier = Modifier.size(size * 0.36f),
                    tint = if (ready) Color.White else Color(0xFFB6C3E0)
                )
            }
            // Glass glossy window
            Box(
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .padding(top = size * 0.10f)
                    .fillMaxWidth(0.42f)
                    .height(size * 0.22f)
                    .clip(RoundedCornerShape(50))
                    .background(
                        Brush.verticalGradient(
                            listOf(
                                Color.White.copy(alpha = if (enabled) 0.32f else 0.12f),
                                Color.Transparent
                            )
                        )
                    )
            )
        }
        Spacer(Modifier.height(10.dp))
        // Glass label pill
        val pillShape = RoundedCornerShape(50)
        Box(
            modifier = Modifier
                .clip(pillShape)
                .background(
                    Brush.horizontalGradient(
                        if (active) listOf(
                            Color(0x99B45309),
                            Color(0x997C2D12)
                        ) else listOf(
                            Color.White.copy(alpha = 0.08f),
                            Color.White.copy(alpha = 0.03f)
                        )
                    )
                )
                .border(
                    1.dp,
                    if (active) FocusColors.Amber.copy(alpha = 0.60f)
                    else Color.White.copy(alpha = 0.12f),
                    pillShape
                )
                .padding(horizontal = 14.dp, vertical = 5.dp)
        ) {
            Text(
                label,
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.Bold,
                letterSpacing = 1.sp,
                color = when {
                    active -> Color(0xFFFFD7A1)
                    ready -> FocusColors.TextPrimary
                    else -> FocusColors.TextMuted
                },
                textAlign = TextAlign.Center,
                lineHeight = 15.sp
            )
        }
    }
}
