// Co-authored-by: Codex <codex@openai.com>
package com.github.roamswent.roam.ui.camera

import android.net.Uri
import androidx.camera.view.PreviewView

interface CameraController {
  /** Starts binding the camera preview to [previewView]. Check [isRunning] before capturing. */
  fun start(previewView: PreviewView)

  /** Unbinds the camera and invalidates pending preview binding callbacks. */
  fun stop()

  val isRunning: Boolean

  /**
   * Writes a photo to the writable [uri]. [onSaved] signals completion and [onError] receives a
   * capture failure, including a request made before the camera is running.
   */
  fun captureTo(uri: Uri, onSaved: () -> Unit, onError: (Throwable) -> Unit)
}
