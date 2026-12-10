/*
 * Co-authored-by: Copilot <223556219+Copilot@users.noreply.github.com>
 * Co-authored-by: Mistral Vibe <vibe@mistral.ai>
 * Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
 * Co-authored-by: Codex <codex@openai.com>
 * Co-authored-by: Gemini 4 Neon <noreply@google.com>
 */

package com.github.roamswent.roam.endtoend.support

import android.graphics.Bitmap
import com.github.roamswent.roam.model.friend.FriendRepository
import com.github.roamswent.roam.model.friend.FriendRequest as RepositoryFriendRequest
import com.github.roamswent.roam.model.friend.Friendship
import com.github.roamswent.roam.model.guide.Guide
import com.github.roamswent.roam.model.guide.SavedGuideRepository
import com.github.roamswent.roam.model.location.Coordinates
import com.github.roamswent.roam.model.profile.PublicProfile
import com.github.roamswent.roam.model.profile.PublicProfileRepository
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update

/*
 * In-memory stand-ins for the Firestore repositories of the collection and the social graph. They
 * hold one fixed signed-in user, "RoamUser", and one existing friend, "Taylor Reed".
 */

/** Encodes a small single-colour JPEG, standing in for a monument photo. */
fun solidColorJpeg(): ByteArray {
  val bitmap = Bitmap.createBitmap(32, 32, Bitmap.Config.ARGB_8888)
  return try {
    bitmap.eraseColor(0xFF6B8E23.toInt())
    java.io.ByteArrayOutputStream().use { output ->
      check(bitmap.compress(Bitmap.CompressFormat.JPEG, 90, output)) {
        "Could not encode the saved guide photo"
      }
      output.toByteArray()
    }
  } finally {
    bitmap.recycle()
  }
}

/** In-memory collection used by the journeys instead of Firestore. */
class InMemorySavedGuideRepository : SavedGuideRepository {
  private val _guides = MutableStateFlow<List<Guide>>(emptyList())
  val guides: List<Guide>
    get() = _guides.value

  override suspend fun addGuide(guide: Guide): Guide {
    _guides.update { current -> listOf(guide) + current.filterNot { it.id == guide.id } }
    return guide
  }

  override suspend fun removeGuide(guideId: String) {
    _guides.update { guides -> guides.filterNot { it.id == guideId } }
  }

  override suspend fun setFavorite(guideId: String, isFavorite: Boolean) {
    _guides.update { guides ->
      guides.map { guide ->
        if (guide.id == guideId) guide.copy(isFavorite = isFavorite) else guide
      }
    }
  }

  override suspend fun setLocation(guideId: String, location: Coordinates?) {
    _guides.update { guides ->
      guides.map { guide -> if (guide.id == guideId) guide.copy(location = location) else guide }
    }
  }

  override suspend fun getSavedGuides(): List<Guide> = _guides.value

  override fun observeSavedGuides() = _guides

  override suspend fun getGuide(guideId: String): Guide? =
      _guides.value.firstOrNull { it.id == guideId }
}

class FakePublicProfileRepository : PublicProfileRepository {
  private val currentUser = PublicProfile("journey-user", "RoamUser")
  private val existingFriend = PublicProfile("existing-friend", "Taylor Reed")
  private val searchUser = PublicProfile("micheal-jordan", "Micheal Jordan")
  private val requestTarget = PublicProfile("journey-request-target", "Journey Test User")

  override suspend fun getCurrentProfile(): PublicProfile = currentUser

  override suspend fun getProfile(uid: String): PublicProfile? =
      listOf(currentUser, existingFriend, searchUser, requestTarget).firstOrNull { it.uid == uid }

  override suspend fun registerUsername(username: String): PublicProfile =
      currentUser.copy(username = username)

  override suspend fun renameUsername(username: String): PublicProfile =
      currentUser.copy(username = username)

  override suspend fun uploadAvatar(imageBytes: ByteArray): PublicProfile =
      currentUser.copy(avatarBytes = imageBytes)

  override suspend fun removeAvatar(): PublicProfile = currentUser

  override suspend fun searchProfiles(prefix: String): List<PublicProfile> =
      listOf(searchUser, requestTarget).filter { it.username.startsWith(prefix, ignoreCase = true) }

  override suspend fun updatePrivacySettings(
      isPublic: Boolean,
      allowFriendRequests: Boolean,
  ): PublicProfile =
      currentUser.copy(isPublic = isPublic, allowFriendRequests = allowFriendRequests)
}

class FakeFriendRepository : FriendRepository {
  private val outgoingRequests = mutableListOf<RepositoryFriendRequest>()
  val sentRequests: List<RepositoryFriendRequest>
    get() = outgoingRequests.toList()

  override suspend fun sendFriendRequest(toUid: String): RepositoryFriendRequest =
      RepositoryFriendRequest("journey-request-$toUid", "journey-user", toUid).also {
        outgoingRequests.add(it)
      }

  override suspend fun acceptFriendRequest(requestId: String) = Unit

  override suspend fun rejectFriendRequest(requestId: String, blacklist: Boolean) = Unit

  override suspend fun cancelFriendRequest(requestId: String) {
    outgoingRequests.removeAll { it.id == requestId }
  }

  override suspend fun getIncomingRequests(): List<RepositoryFriendRequest> = emptyList()

  override suspend fun getOutgoingRequests(): List<RepositoryFriendRequest> =
      outgoingRequests.toList()

  override suspend fun getFriends(): List<Friendship> =
      listOf(Friendship("existing-friendship", "existing-friend"))

  override suspend fun removeFriend(friendUid: String, blacklist: Boolean) = Unit

  override suspend fun blockUser(blockedUid: String) = Unit

  override suspend fun unblockUser(blockedUid: String) = Unit

  override suspend fun getBlockedUids(): Set<String> = emptySet()
}
