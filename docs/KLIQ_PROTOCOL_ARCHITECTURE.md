# KLIQ Lite — Independent Protocol Architecture

> Status: Architecture decision record (ADR), not an implementation or security audit.
> Product: KLIQ Lite App
> Upstream codebase: this repository's Briar-derived GPL-3.0 code
> Design system: https://github.com/xxxxx-man99999/KLIO

## Decision

KLIQ is a separate messaging network. KLIQ clients must not join, identify as, discover, authenticate to, or exchange application messages with the Briar network. Briar is an upstream source of reusable implementation work and security fixes, not KLIQ's network, service, identity authority, or update server.

The Android product must be independently installable alongside Briar and independently releasable through Google Play. A production release must use a KLIQ-specific application ID, signing key, app label, launcher assets, package namespace, storage namespace, and release pipeline. Debug builds are development artifacts only and are not the Play release.

## Non-goals

- No wire compatibility or federation with Briar.
- No reuse of Briar network identifiers, protocol names, peer-discovery identifiers, contact exchange payloads, or network namespaces.
- No automatic cherry-picking of upstream changes into production.
- No claim that a new protocol is secure merely because it reuses cryptographic libraries or code from Briar.
- No dependency on a central "Briar server" for messaging or software updates. Upstream source changes are reviewed from the Briar source repository; KLIQ app distribution and update delivery are separate concerns.

## Required separation boundaries

1. **Application identity:** choose a globally unique Android application ID before the first public release; use it consistently for manifests, Gradle, deep links, authorities, permissions, and Play Console.
2. **Brand and legal identity:** replace Briar product branding in user-facing UI and assets with KLIQ branding, while retaining required copyright, license, notices, and modified-version attribution.
3. **Local data:** use a KLIQ-specific database name, preference namespace, files/cache directories, backup rules, and migration policy. Never attempt to read Briar's private app data.
4. **Cryptographic identity:** define KLIQ-specific domain-separation labels, identity formats, key-purpose identifiers, and versioning. Existing Briar identity records must not be accepted as KLIQ identities.
5. **Peer discovery and transport:** define KLIQ-specific discovery/service identifiers and authenticated session negotiation. A KLIQ peer must reject a Briar peer as a different network, even if a transport can physically reach it.
6. **Application protocol:** define KLIQ-owned message envelopes, content-type identifiers, handshake/version negotiation, replay handling, ordering, acknowledgements, and synchronization semantics. Do not silently reuse Briar protocol identifiers.
7. **Network boundaries:** document each transport separately (for example, local Wi-Fi, Bluetooth, and any privacy network transport retained after review). Each transport must carry only authenticated KLIQ sessions.
8. **Release/update channel:** publish KLIQ releases and update metadata under KLIQ-controlled project infrastructure. Upstream Briar commits are engineering inputs, not binary updates installed into KLIQ.

## Safe upstream improvement policy

For each upstream Briar change:

1. Identify the exact upstream commit and affected modules.
2. Classify it as UI, Android/platform, transport, cryptography, storage, protocol, or build tooling.
3. Review the patch and its dependencies; do not merge solely because it is labelled a security fix.
4. Reject or redesign changes that restore Briar wire compatibility, identifiers, peer discovery, or identity semantics.
5. Port the smallest appropriate change and preserve its copyright/license notices.
6. Add KLIQ regression tests, including tests proving KLIQ/Briar protocol rejection where applicable.
7. Run unit, instrumentation, dependency, static-analysis, and release-build checks before shipping.
8. Record source commit, adaptation, test evidence, and any security review in the changelog.

Cryptographic primitives and audited libraries may be reused only after verifying their provenance, license, API contracts, parameter choices, and security assumptions. KLIQ must not invent cryptographic algorithms. Protocol design and cryptographic composition require independent expert review before production use.

## Milestones and release gates

