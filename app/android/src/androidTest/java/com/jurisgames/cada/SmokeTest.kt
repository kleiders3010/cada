package com.jurisgames.cada

import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.jurisgames.cada.ui.today
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** Headless emulator smoke test: the whole stack (Kotlin UI → UniFFI → Rust engine). */
@RunWith(AndroidJUnit4::class)
class SmokeTest {
    @get:Rule
    val rule = createAndroidComposeRule<MainActivity>()

    @Test
    fun logAThing() {
        val node = (rule.activity.application as TasksApplication).node
        // Homes pile up across test runs: make one with its own name and open it from the engine side.
        val name = "Home" + System.currentTimeMillis() % 10000
        val list = node.createList(null, name)
        val sheets = node.setThing(list.id, null, "Sheets", "do", "", 14, "")
        java.io.File(node.dataDir(), "ui-last-list").writeText(list.id)
        rule.activityRule.scenario.recreate()
        rule.waitUntil(10_000) { rule.onAllNodes(androidx.compose.ui.test.hasTestTag("log-Sheets")).fetchSemanticsNodes().isNotEmpty() }
        rule.onNodeWithTag("log-Sheets").performClick()
        rule.waitUntil(5_000) { node.homeLog(list.id, sheets).map { it.day } == listOf(today()) }
        // iroh's DNS resolver and network monitor can reach Android (kt-ffi src/android.rs).
        check(com.jurisgames.cada.core.androidContextReady()) { "Android context registered" }
    }
}
