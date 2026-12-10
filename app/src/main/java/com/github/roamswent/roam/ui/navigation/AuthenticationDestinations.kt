/*
 * Co-authored-by: Copilot <223556219+Copilot@users.noreply.github.com>
 */

package com.github.roamswent.roam.ui.navigation

import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavGraphBuilder
import androidx.navigation.NavType
import androidx.navigation.compose.composable
import androidx.navigation.navArgument
import com.github.roamswent.roam.ui.authentication.EmailVerificationScreen
import com.github.roamswent.roam.ui.authentication.ForgotPasswordScreen
import com.github.roamswent.roam.ui.authentication.SignInScreen
import com.github.roamswent.roam.ui.authentication.SignUpScreen
import com.github.roamswent.roam.ui.onboarding.OnboardingRoute
import com.github.roamswent.roam.ui.onboarding.OnboardingViewModel
import com.github.roamswent.roam.ui.profile.RegisterProfileScreen

internal fun NavGraphBuilder.registerAuthenticationDestinations(
    dependencies: AppNavigationDependencies
) {
  with(dependencies) {
    composable(Routes.SignIn) {
      SignInScreen(
          authViewModel = authViewModel,
          onSignedIn =
              testOverrides?.onSignedIn?.let { onSignedIn ->
                { onSignedIn(locationPermissionController) }
              } ?: registerProfileViewModel::checkCurrentProfile,
          onSignUp = { navController.navigate(Routes.SignUp) },
          onForgotPassword = { email -> navController.navigate(Routes.forgotPassword(email)) },
          onEmailVerification = {
            navController.navigate(Routes.EmailVerification) { launchSingleTop = true }
          },
          onSignInClickOverride = testOverrides?.onSignInClick,
      )
    }
    composable(
        route = Routes.ForgotPasswordPattern,
        arguments =
            listOf(
                navArgument(Routes.ForgotPasswordEmailArg) {
                  type = NavType.StringType
                  defaultValue = ""
                }
            ),
    ) { backStackEntry ->
      ForgotPasswordScreen(
          authViewModel = authViewModel,
          initialEmail =
              backStackEntry.arguments?.getString(Routes.ForgotPasswordEmailArg).orEmpty(),
          onBack = { navController.popBackStack() },
      )
    }
    composable(Routes.SignUp) {
      SignUpScreen(
          authViewModel = authViewModel,
          onBack = { navController.popBackStack() },
          onEmailVerification = {
            navController.navigate(Routes.EmailVerification) { launchSingleTop = true }
          },
      )
    }
    composable(Routes.EmailVerification) {
      EmailVerificationScreen(
          authViewModel = authViewModel,
          onVerified =
              testOverrides?.onSignedIn?.let { onSignedIn ->
                { onSignedIn(locationPermissionController) }
              } ?: registerProfileViewModel::checkCurrentProfile,
          onBack = {
            authViewModel.signOut()
            navController.navigate(Routes.SignIn) {
              popUpTo(navController.graph.id) { inclusive = true }
            }
          },
      )
    }
    composable(Routes.RegisterProfile) {
      RegisterProfileScreen(registerProfileViewModel, onCancel = cancelProfileRegistration)
    }
    composable(Routes.Onboarding) {
      val onboardingViewModel: OnboardingViewModel = viewModel { OnboardingViewModel() }
      OnboardingRoute(onboardingViewModel, onFinished = requestPostSignInPermissions)
    }
    composable(Routes.OnboardingReplay) {
      val onboardingViewModel: OnboardingViewModel = viewModel { OnboardingViewModel() }
      OnboardingRoute(onboardingViewModel, onFinished = { navController.popBackStack() })
    }
  }
}
