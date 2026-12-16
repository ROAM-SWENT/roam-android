// Co-authored-by: GPT-6 Codex <codex@users.noreply.openai.com>
// Co-authored-by: Codex <codex@openai.com>
// Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
// Co-authored-by: Mistral Vibe <vibe@mistral.ai>
// Co-authored-by: Gemini 4 Neon <noreply@google.com>
package com.github.roamswent.roam.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp

val Purple80 = Color(0xFFD0BCFF)
val PurpleGrey80 = Color(0xFFCCC2DC)
val Pink80 = Color(0xFFEFB8C8)

val Purple40 = Color(0xFF6650a4)
val PurpleGrey40 = Color(0xFF625b71)
val Pink40 = Color(0xFF7D5260)

val ScanTeal = Color(0xFF2A9D8F)
val HomeActiveTab = Color(0xFF1B433E)
val HomeInactiveTab = Color(0xFF6E7673)
val ScreenBackground = Color(0xFFF2F4F3)
val DockOutline = Color(0xFFDDE3E0)
val DockBarBackground = Color.White
val DockScanIcon = Color.White
val ShutterHalo = Color(0x99000000)
val ShutterWhite = Color.White
val CameraCaptureOverlay = Color.Black.copy(alpha = 0.35f)
val LoadingTextPrimary = Color(0xFF1B2B27)
val LoadingTextSecondary = Color(0xFF6B7773)
val LoadingProgressAccent = Color(0xFF3FA08A)
val LoadingProgressTrack = Color(0xFFDDE3E0)
val LoadingErrorText = Color(0xFFB3261E)
val HomeTextPrimary = Color(0xFF181D1B)
val HomeTextSecondary = Color(0xFF6E7673)
val HomeAccentGreen = Color(0xFF1B433E)
val CollectionPlaceholder = Color(0xFFD5DDD9)
val CollectionPlaceholderIcon = Color(0xFF8A9A94)
val OfflineNoticeBackground = Color(0xFFFFE9E6)
val OfflineNoticeContent = Color(0xFF7A271A)
val MonumentShareUnavailableIcon = Color(0xFFE53935)
val MonumentShareUnavailableTitle = Color(0xFF2D2422)
val MonumentShareUnavailableText = Color(0xFF6B625F)
val SignOutContainer = Color(0xFFFFF1F0)
val SignOutContent = Color(0xFFDB4038)
val ShowcaseCountContainerLight = Color(0xFFCADFCC)
val ActivityLevelNoneLight = Color(0xFFE3E9E6)
val ActivityLevelOneLight = Color(0xFFBFDFCC)
val ActivityLevelTwoLight = Color(0xFF86C5A6)
val ActivityLevelThreeLight = LoadingProgressAccent
val ActivityLevelFourOrMoreLight = HomeAccentGreen
/** Light-only colors of the offline Explore base map; use the theme-aware ones below. */
val OfflineMapWaterLight = Color(0xFFCFE3E6)
val OfflineMapLandLight = Color(0xFFF7F8F6)
val OfflineMapBorderLight = Color(0xFFB7C2BE)

/** Content on a brand-color container ([HomeAccentGreen], [ScanTeal]), in both themes. */
val OnBrand = Color.White

/** Brand background for wishlist avatar initials and overflow text in both themes. */
internal val WishlistAvatarBrand = HomeAccentGreen
/** Google "G" brand mark: the brand color does not change with the theme. */
val GoogleBrandBlue = Color(0xFF4285F4)
/** Path color of a vector icon; the icon is always tinted where it is drawn. */
val IconPathColor = Color.Black

/*
 * Over the camera feed or a full-screen photo the background is the image itself, not a theme
 * surface, so these stay the same in both themes.
 */
val CameraOverlayScrim = Color.Black.copy(alpha = 0.45f)
val PhotoDimOverlay = Color.Black.copy(alpha = 0.32f)
val CameraOverlayContent = Color.White

/*
 * Theme-aware colors for the app's own light palette. Each one resolves to the light brand color
 * in light mode and to a color scheme role in dark mode, so screens never pick a light-only color.
 */

