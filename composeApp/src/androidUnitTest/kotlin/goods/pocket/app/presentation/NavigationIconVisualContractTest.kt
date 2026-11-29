package goods.pocket.app.presentation

import java.io.File
import javax.xml.parsers.DocumentBuilderFactory
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import org.w3c.dom.Element

class NavigationIconVisualContractTest {
    private val module = listOf(File("."), File("composeApp")).first {
        it.resolve("src/commonMain").isDirectory
    }
    private val svgDir = module.canonicalFile.parentFile.resolve("design/icons")
    private val drawables = module.resolve("src/commonMain/composeResources/drawable")
    private fun path(file: File): Element = DocumentBuilderFactory.newInstance()
        .newDocumentBuilder().parse(file).getElementsByTagName("path").item(0) as Element

    @Test
    fun packagedIconsMatchSourceGeometryAndPaint() {
        val sources = svgDir.listFiles().orEmpty().filter { it.extension == "svg" }
        assertTrue(sources.isNotEmpty())
        for (source in sources) {
            val svg = path(source)
            val vector = path(drawables.resolve("ic_${source.nameWithoutExtension}.xml"))
            assertEquals(
                svg.getAttribute("d"),
                vector.getAttribute("android:pathData"),
                source.name,
            )
            assertEquals(
                svg.getAttribute("stroke-width"),
                vector.getAttribute("android:strokeWidth"),
                source.name,
            )
            assertEquals(
                svg.getAttribute("fill") == "black",
                vector.hasAttribute("android:fillColor"),
                source.name,
            )
        }
    }

    @Test
    fun eachDestinationHasAnOutlineAndFilledSelection() {
        for (name in listOf("home", "cube", "calendar", "user")) {
            assertEquals("none", path(svgDir.resolve("$name.svg")).getAttribute("fill"))
            assertEquals("black", path(svgDir.resolve("${name}_selected.svg")).getAttribute("fill"))
        }
    }
}
