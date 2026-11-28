package com.jurisgames.cada.desktop

import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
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

/**
 * A shared home on two devices: Alex makes it and invites Sam; both log things at the same time while apart; after
 * they sync, both see the same home list, every log entry once, and who logged each. Two nodes and a local loopback
 * relay; nothing leaves this machine.
 */
class DesktopThingsSyncTest {
    @get:Rule
    val rule = createComposeRule()

    private val port = 18800 + (ProcessHandle.current().pid() % 300).toInt()
    private val relay: Process = ProcessBuilder(System.getProperty("kt.cli"), "relay", "--port", port.toString()).redirectErrorStream(true).start().also {
        it.inputStream.bufferedReader().readLine()
    }
    private val nodes = mutableListOf<KtNode>()

    @After
    fun stop() {
        nodes.forEach { runCatching { it.close() } }
        relay.destroyForcibly()
    }

    private fun node(tag: String): KtNode {
        val home = Files.createTempDirectory("kt-$tag").toFile()
        val options = NodeOptions(Platform.DESKTOP, listOf("ws://127.0.0.1:$port"), false, false, "127.0.0.1:0", tag, "")
        return KtNode.open(File(home, "identity").path, File(home, "data").path, System.getProperty("kt.worker"), options).also { nodes += it }
    }

    private fun until(what: String, seconds: Int = 180, ok: () -> Boolean) {
        val deadline = System.currentTimeMillis() + seconds * 1000L
        while (!ok()) {
            check(System.currentTimeMillis() < deadline) { what }
            nodes.forEach { it.syncNow() }
        }
    }

    @Test
    fun twoPeopleLogAtOnce() {
        val a = node("alex")
        val b = node("sam")
        a.setDisplayName("Alex")
        b.setDisplayName("Sam")
        val home = a.createList(null, "Home")
        val sheets = a.setThing(home.id, null, "Sheets", "do", "", 14, "")
        val shampoo = a.setThing(home.id, null, "Shampoo", "buy", "", 0, "")
        val shared = a.shareList(home.id)
        val invite = a.invite(shared.groupId, 7u)
        a.syncNow()
        b.joinCode(invite.link)
        fun bList() = b.lists().find { it.name == "Home" }
        until("Sam never got the home") { bList()?.let { l -> runCatching { b.home(l.id, today()).things.size == 2 }.getOrDefault(false) } == true }
        val bl = bList()!!

        // Both log while apart (no sync between the two entries).
        a.addLog(shared.id, sheets, today(), today(), "", "")
        b.addLog(bl.id, shampoo, LocalDate.now().minusDays(3).toString(), today(), "1 L", "")
        until("the two entries never met") { a.homeLog(shared.id, null).size == 2 && b.homeLog(bl.id, null).size == 2 }

        val ha = a.home(shared.id, today())
        val hb = b.home(bl.id, today())
        check(ha == hb) { "both devices show the same home:\n$ha\n$hb" }
        check(b.homeLog(bl.id, null).map { it.by }.toSet() == setOf("Alex", "Sam")) { "who logged each entry travels with it" }

        // Sam's screen shows the shared home, and the thing's page says Alex logged the sheets.
        rule.setContent { CadaApp(b) }
        rule.waitUntil(10_000) { rule.onAllNodes(hasTestTag("thing-Sheets"), useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty() }
        rule.onNodeWithTag("thing-Sheets").performClick()
        rule.waitUntil(5_000) { rule.onAllNodes(hasText("Alex", substring = true), useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty() }
    }
}
