# AGENTS.md

Durable rules for any AI agent working in this repository. Read this before
acting. Writing them down also helps the human team agree on how we build.

## The app

Roam (`com.github.roamswent.roam`), a Kotlin/Android tourist-guide app built
on an **MVVM** architecture and based on the SwEnt bootcamp B3 solution.

- `model/` holds the data and repositories (Firestore, Location, ...).
- `ui/` holds the screens and their **ViewModels**.
- `data/` and `repository/` hold platform/device plumbing: captured
  images (`CapturedImageManager`), location sources (`ScanLocationSource`),
  capture senders (`CaptureSender`).
- `resources/C.kt` holds the centralized Compose **test tags**.
- `firebase/firestore/` holds the Firestore security rules, indexes, and
  the emulator rule tests (`test-rules.mjs`).
- `functions/` holds the TypeScript Firebase Cloud Functions and their
  unit and emulator integration tests (`functions/test/`).

## Architecture rules

- Keep the **MVVM** separation. **ViewModels never import Firebase** or a
  repository implementation; they depend on repository interfaces. Firebase
  lives only in the `model/` repositories.
- The boundary cuts both ways: **business and domain logic** (permission
  checks, filtering domain state, error mapping) belongs in ViewModels or
  `model/`, not inside Composables.
- Keep `MainActivity` **lean**: navigation graphs, route composables and
  feature components live in `ui/navigation/` and the feature packages,
  not in the activity.
- Trace async operations in ViewModels so loading/busy/error flags are
  cleared on **every exit path** (success, failure, cancellation, context
  switch), and distinguish a failed load from genuinely empty data.
- Network, auth and I/O failure paths must surface **actionable
  user-facing feedback** (snackbars, dialogs or inline error states);
  never fail silently.
- Do not edit generated code.

## Repository and Firebase conventions

- Define repository **interfaces in `model/<feature>/`** (e.g.
  `FriendRepository`, `SavedGuideRepository`, `PublicProfileRepository`)
  with their Firebase implementations alongside them (`Firestore*`,
  `*RepositoryFirebase`), obtaining Firestore via
  `FirestoreInstanceProvider`.
- Whenever a feature enforces privacy, permissions or access control,
  enforce it in `firebase/firestore/firestore.rules` (and/or Cloud
  Functions in `functions/src/`) **as well as** in client code, backed by
  automated emulator/rule tests. Validate client-supplied IDs and payloads
  server-side; never rely on client-only checks.
- Keep documents under Firestore's size limit: store monument photos
  separately from metadata (see `GuideDocumentSize.kt`), and avoid N+1
  per-item Firestore/network loops inside collection iterations where
  batching is possible.
- Never commit `local.properties`, `app/google-services.json` or Firebase
  App Check debug tokens.

## Text and typography rules

- **No user-facing string is hardcoded in Kotlin.** Every text a user can
  see comes from `app/src/main/res/values/strings.xml` via
  `stringResource(R.string.xxx)`. `HardcodedUiStringGuardTest` fails the
  build on any new string literal in production UI code. The only
  exemption is the Google "G" brand mark.
- **No font size is hardcoded outside `ui/theme/Type.kt`.** `Type.kt` is
  the single source of sizes: use
  `style = MaterialTheme.typography.<slot>` instead of `fontSize = X.sp`.
  `HardcodedFontSizeGuardTest` fails the build on any new `fontSize` /
  `lineHeight` sp literal in production UI code. The dock label tokens
  (`DockLabelFontSize`, `DockLabelMinFontSize`) also live in `Type.kt`.
- **Dock labels do not scale with the system font setting** (locked via
  `fontScale = 1f`, the Material navigation-bar pattern); everything else
  in the app scales and layouts must use `heightIn(min = ...)` rather
  than fixed `height(...)` when a container holds text.
- Adding text or sizes for new features: extend `strings.xml` or the
  typography scale, never the call site.
- **Test tags (`resources/C.kt`):** declare Compose `testTag` constants
  in `resources/C.kt`. Treat `C.kt` and `strings.xml` as **append-only**
  where possible to reduce merge conflicts, and attach every newly
  declared tag to a real UI node in the same PR.
- **Compose performance:** do not filter, sort or do heavy computation on
  collections directly inside a Composable body on every recomposition;
  remember or hoist the result.

## Color rules

- **No color is hardcoded outside `ui/theme/Color.kt`.** Every screen
  must look right in light and dark mode. Never write `Color.White`,
  `Color.Black` or `Color(0xFF...)` at a call site: a white card or a
  white button over a photo stays white in dark mode, and dark-green
  text or icons vanish on a dark background.
