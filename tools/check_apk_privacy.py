#!/usr/bin/env python3
"""Check an AoD APK for any trace of notification content access.

    python3 tools/check_apk_privacy.py aod-debug.apk

Reads the string table of every classes*.dex in the APK and fails if it finds
a notification content key or a content-reading API. Because the app is built
with shrinking (see app/proguard-rules.pro), even the unused AndroidX
notification helpers are absent, so a clean APK contains none of these
strings at all - not in our code and not in any library.

One exception (owner's decision, Dec 2026): the class NowPlaying reads the
title of the phone's own song recognition. "android.title" is accepted only
when no other class loads that string.

Network access is accepted in one class only, UpdateNet (updates of the app).

Another one (owner's decision, Dec 2026): the class ChatPhoto takes the
sender's icon out of the messages of a priority chat. "android.messages" is
accepted only when no other class loads that string.

Standard library only; no Android SDK needed.
"""
import re
import struct
import sys
import zipfile

# Keys and APIs that would let code read a title or a message body.
FORBIDDEN = [
    "android.title", "android.text", "android.bigText", "android.subText",
    "android.infoText", "android.summaryText", "android.textLines",
    "android.messages", "android.historicMessages", "android.conversationTitle",
    "android.people", "android.people.list", "android.mediaTitle",
    "android.mediaArtist", "android.mediaAlbum", "android.remoteInput",
    "android.remoteInputs", "android.allowGeneratedReplies",
    "tickerText", "getCharSequence", "getCharSequenceArray",
    "getCharSequenceArrayList", "NotificationCompat", "MessagingStyle",
    "RemoteInput",
]

# The only notification keys the app is allowed to use: metadata, never text.
ALLOWED_KEYS = [
    "android.progress", "android.progressMax",
    "android.mediaSession", "android.template",
]


def dex_strings(data):
    """Yield every string in a dex file's string table."""
    count, offset = struct.unpack_from("<II", data, 0x38)
    for i in range(count):
        pos = struct.unpack_from("<I", data, offset + 4 * i)[0]
        # uleb128 length prefix
        shift = 0
        while True:
            byte = data[pos]
            pos += 1
            if not byte & 0x80:
                break
            shift += 7
        end = data.index(b"\x00", pos)
        yield data[pos:end].decode("utf-8", "replace")


# Bundle.getCharSequence*() is a generic Bundle read. Jetpack Compose and
# AndroidX core call it for accessibility "set text" actions and the IME,
# with their own argument keys -- never on a notification. Only those
# callers are accepted (owner's decision, Dec 2026); a call from anywhere
# else, our own code included, still fails. The notification text keys
# stay forbidden everywhere.
BUNDLE_TEXT_READS = {"getCharSequence", "getCharSequenceArray", "getCharSequenceArrayList"}
ALLOWED_TEXT_READ_CALLERS = (
    "Landroidx/compose/ui/platform/",
    "Landroidx/compose/ui/text/input/",
    "Landroidx/compose/foundation/text/",
    "Landroidx/core/view/accessibility/",
    "Landroidx/core/view/inputmethod/",
)


# The only class that may name the title key and read it.
SONG_CLASS = "Lcom/zoffcc/applications/aod/NowPlaying;"
SONG_KEY = "android.title"

# The only class that may open the messages of a chat, for the sender's icon.
PHOTO_CLASS = "Lcom/zoffcc/applications/aod/ChatPhoto;"
PHOTO_KEY = "android.messages"


# The only class that may open a connection (updates from GitHub).
NET_CLASS = "Lcom/zoffcc/applications/aod/UpdateNet;"


def opens_connection(cls, name):
    """Is this method a way onto the network?"""
    return (
        (cls == "Ljava/net/URL;" and name in ("openConnection", "openStream", "getContent"))
        or cls.startswith((
            "Ljava/net/Socket;", "Ljava/net/ServerSocket;", "Ljava/net/DatagramSocket;",
            "Ljava/net/MulticastSocket;", "Ljava/net/HttpURLConnection;", "Ljava/net/URLConnection;",
            "Ljava/nio/channels/SocketChannel;", "Ljava/nio/channels/DatagramChannel;",
            "Ljavax/net/", "Landroid/net/http/", "Landroid/webkit/WebView;",
            "Landroid/app/DownloadManager", "Landroid/net/LocalSocket;"))
    )


