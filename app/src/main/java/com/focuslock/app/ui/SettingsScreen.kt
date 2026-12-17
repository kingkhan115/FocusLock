package com.focuslock.app.ui

import android.Manifest
import android.app.admin.DevicePolicyManager
import android.app.AlarmManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.ContactsContract
import android.provider.Settings
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import com.focuslock.app.FocusLockApp
import com.focuslock.app.R
import com.focuslock.app.admin.FocusLockAdmin
import com.focuslock.app.lockdown.Mode
import com.focuslock.app.lockdown.SessionManager
import com.focuslock.app.lockdown.Store
import com.focuslock.app.lockdown.WhitelistEntry
import com.focuslock.app.lockdown.normalizeNumber
import com.focuslock.app.service.LockdownService
import com.focuslock.app.ui.theme.FocusColors
import kotlinx.coroutines.delay
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private enum class Page(val title: String, val emoji: String, val subtitle: String) {
    MAIN("Settings", "", ""),
    PERMISSIONS("Permissions", "🛡️", "Everything Focus needs to work"),
    NUMBERS("Emergency numbers", "📞", "Who can still call during lockdown"),
    APPS("Apps to block", "📱", "Social apps hidden for the timer"),
    OPTIONS("Options", "⚙️", "Call rules and Device Owner mode"),
    HISTORY("History", "🕘", "Your last lockdown sessions"),
    ABOUT("About", "ℹ️", "How Focus works · privacy"),
    LANGUAGE("Language", "🌐", "")
}

/** Categories page + every sub-page. The front screen only opens this. */
@Composable
fun SettingsScreen(onBack: () -> Unit) {
    var page by remember { mutableStateOf(Page.MAIN) }
    BackHandler(enabled = page != Page.MAIN) { page = Page.MAIN }

    when (page) {
        Page.MAIN -> MainPage(
            onBack = onBack,
            onSelect = { page = it }
        )
        Page.PERMISSIONS -> PermissionsPage(onBack = { page = Page.MAIN })
        Page.NUMBERS -> NumbersPage(onBack = { page = Page.MAIN })
        Page.APPS -> AppsPage(onBack = { page = Page.MAIN })
        Page.OPTIONS -> OptionsPage(onBack = { page = Page.MAIN })
        Page.HISTORY -> HistoryPage(onBack = { page = Page.MAIN })
        Page.ABOUT -> AboutPage(onBack = { page = Page.MAIN })
        Page.LANGUAGE -> LanguagePage(onBack = { page = Page.MAIN })
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun PageScaffold(title: String, onBack: () -> Unit, content: @Composable () -> Unit) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(FocusColors.Deep)
    ) {
        // Deep-space aurora + grid backdrop behind every settings page.
        NebulaBackground(Modifier.fillMaxSize())
        Scaffold(
            containerColor = Color.Transparent,
            topBar = {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .statusBarsPadding()
                        .background(
                            Brush.verticalGradient(
                                listOf(
                                    Color(0xFF111D37).copy(alpha = 0.97f),
                                    Color(0xFF0A1324).copy(alpha = 0.94f)
                                )
                            )
                        )
                        .padding(horizontal = 16.dp, vertical = 10.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        PremiumIconButton(
                            onClick = onBack,
                            size = 44.dp,
                            accent = FocusColors.Cyan
                        ) {
                            BackGlyph(Modifier.size(20.dp), Color.White)
                        }
                        Spacer(Modifier.width(14.dp))
                        Column(Modifier.weight(1f)) {
                            Text(
                                title,
                                style = MaterialTheme.typography.titleLarge,
                                color = FocusColors.TextPrimary
                            )
                            Box(
                                Modifier
                                    .padding(top = 4.dp)
                                    .width(32.dp)
                                    .height(2.5.dp)
                                    .clip(RoundedCornerShape(50))
                                    .background(
                                        Brush.horizontalGradient(
                                            listOf(FocusColors.Cyan, FocusColors.Violet)
                                        )
                                    )
                            )
                        }
                    }
                    Box(
                        Modifier
                            .align(Alignment.BottomCenter)
                            .fillMaxWidth()
                            .height(1.dp)
                            .background(
                                Brush.horizontalGradient(
                                    listOf(
                                        Color.Transparent,
                                        FocusColors.Cyan.copy(alpha = 0.45f),
                                        Color.Transparent
                                    )
                                )
                            )
                    )
                }
            }
        ) { padding ->
            Column(
                modifier = Modifier
                    .padding(padding)
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 16.dp, vertical = 16.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                content()
            }
        }
    }
}

// =============================================================== main list

@Composable
private fun MainPage(onBack: () -> Unit, onSelect: (Page) -> Unit) {
    val context = LocalContext.current
    val whitelist by Store.whitelist.collectAsState()
    val blocked by Store.blockedApps.collectAsState()
    val history by Store.history.collectAsState()

    val enabledPerms = countEnabledPermissions(context)
    val uiLanguage by Store.uiLanguage.collectAsState()
    val currentLangLabel = when (uiLanguage) {
        "hinglish" -> "Hinglish"
        "hi" -> "हिन्दी"
        "es" -> "Español"
        "fr" -> "Français"
        "de" -> "Deutsch"
        "ar" -> "العربية"
        "en" -> "English"
        else -> stringResource(R.string.language_system)
    }

    PageScaffold(stringResource(R.string.settings_title), onBack) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(IntrinsicSize.Min),
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            CategoryRow(
                glyph = SettingsGlyph.SHIELD,
                title = stringResource(R.string.cat_permissions),
                subtitle = stringResource(R.string.cat_permissions_count, enabledPerms),
                modifier = Modifier.fillMaxHeight().weight(1f)
            ) { onSelect(Page.PERMISSIONS) }
            CategoryRow(
                glyph = SettingsGlyph.PHONE,
                title = stringResource(R.string.cat_numbers),
                subtitle = stringResource(R.string.cat_numbers_count, whitelist.size),
                modifier = Modifier.fillMaxHeight().weight(1f)
            ) { onSelect(Page.NUMBERS) }
        }
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(IntrinsicSize.Min),
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            CategoryRow(
                glyph = SettingsGlyph.APPS,
                title = stringResource(R.string.cat_appblock),
                subtitle = stringResource(R.string.cat_appblock_count, blocked.size),
                modifier = Modifier.fillMaxHeight().weight(1f)
            ) { onSelect(Page.APPS) }
            CategoryRow(
                glyph = SettingsGlyph.GEAR,
                title = stringResource(R.string.cat_options),
                subtitle = stringResource(R.string.cat_options_sub),
                modifier = Modifier.fillMaxHeight().weight(1f)
            ) { onSelect(Page.OPTIONS) }
        }
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(IntrinsicSize.Min),
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            CategoryRow(
                glyph = SettingsGlyph.CLOCK,
                title = stringResource(R.string.cat_history),
                subtitle = stringResource(R.string.cat_history_count, history.size),
                modifier = Modifier.fillMaxHeight().weight(1f)
            ) { onSelect(Page.HISTORY) }
            CategoryRow(
                glyph = SettingsGlyph.INFO,
                title = stringResource(R.string.cat_about),
                subtitle = stringResource(R.string.cat_about_sub),
                modifier = Modifier.fillMaxHeight().weight(1f)
            ) { onSelect(Page.ABOUT) }
        }
        CategoryRow(
            glyph = SettingsGlyph.GLOBE,
            title = stringResource(R.string.cat_language),
            subtitle = currentLangLabel,
            modifier = Modifier.fillMaxWidth()
        ) { onSelect(Page.LANGUAGE) }
    }
}

private enum class SettingsGlyph { SHIELD, PHONE, APPS, GEAR, CLOCK, INFO, GLOBE }

