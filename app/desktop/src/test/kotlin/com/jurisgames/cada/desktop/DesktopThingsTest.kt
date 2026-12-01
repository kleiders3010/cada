package com.jurisgames.cada.desktop

import androidx.compose.ui.graphics.toAwtImage
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextClearance
import androidx.compose.ui.test.performTextInput
import com.jurisgames.cada.core.KtNode
import com.jurisgames.cada.core.NodeOptions
import com.jurisgames.cada.core.Platform
import com.jurisgames.cada.ui.CadaApp
import com.jurisgames.cada.ui.everyText
import com.jurisgames.cada.ui.today
import com.jurisgames.cada.ui.tr
import org.junit.After
import org.junit.Rule
import org.junit.Test
import java.io.File
import java.nio.file.Files
import java.time.LocalDate

/**
 * The home screens driven like a person would (docs/CADA-DESIGN.md): first launch starts a home, the ideas add
 * things in one go, ✓ logs today with Undo, a thing's page shows how often it is done, late things come first.
 * What the screen shows is checked against the engine. No network.
 */
class DesktopThingsTest {
    @get:Rule
    val rule = createComposeRule()

    private val nodes = mutableListOf<KtNode>()

    @After
    fun close() = nodes.forEach { runCatching { it.close() } }

    private fun node(): KtNode {
        val home = Files.createTempDirectory("kt-cada").toFile()
        val options = NodeOptions(Platform.DESKTOP, listOf("ws://127.0.0.1:9"), false, false, "127.0.0.1:0", "", "")
        return KtNode.open(File(home, "identity").path, File(home, "data").path, System.getProperty("kt.worker"), options).also { nodes += it }
    }

