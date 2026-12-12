package goods.pocket.app.testing

import android.content.Context
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.rules.TestRule
import org.junit.runner.Description
import org.junit.runners.model.Statement

/** Isolates optional UI restoration without deleting application or business data. */
class UiCheckpointIsolationRule : TestRule {
    override fun apply(base: Statement, description: Description): Statement =
        object : Statement() {
            override fun evaluate() {
                val context = InstrumentationRegistry.getInstrumentation().targetContext
                check(context.packageName == "goods.pocket.app.qa")
                val preferences = context.getSharedPreferences(
                    "ui-restoration",
                    Context.MODE_PRIVATE,
                )
                val previous = preferences.getString("checkpoint-v1", null)
                check(preferences.edit().remove("checkpoint-v1").commit())
                try {
                    base.evaluate()
                } finally {
                    val editor = preferences.edit()
                    if (previous == null) {
                        editor.remove("checkpoint-v1")
                    } else {
                        editor.putString("checkpoint-v1", previous)
                    }
                    check(editor.commit())
                }
            }
        }
}
