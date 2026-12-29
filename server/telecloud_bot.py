#!/usr/bin/env python3
"""TeleCloud bot download backend (v0.6.0).

How it works
------------
1. Owner creates a bot with @BotFather and runs this script anywhere
   (small VPS / home server) with environment variables:
       BOT_TOKEN=<token from BotFather>   (never commit this)
       OWNER_ID=<owner's numeric Telegram user id>
   Only OWNER_ID may register files.
2. In TeleCloud, Link + QR -> Bot download forwards the file to the bot
   and then sends "TCREG <code>". This script pairs the forwarded file
   message with the code (same sender, within 120 seconds).
3. Anyone opening https://t.me/<bot>?start=<code> gets the file copied
   to them by the bot. Anyone with the link can download; codes are
   16 unguessable characters. Revoke by deleting the row from the
   sqlite db (telecloud_bot.db) or stopping the bot.

No third-party packages: Python 3 standard library only.
"""
import json
import os
import re
import sqlite3
import sys
import time
import urllib.request

TOKEN = os.environ.get("BOT_TOKEN", "").strip()
OWNER_ID = int(os.environ.get("OWNER_ID", "0") or "0")
DB_PATH = os.environ.get("TELECLOUD_BOT_DB", "telecloud_bot.db")
CODE_RE = re.compile(r"^TCREG ([A-HJ-NP-Z2-9]{16})$")
START_RE = re.compile(r"^/start ([A-HJ-NP-Z2-9]{16})$")
PAIR_WINDOW_SECONDS = 120

FILE_KEYS = ("document", "photo", "video", "audio", "voice", "animation", "sticker")


def api(method, payload):
    req = urllib.request.Request(
        f"https://api.telegram.org/bot{TOKEN}/{method}",
        data=json.dumps(payload).encode(),
        headers={"Content-Type": "application/json"},
    )
    with urllib.request.urlopen(req, timeout=65) as resp:
        return json.loads(resp.read().decode())


def db():
    conn = sqlite3.connect(DB_PATH)
    conn.execute(
        "CREATE TABLE IF NOT EXISTS links ("
        "code TEXT PRIMARY KEY, chat_id INTEGER, message_id INTEGER, created INTEGER)"
    )
    return conn


def is_file_message(msg):
    return any(k in msg for k in FILE_KEYS)


class Pairing:
    """Pairs an owner file message with the TCREG code that follows it."""

    def __init__(self):
        self.pending = {}  # user_id -> (chat_id, message_id, timestamp)

    def note_file(self, user_id, chat_id, message_id, now=None):
        self.pending[user_id] = (chat_id, message_id, now or time.time())

    def take(self, user_id, now=None):
        item = self.pending.pop(user_id, None)
        if not item:
            return None
        chat_id, message_id, ts = item
        if (now or time.time()) - ts > PAIR_WINDOW_SECONDS:
            return None
        return chat_id, message_id


def handle_message(msg, conn, pairing):
    sender = (msg.get("from") or {}).get("id", 0)
    chat_id = (msg.get("chat") or {}).get("id", 0)
    text = (msg.get("text") or "").strip()

    start = START_RE.match(text)
    if start:
        row = conn.execute(
            "SELECT chat_id, message_id FROM links WHERE code = ?", (start.group(1),)
        ).fetchone()
        if row:
            api("copyMessage", {"chat_id": chat_id, "from_chat_id": row[0], "message_id": row[1]})
        else:
            api("sendMessage", {"chat_id": chat_id, "text": "This TeleCloud link is not available."})
        return

    if sender != OWNER_ID:
        return  # only the owner registers files

    if is_file_message(msg):
        pairing.note_file(sender, chat_id, msg["message_id"])
        return

    reg = CODE_RE.match(text)
    if reg:
        pair = pairing.take(sender)
        if pair:
            conn.execute(
                "INSERT OR REPLACE INTO links VALUES (?, ?, ?, ?)",
                (reg.group(1), pair[0], pair[1], int(time.time())),
            )
            conn.commit()
            api("sendMessage", {"chat_id": chat_id, "text": "TeleCloud download link ready."})
        else:
            api("sendMessage", {"chat_id": chat_id,
                                "text": "No file received before the code. Try again from TeleCloud."})


def main():
    if not TOKEN or not OWNER_ID:
        sys.exit("Set BOT_TOKEN and OWNER_ID environment variables first.")
    conn = db()
    pairing = Pairing()
    offset = 0
    print("TeleCloud bot backend running. Ctrl+C to stop.")
    while True:
        try:
            result = api("getUpdates", {"offset": offset, "timeout": 50})
            for update in result.get("result", []):
                offset = update["update_id"] + 1
                msg = update.get("message")
                if msg:
                    handle_message(msg, conn, pairing)
        except Exception as exc:  # keep the backend alive on transient errors
            print("error:", exc, file=sys.stderr)
            time.sleep(3)


if __name__ == "__main__":
    main()
