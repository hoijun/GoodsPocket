package goods.pocket.app

import android.content.Intent
import android.os.Bundle
import android.os.SystemClock
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.Box
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.testTagsAsResourceId
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import goods.pocket.app.data.initializeAndroidDatabaseContext
import goods.pocket.app.data.notification.AndroidNotificationPermissionHost
import goods.pocket.app.data.notification.NotificationOpenInbox
import goods.pocket.app.data.notification.consumeReminderOpenTarget

private const val SPLASH_DURATION_MILLIS = 1_000L

class MainActivity : ComponentActivity() {
    private lateinit var notificationPermissionHost: AndroidNotificationPermissionHost

    override fun onCreate(savedInstanceState: Bundle?) {
        val startedAt = SystemClock.uptimeMillis()
        val splash = installSplashScreen()
        if (savedInstanceState == null) {
            splash.setKeepOnScreenCondition {
                SystemClock.uptimeMillis() - startedAt < SPLASH_DURATION_MILLIS
            }
        }
        initializeAndroidDatabaseContext(this)
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        notificationPermissionHost = AndroidNotificationPermissionHost(this)
        publishReminderTarget(intent)

        setContent {
            // QA 실행기가 접근성 설명과 별개로 Compose 터치 영역을 찾도록 한다.
            if (packageName.endsWith(".qa")) {
                Box(Modifier.semantics { testTagsAsResourceId = true }) { App() }
            } else {
                App()
            }
        }
    }

    override fun onResume() {
        super.onResume()
        notificationPermissionHost.onResume()
    }

    override fun onDestroy() {
        notificationPermissionHost.onDestroy()
        super.onDestroy()
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        publishReminderTarget(intent)
    }

    private fun publishReminderTarget(intent: Intent) {
        consumeReminderOpenTarget(this, intent)?.let(NotificationOpenInbox::publish)
    }
}
