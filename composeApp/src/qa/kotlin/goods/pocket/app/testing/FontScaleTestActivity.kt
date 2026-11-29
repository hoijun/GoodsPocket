package goods.pocket.app.testing

import android.content.Context
import android.content.res.Configuration
import androidx.activity.ComponentActivity

/** Keeps modal windows at the same font scale without mutating device-wide test settings. */
class FontScaleTestActivity : ComponentActivity() {
    override fun attachBaseContext(newBase: Context) {
        val configuration = Configuration(newBase.resources.configuration).apply {
            fontScale = 2f
        }
        super.attachBaseContext(newBase.createConfigurationContext(configuration))
    }
}
