package com.joyal.swyplauncher.ui.targets

import android.webkit.MimeTypeMap
import androidx.annotation.StringRes
import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import com.joyal.swyplauncher.R
import com.joyal.swyplauncher.domain.model.ContactAction
import com.joyal.swyplauncher.domain.model.LaunchTarget
import com.joyal.swyplauncher.domain.model.TargetProblem
import com.joyal.swyplauncher.domain.model.TargetProblem.Kind
import com.joyal.swyplauncher.util.LinkParser
import com.joyal.swyplauncher.util.SettingsScreens
import java.util.Locale

/** "PDF" for "Tickets.pdf", whatever the user calls it; empty when its type is unknown. */
val LaunchTarget.File.extension: String
    get() = (fileName.ifEmpty { name }.substringAfterLast('.', "").takeIf { it.length in 1..5 && it.all(Char::isLetterOrDigit) }
        ?: MimeTypeMap.getSingleton().getExtensionFromMimeType(mimeType))?.uppercase(Locale.ROOT).orEmpty()

/** What it is called when the user gives it no name; null for the kinds that can't be renamed. */
private val LaunchTarget.defaultName: String?
    get() = when (this) {
        is LaunchTarget.Link -> LinkParser.suggestName(uri)
        is LaunchTarget.Contact -> number
        is LaunchTarget.File -> fileName.ifBlank { extension.ifEmpty { "File" } }
        else -> null
    }

/** Without spaces around its name, and never without a name. */
fun LaunchTarget.withTidyName(): LaunchTarget {
    val default = defaultName ?: return this
    return when (this) {
        is LaunchTarget.Link -> copy(name = name.trim().ifEmpty { default })
        is LaunchTarget.Contact -> copy(name = name.trim().ifEmpty { default })
        is LaunchTarget.File -> copy(name = name.trim().ifEmpty { default })
        else -> this
    }
}

@get:StringRes
val ContactAction.label: Int
    get() = when (this) {
        ContactAction.CALL -> R.string.contact_call
        ContactAction.MESSAGE -> R.string.contact_message
        ContactAction.WHATSAPP -> R.string.contact_whatsapp
        ContactAction.WHATSAPP_BUSINESS -> R.string.contact_whatsapp_business
        ContactAction.TELEGRAM -> R.string.contact_telegram
    }

/** What a target is called under its icon. */
@Composable
fun targetTitle(target: LaunchTarget): String = when (target) {
    is LaunchTarget.App -> target.label.ifBlank { stringResource(R.string.target_app_gone) }
    is LaunchTarget.Shortcut -> target.label.ifBlank { stringResource(R.string.target_shortcut) }
    // A name can be empty, or have spaces around it, only while it is being typed
    is LaunchTarget.Link -> target.name.trim().ifEmpty { target.defaultName.orEmpty() }
    is LaunchTarget.Settings -> stringResource(SettingsScreens.find(target.id)?.title ?: R.string.target_settings)
    is LaunchTarget.Contact -> target.name.trim().ifEmpty { target.defaultName.orEmpty() }
    is LaunchTarget.File -> target.name.trim().ifEmpty { target.defaultName.orEmpty() }
    is LaunchTarget.Unknown -> stringResource(R.string.target_unknown)
}

/** The small line under [targetTitle]: what kind of thing it is, or what it does. */
@Composable
fun targetSubtitle(target: LaunchTarget): String = when (target) {
    is LaunchTarget.App -> ""
    is LaunchTarget.Shortcut -> target.appLabel
    is LaunchTarget.Link -> (if (target.isWeb) LinkParser.hostOf(target.uri) else target.handlerLabel)
        // Not when it is the name already
        ?.takeIf { it.removePrefix("www.") != target.name } ?: stringResource(R.string.target_link)
    is LaunchTarget.Settings -> stringResource(R.string.target_settings)
    is LaunchTarget.Contact -> stringResource(target.action.label)
    is LaunchTarget.File -> target.extension.ifEmpty { stringResource(R.string.target_file) }
    is LaunchTarget.Unknown -> ""
}

/** What to do about a [TargetProblem]. */
enum class TargetFix { GET_APP, APP_INFO, APP_SETTINGS, ABOUT_PHONE, FIND_BROWSER, FIND_VIEWER, CHANGE, RETRY }