### A. Inventory and isolation map
- Inventory Briar modules, network entry points, identity derivation, peer discovery, handshake, transport, storage, and Android components.
- Map every Briar-specific identifier and protocol constant.
- Identify components that are safe to reuse unchanged, require adaptation, or must be replaced.

### B. KLIQ identity and protocol specification
- Specify identity/key lifecycle and domain separation.
- Specify peer discovery and authenticated session negotiation.
- Specify message framing, protocol versioning, replay protection, synchronization, and error handling.
- Specify network isolation tests and downgrade/version behavior.
- Obtain an independent security review before implementing production cryptographic protocol composition.

### C. Android product separation
- Establish KLIQ application ID and namespace.
- Separate app data, database, preferences, authorities, notifications, deep links, and backup behavior.
- Apply the KLIO design system and KLIQ assets.
- Remove debug-only expiry/test behavior from the production release path; verify the release artifact rather than assuming debug behavior represents release behavior.

### D. Verification and distribution
- Prove KLIQ and Briar cannot establish application-level sessions with each other.
- Prove two KLIQ installations can establish sessions and exchange messages.
- Test upgrades, fresh installs, key rotation/recovery, offline transports, low-bandwidth behavior, and interrupted synchronization.
- Build a signed Android App Bundle (AAB) using a KLIQ-controlled signing key and Play release configuration.
- Publish corresponding source and notices as required by GPL-3.0.

## Current repository observations

