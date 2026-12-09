// Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>

package com.github.roamswent.roam.ui.scan.reward

import android.provider.Settings
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.scaleIn
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.EmojiEvents
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.painter.ColorPainter
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.github.roamswent.roam.R
import com.github.roamswent.roam.model.achievement.AchievementCatalog
import com.github.roamswent.roam.model.achievement.AchievementDefinition
import com.github.roamswent.roam.model.achievement.AchievementProgress
import com.github.roamswent.roam.model.leaderboard.LeaderboardEntry
import com.github.roamswent.roam.model.xp.LeaderboardMove
import com.github.roamswent.roam.model.xp.LevelCalculator
import com.github.roamswent.roam.model.xp.ScanReward
import com.github.roamswent.roam.resources.C
import com.github.roamswent.roam.ui.components.ConfettiBurst
import com.github.roamswent.roam.ui.components.LeaderboardRow
import com.github.roamswent.roam.ui.components.XpChip
import com.github.roamswent.roam.ui.components.XpLevelCard
import com.github.roamswent.roam.ui.profile.AchievementSummaryRow
import com.github.roamswent.roam.ui.theme.CameraOverlayContent
import com.github.roamswent.roam.ui.theme.CameraOverlayScrim
import com.github.roamswent.roam.ui.theme.SampleAppTheme
import com.github.roamswent.roam.ui.theme.accentContainer
import com.github.roamswent.roam.ui.theme.accentIcon
import com.github.roamswent.roam.ui.theme.achievementUnlockedBadgeContainer
import com.github.roamswent.roam.ui.theme.achievementUnlockedBadgeIcon
import com.github.roamswent.roam.ui.theme.cardContainer
import com.github.roamswent.roam.ui.theme.guidePanel
import com.github.roamswent.roam.ui.theme.linkText
import com.github.roamswent.roam.ui.theme.onAccentContainer
import kotlinx.coroutines.Job
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * Celebrates what a scan of [monumentName] earned before its guide is shown: confetti over the
 * dimmed [image], the XP counting up, the level bar filling (and restarting on a level-up), the new
 * badges and, with friends, the user's row sliding up the leaderboard. Sections with nothing to
 * show are left out, so the sheet only takes the room it needs.
 *
 * The animation takes about three seconds; a tap anywhere skips to its end. [onContinue], shown at
 * the end, opens the guide. With system animations off, the end state is shown at once.
 */
