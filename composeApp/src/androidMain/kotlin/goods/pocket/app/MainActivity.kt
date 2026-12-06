package goods.pocket.app

import android.os.Bundle
import android.os.SystemClock
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import goods.pocket.app.data.initializeAndroidDatabaseContext

private const val SPLASH_DURATION_MILLIS = 1_000L

class MainActivity : ComponentActivity() {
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

        setContent {
            App()
        }
    }
}