/** Background behind a full screen. */
val MaterialTheme.screenBackground: Color
  @Composable get() = if (isDark) colorScheme.background else ScreenBackground

/** Fill behind the placeholder glyph of a saved monument marker. */
val MaterialTheme.monumentMarkerBody: Color
  @Composable get() = if (isDark) colorScheme.surfaceVariant else Color(0xFFE5E9E7)

/** Border around a monument marker's circular photo thumbnail. */
val MaterialTheme.monumentMarkerBorder: Color
  @Composable get() = if (isDark) colorScheme.outline else Color.White

/** Container of a card floating over a screen or a map. */
val MaterialTheme.cardContainer: Color
  @Composable get() = if (isDark) colorScheme.surfaceVariant else Color.White

/**
 * Fill behind a monument photo that is missing, loading or broken. In dark mode it stays distinct
 * from both the screen background and a [cardContainer], so an empty photo never blends in.
 */
val MaterialTheme.photoPlaceholder: Color
  @Composable get() = if (isDark) colorScheme.surfaceContainerHigh else CollectionPlaceholder

/** Surface of the guide sheet over the monument photo. */
val MaterialTheme.guidePanel: Color
  @Composable get() = if (isDark) colorScheme.surface else Color(0xFFF5F7F3)

/** Headings on the guide sheet. */
val MaterialTheme.guideHeading: Color
  @Composable get() = if (isDark) colorScheme.onSurface else Color(0xFF172D29)

/** Body text on the guide sheet and inside its callouts. */
val MaterialTheme.guideText: Color
  @Composable get() = if (isDark) colorScheme.onSurfaceVariant else Color(0xFF3F544E)

/** Soft container for guide callouts, readable in both themes. */
val MaterialTheme.guideCalloutContainer: Color
  @Composable get() = if (isDark) colorScheme.surfaceVariant else Color(0xFFE5EFE6)

/** Soft green container for an empty-state icon or a tonal button. */
val MaterialTheme.softAccentContainer: Color
  @Composable get() = if (isDark) colorScheme.surfaceVariant else Color(0xFFE5EFE6)

/** Lighter green eyebrow in light mode; the subtitle accent in dark mode. */
val MaterialTheme.guideEyebrow: Color
  @Composable get() = if (isDark) MaterialTheme.accentIcon else Color(0xFF347568)

/** Match colors distinguish scores below 50%, below 80%, and 80% or more. */
@Composable
fun MaterialTheme.guideMatchAccent(percent: Int): Color {
  val accent =
      when {
        percent < 50 -> Color(0xFFAA322B)
        percent < 80 -> Color(0xFF944C09)
        else -> Color(0xFF246746)
      }
  return if (isDark) lerp(accent, colorScheme.onSurface, 0.55f) else accent
}

/** Translucent circle behind an icon button drawn over a photo. */
val MaterialTheme.photoButtonContainer: Color
  @Composable
  get() = (if (isDark) colorScheme.surface else Color.White).copy(alpha = PHOTO_BUTTON_ALPHA)

/** Accent tint for icons drawn on a surface or on [photoButtonContainer]. */
val MaterialTheme.accentIcon: Color
  @Composable get() = if (isDark) LoadingProgressAccent else HomeAccentGreen

/** Tint of a "granted" status icon, such as a permission row in Settings. */
val MaterialTheme.permissionGranted: Color
  @Composable get() = if (isDark) LoadingProgressAccent else ScanTeal

/** Teal text of a clickable link on a card surface. */
val MaterialTheme.linkText: Color
  @Composable get() = if (isDark) LoadingProgressAccent else ScanTeal

/** The teal outline and glyph on a Nearby marker. */
val MaterialTheme.nearbyMarkerAccent: Color
  @Composable get() = if (isDark) LoadingProgressAccent else ScanTeal

/** A grey Nearby marker background in dark mode and the regular surface in light mode. */
val MaterialTheme.nearbyMarkerContainer: Color
  @Composable get() = if (isDark) colorScheme.surfaceContainerHighest else colorScheme.surface

