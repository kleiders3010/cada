package com.jurisgames.cada.desktop

import java.io.File
import org.junit.Test

/** Source guards for the cold UX review rules (APP-RULES 136-146). */
class UxGuardsTest {
    /** APP-RULES 137: what an exception says reaches the screen only through userError (the pattern is built, rule 130). */
    @Test
    fun errorsReachTheScreenOnlyThroughUserError() {
        // any name, not only e/it/err: Cada U-K10 found `failed.message` on screen in BackupPassword.kt
        val raw = Regex("\\b[A-Za-z_][A-Za-z0-9_]*\\." + "mess" + "age\\b")
        val roots = listOf("../shared/src", "../android/src/main/java").map(::File)
        val found = mutableListOf<String>()
        var files = 0
        for (root in roots) root.walkTopDown().filter { it.extension == "kt" && it.name !in setOf("Strings.kt", "kt_ffi.kt", "Measure.kt") }.forEach { f ->
            files++
            // A log line (stderr, Android log) is not the screen.
            f.readLines().forEachIndexed { i, line -> if (raw.containsMatchIn(line) && "System.err" !in line && "Log." !in line) found += "${f.name}:${i + 1}: ${line.trim()}" }
        }
        check(files > 15) { "scanned only $files files: is the scan looking in the right folders?" }
        check(found.isEmpty()) { "raw exception text on screen:\n" + found.joinToString("\n") }
    }

    /**
     * Sobres safety audit 2026-11-24 S4-1: the budget menu offered "Undo someone's changes…", but history.rs undo_by
     * only walked the task tree, so it always said "Nothing to undo". Cada keeps things and log entries in the
     * "thing" / "log" maps (things.rs): the menu item may be offered only while undo knows both maps.
     */
    @Test
    fun homeOffersNoUndoThatCannotUndoItsEntries() {
        val screen = File("../shared/src/com/jurisgames/cada/ui/Things.kt")
        val history = File("../../crates/kt-tasks/src/history.rs")
        check(screen.isFile && history.isFile) { "moved? ${screen.absolutePath} / ${history.absolutePath}" }
        val offered = "menuUndo" in screen.readText()
        val h = history.readText()
        val knows = "\"thing\"" in h && "\"log\"" in h // pinned: things.rs map names
        check(!offered || knows) { "Things.kt offers undo (menuUndo) but history.rs undo_by doesn't walk the \"thing\" and \"log\" maps" }
    }
}
