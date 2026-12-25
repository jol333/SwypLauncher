package com.joyal.swyplauncher.util

import android.content.Intent
import android.content.pm.PackageManager
import android.provider.Settings
import android.telecom.TelecomManager
import android.telephony.TelephonyManager
import androidx.annotation.StringRes
import com.joyal.swyplauncher.R

/**
 * The system settings screens a magic word or gesture can open. What a phone really has is decided
 * at runtime (LaunchTargetRepository.availableSettingsScreens): makers leave screens out, and some
 * of the actions here are not public API (written as plain strings), so nothing here is a promise.
 * Left out: APN and physical keyboard, which resolve but close at once on some phones.
 */
object SettingsScreens {

    /** A branch of the settings tree; [parent] is set for a branch inside another one. */
    enum class Group(@param:StringRes val title: Int, val parent: Group? = null) {
        NETWORK(R.string.settings_group_network),
        DEVICES(R.string.settings_group_devices),
        DISPLAY(R.string.settings_group_display),
        SOUND(R.string.settings_group_sound),
        BATTERY(R.string.settings_group_battery),
        APPS(R.string.settings_group_apps),
        SPECIAL_ACCESS(R.string.settings_group_special_access, APPS),
        SECURITY(R.string.settings_group_security),
        ACCESSIBILITY(R.string.settings_group_accessibility),
        LANGUAGE(R.string.settings_group_language),
        CALLS(R.string.settings_group_calls),
        SYSTEM(R.string.settings_group_system)
    }

    /**
     * [id] is stored in magic words and gestures; never change it. [keywords] are extra English
     * search terms, next to the title in the app's language. [feature] is the hardware it needs.
     */
    data class Screen(
        val id: String,
        val group: Group,
        @param:StringRes val title: Int,
        val action: String,
        val keywords: String,
        val feature: String? = null
    )

    const val DEVELOPER_OPTIONS = "developer"
    const val HOME = "settings_home"

