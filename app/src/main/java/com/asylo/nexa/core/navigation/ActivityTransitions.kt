package com.asylo.nexa.core.navigation

import android.app.Activity
import android.app.ActivityOptions
import android.content.Intent
import android.os.Build
import androidx.annotation.AnimRes

// Replacements for the deprecated Activity.overridePendingTransition.

/** Starts [intent] with a custom enter/exit animation. Works on all API levels. */
fun Activity.startActivityWithAnimation(intent: Intent, @AnimRes enterAnim: Int, @AnimRes exitAnim: Int) {
    val options = ActivityOptions.makeCustomAnimation(this, enterAnim, exitAnim)
    startActivity(intent, options.toBundle())
}

/** Finishes this activity with a custom close animation. */
fun Activity.finishWithAnimation(@AnimRes enterAnim: Int, @AnimRes exitAnim: Int) {
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
        overrideActivityTransition(Activity.OVERRIDE_TRANSITION_CLOSE, enterAnim, exitAnim)
        finish()
    } else {
        finish()
        @Suppress("DEPRECATION")
        overridePendingTransition(enterAnim, exitAnim)
    }
}
