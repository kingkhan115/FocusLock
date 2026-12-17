package com.focuslock.app.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.focuslock.app.R
import com.focuslock.app.lockdown.Mode
import com.focuslock.app.lockdown.SessionManager
import com.focuslock.app.lockdown.Store
import com.focuslock.app.service.LockdownService
import com.focuslock.app.ui.theme.FocusColors
import kotlinx.coroutines.delay

/**
 * Full App Block panel opened by the right orb on the front page: selected
 * apps, duration presets + custom timer, shield state and the start action.
 */
@Composable
fun AppBlockScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    val session by Store.session.collectAsState()
    val blocked by Store.blockedApps.collectAsState()

    BackHandler { onBack() }

    // Shield liveness, re-read on a slow poll (truthful after returning
    // from Accessibility settings).
    var tick by remember { mutableIntStateOf(0) }
    LaunchedEffect(Unit) {
        while (true) {
            tick++
            delay(2000)
        }
    }
    @Suppress("UNUSED_EXPRESSION") tick
    val shieldOn = SessionManager.isShieldEnabled(context)
    val shieldAlive = SessionManager.isShieldAlive(context)
    val isOwner = SessionManager.isDeviceOwner(context)

    var timerMs by remember { mutableStateOf(60L * 60_000L) }
    var customTimerOpen by remember { mutableStateOf(false) }
    var pickerOpen by remember { mutableStateOf(false) }
    var confirmStart by remember { mutableStateOf(false) }
    var message by remember { mutableStateOf<String?>(null) }
    var installedApps by remember { mutableStateOf<List<AppOption>>(emptyList()) }

    LaunchedEffect(Unit) {
        if (installedApps.isEmpty()) installedApps = loadLaunchableApps(context)
    }
    val labelByPkg = remember(installedApps) {
        installedApps.associate { it.pkg to it.label }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(FocusColors.Deep)
    ) {
        NebulaBackground(Modifier.fillMaxSize())
        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
                .padding(horizontal = 18.dp, vertical = 10.dp)
        ) {
            // ---------------------------------------------------------- header
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                PremiumIconButton(
                    onClick = onBack,
                    size = 44.dp,
                    accent = FocusColors.Violet
                ) {
                    BackGlyph(Modifier.size(20.dp), Color.White)
                }
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    Text(
                        stringResource(R.string.appblock_title),
                        style = MaterialTheme.typography.titleLarge,
                        color = FocusColors.TextPrimary
                    )
                    Box(
                        Modifier
                            .padding(top = 4.dp)
                            .width(30.dp)
                            .height(2.5.dp)
                            .clip(RoundedCornerShape(50))
                            .background(
                                Brush.horizontalGradient(
                                    listOf(FocusColors.Violet, FocusColors.Cyan)
                                )
                            )
                    )
                }
                Box(
                    Modifier
                        .size(9.dp)
                        .clip(RoundedCornerShape(50))
                        .background(
                            if (session != null) FocusColors.Amber
                            else FocusColors.Cyan
                        )
                )
            }

            Spacer(Modifier.height(14.dp))

            Column(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                if (session != null) {
                    // ------------------------------------------- running state
                    FocusCard(
                        modifier = Modifier.fillMaxWidth(),
                        accent = FocusColors.Amber,
                        accentEnd = FocusColors.Orange,
                        padding = 18.dp
                    ) {
                        Column(
                            Modifier.fillMaxWidth(),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            ActiveCountdownHud(
                                modifier = Modifier.size(190.dp),
                                mode = session?.mode
                            )
                            Spacer(Modifier.height(10.dp))
                            Text(
                                stringResource(R.string.appblock_running_note),
                                style = MaterialTheme.typography.bodySmall,
                                color = FocusColors.TextSecondary,
                                textAlign = TextAlign.Center
                            )
                        }
                    }
                } else {
                    // -------------------------------------------------- picker
                    FocusCard(
                        modifier = Modifier.fillMaxWidth(),
                        accent = FocusColors.Violet,
                        accentEnd = FocusColors.Magenta,
                        padding = 16.dp
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(Modifier.weight(1f)) {
                                Text(
                                    stringResource(R.string.appblock_choose_title),
                                    style = MaterialTheme.typography.titleMedium,
                                    color = FocusColors.TextPrimary
                                )
                                Spacer(Modifier.height(2.dp))
                                Text(
                                    stringResource(R.string.appblock_selected_count, blocked.size),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = FocusColors.TextSecondary
                                )
                            }
                            Spacer(Modifier.width(10.dp))
                            PremiumPillButton(
                                text = stringResource(R.string.appblock_choose_apps),
                                onClick = { pickerOpen = true },
                                accent = FocusColors.Violet,
                                filled = true,
                                filledStyle = PremiumButtonStyle.Violet
                            )
                        }
                        Spacer(Modifier.height(12.dp))
                        if (blocked.isEmpty()) {
                            GlowPanel(
                                modifier = Modifier.fillMaxWidth(),
                                accent = FocusColors.Violet,
                                padding = 12.dp
                            ) {
                                Text(
                                    stringResource(R.string.appblock_no_apps),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = FocusColors.TextSecondary
                                )
                            }
                        } else {
                            blocked.sorted().forEachIndexed { index, pkg ->
                                if (index > 0) {
                                    HorizontalDivider(
                                        modifier = Modifier.padding(vertical = 6.dp),
                                        color = Color.White.copy(alpha = 0.06f)
                                    )
                                }
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(vertical = 3.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(34.dp)
                                            .clip(RoundedCornerShape(10.dp))
                                            .background(FocusColors.Violet.copy(alpha = 0.14f))
                                            .border(
                                                1.dp,
                                                FocusColors.Violet.copy(alpha = 0.35f),
                                                RoundedCornerShape(10.dp)
                                            ),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        AppsBlockGlyph(
                                            Modifier.size(15.dp),
                                            FocusColors.Violet
                                        )
                                    }
                                    Spacer(Modifier.width(10.dp))
                                    Column(Modifier.weight(1f)) {
                                        Text(
                                            labelByPkg[pkg] ?: pkg,
                                            style = MaterialTheme.typography.bodyMedium,
                                            color = FocusColors.TextPrimary,
                                            maxLines = 1
                                        )
                                        Text(
                                            pkg,
                                            style = MaterialTheme.typography.bodySmall,
                                            color = FocusColors.TextMuted,
                                            maxLines = 1
                                        )
                                    }
                                    Spacer(Modifier.width(8.dp))
                                    PremiumPillButton(
                                        text = stringResource(R.string.action_remove),
                                        onClick = { Store.saveBlockedApps(blocked - pkg) },
                                        accent = FocusColors.Rose,
                                        danger = true
                                    )
                                }
                            }
                        }
                    }

                    // --------------------------------------------------- timer
                    FocusCard(
                        modifier = Modifier.fillMaxWidth(),
                        accent = FocusColors.Cyan,
                        accentEnd = FocusColors.Indigo,
                        padding = 16.dp
                    ) {
                        GlowPanel(
                            modifier = Modifier.fillMaxWidth(),
                            accent = FocusColors.Cyan,
                            padding = 14.dp
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(Modifier.weight(1f)) {
                                    Text(
                                        stringResource(R.string.appblock_hide_for),
                                        style = MaterialTheme.typography.labelMedium,
                                        color = FocusColors.TextSecondary,
                                        letterSpacing = 1.4.sp
                                    )
                                    Spacer(Modifier.height(4.dp))
                                    Text(
                                        LockdownService.formatDuration(timerMs),
                                        fontFamily = FontFamily.Monospace,
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 36.sp,
                                        color = FocusColors.Cyan,
                                        maxLines = 1
                                    )
                                }
                                Box(
                                    modifier = Modifier
                                        .size(46.dp)
                                        .clip(RoundedCornerShape(50))
                                        .background(FocusColors.Cyan.copy(alpha = 0.12f))
                                        .border(
                                            1.dp,
                                            FocusColors.Cyan.copy(alpha = 0.40f),
                                            RoundedCornerShape(50)
                                        ),
                                    contentAlignment = Alignment.Center
                                ) {
                                    ClockGlyph(Modifier.size(22.dp), FocusColors.Cyan)
                                }
                            }
                        }
                        Spacer(Modifier.height(12.dp))
                        TimerPresetsRow(
                            selectedMs = timerMs,
                            onSelect = { timerMs = it },
                            onCustom = { customTimerOpen = true }
                        )
                        Spacer(Modifier.height(10.dp))
                        Text(
                            stringResource(R.string.appblock_custom_hint),
                            style = MaterialTheme.typography.bodySmall,
                            color = FocusColors.TextMuted
                        )
                    }

                    // -------------------------------------------------- shield
                    if (!shieldOn || !shieldAlive) {
                        FocusCard(
                            modifier = Modifier.fillMaxWidth(),
                            accent = FocusColors.Rose,
                            accentEnd = FocusColors.Red,
                            padding = 14.dp
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                StatusBadge(false, Modifier.size(24.dp))
                                Spacer(Modifier.width(10.dp))
                                Text(
                                    stringResource(
                                        if (!shieldOn) R.string.appblock_shield_off
                                        else R.string.appblock_shield_not_running
                                    ),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = FocusColors.Rose,
                                    modifier = Modifier.weight(1f)
                                )
                            }
                        }
                    } else {
                        FocusCard(
                            modifier = Modifier.fillMaxWidth(),
                            accent = FocusColors.Emerald,
                            accentEnd = FocusColors.Cyan,
                            padding = 14.dp
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                StatusBadge(true, Modifier.size(22.dp))
                                Spacer(Modifier.width(10.dp))
                                Text(
                                    stringResource(
                                        if (isOwner) R.string.appblock_info_do
                                        else R.string.appblock_info_no_do
                                    ),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = FocusColors.TextSecondary,
                                    modifier = Modifier.weight(1f)
                                )
                            }
                        }
                    }
                }
            }

            // ------------------------------------------------------------ start
            if (session == null) {
                val ready = blocked.isNotEmpty() && shieldOn && shieldAlive
                Spacer(Modifier.height(12.dp))
                PremiumButton(
                    text = when {
                        blocked.isEmpty() -> stringResource(R.string.appblock_start_choose)
                        !shieldOn -> stringResource(R.string.appblock_start_shield_on)
                        !shieldAlive -> stringResource(R.string.appblock_start_shield_dead)
                        else -> stringResource(
                            R.string.appblock_start_fmt,
                            LockdownService.formatDuration(timerMs)
                        )
                    },
                    onClick = { confirmStart = true },
                    enabled = ready,
                    modifier = Modifier.fillMaxWidth(),
                    style = PremiumButtonStyle.Violet,
                    height = 56.dp,
                    leading = {
                        LockGlyph(
                            Modifier.size(18.dp),
                            tint = Color.White,
                            holeColor = if (ready) FocusColors.Violet else Color(0xFF475569)
                        )
                    }
                )
                Spacer(Modifier.height(4.dp))
            }
        }
    }

    // ------------------------------------------------------------- dialogs
    if (pickerOpen) {
        AppPickerDialog(
            apps = installedApps,
            selected = blocked,
            onToggle = { pkg ->
                val next = if (pkg in blocked) blocked - pkg else blocked + pkg
                Store.saveBlockedApps(next)
            },
            onQuickSocial = {
                val social = installedApps.filter { it.pkg in SOCIAL_PACKAGES }.map { it.pkg }
                if (social.isEmpty()) {
                    message = context.getString(R.string.err_no_social)
                } else {
                    Store.saveBlockedApps((blocked + social).toSet())
                }
            },
            onClear = { Store.saveBlockedApps(emptySet()) },
            onDismiss = { pickerOpen = false }
        )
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

    if (confirmStart) {
        FocusDialog(
            onDismissRequest = { confirmStart = false },
            title = stringResource(R.string.appblock_confirm_title),
            accent = FocusColors.Violet,
            accentEnd = FocusColors.Cyan,
            icon = {
                LockGlyph(
                    Modifier.size(22.dp),
                    tint = FocusColors.Violet,
                    holeColor = Color(0xFF12061F)
                )
            },
            confirmText = stringResource(R.string.dialog_start),
            onConfirm = {
                confirmStart = false
                val error = SessionManager.start(
                    context, Mode.APPBLOCK, timerMs,
                    blocked + context.packageName
                )
                if (error != null) message = error else onBack()
            },
            dismissText = stringResource(android.R.string.cancel),
            onDismiss = { confirmStart = false }
        ) {
            Text(
                stringResource(
                    R.string.appblock_confirm_body,
                    blocked.size,
                    LockdownService.formatDuration(timerMs)
                ),
                style = MaterialTheme.typography.bodyMedium,
                color = FocusColors.TextSecondary
            )
        }
    }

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
}
