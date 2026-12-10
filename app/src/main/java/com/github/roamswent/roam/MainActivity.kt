// Co-authored-by: GPT-6 Codex <codex@users.noreply.openai.com>
/*
 * Co-authored-by: Copilot <223556219+Copilot@users.noreply.github.com>
 */

package com.github.roamswent.roam

import android.os.Bundle
import androidx.activity.compose.setContent
import androidx.appcompat.app.AppCompatActivity
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.github.roamswent.roam.model.authentication.AuthRepositoryFirebase
import com.github.roamswent.roam.model.theme.DataStoreThemePreferencesRepository
import com.github.roamswent.roam.model.theme.ThemeMode
import com.github.roamswent.roam.ui.authentication.SignInViewModel
import com.github.roamswent.roam.ui.notifications.NotificationNavigationParser
import com.github.roamswent.roam.ui.notifications.NotificationNavigationRequest
import com.github.roamswent.roam.ui.theme.SampleAppTheme
import com.github.roamswent.roam.ui.theme.ThemeViewModel
import com.github.roamswent.roam.ui.theme.ThemeViewModelFactory

class MainActivity : AppCompatActivity() {
  private val notificationNavigationEvents =
      kotlinx.coroutines.flow.MutableSharedFlow<NotificationNavigationRequest>(
          extraBufferCapacity = 1
      )

  override fun onCreate(savedInstanceState: Bundle?) {
    super.onCreate(savedInstanceState)
    RoamApplication.snapDefaultLocale()
    val notificationNavigationOnLaunch =
        if (savedInstanceState == null) {
          NotificationNavigationParser.parse(intent)?.let {
            NotificationNavigationRequest(it, preserveBackStack = false)
          }
        } else null
    setContent {
      val themeRepository = remember { DataStoreThemePreferencesRepository(applicationContext) }
      val themeViewModel: ThemeViewModel =
          viewModel(factory = remember(themeRepository) { ThemeViewModelFactory(themeRepository) })
      val themeMode by themeViewModel.themeMode.collectAsStateWithLifecycle()
      val selectedTheme = themeMode ?: ThemeMode.AUTO
      val darkTheme =
          when (selectedTheme) {
            ThemeMode.AUTO -> isSystemInDarkTheme()
            ThemeMode.LIGHT -> false
            ThemeMode.DARK -> true
          }
      SampleAppTheme(darkTheme = darkTheme) {
        val authViewModel: SignInViewModel = viewModel { SignInViewModel(AuthRepositoryFirebase()) }
        RoamApp(
            authViewModel = authViewModel,
            themeMode = selectedTheme,
            onThemeModeSelected = themeViewModel::setThemeMode,
            notificationNavigationOnLaunch = notificationNavigationOnLaunch,
            notificationNavigationEvents = notificationNavigationEvents,
        )
      }
    }
  }

  /** Routes notification taps received by an existing singleTop activity through the app graph. */
  override fun onNewIntent(intent: android.content.Intent) {
    super.onNewIntent(intent)
    setIntent(intent)
    NotificationNavigationParser.parse(intent)?.let {
      notificationNavigationEvents.tryEmit(
          NotificationNavigationRequest(it, preserveBackStack = true)
      )
    }
  }
}