/** Hand-drawn white glyphs for the settings orbs (48-unit grid, scaled). */
@Composable
private fun SettingsGlyphIcon(kind: SettingsGlyph, modifier: Modifier, dark: Color) {
    Canvas(modifier) {
        val u = size.width / 48f
        fun x(v: Float) = v * u
        fun y(v: Float) = v * u
        val white = Color.White
        when (kind) {
            SettingsGlyph.SHIELD -> {
                val shield = Path().apply {
                    moveTo(x(24f), y(5f))
                    lineTo(x(39f), y(10f))
                    lineTo(x(39f), y(23f))
                    cubicTo(x(39f), y(34f), x(32f), y(41f), x(24f), y(44f))
                    cubicTo(x(16f), y(41f), x(9f), y(34f), x(9f), y(23f))
                    lineTo(x(9f), y(10f))
                    close()
                }
                drawPath(shield, white)
                drawPath(
                    Path().apply {
                        moveTo(x(17f), y(24f))
                        lineTo(x(22f), y(29f))
                        lineTo(x(32f), y(18f))
                    },
                    dark,
                    style = Stroke(width = 3.5f * u, cap = StrokeCap.Round)
                )
            }
            SettingsGlyph.PHONE -> {
                drawRoundRect(
                    white,
                    topLeft = Offset(x(16f), y(6f)),
                    size = Size(x(16f), y(36f)),
                    cornerRadius = CornerRadius(x(4f), x(4f))
                )
                drawLine(
                    dark, Offset(x(21f), y(11f)), Offset(x(27f), y(11f)),
                    strokeWidth = 2.5f * u, cap = StrokeCap.Round
                )
                drawCircle(dark, radius = x(1.8f), center = Offset(x(24f), y(37f)))
            }
            SettingsGlyph.APPS -> {
                val cell = x(13f)
                val spots = listOf(
                    Offset(x(9f), y(9f)), Offset(x(26f), y(9f)),
                    Offset(x(9f), y(26f)), Offset(x(26f), y(26f))
                )
                spots.forEach { p ->
                    drawRoundRect(
                        white,
                        topLeft = p,
                        size = Size(cell, cell),
                        cornerRadius = CornerRadius(x(4f), x(4f))
                    )
                }
            }
            SettingsGlyph.GEAR -> {
                for (i in 0 until 8) {
                    val angle = i * 45f
                    withTransform({
                        rotate(angle, Offset(x(24f), y(24f)))
                    }) {
                        drawRoundRect(
                            white,
                            topLeft = Offset(x(21f), y(4f)),
                            size = Size(x(6f), y(10f)),
                            cornerRadius = CornerRadius(x(2f), x(2f))
                        )
                    }
                }
                drawCircle(white, radius = x(9f), center = Offset(x(24f), y(24f)))
                drawCircle(dark, radius = x(3.2f), center = Offset(x(24f), y(24f)))
            }
            SettingsGlyph.CLOCK -> {
                drawCircle(
                    white, radius = x(19f), center = Offset(x(24f), y(24f)),
                    style = Stroke(width = 3.5f * u)
                )
                drawLine(
                    white, Offset(x(24f), y(24f)), Offset(x(24f), y(13f)),
                    strokeWidth = 3.5f * u, cap = StrokeCap.Round
                )
                drawLine(
                    white, Offset(x(24f), y(24f)), Offset(x(31f), y(28f)),
                    strokeWidth = 3.5f * u, cap = StrokeCap.Round
                )
            }
            SettingsGlyph.INFO -> {
                drawCircle(white, radius = x(19f), center = Offset(x(24f), y(24f)))
                drawCircle(dark, radius = x(2.6f), center = Offset(x(24f), y(16f)))
                drawRoundRect(
                    dark,
                    topLeft = Offset(x(22.2f), y(22f)),
                    size = Size(x(3.6f), y(12f)),
                    cornerRadius = CornerRadius(x(1.8f), x(1.8f))
                )
            }
            SettingsGlyph.GLOBE -> {
                drawCircle(
                    white, radius = x(19f), center = Offset(x(24f), y(24f)),
                    style = Stroke(width = 3f * u)
                )
                drawOval(
                    white,
                    topLeft = Offset(x(15f), y(5f)),
                    size = Size(x(18f), y(38f)),
                    style = Stroke(width = 2.5f * u)
                )
                drawLine(
                    white, Offset(x(5f), y(24f)), Offset(x(43f), y(24f)),
                    strokeWidth = 2.5f * u
                )
            }
        }
    }
}

