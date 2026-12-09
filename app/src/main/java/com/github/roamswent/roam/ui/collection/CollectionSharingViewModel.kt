// Co-authored-by: Codex <codex@openai.com>
// Co-authored-by: Copilot <223556219+Copilot@users.noreply.github.com>
package com.github.roamswent.roam.ui.collection

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.github.roamswent.roam.model.friend.FriendRepository
import com.github.roamswent.roam.model.profile.PublicProfileRepository
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class CollectionFriend(
    val uid: String,
    val username: String,
    val avatarBytes: ByteArray? = null,
) {
  override fun equals(other: Any?): Boolean =
      other is CollectionFriend &&
          uid == other.uid &&
          username == other.username &&
          ((avatarBytes == null && other.avatarBytes == null) ||
              (avatarBytes != null &&
                  other.avatarBytes != null &&
                  avatarBytes.contentEquals(other.avatarBytes)))

  override fun hashCode(): Int {
    var result = uid.hashCode()
    result = 31 * result + username.hashCode()
    result = 31 * result + (avatarBytes?.contentHashCode() ?: 0)
    return result
  }
}

data class CollectionSharingUiState(
    val friends: List<CollectionFriend> = emptyList(),
    val isLoadingFriends: Boolean = false,
    val friendsError: Exception? = null,
)

/** Loads accepted friends and their names for the collection's sharing picker. */
class CollectionSharingViewModel(
    private val friendRepository: FriendRepository,
    private val publicProfileRepository: PublicProfileRepository,
) : ViewModel() {
  private val _uiState = MutableStateFlow(CollectionSharingUiState())
  val uiState: StateFlow<CollectionSharingUiState> = _uiState.asStateFlow()
  private var loadJob: Job? = null

  /**
   * Replaces any in-flight picker load and resolves accepted friends' profiles concurrently. A
   * missing profile falls back to its UID. A failed lookup publishes an error and retains the
   * previous picker list.
   */
  fun loadFriends() {
    loadJob?.cancel()
    _uiState.update { it.copy(isLoadingFriends = true, friendsError = null) }
    loadJob = viewModelScope.launch {
      try {
        val friends = friendRepository.getFriends()
        val profiles = coroutineScope {
          friends
              .map { friendship ->
                async {
                  val profile = publicProfileRepository.getProfile(friendship.friendUid)
                  CollectionFriend(
                      uid = friendship.friendUid,
                      username = profile?.username ?: friendship.friendUid,
                      avatarBytes = profile?.avatarBytes,
                  )
                }
              }
              .map { it.await() }
        }
        _uiState.update { it.copy(friends = profiles, isLoadingFriends = false) }
      } catch (exception: CancellationException) {
        throw exception
      } catch (exception: Exception) {
        _uiState.update { it.copy(isLoadingFriends = false, friendsError = exception) }
      }
    }
  }

  fun retryLoadingFriends() {
    loadFriends()
  }
}
