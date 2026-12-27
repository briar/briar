# KLIQ Lite App — distribution record, 2026-12-27

Modified from the Briar fork at `4c6614f0aef3ae935e7abf44e55adc206b64ace8`.
Not an official Briar release. The following changes are not an independent security audit.

## Provenance and boundaries

* KLIQ Android namespace and generated resources: `app.kliq.lite`; Android implementation `app.kliq.lite.android`, Android API `app.kliq.lite.api.android`. The lifecycle, DI modules, screens, translated strings and much artwork remain derived, even after package moves. KLIO design reference: https://github.com/xxxxx-man99999/KLIO/tree/37d192f8ff9843f03f870144c3faef1f96e8c8ac .
* Release package `app.kliq.lite`, debug suffix `.debug`. Backup disabled. Fresh installs use private `kliq_db`, `kliq_key`, `kliq_db` preferences and Android Keystore alias `app.kliq.lite.db.v1`. Existing KLIQ sandboxes with legacy db/key paths or preferences keep the old names together. No import from another app or attempt to open Briar data. This is path selection, not a migration of protocol state. Test old KLIQ accounts and encrypted databases before upgrading users.
* Contact links: `kliq://` followed by 53 lowercase unpadded Base32 characters encoding byte `01` and a 32-byte agreement public key. Bare payloads in shared text are supported. A `briar://` prefix and legacy version zero are rejected. Pending-contact ID domain `app.kliq.protocol/contact/HANDSHAKE_KEY_ID/v1`. A prefix is not authentication. Previously generated links must be regenerated; re-pair on disposable test accounts. Do not discard production account data.
* Bramble API/core/Android remain derived (keys, DB, handshake engine, sync, Tor, LAN, Bluetooth, WAN and mailbox client). KLIQ-specific author, discovery, handshake and sync constants are not a new wire protocol. Message/group hashing, introduction, transport keys and client IDs still have upstream labels. No independent mailbox server or full compatibility claim. The optional `briar-mailbox` gitlink is not a KLIQ deployment.
* Feedback UI and upload to the upstream development endpoint are disabled. Check all other network paths, logs, third-party binaries and privacy disclosures before release.

## Credits and source obligations

Keep `LICENSE.txt` (Copyright (C) 2011-2014 Sublime Software Ltd; GPL-3.0-or-later), copyright and attribution headers, change notices and dates, warranty disclaimers and translator credits. Preserve Guardian Project trusted-intents notices and `briar-android/src/main/java/info/guardianproject/LICENSE.txt` (LGPL 2.1). Both licenses are readable offline in About. Keep separate asset and test-fixture terms, including PngSuite, with their sources. Renaming packages does not transfer ownership. Before distributing, reconcile the exact release dependency graph, native Tor/lyrebird binaries, fonts, graphics and transitive licenses with bundled notices. Include applicable library source, relinking materials and build instructions where required.

Publish a durable, no-charge link to the exact corresponding source for every binary, including build scripts, patches, generated-input instructions and required submodule sources, alongside downloads and in the listing; retain versioned tags and checksums. Branch links, temporary CI uploads and `git archive` alone are insufficient (gitlinks do not include their contents). Preserve recipients’ GPL rights; review installation-information requirements where applicable. Never distribute private signing material.

## Play gates — not release approval

1. [Target API](https://developer.android.com/google/play/requirements/target-sdk): target 37 exceeds the current phone app submission floor of 36. Recheck at submission. Validate 16 KB native page compatibility, supported ABIs, permissions and foreground service declarations on the actual bundle.
2. [Play App Signing](https://developer.android.com/studio/publish/app-signing): confirm package availability, increase versionCode on updates, enroll an independent signing identity. Supply `KLIQ_STORE_FILE` (absolute external upload keystore path), `KLIQ_STORE_PASSWORD`, `KLIQ_KEY_ALIAS`, `KLIQ_KEY_PASSWORD` only through a protected release runner. Missing all four produces an unsigned bundle; partial config fails. Run `./gradlew :briar-android:bundleOfficialRelease` and verify signer fingerprint against the approved upload certificate. No secrets on PR builds.
3. [User Data](https://support.google.com/googleplay/android-developer/answer/10144311) and [Data safety](https://support.google.com/googleplay/android-developer/answer/10787469): publish an accessible KLIQ policy in app and listing with operator, contact, collection, sharing, security, retention and deletion details. Verify actual SDK and peer data flows, account deletion requirements and consent. The in-app development note is not a substitute. Review age rating, audience, messaging/UGC reporting and blocking, moderation, child safety, ads and reviewer access. Fastlane KLIQ text is draft and validation-only; replace screenshots and verify every claim.
4. Test two KLIQ devices and a separate Briar installation: simultaneous install, fresh account, upgrade with retained key and history, QR/link rejection both ways, message delivery and duplicate prevention after restart, airplane mode, transport switches, weak networks, mailbox downtime. Record versions, OS, transports, expected and observed outcomes without logging personal data. Complete required Play testing and independent security review before staged rollout.

## 0.1.1 development build (code 2)

* Upgrade target: 0.1.0 with the same application ID and signing certificate. No database or key migration. Do not uninstall to resolve signature mismatches: that deletes local data.
* New notification URIs use `kliq-content://<applicationId>/…`. Dismiss stale notifications from earlier builds. The setup path for new Mailbox pairings is unavailable; existing paired-state management is retained.
* `MessagingManagerIntegrationTest.kliqQueuedArabicMessagesAndReply` checks two queued UTF-8 messages, a reply and another sync across separate test databases. `SyncIntegrationTest` checks a serialized v1 ACK and rejection of v0 and v2. These are JVM checks, not handset, radio, or full peer interoperability tests.
* Visual reference: existing adaptive K mark, purple ground and gold accent. Reuse the mark on legacy launchers and day/night startup and account screens. Verify launcher masks, Arabic RTL, text scaling and contrast on hardware before approval.

## 0.1.2 development build (code 3)

Two peers that generate identical client version updates in the same millisecond
can acknowledge the same message ID without delivering the remote update.
KLIQ now serializes the multi-client list in ascending order for the lower
AuthorId and descending order for the higher one. Message structure, clocks,
keys and stored records do not change. This prevents identical updates between
two upgraded peers with at least two distinct registered client versions. It
does not repair already stalled records or guarantee mixed-version or single-
client sessions. Upgrade both endpoints for testing.

`SimplexMessagingIntegrationTest` exercises independent databases and real
loopback TCP sockets on both running and synchronized fixed clocks, including
an attachment event, disconnect, queued Arabic reply and reconnect. Contacts
are preconfigured with a test secret. This is not pairing, radio, LAN, Tor,
Mailbox, Android device or upgrade coverage.

## 0.1.3 (4) — local test candidate

Crash and feedback activities are removed from the manifest and the report
service is disabled. Phone-state permission is removed. Microphone access is
optional and requested for recording. A second tap stops and submits the voice
message. Leaving the conversation while recording cancels capture. Temporary
recordings use private cache; verify interruption, rotation, permission denial
and playback on Android before release. Do not promise secure erasure.

Compare `:briar-android:kliqRuntimeInventory` output against
`KLIQ_RUNTIME_0.1.3.txt`; see `KLIQ_DEPENDENCY_LICENSES.md` for review items.
An unsigned bundle is not a Play upload. Verify the merged release manifest
with `python3 docs/check_kliq_manifest.py path/to/AndroidManifest.xml`.