@Composable
fun ScanRewardScreen(
    reward: ScanReward,
    monumentName: String,
    image: Painter,
    onContinue: () -> Unit,
    modifier: Modifier = Modifier,
    animate: Boolean = systemAnimationsEnabled(),
) {
  val timeline = remember(reward) { RewardTimeline(reward) }
  val haptics = LocalHapticFeedback.current
  val scope = rememberCoroutineScope()
  var timelineJob by remember { mutableStateOf<Job?>(null) }
  LaunchedEffect(timeline, animate) {
    if (animate) {
      timelineJob = launch {
        timeline.play { haptics.performHapticFeedback(HapticFeedbackType.LongPress) }
      }
    } else {
      timeline.snapToEnd()
    }
  }
  val skip = {
    if (!timeline.finished) {
      timelineJob?.cancel()
      scope.launch { timeline.snapToEnd() }
    }
    Unit
  }

  BoxWithConstraints(
      modifier =
          modifier
              .fillMaxSize()
              .background(MaterialTheme.guidePanel)

              // A plain tap handler, not clickable: it would merge the sections' semantics.
              .pointerInput(timeline) { detectTapGestures { skip() } }
              .semantics { testTag = C.Tag.scan_reward_screen }
  ) {
    val sheetMaxHeight = maxHeight * SHEET_MAX_FRACTION
    Image(
        painter = image,
        contentDescription = null,
        contentScale = ContentScale.Crop,
        modifier = Modifier.fillMaxSize(),
    )
    Box(Modifier.fillMaxSize().background(CameraOverlayScrim))
    Column(Modifier.fillMaxSize()) {
      Box(
          modifier = Modifier.fillMaxWidth().weight(1f).statusBarsPadding(),
          contentAlignment = Alignment.Center,
      ) {
        ConfettiBurst(progress = timeline.confetti.value, modifier = Modifier.fillMaxSize())
        RewardHero(reward, monumentName, timeline)
      }
      Surface(
          modifier = Modifier.fillMaxWidth().heightIn(max = sheetMaxHeight),
          shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
          color = MaterialTheme.guidePanel,
      ) {
        Column(
            modifier =
                Modifier.verticalScroll(rememberScrollState())
                    .navigationBarsPadding()
                    .padding(start = 24.dp, end = 24.dp, top = 20.dp, bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
          RewardLevelCard(reward, timeline)
          reward.newAchievements.forEachIndexed { index, achievement ->
            AnimatedVisibility(
                visible = timeline.badgesShown > index,
                enter =
                    fadeIn() +
                        scaleIn(spring(dampingRatio = Spring.DampingRatioMediumBouncy), 0.8f),
            ) {
              NewBadgeCard(achievement)
            }
          }
          reward.leaderboard?.let { move ->
            AnimatedVisibility(visible = timeline.leaderboardShown, enter = fadeIn()) {
              LeaderboardPreview(move, timeline.leaderboardMove.value)
            }
          }
          Box(Modifier.fillMaxWidth().heightIn(min = 52.dp).padding(top = 4.dp)) {
            if (timeline.finished) {
              Button(
                  onClick = onContinue,
                  modifier =
                      Modifier.fillMaxWidth()
                          .heightIn(min = 52.dp)
                          .graphicsLayer { alpha = timeline.continueAlpha.value }
                          .semantics { testTag = C.Tag.scan_reward_continue },
                  colors =
                      ButtonDefaults.buttonColors(
                          containerColor = MaterialTheme.accentContainer,
                          contentColor = MaterialTheme.onAccentContainer,
                      ),
              ) {
                Text(
                    text = stringResource(R.string.scan_reward_continue),
                    style = MaterialTheme.typography.bodyLarge,
                    fontWeight = FontWeight.SemiBold,
                )
              }
            }
          }
        }
      }
    }
  }
}

@Composable
private fun RewardHero(reward: ScanReward, monumentName: String, timeline: RewardTimeline) {
  Column(
      modifier =
          Modifier.padding(horizontal = 24.dp).graphicsLayer {
            scaleX = timeline.heroScale.value
            scaleY = timeline.heroScale.value
          },
      horizontalAlignment = Alignment.CenterHorizontally,
      verticalArrangement = Arrangement.spacedBy(4.dp),
  ) {
    Text(
        text = stringResource(R.string.scan_reward_monument_discovered, monumentName),
        style = MaterialTheme.typography.bodyLarge,
        fontWeight = FontWeight.SemiBold,
        color = CameraOverlayContent,
        textAlign = TextAlign.Center,
    )
    Text(
        text = stringResource(R.string.xp_gained, timeline.xpShown.value.toLong()),
        style = MaterialTheme.typography.displaySmall,
        fontWeight = FontWeight.Bold,
        color = CameraOverlayContent,
        modifier = Modifier.semantics { testTag = C.Tag.scan_reward_xp_gained },
    )
    Text(
        text = breakdown(reward),
        style = MaterialTheme.typography.labelMedium,
        color = CameraOverlayContent,
        textAlign = TextAlign.Center,
    )
  }
}

/** "+20 discovery · +100 badge", or the part there is, or "New monument discovered". */
@Composable
private fun breakdown(reward: ScanReward): String {
  val badges = reward.newAchievements.size
  val badgeXp = reward.xpGained - reward.discoveryXp
  val discovery =
      reward.discoveryXp
          .takeIf { it > 0 }
          ?.let { stringResource(R.string.scan_reward_breakdown_discovery, it) }
  val badgePart =
      badges
          .takeIf { it > 0 }
          ?.let { pluralStringResource(R.plurals.scan_reward_breakdown_badges, badges, badgeXp) }
  return when {
    discovery != null && badgePart != null ->
        stringResource(R.string.scan_reward_breakdown, discovery, badgePart)
    discovery != null -> discovery
    else -> badgePart.orEmpty()
  }
}

@Composable
private fun RewardLevelCard(reward: ScanReward, timeline: RewardTimeline) {
  val leveledUpShown = timeline.levelShown > reward.levelBefore
  val totalShown = reward.xpBefore + timeline.xpShown.value.toLong()
  XpLevelCard(
      level = timeline.levelShown,
      totalXp = totalShown,
      nextLevelXp = if (leveledUpShown) reward.nextLevelXp else nextThreshold(reward.levelBefore),
      xpToNextLevel =
          (if (leveledUpShown) reward.nextLevelXp else nextThreshold(reward.levelBefore)) -
              totalShown,
      progressBefore = if (leveledUpShown) 0f else reward.progressBefore,
      progressShown = timeline.bar.value,
      modifier = Modifier.semantics { testTag = C.Tag.scan_reward_level_card },
      chip = {
        if (leveledUpShown) {
          XpChip(
              text = stringResource(R.string.scan_reward_level_up),
              containerColor = MaterialTheme.accentContainer,
              contentColor = MaterialTheme.onAccentContainer,
              modifier =
                  Modifier.graphicsLayer {
                        scaleX = timeline.levelUpPulse.value
                        scaleY = timeline.levelUpPulse.value
                      }
                      .semantics { testTag = C.Tag.scan_reward_level_up },
          )
        } else {
          XpChip(text = stringResource(R.string.xp_gained, timeline.xpShown.value.toLong()))
        }
      },
  )
}

private fun nextThreshold(level: Int): Long = LevelCalculator.getRequiredXp(level + 1)

@Composable
private fun NewBadgeCard(achievement: AchievementDefinition) {
  Surface(
      modifier = Modifier.fillMaxWidth().semantics { testTag = C.Tag.scan_reward_badge },
      shape = RoundedCornerShape(16.dp),
      color = MaterialTheme.cardContainer,
  ) {
    Column(
        modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
      Text(
          text = stringResource(R.string.scan_reward_new_badge),
          style = MaterialTheme.typography.labelSmall,
          fontWeight = FontWeight.Bold,
          color = MaterialTheme.linkText,
      )
      AchievementSummaryRow(
          item =
              AchievementProgress(
                  definition = achievement,
                  currentCount = achievement.condition.targetCount,
                  unlockedAtMillis = 0L,
              ),
          badgeContainerColor = MaterialTheme.achievementUnlockedBadgeContainer,
          badgeIconTint = MaterialTheme.achievementUnlockedBadgeIcon,
      )
    }
  }
}

/**
 * The friends around the user, ranked as after the scan; at [moveProgress] 0 each row sits where it
 * was before the scan, and they slide to their new places as it reaches 1.
 */
@Composable
private fun LeaderboardPreview(move: LeaderboardMove, moveProgress: Float) {
  val window = remember(move) { move.window() }
  val beforeOrder =
      remember(move, window) {
        val beforeIndex = move.before.withIndex().associate { (index, entry) -> entry.uid to index }
        window.sortedBy { beforeIndex[it.uid] ?: Int.MAX_VALUE }.map { it.uid }
      }
  val beforeRanks = remember(move) { move.before.associate { it.uid to it.rank } }
  var rowPitch by remember { mutableIntStateOf(0) }
  Column(
      modifier = Modifier.fillMaxWidth().semantics { testTag = C.Tag.scan_reward_leaderboard },
      verticalArrangement = Arrangement.spacedBy(ROW_SPACING),
  ) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
      Icon(
          imageVector = Icons.Outlined.EmojiEvents,
          contentDescription = null,
          tint = MaterialTheme.accentIcon,
          modifier = Modifier.size(16.dp),
      )
      Text(
          text =
              pluralStringResource(
                  R.plurals.scan_reward_moved_up,
                  move.placesGained,
                  move.placesGained,
              ),
          style = MaterialTheme.typography.labelMedium,
          fontWeight = FontWeight.SemiBold,
          color = MaterialTheme.accentIcon,
      )
    }
    val spacingPx = with(LocalDensity.current) { ROW_SPACING.roundToPx() }
    window.forEachIndexed { afterIndex, entry ->
      val shift = (beforeOrder.indexOf(entry.uid) - afterIndex) * (rowPitch + spacingPx)
      val shown =
          if (moveProgress < 1f) entry.copy(rank = beforeRanks[entry.uid] ?: entry.rank) else entry
      LeaderboardRow(
          entry = shown,
          isCurrentUser = entry.uid == move.userUid,
          modifier =
              Modifier.onSizeChanged { rowPitch = it.height }
                  .graphicsLayer { translationY = shift * (1f - moveProgress) },
      )
    }
  }
}