def uleb(data, pos):
    result = shift = 0
    while True:
        b = data[pos]
        pos += 1
        result |= (b & 0x7F) << shift
        if not b & 0x80:
            return result, pos
        shift += 7


# Width in 16-bit code units of every Dalvik opcode (payloads handled apart).
def _widths():
    w = [1] * 256
    for op, n in ((0x02, 2), (0x03, 3), (0x05, 2), (0x06, 3), (0x08, 2), (0x09, 3),
                  (0x13, 2), (0x14, 3), (0x15, 2), (0x16, 2), (0x17, 3), (0x18, 5),
                  (0x19, 2), (0x1a, 2), (0x1b, 3), (0x1c, 2), (0x1f, 2), (0x20, 2),
                  (0x22, 2), (0x23, 2), (0x24, 3), (0x25, 3), (0x26, 3), (0x29, 2),
                  (0x2a, 3), (0x2b, 3), (0x2c, 3), (0xfa, 4), (0xfb, 4), (0xfc, 3),
                  (0xfd, 3), (0xfe, 2), (0xff, 2)):
        w[op] = n
    for lo, hi, n in ((0x2d, 0x3d, 2), (0x44, 0x6d, 2), (0x6e, 0x72, 3), (0x74, 0x78, 3),
                      (0x90, 0xaf, 2), (0xd0, 0xe2, 2)):
        for op in range(lo, hi + 1):
            w[op] = n
    return w


WIDTHS = _widths()


def invoked_methods(data, insns, size):
    """Method indices invoked and string indices loaded by one code item, as
    ("m", i) and ("s", i), decoding instruction by
    instruction. None when the stream cannot be decoded (then the caller is
    treated as reading text: strict)."""
    out = set()
    k = 0
    while k < size:
        unit = struct.unpack_from("<H", data, insns + 2 * k)[0]
        op = unit & 0xFF
        if unit == 0x0100:      # packed-switch payload
            n = struct.unpack_from("<H", data, insns + 2 * k + 2)[0]
            k += n * 2 + 4
            continue
        if unit == 0x0200:      # sparse-switch payload
            n = struct.unpack_from("<H", data, insns + 2 * k + 2)[0]
            k += n * 4 + 2
            continue
        if unit == 0x0300:      # fill-array-data payload
            width = struct.unpack_from("<H", data, insns + 2 * k + 2)[0]
            n = struct.unpack_from("<I", data, insns + 2 * k + 4)[0]
            k += (n * width + 1) // 2 + 4
            continue
        if 0x6E <= op <= 0x72 or 0x74 <= op <= 0x78:
            out.add(("m", struct.unpack_from("<H", data, insns + 2 * k + 2)[0]))
        elif op == 0x1A:        # const-string
            out.add(("s", struct.unpack_from("<H", data, insns + 2 * k + 2)[0]))
        elif op == 0x1B:        # const-string/jumbo
            out.add(("s", struct.unpack_from("<I", data, insns + 2 * k + 2)[0]))
        k += WIDTHS[op]
    return out if k == size else None


