package app.telecloud.cloud

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.os.Handler
import android.os.Looper
import org.drinkless.tdlib.TdApi
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.util.concurrent.ConcurrentHashMap

/**
 * TeleCloud storage layout inside the user's own Telegram account.
 *
 * Design (Rafsan's final storage design):
 * - One "TeleCloud" chat folder (tab) in Telegram, where Telegram allows it.
 * - Inside it, EACH category gets its OWN separate private forum supergroup
 *   ("room"): a Photos group, a Videos group, an Audio group, a Documents
 *   group, an Others group, plus a separate All Backup group. Six groups,
 *   never one merged group.
 * - Inside each group there is exactly ONE default topic, named for the
 *   category (Photos, Videos, Audio, Documents, Others, All Backup).
 *   No other default topics are created. Each user folder becomes its
 *   own separate topic inside its matching group, next to that default.
 * - There is no folder type picker. A folder created from a category
 *   screen (Gallery/Photos, Videos, Music/Audio, Documents/Files)
 *   belongs to that category. A generic folder gets its topic in the
 *   group matching the first file uploaded into it, and that group is
 *   then fixed for the folder; later files of other types still go to
 *   the same folder topic.
 * - Manual uploads auto-sort by file type into the matching room
 *   (its default category topic). Uploading while inside a folder goes to that
 *   folder's topic instead, whatever the file type.
 * - Auto-backup collects in All Backup. Copying from All Backup into a
 *   folder copies the message (forwardMessages with sendCopy = true, so
 *   no "forwarded from" header); the original stays in All Backup.
 * - Photos and videos are always sent as documents, never as photo/video
 *   messages, so Telegram does not compress or resize them.
 *
 * All Backup form: its own forum supergroup room inside the TeleCloud
 * chat folder (not Saved Messages). Reasons: it sits next to the other
 * rooms in the folder tab, its messages can be listed/copied with the
 * same topic machinery as every other room, and it does not mix backup
 * files into the user's personal Saved Messages. Saved Messages remains
 * only the honest fallback before storage setup has run.
 *
 * Honesty rules: every callback reports the real TDLib result. A failed
 * call is a Failure with Telegram's message, never a fake success.
 * Callbacks are delivered on the main thread.
 *
 * TdApi objects are built with the default constructor + field
 * assignment where the constructor arity has changed between TDLib
 * versions, so a TDLib bump is less likely to break compilation.
 */
enum class StorageCategory(val roomTitle: String, val topicIconColor: Int) {
    PHOTOS("TeleCloud Photos", 0x6FB9F0),
    VIDEOS("TeleCloud Videos", 0xFFD67E),
    AUDIO("TeleCloud Audio", 0xCB86DB),
    DOCUMENTS("TeleCloud Documents", 0x8EEE98),
    OTHERS("TeleCloud Others", 0xFF93B2)
}

/**
 * The ONE place that decides how a TeleCloud forum group is created.
 *
 * Root fix (v0.4.9): rooms are NEVER created through the direct
 * supergroup-creation request any more. That request is the channel
 * path: on Rafsan's device it kept producing CHANNELS with no topics
 * (v0.4.3, v0.4.5, and again in v0.4.8) even though both sites used
 * the no-arg constructor with named isForum = true / isChannel =
 * false fields, exactly as the pinned TDLib scheme documents. A
 * basic group cannot be a channel, and upgrading a basic group can
 * only produce a supergroup GROUP, so creation now always goes
 * basic group -> upgrade -> forum toggle, with Telegram verification
 * after every step (see [ForumGroupCreator]). Every TeleCloud room
 * and folder group is a private forum GROUP: isChannel = false,
 * isForum = true. The unit test TeleCloudGroupCreationTest bans the
 * direct supergroup-creation request from main sources and pins
 * these values so a channel can never ship again. Pure Kotlin (no
 * TDLib/Android types) so it is JVM testable as-is.
 */
object ForumGroupCreation {
    /** Never true: TeleCloud rooms are groups, never channels. */
    const val IS_CHANNEL = false
    /** Always true: topics must work from the start. */
    const val IS_FORUM = true
    /** Forum tabs/sidebar stay off: topics list inside the group. */
    const val HAS_FORUM_TABS = false
    const val HAS_FORUM_SIDEBAR = false

    /**
     * The only creation path, in order. The direct supergroup
     * creation request is deliberately absent: it is the channel
     * path that produced channels on device.
     */
    val CREATION_STEPS = listOf(
        "CreateNewBasicGroupChat",
        "SetChatDescription",
        "UpgradeBasicGroupChatToSupergroupChat",
        "ToggleSupergroupIsForum",
        "SetChatDescription"
    )

    data class Args(
        val title: String,
        val isChannel: Boolean,
        val isForum: Boolean,
        val description: String
    )

    fun args(title: String, description: String): Args {
        check(!IS_CHANNEL && IS_FORUM) {
            "TeleCloud rooms must be forum groups (isChannel=false, isForum=true)"
        }
        return Args(title, IS_CHANNEL, IS_FORUM, description)
    }

    /** Guard cases; returns descriptions of any that fail. */
    fun selfCheck(): List<String> {
        val failures = mutableListOf<String>()
        val sample = args("TeleCloud Photos", "sample")
        if (sample.isChannel) failures.add("forum group args must have isChannel=false")
        if (!sample.isForum) failures.add("forum group args must have isForum=true")
        if (IS_CHANNEL) failures.add("IS_CHANNEL must stay false")
        if (!IS_FORUM) failures.add("IS_FORUM must stay true")
        if (HAS_FORUM_TABS) failures.add("HAS_FORUM_TABS must stay false")
        if (HAS_FORUM_SIDEBAR) failures.add("HAS_FORUM_SIDEBAR must stay false")
        if (CREATION_STEPS.firstOrNull() != "CreateNewBasicGroupChat")
            failures.add("creation must start from a basic group")
        if ("UpgradeBasicGroupChatToSupergroupChat" !in CREATION_STEPS)
            failures.add("creation must upgrade the basic group")
        if ("ToggleSupergroupIsForum" !in CREATION_STEPS)
            failures.add("creation must turn forum mode on")
        return failures
    }
}

/** TDLib service-message content types, by class name. */
internal val TELEGRAM_SERVICE_MESSAGE_TYPES = setOf(
    "MessageChatAddMembers", "MessageChatDeleteMember",
        "MessageChatChangeTitle", "MessageChatChangePhoto",
        "MessageChatDeletePhoto", "MessageChatSetTheme",
        "MessageChatSetBackground", "MessageChatJoinByLink",
        "MessageChatJoinByRequest", "MessageChatUpgradeTo",
        "MessageChatUpgradeFrom", "MessageSupergroupChatCreate",
        "MessageBasicGroupChatCreate", "MessageForumTopicCreated",
        "MessageForumTopicEdited", "MessageForumTopicIsClosedToggled",
        "MessageForumTopicIsHiddenToggled", "MessagePinMessage",
        "MessageScreenshotTaken", "MessageContactRegistered",
        "MessageWebsiteConnected", "MessageCustomServiceAction",
        "MessageGameScore", "MessagePaymentSuccessful",
        "MessagePaymentSuccessfulBot", "MessageCall",
        "MessageGroupCall", "MessageVideoChatStarted",
        "MessageVideoChatEnded", "MessageVideoChatParticipantsInvited",
        "MessageProximityAlertTriggered", "MessageSuggestProfilePhoto",
        "MessageGiveawayCreated", "MessageGiveawayCompleted",
        "MessageGiveawayWinners", "MessageBoostApply",
        "MessageChatBoost", "MessageDirectMessagePriceChanged",
        "MessagePaidMessagePriceChanged", "MessageChecklistTasksDone",
        "MessageChecklistTasksAdded"
        )

/**
 * Creates one private forum GROUP without ever touching the direct
 * supergroup-creation (channel) path. Both creation sites
 * (TelegramStorage.createRoom and TelegramClientManager.createFolder)
 * go through here, so the path cannot drift between them.
 *
 * Steps, each verified with Telegram before the next:
 * 1. CreateNewBasicGroupChat (empty userIds, title) - a basic group
 *    cannot be a channel;
 * 2. GetChat proves ChatTypeBasicGroup, then SetChatDescription
 *    writes the TeleCloud marker, so even a half-finished basic
 *    group is provably ours and a retry adopts and upgrades it
 *    instead of creating a duplicate;
 * 3. UpgradeBasicGroupChatToSupergroupChat - upgrading a basic
 *    group can only produce a supergroup GROUP; the returned chat
 *    must prove ChatTypeSupergroup with isChannel = false;
 * 4. GetSupergroup proves isChannel = false; ToggleSupergroupIsForum
 *    (isForum = true, hasForumTabs = false, hasForumSidebar = false)
 *    turns topics on when needed, then GetSupergroup re-proves
 *    isChannel = false and isForum = true;
 * 5. SetChatDescription writes the marker on the supergroup.
 * Logo, default topic and the chat-folder tab stay with the caller
 * (storage setup), exactly as before.
 *
 * Hard stop: if any step proves a CHANNEL, creation stops at once,
 * the channel is never labelled a group, and it is deleted only
 * when its history is proven to hold nothing but service messages;
 * otherwise it is kept for migration and reported exactly.
 */
