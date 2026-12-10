// Co-authored-by: Copilot <223556219+Copilot@users.noreply.github.com>
// Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>

package com.github.roamswent.roam.ui.scan

import android.content.Context
import android.net.Uri
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.camera.view.PreviewView
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.DefaultLifecycleObserver
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavHostController
import com.github.roamswent.roam.R
import com.github.roamswent.roam.data.FileCapturedImageManager
import com.github.roamswent.roam.repository.CapturedImageManager
import com.github.roamswent.roam.ui.camera.CameraController
import com.github.roamswent.roam.ui.camera.CameraCoordinator
import com.github.roamswent.roam.ui.camera.CameraXEngine
import com.github.roamswent.roam.ui.navigation.Routes
import com.github.roamswent.roam.ui.permission.rememberCameraPermissionController
import kotlinx.coroutines.Dispatchers

@Composable
fun ScanRoute(
    navController: NavHostController,
    modifier: Modifier = Modifier,
    galleryImageUriOverride: Uri? = null,
    cameraControllerFactory: (Context, ComponentActivity) -> CameraController =
        { context, activity ->
          CameraCoordinator(context, activity, CameraXEngine())
        },
    capturedImageManagerFactory: (Context) -> CapturedImageManager = { context ->
      FileCapturedImageManager(context, Dispatchers.IO)
    },
) {
  val context = LocalContext.current
  val activity = context as ComponentActivity
  val lifecycleOwner = LocalLifecycleOwner.current
  val permissionController = rememberCameraPermissionController {}
  val capturedImageManager =
      remember(context, capturedImageManagerFactory) { capturedImageManagerFactory(context) }
  val cameraController =
      remember(activity, cameraControllerFactory) { cameraControllerFactory(context, activity) }
  val previewView = remember(context) { PreviewView(context) }
  val viewModel: ScanViewModel = viewModel {
    ScanViewModel(capturedImageManager, cameraController, Dispatchers.Main.immediate)
  }
  val state by viewModel.state.collectAsState()
  val onGalleryImagePicked: (Uri?) -> Unit = { uri ->
    uri?.let {
      navController.navigate(
          "${Routes.ScanReview}?uri=${Uri.encode(it.toString())}&gallery=true",
      )
    }
  }
  val pickGalleryImage =
      galleryImageUriOverride?.let { galleryUri -> { onGalleryImagePicked(galleryUri) } }
          ?: rememberGalleryImagePicker(onGalleryImagePicked)

  val captureErrorMessage = stringResource(R.string.scan_capture_error)
  LaunchedEffect(viewModel) {
    viewModel.captureFailures.collect {
      Toast.makeText(context, captureErrorMessage, Toast.LENGTH_SHORT).show()
    }
  }

  LaunchedEffect(viewModel, navController) {
    viewModel.navigationEvents.collect { event ->
      when (event) {
        is ScanNavigationEvent.NavigateToReview -> {
          navController.navigate("${Routes.ScanReview}?uri=${Uri.encode(event.uri.toString())}")
        }
      }
    }
  }

  DisposableEffect(lifecycleOwner, permissionController, cameraController) {
    val observer =
        object : DefaultLifecycleObserver {
          override fun onResume(owner: LifecycleOwner) {
            if (!permissionController.hasPermission()) {
              viewModel.onPermissionRevoked()
            }
          }
        }
    lifecycleOwner.lifecycle.addObserver(observer)
    if (permissionController.hasPermission()) {
      viewModel.onCameraActive(cameraController)
      cameraController.start(previewView)
    }
    onDispose {
      lifecycleOwner.lifecycle.removeObserver(observer)
      cameraController.stop()
    }
  }

  BackHandler {
    cameraController.stop()
    navController.popBackStack()
  }
  ScanScreen(
      state = state,
      onCapture = viewModel::onCapture,
      onPickImage = pickGalleryImage,
      onGoBack = {
        cameraController.stop()
        navController.popBackStack()
      },
      modifier = modifier,
      previewView = previewView,
  )
}
