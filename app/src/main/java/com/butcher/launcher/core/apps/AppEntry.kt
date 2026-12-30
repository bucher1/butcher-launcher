package com.butcher.launcher.core.apps

import android.content.ComponentName
import android.graphics.drawable.Drawable

internal data class AppEntry(
    val packageName: String,
    val activityName: String,
    val label: String,
    val icon: Drawable?,
) {
    val componentName: ComponentName get() = ComponentName(packageName, activityName)
}
