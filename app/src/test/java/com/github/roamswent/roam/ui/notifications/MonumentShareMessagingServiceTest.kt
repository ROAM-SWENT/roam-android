/*
 * Co-authored-by: Copilot <223556219+Copilot@users.noreply.github.com>
 * Co-authored-by: Gemini 4 Neon <noreply@google.com>
 */

package com.github.roamswent.roam.ui.notifications

import com.github.roamswent.roam.model.authentication.AuthRepository
import com.github.roamswent.roam.model.authentication.AuthenticatedUser
import com.google.firebase.messaging.RemoteMessage
import io.mockk.Runs
import io.mockk.every
import io.mockk.just
import io.mockk.mockk
import io.mockk.mockkObject
import io.mockk.unmockkAll
import io.mockk.verify
import org.junit.After
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class MonumentShareMessagingServiceTest {
  private val authRepository = mockk<AuthRepository>()

  @After
  fun tearDown() {
    unmockkAll()
  }

  @Test
  fun showsMonumentShareForCurrentAccount() {
    every { authRepository.currentUser() } returns
        AuthenticatedUser("user-b", "Bob", "b@example.com", true, false)
    mockkObject(MonumentShareNotifications)
    every { MonumentShareNotifications.show(any(), any()) } just Runs

    NotificationMessagingService(authRepositoryFactory = { authRepository })
        .onMessageReceived(
            RemoteMessage.Builder("sender")
                .setData(
                    mapOf(
                        "type" to "monument_share",
                        "guideId" to "guide-1",
                        "senderUid" to "user-a",
                        "senderUsername" to "Alice",
                        "recipientUid" to "user-b",
                        "monumentName" to "The Tower",
                    )
                )
                .build()
        )

    verify {
      MonumentShareNotifications.show(
          any(),
          MonumentShareNotificationData("guide-1", "user-a", "Alice", "user-b", "The Tower"),
      )
    }
  }
}
