<!-- Co-authored-by: GPT-6 Codex <codex@users.noreply.openai.com> -->
<!-- Co-authored-by: Codex <codex@openai.com> -->
# Roam

> **Discover the story behind every place.**

Roam is an Android application that turns a smartphone into a personal, AI-powered tourist guide. Travelers can take or select a photo of a monument or landmark and receive a concise guide explaining what it is, its history, interesting facts, and its cultural significance.

Instead of searching the web, reading long articles, or joining a guided tour, Roam makes discovering a place as simple as taking a photo.

---

## Overview

Roam is designed for travelers who want to explore and learn at their own pace.

The application primarily targets:

- **Curious explorers**, who enjoy learning about the history and cultural significance of the places they visit.
- **Independent travelers**, who prefer exploring without relying on organized guided tours.
- **Casual tourists**, who want quick and accessible information without reading lengthy articles.

The core interaction is intentionally simple:

1. The user takes a picture of a monument or landmark or selects one from the gallery.
2. Roam can use the device location for a camera photo or the location embedded in a gallery photo.
3. The image, available location, and guide preferences are sent to a vision-capable AI model.
4. The monument is identified.
5. Roam generates a concise and personalized tourist guide.
6. Roam saves the discovery to the user's personal collection when guide generation succeeds.

---

## Core Features

### Monument Discovery

Users can photograph a monument or landmark directly from the application or select a photo from the gallery.

Roam uses the photograph as the main input for monument identification. Location can improve identification, particularly for visually similar landmarks. Camera scans use device location when permission is granted. Gallery scans can use the photo's embedded location when available.

Once the monument has been identified, Roam generates a tourist guide containing information such as:

- Monument name
- Historical background
- Interesting facts
- Cultural context

The generated content can be adapted to the user's preferences. Guides can also be read aloud using Android's built-in Text-to-Speech.

### Personal Collection

Roam saves generated guides to the user's personal collection.

A saved discovery contains:

- The monument name
- The generated guide
- The monument photograph
- Location information, when available
- Discovery date
- Favorite status

Users can browse and search their saved guides, mark favorites, and add landmarks to a Wishlist for future visits. Explore shows saved discoveries, shared discoveries, Wishlist entries, and nearby recommendations on a map.

### Personalization

Users can configure preferences reflecting the type of information they are interested in.

These preferences are included when generating guides so that Roam can adapt its content to different types of travelers. Profiles show scan activity, XP, levels, and achievements, and users can curate a showcase of discoveries.

### Social Features

Roam supports multiple users and allows travelers to share discoveries with friends.

Users can:

- Find users by username, send and respond to friend requests, and follow public profiles
- Share eligible discoveries with selected friends, all friends, or all followers of a public account
- Read shared guides and add their landmarks to the Wishlist
- View the friends leaderboard and receive notifications for friend requests and shared discoveries

A user's collection is **private by default**. Sharing is always an explicit action by the user.

Authorized recipients can read the shared guide, including its stored coordinates when available.

### Offline Mode

Roam is designed to remain useful while traveling with limited or unavailable connectivity.

Previously cached discoveries remain available offline, including their:

- Photos
- Generated guides
- Locations
- Dates
- Favorite status

Users can browse cached collection items and make supported edits, such as changing favorite status. Firestore synchronizes queued writes once connectivity returns. Explore uses a bundled world basemap and can show cached personal discoveries while offline.

Features that inherently require cloud access are unavailable offline, including:

- Scanning and identifying a new monument
- Generating a new AI guide
- Opening Friends to browse shared discoveries
- Sharing discoveries
- Searching for nearby landmarks (results from the current session can remain available)

---

## Architecture

Roam follows an Android client + managed cloud services architecture. The repository contains one Android Gradle module (`:app`), a TypeScript Firebase Cloud Functions project (`functions/`), and Firestore rules and indexes (`firebase/firestore/`).

The Android client uses **Model–View–ViewModel (MVVM)**.

- `ui/` contains Compose screens, navigation, and feature ViewModels. Home shows recent scans, Scan and guide detail handle discovery and playback, Collection manages saved guides and the Wishlist, Explore combines map sources, and Friends, Profile, and Settings handle social features, progress, and preferences, including language and theme. Shared controls and the bottom dock live in `ui/components/`, with Material 3 styling in `ui/theme/`.
- `model/` contains data models such as guides, profiles, and Wishlist entries, plus repository interfaces and implementations. Repositories wrap Firestore, Firebase Authentication, Gemini, Wikidata, and Android services. Firestore caches account data locally, while DataStore and SharedPreferences store on-device settings.
- `MainActivity` and feature routes wire repositories into ViewModels and allow tests to supply replacements. Composables forward user actions to ViewModels, which use coroutines to call repository interfaces and expose observable UI state through `StateFlow` for Compose to render.