/** The animated values of a [ScanRewardScreen], played by [play] or jumped to by [snapToEnd]. */
private class RewardTimeline(private val reward: ScanReward) {
  val confetti = Animatable(0f)
  val heroScale = Animatable(HERO_START_SCALE)
  val xpShown = Animatable(0f)
  val bar = Animatable(reward.progressBefore)
  val levelUpPulse = Animatable(1f)
  val leaderboardMove = Animatable(0f)
  val continueAlpha = Animatable(0f)
  var levelShown by mutableIntStateOf(reward.levelBefore)
  var badgesShown by mutableIntStateOf(0)
  var leaderboardShown by mutableStateOf(false)
  var finished by mutableStateOf(false)

  suspend fun play(onImpact: () -> Unit) = coroutineScope {
    onImpact()
    launch { confetti.animateTo(1f, tween(CONFETTI_MILLIS, easing = LinearEasing)) }
    heroScale.animateTo(1f, spring(dampingRatio = Spring.DampingRatioMediumBouncy))
    launch { xpShown.animateTo(reward.xpGained.toFloat(), tween(COUNT_MILLIS)) }
    if (reward.leveledUp) {
      bar.animateTo(1f, tween(COUNT_MILLIS / 2, easing = FastOutSlowInEasing))
      levelShown = reward.levelAfter
      bar.snapTo(0f)
      onImpact()
      launch {
        levelUpPulse.animateTo(LEVEL_UP_PULSE, tween(PULSE_MILLIS))
        levelUpPulse.animateTo(1f, tween(PULSE_MILLIS))
      }
      bar.animateTo(reward.progressAfter, tween(COUNT_MILLIS / 2, easing = FastOutSlowInEasing))
    } else {
      bar.animateTo(reward.progressAfter, tween(COUNT_MILLIS, easing = FastOutSlowInEasing))
      onImpact()
    }
    repeat(reward.newAchievements.size) {
      delay(STEP_MILLIS)
      badgesShown = it + 1
    }
    if (reward.leaderboard != null) {
      delay(STEP_MILLIS)
      leaderboardShown = true
      leaderboardMove.animateTo(1f, tween(MOVE_MILLIS, easing = FastOutSlowInEasing))
    }
    delay(STEP_MILLIS)
    finished = true
    continueAlpha.animateTo(1f, tween(FADE_MILLIS))
    snapToEnd()
  }

