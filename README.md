# Personal SMS organizer

An offline-first Android project organized around the modules in the supplied architecture:
Compose UI, a plain-Kotlin classification core, an app-owned Room database, and Android
adapters for SMS, notifications, and user-selected backup files.

## Modules

| Module | Responsibility |
| --- | --- |
| `:ui` | Material 3 Compose inbox, permissions, search, filters, and backup actions |
| `:core` | Android-free message models, transport contract, and local sorting rules |
| `:data` | Room database and repository for the app's local message copy |
| `:sms` | 500-row SMS provider sync, protected live-SMS receiver, contact lookup, and sending |
| `:notify` | Local OTP notification publisher; notification previews never include code text |
| `:backup` | JSON export/import through Android's document picker, only at a location the user chooses |

The app declares no `INTERNET` permission. Message sorting is local; messages are never
sent to an online classification service. SMS reads are ingested in 500-row batches.
Each row has a SHA-256 deduplication fingerprint based on sender, time, direction, and a
hash of normalized text. New rows, duplicate skips, and removal tombstones are checked
and written transactionally; a sync report shows read, added, skipped, and error counts.
Removing a message hides it only from this organizer and records its fingerprint so a
later sync does not re-add it. The Android system copy is not deleted.

The app-owned SQLite/Room database includes an FTS4 index for message body and sender,
remembered per-thread category/block rules, deletion tombstones, extracted money/event
details and user state, and pending-MMS state. Full-text search uses that index. The UI
uses Material 3, dynamic color where available, and a custom Material 3 palette on older
Android versions.

Sorting follows a priority order: group conversations and explicit blocks, OTPs, the
user's saved category, scam risk, then local business/money/travel/promotion rules.
Warnings explain their specific signs (such as requests for PINs, account threats,
app-file links, copied financial brands, prize claims, and shortened links). Contacts
aren't automatically moved to Spam by heuristic rules; explicit blocks still apply.
Spam is retained locally and never triggers OTP notifications.

## RCS

Message records and the `MessageTransportProvider` contract include `RCS`, so an authorized
carrier/OEM RCS provider can be added without putting Android-specific code in `:core`.
The app does **not** pretend to read or send RCS today: Android's public
[`ImsRcsManager`](https://developer.android.com/reference/android/telephony/ims/ImsRcsManager)
API covers IMS state and RCS capability discovery, not ordinary third-party RCS message
content or delivery. Reading/sending those messages needs a carrier/OEM or privileged
messaging integration. The app does not use a private API, impersonate the carrier, or
fall back to an internet service. SMS and RCS are kept as distinct transports in storage
and in the UI.

## Current scope

- Reads the device SMS store after the user grants SMS access; contact names are optional.
- Can optionally process Android's protected `SMS_RECEIVED` broadcast in the background
  after `RECEIVE_SMS` permission is granted. Multipart SMS parts are joined first, then
  fingerprinted and transactionally saved to the app database. The system SMS store is
  not modified by this receiver.
- Categorizes messages on-device as personal, transactions, OTP, travel, offers, or spam-like;
  supports saved category and block rules for a thread.
- Can request SMS send permission and send a plain text SMS.
- Supports SQLite full-text search, foreground 500-row sync with a result summary,
  user-initiated JSON backup/restore, local removal tombstones, and OTP archiving after
  90 days.
- Newly received or discovered OTPs can trigger a notification with explicit Copy
  and Reply actions. Notification text never contains the code. An optional phone-state
  permission adds a cellular-call warning and hides OTP text in the detail view during
  an active cellular call (not VoIP calls).
- The database has money, event, and pending-MMS tables to support follow-on extraction
  and reminder flows; simple amount, route, seat, date, and time details are extracted
  locally, but reminders aren't scheduled yet.

Default-SMS-app master-store writes, live MMS download/attachment parsing, scheduled
trip and bill reminders, and live RCS provider integration are not implemented yet.
The app does not claim to be the default SMS application. The pending-MMS table is only
a persistence hook, not a downloader.

Android's system SMS store remains the master copy.
Opening a conversation marks its messages as read in this organizer only; it does not
change the read status in Android's system SMS app.
Backup files may contain sensitive message content, so they are created only after the
user picks a destination.

## Build

Open this directory in Android Studio with JDK 17 and Android SDK 35 installed, then sync
Gradle and run the `ui` configuration on an Android device or emulator. SMS features need
a telephony-capable device and the corresponding runtime permissions. This project
builds with Gradle 8.9.

Pushing a `v*` tag builds a debug APK and attaches it to a GitHub Release. The APK is
debug-signed for sideloading and is not a Play Store release.

## Installation and security

The GitHub APK is a developer build signed with the standard debug key. Android or
Google Play Protect may warn about sideloaded or unfamiliar apps; do not disable
Play Protect to install it. Install only builds from a source you trust. For wider
distribution, create a release build signed with a securely stored release key and
publish it through an appropriate distribution channel. Signing and release
distribution can improve publisher verification, but cannot guarantee that Play
Protect will never show a warning. SMS and contacts permissions are sensitive and
may also limit Play Store eligibility.
