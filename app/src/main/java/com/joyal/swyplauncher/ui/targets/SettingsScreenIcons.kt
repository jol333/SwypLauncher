package com.joyal.swyplauncher.ui.targets

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.MenuBook
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.rounded.AccessibilityNew
import androidx.compose.material.icons.rounded.AdminPanelSettings
import androidx.compose.material.icons.rounded.AirplanemodeActive
import androidx.compose.material.icons.rounded.Alarm
import androidx.compose.material.icons.rounded.Apps
import androidx.compose.material.icons.rounded.Assistant
import androidx.compose.material.icons.rounded.BackHand
import androidx.compose.material.icons.rounded.BatteryAlert
import androidx.compose.material.icons.rounded.BatteryChargingFull
import androidx.compose.material.icons.rounded.BatterySaver
import androidx.compose.material.icons.rounded.Bluetooth
import androidx.compose.material.icons.rounded.BrightnessAuto
import androidx.compose.material.icons.rounded.BrightnessLow
import androidx.compose.material.icons.rounded.BrightnessMedium
import androidx.compose.material.icons.rounded.Cast
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.ClosedCaption
import androidx.compose.material.icons.rounded.Code
import androidx.compose.material.icons.rounded.ContactPhone
import androidx.compose.material.icons.rounded.Contactless
import androidx.compose.material.icons.rounded.DarkMode
import androidx.compose.material.icons.rounded.DataSaverOn
import androidx.compose.material.icons.rounded.DataUsage
import androidx.compose.material.icons.rounded.Devices
import androidx.compose.material.icons.rounded.DoNotDisturbOn
import androidx.compose.material.icons.rounded.Face
import androidx.compose.material.icons.rounded.Fingerprint
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.FormatSize
import androidx.compose.material.icons.rounded.Group
import androidx.compose.material.icons.rounded.Hearing
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.InstallMobile
import androidx.compose.material.icons.rounded.InvertColors
import androidx.compose.material.icons.rounded.KeyboardAlt
import androidx.compose.material.icons.rounded.Language
import androidx.compose.material.icons.rounded.Layers
import androidx.compose.material.icons.rounded.LocationOn
import androidx.compose.material.icons.rounded.ManageAccounts
import androidx.compose.material.icons.rounded.MarkChatRead
import androidx.compose.material.icons.rounded.Nfc
import androidx.compose.material.icons.rounded.Nightlight
import androidx.compose.material.icons.rounded.Notifications
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.PermMedia
import androidx.compose.material.icons.rounded.PersonAdd
import androidx.compose.material.icons.rounded.Phone
import androidx.compose.material.icons.rounded.PhoneAndroid
import androidx.compose.material.icons.rounded.PhoneInTalk
import androidx.compose.material.icons.rounded.Print
import androidx.compose.material.icons.rounded.PrivacyTip
import androidx.compose.material.icons.rounded.Public
import androidx.compose.material.icons.rounded.QueryStats
import androidx.compose.material.icons.rounded.Quickreply
import androidx.compose.material.icons.rounded.RecordVoiceOver
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.ScreenLockPortrait
import androidx.compose.material.icons.rounded.ScreenRotation
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.SignalCellularAlt
import androidx.compose.material.icons.rounded.SimCard
import androidx.compose.material.icons.rounded.Slideshow
import androidx.compose.material.icons.rounded.Storage
import androidx.compose.material.icons.rounded.Swipe
import androidx.compose.material.icons.rounded.SystemUpdate
import androidx.compose.material.icons.rounded.Timer
import androidx.compose.material.icons.rounded.Translate
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.Voicemail
import androidx.compose.material.icons.rounded.VpnKey
import androidx.compose.material.icons.rounded.Web
import androidx.compose.material.icons.rounded.Wifi
import androidx.compose.material.icons.rounded.WifiCalling
import androidx.compose.material.icons.rounded.WifiPassword
import androidx.compose.material.icons.rounded.WifiTethering
import androidx.compose.ui.graphics.vector.ImageVector
import com.joyal.swyplauncher.util.SettingsScreens

