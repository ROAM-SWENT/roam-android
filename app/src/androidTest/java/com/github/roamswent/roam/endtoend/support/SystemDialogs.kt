/*
 * Co-authored-by: Copilot <223556219+Copilot@users.noreply.github.com>
 * Co-authored-by: Mistral Vibe <vibe@mistral.ai>
 * Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
 * Co-authored-by: Codex <codex@openai.com>
 * Co-authored-by: Gemini 4 Neon <noreply@google.com>
 */

package com.github.roamswent.roam.endtoend.support

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.os.SystemClock
import androidx.test.core.app.ApplicationProvider
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.uiautomator.By
import androidx.test.uiautomator.BySelector
import androidx.test.uiautomator.UiDevice
import androidx.test.uiautomator.Until
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue

/*
 * Android's own windows, which Compose cannot see and the journeys drive with UiAutomator: the
 * runtime permission prompts (camera, precise location, notifications) and the error dialogs other
 * apps leave on the emulator. Permissions are read from Android's package manager, never from a
 * test-only state.
 */

private const val PERMISSION_CONTROLLER_PACKAGE = "com.android.permissioncontroller"
private const val ANDROID_PACKAGE = "android"
private const val MAX_ERROR_DIALOGS_TO_DISMISS = 3
private const val ERROR_DIALOG_GONE_TIMEOUT_MS = 2_000L
private const val PERMISSION_DIALOG_TIMEOUT_MS = 10_000L
private const val PERMISSION_GRANT_TIMEOUT_MS = 5_000L
private const val SELECTOR_POLL_INTERVAL_MS = 100L
private const val POST_SIGN_IN_PROMPTS_TIMEOUT_MS = 20_000L
private const val ALREADY_GRANTED_PROMPT_TIMEOUT_MS = 3_000L

private val permissionControllerPackages =
    listOf(
        PERMISSION_CONTROLLER_PACKAGE,
        "com.google.android.permissioncontroller",
        "com.android.packageinstaller",
        "com.google.android.packageinstaller",
    )

private val allowResourceNames =
    listOf(
        "permission_allow_foreground_only_button",
        "permission_allow_one_time_button",
        "permission_allow_button",
    )

fun acceptPreciseLocationPermission() {
  // Android may already have granted precise access, in which case it skips the prompt
  // altogether. A granted fine-location permission proves the selected precision.
  if (hasPermission(Manifest.permission.ACCESS_FINE_LOCATION)) {
    assertPermissionGranted(Manifest.permission.ACCESS_COARSE_LOCATION)
    return
  }

  val device = UiDevice.getInstance(InstrumentationRegistry.getInstrumentation())
  val precisionSelectors = permissionControllerPackages.map {
    By.res(it, "permission_location_accuracy_radio_fine")
  }
  // An earlier test of this class, or an earlier run on this device, may have granted
  // approximate location. Android then skips the prompt, so only wait briefly for it.
  val approximateAlreadyGranted = hasPermission(Manifest.permission.ACCESS_COARSE_LOCATION)
  val promptTimeout =
      if (approximateAlreadyGranted) ALREADY_GRANTED_PROMPT_TIMEOUT_MS
      else PERMISSION_DIALOG_TIMEOUT_MS
  val shownPrecisionSelector = waitForPermissionSelector(device, precisionSelectors, promptTimeout)
  if (shownPrecisionSelector == null && approximateAlreadyGranted) {
    // No prompt to answer: record the precise choice the prompt would have given. Granting,
    // unlike revoking, does not restart the app's process.
    InstrumentationRegistry.getInstrumentation()
        .uiAutomation
        .grantRuntimePermission(
            ApplicationProvider.getApplicationContext<Context>().packageName,
            Manifest.permission.ACCESS_FINE_LOCATION,
        )
    return
  }
  val precisionSelector =
      shownPrecisionSelector
          ?: run {
            val hierarchy = File.createTempFile("location-permission-dialog", ".xml")
            try {
              device.dumpWindowHierarchy(hierarchy)
              error(
                  "Expected the Android precise-location choice to appear. " +
                      "Location permission state: " +
                      "coarse=${hasPermission(Manifest.permission.ACCESS_COARSE_LOCATION)}, " +
                      "fine=${hasPermission(Manifest.permission.ACCESS_FINE_LOCATION)}. " +
                      hierarchy.readText()
              )
            } finally {
              hierarchy.delete()
            }
          }
  val fineAccuracy =
      checkNotNull(device.findObject(precisionSelector)) { "Location accuracy choice disappeared" }
  if (!fineAccuracy.isChecked) {
    fineAccuracy.click()
  }
  assertTrue(
      "Precise location must be selected in the system prompt",
      checkNotNull(device.findObject(precisionSelector)).isChecked,
  )
  acceptPermissionDialog()
}