The Android module now declares the KLIQ application ID `app.kliq.lite` and uses a KLIQ-specific `KliqApplicationImpl` Android entry point. The generated-resource namespace and most internal Java packages still use `org.briarproject.briar`; service names, authorities, and several internal class names also remain upstream-derived. The author-ID derivation label has been changed to a KLIQ-specific value. The sync record layer now uses KLIQ protocol version 1 (Briar's current sync record version is 0), so a version-0 sync record is not accepted by the KLIQ sync reader. The sync message envelope, record types, offer/request/ack semantics, and much of the application-level protocol are still derived from Briar; the version change is a network-separation guard, not a newly designed message protocol. These are concrete separation points, not a complete inventory.

The Android module currently has distinct debug and release build types. The release build type is not the same thing as a debug build; however, a separate KLIQ application identity and signing/release pipeline still need to be established and verified.

## Acceptance criteria

KLIQ is not ready for public release until all of the following are true:

- It installs beside Briar without package or data collision.
- It has a unique KLIQ identity and protocol namespace.
- KLIQ peers communicate with KLIQ peers only; Briar peers are rejected at the authenticated protocol boundary.
- No Briar app identity, network identifier, or Briar-specific UI branding leaks into the KLIQ product except required legal attribution.
- The production AAB is signed with the KLIQ release key and passes Play Console checks.
- Required GPL-3.0 notices and corresponding source availability are in place.
- Security and interoperability tests have documented passing results.

---

This document records the selected direction. It does not claim that the independent protocol, Android separation, security review, or Google Play release has already been implemented.


## Progress log — 2026-12-27

- A GitHub Actions run completed successfully for the KLIQ branch: the official debug APK build, release AAB bundle task, API/core tests, and artifact upload all passed.
- The produced debug APK is a development build; the release AAB is not yet confirmed signed with a KLIQ-controlled Play signing key.
- The Android manifest now points to the KLIQ-specific `app.kliq.lite.KliqApplicationImpl` entry point, which currently subclasses the upstream application implementation to preserve the existing lifecycle while separation proceeds.
- The CI packaging step is being corrected to include the source archive and to give output files KLIQ-specific names.
- The KLIQ identity derivation, peer discovery, handshake, message framing, and authenticated network boundary are not yet implemented. A successful build is not evidence of independent network interoperability or security.


## Progress log — KLIQ network boundary

- Added a KLIQ-only network discriminator record (`app.kliq.protocol/v1`) as the first record exchanged by the contact handshake. A stock Briar handshake begins with a different record type and is rejected by the KLIQ handshake reader.
- Added unit-test cases for rejecting the legacy Briar handshake sequence and a mismatched network identifier; the updated handshake test suite must pass in CI before this change is treated as verified.
- Added KLIQ-specific domain-separation labels for author-ID derivation, handshake master-key derivation, and Alice/Bob ownership proofs. A stock Briar client that bypassed the visible marker would still derive different proof keys and fail authentication.
- This is a meaningful network-isolation foundation, **not a completed security audit**. The handshake construction and all cryptographic composition still require independent review before production use.
- Contact exchange, transport framing, synchronization, message formats, and peer discovery are still derived from Briar. KLIQ is therefore not yet a fully independent protocol implementation.


## Progress log — identity domain separation

- Changed the author-ID hash label to `app.kliq.protocol/identity/AUTHOR_ID/v1`.
- Changed both handshake master-key derivation labels and both ownership-proof MAC labels to the KLIQ protocol namespace.
- Added focused unit tests that assert identity and handshake labels remain inside the KLIQ domain. These tests are included in the API/core CI test tasks.


## Progress log — transport namespaces

- Namespaced the Bluetooth, LAN TCP, Tor, WAN TCP, and removable-drive transport IDs under `app.kliq.protocol/transport/*`.
- Added an API test asserting those transport IDs use the KLIQ namespace.
- The underlying transport implementations and peer-discovery mechanisms are still adapted from Briar; the new identifiers prevent accidental reuse of Briar transport IDs but do not constitute a new discovery protocol.


## Progress log — contact introduction and Android process identity

- Assigned KLIQ contact-introduction QR format ID `2` (Briar's BQP format uses `0`; the mailbox format uses `1`), protocol version `1`, and KLIQ-specific shared-secret/master-key labels.
- Added API tests for the KLIQ contact-introduction namespace.
- Renamed the Android auxiliary process names to `:kliq_error_handler` and `:kliq_startup_failure`.
- Mailbox integration, contact-exchange payloads, sync/message framing, and the underlying discovery implementations remain upstream-derived and require separate review, replacement, or explicit disabling before claiming full network independence.


## Progress log — mailbox namespace

- Moved the mailbox transport identifier to `app.kliq.protocol/transport/mailbox` and assigned its QR format ID `3`, separate from the inherited BQP and mailbox identifiers.
- Added tests for the KLIQ mailbox transport and QR format IDs. This only separates identifiers; a KLIQ-owned mailbox service/API and its security model have not been implemented.


## Additional implementation — KLIQ sync record namespace

- Changed `SyncConstants.PROTOCOL_VERSION` from `0` to `1` for KLIQ.
- KLIQ sync records are now emitted with version 1 and the sync reader only accepts version 1; Briar version-0 records are rejected at the sync-record boundary.
- This is intentionally a narrow compatibility boundary. It does **not** replace the existing record types, message envelope, offer/request/ack flow, message identifiers, or application protocol semantics. Those remain follow-up protocol-design work and require dedicated interoperability tests before production.


## Automatic upstream monitoring

The KLIQ branch includes `.github/workflows/upstream-briar-monitor.yml`. It monitors the official `briar/briar` GitHub mirror, compares new upstream commits with the saved baseline in `.github/upstream/briar-baseline.txt`, classifies changed paths, and opens a GitHub issue containing commit links, changed files, and KLIQ-specific review rules. It runs on pushes to KLIQ branches and can be started manually. A weekly schedule is also declared; GitHub only executes scheduled workflows from the repository's default branch, so weekly execution will remain dormant until this workflow is merged into the default branch. This project branch deliberately does not modify `master`.

The monitor is intentionally **review automation, not automatic code import**. It does not cherry-pick, merge, or ship upstream changes. This prevents an upstream change from silently restoring Briar protocol compatibility or introducing an unreviewed cryptographic change. A reviewer must classify each candidate as port, adapt, reject, or not applicable, then implement and test approved changes on a KLIQ branch.