def text_read_callers(data):
    """Classes whose code invokes Bundle.getCharSequence*(), and classes whose
    code loads SONG_KEY, classes that use the network, and classes whose code
    loads PHOTO_KEY, as four sets. Every method body
    is decoded instruction by instruction, so only real invoke instructions
    count; a body that cannot be decoded counts as a caller (strict)."""
    strings = list(dex_strings(data))
    n_types, types_off = struct.unpack_from("<II", data, 0x40)
    types = [strings[struct.unpack_from("<I", data, types_off + 4 * i)[0]] for i in range(n_types)]
    n_methods, methods_off = struct.unpack_from("<II", data, 0x58)
    wanted = set()
    net = set()
    keys = {("s", i) for i, s in enumerate(strings) if s == SONG_KEY}
    photo_keys = {("s", i) for i, s in enumerate(strings) if s == PHOTO_KEY}
    for i in range(n_methods):
        cls, _proto, name = struct.unpack_from("<HHI", data, methods_off + 8 * i)
        if types[cls] == "Landroid/os/Bundle;" and strings[name] in BUNDLE_TEXT_READS:
            wanted.add(("m", i))
        if opens_connection(types[cls], strings[name]):
            net.add(("m", i))
    callers = set()
    namers = set()
    connectors = set()
    openers = set()
    if not wanted and not keys and not net and not photo_keys:
        return callers, namers, connectors, openers
    n_classes, classes_off = struct.unpack_from("<II", data, 0x60)
    for c in range(n_classes):
        base = classes_off + 32 * c
        cls_idx = struct.unpack_from("<I", data, base)[0]
        data_off = struct.unpack_from("<I", data, base + 24)[0]
        if not data_off:
            continue
        pos = data_off
        sf, pos = uleb(data, pos)
        inf, pos = uleb(data, pos)
        dm, pos = uleb(data, pos)
        vm, pos = uleb(data, pos)
        for _ in range(sf + inf):
            _, pos = uleb(data, pos)
            _, pos = uleb(data, pos)
        for _ in range(dm + vm):
            _, pos = uleb(data, pos)
            _, pos = uleb(data, pos)
            code_off, pos = uleb(data, pos)
            if not code_off:
                continue
            size = struct.unpack_from("<I", data, code_off + 12)[0]
            called = invoked_methods(data, code_off + 16, size)
            if called is None or called & wanted:
                callers.add(types[cls_idx])
            if called is None or called & keys:
                namers.add(types[cls_idx])
            if called is None or called & net:
                connectors.add(types[cls_idx])
            if called is None or called & photo_keys:
                openers.add(types[cls_idx])
    return callers, namers, connectors, openers


def main(path):
    with zipfile.ZipFile(path) as apk:
        dexes = [n for n in apk.namelist() if re.fullmatch(r"classes\d*\.dex", n)]
        if not dexes:
            print("FAIL: no dex files in " + path)
            return 1
        found = {}
        strings = set()
        callers = set()
        namers = set()
        connectors = set()
        openers = set()
        for name in dexes:
            data = apk.read(name)
            for s in dex_strings(data):
                strings.add(s)
            c, n, w, o = text_read_callers(data)
            openers |= o
            connectors |= w
            callers |= c
            namers |= n
        allowed_callers = sorted(c for c in callers if c.startswith(ALLOWED_TEXT_READ_CALLERS))
        other_callers = sorted(c for c in callers if not c.startswith(ALLOWED_TEXT_READ_CALLERS) and c != SONG_CLASS)
        if connectors - {NET_CLASS}:
            found["network access"] = sorted(connectors - {NET_CLASS})[:10]
        if other_callers:
            found["Bundle text read"] = other_callers[:10]
        for key in FORBIDDEN:
            if key in BUNDLE_TEXT_READS:
                continue
            if key == SONG_KEY and namers == {SONG_CLASS}:
                continue
            if key == PHOTO_KEY and openers == {PHOTO_CLASS}:
                continue
            hits = [s for s in strings if s == key or (key in s and s.startswith("L") and key in s)]
            if hits:
                found[key] = sorted(hits)[:3]

    print("APK: " + path)
    print("dex files: %d, strings: %d" % (len(dexes), len(strings)))
    print("allowed metadata keys present: " + ", ".join(k for k in ALLOWED_KEYS if k in strings))
    if allowed_callers:
        print("Bundle text reads, UI libraries only (accessibility / input): %d classes" % len(allowed_callers))
        for c in allowed_callers:
            print("  " + c)
    if namers == {SONG_CLASS}:
        print("Now Playing song title: read in " + SONG_CLASS + " only")
    if openers == {PHOTO_CLASS}:
        print("Messages of priority chats: opened in " + PHOTO_CLASS + " only, for the sender's icon")
    if connectors == {NET_CLASS}:
        print("Network: used in " + NET_CLASS + " only")
    if found:
        print("\nFAIL - notification content could be read, or the network used:")
        for key, hits in sorted(found.items()):
            print("  %-28s e.g. %s" % (key, ", ".join(hits)))
        return 1
    print("\nOK - no message text can be read by any code in this APK, and no title but the Now Playing song")
    return 0


if __name__ == "__main__":
    if len(sys.argv) != 2:
        print(__doc__)
        sys.exit(2)
    sys.exit(main(sys.argv[1]))