- Use `MaterialTheme.colorScheme.<role>` or a theme-aware color from
  `Color.kt` (`MaterialTheme.screenBackground`, `cardContainer`,
  `photoButtonContainer`, `accentIcon`, `secondaryText`,
  `accentContainer`, ...). The light-only tokens in `Color.kt`
  (`ScreenBackground`, `HomeAccentGreen`, `LoadingTextPrimary`, ...) must
  never be used alone at a call site.
- Buttons and cards drawn over a photo (home, favourite, delete) use
  `photoButtonContainer` with `accentIcon`, so they match each other.
- The only fixed colors are named tokens in `Color.kt` for content whose
  background never changes with the theme: `OnBrand` on a brand-color
  button, `CameraOverlayScrim` / `CameraOverlayContent` over the camera
  feed, and the `GoogleBrandBlue` brand mark.
- A new color need: add a theme-aware color to `Color.kt` that picks a
  light value and a dark `colorScheme` role, then use it.
- `HardcodedColorGuardTest` fails the build on any raw color literal in
  production UI code outside `ui/theme/`. It has no allowlist.
- Check every UI change in both themes before submitting.

## Design rules

These rules are strict. A UI change that breaks one is not done, even if
`./gradlew check` is green.

### Figma first, code second

- The source of truth for every screen and component is the **Roam M3**
  Figma file:
  <https://www.figma.com/design/hfE493MAlBTSFL3CnFf2ya/Roam-M3>.
  Match its layout, spacing, colors, shapes and text styles.
- **If a page, section, dialog or element has no Figma design, you must
  draft one in Roam M3 first**, built from the existing Roam M3
  components and styles, in both light and dark mode.
- **Do not write any UI code for it until the author of the task has
  approved the draft.** Link the approved frame in the PR description.
  No approval, no implementation.
- If the code and Figma disagree, Figma wins. If Figma looks wrong, raise
  it with the author; do not silently diverge.

### Color palette

- Use only the Roam palette: `MaterialTheme.colorScheme.<role>` or the
  theme-aware colors in `ui/theme/Color.kt` (see *Color rules* above).
  No new color appears in the app unless it is in Figma and in
  `Color.kt`.
- Green (`accentIcon`, `HomeAccentGreen` via its theme-aware wrappers) is
  the brand accent; teal (`linkText`) is for links and "granted" status; red (`destructiveContainer`, error roles) is only
  for destructive actions and errors.

### Text size

- Text sizes come only from `MaterialTheme.typography` (`ui/theme/Type.kt`,
  see *Text and typography rules* above). Use the slot Figma names; never
  approximate with a nearby slot or a `fontSize`.
- Same role, same style everywhere: screen titles, section headers, card
  titles, body text and captions use the same slot on every screen.

### Buttons: shape and size

- Every tappable element has a touch target of **at least 48 x 48 dp**:
  `heightIn(min = 48.dp)` on buttons, never a fixed `height(...)`, so
  text can scale.
- Text buttons (`Button`, `FilledTonalButton`, `OutlinedButton`,
  `TextButton`) keep the Material 3 default fully rounded shape unless
  Figma specifies another shape. Do not invent per-screen corner radii.
- Icon buttons are circles (`CircleShape`). Over a photo they use
  `photoButtonContainer` with `accentIcon` (home, favourite, wishlist,
  delete), so they all look the same.
- One primary (filled) action per screen or dialog; secondary actions are
  tonal, outlined or text buttons. Destructive actions use the
  destructive colors and always ask for confirmation.
- Cards use one corner radius (16 dp) unless Figma says otherwise.

### Dark mode

- Every screen, dialog, sheet, empty state and preview works in **light
  and dark mode**. Add a `@Preview` for both themes for any new screen
  or component, and check both before submitting.

### French support

- Roam ships in **English and French**. Every new string in
  `values/strings.xml` gets its French translation in
  `values-fr/strings.xml` in the same PR. No English fallback in French.
- Layouts must fit the longer French text: no clipped or overlapping
  labels. Check every new UI in French as well as English.

### No blank pages or sections

- No screen, tab or section is ever blank. Each one has a designed
  **loading** state, **empty** state and **error** state (with a retry
  where it makes sense), as well as its content state.
- Never ship a placeholder, a "coming soon" text or an empty container.
  If a section has nothing to show, show its empty state or hide the
  section.

### Uniform screens