@Composable
private fun CategoryRow(
    glyph: SettingsGlyph,
    title: String,
    subtitle: String,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    // Each category gets its own neon orb colour (cyan/sky/violet/…).
    val orb = when (glyph) {
        SettingsGlyph.SHIELD -> Color(0xFF22D3EE) to Color(0xFF4338CA)
        SettingsGlyph.PHONE -> Color(0xFF38BDF8) to Color(0xFF1D4ED8)
        SettingsGlyph.APPS -> Color(0xFFC084FC) to Color(0xFF7C3AED)
        SettingsGlyph.GEAR -> Color(0xFF818CF8) to Color(0xFF4338CA)
        SettingsGlyph.CLOCK -> Color(0xFF2DD4BF) to Color(0xFF0F766E)
        SettingsGlyph.INFO -> Color(0xFFF472B6) to Color(0xFF9D174D)
        SettingsGlyph.GLOBE -> Color(0xFF34D399) to Color(0xFF047857)
    }
    val shape = RoundedCornerShape(24.dp)
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (pressed) 0.97f else 1f,
        animationSpec = androidx.compose.animation.core.tween(90),
        label = "categoryScale"
    )
    Column(
        modifier = modifier
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .shadow(
                elevation = 12.dp,
                shape = shape,
                clip = false,
                ambientColor = orb.second.copy(alpha = 0.35f),
                spotColor = orb.second.copy(alpha = 0.35f)
            )
            .clip(shape)
            .background(
                Brush.verticalGradient(
                    listOf(Color(0xFF16243F), Color(0xFF0A1325))
                )
            )
            .border(
                1.dp,
                Brush.linearGradient(
                    listOf(
                        orb.first.copy(alpha = 0.55f),
                        Color.White.copy(alpha = 0.10f),
                        orb.second.copy(alpha = 0.45f)
                    )
                ),
                shape
            )
            .clickable(
                interactionSource = interaction,
                indication = LocalIndication.current,
                onClick = onClick
            )
            .padding(16.dp)
    ) {
        // 3D neon orb with the drawn glyph
        Box(
            modifier = Modifier
                .size(46.dp)
                .shadow(
                    elevation = 8.dp,
                    shape = CircleShape,
                    clip = false,
                    ambientColor = orb.first.copy(alpha = 0.50f),
                    spotColor = orb.first.copy(alpha = 0.50f)
                )
                .clip(CircleShape)
                .background(Brush.radialGradient(listOf(orb.first, orb.second)))
                .border(1.dp, Color.White.copy(alpha = 0.30f), CircleShape),
            contentAlignment = Alignment.Center
        ) {
            SettingsGlyphIcon(glyph, Modifier.size(23.dp), orb.second)
            Box(
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .padding(top = 5.dp)
                    .fillMaxWidth(0.55f)
                    .height(12.dp)
                    .clip(RoundedCornerShape(50))
                    .background(
                        Brush.verticalGradient(
                            listOf(Color.White.copy(alpha = 0.36f), Color.Transparent)
                        )
                    )
            )
        }
        Spacer(Modifier.height(12.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(Modifier.weight(1f)) {
                Text(
                    title,
                    style = MaterialTheme.typography.titleSmall,
                    color = FocusColors.TextPrimary,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(Modifier.height(2.dp))
                Text(
                    subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = FocusColors.TextSecondary,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Spacer(Modifier.width(4.dp))
            Box(
                modifier = Modifier
                    .size(24.dp)
                    .clip(CircleShape)
                    .background(Color.White.copy(alpha = 0.06f)),
                contentAlignment = Alignment.Center
            ) {
                ChevronGlyph(Modifier.size(11.dp), FocusColors.TextSecondary)
            }
        }
    }
}

private fun countEnabledPermissions(context: Context): Int {
    var n = 0
    if (ContextCompat.checkSelfPermission(
            context, Manifest.permission.READ_CONTACTS
        ) == PackageManager.PERMISSION_GRANTED
    ) n++
    if (SessionManager.isShieldEnabled(context)) n++
    if (ContextCompat.checkSelfPermission(
            context, Manifest.permission.READ_PHONE_STATE
        ) == PackageManager.PERMISSION_GRANTED
    ) n++
    if (!SessionManager.isCallScreeningAvailable(context) ||
        SessionManager.isCallScreeningHeld(context)
    ) n++
    val listeners = Settings.Secure.getString(
        context.contentResolver, "enabled_notification_listeners"
    ) ?: ""
    if (listeners.contains(context.packageName)) n++
    if (Build.VERSION.SDK_INT < 33 || ContextCompat.checkSelfPermission(
            context, Manifest.permission.POST_NOTIFICATIONS
        ) == PackageManager.PERMISSION_GRANTED
    ) n++
    val pm = context.getSystemService(Context.POWER_SERVICE) as android.os.PowerManager
    if (pm.isIgnoringBatteryOptimizations(context.packageName)) n++
    return n
}

// ============================================================ permissions

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun PermissionsPage(onBack: () -> Unit) {
    val context = LocalContext.current

    val permissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { }
    val roleLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { }

    var tick by remember { mutableIntStateOf(0) }
    LaunchedEffect(Unit) {
        while (true) {
            tick++
            delay(2000)
        }
    }

    val contactsOk = ContextCompat.checkSelfPermission(
        context, Manifest.permission.READ_CONTACTS
    ) == PackageManager.PERMISSION_GRANTED
    val shieldOk = SessionManager.isShieldEnabled(context)
    val phoneStateOk = ContextCompat.checkSelfPermission(
        context, Manifest.permission.READ_PHONE_STATE
    ) == PackageManager.PERMISSION_GRANTED
    val screeningAvailable = SessionManager.isCallScreeningAvailable(context)
    val screeningOk = !screeningAvailable || SessionManager.isCallScreeningHeld(context)
    val listeners = Settings.Secure.getString(
        context.contentResolver, "enabled_notification_listeners"
    ) ?: ""
    val listenerOk = listeners.contains(context.packageName)
    val notifOk = Build.VERSION.SDK_INT < 33 || ContextCompat.checkSelfPermission(
        context, Manifest.permission.POST_NOTIFICATIONS
    ) == PackageManager.PERMISSION_GRANTED
    val powerManager = context.getSystemService(Context.POWER_SERVICE) as android.os.PowerManager
    val batteryOk = powerManager.isIgnoringBatteryOptimizations(context.packageName)

    @Suppress("UNUSED_EXPRESSION") tick

    PageScaffold(stringResource(R.string.cat_permissions), onBack) {
        val shieldSeen by Store.shieldSeenAt.collectAsState()
        val shieldAlive by Store.shieldAliveNow.collectAsState()
        val lockSeen by Store.lockScreenSeenAt.collectAsState()
        val lastBlockedPkg by Store.lastBlockedPkg.collectAsState()
        val lastBlockedAt by Store.lastBlockedAt.collectAsState()
        val postLockUntil by Store.postLockHideUntil.collectAsState()
        val crashLog = remember { FocusLockApp.readLog(context) }
        val now = System.currentTimeMillis()

        FocusCard(
            modifier = Modifier.fillMaxWidth(),
            accent = FocusColors.Cyan,
            accentEnd = FocusColors.Indigo,
            padding = 16.dp
        ) {
            Text(
                stringResource(R.string.perm_intro),
                style = MaterialTheme.typography.bodySmall,
                color = FocusColors.TextSecondary
            )
            Spacer(Modifier.height(6.dp))
            PermissionRow(stringResource(R.string.perm_contacts), contactsOk, stringResource(R.string.action_grant)) {
                permissionLauncher.launch(Manifest.permission.READ_CONTACTS)
            }
            SoftDivider()
            PermissionRow(stringResource(R.string.perm_shield), shieldOk, stringResource(R.string.action_turn_on)) {
                openSettings(context, Settings.ACTION_ACCESSIBILITY_SETTINGS)
            }
            SoftDivider()
            PermissionRow(stringResource(R.string.perm_call_detection), phoneStateOk, stringResource(R.string.action_grant)) {
                permissionLauncher.launch(Manifest.permission.READ_PHONE_STATE)
            }
            SoftDivider()
            PermissionRow(stringResource(R.string.perm_call_screening), screeningOk, stringResource(R.string.action_allow)) {
                try {
                    val rm = context.getSystemService(android.app.role.RoleManager::class.java)
                    if (screeningAvailable && !screeningOk) {
                        roleLauncher.launch(
                            rm.createRequestRoleIntent(android.app.role.RoleManager.ROLE_CALL_SCREENING)
                        )
                    }
                } catch (_: Exception) {
                }
            }
            SoftDivider()
            PermissionRow(stringResource(R.string.perm_notif_access), listenerOk, stringResource(R.string.action_open)) {
                openSettings(context, Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS)
            }
            SoftDivider()
            PermissionRow(stringResource(R.string.perm_notif_countdown), notifOk, stringResource(R.string.action_allow)) {
                if (Build.VERSION.SDK_INT >= 33) {
                    permissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                } else {
                    openAppNotificationSettings(context)
                }
            }
            SoftDivider()
            PermissionRow(stringResource(R.string.perm_battery), batteryOk, stringResource(R.string.action_allow)) {
                requestBatteryExemption(context)
            }
            SoftDivider()
            val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
            val exactOk = alarmManager.canScheduleExactAlarms()
            PermissionRow(
                stringResource(R.string.perm_exact_title), exactOk,
                stringResource(R.string.action_open)
            ) {
                try {
                    context.startActivity(
                        Intent(
                            Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM,
                            Uri.parse("package:${context.packageName}")
                        )
                    )
                } catch (_: Exception) {
                    context.startActivity(
                        Intent(
                            Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                            Uri.parse("package:${context.packageName}")
                        )
                    )
                }
            }
        }

        FocusCard(
            modifier = Modifier.fillMaxWidth(),
            accent = FocusColors.Sky,
            accentEnd = FocusColors.Indigo,
            padding = 16.dp
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(Modifier.weight(1f)) {
                    Text(
                        stringResource(R.string.perm_autostart_title),
                        style = MaterialTheme.typography.titleSmall,
                        color = FocusColors.TextPrimary
                    )
                    Spacer(Modifier.height(2.dp))
                    Text(
                        stringResource(R.string.perm_autostart_note),
                        style = MaterialTheme.typography.bodySmall,
                        color = FocusColors.TextSecondary
                    )
                }
                Spacer(Modifier.width(8.dp))
                PremiumPillButton(
                    text = stringResource(R.string.action_open),
                    onClick = { openAutostartSettings(context) },
                    accent = FocusColors.Sky
                )
            }
        }

        if (!shieldOk || !shieldAlive) {
            PremiumButton(
                text = stringResource(R.string.perm_open_accessibility),
                onClick = { openSettings(context, Settings.ACTION_ACCESSIBILITY_SETTINGS) },
                modifier = Modifier.fillMaxWidth(),
                style = PremiumButtonStyle.Primary
            )
        }

        FocusCard(
            modifier = Modifier.fillMaxWidth(),
            accent = FocusColors.Violet,
            accentEnd = FocusColors.Cyan,
            padding = 16.dp
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .size(38.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(FocusColors.Violet.copy(alpha = 0.14f))
                        .border(
                            1.dp,
                            FocusColors.Violet.copy(alpha = 0.38f),
                            RoundedCornerShape(12.dp)
                        ),
                    contentAlignment = Alignment.Center
                ) {
                    ClockGlyph(Modifier.size(19.dp), FocusColors.Violet)
                }
                Spacer(Modifier.width(10.dp))
                Text(
                    stringResource(R.string.diag_title),
                    style = MaterialTheme.typography.titleMedium,
                    color = FocusColors.TextPrimary
                )
            }
            Spacer(Modifier.height(6.dp))
            DiagnosticRow(
                stringResource(R.string.diag_heartbeat),
                when {
                    shieldAlive -> stringResource(R.string.diag_alive_now)
                    shieldSeen > 0 && now - shieldSeen < 15_000L ->
                        stringResource(R.string.diag_alive_at, timeLabel(shieldSeen))
                    shieldSeen > 0 ->
                        stringResource(R.string.diag_dead_since, timeLabel(shieldSeen))
                    else -> stringResource(R.string.diag_never)
                }
            )
            SoftDivider()
            DiagnosticRow(
                stringResource(R.string.diag_setting_vs_running),
                when {
                    shieldAlive -> stringResource(R.string.diag_enabled_running)
                    shieldOk -> stringResource(R.string.diag_enabled_not_running)
                    else -> stringResource(R.string.diag_not_enabled)
                }
            )
            SoftDivider()
            DiagnosticRow(
                stringResource(R.string.diag_lock_shown),
                if (lockSeen > 0) timeLabel(lockSeen)
                else stringResource(R.string.diag_never_shown)
            )
            SoftDivider()
            DiagnosticRow(
                stringResource(R.string.diag_last_blocked),
                if (lastBlockedPkg.isNotEmpty() && lastBlockedAt > 0)
                    stringResource(
                        R.string.diag_last_blocked_value,
                        lastBlockedPkg, timeLabel(lastBlockedAt)
                    )
                else stringResource(R.string.diag_none_yet)
            )
            SoftDivider()
            DiagnosticRow(
                stringResource(R.string.diag_icon_label),
                stringResource(
                    if (SessionManager.ownIconHidden(context)) R.string.diag_icon_hidden
                    else R.string.diag_icon_visible
                )
            )
            SoftDivider()
            DiagnosticRow(
                stringResource(R.string.diag_icon_window),
                if (postLockUntil > now) {
                    stringResource(
                        R.string.diag_icon_window_left,
                        LockdownService.formatDuration(postLockUntil - now)
                    )
                } else {
                    stringResource(R.string.diag_icon_window_off)
                }
            )
            Spacer(Modifier.height(8.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                // On-demand proof: hides the drawer entry for 4 s and puts it back.
                PremiumPillButton(
                    text = stringResource(R.string.diag_icon_test),
                    onClick = { SessionManager.testIconHide(context) },
                    modifier = Modifier.weight(1f),
                    accent = FocusColors.Cyan
                )
                // Escape hatch: always bring the icon back if a window gets stuck.
                PremiumPillButton(
                    text = stringResource(R.string.diag_icon_restore),
                    onClick = { SessionManager.forceShowIconNow(context) },
                    modifier = Modifier.weight(1f),
                    accent = FocusColors.Emerald
                )
            }
        }

        if (crashLog.isNotBlank()) {
            FocusCard(
                modifier = Modifier.fillMaxWidth(),
                accent = FocusColors.Rose,
                accentEnd = FocusColors.Red,
                padding = 16.dp
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        stringResource(R.string.diag_error_log),
                        style = MaterialTheme.typography.titleMedium,
                        color = FocusColors.TextPrimary,
                        modifier = Modifier.weight(1f)
                    )
                    PremiumPillButton(
                        text = stringResource(R.string.diag_clear),
                        onClick = { FocusLockApp.clearLog(context) },
                        accent = FocusColors.Rose,
                        danger = true
                    )
                }
                Spacer(Modifier.height(8.dp))
                Text(
                    crashLog,
                    style = MaterialTheme.typography.bodySmall,
                    fontFamily = FontFamily.Monospace,
                    color = FocusColors.Rose
                )
            }
        }
    }
}

