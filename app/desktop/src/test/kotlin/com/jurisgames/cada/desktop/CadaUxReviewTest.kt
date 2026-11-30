package com.jurisgames.cada.desktop

import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTextClearance
import com.jurisgames.cada.core.KtNode
import com.jurisgames.cada.core.NodeOptions
import com.jurisgames.cada.core.Platform
import com.jurisgames.cada.ui.CadaApp
import com.jurisgames.cada.ui.today
import org.junit.After
import org.junit.Rule
import org.junit.Test
import java.io.File
import java.nio.file.Files
import java.time.LocalDate

/** The cold UX review of 2026-11-30 (research/ux-review-2026-11-30/cada.md in SelfSustainment), one test per fix. */
class CadaUxReviewTest {
    @get:Rule
    val rule = createComposeRule()

    private val nodes = mutableListOf<KtNode>()

    @After
    fun close() = nodes.forEach { runCatching { it.close() } }

    private fun node(): KtNode {
        val home = Files.createTempDirectory("kt-cada-ux").toFile()
        val options = NodeOptions(Platform.DESKTOP, listOf("ws://127.0.0.1:9"), false, false, "127.0.0.1:0", "", "")
        return KtNode.open(File(home, "identity").path, File(home, "data").path, System.getProperty("kt.worker"), options).also { nodes += it }
    }

