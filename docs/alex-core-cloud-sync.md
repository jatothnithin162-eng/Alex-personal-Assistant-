# Alex Core — Account and Cloud Sync

## Goal
One Alex account across the Android app and supported web/device clients. Each person's data is isolated by Firebase Authentication UID.

## Initial services
- Firebase Authentication: email/password first; add Google sign-in after OAuth configuration.
- Cloud Firestore: profile, preferences, notes, reminders, device registrations and opt-in conversation sync.
- Firebase App Check: enable after app registration to reduce unauthorized client traffic.
- Firebase Security Rules: deploy the root `firestore.rules` file before enabling client writes.

## Firestore layout
```
users/{uid}
  profile: { displayName, createdAt, updatedAt }
  preferences: { language, voice, syncConversations }
  devices/{deviceId}
    { label, platform, createdAt, lastSeenAt, revokedAt }
  notes/{noteId}
    { text, createdAt, updatedAt }
  reminders/{reminderId}
    { title, scheduledAt, completed, createdAt, updatedAt }
  conversations/{conversationId}
    { title, createdAt, updatedAt }
  conversations/{conversationId}/messages/{messageId}
    { role, text, createdAt }
```

## Security requirements
- Never use email address or a client-generated user ID as the ownership boundary. Use the authenticated Firebase UID.
- Never ship service-account credentials or private API keys in the Android app, website, or repository.
- All user records live below `users/{uid}`; the Firestore rules permit access only when `request.auth.uid == uid`.
- Device pairing must require a signed-in account and an explicit confirmation on the account owner’s device. Store revocation state and support disconnecting a device.
- Conversation sync is opt-in. Provide a way to disable it and delete synced conversation data.
- Do not store passwords, authentication tokens, or raw voice recordings in Firestore.
- Sensitive vehicle actions must remain permission-gated and require confirmation where appropriate.

## Rollout order
1. Create a Firebase project on the free Spark plan and register the Android app using package name `com.alexassistant.app`.
2. Register the web app in the same Firebase project.
3. Download Android `google-services.json` and add it to `app/google-services.json` (do not commit it publicly unless the Firebase project owner has reviewed its configuration and restrictions).
4. Add the Firebase web configuration through the deployment environment; do not put privileged secrets in public source.
5. Enable Email/Password authentication and create the Firestore database.
6. Deploy `firestore.rules`, then connect sign-in and sync in Android and web clients.
7. Add Google sign-in, device pairing, and additional device integrations in later stages.

## Current status
This document and the security rules are the foundation only. Cloud sync is not active until the Firebase project, client configuration, Authentication provider, and Firestore database are configured and tested.
