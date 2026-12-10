// Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
// Co-authored-by: Copilot <223556219+Copilot@users.noreply.github.com>
package com.github.roamswent.roam.ui.collection

import android.graphics.Bitmap
import androidx.compose.ui.test.assertContentDescriptionEquals
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import com.github.roamswent.roam.model.achievement.AchievementEvaluationResult
import com.github.roamswent.roam.model.achievement.AchievementEvaluator
import com.github.roamswent.roam.model.achievement.AchievementProgress
import com.github.roamswent.roam.model.friend.FriendRepository
import com.github.roamswent.roam.model.friend.Friendship
import com.github.roamswent.roam.model.guide.FakeMonumentSharingRepository
import com.github.roamswent.roam.model.guide.FakeSavedGuideRepository
import com.github.roamswent.roam.model.guide.Guide
import com.github.roamswent.roam.model.guide.MonumentShareSettings
import com.github.roamswent.roam.model.guide.ShareAudience
import com.github.roamswent.roam.model.location.Coordinates
import com.github.roamswent.roam.model.location.LocationName
import com.github.roamswent.roam.model.network.NetworkStatus
import com.github.roamswent.roam.model.profile.PublicProfile
import com.github.roamswent.roam.model.profile.PublicProfileRepository
import com.github.roamswent.roam.model.wishlist.FriendScannedMonumentsSource
import com.github.roamswent.roam.model.wishlist.FriendWishlistEntry
import com.github.roamswent.roam.model.wishlist.FriendWishlistRepository
import com.github.roamswent.roam.model.wishlist.FriendWishlistedMonumentsSource
import com.github.roamswent.roam.model.wishlist.WishlistItem
import com.github.roamswent.roam.model.wishlist.WishlistMonumentKey
import com.github.roamswent.roam.resources.C
import com.github.roamswent.roam.ui.theme.SampleAppTheme
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.every
import io.mockk.mockk
import java.io.ByteArrayOutputStream
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.map
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class CollectionRouteTest {
  @get:Rule val composeTestRule = createComposeRule()

  // Noon UTC, so the formatted day is the same in any time zone the tests run in.
  private val colosseum = guide("colosseum", "Colosseum", discoveryDate = 1_791_720_000_000)
  private val eiffelTower = guide("eiffel", "Eiffel Tower", discoveryDate = 1_791_806_400_000)

  @Test
  fun profileBubbleReceivesAvatarBytes() {
    val bitmap = Bitmap.createBitmap(16, 16, Bitmap.Config.ARGB_8888)
    val out = ByteArrayOutputStream()
    bitmap.compress(Bitmap.CompressFormat.PNG, 100, out)
    bitmap.recycle()

    setRoute(
        FakeSavedGuideRepository(),
        profileName = "Ada",
        profileAvatarBytes = out.toByteArray(),
    )

    composeTestRule.onNodeWithTag(C.Tag.collection_profile_button).assertIsDisplayed()
  }

  @Test
  fun wishlistDisplaysPersistedSharedGuideAndRemovesIt() {
    val wishlist = FakeWishlistRepository()
    val key = WishlistMonumentKey.forGuide("friend", colosseum)
    wishlist.items.value =
        listOf(WishlistItem(key, "friend", colosseum.id, colosseum.monumentName, 1))
    wishlist.guides[key] = colosseum
    setRoute(FakeSavedGuideRepository(), wishlist = wishlist)

    composeTestRule.onNodeWithTag(C.Tag.collection_filter_wishlist).performClick()
    composeTestRule.onNodeWithText("Colosseum").assertIsDisplayed()
    composeTestRule.onNodeWithTag(C.Tag.collection_wishlist_button).performClick()
    composeTestRule.waitUntil { wishlist.items.value.isEmpty() }
    composeTestRule
        .onNodeWithTag(C.Tag.collection_wishlist_button)
        .assertContentDescriptionEquals("Add to wishlist")
  }

  @Test
  fun wishlistCardOpensSharedGuideAndBookmarkDoesNotNavigate() {
    val wishlist = FakeWishlistRepository()
    val guide = colosseum.copy(location = Coordinates(41.89, 12.49))
    val key = WishlistMonumentKey.forGuide("friend", guide)
    wishlist.items.value = listOf(WishlistItem(key, "friend", guide.id, guide.monumentName, 1))
    wishlist.guides[key] = guide
    val opened = mutableListOf<Pair<String, String>>()
    setRoute(
        FakeSavedGuideRepository(),
        wishlist = wishlist,
        onWishlistGuideClick = { owner, id -> opened.add(owner to id) },
    )
    composeTestRule.onNodeWithTag(C.Tag.collection_filter_wishlist).performClick()
    composeTestRule.onNodeWithText("Rome, Italy").assertIsDisplayed()
    composeTestRule.onNodeWithTag(C.Tag.collection_wishlist_card).performClick()
    assertEquals(listOf("friend" to guide.id), opened)
    composeTestRule.onNodeWithTag(C.Tag.collection_wishlist_button).performClick()
    composeTestRule.waitUntil { wishlist.items.value.isEmpty() }
    assertEquals(1, opened.size)
  }

  @Test
  fun bothWishlistedGuidesShowFriendCountAndOpenTheirOwnGuide() {
    val aliceGuide =
        colosseum.copy(
            id = "alice-guide",
            monumentName = "Eiffel Tower",
            shareSettings = MonumentShareSettings(audience = ShareAudience.ALL_FRIENDS),
        )
    val bobGuide = aliceGuide.copy(id = "bob-guide")
    val sharing =
        FakeMonumentSharingRepository(
            mapOf("alice" to listOf(aliceGuide), "bob" to listOf(bobGuide))
        )
    val friends = mockk<FriendRepository>()
    val profiles = mockk<PublicProfileRepository>()
    coEvery { friends.getFriends() } returns
        listOf(Friendship("a", "alice"), Friendship("b", "bob"))
    coEvery { profiles.getProfile("alice") } returns PublicProfile("alice", "Alice")
    coEvery { profiles.getProfile("bob") } returns PublicProfile("bob", "Bob")
    val wishlist = FakeWishlistRepository()
    val aliceKey = WishlistMonumentKey.forSharedGuide("alice", aliceGuide.id)
    val bobKey = WishlistMonumentKey.forSharedGuide("bob", bobGuide.id)
    val aliceItem = WishlistItem(aliceKey, "alice", aliceGuide.id, aliceGuide.monumentName, 1)
    val bobItem = WishlistItem(bobKey, "bob", bobGuide.id, bobGuide.monumentName, 2)
    wishlist.items.value = listOf(aliceItem)
    wishlist.guides[aliceKey] = aliceGuide
    wishlist.guides[bobKey] = bobGuide
    val opened = mutableListOf<Pair<String, String>>()
    composeTestRule.setContent {
      SampleAppTheme {
        CollectionRoute(
            repository = FakeSavedGuideRepository(),
            friendRepository = friends,
            publicProfileRepository = profiles,
            monumentSharingProvider = { sharing },
            wishlistRepository = wishlist,
            friendScansSource = FriendScannedMonumentsSource(friends, sharing, profiles),
            onWishlistGuideClick = { owner, guideId -> opened.add(owner to guideId) },
            networkStatus = NetworkStatus.AlwaysOnline,
        )
      }
    }
    composeTestRule.onNodeWithTag(C.Tag.collection_filter_wishlist).performClick()
    composeTestRule.waitUntil(timeoutMillis = 10_000) {
      composeTestRule
          .onAllNodesWithText("Scanned by 2 friends", useUnmergedTree = true)
          .fetchSemanticsNodes()
          .size == 1
    }
    composeTestRule.runOnIdle { wishlist.items.value = listOf(aliceItem, bobItem) }
    composeTestRule.waitUntil(timeoutMillis = 10_000) {
      composeTestRule
          .onAllNodesWithText("Scanned by 2 friends", useUnmergedTree = true)
          .fetchSemanticsNodes()
          .size == 2
    }
    val cards = composeTestRule.onAllNodesWithTag(C.Tag.collection_wishlist_card)
    cards.assertCountEquals(2)
    cards[0].performClick()
    cards[1].performClick()
    assertEquals(setOf("alice" to "alice-guide", "bob" to "bob-guide"), opened.toSet())
  }

  @Test
  fun wishlistShowsLiveFriendAttributionUnderScannedBy() {
    val friends = mockk<FriendRepository>()
    val profiles = mockk<PublicProfileRepository>()
    val friendWishlists = mockk<FriendWishlistRepository>()
    val liveWishlist = MutableStateFlow(listOf("  COLOSSEUM "))
    coEvery { friends.getFriends() } returns listOf(Friendship("a", "alice"))
    coEvery { profiles.getProfile("alice") } returns PublicProfile("alice", "Alice")
    every { friendWishlists.observeWishlistedMonuments("alice") } returns
        liveWishlist.map { names -> names.map(::FriendWishlistEntry) }
    val sharedGuide =
        colosseum.copy(shareSettings = MonumentShareSettings(audience = ShareAudience.ALL_FRIENDS))
    val sharing = FakeMonumentSharingRepository(mapOf("alice" to listOf(sharedGuide)))
    val wishlist = FakeWishlistRepository()
    val key = WishlistMonumentKey.forSharedGuide("alice", colosseum.id)
    wishlist.items.value =
        listOf(WishlistItem(key, "alice", colosseum.id, colosseum.monumentName, 1))
    wishlist.guides[key] = colosseum
    composeTestRule.setContent {
      SampleAppTheme {
        CollectionRoute(
            repository = FakeSavedGuideRepository(),
            friendRepository = friends,
            publicProfileRepository = profiles,
            monumentSharingProvider = { sharing },
            wishlistRepository = wishlist,
            friendScansSource = FriendScannedMonumentsSource(friends, sharing, profiles),
            friendWishlistsSource =
                FriendWishlistedMonumentsSource(friends, friendWishlists, profiles),
            networkStatus = NetworkStatus.AlwaysOnline,
        )
      }
    }
    composeTestRule.onNodeWithTag(C.Tag.collection_filter_wishlist).performClick()
    composeTestRule.waitUntil(timeoutMillis = 10_000) {
      composeTestRule.onAllNodesWithText("Scanned by Alice").fetchSemanticsNodes().isNotEmpty() &&
          composeTestRule
              .onAllNodesWithText("Alice also has it on their wishlist")
              .fetchSemanticsNodes()
              .isNotEmpty()
    }
    composeTestRule.onNodeWithText("Scanned by Alice").assertIsDisplayed()
    composeTestRule.onNodeWithText("Alice also has it on their wishlist").assertIsDisplayed()
    composeTestRule.runOnIdle { liveWishlist.value = emptyList() }
    composeTestRule.onNodeWithText("Alice also has it on their wishlist").assertDoesNotExist()
  }

  @Test
  fun injectedFriendWishlistRepositoryAttributesWishlistsToFriends() {
    val friends = mockk<FriendRepository>()
    val profiles = mockk<PublicProfileRepository>()
    val friendWishlists = mockk<FriendWishlistRepository>()
    coEvery { friends.getFriends() } returns listOf(Friendship("a", "alice"))
    coEvery { profiles.getProfile("alice") } returns PublicProfile("alice", "Alice")
    every { friendWishlists.observeWishlistedMonuments("alice") } returns
        MutableStateFlow(listOf(FriendWishlistEntry("Colosseum")))
    val sharing = FakeMonumentSharingRepository()
    val wishlist = FakeWishlistRepository()
    val key = WishlistMonumentKey.forSharedGuide("alice", colosseum.id)
    wishlist.items.value =
        listOf(WishlistItem(key, "alice", colosseum.id, colosseum.monumentName, 1))
    wishlist.guides[key] = colosseum
    composeTestRule.setContent {
      SampleAppTheme {
        CollectionRoute(
            repository = FakeSavedGuideRepository(),
            friendRepository = friends,
            publicProfileRepository = profiles,
            monumentSharingProvider = { sharing },
            wishlistRepository = wishlist,
            locationNameResolver = { LocationName("Rome", "Italy") },
            friendWishlistRepository = friendWishlists,
            networkStatus = NetworkStatus.AlwaysOnline,
        )
      }
    }

    composeTestRule.onNodeWithTag(C.Tag.collection_filter_wishlist).performClick()
    composeTestRule.waitUntil(timeoutMillis = 10_000) {
      composeTestRule
          .onAllNodesWithText("Alice also has it on their wishlist")
          .fetchSemanticsNodes()
          .isNotEmpty()
    }
  }

  @Test
  fun sharingAGuideEvaluatesAchievementsWithTheInjectedEvaluator() {
    val friends = mockk<FriendRepository>()
    val profiles = mockk<PublicProfileRepository>()
    coEvery { friends.getFriends() } returns listOf(Friendship("a", "alice"))
    coEvery { profiles.getProfile("alice") } returns PublicProfile("alice", "Alice")
    val sharing = FakeMonumentSharingRepository()
    val evaluator = CountingAchievementEvaluator()
    composeTestRule.setContent {
      SampleAppTheme {
        CollectionRoute(
            repository = FakeSavedGuideRepository(listOf(colosseum)),
            friendRepository = friends,
            publicProfileRepository = profiles,
            monumentSharingProvider = { sharing },
            wishlistRepository = FakeWishlistRepository(),
            locationNameResolver = { LocationName("Rome", "Italy") },
            achievementEvaluator = evaluator,
            networkStatus = NetworkStatus.AlwaysOnline,
        )
      }
    }

    composeTestRule.onNodeWithTag(C.Tag.collection_card_share).performClick()
    composeTestRule.onNodeWithTag(C.Tag.collection_share_audience_all_friends).performClick()
    composeTestRule.onNodeWithTag(C.Tag.collection_share_confirm).performClick()

    composeTestRule.waitUntil { evaluator.evaluations == 1 }
    assertEquals(ShareAudience.ALL_FRIENDS, sharing.shareSettings.value[colosseum.id]?.audience)
  }

  @Test
  fun showsGuidesFromRepositoryNewestFirst() {
    setRoute(FakeSavedGuideRepository(listOf(colosseum, eiffelTower)))

    composeTestRule.onNodeWithTag(C.Tag.collection_grid).assertIsDisplayed()
    val names =
        composeTestRule.onAllNodesWithTag(C.Tag.collection_card_name, useUnmergedTree = true)
    names[0].assertTextEquals("Eiffel Tower")
    names[1].assertTextEquals("Colosseum")
    val dates =
        composeTestRule.onAllNodesWithTag(C.Tag.collection_card_date, useUnmergedTree = true)
    dates[0].assertTextEquals("12 Oct 2026")
    dates[1].assertTextEquals("11 Oct 2026")
  }

  @Test
  fun showsGuidesAddedAfterTheFirstLoad() {
    val repository = FakeSavedGuideRepository(listOf(colosseum))
    setRoute(repository)
    composeTestRule.onAllNodesWithTag(C.Tag.collection_card).assertCountEquals(1)

    repository.guides.value = listOf(colosseum, eiffelTower)

    composeTestRule.onAllNodesWithTag(C.Tag.collection_card).assertCountEquals(2)
  }

  @Test
  fun showsEmptyStateWhenRepositoryHasNoGuides() {
    setRoute(FakeSavedGuideRepository())

    composeTestRule.onNodeWithTag(C.Tag.collection_empty_state).assertIsDisplayed()
    composeTestRule.onNodeWithTag(C.Tag.collection_grid).assertDoesNotExist()
  }

  @Test
  fun showsEmptyStateOnceTheLastGuideIsRemoved() {
    val repository = FakeSavedGuideRepository(listOf(colosseum))
    setRoute(repository)
    composeTestRule.onNodeWithTag(C.Tag.collection_grid).assertIsDisplayed()

    repository.guides.value = emptyList()

    composeTestRule.onNodeWithTag(C.Tag.collection_empty_state).assertIsDisplayed()
    composeTestRule.onNodeWithTag(C.Tag.collection_grid).assertDoesNotExist()
  }

  @Test
  fun showsErrorWhenRepositoryFails() {
    setRoute(FakeSavedGuideRepository().apply { loadError = IllegalStateException("offline") })

    composeTestRule.onNodeWithTag(C.Tag.collection_error).assertIsDisplayed()
    composeTestRule.onNodeWithTag(C.Tag.collection_empty_state).assertDoesNotExist()
  }

  @Test
  fun tappingTheHeartSavesTheFavouriteAndFillsTheHeart() {
    val repository = FakeSavedGuideRepository(listOf(colosseum))
    setRoute(repository)

    composeTestRule.onNodeWithTag(C.Tag.collection_card_favorite).performClick()

    composeTestRule.waitUntil { repository.guides.value.single().isFavorite }
    composeTestRule
        .onNodeWithTag(C.Tag.collection_card_favorite)
        .assertContentDescriptionEquals("Remove from favourites")
  }

  @Test
  fun favouritesFilterHidesOthersAndUnlikingRemovesTheCard() {
    val repository =
        FakeSavedGuideRepository(listOf(colosseum.copy(isFavorite = true), eiffelTower))
    setRoute(repository)

    composeTestRule.onNodeWithTag(C.Tag.collection_filter_favorites).performClick()
    composeTestRule.onAllNodesWithTag(C.Tag.collection_card).assertCountEquals(1)

    composeTestRule.onNodeWithTag(C.Tag.collection_card_favorite).performClick()

    composeTestRule.onNodeWithTag(C.Tag.collection_favorites_empty).assertIsDisplayed()
    composeTestRule.waitUntil { repository.guides.value.none { it.isFavorite } }

    composeTestRule.onNodeWithTag(C.Tag.collection_filter_all).performClick()
    composeTestRule.onAllNodesWithTag(C.Tag.collection_card).assertCountEquals(2)
    assertEquals(2, repository.guides.value.size)
  }

  @Test
  fun failedUnlikeBringsTheCardBackAndShowsAnError() {
    val repository = FakeSavedGuideRepository(listOf(colosseum.copy(isFavorite = true)))
    repository.favoriteError = IllegalStateException("offline")
    setRoute(repository)
    composeTestRule.onNodeWithTag(C.Tag.collection_filter_favorites).performClick()

    composeTestRule.onNodeWithTag(C.Tag.collection_card_favorite).performClick()

    composeTestRule
        .onNodeWithText("Couldn’t update favourites. Please try again.")
        .assertIsDisplayed()
    composeTestRule.onAllNodesWithTag(C.Tag.collection_card).assertCountEquals(1)
    assertTrue(repository.guides.value.single().isFavorite)
  }

  @Test
  fun undoAfterUnlikingRestoresTheFavourite() {
    val repository = FakeSavedGuideRepository(listOf(colosseum.copy(isFavorite = true)))
    setRoute(repository)
    composeTestRule.onNodeWithTag(C.Tag.collection_filter_favorites).performClick()

    composeTestRule.onNodeWithTag(C.Tag.collection_card_favorite).performClick()
    composeTestRule.onNodeWithTag(C.Tag.collection_favorites_empty).assertIsDisplayed()
    composeTestRule.onNodeWithText("Undo").performClick()

    composeTestRule.waitUntil { repository.guides.value.single().isFavorite }
    composeTestRule.onAllNodesWithTag(C.Tag.collection_card).assertCountEquals(1)
  }

  @Test
  fun sharingThroughRoutePersistsTheAudience() {
    val repository = FakeSavedGuideRepository(listOf(colosseum))
    val sharing = FakeMonumentSharingRepository()
    val friends = mockk<FriendRepository>()
    val profiles = mockk<PublicProfileRepository>()
    coEvery { friends.getFriends() } returns listOf(Friendship("friendship", "friend"))
    coEvery { profiles.getProfile("friend") } returns PublicProfile("friend", "Alice")
    setSharingRoute(repository, sharing, friends, profiles)

    composeTestRule.onNodeWithTag(C.Tag.collection_card_share).performClick()
    composeTestRule.onNodeWithText("Alice").performClick()
    composeTestRule.onNodeWithTag(C.Tag.collection_share_confirm).performClick()
    composeTestRule.waitUntil { sharing.shareSettings.value[colosseum.id] != null }

    val settings = sharing.shareSettings.value.getValue(colosseum.id)
    assertEquals(ShareAudience.ALL_FRIENDS, settings.audience)
    assertEquals(emptySet<String>(), settings.sharedWithUids)
    composeTestRule
        .onNodeWithTag(C.Tag.collection_share_status, true)
        .assertTextEquals("Shared with all friends")

    composeTestRule.onNodeWithTag(C.Tag.collection_card_share).performClick()
    composeTestRule.onNodeWithTag(C.Tag.collection_share_audience_none).performClick()
    composeTestRule.onNodeWithTag(C.Tag.collection_share_confirm).performClick()
    composeTestRule.waitUntil {
      sharing.shareSettings.value.getValue(colosseum.id).audience == ShareAudience.NONE
    }
    coVerify(atLeast = 2) { friends.getFriends() }
  }

  @Test
  fun sharingOfflineShowsTheOfflineDialogAndChangesNothing() {
    val repository = FakeSavedGuideRepository(listOf(colosseum))
    val sharing = FakeMonumentSharingRepository()
    val friends = mockk<FriendRepository>()
    val profiles = mockk<PublicProfileRepository>()
    coEvery { friends.getFriends() } returns listOf(Friendship("friendship", "friend"))
    coEvery { profiles.getProfile("friend") } returns PublicProfile("friend", "Alice")
    setSharingRoute(repository, sharing, friends, profiles, networkStatus = { false })

    composeTestRule.onNodeWithTag(C.Tag.collection_card_share).performClick()
    composeTestRule.onNodeWithText("Alice").performClick()
    composeTestRule.onNodeWithTag(C.Tag.collection_share_confirm).performClick()

    composeTestRule.onNodeWithTag(C.Tag.offline_action_dialog).assertIsDisplayed()
    composeTestRule
        .onNodeWithText("Couldn’t update sharing. Please try again.")
        .assertDoesNotExist()
    composeTestRule
        .onNodeWithTag(C.Tag.collection_share_status, true)
        .assertTextEquals("Not shared")
    assertEquals(null, sharing.shareSettings.value[colosseum.id])

    composeTestRule.onNodeWithTag(C.Tag.offline_action_dialog_dismiss).performClick()
    composeTestRule.onNodeWithTag(C.Tag.offline_action_dialog).assertDoesNotExist()
  }

  @Test
  fun reopeningSharingShowsNewlyAcceptedFriends() {
    val friends = mockk<FriendRepository>()
    val profiles = mockk<PublicProfileRepository>()
    coEvery { friends.getFriends() } returns
        emptyList() andThen
        listOf(Friendship("friendship", "friend"))
    coEvery { profiles.getProfile("friend") } returns PublicProfile("friend", "Alice")
    setSharingRoute(
        FakeSavedGuideRepository(listOf(colosseum)),
        FakeMonumentSharingRepository(),
        friends,
        profiles,
    )

    composeTestRule.onNodeWithTag(C.Tag.collection_card_share).performClick()
    composeTestRule.onNodeWithText("Add friends before sharing a guide.").assertIsDisplayed()
    composeTestRule.onNodeWithTag(C.Tag.collection_share_cancel).performClick()

    composeTestRule.onNodeWithTag(C.Tag.collection_card_share).performClick()
    composeTestRule.onNodeWithText("Alice").assertIsDisplayed()
    coVerify(exactly = 2) { friends.getFriends() }
  }

  @Test
  fun sharingRouteRetriesFailedFriendLoadAndReportsFailedWrite() {
    val repository = FakeSavedGuideRepository(listOf(colosseum))
    val sharing = FakeMonumentSharingRepository()
    sharing.updateError = IllegalStateException("offline")
    val friends = mockk<FriendRepository>()
    val profiles = mockk<PublicProfileRepository>()
    coEvery { friends.getFriends() } throws
        IllegalStateException("offline") andThen
        listOf(Friendship("friendship", "friend"))
    coEvery { profiles.getProfile("friend") } returns PublicProfile("friend", "Alice")
    setSharingRoute(repository, sharing, friends, profiles)

    composeTestRule.onNodeWithTag(C.Tag.collection_card_share).performClick()
    composeTestRule.onNodeWithText("Retry").performClick()
    composeTestRule.onNodeWithText("Alice").performClick()
    composeTestRule.onNodeWithTag(C.Tag.collection_share_confirm).performClick()

    composeTestRule.onNodeWithText("Couldn’t update sharing. Please try again.").assertIsDisplayed()
    composeTestRule
        .onNodeWithTag(C.Tag.collection_share_status, true)
        .assertTextEquals("Not shared")
    assertTrue(sharing.shareSettings.value.isEmpty())
    coVerify(exactly = 2) { friends.getFriends() }
  }

  @Test
  fun uncheckingLastVisibleFriendClearsStaleRecipients() {
    val sharing = FakeMonumentSharingRepository()
    val friends = mockk<FriendRepository>()
    val profiles = mockk<PublicProfileRepository>()
    coEvery { friends.getFriends() } returns listOf(Friendship("friendship", "friend"))
    coEvery { profiles.getProfile("friend") } returns PublicProfile("friend", "Alice")
    val guide =
        colosseum.copy(
            shareSettings =
                MonumentShareSettings(
                    audience = ShareAudience.SELECTED_FRIENDS,
                    sharedWithUids = setOf("friend", "no-longer-a-friend"),
                )
        )
    setSharingRoute(FakeSavedGuideRepository(listOf(guide)), sharing, friends, profiles)

    composeTestRule.onNodeWithTag(C.Tag.collection_card_share).performClick()
    composeTestRule.onNodeWithText("Alice").performClick()
    composeTestRule.onNodeWithTag(C.Tag.collection_share_confirm).performClick()

    composeTestRule.waitUntil {
      sharing.shareSettings.value.getValue(colosseum.id).audience == ShareAudience.NONE
    }
    assertEquals(
        emptySet<String>(),
        sharing.shareSettings.value.getValue(colosseum.id).sharedWithUids,
    )
  }

  private fun setSharingRoute(
      repository: FakeSavedGuideRepository,
      sharing: FakeMonumentSharingRepository,
      friends: FriendRepository,
      profiles: PublicProfileRepository,
      networkStatus: NetworkStatus = NetworkStatus.AlwaysOnline,
  ) {
    composeTestRule.setContent {
      SampleAppTheme {
        CollectionRoute(
            repository = repository,
            friendRepository = friends,
            publicProfileRepository = profiles,
            monumentSharingProvider = { sharing },
            wishlistRepository = FakeWishlistRepository(),
            networkStatus = networkStatus,
        )
      }
    }
  }

  private fun setRoute(
      repository: FakeSavedGuideRepository,
      profileName: String = "Traveler",
      profileAvatarBytes: ByteArray? = null,
      wishlist: FakeWishlistRepository = FakeWishlistRepository(),
      onWishlistGuideClick: (String, String) -> Unit = { _, _ -> },
  ) {
    composeTestRule.setContent {
      SampleAppTheme {
        CollectionRoute(
            repository = repository,
            monumentSharingProvider = { FakeMonumentSharingRepository() },
            wishlistRepository = wishlist,
            locationNameResolver = { LocationName("Rome", "Italy") },
            onWishlistGuideClick = onWishlistGuideClick,
            profileName = profileName,
            profileAvatarBytes = profileAvatarBytes,
            networkStatus = NetworkStatus.AlwaysOnline,
        )
      }
    }
  }

  private fun guide(id: String, name: String, discoveryDate: Long) =
      Guide(
          id = id,
          photoBytes = ByteArray(0),
          monumentName = name,
          confidence = 0.9,
          history = "History",
          facts = emptyList(),
          culture = "Culture",
          discoveryDate = discoveryDate,
      )
}

/** Counts the evaluations a route asks for, without reading or unlocking anything. */
private class CountingAchievementEvaluator : AchievementEvaluator {
  @Volatile
  var evaluations = 0
    private set

  override suspend fun getProgress(): List<AchievementProgress> = emptyList()

  override suspend fun evaluateAndUnlock(): AchievementEvaluationResult {
    evaluations++
    return AchievementEvaluationResult(newlyUnlocked = emptyList(), progress = emptyList())
  }
}
