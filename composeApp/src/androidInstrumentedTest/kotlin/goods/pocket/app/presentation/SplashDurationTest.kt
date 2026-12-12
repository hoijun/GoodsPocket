package goods.pocket.app.presentation

import android.app.Activity
import android.app.Application
import android.os.Bundle
import android.os.SystemClock
import android.view.ViewTreeObserver
import androidx.test.core.app.ActivityScenario
import androidx.test.platform.app.InstrumentationRegistry
import goods.pocket.app.MainActivity
import java.util.concurrent.LinkedBlockingQueue
import java.util.concurrent.TimeUnit
import kotlin.test.assertNotNull
import kotlin.test.assertTrue
import org.junit.Rule
import org.junit.Test

class SplashDurationTest {
    @get:Rule
    val checkpointIsolation = goods.pocket.app.testing.UiCheckpointIsolationRule()

    @Test
    fun initialLaunchWaitsOneSecondButRecreationDoesNotRepeatTheDelay() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        check(context.packageName == "goods.pocket.app.qa")
        val application = context.applicationContext as Application
        val firstDraws = LinkedBlockingQueue<Long>()
        val callback = firstDrawObserver(firstDraws)
        application.registerActivityLifecycleCallbacks(callback)
        try {
            repeat(2) { launch ->
                ActivityScenario.launch(MainActivity::class.java).use { scenario ->
                    val initial =
                        assertNotNull(
                            firstDraws.poll(5, TimeUnit.SECONDS),
                            "Initial frame must appear",
                        )
                    android.util.Log.i(
                        "GoodsPocketSplashQA",
                        "Launch $launch first frame: ${initial}ms",
                    )
                    assertTrue(
                        initial >= 1_000L,
                        "Splash disappeared before one second: ${initial}ms",
                    )
                    scenario.recreate()
                    val recreated =
                        assertNotNull(
                            firstDraws.poll(5, TimeUnit.SECONDS),
                            "Recreated frame must appear",
                        )
                    assertTrue(
                        recreated < 900L,
                        "Recreation must not repeat the splash delay: ${recreated}ms",
                    )
                }
            }
        } finally {
            application.unregisterActivityLifecycleCallbacks(callback)
        }
    }

    private fun firstDrawObserver(firstDraws: LinkedBlockingQueue<Long>) =
        object : Application.ActivityLifecycleCallbacks {
            private var startedAt = 0L

            override fun onActivityPreCreated(activity: Activity, savedInstanceState: Bundle?) {
                if (activity is MainActivity) startedAt = SystemClock.uptimeMillis()
            }

            override fun onActivityCreated(activity: Activity, savedInstanceState: Bundle?) {
                if (activity !is MainActivity) return
                val start = startedAt
                val view = activity.window.decorView
                var recorded = false
                val listener = object : ViewTreeObserver.OnDrawListener {
                    override fun onDraw() {
                        if (recorded) return
                        recorded = true
                        firstDraws.add(SystemClock.uptimeMillis() - start)
                        view.post { view.viewTreeObserver.removeOnDrawListener(this) }
                    }
                }
                view.viewTreeObserver.addOnDrawListener(listener)
            }

            override fun onActivityStarted(activity: Activity) = Unit
            override fun onActivityResumed(activity: Activity) = Unit
            override fun onActivityPaused(activity: Activity) = Unit
            override fun onActivityStopped(activity: Activity) = Unit
            override fun onActivitySaveInstanceState(activity: Activity, outState: Bundle) = Unit
            override fun onActivityDestroyed(activity: Activity) = Unit
        }
}