private fun timeLabel(ms: Long): String =
    SimpleDateFormat("HH:mm:ss", Locale.getDefault()).format(Date(ms))

@Composable
private fun SoftDivider() {
    HorizontalDivider(
        modifier = Modifier.padding(vertical = 2.dp),
        color = Color.White.copy(alpha = 0.06f)
    )
}

@Composable
private fun PermissionRow(label: String, ok: Boolean, action: String, onAction: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        StatusBadge(ok, Modifier.size(24.dp))
        Spacer(Modifier.width(12.dp))
        Text(
            label,
            style = MaterialTheme.typography.bodyMedium,
            color = FocusColors.TextPrimary,
            modifier = Modifier.weight(1f)
        )
        if (!ok && action != "n/a") {
            Spacer(Modifier.width(8.dp))
            PremiumPillButton(
                text = action,
                onClick = onAction,
                accent = FocusColors.Cyan
            )
        } else if (ok) {
            Spacer(Modifier.width(8.dp))
            Text(
                stringResource(R.string.state_on),
                style = MaterialTheme.typography.labelMedium,
                color = FocusColors.Emerald
            )
        }
    }
}

@Composable
private fun DiagnosticRow(label: String, value: String) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 5.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            label,
            style = MaterialTheme.typography.bodyMedium,
            color = FocusColors.TextPrimary,
            modifier = Modifier.weight(1f)
        )
        Spacer(Modifier.width(10.dp))
        Text(
            value,
            style = MaterialTheme.typography.bodySmall,
            color = FocusColors.TextSecondary,
            textAlign = TextAlign.End,
            modifier = Modifier.weight(1f)
        )
    }
}

// ======================================================= emergency numbers

@Composable
private fun NumbersPage(onBack: () -> Unit) {
    val context = LocalContext.current
    val whitelist by Store.whitelist.collectAsState()
    val ready = whitelist.size >= SessionManager.requiredWhitelistSize

    var message by remember { mutableStateOf<String?>(null) }
    var manualAddOpen by remember { mutableStateOf(false) }

    val permissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (!granted) message = context.getString(R.string.err_contacts_permission)
    }
    val contactLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.PickContact()
    ) { uri ->
        if (uri != null) {
            val entry = readContact(context, uri)
            if (entry == null) message = context.getString(R.string.err_contact_read)
            else addWhitelistEntry(context, entry) { message = it }
        }
    }

    PageScaffold(stringResource(R.string.numbers_title), onBack) {
        FocusCard(
            modifier = Modifier.fillMaxWidth(),
            accent = if (ready) FocusColors.Emerald else FocusColors.Cyan,
            accentEnd = FocusColors.Indigo,
            padding = 16.dp
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(Modifier.weight(1f)) {
                    Text(
                        stringResource(R.string.numbers_whitelist),
                        style = MaterialTheme.typography.titleMedium,
                        color = FocusColors.TextPrimary
                    )
                    Spacer(Modifier.height(2.dp))
                    Text(
                        if (ready) stringResource(R.string.numbers_ready_note)
                        else stringResource(
                            R.string.numbers_need_note,
                            SessionManager.requiredWhitelistSize
                        ),
                        style = MaterialTheme.typography.bodySmall,
                        color = FocusColors.TextSecondary
                    )
                }
                Spacer(Modifier.width(10.dp))
                StatusBadge(ready, Modifier.size(26.dp))
            }
            Spacer(Modifier.height(10.dp))
            GlowPanel(
                modifier = Modifier.fillMaxWidth(),
                accent = if (ready) FocusColors.Emerald else FocusColors.Cyan,
                padding = 12.dp
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        stringResource(R.string.numbers_whitelist),
                        style = MaterialTheme.typography.labelMedium,
                        color = FocusColors.TextSecondary,
                        modifier = Modifier.weight(1f)
                    )
                    Text(
                        stringResource(
                            R.string.numbers_count_fmt,
                            whitelist.size, SessionManager.requiredWhitelistSize
                        ),
                        style = MaterialTheme.typography.titleMedium,
                        color = if (ready) FocusColors.Emerald else FocusColors.Amber
                    )
                }
            }
            Spacer(Modifier.height(8.dp))
            if (whitelist.isEmpty()) {
                Text(
                    stringResource(R.string.numbers_none),
                    style = MaterialTheme.typography.bodyMedium,
                    color = FocusColors.TextSecondary
                )
            }
            whitelist.forEachIndexed { index, entry ->
                if (index > 0) SoftDivider()
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        modifier = Modifier
                            .size(36.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(FocusColors.Emerald.copy(alpha = 0.14f))
                            .border(
                                1.dp,
                                FocusColors.Emerald.copy(alpha = 0.38f),
                                RoundedCornerShape(12.dp)
                            ),
                        contentAlignment = Alignment.Center
                    ) {
                        SettingsGlyphIcon(
                            SettingsGlyph.PHONE,
                            Modifier.size(18.dp),
                            FocusColors.Emerald
                        )
                    }
                    Spacer(Modifier.width(10.dp))
                    Column(Modifier.weight(1f)) {
                        Text(
                            entry.name,
                            style = MaterialTheme.typography.bodyMedium,
                            color = FocusColors.TextPrimary
                        )
                        Text(
                            entry.number,
                            style = MaterialTheme.typography.bodySmall,
                            color = FocusColors.TextSecondary
                        )
                    }
                    Spacer(Modifier.width(6.dp))
                    PremiumPillButton(
                        text = stringResource(R.string.action_remove),
                        onClick = {
                            Store.saveWhitelist(whitelist.filterNot { it == entry })
                        },
                        accent = FocusColors.Rose,
                        danger = true
                    )
                }
            }
            Spacer(Modifier.height(10.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                PremiumPillButton(
                    text = stringResource(R.string.numbers_add_contact),
                    onClick = {
                        if (ContextCompat.checkSelfPermission(
                                context, Manifest.permission.READ_CONTACTS
                            ) == PackageManager.PERMISSION_GRANTED
                        ) contactLauncher.launch(null)
                        else permissionLauncher.launch(Manifest.permission.READ_CONTACTS)
                    },
                    modifier = Modifier.weight(1f),
                    accent = FocusColors.Cyan,
                    filled = true
                )
                PremiumPillButton(
                    text = stringResource(R.string.numbers_add_manual),
                    onClick = { manualAddOpen = true },
                    modifier = Modifier.weight(1f),
                    accent = FocusColors.Violet,
                    filledStyle = PremiumButtonStyle.Violet
                )
            }
        }
        Text(
            stringResource(R.string.numbers_footer),
            style = MaterialTheme.typography.bodySmall,
            color = FocusColors.TextSecondary
        )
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

    if (manualAddOpen) {
        ManualAddDialog(
            existing = whitelist.mapNotNull { normalizeNumber(it.number) },
            onDone = { entry ->
                addWhitelistEntry(context, entry) { message = it }
                manualAddOpen = false
            },
            onDismiss = { manualAddOpen = false }
        )
    }
}

