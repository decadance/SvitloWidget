package app.svitlograf

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w411dp-h891dp-xxhdpi")
class QaWidgetMatrixTest : WidgetMatrix(File(System.getProperty("user.dir"), "build/qa"), { name ->
    QaWidgetMatrixTest::class.java.getResource("/$name")!!.readText()
}) {
    override val ctx: Context get() = ApplicationProvider.getApplicationContext()

    override fun configure(qualifiers: String, scale: Float) {
        RuntimeEnvironment.setQualifiers(qualifiers)
        RuntimeEnvironment.setFontScale(scale)
    }
}
