package com.focuslock.app.ui

import android.content.Context
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.Modifier
import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.getValue
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import com.focuslock.app.lockdown.Mode
import com.focuslock.app.lockdown.SessionManager
import com.focuslock.app.lockdown.Store
import com.focuslock.app.ui.theme.FocusLockTheme
import kotlinx.coroutines.delay

/**
 * Two screens only: the front page (timer + round button) and Settings.
 * On entry it also does one hygiene pass: a session whose time ran out while
 * the process was dead is released immediately so the front page never shows
 * a stale "active" state.
 */
internal fun isProtectionOn(context: Context): Boolean = try {
    val dpm = context.getSystemService(Context.DEVICE_POLICY_SERVICE)
        as android.app.admin.DevicePolicyManager
    dpm.isAdminActive(
        android.content.ComponentName(
            context, com.focuslock.app.admin.FocusLockAdmin::class.java
        )
    )
} catch (_: Exception) {
    false
}

class MainActivity : ComponentActivity() {

    override fun attachBaseContext(newBase: Context) {
        super.attachBaseContext(com.focuslock.app.lockdown.LocaleHelper.wrap(newBase))
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        Store.init(this)
        if (Store.isExpired()) SessionManager.release(this, "startup")

        // No live session: put the drawer entry back (and clear a stale
        // post-lock marker) — one idempotent pass for every entry route.
        SessionManager.enforceIconState(this)

        // Self-hide: during an app block FocusLock itself is a blocked app,
        // so opening it by any route goes straight back home.
        if (Store.session.value?.mode == Mode.APPBLOCK || Store.isPostLockHidden()) {
            leaveForHome()
            finish()
            return
        }

        setContent {
            FocusLockTheme {
                Surface(
                    modifier = Modifier.fillMaxSize(),
                    color = MaterialTheme.colorScheme.background,
                    contentColor = MaterialTheme.colorScheme.onBackground
                ) {
                var inSettings by remember { mutableStateOf(false) }
                BackHandler(enabled = inSettings) { inSettings = false }

                // Self-healing: opening the app while a session runs re-asserts
                // everything (lockdown screen, foreground service, alarm). This
                // covers process death, OEM kills and any missed re-engage.
                LaunchedEffect(Unit) {
                    val session = Store.session.value
                    if (session != null && !Store.isExpired()) {
                        SessionManager.ensureEngaged(applicationContext)
                    }
                }

                var showOnboarding by remember {
                    mutableStateOf(!Store.codeOnboardingDone.value)
                }
                if (showOnboarding) {
                    OnboardingScreen(onDone = {
                        Store.markCodeOnboardingDone()
                        showOnboarding = false
                    })
                } else AnimatedContent(
                    targetState = inSettings,
                    transitionSpec = { fadeIn() togetherWith fadeOut() },
                    label = "screen"
                ) { settings ->
                    if (settings) {
                        SettingsScreen(onBack = { inSettings = false })
                    } else {
                        HomeScreen(onOpenSettings = { inSettings = true })
                    }
                }
                }
            }
        }
    }

    override fun onResume() {
        super.onResume()
        if (Store.isExpired()) {
            SessionManager.release(this, "resume-expired")
        } else if (Store.session.value?.mode == Mode.APPBLOCK || Store.isPostLockHidden()) {
            // Brought to front while self-blocked (icon tap, recents,
            // notification tap): leave immediately, every time.
            leaveForHome()
            finish()
        }
    }

    private fun leaveForHome() {
        runCatching {
            startActivity(
                Intent(Intent.ACTION_MAIN)
                    .addCategory(Intent.CATEGORY_HOME)
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            )
        }
    }
}