// ============================================================= app block

@Composable
private fun AppsPage(onBack: () -> Unit) {
    val context = LocalContext.current
    val session by Store.session.collectAsState()
    val blocked by Store.blockedApps.collectAsState()
    val shieldOn = SessionManager.isShieldEnabled(context)
    val isOwner = SessionManager.isDeviceOwner(context)

    var tick by remember { mutableIntStateOf(0) }
    LaunchedEffect(Unit) {
        while (true) {
            tick++
            delay(2000)
        }
    }
    @Suppress("UNUSED_EXPRESSION") tick

    var blockTimerMs by remember { mutableStateOf(60L * 60_000L) }
    var customTimerOpen by remember { mutableStateOf(false) }
    var installedApps by remember { mutableStateOf<List<AppOption>>(emptyList()) }
    var pickerOpen by remember { mutableStateOf(false) }
    var confirmBlock by remember { mutableStateOf(false) }
    var message by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(Unit) {
        if (installedApps.isEmpty()) installedApps = loadLaunchableApps(context)
    }

    PageScaffold(stringResource(R.string.apps_settings_title), onBack) {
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
                Box(
                    modifier = Modifier
                        .size(40.dp)
                        .clip(RoundedCornerShape(13.dp))
                        .background(FocusColors.Violet.copy(alpha = 0.16f))
                        .border(
                            1.dp,
                            FocusColors.Violet.copy(alpha = 0.42f),
                            RoundedCornerShape(13.dp)
                        ),
                    contentAlignment = Alignment.Center
                ) {
                    SettingsGlyphIcon(SettingsGlyph.APPS, Modifier.size(20.dp), FocusColors.Violet)
                }
                Spacer(Modifier.width(10.dp))
                Column(Modifier.weight(1f)) {
                    Text(
                        stringResource(R.string.apps_mode_title),
                        style = MaterialTheme.typography.titleMedium,
                        color = FocusColors.TextPrimary
                    )
                    Text(
                        stringResource(
                            if (isOwner) R.string.apps_desc_do else R.string.apps_desc_no_do
                        ),
                        style = MaterialTheme.typography.bodySmall,
                        color = FocusColors.TextSecondary
                    )
                }
            }
            Spacer(Modifier.height(12.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    stringResource(R.string.apps_count_fmt, blocked.size),
                    style = MaterialTheme.typography.bodyMedium,
                    color = FocusColors.TextPrimary,
                    modifier = Modifier.weight(1f)
                )
                Spacer(Modifier.width(8.dp))
                PremiumPillButton(
                    text = stringResource(R.string.appblock_choose_apps),
                    onClick = { pickerOpen = true },
                    accent = FocusColors.Violet,
                    filled = true,
                    filledStyle = PremiumButtonStyle.Violet
                )
            }
            Spacer(Modifier.height(10.dp))
            GlowPanel(
                modifier = Modifier.fillMaxWidth(),
                accent = FocusColors.Cyan,
                padding = 12.dp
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
                        Spacer(Modifier.height(2.dp))
                        Text(
                            LockdownService.formatDuration(blockTimerMs),
                            fontFamily = FontFamily.Monospace,
                            fontWeight = FontWeight.Bold,
                            fontSize = 28.sp,
                            color = FocusColors.Cyan,
                            maxLines = 1
                        )
                    }
                    Box(
                        modifier = Modifier
                            .size(40.dp)
                            .clip(CircleShape)
                            .background(FocusColors.Cyan.copy(alpha = 0.12f))
                            .border(
                                1.dp,
                                FocusColors.Cyan.copy(alpha = 0.40f),
                                CircleShape
                            ),
                        contentAlignment = Alignment.Center
                    ) {
                        ClockGlyph(Modifier.size(19.dp), FocusColors.Cyan)
                    }
                }
            }
            Spacer(Modifier.height(10.dp))
            TimerPresetsRow(
                selectedMs = blockTimerMs,
                onSelect = { blockTimerMs = it },
                onCustom = { customTimerOpen = true }
            )
            Spacer(Modifier.height(12.dp))
            val ready = blocked.isNotEmpty() && shieldOn && session == null
            PremiumButton(
                text = when {
                    session != null -> stringResource(R.string.apps_button_running)
                    blocked.isEmpty() -> stringResource(R.string.appblock_start_choose)
                    !shieldOn -> stringResource(R.string.apps_button_shield_first)
                    else -> stringResource(R.string.apps_button_start)
                },
                onClick = { confirmBlock = true },
                enabled = ready,
                modifier = Modifier.fillMaxWidth(),
                style = PremiumButtonStyle.Violet,
                height = 54.dp
            )
        }

        if (blocked.isNotEmpty()) {
            FocusCard(
                modifier = Modifier.fillMaxWidth(),
                accent = FocusColors.Sky,
                accentEnd = FocusColors.Indigo,
                padding = 16.dp
            ) {
                Text(
                    stringResource(R.string.apps_selected_title),
                    style = MaterialTheme.typography.titleMedium,
                    color = FocusColors.TextPrimary
                )
                Spacer(Modifier.height(8.dp))
                blocked.sorted().forEachIndexed { index, pkg ->
                    if (index > 0) SoftDivider()
                    Text(
                        "· $pkg",
                        style = MaterialTheme.typography.bodySmall,
                        fontFamily = FontFamily.Monospace,
                        color = FocusColors.TextSecondary,
                        modifier = Modifier.padding(vertical = 4.dp)
                    )
                }
            }
        }
    }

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
                if (social.isEmpty()) message = context.getString(R.string.err_no_social)
                else Store.saveBlockedApps((blocked + social).toSet())
            },
            onClear = { Store.saveBlockedApps(emptySet()) },
            onDismiss = { pickerOpen = false }
        )
    }

    if (customTimerOpen) {
        CustomTimerDialog(
            onDone = { ms ->
                blockTimerMs = ms
                customTimerOpen = false
            },
            onDismiss = { customTimerOpen = false }
        )
    }

    if (confirmBlock) {
        FocusDialog(
            onDismissRequest = { confirmBlock = false },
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
                confirmBlock = false
                SessionManager.start(
                    context, Mode.APPBLOCK, blockTimerMs, blocked + context.packageName
                )?.let { message = it }
            },
            dismissText = stringResource(android.R.string.cancel),
            onDismiss = { confirmBlock = false }
        ) {
            Text(
                stringResource(
                    R.string.appblock_confirm_body,
                    blocked.size,
                    LockdownService.formatDuration(blockTimerMs)
                ),
                style = MaterialTheme.typography.bodyMedium,
                color = FocusColors.TextSecondary
            )
            GlowPanel(
                modifier = Modifier.fillMaxWidth(),
                accent = FocusColors.Violet,
                padding = 12.dp
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        stringResource(R.string.appblock_hide_for),
                        style = MaterialTheme.typography.labelMedium,
                        color = FocusColors.TextSecondary,
                        modifier = Modifier.weight(1f)
                    )
                    Text(
                        LockdownService.formatDuration(blockTimerMs),
                        fontFamily = FontFamily.Monospace,
                        fontWeight = FontWeight.Bold,
                        fontSize = 20.sp,
                        color = FocusColors.Violet
                    )
                }
            }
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

// ============================================================== options

