// Co-authored-by: Copilot <223556219+Copilot@users.noreply.github.com>

package com.github.roamswent.roam.ui.profile

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.github.roamswent.roam.model.xp.UserXp
import com.github.roamswent.roam.model.xp.XpRepository
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** Loading, success, and error state for the signed-in user's XP balance. */
data class XpUiState(
    val isLoading: Boolean = false,
    val xp: UserXp? = null,
    val error: Throwable? = null,
)

/** Exposes the XP repository to UI consumers without depending on Firebase. */
class XpViewModel(private val xpRepository: XpRepository) : ViewModel() {

  private val _uiState = MutableStateFlow(XpUiState())

  val uiState: StateFlow<XpUiState> = _uiState.asStateFlow()

  private var activeJob: Job? = null

  fun load() {
    activeJob?.cancel()
    val job =
        viewModelScope.launch(start = CoroutineStart.LAZY) {
          _uiState.update { it.copy(isLoading = true, error = null) }
          try {
            val xp = xpRepository.getXp()
            _uiState.value = XpUiState(xp = xp)
          } catch (exception: CancellationException) {
            throw exception
          } catch (exception: Exception) {
            _uiState.update { it.copy(isLoading = false, error = exception) }
          } finally {
            if (activeJob == coroutineContext[Job]) {
              _uiState.update { it.copy(isLoading = false) }
            }
          }
        }
    activeJob = job
    job.start()
  }

  fun observe() {
    activeJob?.cancel()
    val job =
        viewModelScope.launch(start = CoroutineStart.LAZY) {
          _uiState.update { it.copy(isLoading = true, error = null) }
          try {
            xpRepository.observeXp().collect { xp -> _uiState.value = XpUiState(xp = xp) }
          } catch (exception: CancellationException) {
            throw exception
          } catch (exception: Exception) {
            _uiState.update { it.copy(isLoading = false, error = exception) }
          } finally {
            if (activeJob == coroutineContext[Job]) {
              _uiState.update { it.copy(isLoading = false) }
            }
          }
        }
    activeJob = job
    job.start()
  }
}