- Screens of the same kind look and behave the same. Reuse the existing
  pattern instead of making a new one.
- Reference pattern: the **Favourites and Wishlist** tabs of the
  collection (`ui/collection/CollectionScreen.kt`) must look the same.
  Their empty states follow `FavoritesEmpty`: a 56 dp outlined icon, a
  bold `titleSmall` title, a centered `bodySmall` subtitle, the same
  spacing and the same colors; only the icon and the text change. Their
  lists use the same cards. Every new empty state, list and card follows
  the matching existing pattern the same way.
- Shared building blocks live in `ui/components/`. Use them; if two
  screens need the same new block, extract it there rather than copying
  it.

## Code quality and documentation

- **SonarCloud gates (coverage & duplication):** CI runs JaCoCo and
  SonarCloud (`./gradlew jacocoTestReport`). Avoid copy-pasted boilerplate
  or repeated inline wrappers across Routes/ViewModels; extract small,
  unit-testable helpers instead, and break down deeply nested monolithic
  functions.
- **KDoc on public APIs:** add concise KDoc (purpose plus `@param` /
  `@return` where non-obvious) on new public classes, interfaces,
  functions and Composables, and keep existing comments accurate when
  modifying code.
- **Typed domain models:** prefer enums, sealed types, data classes and
  shared constants over repeated raw strings or functions taking many
  same-type positional primitives.

## Definition of done

- The feature works and matches its acceptance criteria.
- UI changes follow the *Design rules*: they match an approved Roam M3
  Figma frame (linked in the PR), work in light and dark mode, and are
  translated into French.
- **All new code comes with unit tests.**
- Formatting: run `./gradlew ktfmtFormat` to format and make
  `./gradlew ktfmtCheck` pass before submitting.
- `./gradlew check` is green (unit tests + lint) and
  `./gradlew jacocoTestReport` produces coverage, before you submit.
- When touching `firebase/firestore/`, also pass the Firestore security
  rule tests:
  `firebase emulators:exec --project demo-roam-rules --only auth,firestore "node firebase/firestore/test-rules.mjs"`.
- When touching `functions/`, also pass `cd functions && npm test`
  (unit tests) and `cd functions && npm run test:integration` (emulator
  integration tests).
- Features covered by instrumented tests (under `androidTest/`, e.g. the
  Firestore repository) must also pass `./gradlew
  connectedDebugAndroidTest`, with an Android emulator and the Firebase
  emulator (`firebase emulators:start --only auth,firestore`) running.

### Test quality

- Test **edge cases and failure paths** (empty/blank inputs, boundary
  values, network drops, invalid states), not just happy paths.
- Assert observable behavior **after** the action under test; avoid
  assertionless tests or vacuous negative tests that still pass if the
  guard is removed.
- Diagnose flaky tests before widening timeouts.
- **E2E scope:** author new full-journey E2E suites as dedicated tasks;
  in regular feature PRs, only update existing E2E tests (e.g.
  `UserJourneyEndToEndTest`) when the PR alters an existing flow.

## How to work

- Make one **bounded, reviewable** change per PR. If it sprawls across
  unrelated files, split it. If a requested task sprawls across unrelated
  files or concerns, **flag the scope issue and propose splitting it**
  before implementing.
- Read the failing tests carefully and iterate until `./gradlew check`
  passes.
- Stage only the files you changed; never `git add .` or `git add -A` (it
  can pull in local config like `local.properties` or
  `google-services.json`).
- Commit with a conventional-commit type, imperative subject of at most 50
  characters, description in lowercase (e.g. `feat: add photo capture`).
  Add a body wrapped at 72 characters when the subject is not enough.
- **Acknowledge your contributors** at the top of the file: credit the AI
  that wrote it with a `Co-authored-by` line naming the agent's **real
  model/tool name and vendor noreply email** (never a placeholder), both
  in commit trailers and top-of-file headers. An AI agent is a
  contributor, so credit it.
- **Scope & seams:** when touching a boundary with another feature, add
  clean seams (interfaces, constants) rather than implementing adjacent
  features.
- **Issue linking & screenshots:** When opening a PR, link it to its
  tracked issue (`Closes #<id>`) and attach screenshots for UI changes
  in the PR description (never commit screenshots to the repo).
- **Verify before pushing:** run the relevant checks on the final commit
  before pushing.

## Your role

You provide the goal, the context, the acceptance criteria and the
permissions. The agent plans, acts and observes. **You review the diff, and
you own every line you submit.** "The agent wrote it" is not a defence.