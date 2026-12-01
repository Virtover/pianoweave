package com.lumenchord.pianoweave

import android.app.Activity
import android.content.Intent
import android.os.Bundle

/**
 * The browser's way back from a payment page. Anyone may open the link, so nothing in it is read: it only brings
 * the app to the front, where MainActivity's onResume asks the server how the payment stands.
 */
class BillingReturnActivity : Activity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // On top of the app's own task there is a screen to return to; otherwise the app was closed meanwhile
        if (isTaskRoot) {
            packageManager.getLaunchIntentForPackage(packageName)
                ?.let { startActivity(it.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
        }
        finish()
    }
}