val TargetProblem.fix: TargetFix
    get() = when (kind) {
        Kind.APP_MISSING, Kind.LINK_APP_MISSING, Kind.MESSENGER_MISSING -> TargetFix.GET_APP
        Kind.APP_DISABLED -> TargetFix.APP_INFO
        Kind.SHORTCUTS_OFF -> TargetFix.APP_SETTINGS
        Kind.DEVELOPER_OPTIONS_OFF -> TargetFix.ABOUT_PHONE
        Kind.NO_BROWSER -> TargetFix.FIND_BROWSER
        Kind.NO_APP_FOR_FILE -> TargetFix.FIND_VIEWER
        Kind.STORAGE_REMOVED, Kind.FAILED -> TargetFix.RETRY
        Kind.SHORTCUT_MISSING, Kind.LINK_NO_APP, Kind.SCREEN_MISSING, Kind.SCREEN_BLOCKED,
        Kind.NO_DIALER, Kind.NO_MESSAGES_APP,
        Kind.FILE_MISSING, Kind.FILE_ACCESS_LOST, Kind.FILE_SOURCE_MISSING -> TargetFix.CHANGE
    }

/** What happened, how to get past it, and the name of the button that does it. */
class ProblemText(val title: String, val help: String, val action: String)

@Composable
fun problemText(target: LaunchTarget, problem: TargetProblem): ProblemText {
    val name = targetTitle(target)
    val app = when {
        problem.subject != null -> problem.subject
        target is LaunchTarget.Contact -> stringResource(target.action.label)
        else -> stringResource(R.string.problem_this_app)
    }
    return when (problem.kind) {
        Kind.APP_MISSING -> text(
            stringResource(R.string.problem_app_missing, app), R.string.problem_app_missing_help, R.string.fix_get_app
        )
        Kind.LINK_APP_MISSING -> text(
            stringResource(R.string.problem_app_missing, app), R.string.problem_link_app_missing_help, R.string.fix_get_app
        )
        Kind.MESSENGER_MISSING -> text(
            stringResource(R.string.problem_app_missing, app), R.string.problem_messenger_missing_help, R.string.fix_get_app
        )
        Kind.APP_DISABLED -> text(
            stringResource(R.string.problem_app_disabled, app), R.string.problem_app_disabled_help, R.string.fix_app_info
        )
        Kind.SHORTCUT_MISSING -> text(
            stringResource(R.string.problem_shortcut_missing, app),
            R.string.problem_shortcut_missing_help, R.string.fix_choose_another
        )
        Kind.SHORTCUTS_OFF -> text(
            stringResource(R.string.problem_shortcuts_off), R.string.problem_shortcuts_off_help, R.string.fix_open_settings
        )
        Kind.LINK_NO_APP -> text(
            stringResource(R.string.problem_link_no_app), R.string.problem_link_no_app_help, R.string.fix_edit_link
        )
        Kind.NO_BROWSER -> text(
            stringResource(R.string.problem_no_browser), R.string.problem_no_browser_help, R.string.fix_get_browser
        )
        Kind.SCREEN_MISSING -> text(
            stringResource(R.string.problem_screen_missing), R.string.problem_screen_missing_help, R.string.fix_choose_another
        )
        Kind.SCREEN_BLOCKED -> text(
            stringResource(R.string.problem_screen_blocked, name),
            R.string.problem_screen_blocked_help, R.string.fix_choose_another
        )
        Kind.DEVELOPER_OPTIONS_OFF -> text(
            stringResource(R.string.problem_developer_off), R.string.problem_developer_off_help, R.string.fix_about_phone
        )
        Kind.NO_DIALER -> text(
            stringResource(R.string.problem_no_dialer), R.string.problem_contact_help, R.string.fix_change_contact
        )
        Kind.NO_MESSAGES_APP -> text(
            stringResource(R.string.problem_no_messages), R.string.problem_contact_help, R.string.fix_change_contact
        )
        Kind.FILE_MISSING -> text(
            stringResource(R.string.problem_file_missing), R.string.problem_file_missing_help, R.string.fix_choose_file
        )
        Kind.FILE_ACCESS_LOST -> text(
            stringResource(R.string.problem_file_access), R.string.problem_file_access_help, R.string.fix_choose_file
        )
        Kind.FILE_SOURCE_MISSING -> text(
            stringResource(R.string.problem_file_source), R.string.problem_file_source_help, R.string.fix_choose_file
        )
        Kind.STORAGE_REMOVED -> text(
            stringResource(R.string.problem_storage), R.string.problem_storage_help, R.string.fix_try_again
        )
        Kind.NO_APP_FOR_FILE -> text(
            stringResource(R.string.problem_no_viewer), R.string.problem_no_viewer_help, R.string.fix_find_app
        )
        Kind.FAILED -> text(
            stringResource(R.string.problem_failed, name), R.string.problem_failed_help, R.string.fix_try_again
        )
    }
}

@Composable
private fun text(title: String, @StringRes help: Int, @StringRes action: Int) =
    ProblemText(title, stringResource(help), stringResource(action))
