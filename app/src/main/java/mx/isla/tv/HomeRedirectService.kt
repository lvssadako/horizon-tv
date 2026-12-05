package mx.isla.tv

import android.accessibilityservice.AccessibilityService
import android.content.Intent
import android.os.SystemClock
import android.view.accessibility.AccessibilityEvent

internal const val GOOGLE_TV_PACKAGE = "com.google.android.apps.tv.launcherx"
internal const val ACTION_SHOW_ISLA_HOME = "mx.isla.tv.action.SHOW_HOME"

class HomeRedirectService : AccessibilityService() {
    private val data by lazy { LauncherData(applicationContext) }
    private var lastRedirect: Long? = null

    override fun onAccessibilityEvent(event: AccessibilityEvent) {
        if (event.eventType != AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED ||
            event.packageName?.toString() != GOOGLE_TV_PACKAGE ||
            event.className?.toString() != "$GOOGLE_TV_PACKAGE.home.HomeActivity" ||
            !data.redirectHome
        ) return

        val now = SystemClock.elapsedRealtime()
        val previous = lastRedirect
        if (previous != null && now - previous < 750) return
        lastRedirect = now
        startActivity(
            Intent(this, MainActivity::class.java)
                .setAction(ACTION_SHOW_ISLA_HOME)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or
                    Intent.FLAG_ACTIVITY_SINGLE_TOP),
        )
    }

    override fun onInterrupt() = Unit
}
