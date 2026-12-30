package com.joyal.swyplauncher.domain.repository

import android.net.Uri
import com.joyal.swyplauncher.domain.model.AppInfo
import com.joyal.swyplauncher.domain.model.ContactAction
import com.joyal.swyplauncher.domain.model.LaunchTarget
import com.joyal.swyplauncher.domain.model.TargetProblem
import com.joyal.swyplauncher.util.LinkParser
import com.joyal.swyplauncher.util.SettingsScreens

/**
 * Opens what magic words and gestures point to, and tells why something can't be opened. Nothing
 * here throws: every failure comes back as a [TargetProblem]. All functions switch to IO themselves.
 */
interface LaunchTargetRepository {

    /**
     * What keeps [target] from opening, or null when nothing is known to. Only certain failures are
     * reported: a slow cloud file or a screen that may turn out empty counts as fine.
     */
    suspend fun findProblem(target: LaunchTarget): TargetProblem?

    /** Opens [target]. Null once it has opened, else why it didn't. */
    suspend fun launch(target: LaunchTarget): TargetProblem?

    /**
     * The installed app [target] stands for. An app whose launcher activity was renamed by an
     * update is still found, by its package.
     */
    suspend fun findApp(target: LaunchTarget.App): AppInfo?

    /** The settings screens this phone has, in catalogue order. */
    suspend fun availableSettingsScreens(): List<SettingsScreens.Screen>

    fun isDeveloperOptionsEnabled(): Boolean

    suspend fun findLinkHandler(link: LinkParser.Result.Link): LinkHandler

    /** Reads the phone number picked in the system contact picker, or null if it can't be read. */
    suspend fun readPickedContact(uri: Uri): PickedContact?

    /** [number] in full international form ("+4915…"), or null when it lacks a country code. */
    suspend fun toInternationalNumber(number: String): String?

    /** The ways to reach a phone number that this phone has an app for. */
    suspend fun availableContactActions(): List<ContactAction>

    /**
     * The app a messenger's [action] opens. Null when there is none, when the system will ask
     * which of several to use, and for the ways that aren't messengers.
     */
    suspend fun findMessenger(action: ContactAction): String?

    /** Takes lasting access to a file picked in the system file picker. */
    suspend fun keepPickedFile(uri: Uri): PickedFile

    /**
     * While a screen that picks files is open, a picked file may not be saved anywhere yet. Access
     * to files no magic word or gesture uses is given up once the last such screen has closed,
     * some days after they were picked (an unfinished draft may still come back).
     */
    fun onEditorOpened()
    fun onEditorClosed()

    /** Counts the user's saves and deletions in the editor, for whoever opened it to notice them. */
    val triggerEdits: Int
    fun onTriggersEdited()

    /** What the file is called where it is stored; null if that can't be told now. */
    suspend fun findFileName(uri: Uri): String?

    sealed interface LinkHandler {
        data class App(val packageName: String, val label: String) : LinkHandler
        data object Browser : LinkHandler
        /** More than one app can: the system will ask. */
        data object Several : LinkHandler
        data object None : LinkHandler
    }

    data class PickedContact(val name: String, val number: String, val e164: String?)

    sealed interface PickedFile {
        data class Kept(val file: LaunchTarget.File) : PickedFile
        /** The place it is stored gives no lasting access. */
        data object NoLastingAccess : PickedFile
        /** App installers can't be opened from this app. */
        data object Installer : PickedFile
    }
}
