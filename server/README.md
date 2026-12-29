# TeleCloud bot download backend

Private Telegram files have no public download URL. This small backend
lets the owner's own bot deliver files to anyone holding a TeleCloud
bot link (`https://t.me/<bot>?start=<code>`).

## Setup (owner, one time)
1. Create a bot with @BotFather in Telegram; keep the token private.
2. Find your numeric Telegram user id (for example via @userinfobot).
3. Run anywhere with Python 3 (small VPS or home server):

   ```bash
   BOT_TOKEN=<token> OWNER_ID=<your id> python3 server/telecloud_bot.py
   ```

   Never commit the token. The TeleCloud app never asks for it.
4. In TeleCloud: open a cloud file, Link + QR, enter the bot username,
   tap "Create bot download link", copy/share the link.

## Honest limits
- Anyone with the link can download (no expiry/password, per owner rule);
  codes are 16 unguessable characters.
- Revoke a link by deleting its row from `telecloud_bot.db`, or stop the bot.
- The bot must stay running for links to work.
- Only OWNER_ID can register files; other senders are ignored.
