/*
 * Co-authored-by: Copilot <223556219+Copilot@users.noreply.github.com>
 */

package com.github.roamswent.roam

import android.content.Context
import android.content.pm.PackageManager

/** The app's version name, or null if it cannot be read. */
@Suppress("DEPRECATION") // The flags overload also supports Android versions below 33.
internal fun appVersionName(context: Context): String? =
    try {
      context.packageManager.getPackageInfo(context.packageName, 0).versionName
    } catch (e: PackageManager.NameNotFoundException) {
      null
    }
