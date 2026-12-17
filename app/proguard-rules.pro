# R8 / resource shrinking rules for the release build.
#
# Focus has no reflection-driven code (no JSON libraries with model classes —
# the session/history JSON is built by hand with org.json), so the defaults
# plus the AndroidX/Compose consumer rules are enough. The entries below only
# protect what the manifest or the system instantiates by name.

# Components the system starts by name from the manifest.
-keep class com.focuslock.app.service.ShieldAccessibilityService { *; }
-keep class com.focuslock.app.service.CallScreeningServiceImpl { *; }
-keep class com.focuslock.app.service.NotificationListenerImpl { *; }
-keep class com.focuslock.app.ui.FocusTileService { *; }
-keep class com.focuslock.app.admin.FocusLockAdmin { *; }

# Accessibility service metadata is read by name.
-keep class * extends android.accessibilityservice.AccessibilityService { *; }
-keep class * extends android.service.quicksettings.TileService { *; }
-keep class * extends android.service.notification.NotificationListenerService { *; }
-keep class * extends android.telecom.CallScreeningService { *; }
-keep class * extends android.app.admin.DeviceAdminReceiver { *; }

# Keep line numbers for readable on-device stack traces in crash.log.
-keepattributes SourceFile,LineNumberTable
-renamesourcefileattribute SourceFile