    private fun shown(tag: String) = rule.onAllNodes(hasTestTag(tag), useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty()
    private fun waitFor(tag: String) = rule.waitUntil(5_000) { shown(tag) }
    private fun gone(tag: String) = rule.waitUntil(5_000) { !shown(tag) }
    private fun text(t: String) = rule.onAllNodes(hasText(t, substring = true), useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty()

    private val out = System.getProperty("kt.shots")?.takeIf { it.isNotBlank() }?.let { File(it).apply { mkdirs() } }
    private fun shot(name: String) {
        val o = out ?: return
        rule.waitForIdle()
        val roots = rule.onAllNodes(androidx.compose.ui.test.isRoot())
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
        javax.imageio.ImageIO.write(img, "png", File(o, "cada-$name.png"))
    }

    private fun day(back: Long) = LocalDate.now().minusDays(back).toString()

    @Test
    fun intervalsReadInTheLargestUnit() {
        // the largest unit that divides the days (design decision: months are 30 days, years 365)
        val want = mapOf(1L to "every day", 14L to "every 2 weeks", 7L to "every week", 90L to "every 3 months", 365L to "every year", 730L to "every 2 years", 10L to "every 10 days") // pinned: unit rule
        for ((d, s) in want) check(everyText(d) == s) { "$d -> ${everyText(d)}" }
    }

    @Test
    fun firstLaunchIdeasLogUndo() {
        val n = node()
        rule.setContent { CadaApp(n) }
        waitFor("firstStart")
        shot("0-first")
        rule.onNodeWithTag("firstStart").performClick()
        waitFor("emptyHome")
        val l = n.lists().single()
        check(l.name == "My home")
        rule.onNodeWithTag("emptyIdeas").performClick()
        waitFor("idea-Change the sheets")
        rule.onNodeWithTag("idea-Change the sheets").performClick()
        rule.onNodeWithTag("idea-Shampoo").performScrollTo().performClick()
        shot("1-ideas")
        rule.onNodeWithTag("ideasAdd").performClick()
        waitFor("thing-Change the sheets")
        waitFor("firstTimesDone") // U-K1: Ideas ask when each was last done; Done leaves them as they are
        rule.onNodeWithTag("firstTimesDone").performClick()
        check(shown("bucket-first")) { "a thing with a frequency and no first time waits under its own heading" }
        val things = n.home(l.id, today()).things
        check(things.map { it.name }.toSet() == setOf("Change the sheets", "Shampoo")) { things.toString() }
        check(things.first { it.name == "Change the sheets" }.every == 14L) { "pinned: the sheets idea is every 2 weeks" }
        check(things.first { it.name == "Shampoo" }.let { it.kind == "buy" && it.every == 0L }) { "shampoo is learned from purchases" }
        check(text("Tap ✓ when you buy it")) { "a thing never bought says what to do" }

        // one tap logs today; Undo takes it back
        rule.onNodeWithTag("log-Change the sheets").performClick()
        rule.waitUntil(5_000) { n.homeLog(l.id, null).size == 1 }
        check(n.homeLog(l.id, null).single().day == today())
        rule.waitUntil(5_000) { text("Done today: Change the sheets") }
        val sheets = n.home(l.id, today()).things.first { it.name == "Change the sheets" }
        check(sheets.next == LocalDate.now().plusDays(14).toString() && sheets.bucket == "later") { sheets.toString() }
        shot("2-logged")
        rule.onNodeWithText("Undo").performClick()
        rule.waitUntil(5_000) { n.homeLog(l.id, null).isEmpty() }
    }

    @Test
    fun lateFirstAndAThingsPage() {
        val n = node()
        val l = n.createList(null, "Home")
        val sheets = n.setThing(l.id, null, "Sheets", "do", "Bedroom", 14, "")
        val shampoo = n.setThing(l.id, null, "Shampoo", "buy", "Bathroom", 0, "1 L")
        val plants = n.setThing(l.id, null, "Plants", "do", "", 3, "")
        n.addLog(l.id, sheets, day(19), today(), "", "") // next 5 days ago
        n.addLog(l.id, shampoo, day(70), today(), "1 L", "")
        n.addLog(l.id, shampoo, day(40), today(), "1 L", "") // learned 30: next in 20 days... from day 40 -> 10 days late
        n.addLog(l.id, plants, day(1), today(), "", "") // next in 2 days
        File(n.dataDir(), "ui-last-list").writeText(l.id)
        rule.setContent { CadaApp(n) }
        waitFor("bucket-late")
        // pinned: Shampoo 10 days late, Sheets 5 days late (most late first), Plants this week
        val h = n.home(l.id, today()).things
        check(h.map { it.name } == listOf("Shampoo", "Sheets", "Plants")) { h.map { it.name to it.daysLeft }.toString() }
        check(text(tr("Probably running low ({n} days)", "n" to 10)) && text("5 days late")) { "late lines: a buy is running low, a chore is late (U-K17)" } // n>=2: 10 days
        check(com.jurisgames.cada.ui.learnedText(31) == tr("about every month") && com.jurisgames.cada.ui.learnedText(30) == tr("every month") && com.jurisgames.cada.ui.learnedText(45) == tr("every {n} days", "n" to 45)) { "pinned: within 10% of a month reads about every month" } // n>=2: 45 days
        check(text("Next: in 2 days")) { "this week line" }
        check(shown("bucket-week") && !shown("bucket-later"))
        shot("3-home")

        // filters: To buy shows only Shampoo; a room chip narrows further
        rule.onNodeWithTag("kind-buy").performClick()
        gone("thing-Sheets")
        check(shown("thing-Shampoo"))
        rule.onNodeWithTag("kind-all").performClick()
        rule.onNodeWithTag("room-Bedroom").performClick()
        gone("thing-Shampoo")
        // a picked room renames every thing in it at once (U-K21), and Undo puts the old name back
        rule.onNodeWithTag("renameRoom").performClick()
        waitFor("roomName")
        rule.onNodeWithTag("roomName").performTextClearance()
        rule.onNodeWithTag("roomName").performTextInput("Dormitorio")
        rule.onNodeWithTag("roomNameSave").performClick()
        waitFor("room-Dormitorio")
        check(n.home(l.id, today()).things.none { it.room == "Bedroom" }) { "pinned: rename moves every thing of the room made above" }
        rule.onNodeWithText(tr("Undo")).performClick()
        waitFor("room-Bedroom")
        waitFor("thing-Shampoo") // the filter on a room that no longer exists lets go

        // the thing's page: learned interval, history, delete a log with Undo
        rule.onNodeWithTag("thing-Shampoo").performClick()
        waitFor("thingHow")
        check(text("Learned from your log: every month")) { "pinned: a 30-day gap reads as every month" }
        check(text("2 times"))
        shot("4-thing")
        rule.onNodeWithTag("logDelete-" + day(40)).performClick()
        rule.waitUntil(5_000) { n.homeLog(l.id, shampoo).size == 1 }
        rule.onNodeWithTag("thingDone").performClick()
        rule.onNodeWithText("Undo").performClick()
        rule.waitUntil(5_000) { n.homeLog(l.id, shampoo).size == 2 }
    }

    @Test
    fun addEditAndDeleteAThing() {
        val n = node()
        val l = n.createList(null, "Home")
        File(n.dataDir(), "ui-last-list").writeText(l.id)
        rule.setContent { CadaApp(n) }
        waitFor("addThing")
        rule.onNodeWithTag("addThing").performClick()
        waitFor("thingName")
        rule.onNodeWithTag("thingName").performTextInput("Water filter")
        rule.onNodeWithTag("thingEvery").performTextInput("2")
        rule.onNodeWithTag("thingUnit-months").performClick()
        rule.onNodeWithTag("thingRoom").performTextInput("Kitchen")
        shot("5-add")
        rule.onNodeWithTag("thingSave").performClick()
        waitFor("thing-Water filter")
        val t = n.home(l.id, today()).things.single()
        check(t.every == 60L && t.room == "Kitchen" && t.kind == "do") { t.toString() }

        // a buy thing with no number: learned
        rule.onNodeWithTag("addThing").performClick()
        waitFor("thingName")
        rule.onNodeWithTag("thingKind-buy").performClick()
        rule.onNodeWithTag("thingName").performTextInput("Coffee")
        rule.onNodeWithTag("thingSave").performClick()
        waitFor("thing-Coffee")
        check(n.home(l.id, today()).things.first { it.name == "Coffee" }.let { it.every == 0L && it.kind == "buy" })

        // edit, then delete with Undo
        rule.onNodeWithTag("thing-Water filter").performClick()
        rule.onNodeWithTag("thingEdit").performClick()
        waitFor("thingEvery")
        rule.onNodeWithTag("thingUnit-weeks").performClick()
        rule.onNodeWithTag("thingSave").performClick()
        rule.waitUntil(5_000) { n.home(l.id, today()).things.first { it.name == "Water filter" }.every == 14L }
        rule.onNodeWithTag("thing-Water filter").performClick()
        rule.onNodeWithTag("thingDelete").performClick()
        gone("thing-Water filter")
        rule.onNodeWithText("Undo").performClick()
        waitFor("thing-Water filter")
    }

    @Test
    fun spanish() {
        com.jurisgames.cada.ui.Lang.spanish = true
        try {
            val n = node()
            rule.setContent { CadaApp(n) }
            waitFor("firstStart")
            rule.onNodeWithTag("firstStart").performClick()
            waitFor("emptyIdeas")
            check(n.lists().single().name == "Mi casa")
            rule.onNodeWithTag("emptyIdeas").performClick()
            waitFor("idea-Change the sheets")
            check(text("Cambiar las sábanas") && text("cada 2 semanas")) { "pinned: ideas in Spanish" }
            rule.onNodeWithTag("idea-Change the sheets").performClick()
            rule.onNodeWithTag("ideasAdd").performClick()
            waitFor("thing-Cambiar las sábanas")
            rule.onNodeWithTag("firstTimesDone").performClick() // U-K1: the "when did you last" sheet after Ideas
            check(n.home(n.lists().single().id, today()).things.single().room == "Dormitorio")
            check(text("Cada 2 semanas · tocá ✓ cuando lo hagas")) { "pinned: the first-time hint after the interval" }
        } finally {
            com.jurisgames.cada.ui.Lang.spanish = false
        }
    }
}

private fun androidx.compose.ui.test.junit4.ComposeContentTestRule.onNodeWithText(t: String) = onNode(hasText(t), useUnmergedTree = true)