Firebase Cloud Functions handle account deletion, XP and achievement processing, and push notifications for friend requests and monument shares.

### Technology Stack

| Component | Technology |
|---|---|
| Platform | Android, Kotlin, Gradle |
| UI and state | Jetpack Compose, Material 3, Navigation Compose, AndroidX ViewModel, Kotlin coroutines and Flow |
| Cloud platform | Firebase Cloud Functions (TypeScript), Cloud Messaging, App Check |
| Authentication | Firebase Authentication, Android Credential Manager for Google Sign-In |
| Database | Cloud Firestore |
| AI | Gemini via Firebase AI Logic |
| Location and maps | Google Play services location, Google Maps SDK for Android via Maps Compose |
| Nearby landmarks | Wikidata Query Service (v2) |
| Image input | CameraX and the Android photo picker |
| Local persistence | Cloud Firestore persistent cache, DataStore, SharedPreferences |
| Audio guide | Android Text-to-Speech |

### AI Integration

Roam uses a vision-capable Gemini model through the **Firebase AI Logic SDK**.

The AI request can contain:

- The monument photograph
- Device coordinates, with permission, or coordinates embedded in a gallery photo
- The user's preference profile

The model uses this context to identify the monument and generate an appropriate tourist guide.

AI access is performed through Firebase rather than by embedding a Gemini API key directly in the Android application. Firebase App Check is used to restrict access to legitimate application instances.

### Nearby Landmarks

Explore can display any combination of Mine, Friends, Nearby, and Wishlist markers. **All** restores every source and resets the friend selection to Everyone. The Friends row can show several friends at once. **Everyone** clears the friend choices and keeps the active categories. Filter selections are saved per account on the device. The Friends summary and Nearby recommendations can be hidden and restored independently of their markers. Tap or drag the Nearby header to switch between the three closest results and the full scrollable list. Explore groups visible scans by Wikidata ID when a group includes a shared scan. A guide without an ID joins a known monument only when its normalized name and location within 50 m match a single Wikidata ID. Other guides without an ID group by normalized name and distance from the group's first scan. A mixed stack is anchored at the user's scan and opens their saved guide from **View guide**. The Friends summary counts distinct groups shared by the selected friends. If shared monuments fail to load while Friends is included, Explore shows an error alongside any available results.

Explore keeps the latest marker snapshots while the signed-in Home entry remains in the navigation stack. After Home loads, a bounded prefetch warms the personal pins through the same saved-guide observation used by Explore. Explore refreshes the friend list on return to pick up friendship changes. The Wishlist listener stays attached briefly during navigation. The map initializes alongside data loading. Nearby location updates and landmark searches begin only when Explore is being observed with location permission.

Nearby recommendations appear as pins at Google Maps zoom level 12 and above. Zooming changes map visibility while the Nearby sheet uses the existing search results. Tapping a recommendation centers and selects its map marker, zooming in if needed. Unselected markers are drawn from top to bottom as personal scans and mixed stacks, shared scans and friend-only stacks, Wishlist pins, then Nearby pins. Matching Nearby recommendations select the existing visible scan or Wishlist pin. Every selected monument uses the default map pin above the other markers. Wishlist markers use the regular Explore monument artwork and coordinates stored with the entry or available in existing Explore data. The Wishlist filter reuses matching personal and shared scan markers, including their stacks and guide actions. Entries with no matching scan use the regular Explore monument artwork.

