package com.focuslock.app.ui

import android.content.Context
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.OnBackPressedCallback
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.focuslock.app.lockdown.SessionManager
import com.focuslock.app.lockdown.Store
import com.focuslock.app.R
import com.focuslock.app.service.LockdownService
import com.focuslock.app.ui.theme.FocusLockTheme
import kotlinx.coroutines.delay

/**
 * The full-lockdown screen. Opaque black, FLAG_SECURE, shown over the
 * keyguard, immersive. It consumes Back itself and swallows every other
 * touch/key through the shield service — it displays the countdown and
 * nothing else. There is intentionally no stop control anywhere in here.
 */
class LockActivity : ComponentActivity() {

    override fun attachBaseContext(newBase: Context) {
        super.attachBaseContext(com.focuslock.app.lockdown.LocaleHelper.wrap(newBase))
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        Store.markLockScreenSeen()
        Store.lockScreenVisible.value = true
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1) {
            setShowWhenLocked(true)
            setTurnScreenOn(true)
        }
        window.addFlags(
            android.view.WindowManager.LayoutParams.FLAG_SECURE or
                android.view.WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON
        )
        // NOTE: do NOT touch window.insetsController here — before the decor
        // view is installed, PhoneWindow.getInsetsController() NPEs inside
        // the framework (this was the "keeps stopping" crash). System bars
        // are hidden from the Compose side instead (see LockCountdown).
        // Back must not close the lockdown screen.
        onBackPressedDispatcher.addCallback(this, object : OnBackPressedCallback(true) {
            override fun handleOnBackPressed() { /* swallowed on purpose */ }
        })

        setContent {
            FocusLockTheme {
                LockCountdown(
                    onExpired = { finish() }
                )
            }
        }
    }

    override fun onResume() {
        super.onResume()
        Store.lockScreenVisible.value = true
        Store.markLockScreenSeen()
    }

    override fun onPause() {
        Store.lockScreenVisible.value = false
        super.onPause()
    }
}

@androidx.compose.runtime.Composable
private fun LockCountdown(onExpired: () -> Unit) {
    var remaining by remember { mutableLongStateOf(0L) }
    val context = androidx.compose.ui.platform.LocalContext.current

    // Hide system bars from the Compose side, once the view is attached and
    // the insets controller exists. runCatching: the lock screen must never
    // crash — a dead lock screen means a dead lockdown.
    val view = androidx.compose.ui.platform.LocalView.current
    androidx.compose.runtime.SideEffect {
        runCatching {
            view.windowInsetsController?.let { c ->
                c.hide(android.view.WindowInsets.Type.systemBars())
                c.systemBarsBehavior =
                    android.view.WindowInsetsController.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
            }
        }
    }

    LaunchedEffect(Unit) {
        while (true) {
            val session = Store.session.value
            if (session == null) {
                onExpired()
                return@LaunchedEffect
            }
            remaining = Store.remainingMs(session)
            if (remaining <= 0L) {
                // The service/alarm will release it; keep the screen alive
                // for that final beat rather than flashing home.
                SessionManager.ensureEngaged(context)
                onExpired()
                return@LaunchedEffect
            }
            delay(500)
        }
    }

    // Consume every tap on this surface: even if the accessibility overlay is
    // missing, a finger on the lockdown screen does nothing at all.
    val swallow = remember { androidx.compose.foundation.interaction.MutableInteractionSource() }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(
                androidx.compose.ui.graphics.Brush.radialGradient(
                    listOf(Color(0xFF101B36), Color(0xFF060A15), Color.Black)
                )
            )
            .clickable(
                interactionSource = swallow,
                indication = null
            ) { /* swallowed on purpose */ },
        contentAlignment = Alignment.TopCenter
    ) {
        // Deliberately tiny and dim, like a notification line — the countdown
        // that matters lives in the foreground-service notification.
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Top,
            modifier = Modifier.padding(top = 36.dp)
        ) {
            Text(
                text = LockdownService.formatDuration(remaining),
                color = Color(0xFF56617E),
                fontSize = 18.sp,
                fontFamily = FontFamily.Monospace,
                textAlign = TextAlign.Center
            )
            Text(
                text = "Focus",
                color = Color(0xFF36415C),
                fontSize = 11.sp,
                modifier = Modifier.padding(top = 4.dp)
            )
            Text(
                text = stringResource(
                    R.string.lock_footer_emergency,
                    SessionManager.requiredWhitelistSize
                ),
                color = Color(0xFF36415C),
                fontSize = 11.sp,
                textAlign = TextAlign.Center,
                modifier = Modifier.padding(top = 6.dp)
            )
        }
    }
}
