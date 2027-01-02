# Privacy: what this app reads, and what it can never read

Owlways On shows a light, or the icons of the apps that are waiting for you. To do
that it needs to know **that** a notification exists — never **what it says**.

## The rule

> The title and the text of a notification are never read, never parsed,
> never copied into a variable or a field, never parcelled, never written to
> disk and never logged.

There is one opt-in exception for a title, the [Now Playing song](#the-now-playing-song).

That covers every content field of `android.app.Notification`:

| Never read | Key |
|---|---|
| `Notification.EXTRA_TITLE` | `android.title` (one exception, below) |
| `Notification.EXTRA_TEXT` | `android.text` |
| `Notification.EXTRA_BIG_TEXT` | `android.bigText` |
| `Notification.EXTRA_SUB_TEXT` | `android.subText` |
| `Notification.EXTRA_INFO_TEXT` | `android.infoText` |
| `Notification.EXTRA_SUMMARY_TEXT` | `android.summaryText` |
| `Notification.EXTRA_TEXT_LINES` | `android.textLines` |
| `Notification.EXTRA_MESSAGES` / `EXTRA_HISTORIC_MESSAGES` | `android.messages`, `android.historicMessages` |
| `Notification.EXTRA_CONVERSATION_TITLE` | `android.conversationTitle` |
| `Notification.EXTRA_PEOPLE` / `Person` | `android.people`, names, addresses |
| `Notification.EXTRA_MEDIA_TITLE` / artist / album | `android.mediaTitle`, … |
| `Notification.EXTRA_REMOTE_INPUT*`, `MessagingStyle`, `RemoteInput` | reply payloads |
| `Notification.tickerText` | the ticker |
| `Notification.largeIcon` / `getLargeIcon()` | usually a contact photo (one exception, below) |
| `Icon.loadDrawable()`, bitmap / URI / data icons | app-supplied image data of unknown provenance (same exception) |

There is no "preview" feature any more, no message renderer, no text field on
the object that travels between the components, and no setting that could
turn one back on. Nothing in the app can display message text, so nothing
has any reason to fetch it.

## What is read instead

All notification access lives in **one class**, `notificationobserver.java`
(and `NowPlaying.java` for the song, `ChatPhoto.java` for the photo of a
chat, both below).
Everything it takes from a notification is metadata:

| Value | Used for |
|---|---|
| `StatusBarNotification.getPackageName()` | which app posted; icon, color, filter |
| `StatusBarNotification.getKey()` | identity, so a dismissal removes the right icon |
| `StatusBarNotification.getPostTime()` | ordering, newest first |
| `StatusBarNotification.isClearable()` | persistent-notification policy |
| `Notification.category` | the fixed category string an app sets, e.g. `call`; used to let calls through |
| `Notification.fullScreenIntent` | only whether it is **present** (an incoming call takes over the screen); the intent is never opened, sent or inspected |
| `Notification.flags` | foreground-service / no-clear / group-summary |
| `Notification.number` | the counter the app itself publishes (unread count) |
| `Notification.getSmallIcon()` → `getResId()` | which status-bar symbol to draw. Only `Icon.TYPE_RESOURCE` is accepted; the id is a number |
| `Notification.color` | the accent the app chose for its notification icon (an ARGB number) |
| `extras.getInt("android.progress")`, `getInt("android.progressMax")` | skip running downloads |
| `extras.getParcelable("android.mediaSession")` | skip media players (a token, no text) |
| `Ranking.getChannel().isImportantConversation()`, `getConversationId()` / `getShortcutId()` | options "separate priority conversations" and "priority conversations only" (per app): is this a priority chat, and which one. The id is hashed to a number at once, never kept as text |
| `extras.getString("android.template")` | the style **class name**, e.g. `android.app.Notification$MediaStyle` or `$CallStyle`; compared inline, never kept |

The settings backup contains configuration only: switches, numbers, style
names, the app lists (package names) and the per-app colors. There is no
notification content in it, for the simple reason that the app never has
any. Export and import use the Storage Access Framework, so no storage
permission is requested and the app can only touch the folder or file you
pick.

A notification's *symbol* is drawn from the posting app's own resources, by
resource id, read-only. An app that supplies a bitmap or URI icon instead of a
resource is ignored — such an icon could be a photo, so it is never loaded and
the launcher icon is used instead.

**One exception, opt-in:** with "separate priority conversations" on, the
large icon (contact or group picture) of a conversation the user marked as
priority is loaded, rounded and kept in memory to draw its icon. It is an
image, never text; never stored, logged or parcelled, and dropped when the
conversation's notifications are gone. The build guard allows this one call,
once, in `notificationobserver.java` only.

Some apps (Twitter) set no large icon and attach the photo to each message
instead; no other source is open to this app. For the same conversations,
under the same option, `ChatPhoto.java` then opens the messages and takes the
icon of the sender, nothing else: text, name and address of the sender are
never requested. The build guard allows each of those reads once, in that
file; the APK check accepts `android.messages` in that class only.

## The Now Playing song

Off by default. With "Now Playing song" on, the app shows on the dark screen
the song the Pixel recognised. The phone passes it to other apps only as the
title of a notification, so `NowPlaying.java` reads that title:

- only from `com.google.android.apps.pixel.nowplaying`, or from the song
  channel of Android System Intelligence (`com.google.android.as`,
  `com.google.intelligence.sense`); package and channel are checked first;
- kept in memory for 6 minutes at most, or until the notification is gone;
  never stored, logged, parcelled or broadcast;
- the build guard allows the read once, in that file, after that check; the
  APK check accepts `android.title` in that class only.

Every other title, and every text, stays unread.

## The next alarm

Android tells every app, without a permission, when the next alarm rings
(`AlarmManager.getNextAlarmClock()`). `NextAlarm.java` takes that time only, to
draw it under the clock, and stores nothing.

## Everything else

Otherwise the bundle is opened for the four keys of the table only. No other `CharSequence` is ever
requested from it, and no key outside that list is ever named in the code.

Everything downstream — the overlay service, the renderer, the settings
screen, the fallback canvas — receives only `NotificationItem`: package,
key, post time, color, a battery-event flag and a number. It has no field
that could hold text.

Logs (`adb logcat -s AODDBG`) print package names, keys, counters and state
transitions. No content: the only one in the process, the Now Playing song, is never logged.

Also: no analytics, no accounts, no crash reporting. The network is used for
one thing only, [updates of the app](#updates). The accessibility service subscribes to a
non-existent package, so it receives no events and reads no screen content;
it is used purely as the privilege to draw an overlay window.

## Updates

Every time the app is opened, and when you pull the main screen down, it
fetches `versione.json` from this repository's branch `aggiornamenti`. "Update" fetches the APK named
there, checks its SHA-256 and hands it to Android, which asks for
confirmation and accepts only the same signing key and a newer version.

- Both are plain downloads: nothing about you, your phone or your
  notifications is sent. As with any download, GitHub sees the IP address.
- Only `UpdateNet.java` may use the network. The source guard and the APK scan
  below fail the build if any other class does.
- "Project on GitHub" opens the page in your browser; Owlways On itself does not
  connect to it.
- `res/xml/network_security.xml` lets Android trust GitHub's hosts only.

Up to December 2026 the app had no `INTERNET` permission; the owner of this
fork added it for these updates.

## Enforced by the build, not by good intentions

`gradle/privacy-guard.gradle` registers **`verifyNoMessageTextAccess`**, and
`preBuild` depends on it, so it runs before every compile of every variant.
It parses every Java source file (comments and string literals are handled
separately, so documentation may name the forbidden fields) and fails the
build when:

1. any file references `Notification.EXTRA_*`, `tickerText`,
   `MessagingStyle`, `NotificationCompat`, `RemoteInput` or `Person`;
2. any file calls `getCharSequence(...)`, `getCharSequenceArray(...)` or
   `getCharSequenceArrayList(...)`;
3. any file other than `notificationobserver.java` touches `.extras` or
   calls `getNotification()`;
4. a `Bundle` variable is used for anything other than `containsKey`,
   `getInt`, `getParcelable`, `getString`;
5. a string literal names an `android.*` key that is not one of the four
   metadata keys above (permission names excepted);
6. `NotificationItem` declares any `String` field other than `pkg` and
   `key` — so no text can be stored, cached or parcelled by accident;
7. any file mentions `largeIcon` / `getLargeIcon`, calls `Icon.loadDrawable()`
   or accepts `Icon.TYPE_BITMAP` / `TYPE_URI` / `TYPE_DATA`.

Run it on its own:

```
./gradlew :app:verifyNoMessageTextAccess
```

Example of a rejected change:

```
PRIVACY GUARD FAILED - notification content must never be read:
  notificationobserver.java: Notification.EXTRA_* constants give access to notification content
  notificationobserver.java: CharSequence values out of a bundle are text
  notificationobserver.java: Bundle.getCharSequence() is not an allowed metadata read
  notificationobserver.java: "android.text" is not an allowed notification key
  NotificationItem.java: NotificationItem may not carry a String field "title"
```

Extending what is read therefore requires editing the guard on purpose —
a deliberate, reviewable step, not something that can slip in with a refactor.

## Not even in the APK

AndroidX ships notification helpers (`androidx.core.app.NotificationCompat`,
`NotificationCompatBuilder`, `NotificationManagerCompat`, …) that know how to
read titles and message text. Nothing in this app calls them, and both build
types run R8 shrinking (`app/proguard-rules.pro`: shrink only, no
obfuscation, no optimisation), so those classes are not in the dex at all.
This is about the **app** APK. The androidTest APK is a separate, never
shipped test harness and is deliberately not shrunk
(`app/test-proguard-rules.pro`); it contains the AndroidX test libraries as
they come.

You can verify any finished APK yourself, without an SDK:

```
python3 tools/check_apk_privacy.py aod-debug.apk
```

It reads the string table of every `classes*.dex` and fails if it finds a
content key (`android.title`, `android.text`, `android.bigText`, …) or a
content-reading API (`getCharSequence`, `tickerText`, `MessagingStyle`,
`RemoteInput`, `NotificationCompat`). For the shipped build it reports:

```
dex files: 1, strings: 15398
allowed metadata keys present: android.progress, android.progressMax, android.mediaSession, android.template
Now Playing song title: read in Lcom/zoffcc/applications/aod/NowPlaying; only

OK - no message text can be read by any code in this APK, and no title but the Now Playing song
```

## What is stored on the device

Only settings (colors, sizes, positions, switches), the cached camera-cutout
geometry, the per-app color overrides, the list of selected packages and the
set of package names that have posted a notification (bounded at 400, used to
populate the picker with apps that have no launcher icon).
No notification history, no counters history, no text of any kind.
