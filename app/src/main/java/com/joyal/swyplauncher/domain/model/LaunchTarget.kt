package com.joyal.swyplauncher.domain.model

/**
 * Something a magic word or a gesture shows and opens. Each kind keeps the name it had when it was
 * picked, so that it can still be named once the app, file or shortcut behind it is gone.
 *
 * A new kind needs: a class here, its fields in LaunchTargetCodec, a branch in
 * LaunchTargetRepository (check + launch), and its look in TargetIcon / TargetText.
 */
sealed interface LaunchTarget {

    /** The same for two targets that open the same thing; unique within a magic word or gesture. */
    val key: String

    /** [id] is [AppInfo.getIdentifier]. */
    data class App(val id: String, val label: String = "") : LaunchTarget {
        override val key get() = "app:$id"
        val packageName: String get() = id.substringBefore('/')
    }

    /** [id] is [ShortcutSearchItem.identifier]. */
    data class Shortcut(
        val id: String,
        val label: String = "",
        val appLabel: String = ""
    ) : LaunchTarget {
        override val key get() = "shortcut:$id"
        val packageName: String get() = id.substringBefore('/')
        fun toSearchItem() = ShortcutSearchItem(id.substringAfter('/'), packageName, label, appLabel)
    }

    /**
     * A web or deep link. [handlerPackage] is the app that opened it when it was added (null for a
     * browser, or when several apps could), so an app link can say which app it is missing.
     */
    data class Link(
        val uri: String,
        val name: String,
        val handlerPackage: String? = null,
        val handlerLabel: String? = null
    ) : LaunchTarget {
        override val key get() = "link:$uri"
        val scheme: String get() = uri.substringBefore(':').lowercase()
        val isWeb: Boolean get() = scheme == "http" || scheme == "https"
    }

    /** A system settings screen: [id] is a [com.joyal.swyplauncher.util.SettingsScreens] entry. */
    data class Settings(val id: String) : LaunchTarget {
        override val key get() = "settings:$id"
    }

    /**
     * One way to reach a person. The name and number are copies: without the contacts permission
     * the contact can't be read again later. [e164] is the full international number, which the
     * messengers need.
     */
    data class Contact(
        val name: String,
        val number: String,
        val e164: String?,
        val action: ContactAction
    ) : LaunchTarget {
        override val key get() = "contact:${action.id}:${e164 ?: number}"
    }

    /** [name] is what the user calls it, [fileName] what the file itself is called (empty if unknown). */
    data class File(
        val uri: String,
        val name: String,
        val mimeType: String?,
        val fileName: String = name
    ) : LaunchTarget {
        override val key get() = "file:$uri"
    }

    /** An entry this version can't read. Never shown, but kept and written back as it was. */
    data class Unknown(val raw: String) : LaunchTarget {
        override val key get() = "unknown:$raw"
    }
}

/**
 * [id] is stored; never change it. [packages] are a messenger's app and its variants, best first.
 * Any other app that opens [clientLink] is one of its unofficial clients, and does just as well.
 */
enum class ContactAction(
    val id: String,
    val packages: List<String> = emptyList(),
    val clientLink: String? = null
) {
    CALL("call"),
    MESSAGE("message"),
    WHATSAPP("whatsapp", listOf("com.whatsapp")),
    WHATSAPP_BUSINESS("whatsapp_business", listOf("com.whatsapp.w4b")),

    // Google Play, telegram.org, beta, and Telegram X. There are too many others to list (Plus
    // Messenger, Nagram, Forkgram…), but all of them open tg: links
    TELEGRAM(
        "telegram",
        listOf(
            "org.telegram.messenger", "org.telegram.messenger.web",
            "org.telegram.messenger.beta", "org.thunderdog.challegram"
        ),
        clientLink = "tg://resolve"
    );

    /** Opened with the full international number, unlike the dialer and the messages app. */
    val isMessenger: Boolean get() = packages.isNotEmpty()

    companion object {
        fun fromId(id: String): ContactAction? = entries.find { it.id == id }
    }
}

/** A word that shows [targets] when it is typed, said or written in the assistant. */
data class MagicWord(val word: String, val targets: List<LaunchTarget>)

/** The magic word or gesture a target belongs to. */
sealed interface TriggerRef {
    data class Word(val word: String) : TriggerRef
    data class Gesture(val id: String) : TriggerRef
}

/**
 * Why a target can't be opened right now. [subject] names what is missing where that isn't the
 * target itself; [packageName] is the app to get or turn back on.
 */
data class TargetProblem(
    val kind: Kind,
    val subject: String? = null,
    val packageName: String? = null
) {
    enum class Kind {
        APP_MISSING, APP_DISABLED,
        SHORTCUT_MISSING, SHORTCUTS_OFF,
        LINK_APP_MISSING, LINK_NO_APP, NO_BROWSER,
        SCREEN_MISSING, SCREEN_BLOCKED, DEVELOPER_OPTIONS_OFF,
        MESSENGER_MISSING, NO_DIALER, NO_MESSAGES_APP,
        FILE_MISSING, FILE_ACCESS_LOST, FILE_SOURCE_MISSING, STORAGE_REMOVED, NO_APP_FOR_FILE,
        FAILED
    }
}

/** The magic word [query] is, if any. Case doesn't matter, the same as when searching. */
fun List<MagicWord>.matching(query: String): MagicWord? {
    val word = query.trim()
    return if (word.isEmpty()) null else find { it.word.equals(word, ignoreCase = true) }
}
