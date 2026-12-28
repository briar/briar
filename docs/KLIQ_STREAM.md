# Optional social chat — Stream app 1741409

Standard builds exclude Stream and Firebase. The optional official build needs
Android 6+, an independent verified social account and direct internet access.
No KLIQ contacts, private messages or keys are imported. Cloud messages, files,
IP addresses and push identifiers have different privacy properties. Do not claim
end-to-end encryption for cloud chat. Check SDK licence compatibility with this GPL
project, privacy disclosures, account deletion and lock/logout before distribution.

## Staging setup (not deployed)

1. Rotate the exposed Stream secret. Store the replacement in the server secret
   manager as STREAM_SECRET. Use Firebase Admin application default credentials
   for the same project as Android. Enable email/password and provision verified users.
2. In server/stream with Node 22+, run npm install, review and pin the lockfile,
   then npm test and npm start. Only expose POST /token through a rate-limited
   HTTPS gateway. Disable header/body logging. The caller supplies a Firebase ID
   token, never a requested Stream identity. Revoked tokens are checked.
3. In Stream configure messaging channels and member-only permissions. Provision
   a shared channel with two verified Firebase UIDs. Enable threads/replies,
   reactions, typing, read events, uploads and Polls on messaging. The SDK channel
   list opens the standard conversation and composer UI.
4. Review server/stream/policy.json against the existing chat:messaging policy.
   Back up and merge existing rules FIRST: node server.mjs apply-reviewed-policy
   replaces that policy. It flags spam, hate and selected images for human review;
   it does not automatically delete. Confirm moderation entitlement and test Arabic
   and English samples in Evaluations before rollout.
5. Register app.kliq.lite.debug (release: app.kliq.lite) in Firebase. Supply generated
   Google Services string resources for that package in the untracked file
   briar-android/src/social/res/values/firebase_local.xml (google_app_id, google_api_key,
   project_id, gcm_defaultSenderId). Never use a service account file in Android.
   Configure FCM v1 provider named kliq in Stream using a dedicated FCM-only identity.
6. Use -PkliqSocialUrl=https://YOUR_HOST/token with :briar-android:assembleOfficialDebug.
   Review new dependency checksums against trusted publications and pin them in
   gradle/verification-metadata.xml before enabling CI. Never disable verification.
   Test push permission, cold-start notifications, revoked sessions, logout, lock,
   poll creation, file upload and threads with two staging accounts. Cloud account
   logout is separate from local KLIQ logout. Do not release until these pass.
