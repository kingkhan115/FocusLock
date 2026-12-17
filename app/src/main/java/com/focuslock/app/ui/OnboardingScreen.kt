package com.focuslock.app.ui

import android.app.admin.DevicePolicyManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.focuslock.app.R
import com.focuslock.app.admin.FocusLockAdmin
import com.focuslock.app.ui.theme.FocusColors
import kotlinx.coroutines.delay

/**
 * Sends the user to the system Device Admin activation screen. While the
 * admin is active Android blocks uninstall until it is deactivated in
 * system Settings (always allowed by Android — a friction step, no code).
 */
fun requestDeviceAdminProtection(context: Context) {
    try {
        val intent = Intent(DevicePolicyManager.ACTION_ADD_DEVICE_ADMIN).apply {
            putExtra(
                DevicePolicyManager.EXTRA_DEVICE_ADMIN,
                ComponentName(context, FocusLockAdmin::class.java)
            )
        }
        context.startActivity(intent)
    } catch (_: Exception) {
    }
}

/**
 * First-open screen (shown once): explains and offers the optional
 * uninstall protection (device admin). Continue unlocks once protection
 * is ON; the choice is remembered afterwards.
 */
@Composable
fun OnboardingScreen(onDone: () -> Unit) {
    val context = LocalContext.current
    var adminActive by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) {
        while (true) {
            adminActive = isProtectionOn(context)
            delay(1000)
        }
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
                .verticalScroll(rememberScrollState())
                .padding(28.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            // Hero emblem in a glowing glass ring
            Box(
                modifier = Modifier
                    .size(120.dp)
                    .shadow(
                        elevation = 24.dp,
                        shape = CircleShape,
                        clip = false,
                        ambientColor = FocusColors.Cyan.copy(alpha = 0.50f),
                        spotColor = FocusColors.Violet.copy(alpha = 0.50f)
                    )
                    .clip(CircleShape)
                    .background(
                        Brush.verticalGradient(
                            listOf(Color(0xFF18274A), Color(0xFF0A1325))
                        )
                    )
                    .border(
                        1.5.dp,
                        Brush.sweepGradient(
                            listOf(
                                FocusColors.Cyan,
                                FocusColors.Indigo,
                                FocusColors.Violet,
                                FocusColors.Cyan
                            )
                        ),
                        CircleShape
                    ),
                contentAlignment = Alignment.Center
            ) {
                BrandMark(Modifier.size(78.dp))
            }
            Spacer(Modifier.height(22.dp))
            Text(
                stringResource(R.string.onboard_protect),
                style = MaterialTheme.typography.headlineLarge,
                fontWeight = FontWeight.Bold,
                color = FocusColors.TextPrimary,
                textAlign = TextAlign.Center
            )
            Spacer(Modifier.height(10.dp))
            Text(
                stringResource(R.string.onboard_protect_note),
                style = MaterialTheme.typography.bodyMedium,
                color = FocusColors.TextSecondary,
                textAlign = TextAlign.Center
            )
            Spacer(Modifier.height(22.dp))
            FocusCard(
                modifier = Modifier.fillMaxWidth(),
                accent = if (adminActive) FocusColors.Emerald else FocusColors.Amber,
                accentEnd = if (adminActive) FocusColors.Cyan else FocusColors.Orange,
                padding = 14.dp
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    StatusBadge(adminActive, Modifier.size(24.dp))
                    Text(
                        stringResource(
                            if (adminActive) R.string.uninst_status_on
                            else R.string.uninst_status_off
                        ),
                        style = MaterialTheme.typography.bodyMedium,
                        color = FocusColors.TextPrimary,
                        modifier = Modifier.weight(1f)
                    )
                }
            }
            Spacer(Modifier.height(18.dp))
            PremiumButton(
                text = stringResource(R.string.onboard_protect),
                onClick = { requestDeviceAdminProtection(context) },
                enabled = !adminActive,
                modifier = Modifier.fillMaxWidth(),
                style = PremiumButtonStyle.Primary,
                height = 56.dp
            )
            Spacer(Modifier.height(10.dp))
            PremiumButton(
                text = stringResource(R.string.onboard_continue),
                onClick = onDone,
                enabled = adminActive,
                modifier = Modifier.fillMaxWidth(),
                style = if (adminActive) PremiumButtonStyle.Violet else PremiumButtonStyle.Muted,
                height = 56.dp
            )
            Spacer(Modifier.height(24.dp))
        }
    }
}
