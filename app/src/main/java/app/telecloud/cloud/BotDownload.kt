package app.telecloud.cloud

import android.content.Context
import org.drinkless.tdlib.TdApi
import java.security.SecureRandom

/**
 * Bot download links (v0.6.0).
 *
 * Private Telegram files have no public download URL, so TeleCloud uses the
 * owner's own Telegram bot as the backend: the app forwards (copies) the file
 * message to the bot, then sends "TCREG <code>". The bot server
 * (server/telecloud_bot.py in the repo) pairs the two, and anyone opening
 * https://t.me/<bot>?start=<code> receives the file from the bot.
 *
 * Honest limits: the owner must create the bot with @BotFather and run the
 * small server with the bot token in an environment variable. The token is
 * never entered in or stored by this app. Anyone with the link can download
 * (owner chose no expiry/password limits); the code is unguessable and the
 * owner can revoke by deleting the mapping on the server.
 */
object BotDownloadLogic {
    private val usernameRegex = Regex("^[A-Za-z][A-Za-z0-9_]{4,31}$")
    private const val CODE_ALPHABET = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789"

    fun cleanUsername(raw: String): String =
        raw.trim().removePrefix("@").removePrefix("https://t.me/").substringBefore('?').substringBefore('/')

    fun isValidBotUsername(raw: String): Boolean {
        val u = cleanUsername(raw)
        return usernameRegex.matches(u) && u.lowercase().endsWith("bot")
    }

    fun newCode(random: SecureRandom = SecureRandom()): String =
        (1..16).map { CODE_ALPHABET[random.nextInt(CODE_ALPHABET.length)] }.joinToString("")

    fun isValidCode(code: String): Boolean =
        code.length == 16 && code.all { it in CODE_ALPHABET }

    fun botLink(username: String, code: String): String =
        "https://t.me/${cleanUsername(username)}?start=$code"

    fun registerCommand(code: String): String = "TCREG $code"
}

object BotDownloadLinks {
    private const val PREFS = "telecloud_bot_download"

    fun savedUsername(context: Context): String =
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .getString("bot_username", "") ?: ""

    fun saveUsername(context: Context, username: String) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
            .putString("bot_username", BotDownloadLogic.cleanUsername(username)).apply()
    }

    /**
     * Forward the file to the owner's bot and register a download code.
     * Callback (link, error) on a TDLib thread; caller posts to main.
     */
    fun createBotLink(
        context: Context, botUsername: String, fromChatId: Long, messageId: Long,
        cb: (String?, String?) -> Unit
    ) {
        if (!BotDownloadLogic.isValidBotUsername(botUsername)) {
            cb(null, "Enter your bot username, for example TeleCloudFilesBot."); return
        }
        if (fromChatId == 0L || messageId == 0L) {
            cb(null, "Open the file from its Telegram folder first."); return
        }
        val username = BotDownloadLogic.cleanUsername(botUsername)
        val hub = TelegramClientHub.get(context)
        val sent = hub.sendRaw(TdApi.SearchPublicChat(username)) { r ->
            val botChat = r as? TdApi.Chat
            if (botChat == null) {
                cb(null, "Bot not found. Check the username and that the bot exists."); return@sendRaw
            }
            val code = BotDownloadLogic.newCode()
            val forward = TdApi.ForwardMessages().apply {
                chatId = botChat.id
                topicId = null
                this.fromChatId = fromChatId
                messageIds = longArrayOf(messageId)
                options = null
                sendCopy = true
                removeCaption = false
            }
            hub.sendRaw(forward) { fr ->
                val messages = (fr as? TdApi.Messages)?.messages
                if (messages.isNullOrEmpty() || messages[0] == null) {
                    cb(null, "Telegram could not forward this file to your bot."); return@sendRaw
                }
                val text = TdApi.InputMessageText(
                    TdApi.FormattedText(BotDownloadLogic.registerCommand(code), emptyArray()),
                    null, false
                )
                hub.sendRaw(TdApi.SendMessage(botChat.id, null, null, null, null, text)) { sr ->
                    if (sr is TdApi.Message) {
                        saveUsername(context, username)
                        cb(BotDownloadLogic.botLink(username, code), null)
                    } else {
                        cb(null, "File reached the bot but the code could not be registered. Try again.")
                    }
                }
            }
        }
        if (!sent) cb(null, "Connect Telegram first.")
    }
}