    val all: List<Screen> by lazy {
        listOf(
            Screen("wifi", Group.NETWORK, R.string.settings_screen_wifi, Settings.ACTION_WIFI_SETTINGS, "wlan internet network router", PackageManager.FEATURE_WIFI),
            Screen("saved_wifi", Group.NETWORK, R.string.settings_screen_saved_wifi, "android.settings.WIFI_SAVED_NETWORK_SETTINGS", "wlan known password", PackageManager.FEATURE_WIFI),
            Screen("hotspot", Group.NETWORK, R.string.settings_screen_hotspot, "android.settings.TETHER_SETTINGS", "tether share internet personal hotspot usb"),
            Screen("mobile_network", Group.NETWORK, R.string.settings_screen_mobile_network, Settings.ACTION_NETWORK_OPERATOR_SETTINGS, "4g 5g lte cellular data roaming carrier apn mms", PackageManager.FEATURE_TELEPHONY),
            Screen("sims", Group.NETWORK, R.string.settings_screen_sims, Settings.ACTION_MANAGE_ALL_SIM_PROFILES_SETTINGS, "esim dual sim carrier", PackageManager.FEATURE_TELEPHONY),
            Screen("data_usage", Group.NETWORK, R.string.settings_screen_data_usage, Settings.ACTION_DATA_USAGE_SETTINGS, "mobile data limit warning cycle"),
            Screen("data_saver", Group.NETWORK, R.string.settings_screen_data_saver, "android.settings.DATA_SAVER_SETTINGS", "background data restrict"),
            Screen("wifi_calling", Group.NETWORK, R.string.settings_screen_wifi_calling, "android.settings.WIFI_CALLING_SETTINGS", "vowifi call", PackageManager.FEATURE_TELEPHONY),
            Screen("airplane", Group.NETWORK, R.string.settings_screen_airplane, Settings.ACTION_AIRPLANE_MODE_SETTINGS, "flight aeroplane offline"),
            Screen("vpn", Group.NETWORK, R.string.settings_screen_vpn, Settings.ACTION_VPN_SETTINGS, "private network proxy"),
            Screen("network", Group.NETWORK, R.string.settings_screen_network, Settings.ACTION_WIRELESS_SETTINGS, "internet wireless connections"),
            Screen("bluetooth", Group.DEVICES, R.string.settings_screen_bluetooth, Settings.ACTION_BLUETOOTH_SETTINGS, "earbuds headphones pair watch car speaker", PackageManager.FEATURE_BLUETOOTH),
            Screen("nfc", Group.DEVICES, R.string.settings_screen_nfc, Settings.ACTION_NFC_SETTINGS, "tap near field tag", PackageManager.FEATURE_NFC),
            Screen("tap_to_pay", Group.DEVICES, R.string.settings_screen_tap_to_pay, Settings.ACTION_NFC_PAYMENT_SETTINGS, "tap to pay wallet gpay google pay", PackageManager.FEATURE_NFC_HOST_CARD_EMULATION),
            Screen("cast", Group.DEVICES, R.string.settings_screen_cast, Settings.ACTION_CAST_SETTINGS, "screen mirroring smart view miracast tv wireless display"),
            Screen("printing", Group.DEVICES, R.string.settings_screen_printing, Settings.ACTION_PRINT_SETTINGS, "printer", PackageManager.FEATURE_PRINTING),
            Screen("display", Group.DISPLAY, R.string.settings_screen_display, Settings.ACTION_DISPLAY_SETTINGS, "brightness screen resolution refresh rate"),
            Screen("dark_theme", Group.DISPLAY, R.string.settings_screen_dark_theme, "android.settings.DARK_THEME_SETTINGS", "dark mode night black"),
            Screen("night_light", Group.DISPLAY, R.string.settings_screen_night_light, Settings.ACTION_NIGHT_DISPLAY_SETTINGS, "blue light eye comfort eye care warm"),
            Screen("text_size", Group.DISPLAY, R.string.settings_screen_text_size, "android.settings.TEXT_READING_SETTINGS", "font zoom bold large"),
            Screen("screen_timeout", Group.DISPLAY, R.string.settings_screen_screen_timeout, "android.settings.SCREEN_TIMEOUT_SETTINGS", "sleep auto lock"),
            Screen("adaptive_brightness", Group.DISPLAY, R.string.settings_screen_adaptive_brightness, "android.settings.ADAPTIVE_BRIGHTNESS_SETTINGS", "auto brightness"),
            Screen("extra_dim", Group.DISPLAY, R.string.settings_screen_extra_dim, "android.settings.REDUCE_BRIGHT_COLORS_SETTINGS", "reduce bright colors dimmer"),
            Screen("auto_rotate", Group.DISPLAY, R.string.settings_screen_auto_rotate, Settings.ACTION_AUTO_ROTATE_SETTINGS, "rotation landscape portrait"),
            Screen("lock_screen", Group.DISPLAY, R.string.settings_screen_lock_screen, "android.settings.LOCK_SCREEN_SETTINGS", "always on display aod clock"),
            Screen("screen_saver", Group.DISPLAY, R.string.settings_screen_screen_saver, Settings.ACTION_DREAM_SETTINGS, "daydream dock"),
            Screen("sound", Group.SOUND, R.string.settings_screen_sound, Settings.ACTION_SOUND_SETTINGS, "ringtone volume haptics alarm media"),
            Screen("dnd", Group.SOUND, R.string.settings_screen_dnd, Settings.ACTION_ZEN_MODE_PRIORITY_SETTINGS, "dnd silent focus modes quiet priority"),
            Screen("notifications", Group.SOUND, R.string.settings_screen_notifications, "android.settings.NOTIFICATION_SETTINGS", "alerts bubbles"),
            Screen("app_notifications", Group.SOUND, R.string.settings_screen_app_notifications, Settings.ACTION_ALL_APPS_NOTIFICATION_SETTINGS, "alerts block"),
            Screen("notification_history", Group.SOUND, R.string.settings_screen_notification_history, "android.settings.NOTIFICATION_HISTORY", "dismissed recent"),
            Screen("battery", Group.BATTERY, R.string.settings_screen_battery, Intent.ACTION_POWER_USAGE_SUMMARY, "power usage charge percentage"),
            Screen("battery_saver", Group.BATTERY, R.string.settings_screen_battery_saver, Settings.ACTION_BATTERY_SAVER_SETTINGS, "low power mode"),
            Screen("battery_optimization", Group.BATTERY, R.string.settings_screen_battery_optimization, Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS, "doze background unrestricted optimisation"),
            Screen("storage", Group.BATTERY, R.string.settings_screen_storage, Settings.ACTION_INTERNAL_STORAGE_SETTINGS, "space memory sd card clean free up"),
            Screen("all_apps", Group.APPS, R.string.settings_screen_all_apps, Settings.ACTION_MANAGE_ALL_APPLICATIONS_SETTINGS, "manage application uninstall force stop"),
            Screen("default_apps", Group.APPS, R.string.settings_screen_default_apps, Settings.ACTION_MANAGE_DEFAULT_APPS_SETTINGS, "browser dialer phone sms"),
            Screen("home_app", Group.APPS, R.string.settings_screen_home_app, Settings.ACTION_HOME_SETTINGS, "launcher home screen default"),
            Screen("assistant_app", Group.APPS, R.string.settings_screen_assistant_app, Settings.ACTION_VOICE_INPUT_SETTINGS, "assist gesture voice default"),
            Screen("notification_access", Group.SPECIAL_ACCESS, R.string.settings_screen_notification_access, Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS, "listener read"),
            Screen("usage_access", Group.SPECIAL_ACCESS, R.string.settings_screen_usage_access, Settings.ACTION_USAGE_ACCESS_SETTINGS, "screen time stats"),
            Screen("overlay", Group.SPECIAL_ACCESS, R.string.settings_screen_overlay, Settings.ACTION_MANAGE_OVERLAY_PERMISSION, "draw over floating window bubble"),
            Screen("write_settings", Group.SPECIAL_ACCESS, R.string.settings_screen_write_settings, Settings.ACTION_MANAGE_WRITE_SETTINGS, "change write"),
            Screen("all_files", Group.SPECIAL_ACCESS, R.string.settings_screen_all_files, Settings.ACTION_MANAGE_ALL_FILES_ACCESS_PERMISSION, "storage manager"),
            Screen("unknown_apps", Group.SPECIAL_ACCESS, R.string.settings_screen_unknown_apps, Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, "apk sideload sources"),
            Screen("dnd_access", Group.SPECIAL_ACCESS, R.string.settings_screen_dnd_access, Settings.ACTION_NOTIFICATION_POLICY_ACCESS_SETTINGS, "dnd policy"),
            Screen("exact_alarms", Group.SPECIAL_ACCESS, R.string.settings_screen_exact_alarms, Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM, "exact schedule"),
            Screen("media_management", Group.SPECIAL_ACCESS, R.string.settings_screen_media_management, Settings.ACTION_REQUEST_MANAGE_MEDIA, "photos videos"),
            Screen("security", Group.SECURITY, R.string.settings_screen_security, Settings.ACTION_SECURITY_SETTINGS, "password pin pattern lock find device encryption"),
            Screen("privacy", Group.SECURITY, R.string.settings_screen_privacy, Settings.ACTION_PRIVACY_SETTINGS, "permission camera microphone"),
            Screen("fingerprint", Group.SECURITY, R.string.settings_screen_fingerprint, "android.settings.FINGERPRINT_SETTINGS", "touch id unlock biometric", PackageManager.FEATURE_FINGERPRINT),
            Screen("face", Group.SECURITY, R.string.settings_screen_face, "android.settings.FACE_SETTINGS", "face id biometric", PackageManager.FEATURE_FACE),
            Screen("location", Group.SECURITY, R.string.settings_screen_location, Settings.ACTION_LOCATION_SOURCE_SETTINGS, "gps position"),
            Screen("accounts", Group.SECURITY, R.string.settings_screen_accounts, Settings.ACTION_SYNC_SETTINGS, "google sync passwords passkeys"),
            Screen("add_account", Group.SECURITY, R.string.settings_screen_add_account, Settings.ACTION_ADD_ACCOUNT, "google sign in"),
            Screen("accessibility", Group.ACCESSIBILITY, R.string.settings_screen_accessibility, Settings.ACTION_ACCESSIBILITY_SETTINGS, "talkback a11y magnifier"),
            Screen("captions", Group.ACCESSIBILITY, R.string.settings_screen_captions, Settings.ACTION_CAPTIONING_SETTINGS, "subtitles cc"),
            Screen("color_correction", Group.ACCESSIBILITY, R.string.settings_screen_color_correction, "com.android.settings.ACCESSIBILITY_COLOR_SPACE_SETTINGS", "colour blind daltonizer grayscale"),
            Screen("color_inversion", Group.ACCESSIBILITY, R.string.settings_screen_color_inversion, "android.settings.COLOR_INVERSION_SETTINGS", "colour invert negative"),
            Screen("hearing_devices", Group.ACCESSIBILITY, R.string.settings_screen_hearing_devices, "android.settings.HEARING_DEVICES_SETTINGS", "hearing aid"),
            Screen("text_to_speech", Group.ACCESSIBILITY, R.string.settings_screen_text_to_speech, "com.android.settings.TTS_SETTINGS", "tts voice read aloud"),
            Screen("one_handed", Group.ACCESSIBILITY, R.string.settings_screen_one_handed, "android.settings.action.ONE_HANDED_SETTINGS", "reachability"),
            Screen("languages", Group.LANGUAGE, R.string.settings_screen_languages, Settings.ACTION_LOCALE_SETTINGS, "locale region translate"),
            Screen("keyboards", Group.LANGUAGE, R.string.settings_screen_keyboards, Settings.ACTION_INPUT_METHOD_SETTINGS, "gboard input method typing physical external hardware"),
            Screen("dictionary", Group.LANGUAGE, R.string.settings_screen_dictionary, Settings.ACTION_USER_DICTIONARY_SETTINGS, "words spelling"),
            Screen("regional", Group.LANGUAGE, R.string.settings_screen_regional, Settings.ACTION_REGIONAL_PREFERENCES_SETTINGS, "temperature unit first day of week"),
            Screen("date_time", Group.LANGUAGE, R.string.settings_screen_date_time, Settings.ACTION_DATE_SETTINGS, "clock time zone 24 hour"),
            Screen("call_settings", Group.CALLS, R.string.settings_screen_call_settings, TelecomManager.ACTION_SHOW_CALL_SETTINGS, "phone forwarding waiting", PackageManager.FEATURE_TELEPHONY_CALLING),
            Screen("calling_accounts", Group.CALLS, R.string.settings_screen_calling_accounts, TelecomManager.ACTION_CHANGE_PHONE_ACCOUNTS, "sip sim default", PackageManager.FEATURE_TELEPHONY_CALLING),
            Screen("quick_replies", Group.CALLS, R.string.settings_screen_quick_replies, TelecomManager.ACTION_SHOW_RESPOND_VIA_SMS_SETTINGS, "respond reject message", PackageManager.FEATURE_TELEPHONY_CALLING),
            Screen("voicemail", Group.CALLS, R.string.settings_screen_voicemail, TelephonyManager.ACTION_CONFIGURE_VOICEMAIL, "answering machine", PackageManager.FEATURE_TELEPHONY_CALLING),
            Screen("about_phone", Group.SYSTEM, R.string.settings_screen_about_phone, Settings.ACTION_DEVICE_INFO_SETTINGS, "model imei build number android version"),
            Screen("system_update", Group.SYSTEM, R.string.settings_screen_system_update, "android.settings.SYSTEM_UPDATE_SETTINGS", "ota software upgrade"),
            Screen("navigation", Group.SYSTEM, R.string.settings_screen_navigation, "com.android.settings.NAVIGATION_MODE_SETTINGS", "gestures back button three button"),
            Screen("users", Group.SYSTEM, R.string.settings_screen_users, "android.settings.USER_SETTINGS", "guest switch profile"),
            Screen("developer", Group.SYSTEM, R.string.settings_screen_developer, Settings.ACTION_APPLICATION_DEVELOPMENT_SETTINGS, "usb debugging adb dev mode animation"),
            Screen("webview", Group.SYSTEM, R.string.settings_screen_webview, Settings.ACTION_WEBVIEW_SETTINGS, "chrome browser engine"),
            Screen("settings_home", Group.SYSTEM, R.string.settings_screen_settings_home, Settings.ACTION_SETTINGS, "main all")
        )
    }

    private val byId: Map<String, Screen> by lazy { all.associateBy { it.id } }

    fun find(id: String): Screen? = byId[id]
}