With location permission, Explore recommends landmarks from [Wikidata](https://www.wikidata.org/). The Nearby sheet shows the search radius and distances and highlights friend scans, direct shares, Wishlist entries, favourites and collected monuments using the existing map matches.

Data flow:

1. `ExploreViewModel` follows the user's position (`LocationProvider.locationUpdates()`, balanced power accuracy, about every 30 seconds or 100 m) while the Explore UI observes `nearbyLandmarks` and location permission is granted.
2. It sends the latest position to a `NearbyLandmarkRepository` after any in-flight search finishes. `CachingNearbyLandmarkRepository` reuses the last search while the user is within 500 m of it and it is less than 15 minutes old, and runs one request at a time. The sheet's refresh action bypasses that cache and retains the last results while the request runs or if it fails.
3. `WikidataNearbyLandmarkRepository` sends a SPARQL query to the Wikidata Query Service v2 (`https://query-next.wikidata.org/sparql`) for at most 40 landmarks within 2 km, ranked by number of Wikipedia articles, and returns their Wikidata ID, name, position and short description.

These limits are tunable in `NearbySearchPolicy`. The ViewModel depends on the repository interface for Nearby searches. These searches use Wikidata, while friend and Wishlist pins use Firestore-backed repositories.

**Data sent to Wikimedia:** each search sends the Wikimedia Foundation, which runs the Wikidata Query Service, the user's position rounded to 3 decimal places (about 110 m), the device language, and a User-Agent naming the app and its version. The exact position, the user's account and any ROAM data are never sent. Wikidata content is public domain (CC0).

---

## Data Storage

Cloud Firestore stores application data such as:

- User profiles
- Saved monuments
- Friendships, follows, and blocks
- Sharing settings and Wishlist entries
- XP, achievements, and leaderboard data

### Images

Saved monument photographs are stored as compressed binary data using Firestore's native `bytes` type.

Before storage, photographs are resized to at most **1024 px on their longest side** and compressed as JPEG images.

Each photograph is stored in the same document as its saved guide. The app checks the estimated document size against Firestore's 1 MiB limit before saving.

---

## Authentication and Privacy

Authentication is handled through Firebase Authentication.

Roam supports Google Sign-In and email/password registration and sign-in, including password reset.

Firestore Security Rules are used to isolate user data. Private collections must only be accessible to their respective owners unless the user explicitly shares a discovery.

Roam follows the following privacy principles:

- Collections are private by default.
- Sharing is opt-in.
- Location permission is optional.
- Monument scanning still works when location permission is denied.
- Authorized recipients can access saved coordinates on a guide the owner shares.
- Nearby landmark searches send an approximate position (about 110 m), the device language, and the app User-Agent to Wikidata.

---

## Sensors

Roam makes use of smartphone sensors to improve the discovery experience.

### Camera

The camera is the primary sensor used by Roam. A photograph of a monument or landmark provides the main input for AI-based identification. A gallery photo can be used in the same discovery flow.

### Location

With the user's permission, Roam can use device location for a camera scan. For gallery scans, Roam uses the photo's location metadata when available.

Location information can:

- Improve monument identification
- Help distinguish visually similar landmarks
- Be associated with saved discoveries
- Find real-world landmarks around the user on Explore

Location access is optional, and the core scanning flow remains available when permission is denied.

---

## Project Management

Development is organized using Scrum.

Our GitHub Project contains:

- **Product Backlog** — initial user stories and future functionality
- **Sprint Backlog** — tasks selected for the current Sprint
- **In Development** — tasks currently being implemented
- **In Review** — tasks awaiting or undergoing code review
- **Done in S1–S10** — completed tasks organized by Sprint

User stories are grouped into the following epics:

- Monument Discovery
- Collection
- Authentication
- Profile & Personalization
- Social
- Offline Experience

---

## Design

The user interface and user experience are designed collaboratively in Figma.

**Figma:** [Roam M3 design](https://www.figma.com/design/hfE493MAlBTSFL3CnFf2ya/Roam-M3) · [Project folder](https://www.figma.com/folder_invite/redeem/r9O7AdzImdYfddSM6y36iI)

---

## Getting Started

### Prerequisites

Before building Roam, make sure you have:

- Android Studio with Android SDK Platform 37 and, for emulator testing, Android Emulator and Platform-Tools (`adb`).
- JDK 17 for Gradle, as in CI. The project uses the checked-in Gradle wrapper.
- An Android device or emulator running Android 10 (API 29) or newer. Use a Google APIs emulator image for Google Play services.
- Access to the project's Firebase configuration and a Maps SDK for Android API key.
- For Firebase emulator tests, install the Firebase CLI and use JDK 21 for the Firestore emulator, as in CI. The Cloud Functions tests also use Node.js 22.

### Clone the Repository

```bash
git clone https://github.com/ROAM-SWENT/roam-android.git
cd roam-android
```

### Configure Firebase and Maps

1. Obtain `google-services.json` for the Firebase Android app `com.github.roamswent.roam` and place it in `app/`.
2. In the repository root, add `MAPS_API_KEY=<your Maps SDK for Android key>` to `local.properties`. Enable Maps SDK for Android in the key's Google Cloud project. Android Studio normally sets the SDK path in the same file. Keep both local configuration files out of Git.
3. If you are using your own Firebase project, register the Android app, enable Google and Email/Password in Authentication, create a Firestore database, and enable Firebase AI Logic with the Gemini Developer API backend. Register the debug signing fingerprints (available from `./gradlew signingReport`) for Google Sign-In and App Check, and download the updated `google-services.json`. Roam uses the shared debug keystore in `app/`.
4. For a separate Firebase project, sign in with the Firebase CLI and deploy the repository's Firestore rules and indexes. Deploy Cloud Functions to enable notifications, account deletion, XP, and achievements. The CLI account needs deployment access to that project. Run these commands from the repository root, replacing `YOUR_FIREBASE_PROJECT_ID` with your development project's ID.

```bash
firebase login
firebase deploy --only firestore --project YOUR_FIREBASE_PROJECT_ID
npm --prefix functions ci
firebase deploy --only functions --project YOUR_FIREBASE_PROJECT_ID
```

### Build the Project

```bash
./gradlew assembleDebug
```

On Windows, use `gradlew.bat` (from PowerShell, `.\gradlew.bat`) in place of `./gradlew`. Open the project in Android Studio, select the `app` run configuration, and run on a compatible emulator or device. To use live Gemini scans on an emulator, register its App Check debug token as described below.

### Run Checks

Before submitting a pull request, run:

```bash
./gradlew check
./gradlew ktfmtCheck
```

The debug JVM suite in `app/src/test/` uses JUnit for unit tests and Robolectric for Android and Compose UI tests. Run it on its own with `./gradlew testDebugUnitTest`. Run Android lint separately with `./gradlew lintDebug`.

Instrumented tests in `app/src/androidTest/` cover Compose UI and end-to-end journeys, device camera behavior, and Firebase repository integration. Start the Firebase emulators from the repository root with JDK 21:

```bash
firebase emulators:start --project demo-roam-rules --only auth,firestore
```

Boot an Android emulator with an emulated back camera (CI uses a Pixel 6 profile with a Google APIs API 34 image). In a separate terminal, forward the emulator ports and run the tests:

```bash
adb reverse tcp:9099 tcp:9099
adb reverse tcp:8080 tcp:8080
./gradlew connectedDebugAndroidTest
```

Run `./gradlew jacocoTestReport` after the unit tests and, for combined coverage, the instrumented tests. The JaCoCo task uses existing test results and writes HTML and XML reports to `app/build/reports/jacoco/jacocoTestReport/`.

With the Firebase emulators from the Android test run stopped, run the Firestore rules and Cloud Functions suites from the repository root:

```bash
firebase emulators:exec --project demo-roam-rules --only auth,firestore "node firebase/firestore/test-rules.mjs"
npm --prefix functions ci
npm --prefix functions test
npm --prefix functions run test:integration
```

### Firebase App Check in Debug Builds

Gemini calls are protected by Firebase App Check. Debug builds choose the App Check provider at runtime:

- **Real device**: Play Integrity. Testers using the project's configured debug APK can use the device provider without registering a debug token.
- **Emulator**: the App Check debug provider, because emulators cannot pass Play Integrity. Each emulator needs its debug token registered once. Until then, the monument scan fails with "The service is busy".

To register your emulator's debug token:

1. Run a debug build on the emulator once.
2. In Logcat, filter on `DebugAppCheckProvider` with the log level set to **Debug** (the token is logged at debug level), and copy the token from the line `Firebase App Check debug token: <token>`. From a terminal: `adb logcat -d | grep "App Check debug token"`.
3. In the [Firebase console](https://console.firebase.google.com/), open the project, then **App Check** → **Apps**, open the menu (⋮) of the Android app, and choose **Manage debug tokens**.
4. Click **Add debug token**, give it a name that identifies you and the emulator (for example `alice-medium-phone`), paste the token, and save. Alternatively, run the `firebase appcheck:debugtokens:create ...` command printed in the same Logcat block.
5. Restart the app.

The token stays valid until you wipe the emulator's data or uninstall the app; a new one is then generated and must be registered again. **Never commit a debug token**: anyone holding it can call the backend as the app. Delete tokens you no longer use from the same screen.

---

## Development Workflow

Development is performed through feature branches and pull requests. Existing branches commonly use `feature/` or `feat/` for features and `fix/` for fixes, often with an issue number and a short description.

Direct pushes to `main` are not allowed. Changes must be reviewed before being merged, and required CI checks must pass.

Keep each PR focused and use Conventional Commits with a lowercase, imperative subject of at most 50 characters, such as `feat: add photo capture`. Include unit tests for new code and run the checks above, including instrumented tests for covered features.

Follow the Kotlin formatting and MVVM conventions in [`AGENTS.md`](./AGENTS.md). For UI changes, match the approved Roam M3 design, link the frame in the PR description, and verify English and French in both light and dark mode.

Team processes and project decisions are documented in the repository Wiki.

---

## Continuous Integration

The repository uses GitHub Actions for continuous integration.

CI checks Kotlin formatting and Android lint, builds the debug APK, and runs JVM, instrumented, Firestore rules, and Cloud Functions tests. It generates JaCoCo coverage and publishes a rolling `latest-main` debug APK after successful builds on `main`.

Code quality is additionally monitored using SonarCloud.

---

## Team

Roam is developed by a team of seven students as part of the **Software Enterprise (SwEnt)** course at EPFL.

| Team Member | GitHub |
|---|---|
| Valentin | @vwalendy |
| Augustin | @augustin168 |
| Florian | @FlorianSchreiber |
| Ermias Berhe | @ErmiasBRH |
| Hao Tuan Nguyen | @swyker |
| Alex | @Alex-epfl |
| Aurélien |  |

---

## Acknowledgements

This project is developed as part of the EPFL Software Enterprise course with guidance from the SwEnt teaching and coaching staff.