    private fun shown(tag: String) = rule.onAllNodes(hasTestTag(tag), useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty()
    private fun waitFor(tag: String) = rule.waitUntil(5_000) { shown(tag) }
    private fun text(t: String) = rule.onAllNodes(hasText(t, substring = true), useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty()
    private fun day(back: Long) = LocalDate.now().minusDays(back).toString()

    private fun homeOpen(n: KtNode, name: String = "Home") = n.createList(null, name).also { File(n.dataDir(), "ui-last-list").writeText(it.id) }

    /** U-K1: a new thing given "A week ago" and every 2 weeks is due in 7 days, not "No schedule yet". */
    @Test
    fun aNewThingWithALastTimeIsDueFromIt() {
        val n = node()
        val l = homeOpen(n)
        rule.setContent { CadaApp(n) }
        waitFor("addThing")
        rule.onNodeWithTag("addThing").performClick()
        waitFor("thingName")
        rule.onNodeWithTag("thingName").performTextInput("Sheets")
        rule.onNodeWithTag("thingEvery").performTextInput("2")
        rule.onNodeWithTag("thingUnit-weeks").performClick()
        rule.onNodeWithTag("thingLast-A week ago").performScrollTo().performClick()
        rule.onNodeWithTag("thingSave").performClick()
        rule.waitUntil(5_000) { n.homeLog(l.id, null).size == 1 }
        val t = n.home(l.id, today()).things.single()
        check(t.next == LocalDate.now().plusDays(7).toString() && t.bucket == "week") { t.toString() } // pinned: due counts from the last time (U-K1)
        check(n.homeLog(l.id, null).single().day == day(7))
    }

    /** U-K1: after Ideas, "When did you last…?" writes the picked days as first times. */
    @Test
    fun ideasAskWhenEachWasLastDone() {
        val n = node()
        val l = homeOpen(n)
        rule.setContent { CadaApp(n) }
        waitFor("emptyIdeas")
        rule.onNodeWithTag("emptyIdeas").performClick()
        waitFor("idea-Change the sheets")
        rule.onNodeWithTag("idea-Change the sheets").performClick()
        rule.onNodeWithTag("ideasAdd").performClick()
        waitFor("first-Change the sheets-A month ago")
        rule.onNodeWithTag("first-Change the sheets-A month ago").performClick()
        rule.onNodeWithTag("firstTimesDone").performClick()
        rule.waitUntil(5_000) { n.homeLog(l.id, null).size == 1 }
        check(n.homeLog(l.id, null).single().day == day(30))
        // pinned: every 2 weeks from 30 days ago = 16 days late
        rule.waitUntil(5_000) { text("16 days late") }
    }

    /** U-K5: Save is never grey; a tap with no name says what is missing, and an empty "Every" means "learn it". */
    @Test
    fun saveSaysWhatIsMissing() {
        val n = node()
        val l = homeOpen(n)
        rule.setContent { CadaApp(n) }
        waitFor("addThing")
        rule.onNodeWithTag("addThing").performClick()
        waitFor("thingSave")
        rule.onNodeWithTag("thingSave").performClick()
        rule.waitUntil(5_000) { text("Type a name") }
        check(shown("thingName")) { "the dialog stays open" }
        rule.onNodeWithTag("thingName").performTextInput("Clean the oven")
        rule.onNodeWithTag("thingSave").performClick()
        rule.waitUntil(5_000) { n.home(l.id, today()).things.isNotEmpty() }
        check(n.home(l.id, today()).things.single().every == 0L) { "empty Every = learned" }
    }

    /** U-K13 + U-K6: a tick done today opens the page instead of logging twice. */
    @Test
    fun aTickDoneTodayOpensThePage() {
        val n = node()
        val l = homeOpen(n)
        val id = n.setThing(l.id, null, "Plants", "do", "", 3, "")
        n.addLog(l.id, id, today(), today(), "", "")
        rule.setContent { CadaApp(n) }
        waitFor("log-Plants")
        rule.onNodeWithTag("log-Plants").performClick()
        waitFor("thingDone")
        check(n.homeLog(l.id, null).size == 1) { "no second log" }
    }

    /** U-K15: a logged purchase can be corrected (its amount here; the day goes through the same Save). */
    @Test
    fun aLoggedTimeCanBeCorrected() {
        val n = node()
        val l = homeOpen(n)
        val id = n.setThing(l.id, null, "Shampoo", "buy", "", 0, "1 L")
        n.addLog(l.id, id, day(2), today(), "1 L", "")
        rule.setContent { CadaApp(n) }
        waitFor("thing-Shampoo")
        rule.onNodeWithTag("thing-Shampoo").performClick()
        waitFor("logEdit-" + day(2))
        rule.onNodeWithTag("logEdit-" + day(2)).performClick()
        waitFor("logEditAmount")
        rule.onNodeWithTag("logEditAmount").performTextClearance()
        rule.onNodeWithTag("logEditAmount").performTextInput("2 L")
        rule.onNodeWithTag("logEditSave").performClick()
        rule.waitUntil(5_000) { n.homeLog(l.id, null).single().amount == "2 L" } // pinned: the typed amount is saved
    }

    /** U-K3: sharing a personal home waits for "Create invite"; Cancel leaves it personal. */
    @Test
    fun sharingWaitsForCreateInvite() {
        val n = node()
        val l = homeOpen(n)
        rule.setContent { CadaApp(n) }
        waitFor("share")
        rule.onNodeWithTag("share").performClick()
        waitFor("shareCancel")
        rule.onNodeWithTag("shareCancel").performClick()
        check(n.groups().first { it.id == l.groupId }.personal) { "still personal after Cancel" }
        check(n.groups().none { !it.personal })
    }

    /** U-K2 (APP-RULES 273): a backup restored on a device in use adds to it; the same file twice adds nothing. */
    @Test
    fun aBackupMergesIntoADeviceInUse() {
        val old = node()
        val a = old.createList(null, "Casa")
        val sheets = old.setThing(a.id, null, "Sheets", "do", "", 14, "")
        old.addLog(a.id, sheets, day(20), today(), "", "")
        old.addLog(a.id, sheets, day(6), today(), "", "")
        val b = old.createList(null, "Mamá")
        old.setThing(b.id, null, "Plants", "do", "", 3, "")
        val file = File(Files.createTempDirectory("kt-bk").toFile(), "cada.ktbackup")
        old.writeBackup(file.path)

        val now = node()
        val c = now.createList(null, "casa")
        val mine = now.setThing(c.id, null, "sheets", "do", "", 14, "")
        now.addLog(c.id, mine, today(), today(), "", "")
        check(!now.isPristine())
        val r = now.mergeBackup(file.readBytes(), null)
        check(r.added == 2u && r.homes == 1u) { r.toString() } // pinned: 2 times into the home here, Mamá is new
        check(now.homeLog(c.id, null).size == 3)
        check(now.lists().map { it.name }.toSet() == setOf("casa", "Mamá"))
        val again = now.mergeBackup(file.readBytes(), null)
        check(again.added == 0u && again.homes == 0u) { "the same file twice adds nothing: $again" }
    }

    /** U-K4 (APP-RULES 276): a deleted home waits under Deleted homes with its count and comes back. */
    @Test
    fun aDeletedHomeComesBack() {
        val n = node()
        val l = n.createList(null, "Casa")
        val t = n.setThing(l.id, null, "Sheets", "do", "", 14, "")
        n.addLog(l.id, t, day(3), today(), "", "")
        n.deleteList(l.id)
        val d = n.deletedHomes().single()
        check(d.list.name == "Casa" && d.times == 1u) { d.toString() } // pinned: the deleted home and its count (rule 276)
        n.restoreList(d.list.groupId, d.list.id)
        check(n.lists().any { it.name == "Casa" } && n.deletedHomes().isEmpty()) // pinned: Put back brings it back
    }

    /** U-K8: the Spanish export reads in Spanish Excel: byte order mark, ";" and Spanish words. */
    @Test
    fun theSpanishExportSplitsInSpanishExcel() {
        val n = node()
        val l = n.createList(null, "Casa")
        val t = n.setThing(l.id, null, "Baño", "do", "", 7, "")
        n.addLog(l.id, t, day(1), today(), "", "")
        val csv = n.exportCsv(l.id, true)
        check(csv.startsWith("﻿Día;Qué;Tipo;Lugar;Cantidad;Nota;Quién\n")) { csv.take(60) } // pinned: U-K8 header
        check(csv.lines()[1].split(";")[2] == "\"Para hacer\"") { csv.lines()[1] }
    }

    /** U-K9 (APP-RULES 275): one name for each link action everywhere, and the engine's summary says "homes". */
    @Test
    fun linkActionsHaveOneNameEach() {
        val ui = File("../shared/src/com/jurisgames/cada/ui").listFiles()!!.filter { it.extension == "kt" && it.name != "Strings.kt" }.joinToString("\n") { it.readText() }
        // pinned: APP-RULES 275 wording (the engine's "homes" summary is checked in crates/kt-tasks/tests/linking.rs)
        for (old in listOf("Link to my other device", "Link another device", "Link to my own other")) check(old !in ui) { "old link wording left: $old" }
    }
}