@Composable
private fun LanguagePage(onBack: () -> Unit) {
    val context = LocalContext.current
    val activity = context as? android.app.Activity
    val current by Store.uiLanguage.collectAsState()

    val options = listOf(
        "system" to stringResource(R.string.language_system),
        "hinglish" to "Hinglish",
        "en" to "English",
        "hi" to "हिन्दी",
        "es" to "Español",
        "fr" to "Français",
        "de" to "Deutsch",
        "ar" to "العربية"
    )

    PageScaffold(stringResource(R.string.language_title), onBack) {
        Text(
            stringResource(R.string.language_note),
            style = MaterialTheme.typography.bodySmall,
            color = FocusColors.TextSecondary
        )
        options.forEachIndexed { index, (code, label) ->
            val selected = current == code
            val shape = RoundedCornerShape(18.dp)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(shape)
                    .background(
                        if (selected) {
                            Brush.horizontalGradient(
                                listOf(
                                    FocusColors.Cyan.copy(alpha = 0.22f),
                                    FocusColors.Indigo.copy(alpha = 0.16f)
                                )
                            )
                        } else {
                            Brush.horizontalGradient(
                                listOf(Color(0xFF13203A), Color(0xFF0B1428))
                            )
                        }
                    )
                    .border(
                        1.dp,
                        if (selected) FocusColors.Cyan.copy(alpha = 0.65f)
                        else Color.White.copy(alpha = 0.10f),
                        shape
                    )
                    .clickable {
                        if (code != current) {
                            Store.saveLanguage(code)
                            activity?.recreate()
                        }
                    }
                    .padding(horizontal = 16.dp, vertical = 13.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .size(32.dp)
                        .clip(CircleShape)
                        .background(
                            if (selected) FocusColors.Cyan.copy(alpha = 0.20f)
                            else Color.White.copy(alpha = 0.05f)
                        ),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        (index + 1).toString().padStart(2, '0'),
                        fontFamily = FontFamily.Monospace,
                        fontWeight = FontWeight.Bold,
                        fontSize = 12.sp,
                        color = if (selected) FocusColors.Cyan else FocusColors.TextMuted
                    )
                }
                Spacer(Modifier.width(12.dp))
                Text(
                    label,
                    style = MaterialTheme.typography.bodyLarge,
                    fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                    color = if (selected) FocusColors.TextPrimary else FocusColors.TextSecondary,
                    modifier = Modifier.weight(1f)
                )
                if (selected) {
                    Box(
                        modifier = Modifier
                            .size(24.dp)
                            .clip(CircleShape)
                            .background(FocusColors.Cyan.copy(alpha = 0.18f)),
                        contentAlignment = Alignment.Center
                    ) {
                        CheckGlyph(Modifier.size(13.dp), FocusColors.Cyan)
                    }
                }
            }
        }
    }
}

@Composable
private fun OptionsPage(onBack: () -> Unit) {
    val context = LocalContext.current
    val blockOutgoing by Store.blockOutgoing.collectAsState()
    val isOwner = SessionManager.isDeviceOwner(context)

    PageScaffold(stringResource(R.string.options_title), onBack) {
        FocusCard(
            modifier = Modifier.fillMaxWidth(),
            accent = FocusColors.Cyan,
            accentEnd = FocusColors.Indigo,
            padding = 16.dp
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(Modifier.weight(1f)) {
                    Text(
                        stringResource(R.string.options_outgoing_title),
                        style = MaterialTheme.typography.titleMedium,
                        color = FocusColors.TextPrimary
                    )
                    Spacer(Modifier.height(2.dp))
                    Text(
                        stringResource(R.string.options_outgoing_sub),
                        style = MaterialTheme.typography.bodySmall,
                        color = FocusColors.TextSecondary
                    )
                }
                Spacer(Modifier.width(10.dp))
                Switch(
                    checked = blockOutgoing,
                    onCheckedChange = { Store.saveBlockOutgoing(it) },
                    colors = SwitchDefaults.colors(
                        checkedThumbColor = Color.White,
                        checkedTrackColor = FocusColors.Cyan,
                        checkedBorderColor = FocusColors.Cyan,
                        uncheckedThumbColor = FocusColors.TextSecondary,
                        uncheckedTrackColor = Color(0xFF17243D),
                        uncheckedBorderColor = FocusColors.Outline
                    )
                )
            }
        }

        FocusCard(
            modifier = Modifier.fillMaxWidth(),
            accent = if (isOwner) FocusColors.Emerald else FocusColors.Amber,
            accentEnd = if (isOwner) FocusColors.Cyan else FocusColors.Orange,
            padding = 16.dp
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                StatusBadge(isOwner, Modifier.size(24.dp))
                Spacer(Modifier.width(10.dp))
                Text(
                    stringResource(
                        if (isOwner) R.string.options_do_on_title
                        else R.string.options_do_off_title
                    ),
                    style = MaterialTheme.typography.titleMedium,
                    color = FocusColors.TextPrimary
                )
            }
            Spacer(Modifier.height(6.dp))
            Text(
                stringResource(
                    if (isOwner) R.string.options_do_on_body
                    else R.string.options_do_off_body
                ),
                style = MaterialTheme.typography.bodySmall,
                color = FocusColors.TextSecondary
            )
            if (!isOwner) {
                Spacer(Modifier.height(10.dp))
                GlowPanel(
                    modifier = Modifier.fillMaxWidth(),
                    accent = FocusColors.Amber,
                    padding = 12.dp
                ) {
                    Text(
                        "adb shell dpm set-device-owner com.focuslock.app/.admin.FocusLockAdmin",
                        style = MaterialTheme.typography.bodySmall,
                        fontFamily = FontFamily.Monospace,
                        color = FocusColors.Amber
                    )
                }
            }
        }

        UninstallProtectionCard()
    }
}

/** Legacy name kept for compatibility: delegates to the new premium button. */
@Composable
fun NebulaGradientButton(
    text: String,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    danger: Boolean = false,
    muted: Boolean = false,
    onClick: () -> Unit
) {
    PremiumButton(
        text = text,
        onClick = onClick,
        enabled = enabled,
        modifier = modifier,
        style = when {
            danger -> PremiumButtonStyle.Danger
            muted -> PremiumButtonStyle.Muted
            else -> PremiumButtonStyle.Primary
        }
    )
}

/**
 * Optional device-admin protection status: while ON, Android blocks
 * uninstall until the admin is deactivated in system Settings.
 */
@Composable
private fun UninstallProtectionCard() {
    val context = LocalContext.current

    var adminActive by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) {
        while (true) {
            adminActive = try {
                val dpm = context.getSystemService(Context.DEVICE_POLICY_SERVICE)
                    as DevicePolicyManager
                dpm.isAdminActive(ComponentName(context, FocusLockAdmin::class.java))
            } catch (_: Exception) {
                false
            }
            delay(2000)
        }
    }

    FocusCard(
        modifier = Modifier.fillMaxWidth(),
        accent = if (adminActive) FocusColors.Emerald else FocusColors.Indigo,
        accentEnd = if (adminActive) FocusColors.Cyan else FocusColors.Violet,
        padding = 16.dp
    ) {
        Text(
            stringResource(R.string.uninst_section_title),
            style = MaterialTheme.typography.titleMedium,
            color = FocusColors.TextPrimary
        )
        Spacer(Modifier.height(10.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            StatusBadge(adminActive, Modifier.size(26.dp))
            Spacer(Modifier.width(10.dp))
            Column(Modifier.weight(1f)) {
                Text(
                    stringResource(
                        if (adminActive) R.string.uninst_status_on
                        else R.string.uninst_status_off
                    ),
                    style = MaterialTheme.typography.bodyMedium,
                    color = FocusColors.TextPrimary
                )
                Text(
                    stringResource(R.string.uninst_note),
                    style = MaterialTheme.typography.bodySmall,
                    color = FocusColors.TextSecondary
                )
            }
        }
        if (!adminActive) {
            Spacer(Modifier.height(10.dp))
            PremiumPillButton(
                text = stringResource(R.string.uninst_protect_btn),
                onClick = { requestDeviceAdminProtection(context) },
                accent = FocusColors.Cyan,
                filled = true
            )
        }
    }
}

// ============================================================== history

@Composable
private fun HistoryPage(onBack: () -> Unit) {
    val history by Store.history.collectAsState()

    PageScaffold(stringResource(R.string.history_title), onBack) {
        if (history.isEmpty()) {
            GlowPanel(
                modifier = Modifier.fillMaxWidth(),
                accent = FocusColors.Indigo,
                padding = 18.dp
            ) {
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Box(
                        modifier = Modifier
                            .size(46.dp)
                            .clip(CircleShape)
                            .background(FocusColors.Indigo.copy(alpha = 0.16f)),
                        contentAlignment = Alignment.Center
                    ) {
                        ClockGlyph(Modifier.size(23.dp), FocusColors.Indigo)
                    }
                    Spacer(Modifier.height(10.dp))
                    Text(
                        stringResource(R.string.history_empty),
                        style = MaterialTheme.typography.bodyMedium,
                        color = FocusColors.TextSecondary,
                        textAlign = TextAlign.Center
                    )
                }
            }
        }
        val fmt = remember { SimpleDateFormat("dd MMM, HH:mm", Locale.getDefault()) }
        history.forEach { h ->
            val isFull = h.mode == "FULL"
            val accent = if (isFull) FocusColors.Amber else FocusColors.Violet
            FocusCard(
                modifier = Modifier.fillMaxWidth(),
                accent = accent,
                accentEnd = if (isFull) FocusColors.Orange else FocusColors.Magenta,
                padding = 15.dp
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        modifier = Modifier
                            .size(38.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(accent.copy(alpha = 0.15f))
                            .border(
                                1.dp,
                                accent.copy(alpha = 0.42f),
                                RoundedCornerShape(12.dp)
                            ),
                        contentAlignment = Alignment.Center
                    ) {
                        if (isFull) {
                            LockGlyph(
                                Modifier.size(19.dp),
                                tint = accent,
                                holeColor = Color(0xFF1A1205)
                            )
                        } else {
                            AppsBlockGlyph(Modifier.size(19.dp), accent)
                        }
                    }
                    Spacer(Modifier.width(10.dp))
                    Column(Modifier.weight(1f)) {
                        Text(
                            stringResource(
                                if (isFull) R.string.history_mode_full
                                else R.string.history_mode_block
                            ),
                            style = MaterialTheme.typography.titleSmall,
                            color = FocusColors.TextPrimary
                        )
                        Text(
                            fmt.format(Date(h.endedAt)),
                            style = MaterialTheme.typography.bodySmall,
                            color = FocusColors.TextMuted
                        )
                    }
                }
                Spacer(Modifier.height(8.dp))
                Text(
                    stringResource(
                        R.string.history_wanted_held,
                        LockdownService.formatDuration(h.durationMs),
                        LockdownService.formatDuration(h.heldMs)
                    ),
                    style = MaterialTheme.typography.bodySmall,
                    fontFamily = FontFamily.Monospace,
                    color = FocusColors.TextSecondary
                )
            }
        }
    }
}

