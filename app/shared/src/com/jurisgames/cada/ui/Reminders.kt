package com.jurisgames.cada.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.jurisgames.cada.core.ThingItem
import java.io.File

/**
 * Reminders, per device (a plain file next to the app's data; the phone's alarm reads it): one summary a day of what
 * is due, at a time of the person's choosing (from Ciclo's reminders). Off until asked: the offer shows once something
 * was logged, and only a yes asks the phone for notifications (Ciclo UX review U-C9).
 */
data class ReminderPrefs(
    val daily: Boolean = false,
    /** Minutes after midnight, device time. */
    val at: Int = 9 * 60,
    /** The offer was answered (Turn on or No thanks): it isn't shown again. */
    val offered: Boolean = false,
) {
    fun write(dir: String) = runCatching { File(dir, FILE).writeText("daily=$daily\nat=$at\noffered=$offered") }

    companion object {
        const val FILE = "ui-reminders"
        fun read(dir: String): ReminderPrefs {
            val m = runCatching { File(dir, FILE).readLines() }.getOrDefault(emptyList()).mapNotNull { l -> l.split('=', limit = 2).takeIf { it.size == 2 }?.let { it[0] to it[1] } }.toMap()
            val d = ReminderPrefs()
            return ReminderPrefs(m["daily"]?.toBooleanStrictOrNull() ?: d.daily, m["at"]?.toIntOrNull()?.takeIf { it in 0..1439 } ?: d.at, m["offered"]?.toBooleanStrictOrNull() ?: d.offered)
        }
    }
}

/** What only a phone can do: alarms. Null on the desktop. */
object PhoneHooks {
    @Volatile var onRemindersChanged: (() -> Unit)? = null
    /** Whether the phone lets Cada post notifications (null on the desktop). */
    @Volatile var notificationsEnabled: (() -> Boolean)? = null
    /** Ask the phone for notifications (its own dialog, or its settings once refused); [onDone] when back. */
    @Volatile var askNotifications: ((onDone: () -> Unit) -> Unit)? = null
}

/** The day's reminder text from every home's list: what is late or due today, by name (null = nothing due). */
fun dueSummary(things: List<ThingItem>): String? {
    val due = things.filter { it.bucket == "late" || it.bucket == "today" }.map { it.name }.distinct()
    if (due.isEmpty()) return null
    val names = if (due.size <= 4) due.joinToString(", ") else due.take(3).joinToString(", ") + " " + tr("and {n} more", "n" to due.size - 3) // n>=2: shown from 5 names
    return if (due.size == 1) tr("Due today: {names}", "names" to names) else tr("{n} things are due: {names}", "n" to due.size, "names" to names)
}

/** "Sam: Change the sheets, Shampoo", "Kim joined": what others did, for a notification (phone and desktop tray). */
fun describeChanges(cs: List<com.jurisgames.cada.core.ChangeItem>): String =
    cs.groupBy { it.who }.entries.joinToString("; ") { (who, xs) ->
        // U-S11: the engine's fallback name is English.
        val name = if (who == "Someone") tr("Someone") else who
        // Sobres U-S2 in Cada: what someone did or bought reads "Ana: Sheets, Shampoo".
        val logged = xs.filter { it.kind == "logged" }
        val rest = xs.filter { it.kind != "logged" }
        listOfNotNull(
            logged.takeIf { it.isNotEmpty() }?.let { es -> name + ": " + es.map { it.title }.distinct().joinToString(", ") },
            rest.takeIf { it.isNotEmpty() }?.let { rs -> name + " " + rs.groupBy { it.kind }.entries.joinToString(tr(" and ")) { (kind, ys) ->
                if (kind == "joined") tr("joined") else tr(kind) + " " + ys.joinToString(", ") { it.title } } },
        ).joinToString("; ")
    }

/**
 * The desktop's daily reminder (U-K7): once a day, at the chosen time or the first minute after it while the app
 * runs, the same summary the phone shows. Returns the text to show, or null; remembers the day it was shown.
 */
fun desktopReminderDue(node: com.jurisgames.cada.core.KtNode, nowMin: Int, today: String): String? {
    val dir = node.dataDir()
    val p = ReminderPrefs.read(dir)
    if (!p.daily || nowMin < p.at) return null
    val mark = File(dir, "ui-reminder-shown")
    if (runCatching { mark.readText().trim() }.getOrNull() == today) return null
    mark.writeText(today)
    val things = node.lists().flatMap { l -> runCatching { node.home(l.id, today).things }.getOrDefault(emptyList()) }
    return dueSummary(things)
}

@OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)
@Composable
fun TimeDialog(min: Int, onPick: (Int) -> Unit, onClose: () -> Unit) {
    val st = androidx.compose.material3.rememberTimePickerState(min / 60, min % 60, is24Hour = Lang.spanish || java.util.Locale.getDefault().country != "US")
    AlertDialog(
        onDismissRequest = onClose,
        confirmButton = { TextButton(onClick = { onPick(st.hour * 60 + st.minute); onClose() }, modifier = Modifier.testTag("timeOk")) { Text(tr("OK")) } },
        dismissButton = { TextButton(onClick = onClose) { Text(tr("Cancel")) } },
        text = { androidx.compose.material3.TimePicker(st) },
    )
}

fun timeText(min: Int): String = "%02d:%02d".format(min / 60, min % 60)

/** Once something was logged, the home list offers the daily reminder in one line; only a yes asks the phone. */
@OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
@Composable
fun ReminderOffer(env: Env) {
    val ask = PhoneHooks.askNotifications ?: return
    val dir = env.node.dataDir()
    var p by remember(env.version) { mutableStateOf(ReminderPrefs.read(dir)) }
    if (p.offered) return
    fun put(n: ReminderPrefs) { p = n; n.write(dir); PhoneHooks.onRemindersChanged?.invoke() }
    var pickTime by remember { mutableStateOf(false) }
    if (pickTime) TimeDialog(p.at, onPick = { p = p.copy(at = it) }, onClose = { pickTime = false })
    androidx.compose.material3.Card(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 4.dp).testTag("reminderOffer")) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            // U-K16 (APP-RULES 278): the offer says its time and lets it be changed in place
            Text(tr("Cada can tell you at {time} what is due.", "time" to timeText(p.at)), modifier = Modifier.testTag("offerText"))
            androidx.compose.foundation.layout.FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                androidx.compose.material3.Button(onClick = { put(p.copy(daily = true, offered = true)); ask { env.changed() } }, modifier = Modifier.testTag("offerOn")) { Text(tr("Turn on")) }
                TextButton(onClick = { pickTime = true }, modifier = Modifier.testTag("offerTime")) { Text(tr("Change time")) }
                TextButton(onClick = { put(p.copy(offered = true)) }, modifier = Modifier.testTag("offerNo")) { Text(tr("No thanks")) }
            }
        }
    }
}

@Composable
fun RemindersDialog(env: Env, onClose: () -> Unit) {
    val dir = env.node.dataDir()
    var p by remember { mutableStateOf(ReminderPrefs.read(dir)) }
    var notifyOn by remember { mutableStateOf(PhoneHooks.notificationsEnabled?.invoke() ?: true) }
    var pickTime by remember { mutableStateOf(false) }
    fun put(n: ReminderPrefs) {
        val more = n.daily && !p.daily // a reminder turned on is where the phone is asked, never at start (U-C9)
        p = n.copy(offered = true)
        p.write(dir)
        PhoneHooks.onRemindersChanged?.invoke()
        if (more && !notifyOn) PhoneHooks.askNotifications?.invoke { notifyOn = PhoneHooks.notificationsEnabled?.invoke() ?: true }
    }
    if (pickTime) TimeDialog(p.at, onPick = { put(p.copy(at = it)) }, onClose = { pickTime = false })
    AlertDialog(
        onDismissRequest = onClose,
        confirmButton = { TextButton(onClick = onClose, modifier = Modifier.testTag("remindersDone")) { Text(tr("Done")) } },
        title = { Text(tr("Reminders")) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                if (!notifyOn) Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.testTag("notifyOff")) {
                    Text(tr("Notifications are off for Cada, so this won't ring."), Modifier.weight(1f), color = MaterialTheme.colorScheme.error)
                    TextButton(onClick = { PhoneHooks.askNotifications?.invoke { notifyOn = PhoneHooks.notificationsEnabled?.invoke() ?: true } }) { Text(tr("Turn on")) }
                }
                // U-C14: the whole row, words included, is the switch (48 dp), read as one by a screen reader
                Row(
                    Modifier.fillMaxWidth().heightIn(min = 48.dp).toggleable(p.daily, role = androidx.compose.ui.semantics.Role.Switch, onValueChange = { put(p.copy(daily = it)) }).testTag("remDaily"),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(tr("Each day, what is due"), Modifier.weight(1f))
                    Switch(p.daily, null)
                }
                if (p.daily) Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(tr("At"), Modifier.weight(1f), style = MaterialTheme.typography.bodySmall)
                    TextButton(onClick = { pickTime = true }, modifier = Modifier.widthIn(min = 72.dp).heightIn(min = 48.dp).testTag("remAt-value")) { Text(timeText(p.at)) }
                }
                Text(tr("Only on days when something is due. The lock screen shows only \"Cada reminder\"."), style = MaterialTheme.typography.bodySmall)
            }
        },
    )
}
