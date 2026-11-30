package com.jurisgames.cada.desktop

import androidx.compose.ui.graphics.toAwtImage
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.isRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.runDesktopComposeUiTest
import com.jurisgames.cada.core.KtNode
import com.jurisgames.cada.core.NodeOptions
import com.jurisgames.cada.core.Platform
import com.jurisgames.cada.ui.CadaApp
import com.jurisgames.cada.ui.homeHue
import com.jurisgames.cada.ui.today
import org.junit.Test
import java.io.File
import java.nio.file.Files
import java.time.LocalDate

/**
 * Phone-sized pictures of a lived-in home for a review (-Pshots=<folder>); skipped otherwise.
 * Also checks the phone layout keeps the "Add something" bar on screen.
 */
@OptIn(ExperimentalTestApi::class)
class PhoneShotsTest {
    // -Pstore: Google Play size (1080x1920 at a phone's 2.625 density) instead of the 412x860 review size
    private val store = System.getProperty("kt.shots.store") == "true"
    // sample names in the language the shots are taken in (-Plang=es for the Spanish store listing)
    private val es = System.getProperty("kt.lang") == "es"
    private fun t(en: String, sp: String) = if (es) sp else en
    private val out = System.getProperty("kt.shots")?.takeIf { it.isNotBlank() }?.let { File(it).apply { mkdirs() } }

    @Test
    fun phone() = flow(if (store) 1080 else 412, if (store) 1920 else 860, fit = false)

    /** APP-RULES 196: the same screens on a small phone (360 dp), every fixed button wholly on screen (PhoneFit.kt). */
    @Test
    fun everyButtonFitsASmallPhone() { if (!store) flow(360, 760, fit = true) }

    private fun day(back: Long) = LocalDate.now().minusDays(back).toString()

    private fun flow(w: Int, h: Int, fit: Boolean) = runDesktopComposeUiTest(width = w, height = h) {
        val problems = mutableListOf<String>()
        val home = Files.createTempDirectory("kt-phone").toFile()
        val n = KtNode.open(File(home, "identity").path, File(home, "data").path, System.getProperty("kt.worker"),
            NodeOptions(Platform.DESKTOP, listOf("ws://127.0.0.1:9"), false, false, "127.0.0.1:0", "", ""))
        val l = n.createList(null, t("Home", "Casa"))
        n.setListStyle(l.id, homeHue(0), 1u, null)
        val sheets = n.setThing(l.id, null, t("Change the sheets", "Cambiar las sábanas"), "do", t("Bedroom", "Dormitorio"), 14, "")
        val shampoo = n.setThing(l.id, null, t("Shampoo", "Shampoo"), "buy", t("Bathroom", "Baño"), 0, "1 L")
        val plants = n.setThing(l.id, null, t("Water the plants", "Regar las plantas"), "do", "", 3, "")
        val fridge = n.setThing(l.id, null, t("Clean the fridge", "Limpiar la heladera"), "do", t("Kitchen", "Cocina"), 30, "")
        val paper = n.setThing(l.id, null, t("Toilet paper", "Papel higiénico"), "buy", t("Bathroom", "Baño"), 0, "")
        val filter = n.setThing(l.id, null, t("Change the water filter", "Cambiar el filtro de agua"), "do", t("Kitchen", "Cocina"), 60, "")
        n.setThing(l.id, null, t("Smoke alarm battery", "Pila del detector de humo"), "do", "", 365, "")
        for (d in listOf(47L, 31L, 16L)) n.addLog(l.id, sheets, day(d), today(), "", "")
        for (d in listOf(95L, 63L, 33L)) n.addLog(l.id, shampoo, day(d), today(), "1 L", "")
        n.addLog(l.id, plants, day(2), today(), "", "")
        n.addLog(l.id, fridge, day(24), today(), "", "")
        for (d in listOf(30L, 17L, 4L)) n.addLog(l.id, paper, day(d), today(), "", "")
        n.addLog(l.id, filter, day(12), today(), "", "")
        File(n.dataDir(), "ui-last-list").writeText(l.id)
        setContent {
            if (store) androidx.compose.runtime.CompositionLocalProvider(androidx.compose.ui.platform.LocalDensity provides androidx.compose.ui.unit.Density(2.625f)) { CadaApp(n) }
            else CadaApp(n)
        }
        waitUntil(timeoutMillis = 5_000) { onAllNodes(hasTestTag("bucket-late"), useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty() }
        check(onAllNodes(hasTestTag("addThing")).fetchSemanticsNodes().isNotEmpty()) { "the Add bar is there on a phone" }
        fun shot(name: String) {
            // APP-RULE 225: a store picture is fit-checked too, so a broken label never goes public
            if (fit || store) problems += buttonsFit(w, name, OPEN_LISTS[name] ?: 0)
            if (fit) return
            val o = out ?: return
            waitForIdle()
            val roots = onAllNodes(isRoot())
            val count = roots.fetchSemanticsNodes().size
            val base = roots[0].captureToImage().toAwtImage()
            val img = java.awt.image.BufferedImage(base.getWidth(null), base.getHeight(null), java.awt.image.BufferedImage.TYPE_INT_RGB)
            val g = img.createGraphics()
            g.drawImage(base, 0, 0, null)
            for (i in 1 until count) {
                val top = roots[i].captureToImage().toAwtImage()
                g.color = java.awt.Color(0, 0, 0, 90)
                g.fillRect(0, 0, img.width, img.height)
                g.drawImage(top, (img.width - top.getWidth(null)) / 2, (img.height - top.getHeight(null)) / 2, null)
            }
            g.dispose()
            javax.imageio.ImageIO.write(img, "png", File(o, (if (store) "store-" else "phone-") + "$name.png"))
        }
        shot("1-home")
        onAllNodes(hasTestTag("thing-" + t("Shampoo", "Shampoo")))[0].performClick()
        waitUntil(timeoutMillis = 5_000) { onAllNodes(hasTestTag("thingHow"), useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty() }
        shot("2-thing")
        onAllNodes(hasTestTag("thingDone"))[0].performClick()
        onAllNodes(hasTestTag("addThing"))[0].performClick()
        waitUntil(timeoutMillis = 5_000) { onAllNodes(hasTestTag("thingName"), useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty() }
        // U-K20: a typed name and the "Last time" row, as a person sees it while adding
        onAllNodes(hasTestTag("thingName"))[0].performTextInput(t("Descale the kettle", "Descalcificar la pava"))
        onAllNodes(hasTestTag("thingEvery"))[0].performTextInput("3")
        onAllNodes(hasTestTag("thingUnit-months"))[0].performClick()
        shot("3-add")
        onAllNodes(hasText(t("Cancel", "Cancelar")))[0].performClick()
        // U-K20: the Ideas sheet, one of the listing's promises
        onAllNodes(hasTestTag("ideas"))[0].performClick()
        waitUntil(timeoutMillis = 5_000) { onAllNodes(hasTestTag("ideasAdd"), useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty() }
        onAllNodes(hasTestTag("idea-Clean the bathroom"))[0].performClick()
        onAllNodes(hasTestTag("idea-Toothpaste"))[0].performClick()
        shot("4-ideas")
        n.close()
        check(problems.isEmpty()) { problems.joinToString("\n") }
    }

    // sideways-scrolling rows each screen may have (open-ended lists only, APP-RULES 196)
    private val OPEN_LISTS = mapOf<String, Int>()
}