/** Secondary text on a surface, such as a hint or an empty-state message. */
val MaterialTheme.secondaryText: Color
  @Composable get() = if (isDark) colorScheme.onSurfaceVariant else HomeTextSecondary

/** Selected container in an accent color, such as a selected filter chip. */
val MaterialTheme.accentContainer: Color
  @Composable get() = if (isDark) colorScheme.primary else HomeAccentGreen

/** Content on [accentContainer]. */
val MaterialTheme.onAccentContainer: Color
  @Composable get() = if (isDark) colorScheme.onPrimary else OnBrand

/** Background of the offline notice card. */
val MaterialTheme.offlineNoticeContainer: Color
  @Composable get() = if (isDark) colorScheme.surfaceVariant else OfflineNoticeBackground

/** Content of the offline notice card. */
val MaterialTheme.offlineNoticeContent: Color
  @Composable get() = if (isDark) colorScheme.onSurfaceVariant else OfflineNoticeContent

/** Icon color for the monument sharing unavailable callout. */
val MaterialTheme.monumentShareUnavailableIcon: Color
  @Composable get() = if (isDark) colorScheme.error else MonumentShareUnavailableIcon

/** Title color for the monument sharing unavailable callout. */
val MaterialTheme.monumentShareUnavailableTitle: Color
  @Composable get() = if (isDark) colorScheme.onSurface else MonumentShareUnavailableTitle

/** Body color for the monument sharing unavailable callout. */
val MaterialTheme.monumentShareUnavailableText: Color
  @Composable get() = if (isDark) colorScheme.onSurfaceVariant else MonumentShareUnavailableText

/** Sea of the offline Explore base map, drawn when the map tiles cannot load. */
val MaterialTheme.offlineMapWater: Color
  @Composable get() = if (isDark) colorScheme.background else OfflineMapWaterLight

/** Land of the offline Explore base map. */
val MaterialTheme.offlineMapLand: Color
  @Composable get() = if (isDark) colorScheme.surfaceVariant else OfflineMapLandLight

/** Country borders of the offline Explore base map. */
val MaterialTheme.offlineMapBorder: Color
  @Composable get() = if (isDark) colorScheme.outline else OfflineMapBorderLight

/** Container of a destructive action button, such as sign out. */
val MaterialTheme.destructiveContainer: Color
  @Composable get() = if (isDark) colorScheme.surfaceVariant else SignOutContainer

/** Content of a destructive action button. */
val MaterialTheme.destructiveContent: Color
  @Composable get() = if (isDark) colorScheme.error else SignOutContent

/** Light-green pill behind the showcase selection count. */
val MaterialTheme.showcaseCountContainer: Color
  @Composable get() = if (isDark) colorScheme.surfaceVariant else ShowcaseCountContainerLight

/** Track container behind the Profile screen's pill-inside-pill tab switcher. */
val MaterialTheme.profileTabTrackContainer: Color
  @Composable get() = if (isDark) colorScheme.surfaceContainerLow else Color(0xFFE5EFE6)

/** Active pill container for the selected Profile tab. */
val MaterialTheme.profileTabActiveContainer: Color
  @Composable get() = HomeAccentGreen

/** Label color for the selected Profile tab. */
val MaterialTheme.profileTabActiveContent: Color
  @Composable get() = OnBrand

/** Label color for an unselected Profile tab. */
val MaterialTheme.profileTabInactiveContent: Color
  @Composable get() = if (isDark) colorScheme.onSurfaceVariant else HomeAccentGreen

private const val PHOTO_BUTTON_ALPHA = 0.85f

/** Warm orange confetti of the scan reward celebration. */
val ConfettiWarm = Color(0xFFD98A3D)

/**
 * Confetti colors of the scan reward. They are drawn over the dimmed monument photo, whose
 * [CameraOverlayScrim] does not change with the theme, so the same brand colors work in both.
 */