/** The icon of a settings screen, by [SettingsScreens.Screen.id]. */
fun settingsScreenIcon(id: String): ImageVector = when (id) {
    "wifi" -> Icons.Rounded.Wifi
    "saved_wifi" -> Icons.Rounded.WifiPassword
    "hotspot" -> Icons.Rounded.WifiTethering
    "mobile_network" -> Icons.Rounded.SignalCellularAlt
    "sims" -> Icons.Rounded.SimCard
    "data_usage" -> Icons.Rounded.DataUsage
    "data_saver" -> Icons.Rounded.DataSaverOn
    "wifi_calling" -> Icons.Rounded.WifiCalling
    "airplane" -> Icons.Rounded.AirplanemodeActive
    "vpn" -> Icons.Rounded.VpnKey
    "network" -> Icons.Rounded.Language
    "bluetooth" -> Icons.Rounded.Bluetooth
    "nfc" -> Icons.Rounded.Nfc
    "tap_to_pay" -> Icons.Rounded.Contactless
    "cast" -> Icons.Rounded.Cast
    "printing" -> Icons.Rounded.Print
    "display" -> Icons.Rounded.BrightnessMedium
    "dark_theme" -> Icons.Rounded.DarkMode
    "night_light" -> Icons.Rounded.Nightlight
    "text_size" -> Icons.Rounded.FormatSize
    "screen_timeout" -> Icons.Rounded.Timer
    "adaptive_brightness" -> Icons.Rounded.BrightnessAuto
    "extra_dim" -> Icons.Rounded.BrightnessLow
    "auto_rotate" -> Icons.Rounded.ScreenRotation
    "lock_screen" -> Icons.Rounded.ScreenLockPortrait
    "screen_saver" -> Icons.Rounded.Slideshow
    "sound" -> Icons.AutoMirrored.Rounded.VolumeUp
    "dnd" -> Icons.Rounded.DoNotDisturbOn
    "notifications" -> Icons.Rounded.Notifications
    "app_notifications" -> Icons.Rounded.NotificationsActive
    "notification_history" -> Icons.Rounded.History
    "battery" -> Icons.Rounded.BatteryChargingFull
    "battery_saver" -> Icons.Rounded.BatterySaver
    "battery_optimization" -> Icons.Rounded.BatteryAlert
    "storage" -> Icons.Rounded.Storage
    "all_apps" -> Icons.Rounded.Apps
    "default_apps" -> Icons.Rounded.CheckCircle
    "home_app" -> Icons.Rounded.Home
    "assistant_app" -> Icons.Rounded.Assistant
    "notification_access" -> Icons.Rounded.MarkChatRead
    "usage_access" -> Icons.Rounded.QueryStats
    "overlay" -> Icons.Rounded.Layers
    "write_settings" -> Icons.Rounded.Tune
    "all_files" -> Icons.Rounded.FolderOpen
    "unknown_apps" -> Icons.Rounded.InstallMobile
    "dnd_access" -> Icons.Rounded.DoNotDisturbOn
    "exact_alarms" -> Icons.Rounded.Alarm
    "media_management" -> Icons.Rounded.PermMedia
    "security" -> Icons.Rounded.Shield
    "privacy" -> Icons.Rounded.PrivacyTip
    "fingerprint" -> Icons.Rounded.Fingerprint
    "face" -> Icons.Rounded.Face
    "location" -> Icons.Rounded.LocationOn
    "accounts" -> Icons.Rounded.ManageAccounts
    "add_account" -> Icons.Rounded.PersonAdd
    "accessibility" -> Icons.Rounded.AccessibilityNew
    "captions" -> Icons.Rounded.ClosedCaption
    "color_correction" -> Icons.Rounded.Palette
    "color_inversion" -> Icons.Rounded.InvertColors
    "hearing_devices" -> Icons.Rounded.Hearing
    "text_to_speech" -> Icons.Rounded.RecordVoiceOver
    "one_handed" -> Icons.Rounded.BackHand
    "languages" -> Icons.Rounded.Translate
    "keyboards" -> Icons.Rounded.KeyboardAlt
    "dictionary" -> Icons.AutoMirrored.Rounded.MenuBook
    "regional" -> Icons.Rounded.Public
    "date_time" -> Icons.Rounded.Schedule
    "call_settings" -> Icons.Rounded.PhoneInTalk
    "calling_accounts" -> Icons.Rounded.ContactPhone
    "quick_replies" -> Icons.Rounded.Quickreply
    "voicemail" -> Icons.Rounded.Voicemail
    "about_phone" -> Icons.Rounded.PhoneAndroid
    "system_update" -> Icons.Rounded.SystemUpdate
    "navigation" -> Icons.Rounded.Swipe
    "users" -> Icons.Rounded.Group
    "developer" -> Icons.Rounded.Code
    "webview" -> Icons.Rounded.Web
    "settings_home" -> Icons.Rounded.Settings
    else -> Icons.Rounded.Settings
}

val SettingsScreens.Group.icon: ImageVector
    get() = when (this) {
        SettingsScreens.Group.NETWORK -> Icons.Rounded.Wifi
        SettingsScreens.Group.DEVICES -> Icons.Rounded.Devices
        SettingsScreens.Group.DISPLAY -> Icons.Rounded.BrightnessMedium
        SettingsScreens.Group.SOUND -> Icons.AutoMirrored.Rounded.VolumeUp
        SettingsScreens.Group.BATTERY -> Icons.Rounded.BatteryChargingFull
        SettingsScreens.Group.APPS -> Icons.Rounded.Apps
        SettingsScreens.Group.SPECIAL_ACCESS -> Icons.Rounded.AdminPanelSettings
        SettingsScreens.Group.SECURITY -> Icons.Rounded.Shield
        SettingsScreens.Group.ACCESSIBILITY -> Icons.Rounded.AccessibilityNew
        SettingsScreens.Group.LANGUAGE -> Icons.Rounded.Translate
        SettingsScreens.Group.CALLS -> Icons.Rounded.Phone
        SettingsScreens.Group.SYSTEM -> Icons.Rounded.PhoneAndroid
    }