  suspend fun snapToEnd() {
    confetti.snapTo(1f)
    heroScale.snapTo(1f)
    xpShown.snapTo(reward.xpGained.toFloat())
    levelShown = reward.levelAfter
    bar.snapTo(reward.progressAfter)
    levelUpPulse.snapTo(1f)
    badgesShown = reward.newAchievements.size
    leaderboardShown = true
    leaderboardMove.snapTo(1f)
    continueAlpha.snapTo(1f)
    finished = true
  }
}

/** Whether the user left system animations on (Developer options or accessibility). */
@Composable
private fun systemAnimationsEnabled(): Boolean {
  val resolver = LocalContext.current.contentResolver
  return remember(resolver) {
    Settings.Global.getFloat(resolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f) > 0f
  }
}

private val ROW_SPACING = 6.dp
private const val SHEET_MAX_FRACTION = 0.78f
private const val HERO_START_SCALE = 0.6f
private const val LEVEL_UP_PULSE = 1.15f
private const val CONFETTI_MILLIS = 1_800
private const val COUNT_MILLIS = 800
private const val PULSE_MILLIS = 150
private const val STEP_MILLIS = 300L
private const val MOVE_MILLIS = 600
private const val FADE_MILLIS = 250

private val previewMove =
    LeaderboardMove(
        userUid = "me",
        before =
            listOf(
                LeaderboardEntry("ada", "Ada Lovelace", 42, rank = 1, level = 4),
                LeaderboardEntry("grace", "Grace Hopper", 5, rank = 2, level = 3),
                LeaderboardEntry("me", "Victor", 5, rank = 3, level = 3),
            ),
        after =
            listOf(
                LeaderboardEntry("ada", "Ada Lovelace", 42, rank = 1, level = 4),
                LeaderboardEntry("me", "Victor", 6, rank = 2, level = 3),
                LeaderboardEntry("grace", "Grace Hopper", 5, rank = 3, level = 3),
            ),
    )

private val previewBadge = AchievementCatalog.all.first()

@Composable
private fun ScanRewardPreview(reward: ScanReward, darkTheme: Boolean) {
  SampleAppTheme(darkTheme = darkTheme, dynamicColor = false) {
    ScanRewardScreen(
        reward = reward,
        monumentName = "Panthéon",
        image = ColorPainter(MaterialTheme.colorScheme.outline),
        onContinue = {},
        animate = false,
    )
  }
}

@Preview(name = "Scan reward · full · light", heightDp = 844, widthDp = 390)
@Composable
internal fun ScanRewardFullLightPreview() {
  ScanRewardPreview(ScanReward(330, 120, listOf(previewBadge), previewMove), darkTheme = false)
}

@Preview(name = "Scan reward · full · dark", heightDp = 844, widthDp = 390)
@Composable
internal fun ScanRewardFullDarkPreview() {
  ScanRewardPreview(ScanReward(330, 120, listOf(previewBadge), previewMove), darkTheme = true)
}

@Preview(name = "Scan reward · level up · light", heightDp = 844, widthDp = 390)
@Composable
internal fun ScanRewardLevelUpLightPreview() {
  ScanRewardPreview(ScanReward(200, 120, listOf(previewBadge)), darkTheme = false)
}

@Preview(name = "Scan reward · XP only · dark", heightDp = 844, widthDp = 390)
@Composable
internal fun ScanRewardXpOnlyDarkPreview() {
  ScanRewardPreview(ScanReward(330, 20), darkTheme = true)
}