val CelebrationConfettiColors: List<Color> =
    listOf(LoadingProgressAccent, ScanTeal, ConfettiWarm, ActivityLevelTwoLight)

/** Part of an XP bar already earned before the latest gain. */
val MaterialTheme.xpProgressBefore: Color
  @Composable get() = accentContainer

/** Part of an XP bar earned by the latest gain, filled by the animation. */
val MaterialTheme.xpProgressGained: Color
  @Composable get() = LoadingProgressAccent

/** Track of an XP bar drawn on a [cardContainer]; distinct from the card in both themes. */
val MaterialTheme.xpProgressTrack: Color
  @Composable get() = if (isDark) colorScheme.surface else LoadingProgressTrack

/** Container of the "+XP" chip on a [cardContainer]. */
val MaterialTheme.xpChipContainer: Color
  @Composable get() = if (isDark) colorScheme.surface else Color(0xFFE5EFE6)

/** Content of the "+XP" chip. */
val MaterialTheme.xpChipContent: Color
  @Composable get() = if (isDark) colorScheme.primary else HomeAccentGreen

/** Fill color of an achievement progress bar indicator. */
val MaterialTheme.achievementProgressIndicator: Color
  @Composable get() = LoadingProgressAccent

/** Track color behind an achievement progress bar indicator. */
val MaterialTheme.achievementProgressTrack: Color
  @Composable get() = if (isDark) colorScheme.surfaceVariant else LoadingProgressTrack

/** Container color of an unlocked achievement circular icon badge. */
val MaterialTheme.achievementUnlockedBadgeContainer: Color
  @Composable get() = HomeAccentGreen

/** Icon tint drawn inside an unlocked achievement circular badge. */
val MaterialTheme.achievementUnlockedBadgeIcon: Color
  @Composable get() = OnBrand

/** Container color of a locked (in-progress) achievement circular icon badge. */
val MaterialTheme.achievementLockedBadgeContainer: Color
  @Composable get() = if (isDark) colorScheme.surfaceContainerHighest else ScreenBackground

/** Icon tint drawn inside a locked (in-progress) achievement circular badge. */
val MaterialTheme.achievementLockedBadgeIcon: Color
  @Composable get() = secondaryText

/**
 * Fill of a Profile activity graph cell for [intensity], from 0 (no scan) to 4 (four or more
 * scans); values outside that range are clamped. In dark mode the cells blend from the card color
 * towards the accent green, so a busier day is always brighter.
 */
@Composable
fun MaterialTheme.activityLevelColor(intensity: Int): Color {
  val level = intensity.coerceIn(0, ACTIVITY_LEVEL_COUNT - 1)
  if (!isDark) {
    return when (level) {
      0 -> ActivityLevelNoneLight
      1 -> ActivityLevelOneLight
      2 -> ActivityLevelTwoLight
      3 -> ActivityLevelThreeLight
      else -> ActivityLevelFourOrMoreLight
    }
  }
  val card = colorScheme.surfaceVariant
  return when (level) {
    0 -> lerp(card, colorScheme.onSurface, 0.12f)
    1 -> lerp(card, LoadingProgressAccent, 0.3f)
    2 -> lerp(card, LoadingProgressAccent, 0.55f)
    3 -> lerp(card, LoadingProgressAccent, 0.8f)
    else -> LoadingProgressAccent
  }
}

private const val ACTIVITY_LEVEL_COUNT = 5

/** Subtle divider color between achievement header and rows. */
val MaterialTheme.achievementDivider: Color
  @Composable get() = if (isDark) colorScheme.outlineVariant.copy(alpha = 0.5f) else DockOutline

/** Maintains teal contrast against the elevated dark Explore card. */
internal val MaterialTheme.nearbyStatusText: Color
  @Composable get() = if (isDark) lerp(accentIcon, colorScheme.onSurface, 0.5f) else guideEyebrow

/** Distinguishes Nearby badges and the retry action from the card surface in both themes. */
internal val MaterialTheme.nearbyBadgeContainer: Color
  @Composable get() = if (isDark) colorScheme.surfaceContainer else softAccentContainer