class ForumGroupCreator(
    /**
     * Called synchronously the moment a chat id exists: right after
     * CreateNewBasicGroupChat returns, and again right after the
     * basic group is upgraded (the chat id changes), BEFORE the
     * forum toggle / marker / topic / logo steps. The caller
     * persists it per room key immediately, so a flood wait or a
     * killed process mid-creation resumes THIS chat on retry
     * instead of creating a new basic group every attempt (the
     * dozens-of-duplicate-All-Backup-groups bug).
     */
    private val onChatIdKnown: (Long) -> Unit = {},
    private val send: (
        TdApi.Function<*>,
        (TdApi.Object?, String?) -> Unit
    ) -> Unit
) {
    /**
     * [chat] is the chat that really exists after the attempt (null
     * when nothing was created or an empty proven channel was
     * removed). [error] is null only on a verified forum group with
     * its marker set. [verifiedForumGroup] stays true when the group
     * itself is proven and only the description marker failed, so
     * the caller may map and use it instead of duplicating it.
     */
    data class Outcome(
        val chat: TdApi.Chat?,
        val error: String?,
        val provedChannel: Boolean = false,
        val verifiedForumGroup: Boolean = false,
        val removedEmptyChannel: Boolean = false
    )

    fun create(
        title: String,
        description: String,
        callback: (Outcome) -> Unit
    ) {
        val args = ForumGroupCreation.args(title, description)
        check(!args.isChannel && args.isForum) {
            "TeleCloud groups must be forum groups, never channels"
        }
        // Named fields only, never positional: field order has
        // changed between TDLib versions before.
        val create = TdApi.CreateNewBasicGroupChat().apply {
            userIds = LongArray(0)
            this.title = args.title
            messageAutoDeleteTime = 0
        }
        send(create) { result, error ->
            val created = result as? TdApi.CreatedBasicGroupChat
            when {
                created == null || created.chatId == 0L -> callback(
                    Outcome(
                        null,
                        error ?: "Telegram did not return the new group."
                    )
                )
                else -> {
                    // Persist BEFORE any further step: from here on a
                    // retry must resume this exact chat.
                    onChatIdKnown(created.chatId)
                    send(TdApi.GetChat(created.chatId)) { chatResult, chatError ->
                    val chat = chatResult as? TdApi.Chat
                    when {
                        chat == null -> callback(
                            Outcome(
                                null,
                                chatError
                                    ?: "Telegram created the \"$title\" basic " +
                                    "group but it could not be checked. " +
                                    "TeleCloud will retry automatically and " +
                                    "reuse it instead of creating another."
                            )
                        )
                        chat.type is TdApi.ChatTypeBasicGroup ->
                            setDescription(chat, args.description) {
                                // Marker failure here is not fatal: it
                                // is written again after the upgrade.
                                upgradeToForumGroup(
                                    chat, title, args.description, callback
                                )
                            }
                        (chat.type as? TdApi.ChatTypeSupergroup)
                            ?.isChannel == true ->
                            channelStop(chat, title, callback)
                        else -> callback(
                            Outcome(
                                chat,
                                "Telegram created \"$title\" as something " +
                                    "other than a basic group, so setup " +
                                    "stopped. It was not used as a group."
                            )
                        )
                    }
                    }
                }
            }
        }
    }

    /**
     * Upgrades an existing basic group (freshly created, or adopted
     * on a retry after an interrupted creation) to a verified forum
     * group. Also accepts an already-upgraded supergroup chat and
     * just verifies/toggles it, so retries are idempotent.
     */
    fun upgradeToForumGroup(
        chat: TdApi.Chat,
        title: String,
        description: String,
        callback: (Outcome) -> Unit
    ) {
        val type = chat.type
        when {
            type is TdApi.ChatTypeBasicGroup -> {
                val upgrade =
                    TdApi.UpgradeBasicGroupChatToSupergroupChat().apply {
                        chatId = chat.id
                    }
                send(upgrade) { result, error ->
                    val upgraded = result as? TdApi.Chat
                    // The chat id changed on upgrade: persist the new
                    // id BEFORE the forum toggle/marker, so a flood
                    // wait there resumes this supergroup, not a new
                    // basic group.
                    if (upgraded != null && upgraded.id != 0L) {
                        onChatIdKnown(upgraded.id)
                    }
                    when {
                        upgraded == null -> callback(
                            Outcome(
                                chat,
                                (error ?: "Telegram did not upgrade " +
                                    "the \"$title\" group.") +
                                    " The basic group is kept and will " +
                                    "be reused and upgraded on retry, " +
                                    "not duplicated."
                            )
                        )
                        else -> verifySupergroup(
                            upgraded, title, description, callback
                        )
                    }
                }
            }
            type is TdApi.ChatTypeSupergroup && type.isChannel ->
                channelStop(chat, title, callback)
            type is TdApi.ChatTypeSupergroup ->
                verifySupergroup(chat, title, description, callback)
            else -> callback(
                Outcome(
                    chat,
                    "\"$title\" is not a group in Telegram, so topics " +
                        "cannot work in it. It was not used as a group."
                )
            )
        }
    }

    /** Proves supergroup GROUP (not channel), turns forum mode on. */
    private fun verifySupergroup(
        chat: TdApi.Chat,
        title: String,
        description: String,
        callback: (Outcome) -> Unit
    ) {
        val type = chat.type as? TdApi.ChatTypeSupergroup
        when {
            type == null -> callback(
                Outcome(
                    chat,
                    "\"$title\" is not a supergroup group in Telegram, " +
                        "so topics cannot work in it."
                )
            )
            type.isChannel -> channelStop(chat, title, callback)
            else -> {
                val get = TdApi.GetSupergroup().apply {
                    supergroupId = type.supergroupId
                }
                send(get) { result, error ->
                    val supergroup = result as? TdApi.Supergroup
                    when {
                        supergroup == null -> callback(
                            Outcome(
                                chat,
                                error ?: "Could not verify the " +
                                    "\"$title\" group with Telegram."
                            )
                        )
                        supergroup.isChannel ->
                            channelStop(chat, title, callback)
                        supergroup.isForum ->
                            finishWithMarker(
                                chat, title, description, callback
                            )
                        else -> {
                            val toggle =
                                TdApi.ToggleSupergroupIsForum().apply {
                                    supergroupId = type.supergroupId
                                    isForum = ForumGroupCreation.IS_FORUM
                                    hasForumTabs =
                                        ForumGroupCreation.HAS_FORUM_TABS
                                    hasForumSidebar =
                                        ForumGroupCreation.HAS_FORUM_SIDEBAR
                                }
                            send(toggle) { _, toggleError ->
                                if (toggleError != null) {
                                    callback(
                                        Outcome(
                                            chat,
                                            "Telegram would not turn " +
                                                "topics on for the " +
                                                "\"$title\" group: " +
                                                toggleError
                                        )
                                    )
                                } else {
                                    val recheck =
                                        TdApi.GetSupergroup().apply {
                                            supergroupId = type.supergroupId
                                        }
                                    send(recheck) { reResult, reError ->
                                        val again =
                                            reResult as? TdApi.Supergroup
                                        when {
                                            again == null -> callback(
                                                Outcome(
                                                    chat,
                                                    reError
                                                        ?: "Could not verify " +
                                                        "the \"$title\" group " +
                                                        "with Telegram."
                                                )
                                            )
                                            again.isChannel ->
                                                channelStop(
                                                    chat, title, callback
                                                )
                                            again.isForum ->
                                                finishWithMarker(
                                                    chat, title,
                                                    description, callback
                                                )
                                            else -> callback(
                                                Outcome(
                                                    chat,
                                                    "\"$title\" is a group " +
                                                        "but Telegram did " +
                                                        "not turn topics " +
                                                        "on for it."
                                                )
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    /** Group proven; write the marker, retrying once. */
    private fun finishWithMarker(
        chat: TdApi.Chat,
        title: String,
        description: String,
        callback: (Outcome) -> Unit
    ) {
        setDescription(chat, description) { firstError ->
            if (firstError == null) {
                callback(Outcome(chat, null, verifiedForumGroup = true))
            } else {
                setDescription(chat, description) { secondError ->
                    if (secondError == null) {
                        callback(
                            Outcome(chat, null, verifiedForumGroup = true)
                        )
                    } else {
                        callback(
                            Outcome(
                                chat,
                                "The \"$title\" forum group was " +
                                    "created and verified, but its " +
                                    "TeleCloud description marker could " +
                                    "not be set: $secondError",
                                verifiedForumGroup = true
                            )
                        )
                    }
                }
            }
        }
    }

    private fun setDescription(
        chat: TdApi.Chat,
        description: String,
        callback: (String?) -> Unit
    ) {
        val request = TdApi.SetChatDescription().apply {
            chatId = chat.id
            this.description = description
        }
        send(request) { _, error -> callback(error) }
    }

    /**
     * A step proved a channel: hard stop, never label it a group.
     * Deleted only when its whole history is proven to be service
     * messages only; kept for migration otherwise.
     */
    private fun channelStop(
        chat: TdApi.Chat,
        title: String,
        callback: (Outcome) -> Unit
    ) {
        // Page the WHOLE history before calling it empty: a short
        // first page is not proof (older files may still exist on
        // the server), and deleting on that guess would lose data.
        fun checkHistory(fromMessageId: Long, pagesLeft: Int) {
            send(
                TdApi.GetChatHistory(chat.id, fromMessageId, 0, 100, false)
            ) { result, _ ->
                val messages =
                    (result as? TdApi.Messages)?.messages?.toList()
                val oldest = messages?.minOfOrNull { it.id } ?: 0L
                val decision = HistoryPaging.decide(
                    messages?.size ?: 0, oldest, fromMessageId
                )
                val pageIsServiceOnly = messages != null &&
                    messages.all {
                        it.content.javaClass.simpleName in
                            TELEGRAM_SERVICE_MESSAGE_TYPES
                    }
                when {
                    pageIsServiceOnly && !decision.historyEnded &&
                        pagesLeft > 0 ->
                        checkHistory(decision.nextFromMessageId, pagesLeft - 1)
                    else -> finishChannelStop(
                        chat, title,
                        provenEmpty = pageIsServiceOnly &&
                            decision.historyEnded,
                        callback
                    )
                }
            }
        }
        checkHistory(0L, 100)
    }

    private fun finishChannelStop(
        chat: TdApi.Chat,
        title: String,
        provenEmpty: Boolean,
        callback: (Outcome) -> Unit
    ) {
            if (!provenEmpty) {
                callback(
                    Outcome(
                        chat,
                        "Telegram reports \"$title\" as a channel, not " +
                            "a group, so setup stopped before creating " +
                            "any more rooms. The channel is kept for " +
                            "migration; nothing was deleted.",
                        provedChannel = true
                    )
                )
            } else {
                val delete = TdApi.DeleteChat().apply { chatId = chat.id }
                send(delete) { _, deleteError ->
                    if (deleteError == null) {
                        callback(
                            Outcome(
                                null,
                                "Telegram reports \"$title\" as a " +
                                    "channel, not a group, so setup " +
                                    "stopped. The channel held no " +
                                    "files and was removed.",
                                provedChannel = true,
                                removedEmptyChannel = true
                            )
                        )
                    } else {
                        callback(
                            Outcome(
                                chat,
                                "Telegram reports \"$title\" as a " +
                                    "channel, not a group, so setup " +
                                    "stopped. It held no files but " +
                                    "Telegram would not delete it: " +
                                    deleteError,
                                provedChannel = true
                            )
                        )
                    }
                }
            }
    }
}

/**
 * Telegram flood-wait parsing and the one calm status line shown
 * for it. Pure Kotlin so it is JVM testable. A flood wait is never
 * retried early: the caller persists [nextRetryAtMs] and setup
 * mutations stay paused until that time (see TelegramStorage).
 */
object TelegramFloodWait {
    private val retryAfter = Regex(
        """retry after (\d+)""", RegexOption.IGNORE_CASE
    )
    private val floodWaitCode = Regex(
        """FLOOD_WAIT_(\d+)""", RegexOption.IGNORE_CASE
    )
    private val calmMinutes = Regex(
        """Retrying in about (\d+) min""", RegexOption.IGNORE_CASE
    )

    fun isFlood(message: String?): Boolean {
        if (message.isNullOrBlank()) return false
        return message.contains("Too Many Requests", ignoreCase = true) ||
            message.contains("FLOOD_WAIT", ignoreCase = true) ||
            message.contains("flood wait", ignoreCase = true) ||
            message.contains("paused by Telegram", ignoreCase = true) ||
            retryAfter.containsMatchIn(message)
    }

    /** Seconds Telegram asked us to wait, or null when not stated. */
    fun retryAfterSeconds(message: String?): Long? {
        if (message.isNullOrBlank()) return null
        retryAfter.find(message)?.groupValues?.get(1)?.toLongOrNull()
            ?.let { return it }
        floodWaitCode.find(message)?.groupValues?.get(1)?.toLongOrNull()
            ?.let { return it }
        calmMinutes.find(message)?.groupValues?.get(1)?.toLongOrNull()
            ?.let { return it * 60L }
        return null
    }

    /** Epoch ms before which no setup mutation may be attempted. */
    fun nextRetryAtMs(nowMs: Long, message: String?): Long {
        val seconds = retryAfterSeconds(message) ?: DEFAULT_WAIT_SECONDS
        // Small buffer so the retry lands after Telegram's window.
        return nowMs + seconds.coerceAtLeast(1L) * 1000L + BUFFER_MS
    }

    const val DEFAULT_WAIT_SECONDS = 60L
    const val BUFFER_MS = 2000L

    fun isPaused(nowMs: Long, nextRetryAtMs: Long): Boolean =
        nextRetryAtMs > nowMs

    fun remainingMs(nowMs: Long, nextRetryAtMs: Long): Long =
        (nextRetryAtMs - nowMs).coerceAtLeast(0L)

    /**
     * The single calm status line, e.g. "All Backup setup paused by
     * Telegram. Retrying in about 14 min." [roomTitle] may carry the
     * TeleCloud prefix; it is shown without it.
     */
    fun calmMessage(roomTitle: String?, waitSeconds: Long?): String {
        val room = roomTitle?.trim()
            ?.removePrefix("TeleCloud ")?.takeIf { it.isNotBlank() }
        val subject = if (room != null) "$room setup" else "TeleCloud setup"
        val seconds = waitSeconds?.takeIf { it > 0 }
        return if (seconds == null) {
            "$subject paused by Telegram. Retrying automatically."
        } else if (seconds < 90L) {
            "$subject paused by Telegram. Retrying in about a minute."
        } else {
            val minutes = (seconds + 59L) / 60L
            "$subject paused by Telegram. Retrying in about $minutes min."
        }
    }

    fun calmMessageForRemaining(roomTitle: String?, remainingMs: Long): String =
        calmMessage(roomTitle, (remainingMs + 999L) / 1000L)

    /**
     * The one calm line for a group-logo flood wait, e.g. retry
     * after 759 -> "Group logo paused by Telegram. Retrying in
     * about 13 min." Logo is cosmetic: this pause is tracked
     * separately and never blocks groups, backup or the tab.
     */
    fun logoCalmMessage(waitSeconds: Long?): String {
        val seconds = waitSeconds?.takeIf { it > 0 }
        return when {
            seconds == null ->
                "Group logo paused by Telegram. Retrying automatically."
            seconds < 90L ->
                "Group logo paused by Telegram. " +
                    "Retrying in about a minute."
            else ->
                "Group logo paused by Telegram. Retrying in about " +
                    "${(seconds + 59L) / 60L} min."
        }
    }

    fun logoCalmMessageForRemaining(remainingMs: Long): String =
        logoCalmMessage((remainingMs + 999L) / 1000L)
}

/**
 * Automatic setup retry policy: the owner must never run storage
 * setup by hand. When setup ends with a group still missing
 * (mapping lost on reinstall/update, TDLib not ready yet at login,
 * chat index still loading), setup retries itself with exponential
 * backoff. A flood wait overrides the backoff entirely: the next
 * attempt is scheduled at Telegram's retry-after time, never on
 * the old 1.5/3/6 second hammering that created duplicate groups
 * and deepened the flood. A failure with all 6 groups present
 * (logo/tab only) is reported instead of looping the whole setup.
 */
object AutoSetupRetry {
    const val MAX_ATTEMPTS = 4
    fun shouldRetry(attempt: Int, layoutIsSetUp: Boolean): Boolean =
        attempt < MAX_ATTEMPTS && !layoutIsSetUp

    /** Exponential backoff for non-flood failures: 15s, 30s, 60s. */
    fun delayMs(attempt: Int): Long = when (attempt) {
        1 -> 15_000L; 2 -> 30_000L; else -> 60_000L
    }

    /**
     * Delay before the next attempt. While a flood pause is active
     * this is the full remaining pause, never the short backoff.
     */
    fun retryDelayMs(attempt: Int, nowMs: Long, nextRetryAtMs: Long): Long =
        if (TelegramFloodWait.isPaused(nowMs, nextRetryAtMs)) {
            TelegramFloodWait.remainingMs(nowMs, nextRetryAtMs) +
                TelegramFloodWait.BUFFER_MS
        } else {
            delayMs(attempt)
        }

    fun selfCheck(): List<String> {
        val failed = mutableListOf<String>()
        if (!shouldRetry(1, false)) failed.add("missing group must auto-retry")
        if (shouldRetry(MAX_ATTEMPTS, false)) failed.add("retry must be capped")
        if (shouldRetry(1, true)) failed.add("set-up layout must not loop")
        if (delayMs(1) >= delayMs(2) || delayMs(2) >= delayMs(3))
            failed.add("backoff must grow")
        if (delayMs(1) < 10_000L)
            failed.add("backoff must not hammer Telegram")
        val floodDelay = retryDelayMs(1, 0L, 823_000L)
        if (floodDelay < 823_000L)
            failed.add("flood retry must wait the full retry-after")
        return failed
    }
}

/**
 * Which chat a room retry resumes, in order: the mapped chat, then
 * the persisted half-finished chat (created/upgraded by an earlier
 * attempt that then hit a flood wait), then pending old ids. A new
 * group may be created only when none of these and no proven
 * existing group by title exists.
 */
object HalfFinishedRoom {
    fun resumeOrder(
        mappedChatId: Long,
        halfFinishedChatId: Long,
        pendingOldIds: List<Long>
    ): List<Long> =
        (listOf(mappedChatId, halfFinishedChatId) + pendingOldIds)
            .filter { it != 0L }.distinct()

    fun shouldCreateNew(
        resumeCandidates: List<Long>,
        provenExistingByTitle: Int,
        chatIndexComplete: Boolean
    ): Boolean =
        resumeCandidates.isEmpty() && provenExistingByTitle == 0 &&
            chatIndexComplete
}

/**
 * Eligibility for deleting a duplicate TeleCloud group outright.
 * Only a proven-empty duplicate may be deleted: exact title, the
 * TeleCloud description marker, creator proof, not the chosen
 * keeper, and a complete history check showing service messages
 * only (no user files/messages). Anything else goes through file
 * migration first and is never deleted with files in it.
 */
object DuplicateGroupCleanup {
    /** Deletions per setup run; the rest continue on the next run. */
    const val MAX_DELETES_PER_RUN = 5
    /** Pause between deletions so cleanup itself cannot flood. */
    const val DELETE_DELAY_MS = 1200L
    /** Delay before the automatic continuation run. */
    const val CONTINUATION_DELAY_MS = 90_000L

    fun isEligible(
        exactTitle: Boolean,
        hasTeleCloudMarker: Boolean,
        creatorProven: Boolean,
        isKeeper: Boolean,
        historyComplete: Boolean,
        userMessageCount: Int
    ): Boolean =
        exactTitle && hasTeleCloudMarker && creatorProven && !isKeeper &&
            historyComplete && userMessageCount == 0
}

/** One short, calm setup error: deduped sentences, hard length cap. */
object SetupErrorText {
    private val roomTitle = Regex(
        """TeleCloud (Photos|Videos|Audio|Documents|Others|All Backup)"""
    )

    fun short(message: String): String {
        if (TelegramFloodWait.isFlood(message)) {
            // One calm line, never the raw flood wall repeated per
            // room/phase. A logo flood names the logo, not a room.
            if (message.contains("logo", ignoreCase = true)) {
                return TelegramFloodWait.logoCalmMessage(
                    TelegramFloodWait.retryAfterSeconds(message)
                )
            }
            val room = roomTitle.find(message)?.groupValues?.get(1)
            return TelegramFloodWait.calmMessage(
                room, TelegramFloodWait.retryAfterSeconds(message)
            )
        }
        val sentences = message.split(Regex("(?<=\\.)\\s+"))
            .map { it.trim() }.filter { it.isNotBlank() }
        val deduped = sentences.distinctBy {
            it.lowercase().replace(Regex("telecloud (photos|videos|audio|documents|others|all backup)"), "room")
        }
        var text = deduped.joinToString(" ")
        if (text.length > 280) {
            text = text.take(277).substringBeforeLast(" ") + "..."
        }
        return text
    }
}

/**
 * Adoption decision logic for a reinstall / relogin, where every
 * local preference is gone and Telegram itself is the only record.
 * Pure Kotlin (no TDLib types) so the exact rules are unit-tested:
 * a room is adopted only on exact title + TeleCloud description
 * marker + signed-in user as creator + forum group (a proven
 * basic / non-forum group is resumed and upgraded, a proven
 * channel is a migration source, anything else is left alone),
 * a topic only on exact name inside an adopted group, and the
 * TeleCloud tab by exact name plus the group ids inside it.
 * A new group/topic/tab is created only when the search that
 * could have found the existing one provably completed.
 */
object TeleCloudAdoption {
    /** Description markers TeleCloud writes on its own groups. */
    val DESCRIPTION_MARKERS = listOf(
        "Private TeleCloud storage room",
        "Private file storage created by TeleCloud",
        "TeleCloud storage room",
        "created by TeleCloud"
    )

    fun hasDescriptionMarker(description: String?): Boolean =
        description != null && DESCRIPTION_MARKERS.any {
            description.contains(it)
        }

    enum class RoomVerdict {
        /** Exact title + marker + creator + forum group: reuse. */
        ADOPT_FORUM_GROUP,
        /** Proven ours but basic / forum still off: resume it. */
        RESUME_AND_UPGRADE,
        /** Proven ours but a channel: migrate files, never use. */
        MIGRATE_CHANNEL,
        /** Not proven ours: never adopt, migrate or delete. */
        LEAVE_ALONE
    }

    fun roomVerdict(
        exactTitle: Boolean,
        hasMarker: Boolean,
        creatorIsSelf: Boolean,
        isChannel: Boolean,
        isForum: Boolean,
        isBasicGroup: Boolean
    ): RoomVerdict = when {
        // One group per account: an exact-title group/basic group the
        // signed-in account created is the same TeleCloud room even
        // when an interrupted/flooded setup never wrote the marker.
        // Reuse it (marker is rewritten on verify) instead of creating
        // a duplicate and backing up into a second group. Channels
        // still need the marker before migration/deletion.
        !exactTitle || !creatorIsSelf || (!hasMarker && isChannel) ->
            RoomVerdict.LEAVE_ALONE
        isChannel -> RoomVerdict.MIGRATE_CHANNEL
        isBasicGroup || !isForum -> RoomVerdict.RESUME_AND_UPGRADE
        else -> RoomVerdict.ADOPT_FORUM_GROUP
    }

    /**
     * Chat-index completeness: "no existing TeleCloud group" is a
     * checked fact only when the main AND archived lists were both
     * loaded to the end (LoadChats 404) and the read-back was not
     * truncated by its limit. Folder-list and server-search hits
     * add candidates but never prove absence on their own.
     */
    fun chatIndexComplete(
        mainFullyLoaded: Boolean,
        archiveFullyLoaded: Boolean,
        readTruncated: Boolean
    ): Boolean = mainFullyLoaded && archiveFullyLoaded && !readTruncated

    /** Create a room only when adoption provably found nothing. */
    fun shouldCreateRoom(
        provenCandidates: Int,
        proofUnknown: Int,
        indexComplete: Boolean
    ): Boolean =
        provenCandidates == 0 && proofUnknown == 0 && indexComplete

    data class TopicCandidate(
        val topicId: Int,
        val name: String,
        val isGeneral: Boolean,
        val isClosed: Boolean,
        val creatorIsSelf: Boolean,
        val lastMessageIsFile: Boolean,
        val lastMessageDate: Int
    )

    /**
     * Default-topic adoption by exact name. A folder topic (known
     * mapping) is never adopted as the default; among same-name
     * duplicates the one holding files wins, then the newest.
     */
    fun chooseDefaultTopic(
        topics: List<TopicCandidate>,
        exactName: String,
        folderTopicIds: Set<Int>,
        mappedTopicId: Int
    ): TopicCandidate? = topics
        .filter {
            !it.isGeneral && it.name == exactName &&
                it.topicId !in folderTopicIds
        }
        .maxWithOrNull(
            compareBy<TopicCandidate> { if (it.lastMessageIsFile) 1 else 0 }
                .thenBy { if (it.topicId == mappedTopicId) 1 else 0 }
                .thenBy { it.lastMessageDate }
        )

    /**
     * Folder-topic rediscovery after a reinstall: only on a fresh
     * install signature (no local folders and no topic mappings,
     * so a folder the user deleted on this device is never
     * resurrected), only topics the signed-in user created, never
     * the general/default/legacy topics, never a closed topic.
     */
    fun shouldRediscoverFolderTopics(
        localFolderCount: Int,
        folderMappingCount: Int
    ): Boolean = localFolderCount == 0 && folderMappingCount == 0

    fun isRediscoverableFolderTopic(
        topic: TopicCandidate,
        defaultTopicId: Int,
        defaultTopicName: String,
        legacyTopicNames: Set<String>
    ): Boolean =
        !topic.isGeneral && !topic.isClosed && topic.creatorIsSelf &&
            topic.topicId != defaultTopicId &&
            topic.name != defaultTopicName &&
            topic.name !in legacyTopicNames &&
            topic.name.isNotBlank()

    /** Deterministic folder id, so rediscovery never duplicates. */
    fun rediscoveredFolderId(chatId: Long, topicId: Int): String =
        "tg-topic-$chatId-$topicId"

    data class TabCandidate(
        val folderId: Int,
        val name: String,
        val includedChatIds: Set<Long>,
        val isPersisted: Boolean
    )

    /**
     * TeleCloud tab adoption by exact name + the ids inside it:
     * the exact-name tab holding the most of the 6 group ids (or
     * stale migration ids) wins; a persisted id holding group ids
     * wins even if the user renamed the tab; a single exact-name
     * tab with no overlap is still adopted (its groups may have
     * been recreated) instead of creating a second TeleCloud tab.
     * Null means no candidate qualifies and one may be created,
     * but only after the folder list is known (see caller).
     */
    fun chooseTab(
        candidates: List<TabCandidate>,
        roomChatIds: Set<Long>,
        staleChatIds: Set<Long>
    ): TabCandidate? {
        val scored = candidates.map { candidate ->
            val roomOverlap =
                candidate.includedChatIds.count { it in roomChatIds }
            val staleOverlap =
                candidate.includedChatIds.count { it in staleChatIds }
            Triple(candidate, roomOverlap, staleOverlap)
        }
        val qualifying = scored.filter { (candidate, roomOverlap, _) ->
            candidate.name == TelegramStorage.CHAT_FOLDER_NAME ||
                (candidate.isPersisted && roomOverlap > 0)
        }
        if (qualifying.isEmpty()) return null
        return qualifying.maxWithOrNull(
            compareBy<Triple<TabCandidate, Int, Int>> { it.second }
                .thenBy { it.third }
                .thenBy { if (it.first.isPersisted) 1 else 0 }
                .thenBy { -it.first.folderId }
        )?.first
    }
}

/**
 * History paging decisions. TDLib may return a short page (fewer
 * than the requested 100) while older history still exists on
 * the server, especially right after a reinstall when the local
 * database is empty; a short page is therefore NEVER proof of
 * the end. History ends only on an empty page or a page holding
 * nothing older than the from-message. This is the root fix for
 * linked chats/groups opening as "Files 0" while data exists.
 */
object HistoryPaging {
    data class Decision(
        val canLoadMore: Boolean,
        val nextFromMessageId: Long,
        val historyEnded: Boolean
    )

    fun decide(
        rawCount: Int,
        oldestMessageId: Long,
        fromMessageId: Long
    ): Decision = when {
        rawCount <= 0 || oldestMessageId == 0L ->
            Decision(false, 0L, historyEnded = true)
        // Page holds only the from-message itself: nothing older.
        fromMessageId != 0L && oldestMessageId == fromMessageId ->
            Decision(false, 0L, historyEnded = true)
        else -> Decision(true, oldestMessageId, historyEnded = false)
    }

    /**
     * Whether one file-listing call should fetch another history
     * page by itself: until the file page is full or history
     * really ended, bounded by a safety cap. Hitting the cap with
     * files still unfound reports canLoadMore, never a false
     * "no files here".
     */
    fun shouldFetchAnotherPage(
        collectedFiles: Int,
        pageLimit: Int,
        pagesScanned: Int,
        maxPages: Int,
        decision: Decision
    ): Boolean =
        collectedFiles < pageLimit && !decision.historyEnded &&
            pagesScanned < maxPages
}

sealed class StorageResult<out T> {
    data class Success<T>(val value: T) : StorageResult<T>()
    /** [partial] carries whatever was really created/known before failing. */
    data class Failure<T>(val message: String, val partial: T? = null) : StorageResult<T>()
}

/**
 * Snapshot of the persisted layout. Chat id 0 / folder id 0 = not set up.
 * [sectorTopicIds] keys are "ROOMKEY|Topic" (room key = category name, or
 * "ALL_BACKUP"); only the one default topic per group is created now, but
 * entries for the extra topics an older version created may still be
 * present until cleanup removes them. [chatFolderWarning] is the real
 * reason the TeleCloud tab could not be created/updated; when it is not
 * blank the tab must not be claimed to hold the groups, even if an older
 * tab id is still persisted. [topicCleanupStatus] is the honest result
 * of the last legacy extra-topic cleanup pass ("" = not run yet).
 */
data class StorageLayout(
    val chatFolderId: Int = 0,
    val roomChatIds: Map<StorageCategory, Long> = emptyMap(),
    val allBackupChatId: Long = 0L,
    val sectorTopicIds: Map<String, Int> = emptyMap(),
    val chatFolderWarning: String = "",
    val topicCleanupStatus: String = "",
    val logoStatus: String = "",
    val logoDoneChatIds: Set<Long> = emptySet(),
    /**
     * Honest result of the last old-channel check/migration ("" = not
     * run yet). Names every old channel that was kept and why, so user
     * files are never silently left in a channel.
     */
    val migrationStatus: String = "",
    /**
     * Room chat ids setup has verified with Telegram as forum groups
     * (isChannel = false and isForum = true). A mapped room not in this
     * set is not claimed as a verified group in the setup card; it may
     * be an old channel from the v0.4.3 bug until setup re-checks it.
     */
    val verifiedGroupChatIds: Set<Long> = emptySet(),
    /**
     * Old channel (or other unusable) chat ids per room key whose files
     * still need migrating into the proper forum group, or which were
     * kept after migration. Persisted so a retry resumes the migration
     * instead of forgetting the old channel.
     */
    val pendingChannelMigrations: Map<String, List<Long>> = emptyMap(),
    /**
     * Telegram account id this mapping belongs to (0 = legacy mapping
     * written before account keying, adopted by the first account that
     * verifies it). A mapping whose account id differs from the signed
     * in account is never reused for that account; see
     * TelegramStorage.swapAccountMapping.
     */
    val accountId: Long = 0L,
    /**
     * Per room key, how the group was obtained on the last setup run:
     * "found" (existing group adopted or mapped group reused) or
     * "created" (setup created it). Shown in the setup card so a
     * re-login that reuses groups says so instead of looking like it
     * made new ones.
     */
    val roomOrigins: Map<String, String> = emptyMap()
) {
    val isSetUp: Boolean
        get() = allBackupChatId != 0L &&
            StorageCategory.entries.all { (roomChatIds[it] ?: 0L) != 0L }
    val hasChatFolderTab: Boolean get() = chatFolderId != 0
    /** All 6 room ids, in setup order (5 categories, then All Backup). */
    val allRoomChatIds: List<Long>
        get() = StorageCategory.entries.map { roomChatIds[it] ?: 0L } + allBackupChatId
    /** True only when every room was verified as a forum group. */
    val allGroupsVerified: Boolean
        get() = isSetUp && allRoomChatIds.all { it in verifiedGroupChatIds }
    fun isVerifiedGroup(chatId: Long): Boolean =
        chatId != 0L && chatId in verifiedGroupChatIds
    /** True only when every group has its one default topic recorded. */
    val hasDefaultTopics: Boolean
        get() = StorageRouting.DEFAULT_TOPICS.all { (roomKey, topics) ->
            topics.all { (sectorTopicIds[StorageRouting.sectorKey(roomKey, it)] ?: 0) != 0 }
        }
    /** Older name kept for callers; means [hasDefaultTopics]. */
    val hasSectorTopics: Boolean get() = hasDefaultTopics
    fun defaultTopicId(roomKey: String): Int? =
        sectorTopicIds[
            StorageRouting.sectorKey(roomKey, StorageRouting.defaultSectorFor(roomKey))
        ]?.takeIf { it != 0 }
    fun sectorTopicId(roomKey: String, sector: String): Int? =
        sectorTopicIds[StorageRouting.sectorKey(roomKey, sector)]?.takeIf { it != 0 }
}

/** One visible setup step, for honest progress UI. */
data class SetupProgress(
    val message: String,
    val completedSteps: Int,
    val totalSteps: Int,
    val isWarning: Boolean = false
)

/**
 * Pure routing rules: file type to category group, folder type to category
 * group, and the one default topic created inside each group. No
 * Android or TDLib types, so this is unit-testable as-is; [selfCheck]
 * returns the list of failed cases (empty = all routing cases pass).
 */
object StorageRouting {
    const val ALL_BACKUP_KEY = "ALL_BACKUP"

    /**
     * Default topic of a group: general uploads of that category land
     * there. The Photos group has a "Photos" topic, the Videos group a
     * "Videos" topic, and so on; All Backup has an "All Backup" topic
     * where auto-backup lands.
     */
    fun defaultSectorFor(roomKey: String): String = when (roomKey) {
        StorageCategory.PHOTOS.name -> "Photos"
        StorageCategory.VIDEOS.name -> "Videos"
        StorageCategory.AUDIO.name -> "Audio"
        StorageCategory.DOCUMENTS.name -> "Documents"
        StorageCategory.OTHERS.name -> "Others"
        else -> "All Backup"
    }

    /**
     * The only topics setup creates: exactly ONE default topic per
     * group, named for its category. User folders add their own
     * separate topic in the matching group on top of this one.
     */
    val DEFAULT_TOPICS: Map<String, List<String>> = linkedMapOf(
        StorageCategory.PHOTOS.name to listOf("Photos"),
        StorageCategory.VIDEOS.name to listOf("Videos"),
        StorageCategory.AUDIO.name to listOf("Audio"),
        StorageCategory.DOCUMENTS.name to listOf("Documents"),
        StorageCategory.OTHERS.name to listOf("Others"),
        ALL_BACKUP_KEY to listOf("All Backup", "Image", "Video", "Audio", "Document", "Others")
    )

    /** Older name kept for callers; same one-default-topic map. */
    val DEFAULT_SECTORS: Map<String, List<String>> get() = DEFAULT_TOPICS

    /**
     * Extra default topics an older version created inside each group.
     * Setup cleans these up best-effort (see TelegramStorage cleanup):
     * only a topic that is proven app-created from the persisted layout
     * and proven to hold no routed files is deleted or closed. The
     * default topic and user folder topics are never in this list for
     * their own group, and are additionally guarded by id at cleanup.
     */
    val LEGACY_EXTRA_TOPICS: Map<String, List<String>> = linkedMapOf(
        StorageCategory.PHOTOS.name to listOf("Camera", "Screenshots"),
        StorageCategory.VIDEOS.name to listOf("Camera", "Downloads"),
        StorageCategory.AUDIO.name to listOf("Music", "Voice"),
        StorageCategory.DOCUMENTS.name to listOf("PDFs", "Office"),
        StorageCategory.OTHERS.name to listOf("Apps", "Archives"),
        ALL_BACKUP_KEY to listOf("Photos", "Videos")
    )

    fun sectorKey(roomKey: String, sector: String): String = "$roomKey|$sector"

    /** File type to category group. MIME type first, extension fallback. */
    fun classify(fileName: String, mimeType: String = ""): StorageCategory {
        val mime = mimeType.lowercase().substringBefore(';').trim()
        when {
            mime.startsWith("image/") -> return StorageCategory.PHOTOS
            mime.startsWith("video/") -> return StorageCategory.VIDEOS
            mime.startsWith("audio/") -> return StorageCategory.AUDIO
            mime == "application/pdf" || mime.startsWith("text/") ||
                mime.contains("msword") || mime.contains("officedocument") ||
                mime.contains("opendocument") || mime.contains("epub") ||
                mime.contains("rtf") || mime.contains("csv") ->
                return StorageCategory.DOCUMENTS
            // APK/ZIP and friends are Others even when a picker labels
            // them with a document-ish MIME type.
            mime.contains("android.package-archive") || mime.contains("zip") ||
                mime.contains("x-rar") || mime.contains("x-7z") ||
                mime.contains("x-tar") || mime.contains("gzip") ->
                return StorageCategory.OTHERS
        }
        return when (fileName.substringAfterLast('.', "").lowercase()) {
            "jpg", "jpeg", "png", "gif", "webp", "bmp", "heic", "heif",
            "avif", "tif", "tiff", "svg" -> StorageCategory.PHOTOS
            "mp4", "mkv", "mov", "avi", "webm", "3gp", "m4v", "ts", "wmv" ->
                StorageCategory.VIDEOS
            "mp3", "wav", "ogg", "oga", "opus", "m4a", "m4b", "flac", "aac",
            "amr", "wma" -> StorageCategory.AUDIO
            "pdf", "doc", "docx", "xls", "xlsx", "ppt", "pptx", "txt", "md",
            "csv", "rtf", "odt", "ods", "odp", "epub" -> StorageCategory.DOCUMENTS
            // apk/aab/zip/rar/7z and anything unknown.
            else -> StorageCategory.OTHERS
        }
    }

    /**
     * Category a folder belongs to, inferred from where it was created,
     * never picked by the user: a folder made on the Gallery/Photos
     * screen belongs to Photos, on Videos to Videos, on Music/Audio to
     * Audio, on Documents/Files to Documents, on Others to Others.
     * Returns null for a generic folder (created outside a category
     * screen, stored as "mixed"/blank): its group is decided by the
     * first file uploaded into it, then fixed.
     */
    fun categoryForFolderContext(context: String): StorageCategory? =
        when (context.trim().lowercase()) {
            "gallery", "image", "images", "photo", "photos", "picture", "pictures" ->
                StorageCategory.PHOTOS
            "video", "videos", "movie", "movies" -> StorageCategory.VIDEOS
            "audio", "music", "song", "songs", "voice" -> StorageCategory.AUDIO
            "files", "file", "document", "documents", "doc", "docs", "pdf", "office" ->
                StorageCategory.DOCUMENTS
            "other", "others" -> StorageCategory.OTHERS
            else -> null
        }

    /**
     * Older non-null form kept for existing callers. Note it maps a
     * generic folder to Others, so new code should prefer
     * [categoryForFolderContext] and let the first upload decide.
     * TelegramStorage itself ignores an Others hint for a folder whose
     * stored context is generic, so uploads still infer correctly.
     */
    fun categoryForFolderType(folderType: String): StorageCategory =
        categoryForFolderContext(folderType) ?: StorageCategory.OTHERS

    /** Routing cases; returns descriptions of any that fail. */
    fun selfCheck(): List<String> {
        val failures = mutableListOf<String>()
        fun expect(name: String, mime: String, want: StorageCategory) {
            val got = classify(name, mime)
            if (got != want) failures.add("$name ($mime): want $want, got $got")
        }
        expect("IMG_0001.jpg", "image/jpeg", StorageCategory.PHOTOS)
        expect("shot.png", "", StorageCategory.PHOTOS)
        expect("clip.mp4", "video/mp4", StorageCategory.VIDEOS)
        expect("movie.mkv", "", StorageCategory.VIDEOS)
        expect("song.mp3", "audio/mpeg", StorageCategory.AUDIO)
        expect("voice.opus", "", StorageCategory.AUDIO)
        expect("notes.pdf", "application/pdf", StorageCategory.DOCUMENTS)
        expect("sheet.xlsx", "", StorageCategory.DOCUMENTS)
        expect("book.epub", "", StorageCategory.DOCUMENTS)
        expect("app.apk", "application/vnd.android.package-archive", StorageCategory.OTHERS)
        expect("backup.zip", "application/zip", StorageCategory.OTHERS)
        expect("data.bin", "", StorageCategory.OTHERS)
        if (categoryForFolderContext("Gallery") != StorageCategory.PHOTOS)
            failures.add("folder made on Gallery must belong to Photos group")
        if (categoryForFolderContext("Videos") != StorageCategory.VIDEOS)
            failures.add("folder made on Videos must belong to Videos group")
        if (categoryForFolderContext("Music") != StorageCategory.AUDIO)
            failures.add("folder made on Music must belong to Audio group")
        if (categoryForFolderContext("Files") != StorageCategory.DOCUMENTS)
            failures.add("folder made on Files must belong to Documents group")
        if (categoryForFolderContext("mixed") != null)
            failures.add("generic folder must wait for its first upload")
        if (categoryForFolderContext("") != null)
            failures.add("folder with no context must wait for its first upload")
        DEFAULT_TOPICS.forEach { (roomKey, topics) ->
            val expected = if (roomKey == ALL_BACKUP_KEY) 6 else 1
            if (topics.size != expected)
                failures.add("group $roomKey must have $expected default topics")
            if (defaultSectorFor(roomKey) !in topics)
                failures.add("default topic missing for $roomKey")
            val extras = LEGACY_EXTRA_TOPICS[roomKey].orEmpty()
            if (extras.any { it in topics })
                failures.add("legacy cleanup list for $roomKey contains its default topic")
        }
        if (DEFAULT_TOPICS.size != 6)
            failures.add("there must be exactly 6 groups with a default topic")
        // Regression guard: rooms are forum groups, never channels.
        failures.addAll(ForumGroupCreation.selfCheck())
        return failures
    }
}

/**
 * An old chat that must not be used as a room (a channel created by the
 * v0.4.3 bug, or another unusable mapped chat) whose files still need
 * migrating into the proper forum group for [roomKey]. [wasMapped] is
 * true when this app's persisted layout pointed at it, which proves
 * the app created/mapped it; an exact-title channel found by search
 * needs creator + description proof before it may ever be deleted.
 */
data class ChannelMigrationSource(
    val roomKey: String,
    val category: StorageCategory?,
    val title: String,
    val oldChatId: Long,
    val wasMapped: Boolean,
    /**
     * "channel" for an old channel from the isChannel bug, or
     * "duplicateGroup" for an extra verified TeleCloud forum group
     * with the same title (created by an earlier run that could not
     * see the first one). Both are migrated into the kept group the
     * same way; neither is ever deleted before its files are copied
     * and app creation is proven.
     */
    val sourceKind: String = "channel"
) {
    /** Wording for status text: never calls a group a channel. */
    val label: String
        get() = if (sourceKind == "duplicateGroup") "duplicate group" else "old channel"
}

/** Result of ensuring one room: the verified forum group plus any old
 * channels or duplicate groups found for that room that still need
 * file migration. [origin] is "found" when an existing group was
 * reused or adopted and "created" when setup created a new one. */
data class RoomOutcome(
    val groupChatId: Long,
    val migrationSources: List<ChannelMigrationSource> = emptyList(),
    /** Pending ids proven gone, or proven to be the group itself. */
    val clearedMigrationIds: List<Long> = emptyList(),
    val origin: String = "",
    /**
     * True only when setup itself just created a chat and Telegram
     * proved it is a CHANNEL. Setup must stop immediately: creating
     * the remaining rooms would repeat the same wrong creation.
     */
    val createdChannel: Boolean = false
)

/** Aggregate result of one channel migration pass. [failed] is true
 * only when files/messages could not be copied and remain solely in
 * an old channel; a kept channel whose files are safely copied is
 * reported in [status] without failing setup. */
data class MigrationOutcome(
    val status: String,
    val failed: Boolean,
    /** Proven-empty duplicates remain past this run's small batch;
     * an automatic continuation run is scheduled by the caller. */
    val deferredCleanup: Boolean = false
)

/** A user folder mapped to a forum topic inside a category room. */
data class FolderTopicMapping(
    val folderKey: String,
    val folderName: String,
    val category: StorageCategory,
    val roomChatId: Long,
    val topicId: Int,
    /** Account this topic belongs to; 0 = legacy, not yet keyed. */
    val accountId: Long = 0L
)

data class UploadItem(
    val localPath: String,
    val fileName: String,
    val mimeType: String = "",
    /** SHA-256 of the content (auto-backup only); written into the
     * caption so the same file is recognised in the cloud forever,
     * even after reinstall/login wipes the local dedupe sets. */
    val contentHash: String = ""
)

/** Same file never backs up twice: local hash set, cloud caption
 * hashes, and legacy cloud name+size (uploads from before hash
 * captions) all count as already backed up. */
object BackupDedupe {
    private const val MARKER = "TeleCloud-SHA256:"
    fun caption(fileName: String, contentHash: String): String =
        if (contentHash.isBlank()) fileName else "$fileName\n$MARKER$contentHash"
    fun parseCaptionHash(caption: String?): String? =
        caption?.substringAfter(MARKER, "")?.trim()
            ?.takeWhile { it.isDigit() || it in 'a'..'f' }
            ?.takeIf { it.length == 64 }
    fun nameSizeKey(fileName: String, size: Long): String = "$fileName|$size"
    fun isDuplicate(
        hash: String, fileName: String, size: Long,
        localHashes: Set<String>, cloudHashes: Set<String>,
        legacyCloudNameSizes: Set<String>
    ): Boolean =
        hash in localHashes || hash in cloudHashes ||
            nameSizeKey(fileName, size) in legacyCloudNameSizes
}

enum class UploadPhase { UPLOADING, DONE, FAILED }

data class UploadProgress(
    val index: Int,
    val total: Int,
    val fileName: String,
    /** 0-100 from TDLib's uploaded byte count; -1 while unknown. */
    val percent: Int,
    val phase: UploadPhase,
    val message: String = ""
)

data class UploadedFile(
    val fileName: String,
    val chatId: Long,
    val topicId: Int?,
    val messageId: Long,
    val category: StorageCategory?
)

data class StorageFilePage(
    val files: List<TelegramCloudFile>,
    /** Pass back as fromMessageId for the next (older) page; 0 = no more. */
    val nextFromMessageId: Long,
    val canLoadMore: Boolean,
    /**
     * Telegram's exact error when a later history page failed but
     * earlier files were already loaded. Shown with Retry; the
     * loaded files stay on screen instead of a false empty list.
     */
    val loadError: String = ""
)

/** Real per-folder totals from Telegram history. [complete] is false
 *  when the safety page cap stopped the count, so the UI must show
 *  the count as a minimum ("1000+ files"), never as an exact total. */
data class FolderFileStats(
    val fileCount: Int,
    val totalBytes: Long,
    val complete: Boolean
)

/** Files gathered across history pages. [complete] is false when more
 *  history exists past the safety cap, so counts from this list are
 *  loaded-only and must be labelled that way. */
data class CloudFileCollection(
    val files: List<TelegramCloudFile>,
    val complete: Boolean
)

/**
 * Row data for the HTML "Photo auto-sync" row, from the real
 * auto-sync store and pending scan. [pendingPhotos] is null when
 * photo permission is missing (unknown, not zero); [upToDate] is
 * null in that case too, so the UI never claims "up to date" blind.
 */
data class PhotoAutoSyncRowData(
    val enabled: Boolean,
    val photosBackedUp: Int,
    val pendingPhotos: Int?,
    val upToDate: Boolean?,
    val videosBackedUp: Int = 0,
    val pendingVideos: Int? = null,
    /** Exact one-line waiting reason (flood/Wi-Fi/charging/permission/
     *  All Backup setting up), null when backup can run now. */
    val waitingReason: String? = null
)

class TelegramStorage(
    context: Context,
    private val manager: TelegramClientManager
) {
    private val appContext = context.applicationContext
    private val prefs = appContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    private val mainHandler = Handler(Looper.getMainLooper())

    // Chat folders seen via UpdateChatFolders, for adopting an existing
    // "TeleCloud" tab after a reinstall (when no id is persisted yet).
    // Seeded from the manager's cache: the update can arrive before
    // this storage object exists. Null = not reported yet, which is
    // not the same as "the account has no tabs".
    @Volatile private var knownChatFolders: List<TdApi.ChatFolderInfo>? =
        manager.knownChatFolderInfos

    // Source temp files to delete only once TDLib finished uploading them,
    // keyed by absolute local path (same rule as TelegramClientManager).
    private val pendingSourceDeletes = ConcurrentHashMap.newKeySet<String>()
    // Live upload progress observers keyed by absolute local path.
    private val uploadObservers =
        ConcurrentHashMap<String, (percent: Int, completed: Boolean) -> Unit>()

    /** One in-flight storage upload, for cancel-by-file-id. */
    private class ActiveUpload(
        val path: String,
        val chatId: Long,
        @Volatile var fileId: Int = 0,
        @Volatile var messageId: Long = 0L,
        val onCancelled: () -> Unit
    )

    private val activeUploadsByPath = ConcurrentHashMap<String, ActiveUpload>()

    private val updateListener: (TdApi.Object) -> Unit = { update ->
        when (update) {
            is TdApi.UpdateChatFolders -> knownChatFolders = update.chatFolders.toList()
            is TdApi.UpdateFile -> onFileUpdate(update.file)
            else -> Unit
        }
    }

    init { manager.addUpdateListener(updateListener) }

    companion object {
        private const val PREFS_NAME = "telecloud_telegram_storage"
        const val CHAT_FOLDER_NAME = "TeleCloud"
        const val ALL_BACKUP_TITLE = "TeleCloud All Backup"

        /** Safety cap on messages scanned per old channel per run.
         * Hitting it keeps the channel and says so; a retry continues. */
        private const val MIGRATION_SCAN_CAP = 10_000

        private val SERVICE_MESSAGE_TYPES = TELEGRAM_SERVICE_MESSAGE_TYPES

        @Volatile private var instance: TelegramStorage? = null

        fun get(context: Context): TelegramStorage =
            instance ?: synchronized(this) {
                instance ?: TelegramStorage(
                    context.applicationContext,
                    TelegramClientHub.get(context.applicationContext)
                ).also { instance = it }
            }

        /** File type to category group. See [StorageRouting.classify]. */
        fun classify(fileName: String, mimeType: String = ""): StorageCategory =
            StorageRouting.classify(fileName, mimeType)
    }

    // ---------- persisted layout ----------

    fun layout(): StorageLayout {
        // Account keying: a mapping recorded for a different Telegram
        // account must never be reused (its chat ids belong to that
        // account). Report an empty layout until ensureStorage swaps
        // in this account's own mapping. Legacy mappings with no
        // account id yet are still returned and get keyed on setup.
        val mappedAccountId = prefs.getLong("account_id", 0L)
        val signedInId = manager.currentUserIdOrZero
        if (mappedAccountId != 0L && signedInId != 0L &&
            mappedAccountId != signedInId
        ) {
            return StorageLayout(accountId = mappedAccountId)
        }
        val rooms = mutableMapOf<StorageCategory, Long>()
        try {
            val raw = JSONObject(prefs.getString("rooms", "{}") ?: "{}")
            StorageCategory.entries.forEach { category ->
                val id = raw.optLong(category.name, 0L)
                if (id != 0L) rooms[category] = id
            }
        } catch (_: Exception) { }
        val sectors = mutableMapOf<String, Int>()
        try {
            val raw = JSONObject(prefs.getString("sector_topics", "{}") ?: "{}")
            raw.keys().forEach { key ->
                val id = raw.optInt(key, 0)
                if (id != 0) sectors[key] = id
            }
        } catch (_: Exception) { }
        val pendingMigrations = mutableMapOf<String, List<Long>>()
        try {
            val raw = JSONObject(prefs.getString("pending_channel_migrations", "{}") ?: "{}")
            raw.keys().forEach { key ->
                val array = raw.optJSONArray(key)
                val ids = if (array == null) emptyList() else
                    (0 until array.length()).map { array.optLong(it, 0L) }
                        .filter { it != 0L }.distinct()
                if (ids.isNotEmpty()) pendingMigrations[key] = ids
            }
        } catch (_: Exception) { }
        return StorageLayout(
            chatFolderId = prefs.getInt("chat_folder_id", 0),
            roomChatIds = rooms,
            allBackupChatId = prefs.getLong("all_backup_chat_id", 0L),
            sectorTopicIds = sectors,
            chatFolderWarning = prefs.getString("chat_folder_warning", "").orEmpty(),
            topicCleanupStatus = prefs.getString("topic_cleanup_status", "").orEmpty(),
            logoStatus = prefs.getString("logo_status", "").orEmpty(),
            logoDoneChatIds = prefs.getString("logo_done_chat_ids", "").orEmpty()
                .split(",").mapNotNull { it.trim().toLongOrNull() }.toSet(),
            migrationStatus = prefs.getString("migration_status", "").orEmpty(),
            verifiedGroupChatIds = prefs.getString("verified_group_chat_ids", "").orEmpty()
                .split(",").mapNotNull { it.trim().toLongOrNull() }.toSet(),
            pendingChannelMigrations = pendingMigrations,
            accountId = mappedAccountId,
            roomOrigins = try {
                val raw = JSONObject(prefs.getString("room_origins", "{}") ?: "{}")
                raw.keys().asSequence()
                    .map { key -> key to raw.optString(key, "") }
                    .filter { it.second.isNotBlank() }.toMap()
            } catch (_: Exception) { emptyMap() }
        )
    }

    /** True once every room + All Backup exist (chat-folder tab optional). */
    fun isSetUp(): Boolean = layout().isSetUp


    // ---------- half-finished rooms + flood pause (persisted) ----------

    /**
     * Chat id of a room whose creation started but did not finish
     * (flood wait at upgrade/forum-toggle/marker/topic/logo, or the
     * process died). Persisted per room key the moment the chat
     * exists; a retry resumes this chat instead of creating a new
     * basic group on every attempt.
     */
    fun halfFinishedRoomChatId(roomKey: String): Long = try {
        JSONObject(
            prefs.getString("half_finished_room_chat_ids", "{}") ?: "{}"
        ).optLong(roomKey, 0L)
    } catch (_: Exception) { 0L }

    /** Synchronous commit: this must survive an immediate kill. */
    private fun persistHalfFinishedRoom(roomKey: String, chatId: Long) {
        if (chatId == 0L) return
        val raw = try {
            JSONObject(
                prefs.getString("half_finished_room_chat_ids", "{}") ?: "{}"
            )
        } catch (_: Exception) { JSONObject() }
        if (raw.optLong(roomKey, 0L) == chatId) return
        raw.put(roomKey, chatId)
        prefs.edit()
            .putString("half_finished_room_chat_ids", raw.toString())
            .commit()
    }

    private fun clearHalfFinishedRoom(roomKey: String, onlyChatId: Long = 0L) {
        val raw = try {
            JSONObject(
                prefs.getString("half_finished_room_chat_ids", "{}") ?: "{}"
            )
        } catch (_: Exception) { return }
        if (!raw.has(roomKey)) return
        if (onlyChatId != 0L && raw.optLong(roomKey, 0L) != onlyChatId) return
        raw.remove(roomKey)
        prefs.edit()
            .putString("half_finished_room_chat_ids", raw.toString())
            .commit()
    }

    /** Epoch ms before which setup mutations are paused (0 = none). */
    fun setupNextRetryAtMs(): Long =
        prefs.getLong("setup_next_retry_at_ms", 0L)

    fun floodPauseRemainingMs(nowMs: Long = System.currentTimeMillis()): Long =
        TelegramFloodWait.remainingMs(nowMs, setupNextRetryAtMs())

    fun isFloodPaused(nowMs: Long = System.currentTimeMillis()): Boolean =
        TelegramFloodWait.isPaused(nowMs, setupNextRetryAtMs())

    /**
     * Records a flood wait from any Telegram error, keeping the
     * latest deadline. Returns the persisted next-retry time, or
     * the existing one when [message] is not a flood error.
     */
    private fun recordFloodWait(message: String?): Long {
        val existing = setupNextRetryAtMs()
        if (!TelegramFloodWait.isFlood(message)) return existing
        // A calm line we produced ourselves carries only rounded
        // minutes; never let it move a real deadline.
        if (message?.contains("paused by Telegram", ignoreCase = true) == true &&
            existing > System.currentTimeMillis()
        ) {
            return existing
        }
        val now = System.currentTimeMillis()
        val next = TelegramFloodWait.nextRetryAtMs(now, message)
        // Re-reporting the same flood error must not extend the
        // deadline by a whole new window each time.
        if (existing > now && next <= existing + 60_000L) return existing
        if (next > existing) {
            prefs.edit().putLong("setup_next_retry_at_ms", next).commit()
            return next
        }
        return existing
    }

    private fun clearFloodPause() {
        if (setupNextRetryAtMs() != 0L) {
            prefs.edit().remove("setup_next_retry_at_ms").commit()
        }
    }

    // ---------- group-logo flood pause (separate, cosmetic) ----------

    /**
     * Logo uploads have their OWN flood deadline. A logo flood
     * wait (screenshot: retry after 759) must never pause group
     * creation/adoption, backup or the TeleCloud tab, so it is
     * never recorded in setup_next_retry_at_ms; only the next
     * logo attempt waits, and it retries itself at the deadline.
     */
    fun logoNextRetryAtMs(): Long =
        prefs.getLong("logo_next_retry_at_ms", 0L)

    fun logoFloodRemainingMs(
        nowMs: Long = System.currentTimeMillis()
    ): Long = TelegramFloodWait.remainingMs(nowMs, logoNextRetryAtMs())

    fun isLogoFloodPaused(
        nowMs: Long = System.currentTimeMillis()
    ): Boolean = TelegramFloodWait.isPaused(nowMs, logoNextRetryAtMs())

    /** Records a logo flood wait; returns the calm one-line status. */
    private fun recordLogoFloodWait(message: String?): String {
        val now = System.currentTimeMillis()
        val existing = logoNextRetryAtMs()
        if (TelegramFloodWait.isFlood(message)) {
            val next = TelegramFloodWait.nextRetryAtMs(now, message)
            if (next > existing) {
                prefs.edit().putLong("logo_next_retry_at_ms", next).commit()
            }
        }
        scheduleSetupRetry(
            logoNextRetryAtMs() + TelegramFloodWait.BUFFER_MS
        )
        return TelegramFloodWait.logoCalmMessageForRemaining(
            logoFloodRemainingMs()
        )
    }

    private fun clearLogoFloodPause() {
        if (logoNextRetryAtMs() != 0L) {
            prefs.edit().remove("logo_next_retry_at_ms").commit()
        }
    }

    /** Calm one-line status for the current flood pause. */
    private fun floodCalmMessage(layout: StorageLayout): String {
        val missingTitle = StorageCategory.entries
            .firstOrNull { (layout.roomChatIds[it] ?: 0L) == 0L }?.roomTitle
            ?: if (layout.allBackupChatId == 0L) ALL_BACKUP_TITLE else null
        return TelegramFloodWait.calmMessageForRemaining(
            missingTitle, floodPauseRemainingMs()
        )
    }

    @Volatile private var scheduledSetupRetryAtMs: Long = 0L

    /**
     * Schedules ONE automatic setup run at [atMs] (flood deadline
     * or duplicate-cleanup continuation), so the tab still updates
     * to 6/6 and cleanup continues without the owner reopening
     * anything. Repeated calls for the same/earlier time join it.
     */
    private fun scheduleSetupRetry(atMs: Long) {
        val now = System.currentTimeMillis()
        val target = maxOf(atMs, now + 1000L)
        synchronized(setupLock) {
            if (scheduledSetupRetryAtMs in (now + 1)..target) return
            scheduledSetupRetryAtMs = target
        }
        mainHandler.postDelayed({
            synchronized(setupLock) {
                if (scheduledSetupRetryAtMs == target) {
                    scheduledSetupRetryAtMs = 0L
                }
            }
            if (manager.isAuthorized) ensureStorage { }
        }, target - now)
    }

    private fun persistLayout(layout: StorageLayout) {
        val rooms = JSONObject()
        layout.roomChatIds.forEach { (category, id) -> rooms.put(category.name, id) }
        val sectors = JSONObject()
        layout.sectorTopicIds.forEach { (key, id) -> sectors.put(key, id) }
        val pendingMigrations = JSONObject()
        layout.pendingChannelMigrations.forEach { (key, ids) ->
            if (ids.isNotEmpty()) pendingMigrations.put(key, JSONArray(ids))
        }
        prefs.edit()
            .putInt("chat_folder_id", layout.chatFolderId)
            .putString("rooms", rooms.toString())
            .putLong("all_backup_chat_id", layout.allBackupChatId)
            .putString("sector_topics", sectors.toString())
            .putString("chat_folder_warning", layout.chatFolderWarning)
            .putString("topic_cleanup_status", layout.topicCleanupStatus)
            .putString("logo_status", layout.logoStatus)
            .putString("logo_done_chat_ids", layout.logoDoneChatIds.joinToString(","))
            .putString("migration_status", layout.migrationStatus)
            .putString(
                "verified_group_chat_ids",
                layout.verifiedGroupChatIds.joinToString(",")
            )
            .putString("pending_channel_migrations", pendingMigrations.toString())
            .putLong("account_id", layout.accountId)
            .putString(
                "room_origins",
                JSONObject(layout.roomOrigins).toString()
            )
            .commit()
    }

    /** Prefs keys that together are one account's storage mapping. */
    private val mappingKeys = listOf(
        "chat_folder_id", "rooms", "all_backup_chat_id", "sector_topics",
        "chat_folder_warning", "topic_cleanup_status", "logo_status",
        "logo_done_chat_ids", "migration_status",
        "verified_group_chat_ids", "pending_channel_migrations",
        "room_origins", "folder_topics", "migration_copied_message_ids",
        "half_finished_room_chat_ids", "setup_next_retry_at_ms",
        "logo_next_retry_at_ms"
    )

    /**
     * Makes the persisted mapping belong to [accountId] before setup
     * reads it. Same account (or a legacy mapping with no account id,
     * which this account adopts after verification): nothing moves.
     * Different account: the previous account's whole mapping (groups,
     * topics, chat folder tab, folder topics, migration state) is
     * archived under its own account id and this account's archived
     * mapping, if any, is restored; otherwise setup starts from an
     * empty mapping and adopts this account's existing TeleCloud
     * groups by search. Another account's chat ids are never reused.
     */
    private fun swapAccountMapping(accountId: Long) {
        if (accountId == 0L) return
        val mappedAccountId = prefs.getLong("account_id", 0L)
        if (mappedAccountId == accountId) return
        if (mappedAccountId == 0L) {
            // Legacy mapping: key it to this account. ensureRoom still
            // verifies every mapped chat with Telegram before use, and
            // a chat that is not this account's fails that check
            // instead of being silently used.
            prefs.edit().putLong("account_id", accountId).commit()
            return
        }
        val editor = prefs.edit()
        // Archive the outgoing account's mapping.
        val outgoing = JSONObject()
        mappingKeys.forEach { key ->
            when (val value = prefs.all[key]) {
                is String -> outgoing.put(key, value)
                is Int -> outgoing.put(key, value)
                is Long -> outgoing.put(key, value)
                else -> Unit
            }
        }
        editor.putString("account_mapping_$mappedAccountId", outgoing.toString())
        // Clear, then restore this account's archived mapping if any.
        mappingKeys.forEach { editor.remove(it) }
        val incomingRaw = prefs.getString("account_mapping_$accountId", null)
        if (incomingRaw != null) {
            try {
                val incoming = JSONObject(incomingRaw)
                mappingKeys.forEach { key ->
                    when (val value = incoming.opt(key)) {
                        is String -> editor.putString(key, value)
                        is Int -> editor.putInt(key, value)
                        is Long -> editor.putLong(key, value)
                        is Number -> {
                            if (key == "chat_folder_id") {
                                editor.putInt(key, value.toInt())
                            } else {
                                editor.putLong(key, value.toLong())
                            }
                        }
                        else -> Unit
                    }
                }
            } catch (_: Exception) { }
        }
        editor.putLong("account_id", accountId)
        editor.commit()
        chatIndex = null
        chatIndexComplete = false
        chatIndexAtMs = 0L
    }

    /**
     * Signed-in account id, asking Telegram when the manager has not
     * recorded it yet (login publishes AUTHORIZED before GetMe
     * returns, so setup can start before the id is known). Callback
     * gets 0 only when Telegram itself did not answer, in which case
     * setup must not create anything blind.
     */
    private fun resolveAccountId(callback: (Long) -> Unit) {
        val known = manager.currentUserIdOrZero
        if (known != 0L) {
            callback(known)
            return
        }
        send(TdApi.GetMe()) { result, _ ->
            callback((result as? TdApi.User)?.id ?: 0L)
        }
    }

    fun folderMappings(): List<FolderTopicMapping> {
        val raw = prefs.getString("folder_topics", "[]") ?: "[]"
        return try {
            val array = JSONArray(raw)
            (0 until array.length()).mapNotNull { index ->
                val item = array.optJSONObject(index) ?: return@mapNotNull null
                val category = try {
                    StorageCategory.valueOf(item.optString("category", "OTHERS"))
                } catch (_: Exception) { StorageCategory.OTHERS }
                val key = item.optString("folderKey", "")
                val roomChatId = item.optLong("roomChatId", 0L)
                val topicId = item.optInt("topicId", 0)
                val mappingAccountId = item.optLong("accountId", 0L)
                val signedInId = manager.currentUserIdOrZero
                if (key.isBlank() || roomChatId == 0L || topicId == 0) null
                else if (mappingAccountId != 0L && signedInId != 0L &&
                    mappingAccountId != signedInId
                ) {
                    // Another account's topic: never reuse it.
                    null
                } else FolderTopicMapping(
                    key, item.optString("folderName", key), category,
                    roomChatId, topicId, mappingAccountId
                )
            }
        } catch (_: Exception) { emptyList() }
    }

    fun folderMapping(folderKey: String): FolderTopicMapping? =
        folderMappings().firstOrNull { it.folderKey == folderKey }

    private fun persistFolderMapping(mapping: FolderTopicMapping) {
        val next = folderMappings().filterNot { it.folderKey == mapping.folderKey } + mapping
        val array = JSONArray()
        next.forEach { item ->
            array.put(
                JSONObject()
                    .put("folderKey", item.folderKey)
                    .put("folderName", item.folderName)
                    .put("category", item.category.name)
                    .put("roomChatId", item.roomChatId)
                    .put("topicId", item.topicId)
                    .put("accountId", item.accountId)
            )
        }
        prefs.edit().putString("folder_topics", array.toString()).commit()
    }

    /** Forgets the local mapping only; the Telegram topic is not deleted. */
    fun forgetFolder(folderKey: String) {
        val next = folderMappings().filterNot { it.folderKey == folderKey }
        val array = JSONArray()
        next.forEach { item ->
            array.put(
                JSONObject()
                    .put("folderKey", item.folderKey)
                    .put("folderName", item.folderName)
                    .put("category", item.category.name)
                    .put("roomChatId", item.roomChatId)
                    .put("topicId", item.topicId)
                    .put("accountId", item.accountId)
            )
        }
        prefs.edit().putString("folder_topics", array.toString()).commit()
    }

    // ---------- low-level send helpers ----------

    private fun <T> post(callback: (StorageResult<T>) -> Unit, result: StorageResult<T>) {
        mainHandler.post { callback(result) }
    }

    private fun notReadyMessage(): String =
        if (!manager.isAuthorized) "Telegram is not connected. Sign in first."
        else "Telegram client is not ready yet. Try again in a moment."

    /**
     * Sends one function; Failure carries Telegram's own error
     * message. [recordSetupFlood] is false only for the cosmetic
     * group-logo upload, whose flood wait is tracked separately
     * and must not pause groups, backup or the tab.
     */
    private fun send(
        function: TdApi.Function<*>,
        recordSetupFlood: Boolean = true,
        handler: (TdApi.Object?, String?) -> Unit
    ) {
        if (!manager.isAuthorized) { handler(null, notReadyMessage()); return }
        val sent = manager.sendRaw(function) { result ->
            if (result is TdApi.Error) {
                // Persist the flood deadline at the source, whichever
                // setup step hit it, so no retry (this run, the next
                // ensureStorage call, or after a restart) mutates
                // anything before Telegram's retry-after time.
                if (recordSetupFlood) recordFloodWait(result.message)
                handler(null, result.message)
            } else handler(result, null)
        }
        if (!sent) handler(null, notReadyMessage())
    }

    // ---------- ensure rooms + chat folder tab ----------

    // Setup runs once at a time; extra callers (login hook + manual button
    // + upload) join the same run instead of racing to create duplicates.
    private val setupLock = Any()
    private var setupRunning = false
    private val setupWaiters = mutableListOf<(StorageResult<StorageLayout>) -> Unit>()
    private val setupProgressListeners = mutableListOf<(SetupProgress) -> Unit>()
    // Existing chats indexed by exact title once per setup run, for adopting
    // groups created by an earlier install/run when the mapping was lost.
    private var chatIndex: List<TdApi.Chat>? = null
    // True when the chat index provably covers the account (both chat
    // lists fully loaded, or the server title search answered), so
    // "no existing TeleCloud group" is a checked fact and creating
    // one cannot duplicate a group the index simply had not loaded.
    private var chatIndexComplete: Boolean = false
    private var chatIndexAtMs: Long = 0L

    fun ensureStorage(callback: (StorageResult<StorageLayout>) -> Unit) =
        ensureStorage(onProgress = {}, callback = callback)

    /**
     * Creates whatever is missing, in this order, with visible progress:
     * 1. the 6 separate private forum GROUPS (Photos, Videos, Audio,
     *    Documents, Others, All Backup), each verified with Telegram as
     *    isChannel = false and isForum = true before it is used;
     * 2. the one default topic inside each group;
     * 3. one topic per existing user folder, in its matching group;
     * 4. cleanup of extra default topics an older version created;
     * 5. migration of files out of any old CHANNELS an earlier bug
     *    created instead of groups (see [migrateChannelSources]);
     * 6. the TeleCloud logo on each group;
     * 7. the "TeleCloud" chat folder tab, verified via GetChatFolder to
     *    really contain all 6 group ids.
     *
     * Failure propagation: a failure in an earlier step never silently
     * skips the tab step. Failures are collected, the remaining steps
     * still run (everything is idempotent and resumable), the tab step
     * always runs last, and only then is the collected failure
     * reported with the partial layout and the real tab outcome. The
     * tab itself is the one optional piece: if Telegram refuses it
     * (for example the chat folder limit), groups/topics still succeed
     * and the exact reason plus what to do is kept in
     * [StorageLayout.chatFolderWarning]; setup never claims the tab
     * holds the groups while that warning is set, and the tab can be
     * retried on its own via [retryChatFolderTab].
     *
     * Old channels: a mapped or exact-title chat that Telegram reports
     * as a channel (ChatTypeSupergroup.isChannel = true) is never used
     * as a group. A proper forum group is adopted or created instead,
     * its topics, logo and tab membership are recreated by the steps
     * above, and the channel's files are copied into the matching
     * group topics. The old channel is deleted only when every file
     * was copied and it is proven app-created; otherwise it is kept
     * and named exactly in [StorageLayout.migrationStatus]. User files
     * are never silently deleted.
     */
    fun ensureStorage(
        onProgress: (SetupProgress) -> Unit,
        callback: (StorageResult<StorageLayout>) -> Unit
    ) = ensureStorageAttempt(1, onProgress, callback)

    private fun ensureStorageAttempt(
        attempt: Int,
        onProgress: (SetupProgress) -> Unit,
        callback: (StorageResult<StorageLayout>) -> Unit
    ) {
        ensureStorageOnce(onProgress) { result ->
            val partial = (result as? StorageResult.Failure)?.partial
            when {
                result is StorageResult.Failure && isFloodPaused() -> {
                    // Flood wait: NO retry on the short backoff. One
                    // automatic run is scheduled at Telegram's
                    // retry-after time; the caller gets the one calm
                    // status line now instead of a hanging callback
                    // or a repeated error wall.
                    val calm = floodCalmMessage(partial ?: layout())
                    scheduleSetupRetry(
                        setupNextRetryAtMs() + TelegramFloodWait.BUFFER_MS
                    )
                    onProgress(SetupProgress(calm, 0, 1, isWarning = true))
                    callback(StorageResult.Failure(calm, partial))
                }
                result is StorageResult.Failure &&
                    AutoSetupRetry.shouldRetry(attempt, partial?.isSetUp == true) -> {
                    // Never ask the owner to run setup: retry
                    // automatically with exponential backoff.
                    // Adoption is idempotent, so a retry reuses the
                    // existing 6 forum groups and creates only what
                    // is truly missing.
                    onProgress(
                        SetupProgress(
                            "Setting up your TeleCloud groups automatically.",
                            0, 1
                        )
                    )
                    mainHandler.postDelayed(
                        { ensureStorageAttempt(attempt + 1, onProgress, callback) },
                        AutoSetupRetry.retryDelayMs(
                            attempt, System.currentTimeMillis(),
                            setupNextRetryAtMs()
                        )
                    )
                }
                else -> callback(result)
            }
        }
    }

    private fun ensureStorageOnce(
        onProgress: (SetupProgress) -> Unit,
        callback: (StorageResult<StorageLayout>) -> Unit
    ) {
        synchronized(setupLock) {
            if (setupRunning) {
                setupWaiters.add(callback)
                setupProgressListeners.add(onProgress)
                return
            }
            setupRunning = true
        }
        if (!manager.isAuthorized) {
            finishSetup(StorageResult.Failure(notReadyMessage(), layout()), onProgress, callback)
            return
        }
        // Account first: the mapping is keyed by account id, and a
        // different account's mapping is swapped out before anything
        // is read, verified, adopted or created. Without a known
        // account id nothing is created blind.
        resolveAccountId { accountId ->
            if (accountId == 0L) {
                finishSetup(
                    StorageResult.Failure(
                        "Telegram did not say which account is signed in, " +
                            "so TeleCloud storage was not changed. " +
                            "TeleCloud will retry automatically.",
                        layout()
                    ),
                    onProgress, callback
                )
                return@resolveAccountId
            }
            swapAccountMapping(accountId)
            proceedEnsureStorage(accountId, onProgress, callback)
        }
    }

    private fun proceedEnsureStorage(
        accountId: Long,
        onProgress: (SetupProgress) -> Unit,
        callback: (StorageResult<StorageLayout>) -> Unit
    ) {
        // Flood gate: while Telegram's retry-after time is still in
        // the future, setup attempts NO mutation at all (no group
        // creation, upgrade, forum toggle, topic, logo, tab edit or
        // duplicate deletion), however often ensureStorage is
        // called. One automatic run is scheduled at the deadline;
        // an already-complete layout is returned as-is.
        if (isFloodPaused()) {
            val pausedLayout = layout()
            // The cosmetic group logo is not part of readiness:
            // a logo flood wait never makes a ready layout fail.
            val fullyReady = pausedLayout.isSetUp &&
                pausedLayout.hasDefaultTopics &&
                pausedLayout.allGroupsVerified &&
                pausedLayout.hasChatFolderTab &&
                pausedLayout.chatFolderWarning.isBlank() &&
                pausedLayout.pendingChannelMigrations.isEmpty()
            if (fullyReady) {
                finishSetup(
                    StorageResult.Success(pausedLayout), onProgress, callback
                )
            } else {
                scheduleSetupRetry(
                    setupNextRetryAtMs() + TelegramFloodWait.BUFFER_MS
                )
                val calm = floodCalmMessage(pausedLayout)
                mainHandler.post {
                    onProgress(SetupProgress(calm, 0, 1, isWarning = true))
                }
                finishSetup(
                    StorageResult.Failure(calm, pausedLayout),
                    onProgress, callback
                )
            }
            return
        }
        // The chat index is cached for a few minutes (see
        // loadChatIndex) so repeat setup runs in one process do not
        // reload every chat list; account swaps and setup failures
        // clear it.
        val current = layout()
        val roomOrigins = current.roomOrigins.toMutableMap()
        val rooms = current.roomChatIds.toMutableMap()
        var allBackupChatId = current.allBackupChatId
        val sectorTopicIds = current.sectorTopicIds.toMutableMap()
        var chatFolderId = current.chatFolderId
        var chatFolderWarning = current.chatFolderWarning
        var topicCleanupStatus = current.topicCleanupStatus
        var logoStatus = current.logoStatus
        val logoDoneChatIds = current.logoDoneChatIds.toMutableSet()
        var migrationStatus = current.migrationStatus
        val verifiedGroupChatIds = current.verifiedGroupChatIds.toMutableSet()
        val pendingMigrations = current.pendingChannelMigrations
            .mapValues { it.value.toMutableList() }.toMutableMap()
        // Old channels found this run, plus every id the tab must drop.
        val migrationSources = mutableListOf<ChannelMigrationSource>()
        val tabRemoveChatIds = mutableSetOf<Long>()
        pendingMigrations.values.forEach { tabRemoveChatIds.addAll(it) }
        // Earlier-step failures: collected, reported after the tab step.
        val failures = mutableListOf<String>()

        // Work list: each category group separately, All Backup last.
        val work = mutableListOf<Triple<String, StorageCategory?, String>>()
        StorageCategory.entries.forEach { work.add(Triple(it.name, it, it.roomTitle)) }
        work.add(Triple(StorageRouting.ALL_BACKUP_KEY, null, ALL_BACKUP_TITLE))
        fun roomChatId(category: StorageCategory?): Long =
            if (category != null) rooms[category] ?: 0L else allBackupChatId

        // Existing user folders get their topic backfilled during setup
        // only when their group is already known: a topic mapping exists
        // (group fixed), or the folder was created from a category
        // screen. A generic folder with no topic yet is left alone here;
        // its topic is created in the group matching its first upload.
        val allFolders = try {
            CloudFolderStore(appContext).load()
        } catch (_: Exception) { emptyList() }
        val foldersToBackfill = allFolders.filter { folder ->
            folderMapping(folder.id) != null ||
                StorageRouting.categoryForFolderContext(folder.category) != null
        }
        val genericFoldersWaiting = allFolders.size - foldersToBackfill.size
        val totalSteps = work.size * 2 +
            StorageRouting.DEFAULT_TOPICS.values.sumOf { it.size } +
            StorageRouting.LEGACY_EXTRA_TOPICS.values.sumOf { it.size } +
            foldersToBackfill.size +
            pendingMigrations.values.sumOf { it.size } + 1
        var completedSteps = 0
        fun progress(message: String, warning: Boolean = false) {
            val event = SetupProgress(
                SetupErrorText.short(message),
                completedSteps, totalSteps, warning
            )
            mainHandler.post {
                onProgress(event)
                synchronized(setupLock) { setupProgressListeners.toList() }
                    .forEach { it(event) }
            }
        }
        fun snapshot(): StorageLayout {
            val currentRoomIds = work.map { roomChatId(it.second) }
                .filter { it != 0L }.toSet()
            return StorageLayout(
                chatFolderId, rooms.toMap(), allBackupChatId,
                sectorTopicIds.toMap(), chatFolderWarning, topicCleanupStatus,
                logoStatus, logoDoneChatIds.toSet(), migrationStatus,
                verifiedGroupChatIds.intersect(currentRoomIds),
                pendingMigrations.filterValues { it.isNotEmpty() }
                    .mapValues { it.value.distinct() },
                accountId = accountId,
                roomOrigins = roomOrigins.toMap()
            )
        }

        // A flood wait hit mid-run stops every remaining phase at
        // once: no further mutation is attempted in this run, the
        // partial layout (including any half-finished room id) is
        // already persisted, and one automatic run is scheduled at
        // Telegram's retry-after time to finish, tab included.
        fun finishFloodPaused() {
            persistLayout(snapshot())
            scheduleSetupRetry(
                setupNextRetryAtMs() + TelegramFloodWait.BUFFER_MS
            )
            val calm = floodCalmMessage(snapshot())
            progress(calm, warning = true)
            finishSetup(
                StorageResult.Failure(calm, snapshot()), onProgress, callback
            )
        }

        // Last phase, always runs: TeleCloud tab, verified to hold all
        // 6 groups. A tab failure is a warning with the exact Telegram
        // error and what to do, never a fake success; collected earlier
        // failures are reported only after this step has run.
        fun tabPhase() {
            if (isFloodPaused()) { finishFloodPaused(); return }
            progress("Putting the 6 groups into the \"$CHAT_FOLDER_NAME\" tab")
            ensureChatFolderTab(snapshot(), tabRemoveChatIds) { result ->
                when (result) {
                    is StorageResult.Success -> {
                        chatFolderId = result.value.chatFolderId
                        chatFolderWarning = ""
                    }
                    is StorageResult.Failure -> {
                        chatFolderWarning = result.message
                        // Keep a real tab id Telegram returned, but the
                        // warning stays, so the tab is not claimed to
                        // hold the 6 groups until a retry confirms it.
                        result.partial?.chatFolderId
                            ?.takeIf { it != 0 }?.let { chatFolderId = it }
                    }
                }
                completedSteps++
                persistLayout(snapshot())
                val tabOutcome = if (chatFolderWarning.isBlank()) {
                    "TeleCloud tab: created with all 6 groups inside it."
                } else {
                    "TeleCloud tab: not confirmed. $chatFolderWarning"
                }
                if (failures.isEmpty()) {
                    clearFloodPause()
                    progress(
                        if (chatFolderWarning.isBlank())
                            "TeleCloud storage is ready: 6 groups, each with its " +
                                "default topic, in the \"$CHAT_FOLDER_NAME\" tab."
                        else
                            "Groups and default topics are ready. $tabOutcome",
                        warning = chatFolderWarning.isNotBlank()
                    )
                    finishSetup(StorageResult.Success(snapshot()), onProgress, callback)
                } else {
                    val message = SetupErrorText.short(
                        failures.distinct().joinToString(" ") + " " + tabOutcome
                    )
                    progress(message, warning = true)
                    finishSetup(
                        StorageResult.Failure(message, snapshot()), onProgress, callback
                    )
                }
            }
        }

        // Phase 6: TeleCloud logo as every group's profile photo.
        // The logo is cosmetic: a logo failure (flood wait above
        // all) is kept only as the one calm logoStatus line for
        // the Cloud setup card. It never enters [failures], never
        // fails setup, and never blocks groups, backup or the tab
        // step, which always runs next. A logo flood wait stops
        // the remaining logo attempts this run (each would flood
        // again) and retries itself at the logo deadline.
        // Idempotent: recorded groups are skipped.
        var logoFailed = false
        lateinit var logoStep: (Int) -> Unit
        logoStep = { index ->
            if (isFloodPaused()) {
                finishFloodPaused()
            } else if (isLogoFloodPaused()) {
                logoStatus = TelegramFloodWait
                    .logoCalmMessageForRemaining(logoFloodRemainingMs())
                scheduleSetupRetry(
                    logoNextRetryAtMs() + TelegramFloodWait.BUFFER_MS
                )
                completedSteps += work.size - index
                persistLayout(snapshot())
                progress(logoStatus, warning = true)
                tabPhase()
            } else if (index >= work.size) {
                if (!logoFailed) {
                    clearLogoFloodPause()
                    logoStatus = "Group logo: TeleCloud logo is set on all 6 groups."
                }
                persistLayout(snapshot())
                tabPhase()
            } else {
                val (_, category, title) = work[index]
                val chatId = roomChatId(category)
                when {
                    chatId == 0L -> {
                        completedSteps++
                        progress("TeleCloud logo skipped for $title: group is missing", true)
                        logoStep(index + 1)
                    }
                    chatId in logoDoneChatIds -> {
                        // A persisted "logo done" record is not proof:
                        // if Telegram shows no photo (letter avatar),
                        // upload again instead of skipping forever.
                        chatHasPhoto(chatId) { hasPhoto ->
                            if (hasPhoto) {
                                completedSteps++
                                progress("TeleCloud logo already set on $title")
                                logoStep(index + 1)
                            } else {
                                logoDoneChatIds.remove(chatId)
                                progress(
                                    "TeleCloud logo missing on $title, " +
                                        "uploading it again"
                                )
                                logoStep(index)
                            }
                        }
                    }
                    else -> {
                        progress("Uploading the TeleCloud logo to $title")
                        ensureGroupLogo(chatId, title) { result ->
                            when (result) {
                                is StorageResult.Success -> {
                                    logoDoneChatIds.add(chatId)
                                    completedSteps++
                                    persistLayout(snapshot())
                                    progress("TeleCloud logo set on $title")
                                    mainHandler.postDelayed({ logoStep(index + 1) }, 300L)
                                }
                                is StorageResult.Failure -> {
                                    // Calm one line, setup card only;
                                    // groups/backup/tab continue.
                                    logoFailed = true
                                    logoStatus = SetupErrorText.short(
                                        result.message
                                    )
                                    completedSteps++
                                    persistLayout(snapshot())
                                    progress(logoStatus, warning = true)
                                    if (isLogoFloodPaused()) {
                                        // Skip the remaining logos
                                        // this run; tab still runs.
                                        completedSteps +=
                                            work.size - index - 1
                                        persistLayout(snapshot())
                                        tabPhase()
                                    } else {
                                        logoStep(index + 1)
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        // Phase 5: move files out of old channels into the proper
        // group topics. Runs after topics exist, before logo and tab,
        // so tab membership is built from the groups only.
        fun migrationPhase() {
            if (isFloodPaused()) { finishFloodPaused(); return }
            if (migrationSources.isEmpty()) {
                migrationStatus = "Duplicate check: no old TeleCloud channels " +
                    "or duplicate groups were found. All rooms are groups."
                persistLayout(snapshot())
                progress(migrationStatus)
                logoStep(0)
                return
            }
            progress(
                "Checking ${migrationSources.size} old channel or duplicate " +
                    "group(s) and moving " +
                    "their files into the proper groups"
            )
            migrateChannelSources(
                migrationSources.distinctBy { it.oldChatId },
                snapshot(),
                sectorTopicIds,
                onStatus = { progress(it) },
                onSourceDone = { source, stillPending ->
                    completedSteps++
                    val pending = pendingMigrations.getOrPut(source.roomKey) {
                        mutableListOf()
                    }
                    if (stillPending) {
                        if (source.oldChatId !in pending) pending.add(source.oldChatId)
                    } else {
                        pending.remove(source.oldChatId)
                    }
                    persistLayout(snapshot())
                }
            ) { outcome ->
                migrationStatus = outcome.status
                if (outcome.deferredCleanup) {
                    // Small-batch duplicate cleanup continues by
                    // itself; the owner never has to reopen setup.
                    scheduleSetupRetry(
                        System.currentTimeMillis() +
                            DuplicateGroupCleanup.CONTINUATION_DELAY_MS
                    )
                }
                if (outcome.failed) failures.add(outcome.status)
                persistLayout(snapshot())
                progress(outcome.status, warning = outcome.failed)
                logoStep(0)
            }
        }

        // Phase 4: best-effort cleanup of the extra default topics an
        // older version created. Never fails setup; the result is
        // persisted and shown in the setup card exactly as it happened.
        fun cleanupPhase() {
            if (isFloodPaused()) { finishFloodPaused(); return }
            progress("Checking for extra topics from the older layout")
            cleanupLegacyExtraTopics(snapshot(), sectorTopicIds,
                onEachChecked = { message ->
                    completedSteps++
                    persistLayout(snapshot())
                    progress(message)
                }
            ) { status ->
                topicCleanupStatus = status
                persistLayout(snapshot())
                progress(status)
                migrationPhase()
            }
        }

        // Phase 3b: folder-topic rediscovery after a reinstall.
        // Local folders and topic mappings are gone, but the
        // folder topics still exist inside the adopted groups;
        // without this the folders (and their files) look deleted
        // and everything appears new. Only on the fresh-install
        // signature (no local folders, no mappings) so a folder
        // deleted on this device is never resurrected, and only
        // topics the signed-in user created. Folder colour,
        // star and parent are local-only and honestly reset.
        fun rediscoverFolderTopicsPhase() {
            if (isFloodPaused()) { finishFloodPaused(); return }
            val store = try {
                CloudFolderStore(appContext)
            } catch (_: Exception) { null }
            val localFolders = try {
                store?.load().orEmpty()
            } catch (_: Exception) { emptyList() }
            if (store == null || !TeleCloudAdoption
                    .shouldRediscoverFolderTopics(
                        localFolders.size, folderMappings().size
                    )
            ) {
                cleanupPhase()
                return
            }
            val categoryRooms = StorageCategory.entries.mapNotNull {
                category ->
                roomChatId(category).takeIf { it != 0L }
                    ?.let { category to it }
            }
            if (categoryRooms.isEmpty()) {
                cleanupPhase()
                return
            }
            progress("Looking for your existing folder topics")
            val rediscovered = mutableListOf<TeleCloudFolder>()
            val rediscoveredMappings =
                mutableListOf<FolderTopicMapping>()
            var allRoomsListed = true
            var roomIndex = 0
            lateinit var nextRoom: () -> Unit
            nextRoom = {
                if (roomIndex >= categoryRooms.size) {
                    // Persist only on a complete scan: a partial
                    // save would end the fresh-install signature
                    // and strand the remaining rooms' folders.
                    if (allRoomsListed && rediscovered.isNotEmpty()) {
                        rediscoveredMappings.forEach {
                            persistFolderMapping(it)
                        }
                        try {
                            store.save(rediscovered)
                        } catch (_: Exception) { }
                        progress(
                            "Found ${rediscovered.size} existing " +
                                "folder(s) in your TeleCloud groups"
                        )
                    }
                    cleanupPhase()
                } else {
                    val (category, chatId) = categoryRooms[roomIndex++]
                    val defaultName = StorageRouting
                        .defaultSectorFor(category.name)
                    val defaultId = sectorTopicIds[
                        StorageRouting.sectorKey(category.name, defaultName)
                    ] ?: 0
                    val legacyNames = StorageRouting
                        .LEGACY_EXTRA_TOPICS[category.name]
                        .orEmpty().toSet()
                    listForumTopics(chatId, "") { listed ->
                        if (listed is StorageResult.Failure) {
                            allRoomsListed = false
                        }
                        val topics = (listed as? StorageResult.Success)
                            ?.value.orEmpty()
                        topics.forEach { topic ->
                            val candidate = TeleCloudAdoption
                                .TopicCandidate(
                                    topicId = topic.info.forumTopicId,
                                    name = topic.info.name,
                                    isGeneral = topic.info.isGeneral,
                                    isClosed = topic.info.isClosed,
                                    creatorIsSelf =
                                        (topic.info.creatorId
                                            as? TdApi.MessageSenderUser)
                                            ?.userId ==
                                            manager.currentUserIdOrZero &&
                                            manager.currentUserIdOrZero != 0L,
                                    lastMessageIsFile = false,
                                    lastMessageDate =
                                        topic.lastMessage?.date ?: 0
                                )
                            if (TeleCloudAdoption
                                    .isRediscoverableFolderTopic(
                                        candidate, defaultId,
                                        defaultName, legacyNames
                                    )
                            ) {
                                val folderId = TeleCloudAdoption
                                    .rediscoveredFolderId(
                                        chatId, topic.info.forumTopicId
                                    )
                                rediscovered.add(
                                    TeleCloudFolder(
                                        id = folderId,
                                        name = topic.info.name,
                                        colorArgb = TeleCloudFolderPalette[
                                            (folderId.hashCode()
                                                .mod(
                                                    TeleCloudFolderPalette.size
                                                ))
                                        ],
                                        createdAt =
                                            topic.info.creationDate
                                                .toLong() * 1000L,
                                        category =
                                            category.name.lowercase()
                                    )
                                )
                                rediscoveredMappings.add(
                                    FolderTopicMapping(
                                        folderId, topic.info.name,
                                        category, chatId,
                                        topic.info.forumTopicId,
                                        manager.currentUserIdOrZero
                                            .takeIf { it != 0L }
                                            ?: accountId
                                    )
                                )
                            }
                        }
                        nextRoom()
                    }
                }
            }
            nextRoom()
        }

        // Phase 3: one separate topic per existing user folder, inside
        // the matching category group. A folder whose mapping pointed
        // at an old channel gets its topic recreated in the new group
        // here; its files are moved by the migration phase.
        lateinit var folderStep: (Int) -> Unit
        folderStep = { index ->
            if (isFloodPaused()) {
                finishFloodPaused()
            } else if (index >= foldersToBackfill.size) {
                if (genericFoldersWaiting > 0) {
                    progress(
                        "$genericFoldersWaiting folder(s) have no topic yet. " +
                            "Each gets its topic in the group matching the " +
                            "first file uploaded into it."
                    )
                }
                rediscoverFolderTopicsPhase()
            } else {
                val folder = foldersToBackfill[index]
                val category = folderMapping(folder.id)?.category
                    ?: StorageRouting.categoryForFolderContext(folder.category)
                    ?: StorageCategory.OTHERS
                if (roomChatId(category) == 0L) {
                    // Never call ensureFolderTopic here: it would try to
                    // start setup again and deadlock this run. The group
                    // failure is already recorded; tab still runs last.
                    completedSteps++
                    val message = "Topic for folder \"${folder.name}\" was " +
                        "not created because the ${category.roomTitle} " +
                        "group is missing."
                    failures.add(message)
                    progress(message, warning = true)
                    folderStep(index + 1)
                } else {
                progress(
                    "Checking topic for folder \"${folder.name}\" in ${category.roomTitle}"
                )
                ensureFolderTopic(folder.id, folder.name, category) { result ->
                    completedSteps++
                    when (result) {
                        is StorageResult.Success -> progress(
                            "Folder \"${folder.name}\" has its own topic in " +
                                category.roomTitle
                        )
                        is StorageResult.Failure -> {
                            val message = "Could not create the topic for folder " +
                                "\"${folder.name}\" in ${category.roomTitle}: " +
                                result.message
                            failures.add(message)
                            progress(message, warning = true)
                        }
                    }
                    folderStep(index + 1)
                }
                }
            }
        }

        // Phase 2: the one default topic inside each group.
        lateinit var topicStep: (Int) -> Unit
        topicStep = { index ->
            if (isFloodPaused()) {
                finishFloodPaused()
            } else if (index >= work.size) {
                folderStep(0)
            } else {
                val (roomKey, category, title) = work[index]
                val chatId = roomChatId(category)
                val topics = StorageRouting.DEFAULT_TOPICS[roomKey].orEmpty()
                if (chatId == 0L) {
                    completedSteps += topics.size
                    progress("Default topic skipped for $title: group is missing", true)
                    topicStep(index + 1)
                } else {
                    progress("Checking the default topic in $title")
                    ensureSectorTopics(roomKey, title, chatId, topics, sectorTopicIds,
                        onEachDone = { topic ->
                            completedSteps++
                            persistLayout(snapshot())
                            progress("Default topic \"$topic\" is ready in $title")
                        },
                        onNote = { note -> progress(note) }
                    ) { result ->
                        when (result) {
                            is StorageResult.Success -> topicStep(index + 1)
                            is StorageResult.Failure -> {
                                failures.add(result.message)
                                progress(result.message, warning = true)
                                topicStep(index + 1)
                            }
                        }
                    }
                }
            }
        }

        // Phase 1: the six separate forum groups, each verified as a
        // group (not a channel) with forum topics on. A mapped or
        // exact-title channel is collected for migration and replaced
        // by a proper group; it is never used as the room.
        lateinit var roomStep: (Int) -> Unit
        roomStep = { index ->
            if (isFloodPaused()) {
                finishFloodPaused()
            } else if (index >= work.size) {
                topicStep(0)
            } else {
                val (roomKey, category, title) = work[index]
                val existingId = roomChatId(category)
                progress("Checking the $title group")
                ensureRoom(
                    roomKey, category, title, existingId,
                    pendingMigrations[roomKey].orEmpty(),
                    onStatus = { progress(it) }
                ) { result ->
                    completedSteps++
                    when (result) {
                        is StorageResult.Success -> {
                            val groupId = result.value.groupChatId
                            if (category != null) rooms[category] = groupId
                            else allBackupChatId = groupId
                            verifiedGroupChatIds.add(groupId)
                            // A pending id that turned out to be this
                            // very group, or proven gone, is not a
                            // migration source.
                            pendingMigrations[roomKey]?.remove(groupId)
                            result.value.clearedMigrationIds.forEach { clearedId ->
                                pendingMigrations[roomKey]?.remove(clearedId)
                            }
                            if (existingId != 0L && existingId != groupId) {
                                // Room moved from an old channel to a new
                                // group: old topic ids and logo record
                                // belong to the channel, not the group.
                                sectorTopicIds.keys
                                    .filter { it.startsWith("$roomKey|") }
                                    .forEach { sectorTopicIds.remove(it) }
                                logoDoneChatIds.remove(existingId)
                                verifiedGroupChatIds.remove(existingId)
                            }
                            result.value.migrationSources.forEach { source ->
                                if (migrationSources.none {
                                        it.oldChatId == source.oldChatId
                                    }
                                ) {
                                    migrationSources.add(source)
                                }
                                tabRemoveChatIds.add(source.oldChatId)
                                val pending = pendingMigrations.getOrPut(roomKey) {
                                    mutableListOf()
                                }
                                if (source.oldChatId !in pending) {
                                    pending.add(source.oldChatId)
                                }
                            }
                            if (result.value.origin.isNotBlank()) {
                                roomOrigins[roomKey] = result.value.origin
                            }
                            persistLayout(snapshot())
                            progress(
                                when (result.value.origin) {
                                    "created" ->
                                        "Created the $title group (verified forum group)"
                                    "found" ->
                                        "Found existing $title group, reusing it " +
                                            "(verified forum group)"
                                    else ->
                                        "$title group is ready (verified forum group)"
                                }
                            )
                        }
                        is StorageResult.Failure -> {
                            // Old channels ensureRoom proved are not
                            // usable as this room stay recorded as
                            // pending migration sources, and a mapped
                            // channel stops being claimed as the room.
                            // A plain transient verification error has
                            // no such proof, so the mapping is kept and
                            // no duplicate group is created on retry.
                            val provenSources =
                                result.partial?.migrationSources.orEmpty()
                            provenSources.forEach { source ->
                                if (migrationSources.none {
                                        it.oldChatId == source.oldChatId
                                    }
                                ) {
                                    migrationSources.add(source)
                                }
                                tabRemoveChatIds.add(source.oldChatId)
                                val pending = pendingMigrations.getOrPut(roomKey) {
                                    mutableListOf()
                                }
                                if (source.oldChatId !in pending) {
                                    pending.add(source.oldChatId)
                                }
                            }
                            result.partial?.clearedMigrationIds?.forEach { clearedId ->
                                pendingMigrations[roomKey]?.remove(clearedId)
                            }
                            if (existingId != 0L &&
                                provenSources.any { it.oldChatId == existingId }
                            ) {
                                if (category != null) rooms.remove(category)
                                else allBackupChatId = 0L
                                verifiedGroupChatIds.remove(existingId)
                            }
                            val message = "Could not set up the \"$title\" " +
                                "group: ${result.message}"
                            if (message !in failures) failures.add(message)
                            persistLayout(snapshot())
                            progress(message, warning = true)
                            if (result.partial?.createdChannel == true) {
                                // HARD STOP: Telegram just made a
                                // channel where a group was asked
                                // for. Creating the remaining rooms
                                // would repeat the same wrong
                                // creation (the v0.4.5 six-channel
                                // bug). Fail loudly with ONE short
                                // message; no topics, logo or tab
                                // step runs on channels.
                                val stopMessage = SetupErrorText.short(
                                    result.message
                                )
                                persistLayout(snapshot())
                                progress(stopMessage, warning = true)
                                finishSetup(
                                    StorageResult.Failure(
                                        stopMessage, snapshot()
                                    ),
                                    onProgress, callback
                                )
                                return@ensureRoom
                            }
                        }
                    }
                    roomStep(index + 1)
                }
            }
        }
        roomStep(0)
    }

    /**
     * Retries only the TeleCloud tab step, without redoing groups,
     * topics, migration or logo. Uses the persisted layout; the tab is
     * claimed only after GetChatFolder confirms all 6 group ids are
     * included and no old channel id remains in it.
     */
    fun retryChatFolderTab(
        onProgress: (SetupProgress) -> Unit = {},
        callback: (StorageResult<StorageLayout>) -> Unit
    ) {
        synchronized(setupLock) {
            if (setupRunning) {
                setupWaiters.add(callback)
                setupProgressListeners.add(onProgress)
                return
            }
            setupRunning = true
        }
        if (!manager.isAuthorized) {
            finishSetup(StorageResult.Failure(notReadyMessage(), layout()), onProgress, callback)
            return
        }
        // Same account keying as full setup: never edit a tab using
        // another account's group ids.
        resolveAccountId { accountId ->
            if (accountId == 0L) {
                finishSetup(
                    StorageResult.Failure(
                        "Telegram did not say which account is signed in, " +
                            "so the TeleCloud tab was not changed.",
                        layout()
                    ),
                    onProgress, callback
                )
                return@resolveAccountId
            }
            swapAccountMapping(accountId)
            proceedRetryChatFolderTab(accountId, onProgress, callback)
        }
    }

    private fun proceedRetryChatFolderTab(
        accountId: Long,
        onProgress: (SetupProgress) -> Unit,
        callback: (StorageResult<StorageLayout>) -> Unit
    ) {
        val current = layout().copy(accountId = accountId)
        if (isFloodPaused()) {
            // Tab edit is a setup mutation: paused like the rest,
            // resumed automatically at the flood deadline.
            scheduleSetupRetry(
                setupNextRetryAtMs() + TelegramFloodWait.BUFFER_MS
            )
            val calm = floodCalmMessage(current)
            mainHandler.post {
                onProgress(SetupProgress(calm, 0, 1, isWarning = true))
            }
            finishSetup(
                StorageResult.Failure(calm, current), onProgress, callback
            )
            return
        }
        val removeIds = current.pendingChannelMigrations.values.flatten().toSet()
        mainHandler.post {
            onProgress(SetupProgress("Putting the 6 groups into the \"$CHAT_FOLDER_NAME\" tab", 0, 1))
        }
        ensureChatFolderTab(current, removeIds) { result ->
            val next = when (result) {
                is StorageResult.Success ->
                    current.copy(chatFolderId = result.value.chatFolderId, chatFolderWarning = "")
                is StorageResult.Failure -> current.copy(
                    chatFolderId = result.partial?.chatFolderId
                        ?.takeIf { it != 0 } ?: current.chatFolderId,
                    chatFolderWarning = result.message
                )
            }
            persistLayout(next)
            mainHandler.post {
                onProgress(
                    SetupProgress(
                        if (next.chatFolderWarning.isBlank())
                            "TeleCloud tab: created with all 6 groups inside it."
                        else "TeleCloud tab: not confirmed. ${next.chatFolderWarning}",
                        1, 1, next.chatFolderWarning.isNotBlank()
                    )
                )
            }
            // Same contract as full setup: tab refusal is a warning on
            // a Success layout, with the exact reason persisted.
            finishSetup(StorageResult.Success(next), onProgress, callback)
        }
    }

    /** Sets the TeleCloud logo as a group's profile photo via TDLib. */
    private fun ensureGroupLogo(
        chatId: Long,
        title: String,
        callback: (StorageResult<Unit>) -> Unit
    ) {
        // Only the logo's own flood deadline gates the logo; the
        // setup flood pause is for group/topic/tab mutations and
        // is checked by the caller before this phase runs.
        if (isLogoFloodPaused()) {
            callback(
                StorageResult.Failure(
                    TelegramFloodWait.logoCalmMessageForRemaining(
                        logoFloodRemainingMs()
                    )
                )
            )
            return
        }
        if (chatId == 0L) {
            callback(StorageResult.Failure("The $title group is missing."))
            return
        }
        val logoFile = try {
            val decoded = BitmapFactory.decodeResource(
                appContext.resources, R.drawable.telecloud_logo
            ) ?: throw IllegalStateException("logo image could not be read")
            val side = minOf(decoded.width, decoded.height)
            val square = Bitmap.createBitmap(
                decoded, (decoded.width - side) / 2, (decoded.height - side) / 2, side, side
            )
            val scaled = Bitmap.createScaledBitmap(square, 512, 512, true)
            val file = File(appContext.cacheDir, "telecloud_group_logo.jpg")
            file.outputStream().use { out ->
                if (!scaled.compress(Bitmap.CompressFormat.JPEG, 92, out)) {
                    throw IllegalStateException("logo image could not be written")
                }
            }
            file
        } catch (e: Exception) {
            callback(StorageResult.Failure(e.message ?: "logo image failed"))
            return
        }
        val request = TdApi.SetChatPhoto().apply {
            this.chatId = chatId
            photo = TdApi.InputChatPhotoStatic().apply {
                photo = TdApi.InputFileLocal().apply { path = logoFile.absolutePath }
            }
        }
        // recordSetupFlood = false: a logo flood wait must not
        // pause groups, backup or the tab (see recordLogoFloodWait).
        send(request, recordSetupFlood = false) { _, error ->
            if (error != null) {
                callback(
                    StorageResult.Failure(
                        if (TelegramFloodWait.isFlood(error)) {
                            recordLogoFloodWait(error)
                        } else {
                            "Group logo failed for $title: $error"
                        }
                    )
                )
            } else {
                // SetChatPhoto answering Ok is not proof the avatar
                // stuck (TE letter avatars shipped that way): read
                // the chat back and require a real photo, retrying
                // the read once for TDLib update lag.
                fun verifyPhoto(attemptsLeft: Int) {
                    send(TdApi.GetChat(chatId)) { chatResult, _ ->
                        val chat = chatResult as? TdApi.Chat
                        when {
                            chat?.photo != null ->
                                callback(StorageResult.Success(Unit))
                            attemptsLeft > 0 -> mainHandler.postDelayed(
                                { verifyPhoto(attemptsLeft - 1) }, 700L
                            )
                            else -> callback(
                                StorageResult.Failure(
                                    "Telegram accepted the logo for " +
                                        "$title but the group still has " +
                                        "no photo. TeleCloud will retry automatically."
                                )
                            )
                        }
                    }
                }
                verifyPhoto(1)
            }
        }
    }

    /** True only when Telegram shows a real photo on the chat. */
    private fun chatHasPhoto(chatId: Long, callback: (Boolean) -> Unit) {
        send(TdApi.GetChat(chatId)) { result, _ ->
            callback((result as? TdApi.Chat)?.photo != null)
        }
    }

    private fun finishSetup(
        result: StorageResult<StorageLayout>,
        onProgress: (SetupProgress) -> Unit,
        callback: (StorageResult<StorageLayout>) -> Unit
    ) {
        if (result is StorageResult.Failure) {
            chatIndex = null
            chatIndexComplete = false
            chatIndexAtMs = 0L
        }
        val waiters: List<(StorageResult<StorageLayout>) -> Unit>
        synchronized(setupLock) {
            setupRunning = false
            waiters = setupWaiters.toList()
            setupWaiters.clear()
            setupProgressListeners.clear()
        }
        post(callback, result)
        waiters.forEach { post(it, result) }
        // Setup finishing (incl. the flood-delayed automatic retry)
        // must start auto-backup by itself: before this, a backup run
        // that arrived while All Backup was unmapped drained as
        // "success" and nothing re-enqueued it, so backup silently
        // waited for the hourly job or the next app open.
        try {
            if (autoSyncAllBackupReady(appContext)) {
                AutoSyncScheduler.enqueueCatchUpIfIdle(appContext)
            }
        } catch (_: Exception) { }
    }

    /**
     * Telegram's real error text; a flood wait becomes the one calm
     * status line (the raw "Too Many Requests: retry after N" wall
     * is never shown, and never repeated per room/phase).
     */
    private fun friendlyError(raw: String): String =
        if (TelegramFloodWait.isFlood(raw)) {
            recordFloodWait(raw)
            TelegramFloodWait.calmMessageForRemaining(
                null, floodPauseRemainingMs()
            )
        } else raw

    private fun isNotFound(error: String): Boolean =
        error.contains("not found", ignoreCase = true) ||
            error.contains("CHAT_NOT_FOUND", ignoreCase = true)

    /**
     * Indexes existing chats once per setup run so a lost mapping
     * adopts the existing TeleCloud groups instead of creating
     * duplicates on every login.
     *
     * Root cause of the duplicate groups: the old index read only
     * GetChats(ChatListMain, 100). GetChats returns chats TDLib has
     * already loaded, from the start of the main list only, so a
     * TeleCloud group that was archived, beyond the first 100 chats,
     * or simply not loaded yet after a fresh login was invisible and
     * setup created a new one. Now the main, archived and every
     * chat-folder list are fully loaded with LoadChats until
     * Telegram answers 404 (all loaded), the ids are read back
     * with a large limit, and a server title search per exact
     * room title is merged in. [chatIndexComplete] records
     * whether "no existing group" is actually proven; ensureRoom
     * refuses to create blind when it is not.
     */
    private fun loadChatIndex(callback: (StorageResult<List<TdApi.Chat>>) -> Unit) {
        val cached = chatIndex
        if (cached != null &&
            System.currentTimeMillis() - chatIndexAtMs < 10 * 60 * 1000L
        ) {
            callback(StorageResult.Success(cached))
            return
        }
        val chatIds = linkedSetOf<Long>()
        var mainFullyLoaded = false
        var archiveFullyLoaded = false
        var listsTruncated = false
        var firstError: String? = null
        // Read-back limit per list. The old 1000 truncated busy
        // accounts: an existing TeleCloud group past the first
        // 1000 chats was invisible, so adoption failed and setup
        // either recreated it or refused forever. GetChats has no
        // offset, so the limit must cover the whole loaded list;
        // hitting it still marks the index incomplete (no blind
        // creation) instead of pretending absence was proven.
        val readLimit = 10000

        fun finishIndex() {
            val ids = chatIds.toList()
            val found = mutableListOf<TdApi.Chat>()
            var index = 0
            lateinit var next: () -> Unit
            next = {
                if (index >= ids.size) {
                    // Only the main AND archived lists fully loaded
                    // (LoadChats 404) and not truncated prove that
                    // no existing group was missed. Folder lists
                    // and server title searches add candidates but
                    // are NOT proof of absence: search is capped
                    // and lags for just-created chats, and trusting
                    // it alone is how duplicates were created.
                    chatIndexComplete = TeleCloudAdoption
                        .chatIndexComplete(
                            mainFullyLoaded, archiveFullyLoaded,
                            listsTruncated
                        )
                    // Never cache an incomplete empty index: a retry
                    // must rescan instead of trusting it.
                    if (found.isNotEmpty() || chatIndexComplete) {
                        chatIndex = found
                        chatIndexAtMs = System.currentTimeMillis()
                    } else {
                        chatIndex = null
                        chatIndexAtMs = 0L
                    }
                    if (found.isEmpty() && !chatIndexComplete) {
                        callback(
                            StorageResult.Failure(
                                "Could not check your existing Telegram chats " +
                                    "before creating groups: " +
                                    friendlyError(firstError ?: "unknown Telegram error") +
                                    ". Nothing was created, so no duplicate " +
                                    "group can appear. TeleCloud will retry automatically."
                            )
                        )
                    } else {
                        callback(StorageResult.Success(found))
                    }
                } else {
                    val chatId = ids[index++]
                    send(TdApi.GetChat(chatId)) { chatResult, _ ->
                        (chatResult as? TdApi.Chat)?.let { found.add(it) }
                        next()
                    }
                }
            }
            next()
        }

        // Server title search per exact room title (plus the
        // shared "TeleCloud" query): finds TeleCloud chats even
        // when the local chat lists have not loaded them yet, and
        // a single capped "TeleCloud" search cannot hide a room
        // behind 100 other matches.
        val searchQueries = (
            StorageCategory.entries.map { it.roomTitle } +
                listOf(ALL_BACKUP_TITLE, CHAT_FOLDER_NAME)
            ).distinct()
        fun searchOnServer(queryIndex: Int) {
            if (queryIndex >= searchQueries.size) {
                finishIndex()
                return
            }
            val search = TdApi.SearchChatsOnServer().apply {
                query = searchQueries[queryIndex]
                typeFilter = null
                limit = 100
            }
            send(search) { result, error ->
                val chats = result as? TdApi.Chats
                if (chats != null) {
                    chats.chatIds.forEach { chatIds.add(it) }
                } else if (firstError == null) {
                    firstError = error
                }
                searchOnServer(queryIndex + 1)
            }
        }

        fun readList(
            chatList: TdApi.ChatList,
            countsForCompleteness: Boolean,
            done: () -> Unit
        ) {
            send(TdApi.GetChats(chatList, readLimit)) { result, error ->
                val chats = result as? TdApi.Chats
                if (chats != null) {
                    if (countsForCompleteness &&
                        chats.chatIds.size >= readLimit
                    ) {
                        listsTruncated = true
                    }
                    chats.chatIds.forEach { chatIds.add(it) }
                } else if (firstError == null) {
                    firstError = error
                }
                done()
            }
        }

        // LoadChats pages chats in through updates; a 404 error
        // means the whole list is loaded. The raw send is used
        // here because the error code, not just its message,
        // decides completion. Rounds cover readLimit chats; the
        // old 30 rounds (3000) silently stopped short on busy
        // accounts and the index then claimed completeness.
        fun loadList(
            chatList: TdApi.ChatList,
            countsForCompleteness: Boolean,
            onFullyLoaded: () -> Unit,
            roundsLeft: Int,
            done: () -> Unit
        ) {
            if (roundsLeft <= 0) {
                readList(chatList, countsForCompleteness, done)
                return
            }
            val load = TdApi.LoadChats().apply {
                this.chatList = chatList
                limit = 100
            }
            val sent = manager.sendRaw(load) { result ->
                val error = result as? TdApi.Error
                when {
                    error == null -> loadList(
                        chatList, countsForCompleteness, onFullyLoaded,
                        roundsLeft - 1, done
                    )
                    error.code == 404 -> {
                        onFullyLoaded()
                        readList(chatList, countsForCompleteness, done)
                    }
                    else -> {
                        recordFloodWait(error.message)
                        if (firstError == null) firstError = error.message
                        readList(chatList, countsForCompleteness, done)
                    }
                }
            }
            if (!sent) {
                if (firstError == null) firstError = notReadyMessage()
                done()
            }
        }

        // Folder (tab) chat lists too: a TeleCloud group that
        // only surfaces through its chat folder must still be
        // adopted, not recreated. Folder hits are candidates
        // only; completeness still rests on main + archive.
        fun loadFolderLists(folderIndex: Int) {
            val folders = knownChatFolders.orEmpty()
            if (folderIndex >= folders.size) {
                searchOnServer(0)
                return
            }
            val folderList = TdApi.ChatListFolder().apply {
                chatFolderId = folders[folderIndex].id
            }
            loadList(
                folderList, countsForCompleteness = false,
                onFullyLoaded = {}, roundsLeft = 100
            ) { loadFolderLists(folderIndex + 1) }
        }

        loadList(
            TdApi.ChatListMain(), countsForCompleteness = true,
            onFullyLoaded = { mainFullyLoaded = true },
            roundsLeft = 100
        ) {
            loadList(
                TdApi.ChatListArchive(), countsForCompleteness = true,
                onFullyLoaded = { archiveFullyLoaded = true },
                roundsLeft = 100
            ) {
                loadFolderLists(0)
            }
        }
    }

    /**
     * Verifies with Telegram that [chatId] really is a forum GROUP:
     * ChatTypeSupergroup.isChannel must be false and
     * Supergroup.isForum must be true. A basic group left by an
     * interrupted creation is upgraded first (its chat id changes,
     * so the verified id is returned); a group without topics gets
     * forum mode turned on and is then re-checked. Callback error
     * is null only on verified success; [provedChannel] is true
     * when Telegram proved the chat is a channel, so the caller
     * records it as a migration source instead of using it.
     */
    private fun verifyForumGroup(
        chatId: Long,
        title: String,
        onChatIdKnown: (Long) -> Unit = {},
        callback: (
            error: String?,
            provedChannel: Boolean,
            verifiedChatId: Long
        ) -> Unit
    ) {
        send(TdApi.GetChat(chatId)) { result, error ->
            val chat = result as? TdApi.Chat
            if (chat == null) {
                callback(
                    friendlyError(
                        error ?: "Could not verify the $title group."
                    ), false, 0L
                )
            } else {
                ForumGroupCreator(onChatIdKnown = onChatIdKnown) { function, handler ->
                    send(function, handler = handler)
                }.upgradeToForumGroup(
                    chat, title,
                    "Private TeleCloud storage room. " +
                        "Files here belong to your account."
                ) { outcome ->
                    when {
                        outcome.verifiedForumGroup &&
                            outcome.chat != null ->
                            // Marker-only failure still counts as a
                            // verified group: mapping it prevents a
                            // duplicate; the marker is rewritten on
                            // the next setup pass through here.
                            callback(null, false, outcome.chat.id)
                        outcome.provedChannel -> callback(
                            friendlyError(
                                outcome.error
                                    ?: "Telegram reports \"$title\" as " +
                                    "a channel, not a group."
                            ), true, 0L
                        )
                        else -> callback(
                            friendlyError(
                                outcome.error
                                    ?: "Could not verify the $title group."
                            ), false, 0L
                        )
                    }
                }
            }
        }
    }

    /**
     * Proof a chat was created by TeleCloud, required before an
     * unmapped exact-title chat may be adopted as a room, migrated,
     * or deleted: exact title, the signed-in user is its creator,
     * and its description carries the TeleCloud marker every room
     * and folder group is created with. Callback true = proven,
     * false = proven not ours (a chat the user made themselves with
     * the same name is left completely alone), null = could not
     * check, with Telegram's error; callers must not create or
     * delete anything on a null.
     */
    private fun proveTeleCloudChat(
        chat: TdApi.Chat,
        title: String,
        allowMarkerlessGroupMatch: Boolean = false,
        callback: (proven: Boolean?, error: String?) -> Unit
    ) {
        val type = chat.type as? TdApi.ChatTypeSupergroup
        val basicType = chat.type as? TdApi.ChatTypeBasicGroup
        val userId = manager.currentUserIdOrZero
        if ((type == null && basicType == null) ||
            chat.title != title
        ) {
            callback(false, null)
            return
        }
        if (userId == 0L) {
            callback(null, "the signed-in account is not known yet")
            return
        }
        send(
            TdApi.GetChatMember(chat.id, TdApi.MessageSenderUser(userId))
        ) { memberResult, memberError ->
            val member = memberResult as? TdApi.ChatMember
            when {
                member == null -> callback(
                    null,
                    friendlyError(memberError ?: "could not check who created \"$title\"")
                )
                member.status !is TdApi.ChatMemberStatusCreator ->
                    callback(false, null)
                else -> {
                    // Marker check for supergroups and for basic
                    // groups left by an interrupted creation alike.
                    val get: TdApi.Function<*> = if (type != null) {
                        TdApi.GetSupergroupFullInfo().apply {
                            supergroupId = type.supergroupId
                        }
                    } else {
                        TdApi.GetBasicGroupFullInfo().apply {
                            basicGroupId = basicType!!.basicGroupId
                        }
                    }
                    send(get) { infoResult, infoError ->
                        val description = when (infoResult) {
                            is TdApi.SupergroupFullInfo ->
                                infoResult.description
                            is TdApi.BasicGroupFullInfo ->
                                infoResult.description
                            else -> null
                        }
                        if (description == null) {
                            callback(
                                null,
                                friendlyError(
                                    infoError ?: "could not read the \"$title\" description"
                                )
                            )
                        } else {
                            // Exact marker phrase TeleCloud writes,
                            // not any description mentioning the
                            // word TeleCloud. Forum/channel shape
                            // is judged by the caller through
                            // TeleCloudAdoption.roomVerdict.
                            val markerlessGroupMatch =
                                allowMarkerlessGroupMatch &&
                                    type?.isChannel != true
                            callback(
                                TeleCloudAdoption
                                    .hasDescriptionMarker(description) ||
                                    markerlessGroupMatch,
                                null
                            )
                        }
                    }
                }
            }
        }
    }

    /** File/message counts in the newest page, for duplicate choice. */
    private fun probeChatFiles(
        chatId: Long,
        callback: (files: Int, messages: Int) -> Unit
    ) {
        send(TdApi.GetChatHistory(chatId, 0L, 0, 100, false)) { result, _ ->
            val page = (result as? TdApi.Messages)?.messages?.toList().orEmpty()
            callback(page.count { toStorageFile(it) != null }, page.size)
        }
    }

    /**
     * Ensures one room is a verified private forum GROUP, idempotently.
     *
     * Detection order: the mapped chat and any pending migration ids
     * are checked directly with GetChat, then existing chats are
     * searched by exact title over the fully loaded chat index.
     * Rules that stop duplicates on re-login, restart, update and
     * retry:
     * - a mapped group that still verifies is reused, nothing created;
     * - an unmapped exact-title group is adopted only when proven
     *   TeleCloud-created (creator + description marker, see
     *   [proveTeleCloudChat]) and verified as a forum group;
     * - when several proven groups share the title, all are checked,
     *   the one holding files is kept (mapped one wins ties), and
     *   the others become duplicate-group migration sources whose
     *   files are moved into the kept group before any cleanup;
     * - an exact-title channel is a migration source only when
     *   mapped or proven TeleCloud-created, and is never used or
     *   labelled as the group;
     * - a new group is created only when the chat index provably
     *   covers the account and no proven group exists; an incomplete
     *   index or a transient check error is a Failure, never a
     *   reason to create blind and duplicate.
     */
    private fun ensureRoom(
        roomKey: String,
        category: StorageCategory?,
        title: String,
        existingChatId: Long,
        pendingOldIds: List<Long>,
        onStatus: (String) -> Unit = {},
        callback: (StorageResult<RoomOutcome>) -> Unit
    ) {
        val halfFinishedChatId = halfFinishedRoomChatId(roomKey)
        val sources = linkedMapOf<Long, ChannelMigrationSource>()
        val clearedIds = mutableListOf<Long>()
        // Candidate groups by chat id, with whether the mapping or a
        // pending record already proves the app created them.
        val candidateChats = linkedMapOf<Long, TdApi.Chat>()
        val provenCandidateIds = mutableSetOf<Long>()

        fun addSource(chatId: Long, wasMapped: Boolean, kind: String = "channel") {
            if (chatId == 0L) return
            val previous = sources[chatId]
            sources[chatId] = ChannelMigrationSource(
                roomKey, category, title, chatId,
                wasMapped || (previous?.wasMapped == true),
                if (previous?.sourceKind == "duplicateGroup") {
                    "duplicateGroup"
                } else kind
            )
        }
        fun fail(message: String) {
            callback(
                StorageResult.Failure(
                    message,
                    RoomOutcome(0L, sources.values.toList(), clearedIds.toList())
                )
            )
        }
        fun succeed(groupChatId: Long, origin: String) {
            // Keeper is mapped by the caller now; the half-finished
            // pointer has done its job and must not resurrect a
            // duplicate loser on a later run.
            clearHalfFinishedRoom(roomKey)
            sources.remove(groupChatId)
            if (groupChatId !in clearedIds) clearedIds.add(groupChatId)
            callback(
                StorageResult.Success(
                    RoomOutcome(
                        groupChatId, sources.values.toList(),
                        clearedIds.toList(), origin
                    )
                )
            )
        }
        fun createAndVerify() {
            if (isFloodPaused()) {
                fail(floodCalmMessage(layout()))
                return
            }
            if (halfFinishedChatId != 0L &&
                halfFinishedChatId !in clearedIds
            ) {
                // A half-finished chat exists but could not be
                // verified above. Creating another basic group here
                // is exactly how dozens of duplicates appeared, so
                // fail and let the retry resume the same chat.
                fail(
                    "The \"$title\" group setup is paused and will " +
                        "resume the same group automatically."
                )
                return
            }
            // Reached only with no verified keeper (chooseCandidate
            // adopts one when it exists); creation still requires
            // the complete-index proof of absence.
            if (!chatIndexComplete) {
                fail(
                    "Could not fully check your existing Telegram chats, " +
                        "so the \"$title\" group was not created. Creating " +
                        "it blind could duplicate a group that already " +
                        "exists. TeleCloud will retry automatically."
                )
                return
            }
            onStatus("Creating the $title group")
            createRoom(roomKey, title) { outcome ->
                val newChat = outcome.chat
                if (newChat != null) {
                    // Belt and braces: the creation hook already
                    // persisted this id; keep it persisted on any
                    // failure so the retry resumes, never recreates.
                    if (outcome.error != null &&
                        !outcome.verifiedForumGroup
                    ) {
                        persistHalfFinishedRoom(roomKey, newChat.id)
                    }
                    // Keep the cached index truthful so a later
                    // room/retry in this process sees this chat
                    // and never creates a duplicate of it.
                    chatIndex?.let { cached ->
                        if (cached.none { it.id == newChat.id }) {
                            chatIndex = cached + newChat
                        }
                    }
                }
                when {
                    outcome.provedChannel -> {
                        // Hard stop: a channel is never used or
                        // labelled as the group. A kept channel
                        // becomes a migration source; a removed
                        // empty one needs no migration.
                        if (newChat != null) {
                            addSource(newChat.id, wasMapped = true)
                        }
                        callback(
                            StorageResult.Failure(
                                (outcome.error
                                    ?: "Telegram created a channel " +
                                    "instead of a group for \"$title\".") +
                                    " TeleCloud will retry automatically.",
                                RoomOutcome(
                                    0L, sources.values.toList(),
                                    clearedIds.toList(),
                                    createdChannel = true
                                )
                            )
                        )
                    }
                    newChat == null -> fail(
                        outcome.error
                            ?: "Telegram did not return the new group."
                    )
                    outcome.error != null &&
                        !outcome.verifiedForumGroup -> fail(
                        outcome.error +
                            " TeleCloud will retry automatically; the " +
                            "group will be found by title and reused, " +
                            "not duplicated."
                    )
                    else -> {
                        if (outcome.error != null) {
                            onStatus(outcome.error)
                        }
                        verifyForumGroup(
                            newChat.id, title,
                            onChatIdKnown = { chatId ->
                                persistHalfFinishedRoom(roomKey, chatId)
                            }
                        ) { verifyError, provedChannel, verifiedId ->
                            when {
                                verifyError == null ->
                                    succeed(verifiedId, "created")
                                provedChannel -> {
                                    addSource(
                                        newChat.id, wasMapped = true
                                    )
                                    callback(
                                        StorageResult.Failure(
                                            "Telegram reports a channel " +
                                                "instead of a group for " +
                                                "\"$title\", so setup " +
                                                "stopped before creating " +
                                                "any more rooms. The " +
                                                "channel is kept for " +
                                                "migration unless it was " +
                                                "proven empty and removed. " +
                                                "TeleCloud will retry " +
                                                "automatically.",
                                            RoomOutcome(
                                                0L, sources.values.toList(),
                                                clearedIds.toList(),
                                                createdChannel = true
                                            )
                                        )
                                    )
                                }
                                else -> fail(
                                    "The $title group was created but " +
                                        "could not be verified as a " +
                                        "forum group: " + verifyError +
                                        " TeleCloud will retry " +
                                        "automatically; the group will " +
                                        "be found by title and reused."
                                )
                            }
                        }
                    }
                }
            }
        }

        // Verify every candidate, then keep the one with files.
        fun chooseCandidate() {
            val candidates = candidateChats.keys.toList()
            if (candidates.isEmpty()) {
                createAndVerify()
                return
            }
            val verified = mutableListOf<Long>()
            var verifyFailure: String? = null
            var index = 0
            lateinit var verifyNext: () -> Unit
            fun pickKeeper() {
                if (verified.isEmpty()) {
                    // A candidate that could not be verified might
                    // be the real group; creating another would
                    // duplicate it, so fail and let Retry recheck.
                    val failure = verifyFailure
                    if (failure != null) fail(failure)
                    else createAndVerify()
                    return
                }
                if (verified.size == 1) {
                    onStatus("Found your existing $title group, using it")
                    succeed(verified.first(), "found")
                    return
                }
                // Duplicates: probe each for files, keep the one
                // holding files (mapped group wins a tie), migrate
                // the rest instead of leaving them as extra groups.
                onStatus(
                    "Found ${verified.size} \"$title\" groups. Checking " +
                        "which one holds your files"
                )
                val scores = mutableMapOf<Long, Pair<Int, Int>>()
                var probeIndex = 0
                lateinit var probeNext: () -> Unit
                probeNext = {
                    if (probeIndex >= verified.size) {
                        // Keeper preference: the group holding files
                        // first, then the mapped/persisted chat, then
                        // one already carrying the TeleCloud logo,
                        // then the most messages. All verified here
                        // are forum groups (not channels).
                        val keeper = verified.maxWithOrNull(
                            compareBy<Long> { scores[it]?.first ?: 0 }
                                .thenBy {
                                    if (it == existingChatId ||
                                        it == halfFinishedChatId
                                    ) 1 else 0
                                }
                                .thenBy {
                                    if (candidateChats[it]?.photo != null ||
                                        it in layout().logoDoneChatIds
                                    ) 1 else 0
                                }
                                .thenBy { scores[it]?.second ?: 0 }
                        ) ?: verified.first()
                        verified.filter { it != keeper }.forEach { duplicateId ->
                            addSource(
                                duplicateId,
                                // Only the mapped room record proves
                                // app creation by itself; a duplicate
                                // found by title is re-proven by
                                // creator + marker before any deletion.
                                wasMapped = duplicateId == existingChatId,
                                kind = "duplicateGroup"
                            )
                        }
                        onStatus(
                            "Keeping the \"$title\" group with your files. " +
                                "The duplicate group(s) will be merged into it"
                        )
                        succeed(keeper, "found")
                    } else {
                        val candidateId = verified[probeIndex++]
                        probeChatFiles(candidateId) { files, messages ->
                            scores[candidateId] = files to messages
                            probeNext()
                        }
                    }
                }
                probeNext()
            }
            verifyNext = {
                if (isFloodPaused() && verified.isEmpty()) {
                    // Verifying may toggle forum mode (a mutation):
                    // paused means paused, resume after the deadline.
                    fail(floodCalmMessage(layout()))
                } else if (index >= candidates.size || isFloodPaused()) {
                    pickKeeper()
                } else {
                    val candidateId = candidates[index++]
                    onStatus("Verifying the $title group in your Telegram")
                    verifyForumGroup(
                        candidateId, title,
                        onChatIdKnown = { chatId ->
                            persistHalfFinishedRoom(roomKey, chatId)
                        }
                    ) { verifyError, provedChannel, verifiedId ->
                        when {
                            verifyError == null -> {
                                // A basic-group candidate was
                                // upgraded; its chat id changed.
                                verified.add(
                                    if (verifiedId != 0L) verifiedId
                                    else candidateId
                                )
                                if (verifiedId != 0L &&
                                    verifiedId != candidateId
                                ) {
                                    // Old basic-group id: the group
                                    // lives under the new id now, so
                                    // no pending record may keep it.
                                    clearedIds.add(candidateId)
                                }
                                verifyNext()
                            }
                            provedChannel -> {
                                addSource(
                                    candidateId,
                                    candidateId == existingChatId
                                )
                                verifyNext()
                            }
                            candidateId == existingChatId -> fail(verifyError)
                            else -> {
                                // An adopted candidate that cannot be
                                // verified is not used and not deleted;
                                // a verified keeper still wins, and
                                // with no keeper setup fails instead
                                // of creating a duplicate.
                                if (verifyFailure == null) {
                                    verifyFailure = verifyError
                                }
                                onStatus(
                                    "One \"$title\" group could not be " +
                                        "verified and was left alone: $verifyError"
                                )
                                verifyNext()
                            }
                        }
                    }
                }
            }
            verifyNext()
        }

        fun scanByTitleThenChoose() {
            onStatus("Looking for an existing \"$title\" group in your Telegram")
            loadChatIndex { result ->
                when (result) {
                    is StorageResult.Failure -> {
                        // With a mapped candidate already in hand the
                        // title scan is only for duplicates; without
                        // one, creating blind could duplicate.
                        if (candidateChats.isNotEmpty()) chooseCandidate()
                        else fail(result.message)
                    }
                    is StorageResult.Success -> {
                        val exactTitle = result.value.filter { it.title == title }
                        var scanIndex = 0
                        lateinit var scanNext: () -> Unit
                        scanNext = {
                            if (scanIndex >= exactTitle.size) {
                                chooseCandidate()
                            } else {
                                val chat = exactTitle[scanIndex++]
                                val type = chat.type as? TdApi.ChatTypeSupergroup
                                val isBasic = chat.type is
                                    TdApi.ChatTypeBasicGroup
                                when {
                                    type == null && !isBasic -> scanNext()
                                    chat.id == existingChatId ||
                                        chat.id in provenCandidateIds -> {
                                        if (type?.isChannel != true) {
                                            candidateChats[chat.id] = chat
                                        } else {
                                            addSource(chat.id, wasMapped = chat.id == existingChatId)
                                        }
                                        scanNext()
                                    }
                                    else -> proveTeleCloudChat(chat, title, allowMarkerlessGroupMatch = true) { proven, proofError ->
                                        when {
                                            proven == null -> {
                                                if (candidateChats.isNotEmpty()) {
                                                    // A keeper group is
                                                    // already in hand, so
                                                    // nothing will be
                                                    // created; this chat
                                                    // is left alone and
                                                    // rechecked next setup.
                                                    onStatus(
                                                        "Could not check one " +
                                                            "\"$title\" chat " +
                                                            "and left it alone: " +
                                                            proofError
                                                    )
                                                    scanNext()
                                                } else {
                                                    fail(
                                                        "Could not check whether " +
                                                            "the existing " +
                                                            "\"$title\" chat is " +
                                                            "TeleCloud's: " +
                                                            "$proofError. Nothing " +
                                                            "was created, so no " +
                                                            "duplicate can appear. " +
                                                            "TeleCloud will retry automatically."
                                                    )
                                                }
                                            }
                                            proven != true -> {
                                                // The user's own chat with
                                                // this name: not ours, never
                                                // adopted, migrated or deleted.
                                                scanNext()
                                            }
                                            type?.isChannel == true -> {
                                                onStatus(
                                                    "Found an old \"$title\" channel. " +
                                                        "It will not be used as the " +
                                                        "group; its files will be moved."
                                                )
                                                addSource(chat.id, wasMapped = false)
                                                scanNext()
                                            }
                                            else -> {
                                                candidateChats[chat.id] = chat
                                                provenCandidateIds.add(chat.id)
                                                scanNext()
                                            }
                                        }
                                    }
                                }
                            }
                        }
                        scanNext()
                    }
                }
            }
        }

        // Direct checks first: mapped chat, then pending old ids.
        // A mapped or pending record is itself proof the app created
        // the chat, so no marker check is needed for these.
        // Adopt existing first: mapped chat, then the persisted
        // half-finished chat from an interrupted creation, then
        // pending old ids. Creation is reached only when none of
        // these and no proven exact-title group exists.
        val directIds = HalfFinishedRoom.resumeOrder(
            existingChatId, halfFinishedChatId, pendingOldIds
        )
        var directIndex = 0
        lateinit var checkDirect: () -> Unit
        checkDirect = {
            if (directIndex >= directIds.size) {
                scanByTitleThenChoose()
            } else {
                val chatId = directIds[directIndex++]
                send(TdApi.GetChat(chatId)) { result, error ->
                    val chat = result as? TdApi.Chat
                    val type = chat?.type as? TdApi.ChatTypeSupergroup
                    when {
                        chat != null &&
                            (chat.type is TdApi.ChatTypeBasicGroup ||
                                (type != null && !type.isChannel)) -> {
                            candidateChats[chat.id] = chat
                            provenCandidateIds.add(chat.id)
                            if (chat.id != chatId) {
                                clearedIds.add(chatId)
                            }
                            checkDirect()
                        }
                        chat != null && type != null && type.isChannel -> {
                            onStatus(
                                "The old \"$title\" room is a channel, not a " +
                                    "group. A proper group will be used and " +
                                    "the channel files moved into it."
                            )
                            if (chatId == halfFinishedChatId) {
                                clearHalfFinishedRoom(roomKey, chatId)
                                clearedIds.add(chatId)
                            }
                            addSource(chatId, wasMapped = chatId == existingChatId)
                            checkDirect()
                        }
                        chat != null -> {
                            // Mapped/pending chat that cannot hold topics.
                            if (chatId == halfFinishedChatId) {
                                clearHalfFinishedRoom(roomKey, chatId)
                                clearedIds.add(chatId)
                            }
                            addSource(chatId, wasMapped = chatId == existingChatId)
                            checkDirect()
                        }
                        error != null && isNotFound(error) -> {
                            // Proven gone: only now may a fresh group
                            // be created for this room.
                            if (chatId == halfFinishedChatId) {
                                clearHalfFinishedRoom(roomKey, chatId)
                            }
                            clearedIds.add(chatId)
                            checkDirect()
                        }
                        chatId == existingChatId ||
                            chatId == halfFinishedChatId -> fail(
                            friendlyError(
                                error ?: "Could not verify the $title group."
                            )
                        )
                        else -> {
                            // Pending old chat could not be checked;
                            // keep it pending for the migration phase.
                            addSource(chatId, wasMapped = false)
                            checkDirect()
                        }
                    }
                }
            }
        }
        checkDirect()
    }


    /**
     * Ensures the one default topic exists inside one group. An existing
     * topic is matched by exact name and reused (so retry after a flood
     * wait creates only what is missing), unless that topic is a user
     * folder's topic, which is never adopted as the default. Duplicate
     * same-name topics are merged into the one holding files (see
     * [migrateDuplicateTopics]) instead of leaving an empty duplicate
     * as the recorded default. Each topic id is recorded in
     * [sectorTopicIds] and reported via [onEachDone] for persistence.
     */
    private fun ensureSectorTopics(
        roomKey: String,
        roomTitle: String,
        chatId: Long,
        sectors: List<String>,
        sectorTopicIds: MutableMap<String, Int>,
        onEachDone: (String) -> Unit,
        onNote: (String) -> Unit = {},
        callback: (StorageResult<Unit>) -> Unit
    ) {
        if (chatId == 0L) {
            callback(StorageResult.Failure("The $roomTitle group is missing."))
            return
        }
        listForumTopics(chatId, "") { listed ->
            when (listed) {
                is StorageResult.Failure -> callback(
                    StorageResult.Failure(
                        "Could not check topics in $roomTitle: ${listed.message}"
                    )
                )
                is StorageResult.Success -> {
                    val folderTopicIds = folderMappings()
                        .filter { it.roomChatId == chatId }.map { it.topicId }.toSet()
                    // Exact-name adoption (see TeleCloudAdoption):
                    // "photos" is a user folder topic, not the
                    // "Photos" default, and must not be adopted.
                    val topicCandidates = listed.value.map { topic ->
                        TeleCloudAdoption.TopicCandidate(
                            topicId = topic.info.forumTopicId,
                            name = topic.info.name,
                            isGeneral = topic.info.isGeneral,
                            isClosed = topic.info.isClosed,
                            creatorIsSelf = (topic.info.creatorId
                                as? TdApi.MessageSenderUser)?.userId ==
                                manager.currentUserIdOrZero &&
                                manager.currentUserIdOrZero != 0L,
                            lastMessageIsFile = topic.lastMessage
                                ?.let { toStorageFile(it) != null } == true,
                            lastMessageDate = topic.lastMessage?.date ?: 0
                        )
                    }
                    var index = 0
                    lateinit var next: () -> Unit
                    next = {
                        if (index >= sectors.size) {
                            callback(StorageResult.Success(Unit))
                        } else {
                            val sector = sectors[index++]
                            val key = StorageRouting.sectorKey(roomKey, sector)
                            val matches = listed.value.filter {
                                !it.info.isGeneral &&
                                    it.info.name == sector &&
                                    it.info.forumTopicId !in folderTopicIds
                            }
                            val mappedTopicId = sectorTopicIds[key] ?: 0
                            val chosen = TeleCloudAdoption
                                .chooseDefaultTopic(
                                    topicCandidates, sector,
                                    folderTopicIds, mappedTopicId
                                )
                            val existing = matches.firstOrNull {
                                it.info.forumTopicId == chosen?.topicId
                            }
                            when {
                                existing != null -> {
                                    sectorTopicIds[key] = existing.info.forumTopicId
                                    val duplicates = matches
                                        .filter {
                                            it.info.forumTopicId !=
                                                existing.info.forumTopicId
                                        }
                                        .map { it.info }
                                    if (duplicates.isEmpty()) {
                                        onEachDone(sector)
                                        next()
                                    } else {
                                        migrateDuplicateTopics(
                                            chatId, existing.info.forumTopicId,
                                            duplicates
                                        ) { note ->
                                            if (note.isNotBlank()) onNote(note)
                                            onEachDone(sector)
                                            next()
                                        }
                                    }
                                }
                                mappedTopicId != 0 && listed.value.any {
                                    it.info.forumTopicId == mappedTopicId
                                } -> {
                                    onEachDone(sector)
                                    next()
                                }
                                else -> createTopicInRoom(chatId, sector, null) { created ->
                                    when (created) {
                                        is StorageResult.Success -> {
                                            sectorTopicIds[key] = created.value
                                            onEachDone(sector)
                                            // Small pause between creations so
                                            // Telegram flood limits are less
                                            // likely to stop setup halfway.
                                            mainHandler.postDelayed({ next() }, 300L)
                                        }
                                        is StorageResult.Failure -> callback(
                                            StorageResult.Failure(
                                                "Could not create topic \"$sector\" " +
                                                    "in $roomTitle: ${created.message}"
                                            )
                                        )
                                    }
                                }
                            }
                        }
                    }
                    next()
                }
            }
        }
    }

    /**
     * Best-effort cleanup of the extra default topics an older version
     * created (StorageRouting.LEGACY_EXTRA_TOPICS), for groups that
     * already exist. A topic is touched only when ALL of these hold:
     * its exact name is in the legacy list for that exact group, the
     * persisted layout records that same topic id for that name (proof
     * this app created it, not the user), it is not the group's default
     * topic, it is not any user folder's topic, no user folder shares
     * its name, and a message check of the topic finds no routed files.
     * Then: proven empty (zero messages) topics are deleted with
     * DeleteForumTopic; topics with non-file messages only are closed
     * with ToggleForumTopicIsClosed, never deleted. Anything that
     * cannot be proven is skipped untouched and named in the returned
     * status. Never fails setup; [onEachChecked] fires once per legacy
     * name so setup progress stays honest.
     */
    private fun cleanupLegacyExtraTopics(
        layout: StorageLayout,
        sectorTopicIds: MutableMap<String, Int>,
        onEachChecked: (String) -> Unit,
        callback: (String) -> Unit
    ) {
        data class Extra(val roomKey: String, val title: String, val chatId: Long, val name: String)
        val extras = mutableListOf<Extra>()
        StorageCategory.entries.forEach { category ->
            val chatId = layout.roomChatIds[category] ?: 0L
            StorageRouting.LEGACY_EXTRA_TOPICS[category.name].orEmpty().forEach { name ->
                extras.add(Extra(category.name, category.roomTitle, chatId, name))
            }
        }
        StorageRouting.LEGACY_EXTRA_TOPICS[StorageRouting.ALL_BACKUP_KEY].orEmpty()
            .forEach { name ->
                extras.add(
                    Extra(StorageRouting.ALL_BACKUP_KEY, ALL_BACKUP_TITLE, layout.allBackupChatId, name)
                )
            }
        val folderTopicIds = folderMappings()
            .map { it.roomChatId to it.topicId }.toSet()
        val userFolderNames = try {
            CloudFolderStore(appContext).load().map { it.name.lowercase() }.toSet()
        } catch (_: Exception) { emptySet() }

        var deleted = 0
        var closed = 0
        var alreadyGone = 0
        val skipped = mutableListOf<String>()
        // Topic lists are fetched once per group and reused for its names.
        val topicsByChat = mutableMapOf<Long, StorageResult<List<TdApi.ForumTopicInfo>>>()

        fun finish() {
            val parts = mutableListOf<String>()
            if (deleted > 0) parts.add("deleted $deleted")
            if (closed > 0) parts.add("closed $closed")
            if (alreadyGone > 0) parts.add("already gone $alreadyGone")
            val status = when {
                parts.isEmpty() && skipped.isEmpty() ->
                    "Extra topic cleanup: no extra topics from the older layout were found."
                else -> buildString {
                    append("Extra topic cleanup: ")
                    append(if (parts.isEmpty()) "nothing removed" else parts.joinToString(", "))
                    append(".")
                    if (skipped.isNotEmpty()) {
                        append(" Skipped, left untouched: ")
                        append(skipped.joinToString("; "))
                        append(".")
                    }
                }
            }
            callback(status)
        }

        var index = 0
        lateinit var next: () -> Unit
        fun checked(message: String) {
            onEachChecked(message)
            index++
            next()
        }
        next = {
            if (index >= extras.size) {
                finish()
            } else {
                val extra = extras[index]
                val key = StorageRouting.sectorKey(extra.roomKey, extra.name)
                val persistedId = sectorTopicIds[key] ?: 0
                val label = "\"${extra.name}\" in ${extra.title}"
                fun skip(reason: String) {
                    skipped.add("$label ($reason)")
                    checked("Extra topic $label: skipped, $reason")
                }
                if (extra.chatId == 0L) {
                    skip("group is missing, could not check")
                } else {
                    val cached = topicsByChat[extra.chatId]
                    if (cached == null) {
                        listTopics(extra.chatId, "") { listed ->
                            topicsByChat[extra.chatId] = listed
                            next()
                        }
                    } else when (cached) {
                        is StorageResult.Failure ->
                            skip("could not list topics: ${cached.message}")
                        is StorageResult.Success -> {
                            val found = cached.value.firstOrNull {
                                !it.isGeneral && it.name == extra.name
                            }
                            when {
                                found == null -> {
                                    if (persistedId != 0) {
                                        sectorTopicIds.remove(key)
                                        alreadyGone++
                                    }
                                    checked("Extra topic $label: not present")
                                }
                                found.forumTopicId == layout.defaultTopicId(extra.roomKey) ->
                                    skip("it is the default topic")
                                (extra.chatId to found.forumTopicId) in folderTopicIds ->
                                    skip("it is a folder topic")
                                extra.name.lowercase() in userFolderNames ->
                                    skip("a folder has this name, cannot prove it is not yours")
                                persistedId == 0 || persistedId != found.forumTopicId ->
                                    skip("cannot prove the app created it")
                                else -> checkTopicMessages(extra.chatId, found.forumTopicId) { check ->
                                    when {
                                        check == null ->
                                            skip("could not check its messages")
                                        check.second < 0 ->
                                            skip("has more messages than could be checked")
                                        check.second > 0 ->
                                            skip("holds ${check.second} file(s)")
                                        check.first == 0 ->
                                            deleteOrCloseTopic(
                                                extra.chatId, found, preferDelete = true
                                            ) { outcome ->
                                                when (outcome) {
                                                    "deleted" -> {
                                                        sectorTopicIds.remove(key); deleted++
                                                        checked("Extra topic $label: deleted")
                                                    }
                                                    "closed" -> {
                                                        sectorTopicIds.remove(key); closed++
                                                        checked(
                                                            "Extra topic $label: closed " +
                                                                "(Telegram would not delete it)"
                                                        )
                                                    }
                                                    else -> skip(outcome)
                                                }
                                            }
                                        else ->
                                            // Messages exist but none are files.
                                            // Not proven empty, so close only.
                                            deleteOrCloseTopic(
                                                extra.chatId, found, preferDelete = false
                                            ) { outcome ->
                                                when (outcome) {
                                                    "closed" -> {
                                                        sectorTopicIds.remove(key); closed++
                                                        checked("Extra topic $label: closed")
                                                    }
                                                    else -> skip(outcome)
                                                }
                                            }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
        next()
    }

    /**
     * Message check for one topic: Pair(total messages seen, file
     * messages seen) over the newest 100, or null when Telegram did not
     * answer, in which case emptiness is not proven and cleanup skips.
     */
    private fun checkTopicMessages(
        chatId: Long,
        topicId: Int,
        callback: (Pair<Int, Int>?) -> Unit
    ) {
        val search = TdApi.SearchChatMessages().apply {
            this.chatId = chatId
            this.topicId = TdApi.MessageTopicForum().apply { forumTopicId = topicId }
            query = ""
            senderId = null
            fromMessageId = 0L
            offset = 0
            limit = 100
            filter = null
        }
        send(search) { result, _ ->
            val found = result as? TdApi.FoundChatMessages
            if (found == null) callback(null)
            else {
                val messages = found.messages.toList()
                val files = messages.count { toStorageFile(it) != null }
                // More history than one page means not proven file-free;
                // report -1 so cleanup skips instead of guessing.
                val unprovenMore = found.nextFromMessageId != 0L && files == 0
                callback(messages.size to if (unprovenMore) -1 else files)
            }
        }
    }

    /**
     * Deletes a proven-empty legacy topic, or closes it when deletion
     * is not allowed or emptiness was not proven. Callback value is
     * "deleted", "closed", or a skip reason with Telegram's error.
     */
    private fun deleteOrCloseTopic(
        chatId: Long,
        topic: TdApi.ForumTopicInfo,
        preferDelete: Boolean,
        callback: (String) -> Unit
    ) {
        if (isFloodPaused()) {
            callback("paused by Telegram, will retry automatically")
            return
        }
        fun close() {
            if (topic.isClosed) { callback("closed"); return }
            val toggle = TdApi.ToggleForumTopicIsClosed().apply {
                this.chatId = chatId
                forumTopicId = topic.forumTopicId
                isClosed = true
            }
            send(toggle) { _, error ->
                if (error == null) callback("closed")
                else callback("could not close it: ${friendlyError(error)}")
            }
        }
        if (!preferDelete) { close(); return }
        val delete = TdApi.DeleteForumTopic().apply {
            this.chatId = chatId
            forumTopicId = topic.forumTopicId
        }
        send(delete) { _, error ->
            if (error == null) callback("deleted") else close()
        }
    }

    /** Topic list of one group (all topics, paged). */
    private fun listTopics(
        chatId: Long,
        query: String,
        callback: (StorageResult<List<TdApi.ForumTopicInfo>>) -> Unit
    ) {
        listForumTopics(chatId, query) { listed ->
            when (listed) {
                is StorageResult.Success -> callback(
                    StorageResult.Success(listed.value.map { it.info })
                )
                is StorageResult.Failure -> callback(
                    StorageResult.Failure(listed.message)
                )
            }
        }
    }

    /**
     * Topic list with last messages, ALL pages. The old single
     * GetForumTopics(limit = 100) hid every topic past the first
     * 100, so after a reinstall the existing default/folder topic
     * was "missing" and a duplicate topic was created next to the
     * one holding the files. Paging follows TDLib's offset triple
     * (last topic's last-message date/id + forum topic id) until
     * totalCount is covered, a page adds nothing new, or a safety
     * cap is hit; a page failure fails the whole list so callers
     * never create blind on a partial list.
     */
    private fun listForumTopics(
        chatId: Long,
        query: String,
        callback: (StorageResult<List<TdApi.ForumTopic>>) -> Unit
    ) {
        val collected = linkedMapOf<Int, TdApi.ForumTopic>()
        var offsetDate = 0
        var offsetMessageId = 0L
        var offsetForumTopicId = 0
        var pagesLeft = 50
        lateinit var nextPage: () -> Unit
        nextPage = {
            val get = TdApi.GetForumTopics().apply {
                this.chatId = chatId
                this.query = query
                this.offsetDate = offsetDate
                this.offsetMessageId = offsetMessageId
                this.offsetForumTopicId = offsetForumTopicId
                limit = 100
            }
            send(get) { result, error ->
                val topics = result as? TdApi.ForumTopics
                if (topics == null) {
                    callback(
                        StorageResult.Failure(
                            friendlyError(
                                error
                                    ?: "Telegram did not return the topic list."
                            )
                        )
                    )
                } else {
                    val before = collected.size
                    topics.topics.forEach {
                        collected[it.info.forumTopicId] = it
                    }
                    val last = topics.topics.lastOrNull()
                    val addedNew = collected.size > before
                    val coveredAll = topics.totalCount <= 0 ||
                        collected.size >= topics.totalCount
                    // A short page alone is not proof of the end
                    // while totalCount says more topics exist.
                    if (last == null || !addedNew || coveredAll ||
                        pagesLeft <= 0
                    ) {
                        callback(
                            StorageResult.Success(collected.values.toList())
                        )
                    } else {
                        pagesLeft--
                        offsetDate = last.lastMessage?.date
                            ?: last.info.creationDate
                        offsetMessageId = last.lastMessage?.id ?: 0L
                        offsetForumTopicId = last.info.forumTopicId
                        nextPage()
                    }
                }
            }
        }
        nextPage()
    }

    /**
     * Which of several same-name topics to keep: the one whose last
     * message is a file, then the most recently active. Keeping an
     * empty duplicate while the files sit in another same-name topic
     * is why a folder could open blank.
     */
    private fun chooseTopic(topics: List<TdApi.ForumTopic>): TdApi.ForumTopic? =
        topics.maxWithOrNull(
            compareBy<TdApi.ForumTopic> {
                val lastMessage = it.lastMessage
                if (lastMessage != null &&
                    toStorageFile(lastMessage) != null
                ) 1 else 0
            }.thenBy { it.lastMessage?.date ?: 0 }
                .thenBy { it.info.creationDate }
        )

    /**
     * Merges duplicate same-name topics into the kept topic: files
     * and messages are copied over (sendCopy, already-copied ids are
     * recorded so a retry never copies twice), then a duplicate is
     * deleted only when it is proven empty or fully copied and was
     * created by the signed-in user; otherwise it is closed or kept
     * and named in the note. Files are never deleted silently.
     */
    private fun migrateDuplicateTopics(
        chatId: Long,
        winnerTopicId: Int,
        losers: List<TdApi.ForumTopicInfo>,
        callback: (String) -> Unit
    ) {
        if (losers.isEmpty()) {
            callback("")
            return
        }
        val notes = mutableListOf<String>()
        val copiedByChat = loadCopiedMigrationIds()
        val alreadyCopied = copiedByChat.getOrPut(chatId) { mutableSetOf() }
        var index = 0
        lateinit var nextLoser: () -> Unit
        nextLoser = {
            if (index >= losers.size) {
                saveCopiedMigrationIds(copiedByChat)
                callback(notes.joinToString(" "))
            } else {
                val loser = losers[index++]
                collectTopicMessages(chatId, loser.forumTopicId) { collected ->
                    val userMessages = collected.messages
                        .filterNot { isServiceMessage(it) }
                    val pending = userMessages.filter { it.id !in alreadyCopied }
                    val creatorId = (loser.creatorId as? TdApi.MessageSenderUser)
                        ?.userId ?: 0L
                    val ownTopic = creatorId != 0L &&
                        creatorId == manager.currentUserIdOrZero
                    fun finishLoser(copiedAll: Boolean, copyError: String?) {
                        when {
                            !collected.complete || !copiedAll -> {
                                notes.add(
                                    "Kept duplicate topic \"${loser.name}\": " +
                                        "not all of its messages could be " +
                                        "copied" +
                                        (copyError?.let { " ($it)" } ?: "") +
                                        ". Nothing was deleted from it."
                                )
                                nextLoser()
                            }
                            userMessages.isEmpty() || ownTopic ->
                                deleteOrCloseTopic(
                                    chatId, loser, preferDelete = true
                                ) { outcome ->
                                    notes.add(
                                        if (outcome == "deleted") {
                                            "Removed empty duplicate topic " +
                                                "\"${loser.name}\" after merging."
                                        } else if (outcome == "closed") {
                                            "Closed duplicate topic " +
                                                "\"${loser.name}\" after merging."
                                        } else {
                                            "Kept duplicate topic " +
                                                "\"${loser.name}\": $outcome."
                                        }
                                    )
                                    nextLoser()
                                }
                            else -> {
                                notes.add(
                                    "Kept duplicate topic \"${loser.name}\" " +
                                        "after copying its files into the " +
                                        "kept topic; it was not proven to " +
                                        "be created by you, so it was not " +
                                        "deleted."
                                )
                                nextLoser()
                            }
                        }
                    }
                    if (pending.isEmpty()) {
                        finishLoser(copiedAll = true, copyError = null)
                    } else {
                        val chunks = pending.map { it.id }.sorted().chunked(100)
                        var chunkIndex = 0
                        var refused = 0
                        var firstError: String? = null
                        lateinit var nextChunk: () -> Unit
                        nextChunk = {
                            if (chunkIndex >= chunks.size) {
                                finishLoser(refused == 0, firstError)
                            } else {
                                val chunk = chunks[chunkIndex++]
                                copyMigrationChunk(
                                    chatId, chunk, chatId, winnerTopicId
                                ) { copiedIds, chunkRefused, copyError ->
                                    alreadyCopied.addAll(copiedIds)
                                    saveCopiedMigrationIds(copiedByChat)
                                    refused += chunkRefused
                                    if (firstError == null) firstError = copyError
                                    nextChunk()
                                }
                            }
                        }
                        nextChunk()
                    }
                }
            }
        }
        nextLoser()
    }

    /**
     * Telegram only allows six forum topic icon colours, and only at
     * creation time. A folder colour is mapped to the nearest of
     * them for its topic icon; the exact folder colour stays stored
     * on the folder and is what every TeleCloud screen shows.
     */
    private fun nearestTopicIconColor(colorArgb: Long): Int {
        val allowed = listOf(
            0x6FB9F0, 0xFFD67E, 0xCB86DB, 0x8EEE98, 0xFF93B2, 0xFB6F5F
        )
        val red = ((colorArgb shr 16) and 0xFF).toInt()
        val green = ((colorArgb shr 8) and 0xFF).toInt()
        val blue = (colorArgb and 0xFF).toInt()
        return allowed.minByOrNull { candidate ->
            val dr = red - ((candidate shr 16) and 0xFF)
            val dg = green - ((candidate shr 8) and 0xFF)
            val db = blue - (candidate and 0xFF)
            dr * dr + dg * dg + db * db
        } ?: 0x6FB9F0
    }

    /** Creates one forum topic; Success carries the new topic id. */
    private fun createTopicInRoom(
        chatId: Long,
        name: String,
        category: StorageCategory?,
        callback: (StorageResult<Int>) -> Unit
    ) = createTopicInRoom(chatId, name, category, null, callback)

    private fun createTopicInRoom(
        chatId: Long,
        name: String,
        category: StorageCategory?,
        folderColorArgb: Long?,
        callback: (StorageResult<Int>) -> Unit
    ) {
        if (isFloodPaused()) {
            scheduleSetupRetry(
                setupNextRetryAtMs() + TelegramFloodWait.BUFFER_MS
            )
            callback(StorageResult.Failure(floodCalmMessage(layout())))
            return
        }
        val create = TdApi.CreateForumTopic().apply {
            this.chatId = chatId
            this.name = name
            isNameImplicit = false
            icon = TdApi.ForumTopicIcon().apply {
                color = folderColorArgb?.let { nearestTopicIconColor(it) }
                    ?: category?.topicIconColor ?: 0x6FB9F0
                customEmojiId = 0L
            }
        }
        send(create) { result, error ->
            val info = result as? TdApi.ForumTopicInfo
            if (info != null && info.forumTopicId != 0) {
                callback(StorageResult.Success(info.forumTopicId))
            } else {
                callback(
                    StorageResult.Failure(
                        friendlyError(error ?: "Telegram did not return the topic.")
                    )
                )
            }
        }
    }

    /**
     * Creates one room as a verified private forum GROUP through
     * [ForumGroupCreator]: basic group -> marker -> upgrade ->
     * forum toggle -> marker. The direct supergroup-creation
     * request (the channel path) is never used. Logo, default
     * topic and the chat-folder tab are added by setup afterwards.
     */
    private fun createRoom(
        roomKey: String,
        title: String,
        callback: (ForumGroupCreator.Outcome) -> Unit
    ) {
        ForumGroupCreator(
            onChatIdKnown = { chatId ->
                // Persisted immediately, before forum toggle/topic/
                // logo: a flood wait from here resumes this chat.
                persistHalfFinishedRoom(roomKey, chatId)
            }
        ) { function, handler ->
            send(function, handler = handler)
        }.create(
            title,
            "Private TeleCloud storage room. " +
                "Files here belong to your account.",
            callback
        )
    }

    // ---------- old channel migration ----------

    /**
     * Source message ids already copied out of an old channel whose
     * originals could not (or must not) be deleted yet, keyed by old
     * chat id. Persisted so a retry never copies the same file twice.
     */
    private fun loadCopiedMigrationIds(): MutableMap<Long, MutableSet<Long>> {
        val map = mutableMapOf<Long, MutableSet<Long>>()
        try {
            val raw = JSONObject(
                prefs.getString("migration_copied_message_ids", "{}") ?: "{}"
            )
            raw.keys().forEach { key ->
                val chatId = key.toLongOrNull() ?: return@forEach
                val array = raw.optJSONArray(key) ?: return@forEach
                map[chatId] = (0 until array.length())
                    .map { array.optLong(it, 0L) }.filter { it != 0L }
                    .toMutableSet()
            }
        } catch (_: Exception) { }
        return map
    }

    private fun saveCopiedMigrationIds(map: Map<Long, Set<Long>>) {
        val raw = JSONObject()
        map.forEach { (chatId, ids) ->
            if (ids.isNotEmpty()) raw.put(chatId.toString(), JSONArray(ids.toList()))
        }
        prefs.edit().putString("migration_copied_message_ids", raw.toString()).commit()
    }

    /**
     * Service messages (topic created, member joined, pinned, and so
     * on) are not user files and are not migrated. Matched by content
     * class name so an unknown future content type is treated as user
     * content and copied, never silently dropped.
     */
    private fun isServiceMessage(message: TdApi.Message): Boolean =
        message.content.javaClass.simpleName in SERVICE_MESSAGE_TYPES

    private data class CollectedMessages(
        val messages: List<TdApi.Message>,
        val complete: Boolean,
        val error: String? = null
    )

    /** Whole-chat history, newest to oldest, capped for safety. */
    private fun collectChatHistory(
        chatId: Long,
        callback: (CollectedMessages) -> Unit
    ) {
        val collected = linkedMapOf<Long, TdApi.Message>()
        var fromMessageId = 0L
        lateinit var nextPage: () -> Unit
        nextPage = {
            send(TdApi.GetChatHistory(chatId, fromMessageId, 0, 100, false)) { result, error ->
                val page = (result as? TdApi.Messages)?.messages?.toList()
                when {
                    page == null -> callback(
                        CollectedMessages(
                            collected.values.toList(), complete = false,
                            error = friendlyError(
                                error ?: "Telegram did not return the channel history."
                            )
                        )
                    )
                    page.isEmpty() -> callback(
                        CollectedMessages(collected.values.toList(), complete = true)
                    )
                    else -> {
                        page.forEach { collected[it.id] = it }
                        val oldest = page.minOf { it.id }
                        val decision = HistoryPaging.decide(
                            page.size, oldest, fromMessageId
                        )
                        when {
                            // A short page is not the end of
                            // history; only an empty page or a
                            // page with nothing older is.
                            decision.historyEnded -> callback(
                                CollectedMessages(
                                    collected.values.toList(), complete = true
                                )
                            )
                            collected.size >= MIGRATION_SCAN_CAP -> callback(
                                CollectedMessages(
                                    collected.values.toList(), complete = false,
                                    error = "more than $MIGRATION_SCAN_CAP messages " +
                                        "to check in one setup run"
                                )
                            )
                            oldest == 0L || oldest == fromMessageId -> callback(
                                CollectedMessages(
                                    collected.values.toList(), complete = false,
                                    error = "Telegram history paging did not advance"
                                )
                            )
                            else -> {
                                fromMessageId = oldest
                                nextPage()
                            }
                        }
                    }
                }
            }
        }
        nextPage()
    }

    /** One forum topic's messages via SearchChatMessages paging. */
    private fun collectTopicMessages(
        chatId: Long,
        topicId: Int,
        callback: (CollectedMessages) -> Unit
    ) {
        val collected = linkedMapOf<Long, TdApi.Message>()
        var fromMessageId = 0L
        lateinit var nextPage: () -> Unit
        nextPage = {
            val search = TdApi.SearchChatMessages().apply {
                this.chatId = chatId
                this.topicId = TdApi.MessageTopicForum().apply {
                    forumTopicId = topicId
                }
                query = ""
                senderId = null
                this.fromMessageId = fromMessageId
                offset = 0
                limit = 100
                filter = null
            }
            send(search) { result, error ->
                val found = result as? TdApi.FoundChatMessages
                when {
                    found == null -> callback(
                        CollectedMessages(
                            collected.values.toList(), complete = false,
                            error = friendlyError(
                                error ?: "Telegram did not return the topic messages."
                            )
                        )
                    )
                    else -> {
                        found.messages.forEach { collected[it.id] = it }
                        val next = found.nextFromMessageId
                        when {
                            next == 0L || found.messages.isEmpty() -> callback(
                                CollectedMessages(
                                    collected.values.toList(), complete = true
                                )
                            )
                            collected.size >= MIGRATION_SCAN_CAP -> callback(
                                CollectedMessages(
                                    collected.values.toList(), complete = false,
                                    error = "more than $MIGRATION_SCAN_CAP messages " +
                                        "to check in one setup run"
                                )
                            )
                            next == fromMessageId -> callback(
                                CollectedMessages(
                                    collected.values.toList(), complete = false,
                                    error = "Telegram topic paging did not advance"
                                )
                            )
                            else -> {
                                fromMessageId = next
                                nextPage()
                            }
                        }
                    }
                }
            }
        }
        nextPage()
    }

    /**
     * Copies one chunk (at most 100, ascending ids) with sendCopy, so
     * no "forwarded from" header. Callback: source ids Telegram
     * confirmed copied, refused count, and Telegram's error if the
     * whole chunk failed. Alignment of the returned array with the
     * input ids is TDLib's contract; a size mismatch confirms nothing.
     */
    private fun copyMigrationChunk(
        fromChatId: Long,
        messageIds: List<Long>,
        toChatId: Long,
        toTopicId: Int?,
        callback: (copiedSourceIds: List<Long>, refused: Int, error: String?) -> Unit
    ) {
        if (isFloodPaused()) {
            callback(
                emptyList(), messageIds.size, floodCalmMessage(layout())
            )
            return
        }
        val forward = TdApi.ForwardMessages().apply {
            chatId = toChatId
            topicId = toTopicId?.let {
                TdApi.MessageTopicForum().apply { forumTopicId = it }
            }
            this.fromChatId = fromChatId
            this.messageIds = messageIds.toLongArray()
            options = null
            sendCopy = true
            removeCaption = false
        }
        send(forward) { result, error ->
            val messages = (result as? TdApi.Messages)?.messages
            when {
                messages == null -> callback(
                    emptyList(), messageIds.size,
                    friendlyError(error ?: "Telegram refused the copy.")
                )
                messages.size != messageIds.size -> callback(
                    emptyList(), messageIds.size,
                    "Telegram returned an unexpected copy result, so " +
                        "nothing was confirmed copied."
                )
                else -> {
                    val copied = messageIds.filterIndexed { index, _ ->
                        messages[index] != null
                    }
                    callback(copied, messageIds.size - copied.size, null)
                }
            }
        }
    }

    /**
     * Proof an old channel was created by this app, required before it
     * may be deleted: either this app's persisted layout mapped it as
     * the room (only the buggy createRoom ever mapped a channel), or
     * it has the exact TeleCloud title, the signed-in user is its
     * creator, and its description carries the app's room marker.
     * Anything less is kept, with files copied but originals left.
     */
    private fun proveAppCreatedChannel(
        source: ChannelMigrationSource,
        chat: TdApi.Chat,
        callback: (Boolean) -> Unit
    ) {
        // wasMapped now means only that this app's persisted layout
        // pointed at this chat as the room, or setup created it this
        // run. A pending record alone no longer counts as proof.
        if (source.wasMapped) {
            callback(true)
            return
        }
        proveTeleCloudChat(chat, source.title) { proven, _ ->
            callback(proven == true)
        }
    }

    /**
     * Moves files out of old channels into the proper forum groups.
     *
     * For each source: topics are listed when Telegram allows it and
     * each topic's files go to the matching group topic (default topic
     * to default topic, folder topic to that folder's recreated topic,
     * any other topic recreated under the same name); a non-forum
     * channel's whole history goes to the group's default topic.
     * Copies use ForwardMessages with sendCopy. Originals are deleted
     * chunk by chunk only for a proven app-created channel and only
     * after Telegram confirmed the copy; for an unproven channel the
     * copied ids are recorded so retries do not duplicate, and the
     * originals stay.
     *
     * The old channel is deleted only when enumeration was complete,
     * every user message was copied, and app-creation is proven. If
     * deletion fails, leaving is tried and the exact outcome reported.
     * In every other case the channel is kept, stays pending for
     * retry, and is named exactly in the returned status. User files
     * are never silently deleted.
     */
    /**
     * Deletes ONE duplicate group only when it is proven empty and
     * proven TeleCloud's: exact title, description marker, creator
     * proof, not the keeper, and a complete history page holding
     * service messages only. [handled] false means "not eligible
     * for outright deletion" (has user messages, marker unproven,
     * a channel, history too long to prove empty): the caller then
     * runs the normal file-migration path, which copies files
     * before any deletion and never deletes a group with files.
     * [stopAll] true on a flood wait: cleanup stops immediately.
     */
    private fun tryCleanupEmptyDuplicate(
        source: ChannelMigrationSource,
        keeperChatId: Long,
        callback: (
            handled: Boolean, note: String, failed: Boolean,
            stillPending: Boolean, deleted: Boolean, stopAll: Boolean
        ) -> Unit
    ) {
        if (source.sourceKind != "duplicateGroup" ||
            keeperChatId == 0L || source.oldChatId == keeperChatId
        ) {
            callback(false, "", false, true, false, false)
            return
        }
        send(TdApi.GetChat(source.oldChatId)) { result, error ->
            val chat = result as? TdApi.Chat
            val type = chat?.type as? TdApi.ChatTypeSupergroup
            val isGroup = chat != null &&
                (chat.type is TdApi.ChatTypeBasicGroup ||
                    (type != null && !type.isChannel))
            when {
                chat == null && error != null && isNotFound(error) ->
                    callback(
                        true, "", false, false, false, false
                    )
                chat == null && isFloodPaused() -> callback(
                    true, floodCalmMessage(layout()), true, true,
                    false, true
                )
                chat == null || !isGroup ||
                    chat.title != source.title ->
                    callback(false, "", false, true, false, false)
                else -> proveTeleCloudChat(chat, source.title) { proven, _ ->
                    when {
                        proven != true && isFloodPaused() -> callback(
                            true, floodCalmMessage(layout()), true,
                            true, false, true
                        )
                        proven != true ->
                            callback(false, "", false, true, false, false)
                        // Whole history, paged: a short first page
                        // never proves a duplicate is empty.
                        else -> collectChatHistory(source.oldChatId) { collected ->
                            val messages = if (collected.error == null) {
                                collected.messages
                            } else null
                            val userMessages = messages
                                ?.count { !isServiceMessage(it) }
                            val eligible = messages != null &&
                                DuplicateGroupCleanup.isEligible(
                                    exactTitle = chat.title ==
                                        source.title,
                                    hasTeleCloudMarker = true,
                                    creatorProven = true,
                                    isKeeper = false,
                                    historyComplete = collected.complete,
                                    userMessageCount = userMessages ?: -1
                                )
                            when {
                                messages == null && isFloodPaused() ->
                                    callback(
                                        true, floodCalmMessage(layout()),
                                        true, true, false, true
                                    )
                                !eligible -> callback(
                                    false, "", false, true, false, false
                                )
                                else -> {
                                    val delete = TdApi.DeleteChat().apply {
                                        chatId = source.oldChatId
                                    }
                                    send(delete) { _, deleteError ->
                                        when {
                                            deleteError == null -> callback(
                                                true, "", false, false,
                                                true, false
                                            )
                                            isFloodPaused() -> callback(
                                                true,
                                                floodCalmMessage(layout()),
                                                true, true, false, true
                                            )
                                            else -> callback(
                                                true,
                                                "One empty duplicate " +
                                                    "\"${source.title}\" " +
                                                    "group could not be " +
                                                    "removed yet.",
                                                true, true, false, false
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    private fun migrateChannelSources(
        sources: List<ChannelMigrationSource>,
        layout: StorageLayout,
        sectorTopicIds: Map<String, Int>,
        onStatus: (String) -> Unit,
        onSourceDone: (ChannelMigrationSource, stillPending: Boolean) -> Unit,
        callback: (MigrationOutcome) -> Unit
    ) {
        val notes = mutableListOf<String>()
        var anyFailed = false
        var cleanupDeleted = 0
        var cleanupDeferred = 0
        var floodStopped = false
        val copiedIdsByChat = loadCopiedMigrationIds()
        var sourceIndex = 0

        fun finish() {
            saveCopiedMigrationIds(copiedIdsByChat)
            val status = when {
                floodStopped -> floodCalmMessage(layout)
                else -> {
                    val parts = mutableListOf<String>()
                    if (cleanupDeleted > 0) {
                        parts.add(
                            "Removed $cleanupDeleted empty duplicate " +
                                "group(s)."
                        )
                    }
                    if (cleanupDeferred > 0) {
                        parts.add(
                            "Duplicate cleanup continues automatically."
                        )
                    }
                    parts.addAll(notes)
                    SetupErrorText.short(
                        "Migration: " + parts.joinToString(" ")
                    )
                }
            }
            callback(
                MigrationOutcome(
                    status = status,
                    failed = anyFailed,
                    deferredCleanup = cleanupDeferred > 0
                )
            )
        }

        lateinit var nextSource: () -> Unit
        nextSource = {
            when {
                sourceIndex >= sources.size -> finish()
                isFloodPaused() -> {
                    // Stop on flood: remaining sources stay pending,
                    // no further copy/delete mutation is attempted.
                    floodStopped = true
                    anyFailed = true
                    while (sourceIndex < sources.size) {
                        onSourceDone(sources[sourceIndex++], true)
                    }
                    finish()
                }
                else -> {
                    val source = sources[sourceIndex++]
                    val keeperChatId = if (source.category != null) {
                        layout.roomChatIds[source.category] ?: 0L
                    } else {
                        layout.allBackupChatId
                    }
                    fun migrateNormally() {
                        migrateOneChannel(
                            source, layout, sectorTopicIds,
                            copiedIdsByChat, onStatus
                        ) { note, failed, stillPending ->
                            if (note.isNotBlank()) notes.add(note)
                            if (failed) anyFailed = true
                            saveCopiedMigrationIds(copiedIdsByChat)
                            onSourceDone(source, stillPending)
                            nextSource()
                        }
                    }
                    when {
                        source.sourceKind == "duplicateGroup" &&
                            cleanupDeleted >=
                            DuplicateGroupCleanup.MAX_DELETES_PER_RUN -> {
                            // Small batch per run, rate-limited: the
                            // rest continue on the scheduled run.
                            cleanupDeferred++
                            onSourceDone(source, true)
                            nextSource()
                        }
                        source.sourceKind == "duplicateGroup" ->
                            tryCleanupEmptyDuplicate(
                                source, keeperChatId
                            ) { handled, note, failed, stillPending,
                                deleted, stopAll ->
                                when {
                                    !handled -> migrateNormally()
                                    else -> {
                                        if (deleted) cleanupDeleted++
                                        if (note.isNotBlank() && !stopAll) {
                                            notes.add(note)
                                        }
                                        if (failed) anyFailed = true
                                        if (stopAll) floodStopped = true
                                        onSourceDone(source, stillPending)
                                        if (deleted) {
                                            mainHandler.postDelayed(
                                                { nextSource() },
                                                DuplicateGroupCleanup
                                                    .DELETE_DELAY_MS
                                            )
                                        } else {
                                            nextSource()
                                        }
                                    }
                                }
                            }
                        else -> migrateNormally()
                    }
                }
            }
        }
        nextSource()
    }

    /** One old channel. Callback: exact note, failed, stillPending. */
    private fun migrateOneChannel(
        source: ChannelMigrationSource,
        layout: StorageLayout,
        sectorTopicIds: Map<String, Int>,
        copiedIdsByChat: MutableMap<Long, MutableSet<Long>>,
        onStatus: (String) -> Unit,
        callback: (note: String, failed: Boolean, stillPending: Boolean) -> Unit
    ) {
        val destChatId = if (source.category != null) {
            layout.roomChatIds[source.category] ?: 0L
        } else {
            layout.allBackupChatId
        }
        val defaultTopicId = sectorTopicIds[
            StorageRouting.sectorKey(
                source.roomKey, StorageRouting.defaultSectorFor(source.roomKey)
            )
        ]?.takeIf { it != 0 }

        send(TdApi.GetChat(source.oldChatId)) { result, error ->
            val chat = result as? TdApi.Chat
            when {
                chat == null && error != null && isNotFound(error) -> {
                    copiedIdsByChat.remove(source.oldChatId)
                    callback(
                        "The ${source.label} \"${source.title}\" is already gone; " +
                            "nothing to move.", false, false
                    )
                }
                chat == null -> callback(
                    "Kept the ${source.label} \"${source.title}\": it could not be " +
                        "checked (${friendlyError(error ?: "unknown Telegram error")}). " +
                        "Its files are untouched. TeleCloud will retry automatically.",
                    true, true
                )
                destChatId == 0L || destChatId == source.oldChatId -> callback(
                    "Kept the ${source.label} \"${chat.title}\": the proper " +
                        "\"${source.title}\" group is not ready yet, so its " +
                        "files were not moved and nothing was deleted. " +
                        "TeleCloud will retry automatically.",
                    false, true
                )
                else -> proveAppCreatedChannel(source, chat) { appCreated ->
                    enumerateChannelTopics(
                        source, chat
                    ) { groups, enumerationComplete, enumerationError ->
                        copyChannelGroups(
                            source, chat, appCreated, destChatId, defaultTopicId,
                            groups, enumerationComplete, enumerationError,
                            copiedIdsByChat, onStatus, callback
                        )
                    }
                }
            }
        }
    }

    /**
     * Splits an old channel's user messages by topic name when topics
     * can be listed, otherwise one whole-history group (null name)
     * destined for the default topic. Service messages are excluded.
     */
    private fun enumerateChannelTopics(
        source: ChannelMigrationSource,
        chat: TdApi.Chat,
        callback: (
            groups: List<Pair<String?, List<TdApi.Message>>>,
            complete: Boolean,
            error: String?
        ) -> Unit
    ) {
        listTopics(source.oldChatId, "") { listed ->
            val topics = (listed as? StorageResult.Success)?.value.orEmpty()
            if (topics.isEmpty()) {
                // Non-forum channel (the v0.4.3 bug shape) or topic
                // listing refused: whole history to the default topic.
                collectChatHistory(source.oldChatId) { collected ->
                    callback(
                        listOf(
                            null to collected.messages
                                .filterNot { isServiceMessage(it) }
                        ),
                        collected.complete,
                        collected.error
                    )
                }
                return@listTopics
            }
            val groups = mutableListOf<Pair<String?, List<TdApi.Message>>>()
            // listTopics pages through every topic now, so a
            // successful listing is complete at any topic count.
            var complete = listed is StorageResult.Success
            var firstError: String? = if (complete) null else
                "its topics could not be listed"
            var index = 0
            lateinit var nextTopic: () -> Unit
            nextTopic = {
                if (index >= topics.size) {
                    callback(groups, complete, firstError)
                } else {
                    val topic = topics[index++]
                    collectTopicMessages(source.oldChatId, topic.forumTopicId) { collected ->
                        groups.add(
                            (if (topic.isGeneral) null else topic.name) to
                                collected.messages.filterNot { isServiceMessage(it) }
                        )
                        if (!collected.complete) {
                            complete = false
                            if (firstError == null) firstError = collected.error
                        }
                        nextTopic()
                    }
                }
            }
            nextTopic()
        }
    }

    /** Copies every enumerated group, then deletes or keeps the channel. */
    private fun copyChannelGroups(
        source: ChannelMigrationSource,
        chat: TdApi.Chat,
        appCreated: Boolean,
        destChatId: Long,
        defaultTopicId: Int?,
        groups: List<Pair<String?, List<TdApi.Message>>>,
        enumerationComplete: Boolean,
        enumerationError: String?,
        copiedIdsByChat: MutableMap<Long, MutableSet<Long>>,
        onStatus: (String) -> Unit,
        callback: (note: String, failed: Boolean, stillPending: Boolean) -> Unit
    ) {
        val alreadyCopied = copiedIdsByChat.getOrPut(source.oldChatId) { mutableSetOf() }
        val totalUserMessages = groups.sumOf { it.second.size }
        val totalFiles = groups.sumOf { group ->
            group.second.count { toStorageFile(it) != null }
        }
        var copiedFiles = 0
        var copiedOther = 0
        var previouslyCopied = 0
        var unmigrated = 0
        var firstCopyError: String? = enumerationError
        val destinationCache = mutableMapOf<String, Int?>()

        fun finishCopying() {
            val allCopied = enumerationComplete && unmigrated == 0
            val movedText = when {
                totalUserMessages == 0 -> "it held no files or messages"
                copiedOther == 0 && previouslyCopied == 0 ->
                    "moved $copiedFiles file(s) into the group"
                else -> "copied $copiedFiles file(s) and $copiedOther other " +
                    "message(s) into the group" +
                    if (previouslyCopied > 0) {
                        " ($previouslyCopied already copied on an earlier run)"
                    } else ""
            }
            when {
                !allCopied -> callback(
                    "Kept the ${source.label} \"${chat.title}\": " +
                        (if (enumerationComplete) {
                            "$unmigrated of $totalUserMessages message(s) " +
                                "($totalFiles file(s) in total) could not " +
                                "be copied"
                        } else {
                            "not all of its messages could be checked and " +
                                "copied ($totalUserMessages message(s), " +
                                "$totalFiles file(s) seen so far)"
                        }) +
                        (firstCopyError?.let { " ($it)" } ?: "") +
                        ". They are still in the ${source.label} and nothing was " +
                        "deleted from it. TeleCloud will retry automatically.",
                    true, true
                )
                !appCreated -> callback(
                    "Kept the ${source.label} \"${chat.title}\": $movedText, but " +
                        "it was not proven to be created by " +
                        "TeleCloud, so it and its originals were left " +
                        "untouched. Delete it yourself in Telegram if " +
                        "you do not need it.",
                    false, true
                )
                else -> {
                    // Proven app-created and everything copied: the
                    // channel may now be removed. DeleteChat first;
                    // if Telegram refuses, leaving is tried and the
                    // exact outcome is reported either way.
                    onStatus("Removing the empty ${source.label} \"${chat.title}\"")
                    val delete = TdApi.DeleteChat().apply {
                        chatId = source.oldChatId
                    }
                    send(delete) { _, deleteError ->
                        if (deleteError == null) {
                            copiedIdsByChat.remove(source.oldChatId)
                            callback(
                                "The ${source.label} \"${chat.title}\" was removed " +
                                    "after migration: $movedText.",
                                false, false
                            )
                        } else {
                            val leave = TdApi.LeaveChat().apply {
                                chatId = source.oldChatId
                            }
                            send(leave) { _, leaveError ->
                                if (leaveError == null) {
                                    copiedIdsByChat.remove(source.oldChatId)
                                    callback(
                                        "Left the ${source.label} \"${chat.title}\" " +
                                            "after migration: $movedText. " +
                                            "Telegram would not delete it " +
                                            "(${friendlyError(deleteError)}), " +
                                            "so it may still exist without you.",
                                        false, false
                                    )
                                } else {
                                    callback(
                                        "Kept the ${source.label} \"${chat.title}\": " +
                                            "$movedText, but Telegram would " +
                                            "not delete it " +
                                            "(${friendlyError(deleteError)}) " +
                                            "or let you leave it " +
                                            "(${friendlyError(leaveError)}). " +
                                            "Your files are in the group; " +
                                            "delete it yourself in " +
                                            "Telegram if you do not need it.",
                                        false, true
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        // Destination topic for one source topic name, adopting or
        // recreating folder/unknown topics in the new group.
        fun resolveDestination(
            topicName: String?,
            done: (Int?) -> Unit
        ) {
            val defaultName = StorageRouting.defaultSectorFor(source.roomKey)
            val legacyNames = StorageRouting.LEGACY_EXTRA_TOPICS[source.roomKey]
                .orEmpty()
            when {
                topicName == null ||
                    topicName == defaultName ||
                    legacyNames.any { it == topicName } ->
                    done(defaultTopicId)
                else -> {
                    val cacheKey = topicName.lowercase()
                    if (cacheKey in destinationCache) {
                        done(destinationCache[cacheKey])
                        return
                    }
                    val folderMapping = folderMappings().firstOrNull { mapping ->
                        mapping.folderName == topicName &&
                            (source.category == null ||
                                mapping.category == source.category)
                    }
                    if (folderMapping != null &&
                        folderMapping.roomChatId == destChatId
                    ) {
                        destinationCache[cacheKey] = folderMapping.topicId
                        done(folderMapping.topicId)
                        return
                    }
                    listTopics(destChatId, topicName) { listed ->
                        val adopted = (listed as? StorageResult.Success)?.value
                            ?.firstOrNull {
                                !it.isGeneral &&
                                    it.name == topicName &&
                                    it.forumTopicId != defaultTopicId
                            }
                        if (adopted != null) {
                            destinationCache[cacheKey] = adopted.forumTopicId
                            if (folderMapping != null) {
                                persistFolderMapping(
                                    folderMapping.copy(
                                        roomChatId = destChatId,
                                        topicId = adopted.forumTopicId
                                    )
                                )
                            }
                            done(adopted.forumTopicId)
                        } else {
                            createTopicInRoom(
                                destChatId, topicName, source.category
                            ) { created ->
                                val topicId =
                                    (created as? StorageResult.Success)?.value
                                destinationCache[cacheKey] = topicId
                                if (topicId != null && folderMapping != null) {
                                    persistFolderMapping(
                                        folderMapping.copy(
                                            roomChatId = destChatId,
                                            topicId = topicId
                                        )
                                    )
                                }
                                if (created is StorageResult.Failure &&
                                    firstCopyError == null
                                ) {
                                    firstCopyError = created.message
                                }
                                done(topicId)
                            }
                        }
                    }
                }
            }
        }

        var groupIndex = 0
        lateinit var nextGroup: () -> Unit
        nextGroup = {
            if (groupIndex >= groups.size) {
                finishCopying()
            } else {
                val (topicName, messages) = groups[groupIndex++]
                val pending = messages.filter { it.id !in alreadyCopied }
                previouslyCopied += messages.size - pending.size
                if (pending.isEmpty()) {
                    nextGroup()
                } else {
                    resolveDestination(topicName) { destTopicId ->
                        if (destTopicId == null) {
                            unmigrated += pending.size
                            if (firstCopyError == null) {
                                firstCopyError = "the matching topic in " +
                                    "the \"${source.title}\" group is not ready"
                            }
                            nextGroup()
                        } else {
                            onStatus(
                                "Moving ${pending.size} message(s) from the " +
                                    "old \"${chat.title}\" channel into the group"
                            )
                            val fileIds = pending
                                .filter { toStorageFile(it) != null }
                                .map { it.id }.toSet()
                            val chunks = pending.map { it.id }.sorted().chunked(100)
                            var chunkIndex = 0
                            lateinit var nextChunk: () -> Unit
                            nextChunk = {
                                if (chunkIndex >= chunks.size) {
                                    nextGroup()
                                } else {
                                    val chunk = chunks[chunkIndex++]
                                    copyMigrationChunk(
                                        source.oldChatId, chunk,
                                        destChatId, destTopicId
                                    ) { copiedSourceIds, refused, copyError ->
                                        copiedFiles += copiedSourceIds
                                            .count { it in fileIds }
                                        copiedOther += copiedSourceIds
                                            .count { it !in fileIds }
                                        unmigrated += refused
                                        if (copyError != null &&
                                            firstCopyError == null
                                        ) {
                                            firstCopyError = copyError
                                        }
                                        if (copiedSourceIds.isEmpty()) {
                                            nextChunk()
                                        } else if (appCreated) {
                                            // Originals deleted only after
                                            // Telegram confirmed the copy,
                                            // and only in a proven
                                            // app-created channel.
                                            send(
                                                TdApi.DeleteMessages(
                                                    source.oldChatId,
                                                    copiedSourceIds.toLongArray(),
                                                    true
                                                )
                                            ) { _, deleteError ->
                                                if (deleteError != null) {
                                                    alreadyCopied.addAll(
                                                        copiedSourceIds
                                                    )
                                                    saveCopiedMigrationIds(
                                                        copiedIdsByChat
                                                    )
                                                }
                                                nextChunk()
                                            }
                                        } else {
                                            alreadyCopied.addAll(copiedSourceIds)
                                            saveCopiedMigrationIds(copiedIdsByChat)
                                            nextChunk()
                                        }
                                    }
                                }
                            }
                            nextChunk()
                        }
                    }
                }
            }
        }
        nextGroup()
    }


    private fun chatFolderObject(
        base: TdApi.ChatFolder?,
        includedChatIds: LongArray,
        pinnedChatIds: LongArray? = null
    ): TdApi.ChatFolder = TdApi.ChatFolder().apply {
        name = base?.name ?: TdApi.ChatFolderName().apply {
            text = TdApi.FormattedText(CHAT_FOLDER_NAME, emptyArray())
            animateCustomEmoji = false
        }
        icon = base?.icon
        colorId = base?.colorId ?: -1
        isShareable = base?.isShareable ?: false
        this.pinnedChatIds = pinnedChatIds ?: base?.pinnedChatIds ?: longArrayOf()
        this.includedChatIds = includedChatIds
        excludedChatIds = base?.excludedChatIds ?: longArrayOf()
        excludeMuted = base?.excludeMuted ?: false
        excludeRead = base?.excludeRead ?: false
        excludeArchived = base?.excludeArchived ?: false
        includeContacts = base?.includeContacts ?: false
        includeNonContacts = base?.includeNonContacts ?: false
        includeBots = base?.includeBots ?: false
        includeGroups = base?.includeGroups ?: false
        includeChannels = base?.includeChannels ?: false
    }

    /**
     * Ensures the "TeleCloud" chat folder tab exists and includes every
     * group. This step always runs at the end of setup (and on its own
     * via [retryChatFolderTab]); an earlier step failing never skips
     * it. An existing tab is edited: the 6 group ids are unioned in,
     * old channel ids in [removeChatIds] are taken out, and chats the
     * user added themselves are kept. A missing tab is created with
     * CreateChatFolder. With fewer than 6 groups ready the tab is
     * still created/updated with the groups that exist, but success is
     * not claimed: the warning says exactly how many of 6 are in.
     *
     * Success is reported only after GetChatFolder confirms all 6
     * group ids are included (or pinned) and no removed old channel
     * id remains. Any Telegram refusal, including the chat folder
     * limit, is a Failure carrying Telegram's exact error and what to
     * do; the caller persists it as the tab warning.
     */
    private fun ensureChatFolderTab(
        layout: StorageLayout,
        removeChatIds: Set<Long>,
        callback: (StorageResult<StorageLayout>) -> Unit
    ) {
        val roomIds = layout.allRoomChatIds.filter { it != 0L }.distinct()
        val staleIds = removeChatIds - roomIds.toSet()

        if (roomIds.isEmpty()) {
            callback(
                StorageResult.Failure(
                    "The \"$CHAT_FOLDER_NAME\" tab was not created because " +
                        "no TeleCloud groups exist yet. Fix the group setup " +
                        "error above, then TeleCloud will retry automatically.",
                    layout
                )
            )
            return
        }

        // Exact Telegram error plus what to do. The folder limit is
        // named plainly only when Telegram's error actually says so;
        // other errors are shown as-is, never dressed up as the limit.
        fun tabFailure(action: String, error: String?): String {
            val raw = error ?: "unknown Telegram error"
            if (TelegramFloodWait.isFlood(raw)) {
                recordFloodWait(raw)
                return floodCalmMessage(layout)
            }
            val limitHit = raw.contains("CHAT_FOLDER_LIMIT", ignoreCase = true) ||
                raw.contains("CHAT_FILTERS_TOO_MUCH", ignoreCase = true) ||
                raw.contains("FILTERS_TOO_MUCH", ignoreCase = true) ||
                raw.contains("too many chat folders", ignoreCase = true) ||
                raw.contains("too many folders", ignoreCase = true) ||
                (raw.contains("limit", ignoreCase = true) &&
                    raw.contains("folder", ignoreCase = true))
            return if (limitHit) {
                "The \"$CHAT_FOLDER_NAME\" tab was not created because " +
                    "Telegram's chat folder limit is full. Remove another " +
                    "chat folder in Telegram (Settings, Chat Folders), " +
                    "TeleCloud will retry automatically. Your groups and their default topics " +
                    "still work without the tab. (Telegram said: $raw)"
            } else {
                "The \"$CHAT_FOLDER_NAME\" tab could not be $action. " +
                    "Telegram said: $raw. TeleCloud will retry the tab automatically. " +
                    "Your groups and their default topics still work " +
                    "without the tab."
            }
        }

        // Persist a tab id the moment Telegram returns it, before
        // verification: if the process dies or a flood wait hits
        // during verify, the next run edits THIS tab instead of
        // relying on UpdateChatFolders having arrived and creating
        // a second "TeleCloud" tab (groups then look like they are
        // not inside any folder).
        fun persistTabId(folderId: Int) {
            if (folderId == 0) return
            val fresh = layout()
            if (fresh.chatFolderId != folderId) {
                persistLayout(fresh.copy(chatFolderId = folderId))
            }
        }

        // Only claim the tab once Telegram confirms all 6 groups are
        // really included in it and no old channel id remains.
        // Read-back can lag the create/edit by a moment, so a
        // missing/stale read is re-verified once after a short wait
        // before it is reported as not confirmed.
        fun verifyTab(folderId: Int, retried: Boolean = false) {
            persistTabId(folderId)
            val get = TdApi.GetChatFolder().apply { chatFolderId = folderId }
            send(get) { result, error ->
                val folder = result as? TdApi.ChatFolder
                val included = folder?.let {
                    it.includedChatIds.toList() + it.pinnedChatIds.toList()
                }.orEmpty()
                val missing = roomIds.filter { it !in included }
                val stalePresent = staleIds.filter { it in included }
                when {
                    folder != null && missing.isEmpty() &&
                        stalePresent.isEmpty() && roomIds.size == 6 ->
                        callback(
                            StorageResult.Success(
                                layout.copy(chatFolderId = folderId)
                            )
                        )
                    folder != null && missing.isEmpty() &&
                        stalePresent.isEmpty() -> callback(
                        StorageResult.Failure(
                            "TeleCloud tab: ${roomIds.size} of 6 groups. " +
                                "It updates to 6 of 6 automatically once " +
                                "the remaining group is ready.",
                            layout.copy(chatFolderId = folderId)
                        )
                    )
                    folder != null && !retried &&
                        (missing.isNotEmpty() || stalePresent.isNotEmpty()) ->
                        mainHandler.postDelayed(
                            { verifyTab(folderId, retried = true) }, 1500L
                        )
                    else -> callback(
                        StorageResult.Failure(
                            "The \"$CHAT_FOLDER_NAME\" tab could not be " +
                                "confirmed to contain all 6 groups" +
                                (if (missing.isNotEmpty()) {
                                    " (${missing.size} group(s) missing from it)"
                                } else "") +
                                (if (stalePresent.isNotEmpty()) {
                                    " (an old channel is still in it)"
                                } else "") +
                                (error?.let { ": $it" } ?: ".") +
                                " TeleCloud will retry the tab automatically. The " +
                                "groups still work from your chat list.",
                            layout.copy(chatFolderId = folderId)
                        )
                    )
                }
            }
        }

        fun createTab() {
            val create = TdApi.CreateChatFolder().apply {
                folder = chatFolderObject(null, roomIds.toLongArray())
            }
            send(create) { result, error ->
                val info = result as? TdApi.ChatFolderInfo
                if (info != null) {
                    persistTabId(info.id)
                    verifyTab(info.id)
                } else {
                    callback(
                        StorageResult.Failure(tabFailure("created", error), layout)
                    )
                }
            }
        }

        fun editTab(folderId: Int) {
            persistTabId(folderId)
            val get = TdApi.GetChatFolder().apply { chatFolderId = folderId }
            send(get) { result, error ->
                val existing = result as? TdApi.ChatFolder
                if (existing == null) {
                    // Persisted/adopted id no longer exists: create fresh.
                    createTab()
                } else {
                    val included = (existing.includedChatIds.toList()
                        .filter { it !in staleIds } + roomIds)
                        .distinct().toLongArray()
                    val pinned = existing.pinnedChatIds.toList()
                        .filter { it !in staleIds }.distinct().toLongArray()
                    val edit = TdApi.EditChatFolder().apply {
                        chatFolderId = folderId
                        folder = chatFolderObject(existing, included, pinned)
                    }
                    send(edit) { editResult, editError ->
                        val info = editResult as? TdApi.ChatFolderInfo
                        if (info != null) {
                            verifyTab(info.id)
                        } else {
                            callback(
                                StorageResult.Failure(
                                    tabFailure("updated", editError ?: error),
                                    layout
                                )
                            )
                        }
                    }
                }
            }
        }

        // Adoption by exact name + the group ids inside the tab
        // (TeleCloudAdoption.chooseTab). Candidates are the
        // persisted tab id and every tab exactly named TeleCloud;
        // each is read back with GetChatFolder so the ids inside
        // decide, not list order. The old code took the first
        // case-insensitive name match and, when UpdateChatFolders
        // had not arrived yet (or arrived before this storage
        // object existed), created a second TeleCloud tab.
        fun adoptOrCreate(waitsLeft: Int) {
            val folders = knownChatFolders
                ?: manager.knownChatFolderInfos
            if (folders == null && layout.chatFolderId == 0) {
                // TDLib has not reported chat folders yet: an
                // existing TeleCloud tab may still appear, so
                // wait briefly instead of creating a duplicate.
                // After the wait, create; a later setup run adopts
                // by name+ids and merges instead of duplicating
                // groups.
                if (waitsLeft > 0) {
                    mainHandler.postDelayed(
                        { adoptOrCreate(waitsLeft - 1) }, 500L
                    )
                    return
                }
                createTab()
                return
            }
            val candidateIds = (
                listOf(layout.chatFolderId) +
                    folders.orEmpty()
                        .filter {
                            it.name?.text?.text == CHAT_FOLDER_NAME
                        }
                        .map { it.id }
                ).filter { it != 0 }.distinct()
            if (candidateIds.isEmpty()) {
                createTab()
                return
            }
            val candidates = mutableListOf<TeleCloudAdoption.TabCandidate>()
            var index = 0
            lateinit var nextCandidate: () -> Unit
            nextCandidate = {
                if (index >= candidateIds.size) {
                    val chosen = TeleCloudAdoption.chooseTab(
                        candidates, roomIds.toSet(), staleIds
                    )
                    if (chosen != null) editTab(chosen.folderId)
                    else createTab()
                } else {
                    val folderId = candidateIds[index++]
                    val get = TdApi.GetChatFolder().apply {
                        chatFolderId = folderId
                    }
                    send(get) { result, _ ->
                        val folder = result as? TdApi.ChatFolder
                        if (folder != null) {
                            candidates.add(
                                TeleCloudAdoption.TabCandidate(
                                    folderId = folderId,
                                    name = folder.name?.text?.text
                                        ?: folders.orEmpty()
                                            .firstOrNull { it.id == folderId }
                                            ?.name?.text?.text ?: "",
                                    includedChatIds = (
                                        folder.includedChatIds.toList() +
                                            folder.pinnedChatIds.toList()
                                        ).toSet(),
                                    isPersisted =
                                        folderId == layout.chatFolderId
                                )
                            )
                        }
                        nextCandidate()
                    }
                }
            }
            nextCandidate()
        }
        adoptOrCreate(waitsLeft = 10)
    }



    // ---------- folder topics ----------

    /** Stored creation context of a folder, if the folder record exists. */
    private fun storedFolder(folderKey: String): TeleCloudFolder? = try {
        CloudFolderStore(appContext).load().firstOrNull { it.id == folderKey }
    } catch (_: Exception) { null }

    /**
     * Ensures [folderKey] has its own topic in its matching group.
     * There is no folder type picker: [category] is the inferred group,
     * from the category screen the folder was created on, or from the
     * first file uploaded/copied into a generic folder. When [category]
     * is null the stored creation context is used; a generic folder
     * with neither gets a Failure explaining its topic is created on
     * first upload, and no topic is created in a guessed group.
     * An existing mapping is fixed: its group never changes, whatever
     * category is passed later. A deleted topic is recreated in the
     * same group.
     */
    // One in-flight topic creation per folder: creating a folder and
    // immediately opening it (or setup backfilling while the user
    // uploads) must join the same run, never race to create two
    // topics with the same name.
    private val folderTopicLock = Any()
    private val folderTopicWaiters =
        mutableMapOf<String, MutableList<(StorageResult<FolderTopicMapping>) -> Unit>>()

    fun ensureFolderTopic(
        folderKey: String,
        folderName: String,
        category: StorageCategory? = null,
        callback: (StorageResult<FolderTopicMapping>) -> Unit
    ) {
        synchronized(folderTopicLock) {
            val waiters = folderTopicWaiters[folderKey]
            if (waiters != null) {
                waiters.add(callback)
                return
            }
            folderTopicWaiters[folderKey] = mutableListOf()
        }
        ensureFolderTopicInternal(folderKey, folderName, category) { result ->
            val waiters = synchronized(folderTopicLock) {
                folderTopicWaiters.remove(folderKey).orEmpty()
            }
            callback(result)
            waiters.forEach { it(result) }
        }
    }

    private fun ensureFolderTopicInternal(
        folderKey: String,
        folderName: String,
        category: StorageCategory? = null,
        callback: (StorageResult<FolderTopicMapping>) -> Unit
    ) {
        val name = folderName.trim().take(128)
        if (folderKey.isBlank() || name.isBlank()) {
            post(callback, StorageResult.Failure("Folder needs a name first."))
            return
        }
        val existing = folderMapping(folderKey)
        val resolved = existing?.category ?: category
            ?: storedFolder(folderKey)?.let {
                StorageRouting.categoryForFolderContext(it.category)
            }
        if (resolved == null) {
            post(
                callback,
                StorageResult.Failure(
                    "Folder \"$name\" has no topic yet. Its topic will be " +
                        "created in the group matching the first file " +
                        "uploaded into it."
                )
            )
            return
        }
        val roomChatId = layout().roomChatIds[resolved] ?: 0L
        if (isFloodPaused() && folderMapping(folderKey) == null) {
            scheduleSetupRetry(
                setupNextRetryAtMs() + TelegramFloodWait.BUFFER_MS
            )
            post(
                callback,
                StorageResult.Failure(floodCalmMessage(layout()))
            )
            return
        }
        if (roomChatId == 0L) {
            // Self-heal: creating a folder topic first creates the groups.
            ensureStorage { ensured ->
                val readyRoom = (when (ensured) {
                    is StorageResult.Success -> ensured.value
                    is StorageResult.Failure -> ensured.partial
                })?.roomChatIds?.get(resolved) ?: 0L
                if (readyRoom != 0L) {
                    ensureFolderTopicInternal(folderKey, folderName, resolved, callback)
                } else {
                    val reason = (ensured as? StorageResult.Failure)?.message
                        ?: "TeleCloud storage could not be set up automatically."
                    post(callback, StorageResult.Failure(reason))
                }
            }
            return
        }
        if (existing != null && existing.roomChatId == roomChatId) {
            verifyTopic(existing) { stillThere ->
                if (stillThere) {
                    val renamed = existing.copy(
                        folderName = name,
                        accountId = manager.currentUserIdOrZero
                            .takeIf { it != 0L } ?: existing.accountId
                    )
                    persistFolderMapping(renamed)
                    post(callback, StorageResult.Success(renamed))
                } else {
                    createTopic(folderKey, name, resolved, roomChatId, callback)
                }
            }
        } else {
            createTopic(folderKey, name, resolved, roomChatId, callback)
        }
    }

    private fun verifyTopic(mapping: FolderTopicMapping, callback: (Boolean) -> Unit) {
        // List by id, not by name: a topic renamed in Telegram must
        // still verify, or setup would create a duplicate topic and
        // the folder would open on the new empty one. The topic
        // list is fully paged now, so absence is proof it is gone;
        // a listing failure still assumes it exists (no blind
        // duplicate creation).
        listTopics(mapping.roomChatId, "") { listed ->
            when (listed) {
                is StorageResult.Failure -> callback(true)
                is StorageResult.Success -> callback(
                    listed.value.any { it.forumTopicId == mapping.topicId }
                )
            }
        }
    }

    /**
     * Syncs a folder rename to its Telegram topic. Colour note:
     * TDLib EditForumTopic can change a topic name and its custom
     * emoji icon, but it has no colour field, and CreateForumTopic
     * is the only place an icon colour can be set. So a folder
     * colour change is stored on the folder and shown on every
     * TeleCloud screen immediately, while the Telegram topic keeps
     * the nearest allowed colour it was created with. That limit is
     * reported in the success message instead of being faked.
     */
    fun updateFolderTopicAppearance(
        folderKey: String,
        folderName: String,
        callback: (StorageResult<String>) -> Unit
    ) {
        val mapping = folderMapping(folderKey)
        if (mapping == null) {
            post(
                callback,
                StorageResult.Success(
                    "Colour saved. The topic will be created with this " +
                        "colour when the folder gets its Telegram topic."
                )
            )
            return
        }
        val name = folderName.trim().take(128)
        if (name.isNotBlank() && name != mapping.folderName) {
            persistFolderMapping(mapping.copy(folderName = name))
        }
        val edit = TdApi.EditForumTopic().apply {
            chatId = mapping.roomChatId
            forumTopicId = mapping.topicId
            this.name = name
            editIconCustomEmoji = false
            iconCustomEmojiId = 0L
        }
        send(edit) { _, error ->
            if (error != null) {
                post(
                    callback,
                    StorageResult.Failure(
                        "Colour saved in TeleCloud, but Telegram did not " +
                            "rename the topic: ${friendlyError(error)}"
                    )
                )
            } else {
                post(
                    callback,
                    StorageResult.Success(
                        "Folder saved. Telegram does not allow changing " +
                            "a topic icon colour after creation, so the " +
                            "topic keeps its creation colour in Telegram " +
                            "and shows the new colour in TeleCloud."
                    )
                )
            }
        }
    }

    private fun createTopic(
        folderKey: String,
        name: String,
        category: StorageCategory,
        roomChatId: Long,
        callback: (StorageResult<FolderTopicMapping>) -> Unit
    ) {
        // Adopt an existing exact-name topic in this group first (mapping
        // lost, or a previous create succeeded before the app died), so a
        // folder never gets duplicate topics on retry. When duplicates
        // already exist, the one holding files is kept and the others
        // are merged into it. Never adopt the group's default topic or
        // a legacy extra topic: a folder named like one of those gets
        // its own separate topic. If the topic list cannot be read,
        // nothing is created blind.
        val currentLayout = layout()
        val reservedIds = mutableSetOf<Int>()
        currentLayout.defaultTopicId(category.name)?.let { reservedIds.add(it) }
        StorageRouting.LEGACY_EXTRA_TOPICS[category.name].orEmpty().forEach { extra ->
            currentLayout.sectorTopicId(category.name, extra)?.let { reservedIds.add(it) }
        }
        val accountId = manager.currentUserIdOrZero
            .takeIf { it != 0L } ?: currentLayout.accountId
        listForumTopics(roomChatId, name) { listed ->
            when (listed) {
                is StorageResult.Failure -> post(
                    callback,
                    StorageResult.Failure(
                        "Could not check existing topics in " +
                            "${category.roomTitle} before creating the " +
                            "\"$name\" topic: ${listed.message}. Nothing " +
                            "was created, so no duplicate topic can appear."
                    )
                )
                is StorageResult.Success -> {
                    val matches = listed.value.filter {
                        !it.info.isGeneral &&
                            it.info.name == name &&
                            it.info.forumTopicId !in reservedIds
                    }
                    val adopted = chooseTopic(matches)
                    if (adopted != null) {
                        val mapping = FolderTopicMapping(
                            folderKey, name, category, roomChatId,
                            adopted.info.forumTopicId, accountId
                        )
                        persistFolderMapping(mapping)
                        val duplicates = matches
                            .filter {
                                it.info.forumTopicId != adopted.info.forumTopicId
                            }
                            .map { it.info }
                        migrateDuplicateTopics(
                            roomChatId, adopted.info.forumTopicId, duplicates
                        ) {
                            post(callback, StorageResult.Success(mapping))
                        }
                    } else {
                        createTopicInRoom(
                            roomChatId, name, category,
                            storedFolder(folderKey)?.colorArgb
                        ) { created ->
                            when (created) {
                                is StorageResult.Success -> {
                                    val mapping = FolderTopicMapping(
                                        folderKey, name, category, roomChatId,
                                        created.value, accountId
                                    )
                                    persistFolderMapping(mapping)
                                    post(callback, StorageResult.Success(mapping))
                                }
                                is StorageResult.Failure -> post(
                                    callback,
                                    StorageResult.Failure(
                                        "Could not create folder topic " +
                                            "\"$name\": ${created.message}"
                                    )
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    // ---------- uploads (always as documents: original quality) ----------

    private fun onFileUpdate(file: TdApi.File) {
        val path = file.local.path
        if (path.isBlank()) return
        activeUploadsByPath[path]?.fileId = file.id
        val completed = file.remote.isUploadingCompleted
        uploadObservers[path]?.let { observer ->
            val percent = when {
                completed -> 100
                file.size > 0L ->
                    (file.remote.uploadedSize.toDouble() / file.size * 100)
                        .toInt().coerceIn(0, 99)
                else -> -1
            }
            observer(percent, completed)
        }
        if (completed) {
            // Background (not waited on) uploads leave the registry
            // here; waited-on uploads are removed by finish().
            if (uploadObservers[path] == null) {
                activeUploadsByPath.remove(path)
            }
            if (pendingSourceDeletes.remove(path)) {
                File(path).delete()
                File(path).parentFile?.delete()
            }
        }
    }

    /**
     * Manual upload with auto-sort: each file goes to the separate group
     * matching its type, into that group's default category topic, for
     * example the "Photos" topic in the Photos group (the
     * General topic only if setup has not created the default topic yet), as
     * a document. Sequential queue with
     * per-file progress. Requires ensureStorage to have succeeded.
     */
    fun uploadAutoSorted(
        items: List<UploadItem>,
        deleteSourcesAfterUpload: Boolean = false,
        waitForUploadComplete: Boolean = true,
        onProgress: (UploadProgress) -> Unit = {},
        onComplete: (uploaded: List<UploadedFile>, failed: List<Pair<String, String>>) -> Unit
    ) {
        val current = layout()
        val rooms = current.roomChatIds
        uploadQueue(
            items = items,
            targetFor = { item ->
                val category = classify(item.fileName, item.mimeType)
                val chatId = rooms[category] ?: 0L
                val topicId = current.sectorTopicId(
                    category.name, StorageRouting.defaultSectorFor(category.name)
                )
                if (chatId == 0L) null else Triple(chatId, topicId, category)
            },
            missingTargetMessage = "TeleCloud storage could not be set up automatically.",
            deleteSourcesAfterUpload = deleteSourcesAfterUpload,
            waitForUploadComplete = waitForUploadComplete,
            onProgress = onProgress,
            onComplete = onComplete
        )
    }

    /**
     * Upload while inside a folder: everything goes to that folder's
     * own topic, whatever the file types. If the folder has no topic
     * yet, its group is inferred, never picked: the category screen it
     * was created on wins, otherwise the first uploaded file's type
     * decides, and the group is then fixed. An Others [category] hint
     * for a generic folder is ignored, because older callers mapped
     * "mixed" to Others; the first file decides instead.
     */
    fun uploadToFolder(
        folderKey: String,
        folderName: String,
        category: StorageCategory? = null,
        items: List<UploadItem>,
        deleteSourcesAfterUpload: Boolean = false,
        waitForUploadComplete: Boolean = true,
        onProgress: (UploadProgress) -> Unit = {},
        onComplete: (uploaded: List<UploadedFile>, failed: List<Pair<String, String>>) -> Unit
    ) {
        val stored = storedFolder(folderKey)
        val contextCategory = stored?.let {
            StorageRouting.categoryForFolderContext(it.category)
        }
        val resolved = folderMapping(folderKey)?.category ?: contextCategory
            ?: if (stored != null) {
                // Generic folder: first upload file type decides.
                items.firstOrNull()?.let { classify(it.fileName, it.mimeType) }
            } else {
                category ?: items.firstOrNull()?.let { classify(it.fileName, it.mimeType) }
            }
        ensureFolderTopic(folderKey, folderName, resolved) { result ->
            when (result) {
                is StorageResult.Success -> {
                    val mapping = result.value
                    uploadQueue(
                        items = items,
                        targetFor = {
                            Triple(mapping.roomChatId, mapping.topicId, mapping.category)
                        },
                        missingTargetMessage = "Folder topic is unavailable.",
                        deleteSourcesAfterUpload = deleteSourcesAfterUpload,
                        waitForUploadComplete = waitForUploadComplete,
                        onProgress = onProgress,
                        onComplete = onComplete
                    )
                }
                is StorageResult.Failure ->
                    mainHandler.post {
                        onComplete(emptyList(), items.map { it.fileName to result.message })
                    }
            }
        }
    }

    /**
     * What is already in the backup cloud, read from the real group
     * histories (All Backup + category rooms): caption content
     * hashes, plus legacy name+size for uploads made before hash
     * captions. This is what stops a reinstall/login (local dedupe
     * sets wiped) or a timed-out upload from backing the same file
     * up again. Incomplete history still returns what was read.
     */
    fun backupCloudIndex(
        callback: (hashes: Set<String>, legacyNameSizes: Set<String>) -> Unit
    ) {
        val current = layout()
        val chatIds = (listOf(current.allBackupChatId) +
            current.roomChatIds.values).filter { it != 0L }.distinct()
        if (chatIds.isEmpty()) { callback(emptySet(), emptySet()); return }
        val hashes = mutableSetOf<String>()
        val legacy = mutableSetOf<String>()
        var index = 0
        lateinit var next: () -> Unit
        next = {
            if (index >= chatIds.size) {
                callback(hashes.toSet(), legacy.toSet())
            } else {
                val chatId = chatIds[index++]
                collectChatHistory(chatId) { collected ->
                    collected.messages.forEach { message ->
                        val doc = message.content as? TdApi.MessageDocument
                            ?: return@forEach
                        val hash = BackupDedupe.parseCaptionHash(
                            doc.caption?.text
                        )
                        if (hash != null) hashes.add(hash) else {
                            val name = doc.document.fileName.orEmpty()
                            val size = doc.document.document?.size ?: 0L
                            if (name.isNotBlank() && size > 0) {
                                legacy.add(
                                    BackupDedupe.nameSizeKey(name, size)
                                )
                            }
                        }
                    }
                    next()
                }
            }
        }
        next()
    }

    /**
     * Auto-backup upload into the All Backup group, into its
     * "All Backup" topic (General only if topics are not created yet).
     */
    fun uploadToAllBackup(
        items: List<UploadItem>,
        deleteSourcesAfterUpload: Boolean = false,
        waitForUploadComplete: Boolean = false,
        onProgress: (UploadProgress) -> Unit = {},
        onComplete: (uploaded: List<UploadedFile>, failed: List<Pair<String, String>>) -> Unit
    ) {
        val current = layout()
        val chatId = current.allBackupChatId
        val topicId = current.sectorTopicId(
            StorageRouting.ALL_BACKUP_KEY, StorageRouting.defaultSectorFor(StorageRouting.ALL_BACKUP_KEY)
        )
        uploadQueue(
            items = items,
            targetFor = { if (chatId == 0L) null else Triple(chatId, topicId, null) },
            missingTargetMessage = "All Backup could not be set up automatically.",
            deleteSourcesAfterUpload = deleteSourcesAfterUpload,
            waitForUploadComplete = waitForUploadComplete,
            onProgress = onProgress,
            onComplete = onComplete
        )
    }

    /**
     * Auto-backup: selected media goes to its own room first
     * (Photos/Videos/Audio/Documents/Others), then a copy to
     * All Backup. Documents/other files are manual-only in the
     * worker, but routing here is category-correct for any item.
     */
    fun uploadAutoBackup(
        items: List<UploadItem>,
        deleteSourcesAfterUpload: Boolean = false,
        waitForUploadComplete: Boolean = false,
        onProgress: (UploadProgress) -> Unit = {},
        onComplete: (uploaded: List<UploadedFile>, failed: List<Pair<String, String>>) -> Unit
    ) {
        val current = layout()
        uploadQueue(
            items = items,
            targetFor = { item ->
                val category = classify(item.fileName, item.mimeType)
                val chatId = current.roomChatIds[category] ?: 0L
                if (chatId == 0L) null else Triple(
                    chatId,
                    current.sectorTopicId(category.name, StorageRouting.defaultSectorFor(category.name)),
                    category
                )
            },
            missingTargetMessage = "Category room could not be set up automatically.",
            deleteSourcesAfterUpload = false,
            waitForUploadComplete = waitForUploadComplete,
            onProgress = onProgress,
            onComplete = { uploaded, failed ->
                if (failed.isNotEmpty() || uploaded.isEmpty()) {
                    if (deleteSourcesAfterUpload) items.forEach {
                        java.io.File(it.localPath).delete()
                    }
                    onComplete(uploaded, failed)
                } else {
                    // Sector topic inside All Backup, then the
                    // All Backup copy in its default topic.
                    val sectorFor = { item: UploadItem ->
                        when (classify(item.fileName, item.mimeType)) {
                            StorageCategory.PHOTOS -> "Image"
                            StorageCategory.VIDEOS -> "Video"
                            StorageCategory.AUDIO -> "Audio"
                            StorageCategory.DOCUMENTS -> "Document"
                            StorageCategory.OTHERS -> "Others"
                        }
                    }
                    uploadQueue(
                        items = items,
                        targetFor = { item ->
                            val chatId = current.allBackupChatId
                            if (chatId == 0L) null else Triple(
                                chatId,
                                current.sectorTopicId(
                                    StorageRouting.ALL_BACKUP_KEY, sectorFor(item)
                                ),
                                classify(item.fileName, item.mimeType)
                            )
                        },
                        missingTargetMessage = "All Backup could not be set up automatically.",
                        deleteSourcesAfterUpload = false,
                        waitForUploadComplete = waitForUploadComplete,
                        onProgress = onProgress,
                        onComplete = { sectorUploaded, sectorFailed ->
                            if (sectorFailed.isNotEmpty() || sectorUploaded.isEmpty()) {
                                if (deleteSourcesAfterUpload) items.forEach {
                                    java.io.File(it.localPath).delete()
                                }
                                onComplete(sectorUploaded, sectorFailed)
                            } else {
                                uploadToAllBackup(
                                    items, deleteSourcesAfterUpload,
                                    waitForUploadComplete, onProgress, onComplete
                                )
                            }
                        }
                    )
                }
            }
        )
    }

    /** User-created folder as a real group (forum) or channel. */
    fun createUserGroupOrChannel(
        name: String, channel: Boolean, category: StorageCategory?,
        callback: (StorageResult<Long>) -> Unit
    ) {
        val title = name.trim().take(128)
        if (title.isBlank()) {
            post(callback, StorageResult.Failure("Folder needs a name first.")); return
        }
        val description = "TeleCloud folder" +
            (category?.let { " · ${it.roomTitle}" } ?: "")
        fun finish(chatId: Long) {
            ensureGroupLogo(chatId, title) {
                addChatToTeleCloudTab(chatId) { tabResult ->
                    when (tabResult) {
                        is StorageResult.Success ->
                            post(callback, StorageResult.Success(chatId))
                        is StorageResult.Failure ->
                            post(callback, StorageResult.Failure(tabResult.message, chatId))
                    }
                }
            }
        }
        if (channel) {
            // Explicit user choice only; core TeleCloud rooms never
            // use this path and remain forum groups.
            val create = TdApi.CreateNewSupergroupChat().apply {
                this.title = title
                isForum = false
                isChannel = true
                this.description = description
                location = null
                messageAutoDeleteTime = 0
                forImport = false
            }
            send(create) { result, error ->
                val chat = result as? TdApi.Chat
                val type = chat?.type as? TdApi.ChatTypeSupergroup
                if (chat == null || type?.isChannel != true) {
                    post(callback, StorageResult.Failure(
                        error ?: "Telegram did not create the channel."))
                } else finish(chat.id)
            }
        } else {
            ForumGroupCreator { function, handler ->
                send(function) { result, error -> handler(result, error) }
            }.create(title, description) { outcome ->
                val chat = outcome.chat
                if (chat == null || !outcome.verifiedForumGroup) {
                    post(callback, StorageResult.Failure(
                        outcome.error ?: "Telegram did not create the group."))
                } else finish(chat.id)
            }
        }
    }

    private fun addChatToTeleCloudTab(
        chatId: Long, callback: (StorageResult<Unit>) -> Unit
    ) {
        val folderId = layout().chatFolderId
        if (folderId == 0) {
            ensureStorage { result ->
                if (layout().chatFolderId == 0) {
                    post(callback, StorageResult.Failure(
                        "Created, but TeleCloud tab is not ready yet."))
                } else addChatToTeleCloudTab(chatId, callback)
            }
            return
        }
        send(TdApi.GetChatFolder().apply { chatFolderId = folderId }) { result, error ->
            val existing = result as? TdApi.ChatFolder
            if (existing == null) {
                post(callback, StorageResult.Failure(error ?: "TeleCloud tab not found."))
                return@send
            }
            val included = (existing.includedChatIds.toList() + chatId)
                .distinct().toLongArray()
            val edit = TdApi.EditChatFolder().apply {
                chatFolderId = folderId
                folder = chatFolderObject(existing, included, existing.pinnedChatIds)
            }
            send(edit) { editResult, editError ->
                if (editResult is TdApi.ChatFolderInfo) {
                    post(callback, StorageResult.Success(Unit))
                } else {
                    post(callback, StorageResult.Failure(
                        editError ?: "Could not add to TeleCloud tab."))
                }
            }
        }
    }

    private fun uploadQueue(
        items: List<UploadItem>,
        targetFor: (UploadItem) -> Triple<Long, Int?, StorageCategory?>?,
        missingTargetMessage: String,
        deleteSourcesAfterUpload: Boolean,
        waitForUploadComplete: Boolean,
        onProgress: (UploadProgress) -> Unit,
        onComplete: (uploaded: List<UploadedFile>, failed: List<Pair<String, String>>) -> Unit
    ) {
        if (items.isEmpty()) {
            mainHandler.post { onComplete(emptyList(), emptyList()) }
            return
        }
        val uploaded = mutableListOf<UploadedFile>()
        val failed = mutableListOf<Pair<String, String>>()
        var index = 0

        fun progress(item: UploadItem, percent: Int, phase: UploadPhase, message: String = "") {
            val capturedIndex = index
            mainHandler.post {
                onProgress(
                    UploadProgress(
                        capturedIndex, items.size, item.fileName, percent, phase, message
                    )
                )
            }
        }

        lateinit var next: () -> Unit
        next = {
            if (index >= items.size) {
                mainHandler.post { onComplete(uploaded.toList(), failed.toList()) }
            } else {
                val item = items[index]
                val source = File(item.localPath)
                val target = targetFor(item)
                when {
                    target == null -> {
                        failed.add(item.fileName to missingTargetMessage)
                        progress(item, 0, UploadPhase.FAILED, missingTargetMessage)
                        index++; next()
                    }
                    !source.isFile || source.length() <= 0L -> {
                        failed.add(item.fileName to "File could not be read on this device.")
                        progress(item, 0, UploadPhase.FAILED, "File could not be read.")
                        if (deleteSourcesAfterUpload) {
                            source.delete(); source.parentFile?.delete()
                        }
                        index++; next()
                    }
                    else -> {
                        val (chatId, topicId, category) = target
                        uploadOne(
                            item, chatId, topicId,
                            deleteSourceAfterUpload = deleteSourcesAfterUpload,
                            waitForUploadComplete = waitForUploadComplete,
                            onPercent = { percent ->
                                progress(item, percent, UploadPhase.UPLOADING)
                            }
                        ) { result ->
                            when (result) {
                                is StorageResult.Success -> {
                                    uploaded.add(
                                        UploadedFile(
                                            item.fileName, chatId, topicId,
                                            result.value, category
                                        )
                                    )
                                    progress(item, 100, UploadPhase.DONE)
                                }
                                is StorageResult.Failure -> {
                                    failed.add(item.fileName to result.message)
                                    progress(item, 0, UploadPhase.FAILED, result.message)
                                }
                            }
                            index++; next()
                        }
                    }
                }
            }
        }
        next()
    }

    /**
     * Sends one file as a document (InputMessageDocument - Telegram does
     * not transcode documents, so photos/videos keep original quality).
     * Success means: with [waitForUploadComplete], TDLib reported the
     * upload finished; without it, Telegram accepted the message and
     * TDLib keeps uploading in the background (same contract the old
     * Saved Messages auto-sync used). Progress comes from UpdateFile.
     */
    private fun uploadOne(
        item: UploadItem,
        chatId: Long,
        topicId: Int?,
        deleteSourceAfterUpload: Boolean,
        waitForUploadComplete: Boolean,
        onPercent: (Int) -> Unit,
        callback: (StorageResult<Long>) -> Unit
    ) {
        val source = File(item.localPath)
        val path = source.absolutePath
        if (deleteSourceAfterUpload) pendingSourceDeletes.add(path)

        var finished = false
        fun finish(result: StorageResult<Long>) {
            if (finished) return
            finished = true
            uploadObservers.remove(path)
            activeUploadsByPath.remove(path)
            if (result is StorageResult.Failure && deleteSourceAfterUpload &&
                pendingSourceDeletes.remove(path)
            ) {
                // Upload failed: the temp copy is no longer needed.
                source.delete(); source.parentFile?.delete()
            }
            callback(result)
        }

        var messageId = 0L
        var completedBeforeAck = false
        val activeUpload = ActiveUpload(path, chatId) {
            finish(StorageResult.Failure("Upload cancelled."))
        }
        activeUploadsByPath[path] = activeUpload
        uploadObservers[path] = { percent, completed ->
            onPercent(percent)
            if (completed && waitForUploadComplete) {
                // A tiny file can finish before SendMessage returns its id.
                if (messageId != 0L) finish(StorageResult.Success(messageId))
                else completedBeforeAck = true
            }
        }

        // Document content, caption = file name (+ content hash for
        // auto-backup dedupe; matches existing uploads otherwise).
        val document = TdApi.InputDocument(TdApi.InputFileLocal(path), null, false)
        val content = TdApi.InputMessageDocument(
            document,
            TdApi.FormattedText(
                BackupDedupe.caption(item.fileName, item.contentHash),
                emptyArray()
            )
        )
        val topic = topicId?.let {
            TdApi.MessageTopicForum().apply { forumTopicId = it }
        }
        send(TdApi.SendMessage(chatId, topic, null, null, null, content)) { result, error ->
            val message = result as? TdApi.Message
            when {
                message == null -> finish(
                    StorageResult.Failure(error ?: "Telegram rejected the upload.")
                )
                !waitForUploadComplete -> {
                    // TDLib keeps uploading in the background; keep the
                    // registry entry so cancel-by-file-id still works,
                    // but this queue item is done.
                    activeUpload.messageId = message.id
                    (message.content as? TdApi.MessageDocument)
                        ?.document?.document?.let { activeUpload.fileId = it.id }
                    finish(StorageResult.Success(message.id))
                    // finish() unregisters; re-register for background
                    // cancel until UpdateFile reports completion.
                    activeUploadsByPath[path] = activeUpload
                }
                else -> {
                    messageId = message.id
                    activeUpload.messageId = message.id
                    (message.content as? TdApi.MessageDocument)
                        ?.document?.document?.let { activeUpload.fileId = it.id }
                    // Small files can finish before SendMessage returns;
                    // check the returned file state before waiting.
                    val file = (message.content as? TdApi.MessageDocument)
                        ?.document?.document
                    if (completedBeforeAck ||
                        (file != null && file.remote.isUploadingCompleted)
                    ) {
                        finish(StorageResult.Success(message.id))
                    }
                    // Otherwise UpdateFile completion finishes it. If the
                    // send later fails, TDLib reports it via
                    // UpdateMessageSendFailed - handled below.
                    watchSendFailure(message.id) { reason ->
                        finish(StorageResult.Failure(reason))
                    }
                }
            }
        }
    }

    private val sendFailureWatchers =
        ConcurrentHashMap<Long, (String) -> Unit>()

    private fun watchSendFailure(messageId: Long, onFailed: (String) -> Unit) {
        sendFailureWatchers[messageId] = onFailed
        // One shared listener, registered lazily once.
        if (sendFailureListenerRegistered.compareAndSet(false, true)) {
            manager.addUpdateListener { update ->
                if (update is TdApi.UpdateMessageSendFailed) {
                    sendFailureWatchers.remove(update.oldMessageId)
                        ?.invoke("Upload failed: ${update.error.message}")
                } else if (update is TdApi.UpdateMessageSendSucceeded) {
                    sendFailureWatchers.remove(update.oldMessageId)
                }
            }
        }
    }

    private val sendFailureListenerRegistered =
        java.util.concurrent.atomic.AtomicBoolean(false)


    // ---------- cancel, totals and row data (Nabhan support APIs) ----------

    /**
     * Cancels one in-flight storage upload by its TDLib file id:
     * CancelPreliminaryUploadFile plus pending-message deletion stops the transfer, the pending message is
     * deleted from its chat so no half file stays behind, and the
     * upload queue item finishes as a failure ("Upload cancelled.")
     * so progress UI stops honestly. Failure means Telegram refused
     * or no live upload has that file id; nothing is claimed stopped.
     */
    fun cancelUpload(fileId: Int, callback: (StorageResult<Unit>) -> Unit) {
        val active = activeUploadsByPath.values.firstOrNull { it.fileId == fileId }
        if (active == null || fileId == 0) {
            post(
                callback,
                StorageResult.Failure(
                    "No upload with that file is running, so there was nothing to cancel."
                )
            )
            return
        }
        cancelActiveUpload(active, callback)
    }

    /** Cancels one in-flight storage upload by its message id. */
    fun cancelUploadByMessageId(
        messageId: Long,
        callback: (StorageResult<Unit>) -> Unit
    ) {
        val active = activeUploadsByPath.values
            .firstOrNull { it.messageId == messageId }
        if (active == null || messageId == 0L) {
            post(
                callback,
                StorageResult.Failure(
                    "No upload with that message is running, so there was nothing to cancel."
                )
            )
            return
        }
        cancelActiveUpload(active, callback)
    }

    /** File ids of uploads currently in flight, for cancel buttons. */
    fun activeUploadFileIds(): List<Int> =
        activeUploadsByPath.values.map { it.fileId }.filter { it != 0 }

    private fun cancelActiveUpload(
        active: ActiveUpload,
        callback: (StorageResult<Unit>) -> Unit
    ) {
        fun removePendingMessage() {
            val messageId = active.messageId
            if (messageId == 0L) {
                active.onCancelled()
                post(callback, StorageResult.Success(Unit))
                return
            }
            send(
                TdApi.DeleteMessages(active.chatId, longArrayOf(messageId), true)
            ) { _, _ ->
                // The transfer is stopped either way; a failed delete
                // only leaves the pending message for Telegram to drop.
                activeUploadsByPath.remove(active.path)
                active.onCancelled()
                post(callback, StorageResult.Success(Unit))
            }
        }
        if (active.fileId == 0) {
            // SendMessage has not reported a file yet: deleting the
            // pending message is the only honest stop available.
            removePendingMessage()
            return
        }
        val request = TdApi.CancelPreliminaryUploadFile().apply { this.fileId = active.fileId }
        send(request) { _, error ->
            if (error != null) {
                post(
                    callback,
                    StorageResult.Failure("Could not cancel the upload: $error")
                )
            } else {
                removePendingMessage()
            }
        }
    }

    /**
     * Total Saved Messages file count from Telegram, not from the
     * loaded page. Null in the callback means Telegram could not
     * answer yet; callers must show a loading or loaded-only count.
     */
    fun savedMessagesFileCount(callback: (Int?) -> Unit) =
        manager.savedMessagesFileCount(callback)

    /** Total Saved Messages messages of every kind, or null. */
    fun savedMessagesMessageCount(callback: (Int?) -> Unit) =
        manager.savedMessagesMessageCount(callback)

    /**
     * Photo auto-sync row data from the real auto-sync store. The
     * pending scan reads MediaStore, so this runs off the main thread
     * and calls back on it.
     */
    fun photoAutoSyncRowData(callback: (PhotoAutoSyncRowData) -> Unit) {
        Thread {
            val data = try {
                val store = AutoSyncStore(appContext)
                val counts = autoSyncCounts(appContext)
                PhotoAutoSyncRowData(
                    enabled = store.enabled && !store.paused,
                    photosBackedUp = counts.photoBackedUp,
                    pendingPhotos = counts.photoPending,
                    upToDate = counts.photoPending?.let { it == 0 },
                    videosBackedUp = counts.videoBackedUp,
                    pendingVideos = counts.videoPending,
                    waitingReason = autoSyncWaitingReason(
                        appContext, manager.isAuthorized
                    )
                )
            } catch (_: Exception) {
                PhotoAutoSyncRowData(
                    enabled = false, photosBackedUp = 0,
                    pendingPhotos = null, upToDate = null
                )
            }
            mainHandler.post { callback(data) }
        }.start()
    }

    /**
     * Real file count and total size inside one folder topic, paging
     * Telegram history (100 files a page, safety cap 20 pages). Uses
     * [listFolderFiles], so a missing topic is adopted or created the
     * same way opening the folder does. [FolderFileStats.complete]
     * false means the cap stopped the count: show it as a minimum.
     */
    fun folderFileStats(
        folderKey: String,
        callback: (StorageResult<FolderFileStats>) -> Unit
    ) {
        var count = 0
        var bytes = 0L
        var pages = 0
        lateinit var nextPage: (Long) -> Unit
        nextPage = { fromMessageId ->
            listFolderFiles(folderKey, fromMessageId, 100) { result ->
                when (result) {
                    is StorageResult.Success -> {
                        pages++
                        count += result.value.files.size
                        bytes += result.value.files
                            .sumOf { it.size.coerceAtLeast(0L) }
                        if (result.value.canLoadMore && pages < 20 &&
                            result.value.nextFromMessageId != 0L &&
                            result.value.nextFromMessageId != fromMessageId
                        ) {
                            nextPage(result.value.nextFromMessageId)
                        } else {
                            post(
                                callback,
                                StorageResult.Success(
                                    FolderFileStats(
                                        count, bytes,
                                        complete = !result.value.canLoadMore
                                    )
                                )
                            )
                        }
                    }
                    is StorageResult.Failure ->
                        if (pages == 0) post(callback, StorageResult.Failure(result.message))
                        else post(
                            callback,
                            StorageResult.Success(
                                FolderFileStats(count, bytes, complete = false)
                            )
                        )
                }
            }
        }
        nextPage(0L)
    }

    /**
     * Every Saved Messages file Telegram history returns, paging
     * 100 at a time up to a 50 page safety cap. Overview counts come
     * from this, never from sample numbers; [CloudFileCollection
     * .complete] false means older files exist past the cap and the
     * counts are loaded-only.
     */
    fun listSavedMessagesFiles(
        callback: (StorageResult<CloudFileCollection>) -> Unit
    ) {
        val chatId = manager.savedMessagesChatIdOrZero
        if (chatId == 0L) {
            post(
                callback,
                StorageResult.Failure("Saved Messages is not open yet.")
            )
            return
        }
        val collected = linkedMapOf<Long, TelegramCloudFile>()
        var pages = 0
        lateinit var nextPage: (Long) -> Unit
        nextPage = { fromMessageId ->
            listChatFiles(chatId, null, fromMessageId, 100) { result ->
                when (result) {
                    is StorageResult.Success -> {
                        pages++
                        result.value.files.forEach {
                            collected[it.messageId] = it
                        }
                        if (result.value.canLoadMore && pages < 50 &&
                            result.value.nextFromMessageId != 0L &&
                            result.value.nextFromMessageId != fromMessageId
                        ) {
                            nextPage(result.value.nextFromMessageId)
                        } else {
                            post(
                                callback,
                                StorageResult.Success(
                                    CloudFileCollection(
                                        collected.values.toList(),
                                        complete = !result.value.canLoadMore
                                    )
                                )
                            )
                        }
                    }
                    is StorageResult.Failure ->
                        if (collected.isEmpty()) {
                            post(callback, StorageResult.Failure(result.message))
                        } else {
                            post(
                                callback,
                                StorageResult.Success(
                                    CloudFileCollection(
                                        collected.values.toList(),
                                        complete = false
                                    )
                                )
                            )
                        }
                }
            }
        }
        nextPage(0L)
    }

    // ---------- copy (All Backup -> folder keeps both copies) ----------

    /**
     * Copies messages from All Backup into a folder topic. Uses
     * forwardMessages with sendCopy = true: a real copy with no
     * "forwarded from" header, and the originals stay in All Backup.
     * Returns the new message ids; ids Telegram refused are reported as
     * a Failure listing how many of how many were copied.
     */
    fun copyFromAllBackupToFolder(
        messageIds: List<Long>,
        folderKey: String,
        folderName: String,
        category: StorageCategory? = null,
        callback: (StorageResult<List<Long>>) -> Unit
    ) {
        val fromChatId = layout().allBackupChatId
        if (fromChatId == 0L) {
            post(callback, StorageResult.Failure("All Backup could not be set up automatically."))
            return
        }
        // Group inference, same rule as uploads: existing topic fixed,
        // then creation-screen context, then the copied file's type as
        // passed by the caller. The original stays in All Backup.
        val resolved = folderMapping(folderKey)?.category
            ?: storedFolder(folderKey)?.let {
                StorageRouting.categoryForFolderContext(it.category)
            }
            ?: category
        ensureFolderTopic(folderKey, folderName, resolved) { result ->
            when (result) {
                is StorageResult.Success -> copyMessages(
                    fromChatId, messageIds,
                    result.value.roomChatId, result.value.topicId, callback
                )
                is StorageResult.Failure -> post(callback, StorageResult.Failure(result.message))
            }
        }
    }

    /** Generic copy between any two storage chats/topics (copy, not move). */
    fun copyMessages(
        fromChatId: Long,
        messageIds: List<Long>,
        toChatId: Long,
        toTopicId: Int? = null,
        callback: (StorageResult<List<Long>>) -> Unit
    ) {
        // TDLib requires strictly increasing ids, at most 100 per call.
        val ids = messageIds.filter { it != 0L }.distinct().sorted()
        if (ids.isEmpty()) {
            post(callback, StorageResult.Failure("Nothing selected to copy."))
            return
        }
        val copied = mutableListOf<Long>()
        var refused = 0
        val chunks = ids.chunked(100)
        var chunkIndex = 0

        lateinit var nextChunk: () -> Unit
        nextChunk = {
            if (chunkIndex >= chunks.size) {
                if (refused == 0) {
                    post(callback, StorageResult.Success(copied.toList()))
                } else {
                    post(
                        callback,
                        StorageResult.Failure(
                            "Copied ${copied.size} of ${ids.size}; Telegram refused " +
                                "$refused (they stay in All Backup).",
                            copied.toList()
                        )
                    )
                }
            } else {
                val chunk = chunks[chunkIndex]
                chunkIndex++
                val forward = TdApi.ForwardMessages().apply {
                    chatId = toChatId
                    topicId = toTopicId?.let {
                        TdApi.MessageTopicForum().apply { forumTopicId = it }
                    }
                    this.fromChatId = fromChatId
                    this.messageIds = chunk.toLongArray()
                    options = null
                    sendCopy = true
                    removeCaption = false
                }
                send(forward) { result, error ->
                    val messages = result as? TdApi.Messages
                    if (messages == null) {
                        post(
                            callback,
                            StorageResult.Failure(
                                "Copy failed: " + (error ?: "unknown Telegram error"),
                                copied.toList()
                            )
                        )
                    } else {
                        // A null entry means that message could not be copied.
                        messages.messages.forEach { message ->
                            if (message == null) refused++ else copied.add(message.id)
                        }
                        if (messages.messages.size < chunk.size) {
                            refused += chunk.size - messages.messages.size
                        }
                        nextChunk()
                    }
                }
            }
        }
        nextChunk()
    }

    // ---------- listing files ----------

    /**
     * Message to cloud file, shared shape with the manager mapper
     * plus the types it misses (video notes and stickers), so a
     * folder holding only those does not open blank.
     */
    internal fun toStorageFile(message: TdApi.Message): TelegramCloudFile? {
        manager.toCloudFile(message)?.let { return it }
        val content = message.content
        val file: TdApi.File
        val name: String
        val mime: String
        var durationSeconds = 0
        var thumbnail: TdApi.File? = null
        when (content) {
            is TdApi.MessageVideoNote -> {
                file = content.videoNote.video
                thumbnail = content.videoNote.thumbnail?.file
                durationSeconds = content.videoNote.duration
                name = "Video note ${message.id}.mp4"
                mime = "video/mp4"
            }
            is TdApi.MessageSticker -> {
                file = content.sticker.sticker
                thumbnail = content.sticker.thumbnail?.file
                name = "Sticker ${message.id}.webp"
                mime = "image/webp"
            }
            else -> return null
        }
        val progress = if (file.local.isDownloadingCompleted) 100 else
            (file.local.downloadedSize.toDouble() /
                file.size.coerceAtLeast(1L) * 100).toInt().coerceIn(0, 99)
        return TelegramCloudFile(
            message.id, file.id, name, mime, file.size, file.local.path,
            progress, message.date, durationSeconds,
            thumbnailFileId = thumbnail?.id ?: 0,
            thumbnailPath = thumbnail?.local?.path ?: ""
        )
    }

    /** Files in a category room (all topics), newest first. */
    fun listRoomFiles(
        category: StorageCategory,
        fromMessageId: Long = 0L,
        limit: Int = 100,
        callback: (StorageResult<StorageFilePage>) -> Unit
    ) {
        val chatId = layout().roomChatIds[category] ?: 0L
        if (chatId == 0L) {
            post(callback, StorageResult.Failure("TeleCloud storage could not be set up automatically."))
            return
        }
        listChatFiles(chatId, null, fromMessageId, limit, callback)
    }

    /** Files in the All Backup room, newest first. */
    fun listAllBackupFiles(
        fromMessageId: Long = 0L,
        limit: Int = 100,
        callback: (StorageResult<StorageFilePage>) -> Unit
    ) {
        val chatId = layout().allBackupChatId
        if (chatId == 0L) {
            // Mapping missing (reinstall/update/relogin): set up and
            // adopt automatically, then load. Never a manual step.
            ensureStorage { ensured ->
                val ready = when (ensured) {
                    is StorageResult.Success -> ensured.value.allBackupChatId
                    is StorageResult.Failure ->
                        ensured.partial?.allBackupChatId ?: 0L
                }
                if (ready != 0L) {
                    listChatFiles(ready, null, 0L, limit, callback)
                } else {
                    post(
                        callback,
                        StorageResult.Failure(
                            (ensured as? StorageResult.Failure)?.message
                                ?: "All Backup could not be set up automatically."
                        )
                    )
                }
            }
            return
        }
        listChatFiles(chatId, null, fromMessageId, limit, callback)
    }

    /**
     * Files inside one folder topic, newest first.
     *
     * Entering a folder must show its real Telegram files, so a
     * missing or stale mapping is repaired before listing instead of
     * reporting an empty folder: with no mapping, the folder topic is
     * adopted or created in its group (and, for a generic folder with
     * no group yet, an existing same-name topic is searched in every
     * TeleCloud group first); with a mapping whose topic no longer
     * exists in that room, the topic is re-adopted by name across the
     * groups and the listing retried once. An empty result therefore
     * means Telegram really has no files there, and any failure
     * carries Telegram's exact error for the Retry button.
     */
    fun listFolderFiles(
        folderKey: String,
        fromMessageId: Long = 0L,
        limit: Int = 100,
        callback: (StorageResult<StorageFilePage>) -> Unit
    ) {
        val directChatId = storedFolder(folderKey)?.telegramChatId
        if (directChatId != null && directChatId != 0L) {
            listChatFiles(directChatId, null, fromMessageId, limit, callback)
            return
        }
        val mapping = folderMapping(folderKey)
        if (mapping == null) {
            if (fromMessageId != 0L) {
                post(
                    callback,
                    StorageResult.Failure("This folder has no Telegram topic yet.")
                )
                return
            }
            val folder = storedFolder(folderKey)
            if (folder == null) {
                post(
                    callback,
                    StorageResult.Failure("This folder has no Telegram topic yet.")
                )
                return
            }
            findFolderTopicAcrossRooms(folder) { found ->
                if (found != null) {
                    listChatFiles(
                        found.roomChatId, found.topicId, 0L, limit, callback
                    )
                } else {
                    ensureFolderTopic(folderKey, folder.name) { ensured ->
                        when (ensured) {
                            is StorageResult.Success -> listChatFiles(
                                ensured.value.roomChatId, ensured.value.topicId,
                                0L, limit, callback
                            )
                            is StorageResult.Failure -> post(
                                callback,
                                StorageResult.Failure(ensured.message)
                            )
                        }
                    }
                }
            }
            return
        }
        listChatFiles(
            mapping.roomChatId, mapping.topicId, fromMessageId, limit
        ) { result ->
            val page = (result as? StorageResult.Success)?.value
            if (fromMessageId != 0L || page == null || page.files.isNotEmpty() ||
                page.canLoadMore
            ) {
                post(callback, result)
                return@listChatFiles
            }
            // Truly empty page: prove the mapped topic still exists
            // before calling the folder empty. A stale mapping (room
            // replaced, topic deleted, duplicate topic kept instead)
            // is repaired and the listing retried once.
            verifyTopic(mapping) { stillThere ->
                if (stillThere) {
                    // The mapped topic exists but is empty. A
                    // duplicate same-name topic may hold the files;
                    // merge duplicates into the one with files and
                    // retry once before calling the folder empty.
                    val folder = storedFolder(folderKey)
                    if (folder == null) {
                        post(callback, result)
                        return@verifyTopic
                    }
                    listForumTopics(mapping.roomChatId, folder.name) { listed ->
                        val matches = (listed as? StorageResult.Success)?.value
                            ?.filter {
                                !it.info.isGeneral &&
                                    it.info.name == folder.name
                            }.orEmpty()
                        val winner = chooseTopic(matches)
                        if (matches.size <= 1 || winner == null) {
                            post(callback, result)
                        } else {
                            val repaired = mapping.copy(
                                topicId = winner.info.forumTopicId
                            )
                            persistFolderMapping(repaired)
                            migrateDuplicateTopics(
                                mapping.roomChatId,
                                winner.info.forumTopicId,
                                matches.filter {
                                    it.info.forumTopicId !=
                                        winner.info.forumTopicId
                                }.map { it.info }
                            ) {
                                listChatFiles(
                                    repaired.roomChatId, repaired.topicId,
                                    0L, limit, callback
                                )
                            }
                        }
                    }
                } else {
                    val folder = storedFolder(folderKey)
                    if (folder == null) {
                        post(callback, result)
                    } else {
                        forgetFolder(folderKey)
                        findFolderTopicAcrossRooms(folder) { found ->
                            if (found != null) {
                                listChatFiles(
                                    found.roomChatId, found.topicId,
                                    0L, limit, callback
                                )
                            } else {
                                ensureFolderTopic(
                                    folderKey, folder.name, mapping.category
                                ) { ensured ->
                                    when (ensured) {
                                        is StorageResult.Success -> listChatFiles(
                                            ensured.value.roomChatId,
                                            ensured.value.topicId,
                                            0L, limit, callback
                                        )
                                        is StorageResult.Failure -> post(
                                            callback,
                                            StorageResult.Failure(ensured.message)
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    /**
     * Searches every TeleCloud group for an existing topic with this
     * folder's exact name (mapping lost, generic folder, or the room
     * was replaced). The topic holding files wins; the found mapping
     * is persisted under this account. Callback null means no group
     * has such a topic, so the caller may create one in the folder's
     * own group. Default topics are never adopted as a folder topic.
     */
    private fun findFolderTopicAcrossRooms(
        folder: TeleCloudFolder,
        callback: (FolderTopicMapping?) -> Unit
    ) {
        val current = layout()
        val rooms = StorageCategory.entries.mapNotNull { category ->
            (current.roomChatIds[category] ?: 0L)
                .takeIf { it != 0L }?.let { category to it }
        }
        if (rooms.isEmpty()) {
            callback(null)
            return
        }
        val found = mutableListOf<Triple<StorageCategory, Long, TdApi.ForumTopic>>()
        var index = 0
        lateinit var nextRoom: () -> Unit
        nextRoom = {
            if (index >= rooms.size) {
                val best = found.maxWithOrNull(
                    compareBy<Triple<StorageCategory, Long, TdApi.ForumTopic>> {
                        val lastMessage = it.third.lastMessage
                        if (lastMessage != null &&
                            toStorageFile(lastMessage) != null
                        ) 1 else 0
                    }.thenBy { it.third.lastMessage?.date ?: 0 }
                )
                if (best == null) {
                    callback(null)
                } else {
                    val mapping = FolderTopicMapping(
                        folder.id, folder.name, best.first, best.second,
                        best.third.info.forumTopicId,
                        manager.currentUserIdOrZero
                            .takeIf { it != 0L } ?: current.accountId
                    )
                    persistFolderMapping(mapping)
                    callback(mapping)
                }
            } else {
                val (category, chatId) = rooms[index++]
                val defaultTopicId = current.defaultTopicId(category.name)
                listForumTopics(chatId, folder.name) { listed ->
                    (listed as? StorageResult.Success)?.value
                        ?.filter {
                            !it.info.isGeneral &&
                                it.info.name == folder.name &&
                                it.info.forumTopicId != defaultTopicId
                        }
                        ?.forEach { found.add(Triple(category, chatId, it)) }
                    nextRoom()
                }
            }
        }
        nextRoom()
    }

    /**
     * One page of files. Whole-room listing uses GetChatHistory (same
     * as Saved Messages listing) with onlyLocal = false, so Telegram
     * fetches real history from the server instead of only what is
     * cached on this device; a single topic uses SearchChatMessages
     * with a MessageTopicForum filter, because GetChatHistory has no
     * topic parameter.
     *
     * Non-file messages (topic created, pinned, text) are skipped by
     * paging further automatically until [limit] files are collected
     * or history really ends, so a folder whose newest page holds no
     * files never opens blank while older files exist. Paging follows
     * SearchChatMessages nextFromMessageId for topics and the oldest
     * message id for whole chats, with duplicates removed.
     * [StorageFilePage.canLoadMore] reflects the raw history honestly.
     */
    fun listChatFiles(
        chatId: Long,
        topicId: Int?,
        fromMessageId: Long = 0L,
        limit: Int = 100,
        callback: (StorageResult<StorageFilePage>) -> Unit
    ) {
        val pageLimit = limit.coerceIn(1, 100)
        val collected = linkedMapOf<Long, TelegramCloudFile>()
        var pagesScanned = 0
        var nextFrom = fromMessageId
        var canLoadMore = false
        var loadError = ""
        // Safety cap per listing call; hitting it reports
        // canLoadMore instead of a false empty list.
        val maxPages = 50

        fun finish() {
            val sorted = collected.values.sortedByDescending { it.messageId }
            val page = sorted.take(pageLimit)
            // Files past the page size stay reachable: the next page
            // starts at the oldest kept file (inclusive in both
            // history APIs, and callers de-duplicate by message id).
            val trimmed = sorted.size > page.size
            post(
                callback,
                StorageResult.Success(
                    StorageFilePage(
                        files = page,
                        nextFromMessageId = when {
                            trimmed -> page.lastOrNull()?.messageId ?: 0L
                            canLoadMore -> nextFrom
                            else -> 0L
                        },
                        canLoadMore = canLoadMore || trimmed,
                        loadError = loadError
                    )
                )
            )
        }

        lateinit var nextPage: () -> Unit
        nextPage = {
            if (topicId == null) {
                send(
                    TdApi.GetChatHistory(chatId, nextFrom, 0, 100, false)
                ) { result, error ->
                    val messages = result as? TdApi.Messages
                    if (messages == null) {
                        // Exact Telegram error, with Retry in the UI.
                        val exact = "Could not load files: " +
                            (error ?: "unknown Telegram error")
                        if (collected.isEmpty()) {
                            post(callback, StorageResult.Failure(exact))
                        } else {
                            loadError = exact
                            canLoadMore = true
                            finish()
                        }
                    } else {
                        val raw = messages.messages.toList()
                        pagesScanned++
                        raw.forEach { message ->
                            toStorageFile(message)?.let {
                                collected[it.messageId] = it
                            }
                        }
                        val oldest = raw.minOfOrNull { it.id } ?: 0L
                        val decision = HistoryPaging.decide(
                            raw.size, oldest, nextFrom
                        )
                        canLoadMore = decision.canLoadMore
                        if (decision.canLoadMore) {
                            nextFrom = decision.nextFromMessageId
                        }
                        if (HistoryPaging.shouldFetchAnotherPage(
                                collected.size, pageLimit,
                                pagesScanned, maxPages, decision
                            )
                        ) {
                            nextPage()
                        } else {
                            finish()
                        }
                    }
                }
            } else {
                val search = TdApi.SearchChatMessages().apply {
                    this.chatId = chatId
                    this.topicId = TdApi.MessageTopicForum().apply {
                        forumTopicId = topicId
                    }
                    query = ""
                    senderId = null
                    this.fromMessageId = nextFrom
                    offset = 0
                    this.limit = 100
                    filter = null
                }
                send(search) { result, error ->
                    val found = result as? TdApi.FoundChatMessages
                    if (found == null) {
                        val exact = "Could not load folder files: " +
                            (error ?: "unknown Telegram error")
                        if (collected.isEmpty()) {
                            post(callback, StorageResult.Failure(exact))
                        } else {
                            loadError = exact
                            canLoadMore = true
                            finish()
                        }
                    } else {
                        val raw = found.messages.toList()
                        pagesScanned++
                        raw.forEach { message ->
                            toStorageFile(message)?.let {
                                collected[it.messageId] = it
                            }
                        }
                        val next = found.nextFromMessageId
                        // nextFromMessageId is TDLib's own paging
                        // cursor; 0 (or no advance) is the end, a
                        // short page is not.
                        val decision = if (next != 0L &&
                            next != nextFrom && raw.isNotEmpty()
                        ) {
                            HistoryPaging.Decision(true, next, false)
                        } else {
                            HistoryPaging.Decision(false, 0L, true)
                        }
                        canLoadMore = decision.canLoadMore
                        if (decision.canLoadMore) nextFrom = next
                        if (HistoryPaging.shouldFetchAnotherPage(
                                collected.size, pageLimit,
                                pagesScanned, maxPages, decision
                            )
                        ) {
                            nextPage()
                        } else {
                            finish()
                        }
                    }
                }
            }
        }
        nextPage()
    }

    /** Uploads into one exact chat/topic (group or linked chat detail). */
    fun uploadToChatTopic(
        chatId: Long,
        topicId: Int?,
        items: List<UploadItem>,
        deleteSourcesAfterUpload: Boolean = false,
        onProgress: (UploadProgress) -> Unit = {},
        onComplete: (uploaded: List<UploadedFile>, failed: List<Pair<String, String>>) -> Unit
    ) {
        uploadQueue(
            items = items,
            targetFor = {
                if (chatId == 0L) null else Triple(chatId, topicId, null)
            },
            missingTargetMessage = "That Telegram chat is not available.",
            deleteSourcesAfterUpload = deleteSourcesAfterUpload,
            waitForUploadComplete = true,
            onProgress = onProgress,
            onComplete = onComplete
        )
    }

    /** Deletes messages from a storage chat (revoke for everyone: own chats). */
    fun deleteMessages(
        chatId: Long,
        messageIds: List<Long>,
        callback: (StorageResult<Unit>) -> Unit
    ) {
        val ids = messageIds.filter { it != 0L }.distinct().toLongArray()
        if (ids.isEmpty()) {
            post(callback, StorageResult.Failure("Nothing selected to delete."))
            return
        }
        send(TdApi.DeleteMessages(chatId, ids, true)) { _, error ->
            if (error == null) post(callback, StorageResult.Success(Unit))
            else post(callback, StorageResult.Failure("Delete failed: $error"))
        }
    }
}
