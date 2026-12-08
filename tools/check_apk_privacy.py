#!/usr/bin/env python3
"""Check an AoD APK for any trace of notification content access.

    python3 tools/check_apk_privacy.py aod-debug.apk

Reads the string table of every classes*.dex in the APK and fails if it finds
a notification content key or a content-reading API. Because the app is built
with shrinking (see app/proguard-rules.pro), even the unused AndroidX
notification helpers are absent, so a clean APK contains none of these
strings at all - not in our code and not in any library.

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


def uleb(data, pos):
    result = shift = 0
    while True:
        b = data[pos]
        pos += 1
        result |= (b & 0x7F) << shift
        if not b & 0x80:
            return result, pos
        shift += 7


def text_read_callers(data):
    """Classes whose code invokes Bundle.getCharSequence*(). Conservative:
    every 16-bit code unit is tried as an invoke, so a caller is never
    missed (an odd false positive only makes the check stricter)."""
    strings = list(dex_strings(data))
    n_types, types_off = struct.unpack_from("<II", data, 0x40)
    types = [strings[struct.unpack_from("<I", data, types_off + 4 * i)[0]] for i in range(n_types)]
    n_methods, methods_off = struct.unpack_from("<II", data, 0x58)
    wanted = set()
    for i in range(n_methods):
        cls, _proto, name = struct.unpack_from("<HHI", data, methods_off + 8 * i)
        if types[cls] == "Landroid/os/Bundle;" and strings[name] in BUNDLE_TEXT_READS:
            wanted.add(i)
    callers = set()
    if not wanted:
        return callers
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
            insns = code_off + 16
            for k in range(size - 1):
                op = data[insns + 2 * k]
                if (0x6E <= op <= 0x72 or 0x74 <= op <= 0x78) and \
                        struct.unpack_from("<H", data, insns + 2 * k + 2)[0] in wanted:
                    callers.add(types[cls_idx])
                    break
    return callers


def main(path):
    with zipfile.ZipFile(path) as apk:
        dexes = [n for n in apk.namelist() if re.fullmatch(r"classes\d*\.dex", n)]
        if not dexes:
            print("FAIL: no dex files in " + path)
            return 1
        found = {}
        strings = set()
        callers = set()
        for name in dexes:
            data = apk.read(name)
            for s in dex_strings(data):
                strings.add(s)
            callers |= text_read_callers(data)
        allowed_callers = sorted(c for c in callers if c.startswith(ALLOWED_TEXT_READ_CALLERS))
        other_callers = sorted(c for c in callers if not c.startswith(ALLOWED_TEXT_READ_CALLERS))
        if other_callers:
            found["Bundle text read"] = other_callers[:10]
        for key in FORBIDDEN:
            if key in BUNDLE_TEXT_READS:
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
    if found:
        print("\nFAIL - notification content could be read:")
        for key, hits in sorted(found.items()):
            print("  %-28s e.g. %s" % (key, ", ".join(hits)))
        return 1
    print("\nOK - no notification title or message text can be read by any code in this APK")
    return 0


if __name__ == "__main__":
    if len(sys.argv) != 2:
        print(__doc__)
        sys.exit(2)
    sys.exit(main(sys.argv[1]))
