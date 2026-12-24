# Facehub

Android social app built with Kotlin and Jetpack Compose.

## Included
- Email registration and sign-in through Supabase Auth
- Session-aware app launch and logout
- Feed, channel, messaging, and menu starter screens
- Supabase-backed profiles, posts, channels, conversations, and messages schema
- Row-level security policies for user-owned content and conversation membership
- GitHub Actions debug APK build

## Supabase configuration

Create a local `local.properties` file in the repository root (do not commit it):

```properties
SUPABASE_URL=https://YOUR_PROJECT_REF.supabase.co
SUPABASE_PUBLISHABLE_KEY=sb_publishable_...
```

Only use a Supabase **publishable** key in the Android client. Never put a service-role or secret key in the app.

For GitHub Actions builds, add these repository Actions secrets:
- `SUPABASE_URL`
- `SUPABASE_PUBLISHABLE_KEY`

Open **Settings → Secrets and variables → Actions → New repository secret** in GitHub.

## Build

Open the project in Android Studio and run the `app` configuration, or trigger the **Android build** workflow under the repository's Actions tab. The workflow uploads `facehub-debug-apk` as a build artifact.

## Current limitations

The feed, channel lists, and messaging UI are still starter screens and are not yet wired to live database queries. Voice and video calling require an RTC provider and credentials; the current call buttons are placeholders. A signed release APK also requires release-signing credentials.
