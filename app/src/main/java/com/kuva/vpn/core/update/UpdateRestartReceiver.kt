package com.kuva.vpn.core.update

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent

/**
 * patch 290: reopens the app after an IN-APP self-update finishes.
 *
 * The system fires MY_PACKAGE_REPLACED at the app itself after any in-place
 * package replace (Play update, adb install, our own PackageInstaller
 * session). We must only react to OUR OWN update flow: [GitHubUpdater] sets
 * the `pending_self_update` flag immediately before commit() — if this flag
 * is not set, the broadcast is ignored (a Play update must never surprise-
 * launch the app).
 *
 * Data (prefs included) survives the replace, so the flag set by the OLD
 * build is readable here in the NEW build. Background activity start from
 * this receiver is allowed for MY_PACKAGE_REPLACED on stock Android; OEM
 * ROMs with stricter rules may still block it, in which case the user just
 * taps Open on the system's "App installed" screen — no harm done.
 */
class UpdateRestartReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != Intent.ACTION_MY_PACKAGE_REPLACED) return
        val prefs = context.getSharedPreferences(
            GitHubUpdater.PREFS_SELF_UPDATE, Context.MODE_PRIVATE)
        if (!prefs.getBoolean(GitHubUpdater.KEY_PENDING, false)) return
        // consume the flag first: even if the launch below fails, the next
        // unrelated replace must never auto-open the app
        prefs.edit().remove(GitHubUpdater.KEY_PENDING).apply()

        // same package, explicit component: no receiver-exported concerns
        val launch = context.packageManager.getLaunchIntentForPackage(
            context.packageName)
        if (launch != null) {
            launch.addFlags(
                Intent.FLAG_ACTIVITY_NEW_TASK or
                Intent.FLAG_ACTIVITY_BROUGHT_TO_FRONT or
                Intent.FLAG_ACTIVITY_RESET_TASK_IF_NEEDED
            )
            runCatching { context.startActivity(launch) }
        }
    }
}
