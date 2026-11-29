package goods.pocket.app.testing

import androidx.test.runner.AndroidJUnitRunner

class GoodsPocketTestRunner : AndroidJUnitRunner() {
    override fun onStart() {
        check(targetContext.packageName == "goods.pocket.app.qa") {
            "Device tests require the isolated GoodsPocket QA application"
        }
        super.onStart()
    }
}
