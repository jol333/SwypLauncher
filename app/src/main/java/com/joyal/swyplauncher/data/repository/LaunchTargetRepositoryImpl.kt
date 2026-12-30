package com.joyal.swyplauncher.data.repository

import android.content.ActivityNotFoundException
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.pm.PackageManager.ResolveInfoFlags
import android.content.pm.ResolveInfo
import android.net.Uri
import android.os.CancellationSignal
import android.os.storage.StorageManager
import android.provider.ContactsContract.CommonDataKinds.Phone
import android.provider.DocumentsContract
import android.provider.OpenableColumns
import android.provider.Settings
import android.telephony.PhoneNumberUtils
import android.telephony.TelephonyManager
import android.webkit.MimeTypeMap
import androidx.core.net.toUri
import com.joyal.swyplauncher.domain.model.AppInfo
import com.joyal.swyplauncher.domain.model.ContactAction
import com.joyal.swyplauncher.domain.model.LaunchTarget
import com.joyal.swyplauncher.domain.model.TargetProblem
import com.joyal.swyplauncher.domain.model.TargetProblem.Kind
import com.joyal.swyplauncher.domain.repository.AppRepository
import com.joyal.swyplauncher.domain.repository.LaunchTargetRepository
import com.joyal.swyplauncher.domain.repository.LaunchTargetRepository.LinkHandler
import com.joyal.swyplauncher.domain.repository.LaunchTargetRepository.PickedContact
import com.joyal.swyplauncher.domain.repository.LaunchTargetRepository.PickedFile
import com.joyal.swyplauncher.domain.repository.PreferencesRepository
import com.joyal.swyplauncher.domain.repository.ShortcutSearchRepository
import com.joyal.swyplauncher.util.LinkParser
import com.joyal.swyplauncher.util.SettingsScreens
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.util.Locale
import java.util.UUID
import java.util.concurrent.atomic.AtomicInteger
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class LaunchTargetRepositoryImpl @Inject constructor(
    @param:ApplicationContext private val context: Context,
    private val appRepository: AppRepository,
    private val shortcutSearchRepository: ShortcutSearchRepository,
    private val preferencesRepository: PreferencesRepository
) : LaunchTargetRepository {

    private val packageManager: PackageManager get() = context.packageManager

    // Outlives the caller: provider calls that hang are abandoned, not waited for
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    override suspend fun findProblem(target: LaunchTarget): TargetProblem? = withContext(Dispatchers.IO) {
        try {
            when (target) {
                is LaunchTarget.App -> if (findApp(target) != null) null else appProblem(target.packageName, target.label)
                is LaunchTarget.Shortcut -> shortcutProblem(target)
                is LaunchTarget.Link -> linkProblem(target)
                is LaunchTarget.Settings -> settingsProblem(target)
                is LaunchTarget.Contact -> contactProblem(target)
                is LaunchTarget.File -> fileProblem(target)
                is LaunchTarget.Unknown -> null
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            null // Not known to be broken: opening it will tell
        }
    }

    override suspend fun launch(target: LaunchTarget): TargetProblem? = withContext(Dispatchers.IO) {
        try {
            when (target) {
                is LaunchTarget.App -> launchApp(target)
                is LaunchTarget.Shortcut ->
                    if (shortcutSearchRepository.launchShortcut(target.toSearchItem())) null
                    else shortcutProblem(target) ?: TargetProblem(Kind.FAILED)
                is LaunchTarget.Link -> launchLink(target)
                is LaunchTarget.Settings -> launchSettings(target)
                is LaunchTarget.Contact -> launchContact(target)
                is LaunchTarget.File -> launchFile(target)
                is LaunchTarget.Unknown -> TargetProblem(Kind.FAILED)
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            TargetProblem(Kind.FAILED)
        }
    }

    /**
     * Starts [intent] in another app. The identifier makes each start a new one to Android: opening
     * A, then B, then A again would otherwise only bring the app forward, still showing B.
     */
    private fun open(intent: Intent) = context.startActivity(
        Intent(intent).setIdentifier(UUID.randomUUID().toString()).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    )

    // --- Apps and app shortcuts ---

    override suspend fun findApp(target: LaunchTarget.App): AppInfo? {
        val apps = appRepository.getInstalledApps()
        return apps.find { it.getIdentifier() == target.id }
            ?: apps.find { it.packageName == target.packageName }
    }

    private suspend fun launchApp(target: LaunchTarget.App): TargetProblem? {
        val app = findApp(target) ?: return appProblem(target.packageName, target.label) ?: TargetProblem(Kind.FAILED)
        return if (appRepository.launchApp(app.packageName, app.activityName).isSuccess) null
        else appProblem(target.packageName, target.label) ?: TargetProblem(Kind.FAILED)
    }

    private fun appProblem(packageName: String, label: String?): TargetProblem? {
        val info = runCatching { packageManager.getApplicationInfo(packageName, 0) }.getOrNull()
        return when {
            info == null -> TargetProblem(Kind.APP_MISSING, label?.ifBlank { null }, packageName)
            !info.enabled -> TargetProblem(
                Kind.APP_DISABLED, packageManager.getApplicationLabel(info).toString(), packageName
            )
            else -> null
        }
    }

    private suspend fun shortcutProblem(target: LaunchTarget.Shortcut): TargetProblem? {
        appProblem(target.packageName, target.appLabel)?.let { return it }
        val shortcuts = shortcutSearchRepository.getAllShortcuts(forResults = true)
        return when {
            shortcuts.any { it.identifier() == target.id } -> null
            // Also switched off when the assistant role was lost
            !preferencesRepository.isShortcutSearchEnabled() -> TargetProblem(Kind.SHORTCUTS_OFF)
            // The list couldn't be read: nothing is known about this one
            shortcuts.isEmpty() -> null
            // Hidden on purpose, not broken
            target.id in preferencesRepository.getHiddenShortcuts() -> null
            preferencesRepository.getHiddenApps().any { it.substringBefore('/') == target.packageName } -> null
            else -> TargetProblem(Kind.SHORTCUT_MISSING, target.appLabel.ifBlank { null }, target.packageName)
        }
    }

    // --- Links ---

    private fun linkIntent(uri: String): Intent {
        val action = when (uri.substringBefore(':').lowercase()) {
            "tel" -> Intent.ACTION_DIAL // shows the number; never calls by itself
            "mailto", "sms", "smsto", "mms", "mmsto" -> Intent.ACTION_SENDTO
            else -> Intent.ACTION_VIEW
        }
        // The "#" of a dial code like *123# is part of the number, not the start of a fragment
        val data = if (action != Intent.ACTION_DIAL) uri.toUri()
            else Uri.fromParts("tel", Uri.decode(uri.substringAfter(':')), null)
        return Intent(action, data).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    }

    private fun linkProblem(link: LaunchTarget.Link): TargetProblem? {
        if (query(linkIntent(link.uri)).isNotEmpty()) return null
        if (link.isWeb) return TargetProblem(Kind.NO_BROWSER)
        val handler = link.handlerPackage ?: return TargetProblem(Kind.LINK_NO_APP)
        return when (val problem = appProblem(handler, link.handlerLabel)) {
            null -> TargetProblem(Kind.LINK_NO_APP)
            else -> if (problem.kind == Kind.APP_MISSING) problem.copy(kind = Kind.LINK_APP_MISSING) else problem
        }
    }

    // Starting it decides, rather than a check: only the system knows for sure what it would open
    private fun launchLink(link: LaunchTarget.Link): TargetProblem? {
        val intent = linkIntent(link.uri)
        // Where the system would ask, the app named when the link was added. Otherwise what opens
        // it is the user's choice in the phone's settings, which may have changed since.
        val handler = link.handlerPackage
        if (handler != null && defaultHandler(intent) == null &&
            runCatching { open(Intent(intent).setPackage(handler)) }.isSuccess
        ) return null
        return try {
            open(intent)
            null
        } catch (e: ActivityNotFoundException) {
            linkProblem(link) ?: TargetProblem(if (link.isWeb) Kind.NO_BROWSER else Kind.LINK_NO_APP)
        }
    }

    override suspend fun findLinkHandler(link: LinkParser.Result.Link): LinkHandler = withContext(Dispatchers.IO) {
        runCatching {
            val intent = linkIntent(link.uri)
            val handlers = query(intent).map { it.activityInfo.packageName }.distinct()
            // The app an "intent:" link names, where the system would ask
            val named = link.packageName?.takeIf { it in handlers && defaultHandler(intent) == null }
            val resolved = named ?: defaultHandler(intent)
            when {
                resolved != null && link.uri.startsWith("http") && resolved in browsers() -> LinkHandler.Browser
                resolved != null -> LinkHandler.App(resolved, labelOf(resolved) ?: resolved)
                handlers.isEmpty() -> LinkHandler.None
                link.uri.startsWith("http") && handlers.all { it in browsers() } -> LinkHandler.Browser
                else -> LinkHandler.Several
            }
        }.getOrDefault(LinkHandler.None)
    }

    /** The one app the system opens [intent] with, or null when it would ask (or has none). */
    private fun defaultHandler(intent: Intent): String? {
        val resolved = packageManager
            .resolveActivity(intent, ResolveInfoFlags.of(PackageManager.MATCH_DEFAULT_ONLY.toLong()))
            ?.activityInfo?.packageName
        // Not one of the handlers when it is the system's own "open with" chooser
        return resolved?.takeIf { name -> query(intent).any { it.activityInfo.packageName == name } }
    }

    private fun browsers(): Set<String> = packageManager.queryIntentActivities(
        Intent(Intent.ACTION_VIEW, "https://example.com".toUri()).addCategory(Intent.CATEGORY_BROWSABLE),
        ResolveInfoFlags.of(PackageManager.MATCH_ALL.toLong())
    ).mapTo(HashSet()) { it.activityInfo.packageName }

    private fun query(intent: Intent): List<ResolveInfo> = packageManager
        .queryIntentActivities(intent, ResolveInfoFlags.of(PackageManager.MATCH_DEFAULT_ONLY.toLong()))

    private fun labelOf(packageName: String): String? = runCatching {
        packageManager.getApplicationLabel(packageManager.getApplicationInfo(packageName, 0)).toString()
    }.getOrNull()

    // --- Settings screens ---

    override suspend fun availableSettingsScreens(): List<SettingsScreens.Screen> = withContext(Dispatchers.IO) {
        // Makers point several actions at one page (or at the main settings page when they have no
        // such screen); only the first of them is listed
        val home = SettingsScreens.find(SettingsScreens.HOME)?.let(::resolveSettings)
        val pages = HashSet<ComponentName>()
        SettingsScreens.all.filter { screen ->
            val page = resolveSettings(screen)
            page != null && (screen.id == SettingsScreens.HOME || page != home) && pages.add(page)
        }
    }

    /**
     * The activity that shows [screen], or null when this phone has none we may open. System apps
     * only, so no other app can step in for a settings screen.
     */
    private fun resolveSettings(screen: SettingsScreens.Screen): ComponentName? = runCatching {
        if (screen.feature != null && !packageManager.hasSystemFeature(screen.feature)) return null
        packageManager.queryIntentActivities(
            Intent(screen.action),
            ResolveInfoFlags.of((PackageManager.MATCH_DEFAULT_ONLY or PackageManager.MATCH_SYSTEM_ONLY).toLong())
        ).filter { info ->
            val permission = info.activityInfo.permission
            info.activityInfo.exported && (permission == null ||
                context.checkSelfPermission(permission) == PackageManager.PERMISSION_GRANTED)
        }.maxByOrNull { it.priority }?.activityInfo?.let { ComponentName(it.packageName, it.name) }
    }.getOrNull()

    // The page still resolves when they are off; it would only show a toast and close
    override fun isDeveloperOptionsEnabled(): Boolean = runCatching {
        Settings.Global.getInt(context.contentResolver, Settings.Global.DEVELOPMENT_SETTINGS_ENABLED, 0) != 0
    }.getOrDefault(true)

    private fun settingsProblem(target: LaunchTarget.Settings): TargetProblem? {
        val screen = SettingsScreens.find(target.id)
        return when {
            screen == null || resolveSettings(screen) == null -> TargetProblem(Kind.SCREEN_MISSING)
            screen.id == SettingsScreens.DEVELOPER_OPTIONS && !isDeveloperOptionsEnabled() ->
                TargetProblem(Kind.DEVELOPER_OPTIONS_OFF)
            else -> null
        }
    }

    private fun launchSettings(target: LaunchTarget.Settings): TargetProblem? {
        settingsProblem(target)?.let { return it }
        val screen = SettingsScreens.find(target.id) ?: return TargetProblem(Kind.SCREEN_MISSING)
        return try {
            // Resolved again on every launch: the component changes between Android versions
            context.startActivity(
                // Cleared, or a Settings app still open on another page just comes forward on that page
                Intent(screen.action).setComponent(resolveSettings(screen))
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK)
            )
            null
        } catch (e: Exception) {
            TargetProblem(Kind.SCREEN_BLOCKED)
        }
    }

    // --- Contacts ---

    private fun isUsable(packageName: String): Boolean =
        runCatching { packageManager.getApplicationInfo(packageName, 0).enabled }.getOrDefault(false)

    /** The installed apps for a messenger: the ones it names, best first, then its unofficial clients. */
    private fun messengerApps(action: ContactAction): List<String> {
        val clients = action.clientLink?.let { query(linkIntent(it)) }.orEmpty().map { it.activityInfo.packageName }
        return (action.packages.filter(::isUsable) + clients).distinct()
    }

    /**
     * The app to open a messenger with: the user's default for its links, else the best one it
     * names. Null when only the user can tell (several unofficial clients): the system then asks.
     */
    private fun messengerFor(action: ContactAction): String? =
        action.clientLink?.let { defaultHandler(linkIntent(it)) } ?: action.packages.firstOrNull(::isUsable)

    override suspend fun findMessenger(action: ContactAction): String? = withContext(Dispatchers.IO) {
        runCatching { messengerFor(action) }.getOrNull()
    }

    /** The intents to try for [contact], best first. */
    private fun contactIntents(contact: LaunchTarget.Contact): List<Intent> {
        val digits = contact.e164.orEmpty().filter { it.isDigit() }
        val packageName = messengerFor(contact.action)
        fun view(uri: String) = Intent(Intent.ACTION_VIEW, uri.toUri()).setPackage(packageName)
        return when (contact.action) {
            // fromParts escapes the "#" of numbers like *123#
            ContactAction.CALL -> listOf(Intent(Intent.ACTION_DIAL, Uri.fromParts("tel", contact.number, null)))
            ContactAction.MESSAGE -> listOf(messageIntent(contact))
            ContactAction.WHATSAPP, ContactAction.WHATSAPP_BUSINESS ->
                listOf(view("https://wa.me/$digits"), view("whatsapp://send?phone=$digits"))
            ContactAction.TELEGRAM -> listOf(view("tg://resolve?phone=$digits"))
        }
    }

    private fun messageIntent(contact: LaunchTarget.Contact): Intent {
        // Messages apps read "," and ";" as more recipients, and an extension as part of the number
        val recipient = contact.e164
            ?: PhoneNumberUtils.extractNetworkPortion(contact.number.toDialableDigits()).orEmpty().ifEmpty { contact.number }
        return Intent(Intent.ACTION_SENDTO, Uri.fromParts("smsto", recipient, null))
    }

    private fun contactProblem(contact: LaunchTarget.Contact): TargetProblem? {
        val action = contact.action
        if (action.isMessenger) {
            val packages = action.packages
            return when {
                messengerApps(action).isNotEmpty() -> null
                else -> {
                    val disabled = packages.firstNotNullOfOrNull { pkg ->
                        appProblem(pkg, null)?.takeIf { it.kind == Kind.APP_DISABLED }
                    }
                    disabled ?: TargetProblem(Kind.MESSENGER_MISSING, packageName = packages.first())
                }
            }
        }
        if (contactIntents(contact).any { query(it).isNotEmpty() }) return null
        return TargetProblem(if (action == ContactAction.CALL) Kind.NO_DIALER else Kind.NO_MESSAGES_APP)
    }

    private fun launchContact(contact: LaunchTarget.Contact): TargetProblem? {
        // Without its app, a messenger's https link would open in a browser instead
        if (contact.action.isMessenger) contactProblem(contact)?.let { return it }
        for (intent in contactIntents(contact)) {
            if (runCatching { open(intent) }.isSuccess) return null
        }
        return contactProblem(contact) ?: TargetProblem(Kind.FAILED)
    }

    override suspend fun availableContactActions(): List<ContactAction> = withContext(Dispatchers.IO) {
        ContactAction.entries.filter { action ->
            runCatching {
                if (action.isMessenger) messengerApps(action).isNotEmpty()
                else contactIntents(LaunchTarget.Contact("", "123", null, action)).any { query(it).isNotEmpty() }
            }.getOrDefault(false)
        }
    }

    // The picker grants access to this one row, for as long as the activity that asked is alive
    override suspend fun readPickedContact(uri: Uri): PickedContact? = withContext(Dispatchers.IO) {
        runCatching {
            context.contentResolver.query(uri, null, null, null, null)?.use { cursor ->
                if (!cursor.moveToFirst()) return@use null
                fun column(name: String) = cursor.getColumnIndex(name).takeIf { it >= 0 }
                    ?.let(cursor::getString)?.trim()?.ifEmpty { null }
                val number = column(Phone.NUMBER) ?: return@use null
                PickedContact(
                    name = column(Phone.DISPLAY_NAME_PRIMARY) ?: number,
                    number = number,
                    e164 = column(Phone.NORMALIZED_NUMBER)?.takeIf { it.startsWith("+") }
                        ?: toInternationalNumber(number)
                )
            }
        }.getOrNull()
    }

    override suspend fun toInternationalNumber(number: String): String? = withContext(Dispatchers.IO) {
        runCatching {
            val dialable = number.toDialableDigits()
            PhoneNumberUtils.formatNumberToE164(dialable, homeCountry())
                // Null for ranges the phone doesn't know (yet), even when written out in full
                ?: LinkParser.asFullNumber(dialable)
        }.getOrNull()
    }

    /** Without its extension, and with the letters of numbers like 1-800-FLOWERS as digits. */
    private fun String.toDialableDigits(): String =
        PhoneNumberUtils.convertKeypadLettersToDigits(LinkParser.withoutExtension(this))

    // The SIM's country, not the network's: a trip abroad must not change whose number this is
    private fun homeCountry(): String {
        val telephony = context.getSystemService(TelephonyManager::class.java)
        return runCatching { telephony?.simCountryIso }.getOrNull()?.ifEmpty { null }?.uppercase(Locale.ROOT)
            ?: runCatching { telephony?.networkCountryIso }.getOrNull()?.ifEmpty { null }?.uppercase(Locale.ROOT)
            ?: Locale.getDefault().country
    }

    // --- Files ---

    override suspend fun keepPickedFile(uri: Uri): PickedFile = withContext(Dispatchers.IO) {
        // From the picker's work or private tab ("10@authority"): can't be checked or opened later
        if (uri.userInfo != null) return@withContext PickedFile.NoLastingAccess
        val resolver = context.contentResolver
        val name = findFileName(uri) ?: uri.lastPathSegment?.substringAfterLast('/')?.ifEmpty { null } ?: "File"
        val extension = name.substringAfterLast('.', "").lowercase(Locale.ROOT)
        val mimeType = runCatching { resolver.getType(uri) }.getOrNull()
            ?.takeUnless { it == "application/octet-stream" }
            ?: MimeTypeMap.getSingleton().getMimeTypeFromExtension(extension)

        // The installer only accepts apps that declare the permission to install others
        if (mimeType == "application/vnd.android.package-archive" || extension in INSTALLER_EXTENSIONS) {
            return@withContext PickedFile.Installer
        }
        try {
            resolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION)
            PickedFile.Kept(LaunchTarget.File(uri.toString(), name, mimeType))
        } catch (e: Exception) {
            PickedFile.NoLastingAccess
        }
    }

    override suspend fun findFileName(uri: Uri): String? = withContext(Dispatchers.IO) {
        runCatching {
            context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use {
                if (it.moveToFirst()) it.getString(0) else null
            }
        }.getOrNull()?.trim()?.ifEmpty { null }
    }

    private suspend fun fileProblem(target: LaunchTarget.File): TargetProblem? {
        val uri = target.uri.toUri()
        val provider = uri.authority?.let {
            runCatching { packageManager.resolveContentProvider(it, PackageManager.ComponentInfoFlags.of(0)) }.getOrNull()
        } ?: return TargetProblem(Kind.FILE_SOURCE_MISSING)
        if (context.contentResolver.persistedUriPermissions.none { it.uri == uri && it.isReadPermission }) {
            return TargetProblem(Kind.FILE_ACCESS_LOST, packageName = provider.packageName)
        }
        return if (fileExists(uri)) null
        else TargetProblem(if (isStorageRemoved(uri)) Kind.STORAGE_REMOVED else Kind.FILE_MISSING)
    }

    /** False only when the file is certainly gone: a cloud app that is slow or offline may answer nothing. */
    private suspend fun fileExists(uri: Uri): Boolean {
        val signal = CancellationSignal()
        val found = scope.async {
            val isListed = runCatching {
                context.contentResolver.query(uri, arrayOf(DocumentsContract.Document.COLUMN_DOCUMENT_ID), null, null, null, signal)
                    ?.use { it.moveToFirst() }
            }.getOrNull() == true
            // Local storage has nothing to wait for; elsewhere it may be signed out or offline
            isListed || uri.authority !in LOCAL_AUTHORITIES
        }
        return withTimeoutOrNull(FILE_CHECK_TIMEOUT_MS) { found.await() } ?: run {
            signal.cancel()
            true
        }
    }

    // Document ids of the storage provider are "volume:path"; "primary" is the phone's own storage
    private fun isStorageRemoved(uri: Uri): Boolean = runCatching {
        if (uri.authority != EXTERNAL_STORAGE_AUTHORITY) return false
        val volume = DocumentsContract.getDocumentId(uri).substringBefore(':')
        if (volume == "primary" || volume == "home") return false
        val storage = context.getSystemService(StorageManager::class.java) ?: return false
        storage.storageVolumes.none { it.uuid.equals(volume, ignoreCase = true) }
    }.getOrDefault(false)

    private suspend fun launchFile(target: LaunchTarget.File): TargetProblem? {
        // Checked first: a viewer would open anyway and show an error of its own
        fileProblem(target)?.let { return it }
        return try {
            open(
                Intent(Intent.ACTION_VIEW)
                    // With the type given, startActivity doesn't have to ask the file's app for it
                    .setDataAndType(target.uri.toUri(), target.mimeType ?: "*/*")
                    .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
            )
            null
        } catch (e: ActivityNotFoundException) {
            TargetProblem(Kind.NO_APP_FOR_FILE)
        } catch (e: SecurityException) {
            TargetProblem(Kind.FILE_ACCESS_LOST)
        }
    }

    private val edits = AtomicInteger()
    override val triggerEdits: Int get() = edits.get()

    override fun onTriggersEdited() {
        edits.incrementAndGet()
    }

    private val openEditors = AtomicInteger()

    override fun onEditorOpened() {
        openEditors.incrementAndGet()
    }

    override fun onEditorClosed() {
        if (openEditors.decrementAndGet() > 0) return
        scope.launch {
            runCatching {
                val used = (preferencesRepository.getMagicWords().flatMap { it.targets } +
                    preferencesRepository.getCustomGestures().flatMap { it.targets })
                    .filterIsInstance<LaunchTarget.File>().mapTo(HashSet()) { it.uri }
                val resolver = context.contentResolver
                // Recent ones may belong to a draft that comes back once its screen is reopened
                val recent = System.currentTimeMillis() - DRAFT_FILE_KEEP_MS
                resolver.persistedUriPermissions
                    .filter { it.uri.toString() !in used && it.persistedTime < recent }
                    .forEach { unused ->
                        // Opened again while this ran: its picked files are not saved yet
                        if (openEditors.get() > 0) return@launch
                        runCatching {
                            resolver.releasePersistableUriPermission(unused.uri, Intent.FLAG_GRANT_READ_URI_PERMISSION)
                        }
                    }
            }
        }
    }

    private companion object {
        const val FILE_CHECK_TIMEOUT_MS = 1_500L
        const val DRAFT_FILE_KEEP_MS = 7 * 24 * 60 * 60 * 1000L
        const val EXTERNAL_STORAGE_AUTHORITY = "com.android.externalstorage.documents"
        val LOCAL_AUTHORITIES = setOf(
            EXTERNAL_STORAGE_AUTHORITY,
            "com.android.providers.media.documents",
            "com.android.providers.downloads.documents"
        )
        val INSTALLER_EXTENSIONS = setOf("apk", "apks", "apkm", "xapk")
    }
}