// ================================================================ about

@Composable
private fun AboutPage(onBack: () -> Unit) {
    val context = LocalContext.current
    val versionName = remember {
        try {
            context.packageManager.getPackageInfo(context.packageName, 0).versionName
                ?: "1.30"
        } catch (_: Exception) {
            "1.30"
        }
    }
    PageScaffold(stringResource(R.string.about_title), onBack) {
        FocusCard(
            modifier = Modifier.fillMaxWidth(),
            accent = FocusColors.Cyan,
            accentEnd = FocusColors.Violet,
            padding = 18.dp
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .size(56.dp)
                        .clip(RoundedCornerShape(18.dp))
                        .background(
                            Brush.verticalGradient(
                                listOf(Color(0xFF182A4E), Color(0xFF0A1325))
                            )
                        )
                        .border(
                            1.dp,
                            Brush.linearGradient(
                                listOf(
                                    FocusColors.Cyan.copy(alpha = 0.65f),
                                    FocusColors.Violet.copy(alpha = 0.45f)
                                )
                            ),
                            RoundedCornerShape(18.dp)
                        ),
                    contentAlignment = Alignment.Center
                ) {
                    BrandMark(Modifier.size(38.dp))
                }
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    Text(
                        "Focus",
                        style = MaterialTheme.typography.titleLarge,
                        color = FocusColors.TextPrimary
                    )
                    Text(
                        "v$versionName · ${context.packageName}",
                        style = MaterialTheme.typography.bodySmall,
                        fontFamily = FontFamily.Monospace,
                        color = FocusColors.TextSecondary
                    )
                }
            }
        }
        FocusCard(
            modifier = Modifier.fillMaxWidth(),
            accent = FocusColors.Cyan,
            accentEnd = FocusColors.Indigo,
            padding = 16.dp
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    modifier = Modifier
                        .size(34.dp)
                        .clip(RoundedCornerShape(11.dp))
                        .background(FocusColors.Cyan.copy(alpha = 0.14f))
                        .border(
                            1.dp,
                            FocusColors.Cyan.copy(alpha = 0.36f),
                            RoundedCornerShape(11.dp)
                        ),
                    contentAlignment = Alignment.Center
                ) {
                    GearGlyph(Modifier.size(16.dp), FocusColors.Cyan)
                }
                Spacer(Modifier.width(10.dp))
                Text(
                    stringResource(R.string.about_how_title),
                    style = MaterialTheme.typography.titleMedium,
                    color = FocusColors.TextPrimary
                )
            }
            Spacer(Modifier.height(8.dp))
            Text(
                stringResource(R.string.about_how_body),
                style = MaterialTheme.typography.bodySmall,
                color = FocusColors.TextSecondary
            )
        }
        FocusCard(
            modifier = Modifier.fillMaxWidth(),
            accent = FocusColors.Emerald,
            accentEnd = FocusColors.Cyan,
            padding = 16.dp
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    modifier = Modifier
                        .size(34.dp)
                        .clip(RoundedCornerShape(11.dp))
                        .background(FocusColors.Emerald.copy(alpha = 0.14f))
                        .border(
                            1.dp,
                            FocusColors.Emerald.copy(alpha = 0.36f),
                            RoundedCornerShape(11.dp)
                        ),
                    contentAlignment = Alignment.Center
                ) {
                    CheckGlyph(Modifier.size(17.dp), FocusColors.Emerald)
                }
                Spacer(Modifier.width(10.dp))
                Text(
                    stringResource(R.string.about_privacy_title),
                    style = MaterialTheme.typography.titleMedium,
                    color = FocusColors.TextPrimary
                )
            }
            Spacer(Modifier.height(8.dp))
            Text(
                stringResource(R.string.about_privacy_body),
                style = MaterialTheme.typography.bodySmall,
                color = FocusColors.TextSecondary
            )
        }
        Text(
            "Focus $versionName · ${context.packageName}",
            style = MaterialTheme.typography.bodySmall,
            color = FocusColors.TextMuted,
            modifier = Modifier.fillMaxWidth(),
            textAlign = TextAlign.Center
        )
    }
}

// =============================================================== shared

internal data class AppOption(val label: String, val pkg: String)

/** Packages the "Select social apps" shortcut looks for. */
internal val SOCIAL_PACKAGES = setOf(
    "com.instagram.android",
    "com.facebook.katana",
    "com.facebook.lite",
    "com.google.android.youtube",
    "com.zhiliaoapp.musically",
    "com.twitter.android",
    "com.reddit.frontpage",
    "com.snapchat.android",
    "com.whatsapp",
    "com.instagram.barcelona",
    "com.linkedin.android",
    "com.pinterest",
    "com.google.android.apps.youtube.music"
)


@Composable
private fun ManualAddDialog(
    existing: List<String>,
    onDone: (WhitelistEntry) -> Unit,
    onDismiss: () -> Unit
) {
    var name by remember { mutableStateOf("") }
    var number by remember { mutableStateOf("") }
    var error by remember { mutableStateOf<String?>(null) }
    val errValid = stringResource(R.string.err_number_valid)
    val errDuplicate = stringResource(R.string.err_number_duplicate)
    val fallbackName = stringResource(R.string.manual_name_fallback, existing.size + 1)

    FocusDialog(
        onDismissRequest = onDismiss,
        title = stringResource(R.string.manual_title),
        accent = FocusColors.Cyan,
        accentEnd = FocusColors.Indigo,
        icon = { SettingsGlyphIcon(SettingsGlyph.PHONE, Modifier.size(21.dp), FocusColors.Cyan) },
        confirmText = stringResource(R.string.action_add),
        onConfirm = {
            val normalized = normalizeNumber(number)
            when {
                normalized == null || normalized.length < 6 ->
                    error = errValid
                normalized in existing ->
                    error = errDuplicate
                else -> onDone(
                    WhitelistEntry(
                        name = name.trim().ifEmpty { fallbackName },
                        number = number.trim()
                    )
                )
            }
        },
        dismissText = stringResource(android.R.string.cancel),
        onDismiss = onDismiss
    ) {
        FocusTextField(
            value = name,
            onValueChange = { name = it.take(40) },
            label = stringResource(R.string.manual_name_label),
            modifier = Modifier.fillMaxWidth()
        )
        FocusTextField(
            value = number,
            onValueChange = { v ->
                number = v.filter { c -> c.isDigit() || c == '+' }.take(16)
                error = null
            },
            label = stringResource(R.string.manual_number_label),
            modifier = Modifier.fillMaxWidth(),
            keyboardType = KeyboardType.Phone
        )
        error?.let {
            Text(
                it,
                color = FocusColors.Rose,
                style = MaterialTheme.typography.bodySmall
            )
        }
    }
}