// Android uses different resource IDs on different versions and devices. Match resource IDs
// rather than labels so the test works in any system locale.
fun acceptPermissionDialog() {
  val device = UiDevice.getInstance(InstrumentationRegistry.getInstrumentation())
  val selectors = permissionControllerPackages.flatMap { packageName ->
    allowResourceNames.map { resourceName -> By.res(packageName, resourceName) }
  }
  val selector =
      waitForPermissionSelector(device, selectors)
          ?: run {
            val hierarchy = File.createTempFile("permission-dialog", ".xml")
            try {
              device.dumpWindowHierarchy(hierarchy)
              error(
                  "Expected the Android runtime permission dialog to appear. " +
                      hierarchy.readText()
              )
            } finally {
              hierarchy.delete()
            }
          }
  checkNotNull(device.findObject(selector)) { "Permission dialog's Allow button disappeared" }
      .click()
}

/**
 * Answers Android's permission prompts until Home opens. After location, the app asks for
 * notifications and only opens Home once that prompt is answered, or at once if it was answered in
 * an earlier run. The prompt can take several seconds to appear, so wait for Home rather than for a
 * fixed time: a prompt left open would cover the camera prompt and the scan screen later. Resource
 * IDs are matched because button labels vary with the emulator's locale.
 *
 * @param isHomeShown Whether the journey's Home screen is shown, so the prompts are done.
 */
fun acceptPermissionDialogsUntilHomeIsShown(isHomeShown: () -> Boolean) {
  val device = UiDevice.getInstance(InstrumentationRegistry.getInstrumentation())
  val selectors = permissionControllerPackages.flatMap { packageName ->
    allowResourceNames.map { resourceName -> By.res(packageName, resourceName) }
  }
  val deadline = SystemClock.uptimeMillis() + POST_SIGN_IN_PROMPTS_TIMEOUT_MS
  while (SystemClock.uptimeMillis() < deadline) {
    dismissOtherAppsErrorDialogs(device)
    val allowButton = selectors.firstNotNullOfOrNull { device.findObject(it) }
    if (allowButton != null) {
      allowButton.click()
    } else if (
        // A prompt blocks Compose inspection, so look for Home only once none is shown.
        permissionControllerPackages.none { device.hasObject(By.pkg(it)) } && isHomeShown()
    ) {
      return
    }
    SystemClock.sleep(SELECTOR_POLL_INTERVAL_MS)
  }
  val hierarchy = File.createTempFile("post-sign-in-prompts", ".xml")
  try {
    device.dumpWindowHierarchy(hierarchy)
    error("Expected Home to open after the permission prompts. " + hierarchy.readText())
  } finally {
    hierarchy.delete()
  }
}

private fun waitForPermissionSelector(
    device: UiDevice,
    selectors: List<BySelector>,
    timeoutMillis: Long = PERMISSION_DIALOG_TIMEOUT_MS,
): BySelector? {
  val deadline = SystemClock.uptimeMillis() + timeoutMillis
  while (SystemClock.uptimeMillis() < deadline) {
    dismissOtherAppsErrorDialogs(device)
    selectors
        .firstOrNull { device.findObject(it) != null }
        ?.let {
          return it
        }
    SystemClock.sleep(SELECTOR_POLL_INTERVAL_MS)
  }
  return null
}

/**
 * Closes the ANR or crash dialog of another app, such as "Pixel Launcher isn't responding" on a
 * cold CI emulator. The dialog is modal and would cover the app under test. A dialog about Roam
 * itself is a real failure, so the test fails with the window hierarchy instead.
 */
fun dismissOtherAppsErrorDialogs(device: UiDevice) {
  repeat(MAX_ERROR_DIALOGS_TO_DISMISS) {
    val closeButton = device.findObject(By.res(ANDROID_PACKAGE, "aerr_close")) ?: return
    val title = device.findObject(By.res(ANDROID_PACKAGE, "alertTitle"))?.text.orEmpty()
    val context = ApplicationProvider.getApplicationContext<Context>()
    val roamLabel = context.applicationInfo.loadLabel(context.packageManager).toString()
    if (title.contains(roamLabel, ignoreCase = true)) {
      val hierarchy = File.createTempFile("roam-error-dialog", ".xml")
      try {
        device.dumpWindowHierarchy(hierarchy)
        error("Roam stopped responding or crashed: \"$title\". " + hierarchy.readText())
      } finally {
        hierarchy.delete()
      }
    }
    closeButton.click()
    device.wait(Until.gone(By.res(ANDROID_PACKAGE, "aerr_close")), ERROR_DIALOG_GONE_TIMEOUT_MS)
  }
}

// Read permissions from Android's package manager, not from a test-only permission state.
fun assertPermissionGranted(permission: String) {
  assertEquals(PackageManager.PERMISSION_GRANTED, permissionResult(permission))
}

/**
 * Waits until Android records [permission] as granted, then asserts it. The permission dialog
 * applies the grant shortly after its button is tapped, so a check made right after the tap can
 * still read it as denied.
 */
fun waitUntilPermissionGranted(permission: String) {
  val deadline = SystemClock.uptimeMillis() + PERMISSION_GRANT_TIMEOUT_MS
  while (!hasPermission(permission) && SystemClock.uptimeMillis() < deadline) {
    SystemClock.sleep(SELECTOR_POLL_INTERVAL_MS)
  }
  assertPermissionGranted(permission)
}

fun hasPermission(permission: String): Boolean =
    permissionResult(permission) == PackageManager.PERMISSION_GRANTED

private fun permissionResult(permission: String): Int =
    ApplicationProvider.getApplicationContext<Context>().checkSelfPermission(permission)