@Composable
internal fun AppPickerDialog(
    apps: List<AppOption>,
    selected: Set<String>,
    onToggle: (String) -> Unit,
    onQuickSocial: () -> Unit,
    onClear: () -> Unit,
    onDismiss: () -> Unit
) {
    var query by remember { mutableStateOf("") }
    val filtered = remember(apps, query) {
        if (query.isBlank()) apps
        else apps.filter {
            it.label.contains(query, true) || it.pkg.contains(query, true)
        }
    }

    FocusDialog(
        onDismissRequest = onDismiss,
        title = stringResource(R.string.picker_title),
        accent = FocusColors.Violet,
        accentEnd = FocusColors.Cyan,
        icon = { AppsBlockGlyph(Modifier.size(21.dp), FocusColors.Violet) },
        confirmText = stringResource(R.string.picker_done),
        onConfirm = onDismiss
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            PremiumPillButton(
                text = stringResource(R.string.picker_select_social),
                onClick = onQuickSocial,
                modifier = Modifier.weight(1f),
                accent = FocusColors.Violet,
                filled = true,
                filledStyle = PremiumButtonStyle.Violet
            )
            PremiumPillButton(
                text = stringResource(R.string.diag_clear),
                onClick = onClear,
                accent = FocusColors.Rose,
                danger = true
            )
        }
        FocusTextField(
            value = query,
            onValueChange = { query = it },
            label = stringResource(R.string.picker_search),
            modifier = Modifier.fillMaxWidth()
        )
        GlowPanel(
            modifier = Modifier.fillMaxWidth(),
            accent = FocusColors.Violet,
            padding = 10.dp
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    stringResource(R.string.apps_count_fmt, selected.size),
                    style = MaterialTheme.typography.labelMedium,
                    color = FocusColors.TextSecondary,
                    modifier = Modifier.weight(1f)
                )
                Text(
                    stringResource(R.string.apps_selected_title),
                    style = MaterialTheme.typography.labelMedium,
                    color = FocusColors.Violet
                )
            }
        }
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(max = 340.dp)
                .verticalScroll(rememberScrollState())
        ) {
            filtered.forEach { app ->
                val checked = app.pkg in selected
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(14.dp))
                        .background(
                            if (checked) FocusColors.Violet.copy(alpha = 0.12f)
                            else Color.Transparent
                        )
                        .clickable { onToggle(app.pkg) }
                        .padding(horizontal = 4.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Checkbox(
                        checked = checked,
                        onCheckedChange = { onToggle(app.pkg) },
                        colors = CheckboxDefaults.colors(
                            checkedColor = FocusColors.Violet,
                            checkmarkColor = Color.White,
                            uncheckedColor = FocusColors.TextMuted
                        )
                    )
                    Spacer(Modifier.width(4.dp))
                    Column(Modifier.weight(1f)) {
                        Text(
                            app.label,
                            style = MaterialTheme.typography.bodyMedium,
                            color = FocusColors.TextPrimary
                        )
                        Text(
                            app.pkg,
                            style = MaterialTheme.typography.bodySmall,
                            color = FocusColors.TextMuted
                        )
                    }
                }
            }
            if (filtered.isEmpty()) {
                Text(
                    stringResource(R.string.picker_no_match),
                    style = MaterialTheme.typography.bodySmall,
                    color = FocusColors.TextSecondary,
                    modifier = Modifier.padding(vertical = 12.dp)
                )
            }
        }
    }
}

internal fun loadLaunchableApps(context: Context): List<AppOption> {
    return try {
        val intent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
        context.packageManager.queryIntentActivities(intent, 0)
            .map {
                AppOption(
                    label = it.loadLabel(context.packageManager).toString(),
                    pkg = it.activityInfo.packageName
                )
            }
            .distinctBy { it.pkg }
            .filter { it.pkg != context.packageName }
            .sortedBy { it.label.lowercase(Locale.getDefault()) }
    } catch (_: Exception) {
        emptyList()
    }
}

private fun addWhitelistEntry(context: Context, entry: WhitelistEntry, onError: (String) -> Unit) {
    val normalized = normalizeNumber(entry.number)
    if (normalized == null || normalized.length < 6) {
        onError(context.getString(R.string.err_contact_no_number))
        return
    }
    val current = Store.whitelist.value
    if (current.size >= 10) {
        onError(context.getString(R.string.err_whitelist_max))
        return
    }
    if (current.any { normalizeNumber(it.number) == normalized }) {
        onError(context.getString(R.string.err_number_duplicate))
        return
    }
    Store.saveWhitelist(current + entry)
}

private fun readContact(context: Context, contactUri: Uri): WhitelistEntry? {
    return try {
        val id = contactUri.lastPathSegment ?: return null
        var name = "Unknown"
        context.contentResolver.query(
            ContactsContract.Contacts.CONTENT_URI,
            arrayOf(ContactsContract.Contacts.DISPLAY_NAME),
            "${ContactsContract.Contacts._ID}=?",
            arrayOf(id),
            null
        )?.use { c ->
            if (c.moveToFirst()) name = c.getString(0) ?: "Unknown"
        }

        var number: String? = null
        context.contentResolver.query(
            ContactsContract.CommonDataKinds.Phone.CONTENT_URI,
            arrayOf(ContactsContract.CommonDataKinds.Phone.NUMBER),
            "${ContactsContract.CommonDataKinds.Phone.CONTACT_ID}=?",
            arrayOf(id),
            "${ContactsContract.CommonDataKinds.Phone.IS_PRIMARY} DESC"
        )?.use { c ->
            if (c.moveToFirst()) number = c.getString(0)
        }

        number?.let { WhitelistEntry(name = name, number = it) }
    } catch (_: Exception) {
        null
    }
}

/**
 * Opens the OEM autostart/background manager for this brand. Every
 * brand-specific attempt is optional: failures fall through to the next
 * candidate and finally to plain App info, so this works (best effort)
 * on any phone — Xiaomi/Redmi/POCO, OPPO/Realme/OnePlus, Vivo/iQOO,
 * Samsung, and stock Android alike.
 */
private fun openAutostartSettings(context: Context) {
    val manufacturer = Build.MANUFACTURER.lowercase()
    val candidates = mutableListOf<Intent>()
    when {
        manufacturer.contains("xiaomi") || manufacturer.contains("redmi") ||
            manufacturer.contains("poco") -> {
            candidates += Intent().apply {
                component = ComponentName(
                    "com.miui.securitycenter",
                    "com.miui.permcenter.autostart.AutoStartManagementActivity"
                )
            }
            candidates += Intent().apply {
                component = ComponentName(
                    "com.miui.securitycenter",
                    "com.miui.permcenter.SecurityCenterActivity"
                )
            }
        }
        manufacturer.contains("oppo") || manufacturer.contains("realme") ||
            manufacturer.contains("oneplus") -> {
            candidates += Intent().apply {
                component = ComponentName(
                    "com.coloros.safecenter",
                    "com.coloros.safecenter.permission.startup.StartupAppListActivity"
                )
            }
            candidates += Intent().apply {
                component = ComponentName(
                    "com.oplus.safecenter",
                    "com.oplus.safecenter.permission.PermissionManagerActivity"
                )
            }
            candidates += Intent().apply {
                component = ComponentName(
                    "com.coloros.safecenter",
                    "com.coloros.safecenter.permission.PermissionManagerActivity"
                )
            }
        }
        manufacturer.contains("vivo") || manufacturer.contains("iqoo") -> {
            candidates += Intent().apply {
                component = ComponentName(
                    "com.vivo.permissionmanager",
                    "com.vivo.permissionmanager.activity.BgStartUpManagerActivity"
                )
            }
        }
        manufacturer.contains("huawei") -> {
            candidates += Intent().apply {
                component = ComponentName(
                    "com.huawei.systemmanager",
                    "com.huawei.systemmanager.appcontrol.activity.StartupAppControlActivity"
                )
            }
        }
        manufacturer.contains("honor") -> {
            candidates += Intent().apply {
                component = ComponentName(
                    "com.hihonor.systemmanager",
                    "com.hihonor.systemmanager.appcontrol.activity.StartupAppControlActivity"
                )
            }
        }
        manufacturer.contains("samsung") -> {
            candidates += Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS)
            candidates += Intent(Settings.ACTION_BATTERY_SAVER_SETTINGS)
        }
    }
    candidates += Intent(
        Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
        Uri.parse("package:${context.packageName}")
    )
    for (intent in candidates) {
        try {
            intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            context.startActivity(intent)
            return
        } catch (_: Exception) {
            // Brand screen missing/renamed on this build: try the next one.
        }
    }
}

private fun openSettings(context: Context, action: String) {
    try {
        context.startActivity(Intent(action))
    } catch (_: Exception) {
    }
}

private fun openAppNotificationSettings(context: Context) {
    try {
        context.startActivity(
            Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS)
                .putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
        )
    } catch (_: Exception) {
        openSettings(context, Settings.ACTION_SETTINGS)
    }
}

private fun requestBatteryExemption(context: Context) {
    try {
        context.startActivity(
            Intent(
                Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS,
                Uri.parse("package:${context.packageName}")
            )
        )
    } catch (_: Exception) {
        openSettings(context, "android.settings.IGNORE_BATTERY_OPTIMIZATIONS_SETTINGS")
    }
}
