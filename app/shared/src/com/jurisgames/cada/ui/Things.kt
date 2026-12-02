package com.jurisgames.cada.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SelectableDates
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.jurisgames.cada.core.HomeView
import com.jurisgames.cada.core.ListItem
import com.jurisgames.cada.core.LogItem
import com.jurisgames.cada.core.ThingItem
import com.jurisgames.cada.core.accentColor
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.time.temporal.ChronoUnit

// ---- days ------------------------------------------------------------------------------------

fun today(): String = LocalDate.now().toString()

private fun date(d: String): LocalDate? = runCatching { LocalDate.parse(d) }.getOrNull()

/** "Nov 15" (this year) or "Nov 15, 2025". */
fun shortDate(d: String): String {
    val x = date(d) ?: return d
    val p = if (x.year == LocalDate.now().year) (if (Lang.spanish) "d MMM" else "MMM d") else (if (Lang.spanish) "d MMM yyyy" else "MMM d, yyyy")
    return shortName(DateTimeFormatter.ofPattern(p, Lang.locale).format(x))
}

/** A log row's day: "Today", "Yesterday", "Sun Nov 15". */
fun dayLabel(d: String): String {
    val x = date(d) ?: return d
    val now = LocalDate.now()
    return when (x) {
        now -> tr("Today")
        now.minusDays(1) -> tr("Yesterday")
        else -> shortName(DateTimeFormatter.ofPattern(if (x.year == now.year) (if (Lang.spanish) "EEE d MMM" else "EEE MMM d") else (if (Lang.spanish) "d MMM yyyy" else "MMM d, yyyy"), Lang.locale).format(x))
    }
}

/** A day inside a sentence (U-K17): "today", "yesterday", else as [dayLabel]. */
fun dayWord(d: String): String {
    val x = date(d) ?: return d
    val now = LocalDate.now()
    return when (x) {
        now -> tr("today")
        now.minusDays(1) -> tr("yesterday")
        else -> dayLabel(d)
    }
}

/** U-S6: a date is picked on a calendar in the person's own order, never typed; nothing after today. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PickDateDialog(initial: String, onPicked: (String) -> Unit, onClose: () -> Unit) {
    val start = date(initial) ?: LocalDate.now()
    val utc = java.time.ZoneOffset.UTC
    val ds = rememberDatePickerState(
        initialSelectedDateMillis = start.atStartOfDay().toInstant(utc).toEpochMilli(),
        selectableDates = object : SelectableDates {
            override fun isSelectableDate(utcTimeMillis: Long) = !java.time.Instant.ofEpochMilli(utcTimeMillis).atZone(utc).toLocalDate().isAfter(LocalDate.now())
            override fun isSelectableYear(year: Int) = year <= LocalDate.now().year
        },
    )
    DatePickerDialog(
        onDismissRequest = onClose,
        confirmButton = {
            TextButton(onClick = {
                ds.selectedDateMillis?.let { onPicked(java.time.Instant.ofEpochMilli(it).atZone(utc).toLocalDate().toString()) }
                onClose()
            }, modifier = Modifier.testTag("datePickOk")) { Text(tr("OK")) }
        },
        dismissButton = { TextButton(onClick = onClose) { Text(tr("Cancel")) } },
    ) { DatePicker(ds, modifier = Modifier.testTag("datePicker")) }
}

// ---- words -----------------------------------------------------------------------------------

/** How often, in the largest unit that fits: "every day", "every 2 weeks", "every 3 months", "every year". */
fun everyText(days: Long): String = when {
    days <= 0L -> ""
    days == 1L -> tr("every day")
    days % 365L == 0L -> if (days == 365L) tr("every year") else tr("every {n} years", "n" to days / 365L)
    days % 30L == 0L -> if (days == 30L) tr("every month") else tr("every {n} months", "n" to days / 30L)
    days % 7L == 0L -> if (days == 7L) tr("every week") else tr("every {n} weeks", "n" to days / 7L)
    else -> tr("every {n} days", "n" to days) // n>=2: 1 is "every day" above
}

/** A learned gap in words: "about every month" when it is within 10% of a week, a month or a year but not exactly it (U-K17: "every 31 days" reads like a machine). */
fun learnedText(days: Long): String {
    for ((d, word) in listOf(7L to "about every week", 30L to "about every month", 365L to "about every year"))
        if (days != d && kotlin.math.abs(days - d) * 10 <= d) return tr(word)
    return everyText(days)
}

/** "Changed 12 days ago (Nov 15)", "Bought today", "Not done yet". */
fun lastLine(t: ThingItem): String {
    val buy = t.kind == "buy"
    val last = date(t.last) ?: return if (buy) tr("Not bought yet") else tr("Not done yet")
    val ago = ChronoUnit.DAYS.between(last, LocalDate.now())
    val `when` = when {
        ago <= 0L -> tr("today")
        ago == 1L -> tr("yesterday")
        else -> tr("{n} days ago ({date})", "n" to ago, "date" to shortDate(t.last)) // n>=2: 0 and 1 are the two lines above
    }
    return if (buy) tr("Bought {when}", "when" to `when`) else tr("Done {when}", "when" to `when`)
}

/** "3 days late", "Due today", "Next: in 4 days (Dec 1)", "Log it again and Cada learns how often". */
fun nextLine(t: ThingItem): String {
    val buy = t.kind == "buy"
    if (t.next.isEmpty()) return when {
        t.count == 0u && t.every > 0 -> everyText(t.every).replaceFirstChar { it.uppercase(Lang.locale) } + " · " + (if (buy) tr("tap ✓ when you buy it") else tr("tap ✓ when you do it"))
        t.count == 0u -> if (buy) tr("Tap ✓ when you buy it") else tr("Tap ✓ when you do it")
        else -> tr("Log it again and Cada learns how often")
    }
    val n = t.daysLeft
    return when {
        // shampoo isn't "late": a buy past its usual gap is probably running out (U-K17)
        buy && n < -1L -> tr("Probably running low ({n} days)", "n" to -n) // n>=2: -1 is the next line
        buy && n == -1L -> tr("Probably running low (1 day)")
        n < -1L -> tr("{n} days late", "n" to -n) // n>=2: -1 is the next line
        n == -1L -> tr("1 day late")
        n == 0L -> if (buy) tr("Buy today") else tr("Due today")
        n == 1L -> tr("Next: tomorrow")
        n <= 60L -> tr("Next: in {n} days ({date})", "n" to n, "date" to shortDate(t.next)) // n>=2: 1 is the line above
        else -> tr("Next: {date}", "date" to shortDate(t.next))
    }
}

// U-K1: a thing with a frequency that was never logged waits for its first time, apart from those with no schedule
private val BUCKETS = listOf("late" to "Overdue", "today" to "Today", "week" to "This week", "later" to "Later", "first" to "Waiting for a first time", "none" to "No schedule yet")

/** The heading a thing is listed under (U-K1: "first" = has a frequency, never logged). */
fun shownBucket(t: ThingItem): String = if (t.bucket == "none" && t.every > 0 && t.count == 0u) "first" else t.bucket

/** "Today", "A week ago", "A month ago" as days before today; null = not yet. */
private val LAST_CHOICES = listOf("Not yet" to null, "Today" to 0L, "A week ago" to 7L, "A month ago" to 30L)

/** U-K1: when a new thing was last done: Not yet, Today, A week ago, A month ago or a picked day. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun LastTimeChips(value: String?, tag: String, onChange: (String?) -> Unit) {
    var pick by remember { mutableStateOf(false) }
    if (pick) PickDateDialog(value ?: today(), onPicked = onChange, onClose = { pick = false })
    val now = LocalDate.now()
    val presets = LAST_CHOICES.map { (l, d) -> l to d?.let { now.minusDays(it).toString() } }
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        for ((l, d) in presets) FilterChip(value == d, { onChange(d) }, label = { Text(tr(l)) }, modifier = Modifier.testTag("$tag-$l"))
        val other = value != null && presets.none { it.second == value }
        FilterChip(other, { pick = true }, label = { Text(if (other) shortDate(value!!) else tr("Pick a day…")) }, modifier = Modifier.testTag("$tag-pick"))
    }
}

/** U-K1: right after Ideas: when was each one last done, so they are due at the right time from the start. */
@Composable
private fun FirstTimesDialog(added: List<Pair<String, ThingItem?>>, onDone: (Map<String, String>) -> Unit) {
    var picked by remember { mutableStateOf(mapOf<String, String>()) }
    AlertDialog(
        onDismissRequest = { onDone(picked) },
        confirmButton = { TextButton(onClick = { onDone(picked) }, modifier = Modifier.testTag("firstTimesDone")) { Text(tr("Done")) } },
        title = { Text(tr("When did you last…?")) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(tr("Cada counts from the last time. Leave Not yet for anything you'll do from now on."), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                for ((id, t) in added) {
                    val name = t?.name ?: continue
                    Text(name, fontWeight = FontWeight.Medium)
                    LastTimeChips(picked[id], "first-$name") { d -> picked = if (d == null) picked - id else picked + (id to d) }
                }
            }
        },
    )
}

/** A starter idea: English name (translated on screen), kind, days (0 = learned from the purchases). */
class Idea(val name: String, val kind: String, val every: Long, val room: String)

/** The ideas offered on a new home (design: docs/CADA-DESIGN.md). */
val IDEAS = listOf(
    Idea("Change the sheets", "do", 14, "Bedroom"),
    Idea("Clean the bathroom", "do", 7, "Bathroom"),
    Idea("Clean the fridge", "do", 30, "Kitchen"),
    Idea("Water the plants", "do", 3, ""),
    Idea("Change the toothbrush", "do", 90, "Bathroom"),
    Idea("Change the water filter", "do", 60, "Kitchen"),
    Idea("Smoke alarm battery", "do", 365, ""),
    Idea("Shampoo", "buy", 0, "Bathroom"),
    Idea("Toothpaste", "buy", 0, "Bathroom"),
    Idea("Toilet paper", "buy", 0, "Bathroom"),
    Idea("Dish soap", "buy", 0, "Kitchen"),
    Idea("Laundry detergent", "buy", 0, ""),
)

// ---- the home screen -------------------------------------------------------------------------

/**
 * A home: title bar, filters, the list of things by when they are due, and "Add" always there.
 * [chips] goes under the title bar (phones: the other homes).
 */
@Composable
@OptIn(ExperimentalLayoutApi::class)
fun HomePane(
    env: Env,
    list: ListItem,
    onMenu: (() -> Unit)?,
    listMenu: ListActions,
    snackbar: SnackbarHostState,
    /** Ctrl+N on desktop: open "Add something". */
    keyAdd: androidx.compose.runtime.MutableState<String?>? = null,
    chips: (@Composable () -> Unit)? = null,
) {
    val node = env.node
    val scope = rememberCoroutineScope()
    val look = LocalLook.current
    val accent = argb(accentColor(look.themeId, list.hue, list.vivid, look.dark))
    val groups = remember(node, env.version) { node.groups() }
    val shared = groups.find { it.id == list.groupId }?.personal == false
    val people = remember(node, env.version, list.id) { if (shared) runCatching { node.people(list.id) }.getOrDefault(emptyList()) else emptyList() }
    val day = today()
    val h: HomeView = remember(node, env.version, list.id, day) { runCatching { node.home(list.id, day) }.getOrNull() } ?: return
    // U-K14: in a shared home each row says who did it last (the log is newest first)
    val lastBy: Map<String, String> = remember(node, env.version, list.id, shared) {
        if (!shared) emptyMap() else runCatching { node.homeLog(list.id, null) }.getOrDefault(emptyList()).groupBy { it.thingId }.mapValues { it.value.first().by }
    }
    var kind by rememberSaveable(list.id) { mutableStateOf("") }
    var room by rememberSaveable(list.id) { mutableStateOf<String?>(null) }
    var renamingRoom by remember { mutableStateOf<String?>(null) }
    var menuOpen by remember { mutableStateOf(false) }
    var edit by remember { mutableStateOf<ThingItem?>(null) }
    var adding by rememberSaveable(list.id) { mutableStateOf(false) }
    var ideas by rememberSaveable(list.id) { mutableStateOf(false) }
    var openId by rememberSaveable(list.id) { mutableStateOf<String?>(null) }
    var reminders by remember { mutableStateOf(false) }
    var firstTimes by remember { mutableStateOf<List<String>?>(null) }
    keyAdd?.value?.let { k -> androidx.compose.runtime.LaunchedEffect(k) { adding = true; keyAdd.value = null } }
    env.backHandler?.invoke(kind.isNotEmpty() || room != null) { kind = ""; room = null }

    fun couldNotSave(e: Throwable) {
        scope.launch { snackbar.showSnackbar(userError(e, tr("Couldn't save. Try again."))) }
    }

    fun undoable(message: String, undo: () -> Unit) {
        snackbar.currentSnackbarData?.dismiss() // the newest change is the one Undo takes back
        scope.launch {
            if (snackbar.showSnackbar(message, actionLabel = tr("Undo"), duration = SnackbarDuration.Long) == SnackbarResult.ActionPerformed) {
                runCatching(undo).onFailure { System.err.println("undo failed: ${it.message}") }
                env.changed()
            }
        }
    }

    /** One tap: done or bought on `on` (today unless a day was picked), with Undo. */
    fun log(t: ThingItem, on: String = today()) {
        runCatching { node.addLog(list.id, t.id, on, today(), t.amount, "") }
            .onSuccess { id ->
                env.changed()
                val what = if (on == today()) (if (t.kind == "buy") tr("Bought {name} today", "name" to t.name) else tr("Done today: {name}", "name" to t.name))
                else tr("{name}: logged {day}", "name" to t.name, "day" to dayWord(on))
                undoable(what) { node.deleteLog(list.id, id) }
            }
            .onFailure { couldNotSave(it) }
    }

    Column(Modifier.fillMaxSize()) {
        Row(Modifier.fillMaxWidth().padding(start = 4.dp, end = 4.dp, top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            if (onMenu != null) IconButton(onClick = onMenu, modifier = Modifier.testTag("menu")) { Icon(Ic.Menu, tr("Menu")) } else Spacer(Modifier.width(16.dp))
            Text(list.name, style = MaterialTheme.typography.headlineSmall, color = accent, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f).testTag("title"))
            Row(horizontalArrangement = Arrangement.spacedBy((-6).dp)) { for (p in people.filter { !it.isMe }.take(4)) Avatar(p) }
            IconButton(onClick = listMenu.share, modifier = Modifier.testTag("share")) { Icon(Ic.PersonAdd, if (shared) tr("Invite") else tr("Share")) }
            Box {
                IconButton(onClick = { menuOpen = true }, modifier = Modifier.testTag("listMenu")) { Icon(Ic.More, tr("More")) }
                DropdownMenu(menuOpen, { menuOpen = false }) {
                    @Composable
                    fun item(label: String, tag: String, act: () -> Unit) {
                        DropdownMenuItem(text = { Text(label) }, onClick = { menuOpen = false; act() }, modifier = Modifier.testTag(tag))
                    }
                    item(if (shared) tr("Invite someone") else tr("Share…"), "menuShare", listMenu.share)
                    item(tr("Ideas to add"), "menuIdeas") { ideas = true }
                    if (PhoneHooks.askNotifications != null) item(tr("Reminders"), "menuReminders") { reminders = true }
                    item(tr("Rename"), "menuRename", listMenu.rename)
                    item(tr("Color and icon"), "styleOpen", listMenu.style)
                    env.onExport?.let { ex -> item(tr("Export for a spreadsheet (CSV, not encrypted)"), "export") { ex(list) } }
                    if (shared && people.size > 1) item(tr("Undo someone's changes…"), "menuUndo", listMenu.undo)
                    HorizontalDivider()
                    DropdownMenuItem(
                        text = { Text(tr("Delete home"), color = MaterialTheme.colorScheme.error) },
                        leadingIcon = { Icon(Ic.Delete, null, tint = MaterialTheme.colorScheme.error) },
                        onClick = { menuOpen = false; listMenu.delete() }, modifier = Modifier.testTag("deleteList"),
                    )
                }
            }
        }
        val pad = Modifier.padding(start = if (onMenu != null) 52.dp else 16.dp, end = 16.dp)
        if (shared && people.size <= 1) {
            Row(pad.testTag("waitingJoin"), verticalAlignment = Alignment.CenterVertically) {
                Text(tr("Invite made. Waiting for someone to join."), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.weight(1f, fill = false))
                TextButton(onClick = listMenu.share) { Text(tr("Show invite")) }
                TextButton(onClick = listMenu.stopShare, modifier = Modifier.testTag("stopShare")) { Text(tr("Stop sharing")) }
            }
        }
        if (shared && people.size > 1) {
            Text(
                tr("Shared with ") + people.filter { !it.isMe }.joinToString { personLabel(it, people) },
                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis,
                modifier = pad.testTag("sharedWith"),
            )
            val sync by androidx.compose.runtime.produceState<com.jurisgames.cada.core.GroupSync?>(null, node, list.groupId, env.version) {
                while (true) {
                    value = runCatching { node.groupSync(list.groupId) }.getOrNull()
                    kotlinx.coroutines.delay(15_000)
                }
            }
            sync?.let { s -> syncLine(s, node.firstRoundDone())?.let { (text, warn) ->
                Text(
                    text, style = MaterialTheme.typography.bodySmall,
                    color = if (warn) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2, overflow = TextOverflow.Ellipsis,
                    modifier = pad.semantics { liveRegion = androidx.compose.ui.semantics.LiveRegionMode.Polite }.testTag("syncLine"),
                )
            } }
        }
        val unreadable = remember(node, env.version, list.id) { runCatching { node.homeUnreadable(list.id) }.getOrDefault(0u) }
        if (unreadable > 0u) Text(
            if (unreadable == 1u) tr("1 entry could not be read (made by a different app) and counts nowhere") else tr("{n} entries could not be read (made by a different app) and count nowhere", "n" to unreadable),
            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error, modifier = pad.testTag("unreadable"),
        )
        chips?.let { Spacer(Modifier.size(4.dp)); it() }
        if (h.things.isNotEmpty()) ReminderOffer(env) // U-K1: not only after a first log
        val rooms = h.things.map { it.room }.filter { it.isNotBlank() }.distinctBy { it.trim().lowercase(Lang.locale) }.sortedWith(String.CASE_INSENSITIVE_ORDER)
        // a room that is gone (renamed, Undo, last thing moved) stops filtering, so the list never sits empty with no chip to tap
        androidx.compose.runtime.LaunchedEffect(rooms) { if (room != null && rooms.none { it.trim().equals(room!!.trim(), ignoreCase = true) }) room = null }
        if (h.things.isNotEmpty()) FlowRow(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 4.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            for ((k, l) in listOf("" to "All", "do" to "To do", "buy" to "To buy")) FilterChip(kind == k, { kind = k }, label = { Text(tr(l)) }, modifier = Modifier.testTag("kind-" + k.ifEmpty { "all" }))
            for (r in rooms) FilterChip(room == r, { room = if (room == r) null else r }, label = { Text(r, maxLines = 1, overflow = TextOverflow.Ellipsis) }, modifier = Modifier.testTag("room-$r"))
            // a picked room can be renamed in one go: "bathroom", "Bathroom" and "Baño" become one (U-K21)
            room?.let { picked -> TextButton(onClick = { renamingRoom = picked }, modifier = Modifier.heightIn(min = 48.dp).testTag("renameRoom")) { Text(tr("Rename room")) } }
        }
        renamingRoom?.let { old ->
            var name by remember(old) { mutableStateOf(old) }
            AlertDialog(
                onDismissRequest = { renamingRoom = null },
                title = { Text(tr("Rename room")) },
                text = { OutlinedTextField(name, { name = it }, singleLine = true, modifier = Modifier.fillMaxWidth().testTag("roomName")) },
                confirmButton = {
                    TextButton(enabled = name.isNotBlank(), onClick = {
                        val now = name.trim()
                        val moved = h.things.filter { it.room.trim().equals(old.trim(), ignoreCase = true) && it.room != now }
                        runCatching { for (t in moved) node.setThing(list.id, t.id, t.name, t.kind, now, t.every, t.amount) }
                            .onSuccess {
                                renamingRoom = null; room = now; env.changed()
                                undoable(tr("Renamed {old} to {new}", "old" to old, "new" to now)) { for (t in moved) node.setThing(list.id, t.id, t.name, t.kind, t.room, t.every, t.amount) }
                            }.onFailure { couldNotSave(it) }
                    }, modifier = Modifier.testTag("roomNameSave")) { Text(tr("Save")) }
                },
                dismissButton = { TextButton(onClick = { renamingRoom = null }) { Text(tr("Cancel")) } },
            )
        }
        HorizontalDivider()
        val shown = h.things.filter { (kind.isEmpty() || it.kind == kind) && (room == null || it.room.trim().equals(room!!.trim(), ignoreCase = true)) }
        Box(Modifier.weight(1f).fillMaxWidth()) {
            if (h.things.isEmpty()) EmptyHome(onIdeas = { ideas = true }, onAdd = { adding = true })
            else if (shown.isEmpty()) Text(tr("Nothing here with these filters."), Modifier.padding(24.dp).testTag("emptyFilter"), color = MaterialTheme.colorScheme.onSurfaceVariant)
            else LazyColumn(Modifier.fillMaxSize().testTag("things")) {
                for ((b, label) in BUCKETS) {
                    val rows = shown.filter { shownBucket(it) == b }
                    if (rows.isEmpty()) continue
                    item(key = "h-$b") {
                        Text(
                            tr(label) + " · " + rows.size, style = MaterialTheme.typography.labelLarge,
                            color = if (b == "late") MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 4.dp).semantics { heading() }.testTag("bucket-$b"),
                        )
                    }
                    // U-K13: a tick already done today opens the thing's page instead of logging it twice
                    items(rows, key = { "t" + it.id }) { t -> ThingRow(t, accent, lastBy[t.id], onOpen = { openId = t.id }, onLog = { if (t.last == today()) openId = t.id else log(t) }) }
                }
                item { Spacer(Modifier.size(24.dp)) }
            }
        }
        HorizontalDivider()
        Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(onClick = { adding = true }, modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("addThing")) {
                Icon(Ic.Add, null, Modifier.size(18.dp)); Spacer(Modifier.width(6.dp)); Text(tr("Add something"))
            }
            OutlinedButton(onClick = { ideas = true }, modifier = Modifier.heightIn(min = 48.dp).testTag("ideas")) {
                Icon(Ic.Lightbulb, null, Modifier.size(18.dp)); Spacer(Modifier.width(6.dp)); Text(tr("Ideas"))
            }
        }
    }

    openId?.let { id ->
        h.things.find { it.id == id }?.let { t ->
            ThingDialog(env, list, t, shared, onClose = { openId = null }, onLog = { d -> log(t, d) },
                onEdit = { openId = null; edit = t },
                onDelete = {
                    openId = null
                    runCatching { node.deleteThing(list.id, t.id, false) }
                    env.changed()
                    // U-K4: in a shared home it goes for everyone, and the bar says so
                    undoable(if (shared) tr("Deleted {name} for everyone in {home}", "name" to t.name, "home" to list.name) else tr("Deleted {name}", "name" to t.name)) { node.deleteThing(list.id, t.id, true) }
                },
                onDeleteLog = { l ->
                    runCatching { node.deleteLog(list.id, l.id) }
                    env.changed()
                    undoable(tr("Removed {day} from {name}", "day" to dayWord(l.day), "name" to t.name)) { node.restoreLog(list.id, l) }
                })
        } ?: run { openId = null }
    }
    if (adding || edit != null) {
        ThingEditDialog(h, edit, onClose = { adding = false; edit = null }) { name, k, r, every, amount, last ->
            runCatching {
                // U-K12: a field this dialog left as it opened keeps what someone else changed meanwhile
                val was = edit
                val now = was?.let { e -> h.things.find { it.id == e.id } }
                fun <T> keep(v: T, opened: T?, fresh: T?): T = if (was != null && fresh != null && v == opened) fresh else v
                val id = node.setThing(list.id, was?.id, keep(name, was?.name, now?.name), keep(k, was?.kind, now?.kind), keep(r, was?.room, now?.room),
                    keep(every, was?.every, now?.every), keep(amount, was?.amount, now?.amount))
                // U-K1: "Last time" on a new thing is its first log, so it is due at the right time from the start
                if (last != null) node.addLog(list.id, id, last, today(), amount, "")
            }
                .onSuccess { adding = false; edit = null }
                .onFailure { couldNotSave(it) }
            env.changed()
        }
    }
    if (ideas) IdeasDialog(h, onClose = { ideas = false }) { picked ->
        ideas = false
        val ids = picked.mapNotNull { i -> runCatching { node.setThing(list.id, null, tr(i.name), i.kind, tr(i.room), i.every, "") }.getOrNull() }
        env.changed()
        if (ids.isNotEmpty()) {
            undoable(if (ids.size == 1) tr("Added 1 thing") else tr("Added {n} things", "n" to ids.size)) { for (i in ids) node.deleteThing(list.id, i, false) }
            firstTimes = ids // U-K1: then ask when each was last done
        }
    }
    firstTimes?.let { ids ->
        val added = ids.map { id -> id to h.things.find { it.id == id } }
        FirstTimesDialog(added) { picked ->
            firstTimes = null
            for ((id, d) in picked) runCatching { node.addLog(list.id, id, d, today(), h.things.find { it.id == id }?.amount ?: "", "") }
            if (picked.isNotEmpty()) env.changed()
        }
    }
    if (reminders) RemindersDialog(env, onClose = { reminders = false })
}

@Composable
private fun EmptyHome(onIdeas: () -> Unit, onAdd: () -> Unit) {
    Column(Modifier.fillMaxSize().padding(24.dp).testTag("emptyHome"), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text(tr("What do you want to keep track of?"), style = MaterialTheme.typography.titleMedium)
        Text(tr("Things you do every so often (change the sheets) and things you buy again (shampoo). Tap ✓ each time, and Cada tells you when it's due again."), color = MaterialTheme.colorScheme.onSurfaceVariant)
        Button(onClick = onIdeas, modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("emptyIdeas")) { Text(tr("Pick from ideas")) }
        OutlinedButton(onClick = onAdd, modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("emptyAdd")) { Text(tr("Add my own")) }
    }
}

@Composable
private fun ThingRow(t: ThingItem, accent: androidx.compose.ui.graphics.Color, by: String?, onOpen: () -> Unit, onLog: () -> Unit) {
    val late = t.bucket == "late"
    val doneToday = t.last == today()
    Row(Modifier.fillMaxWidth().heightIn(min = 56.dp).clickable(onClick = onOpen).padding(start = 16.dp, end = 8.dp, top = 6.dp, bottom = 6.dp).testTag("thing-" + t.name), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(t.name + if (t.kind == "buy" && t.amount.isNotBlank()) " · " + t.amount else "", maxLines = 2, overflow = TextOverflow.Ellipsis, fontWeight = FontWeight.Medium)
            Text(lastLine(t) + (by?.takeIf { it.isNotBlank() }?.let { " · " + it } ?: ""), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 2, overflow = TextOverflow.Ellipsis, modifier = Modifier.testTag("last-" + t.name))
            Text(nextLine(t), style = MaterialTheme.typography.bodySmall, color = if (late) MaterialTheme.colorScheme.error else accent, maxLines = 2, overflow = TextOverflow.Ellipsis, modifier = Modifier.testTag("next-" + t.name))
        }
        // one tap logs today (Undo in the bar); done today shows as a filled tick that opens the page (U-K13).
        // U-K6: the name says what the tap does, the state whether it is done.
        val label = if (t.kind == "buy") tr("Mark {name} bought today", "name" to t.name) else tr("Mark {name} done today", "name" to t.name)
        val state = if (t.kind == "buy") tr("Bought today") else tr("Done today")
        if (doneToday) FilledTonalIconButton(onClick = onLog, modifier = Modifier.size(48.dp).semantics { contentDescription = t.name; stateDescription = state }.testTag("log-" + t.name)) { Icon(Ic.CheckCircle, null) }
        else IconButton(onClick = onLog, modifier = Modifier.size(48.dp).testTag("log-" + t.name)) { Icon(Ic.Check, label, tint = accent) }
    }
}

// ---- a thing's page --------------------------------------------------------------------------

@Composable
private fun ThingDialog(env: Env, list: ListItem, t: ThingItem, shared: Boolean, onClose: () -> Unit, onLog: (String) -> Unit, onEdit: () -> Unit, onDelete: () -> Unit, onDeleteLog: (LogItem) -> Unit) {
    val log = remember(env.node, env.version, list.id, t.id) { runCatching { env.node.homeLog(list.id, t.id) }.getOrDefault(emptyList()) }
    var pick by remember { mutableStateOf(false) }
    var editing by remember { mutableStateOf<LogItem?>(null) }
    editing?.let { e -> LogEditDialog(env, list, t, e, onClose = { editing = null }) }
    if (pick) PickDateDialog(today(), onPicked = { onLog(it) }, onClose = { pick = false })
    AlertDialog(
        onDismissRequest = onClose,
        confirmButton = { TextButton(onClick = onClose, modifier = Modifier.testTag("thingDone")) { Text(tr("Done")) } },
        title = { Text(t.name, maxLines = 3, overflow = TextOverflow.Ellipsis) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(lastLine(t), modifier = Modifier.testTag("thingLast"))
                Text(nextLine(t), color = if (t.bucket == "late") MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface, modifier = Modifier.testTag("thingNext"))
                val how = when {
                    t.every > 0 && t.learned > 0 && t.learned != t.every -> tr("Set to {every}; you usually do it {learned}", "every" to everyText(t.every), "learned" to everyText(t.learned))
                    t.every > 0 -> tr("Set to {every}", "every" to everyText(t.every))
                    t.learned > 0 -> tr("Learned from your log: {every}", "every" to learnedText(t.learned))
                    else -> ""
                }
                if (how.isNotEmpty()) Text(how, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.testTag("thingHow"))
                if (t.room.isNotBlank()) Text(t.room, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(onClick = { pick = true }, modifier = Modifier.heightIn(min = 48.dp).testTag("thingOtherDay")) { Text(if (t.kind == "buy") tr("Bought on another day…") else tr("Done on another day…")) }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(onClick = onEdit, modifier = Modifier.heightIn(min = 48.dp).testTag("thingEdit")) { Text(tr("Edit")) }
                    TextButton(onClick = onDelete, modifier = Modifier.heightIn(min = 48.dp).testTag("thingDelete")) { Text(tr("Delete"), color = MaterialTheme.colorScheme.error) }
                }
                if (log.isNotEmpty()) {
                    HorizontalDivider()
                    Text(if (log.size == 1) tr("1 time") else tr("{n} times", "n" to log.size), style = MaterialTheme.typography.labelLarge)
                    for (l in log.take(100)) {
                        Row(Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("log-" + l.day), verticalAlignment = Alignment.CenterVertically) {
                            Column(Modifier.weight(1f).clickable { editing = l }.testTag("logEdit-" + l.day)) { // U-K15: tap a time to correct it
                                Text(dayLabel(l.day) + (if (l.amount.isNotBlank()) " · " + l.amount else ""), style = MaterialTheme.typography.bodyMedium)
                                val who = if (shared) listOf(l.by, l.editedBy.takeIf { it.isNotBlank() }?.let { tr("changed by {name}", "name" to it) }).filter { !it.isNullOrBlank() }.joinToString(" · ") else ""
                                val sub = listOf(who, l.note).filter { it.isNotBlank() }.joinToString(" · ")
                                if (sub.isNotEmpty()) Text(sub, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 2, overflow = TextOverflow.Ellipsis)
                            }
                            IconButton(onClick = { onDeleteLog(l) }, modifier = Modifier.size(48.dp).testTag("logDelete-" + l.day)) { Icon(Ic.Close, tr("Remove {day} from {name}", "day" to dayWord(l.day), "name" to t.name)) }
                        }
                    }
                }
            }
        },
    )
}

/** U-K15: correct a logged time: its day (calendar, nothing after today) and, for a purchase, how much. */
@Composable
private fun LogEditDialog(env: Env, list: ListItem, t: ThingItem, l: LogItem, onClose: () -> Unit) {
    var day by rememberSaveable { mutableStateOf(l.day) }
    var amount by rememberSaveable { mutableStateOf(l.amount) }
    var pick by remember { mutableStateOf(false) }
    var failed by remember { mutableStateOf("") }
    if (pick) PickDateDialog(day, onPicked = { day = it }, onClose = { pick = false })
    AlertDialog(
        onDismissRequest = { if (day == l.day && amount == l.amount) onClose() },
        confirmButton = {
            TextButton(onClick = {
                runCatching { env.node.setLog(list.id, l.id, day, today(), if (t.kind == "buy") amount.trim() else l.amount, l.note) }
                    .onSuccess { env.changed(); onClose() }
                    .onFailure { failed = userError(it, tr("Couldn't save. Try again.")) }
            }, modifier = Modifier.testTag("logEditSave")) { Text(tr("Save")) }
        },
        dismissButton = { TextButton(onClick = onClose) { Text(tr("Cancel")) } },
        title = { Text(tr("Change this time")) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(onClick = { pick = true }, modifier = Modifier.heightIn(min = 48.dp).testTag("logEditDay")) { Text(dayLabel(day)) }
                if (t.kind == "buy") OutlinedTextField(amount, { amount = it }, singleLine = true, label = { Text(tr("How much you bought")) }, modifier = Modifier.fillMaxWidth().testTag("logEditAmount"))
                if (failed.isNotEmpty()) Text(failed, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
            }
        },
    )
}

// ---- adding and editing ----------------------------------------------------------------------

/** The units an interval is typed in. */
private val UNITS = listOf(1L to "days", 7L to "weeks", 30L to "months", 365L to "years")

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ThingEditDialog(h: HomeView, t: ThingItem?, onClose: () -> Unit, onSave: (String, String, String, Long, String, String?) -> Unit) {
    // U-K12: what was typed survives Android recreating the app
    var name by rememberSaveable { mutableStateOf(t?.name ?: "") }
    var kind by rememberSaveable { mutableStateOf(t?.kind ?: "do") }
    var room by rememberSaveable { mutableStateOf(t?.room ?: "") }
    var amount by rememberSaveable { mutableStateOf(t?.amount ?: "") }
    val start = t?.every ?: 0L
    val startUnit = UNITS.lastOrNull { start > 0 && start % it.first == 0L }?.first ?: 7L
    var learn by rememberSaveable { mutableStateOf(t != null && start == 0L) }
    var unit by rememberSaveable { mutableStateOf(startUnit) }
    var count by rememberSaveable { mutableStateOf(if (start > 0) (start / startUnit).toString() else "") }
    var last by rememberSaveable { mutableStateOf<String?>(null) }
    var tried by rememberSaveable { mutableStateOf(false) }
    val n = count.trim().toLongOrNull()
    // U-K5: an empty "Every" means "learn it", as the listing says
    val every = if (learn || n == null || n == 0L) 0L else n * unit
    val ok = name.isNotBlank() && every <= 3660L
    val changed = name != (t?.name ?: "") || room != (t?.room ?: "") || amount != (t?.amount ?: "") || kind != (t?.kind ?: "do") || count != (if (start > 0) (start / startUnit).toString() else "") || last != null
    AlertDialog(
        onDismissRequest = { if (!changed) onClose() }, // a tap outside never drops what was typed (U-K12)
        confirmButton = { TextButton(onClick = { tried = true; if (ok) onSave(name.trim(), kind, room.trim(), every, if (kind == "buy") amount.trim() else "", last) }, modifier = Modifier.testTag("thingSave")) { Text(tr("Save")) } },
        dismissButton = { TextButton(onClick = onClose) { Text(tr("Cancel")) } },
        title = { Text(if (t == null) tr("Add something") else tr("Edit")) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(kind == "do", { kind = "do"; if (t == null && count.isEmpty()) learn = false }, label = { Text(tr("Something I do")) }, modifier = Modifier.testTag("thingKind-do"))
                    FilterChip(kind == "buy", { kind = "buy"; if (t == null && count.isEmpty()) learn = true }, label = { Text(tr("Something I buy")) }, modifier = Modifier.testTag("thingKind-buy"))
                }
                OutlinedTextField(name, { name = it }, singleLine = true, label = { Text(tr("Name")) },
                    placeholder = { Text(if (kind == "buy") tr("Shampoo") else tr("Change the sheets")) }, isError = tried && name.isBlank(),
                    supportingText = if (tried && name.isBlank()) ({ Text(tr("Type a name")) }) else null, modifier = Modifier.fillMaxWidth().testTag("thingName"))
                if (kind == "buy") OutlinedTextField(amount, { amount = it }, singleLine = true, label = { Text(tr("How much you buy (optional)")) },
                    placeholder = { Text(tr("1 L")) }, modifier = Modifier.fillMaxWidth().testTag("thingAmount"))
                Text(tr("How often"), style = MaterialTheme.typography.labelLarge)
                Row(Modifier.fillMaxWidth().heightIn(min = 48.dp).toggleable(learn, role = Role.Checkbox, onValueChange = { learn = it }).testTag("thingLearn"), verticalAlignment = Alignment.CenterVertically) {
                    Checkbox(learn, null)
                    Spacer(Modifier.width(8.dp))
                    Text(tr("I'm not sure: learn it from when I log it"))
                }
                if (!learn) {
                    OutlinedTextField(count, { v -> if (v.length <= 4) count = v.filter { it.isDigit() } }, singleLine = true, isError = every > 3660L,
                        label = { Text(tr("Every")) }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number), modifier = Modifier.width(120.dp).testTag("thingEvery"))
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        for ((u, l) in UNITS) FilterChip(unit == u, { unit = u }, label = { Text(tr(l)) }, modifier = Modifier.testTag("thingUnit-$l"))
                    }
                    if (every > 3660L) Text(tr("At most 10 years."), color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
                    if (n == null || n == 0L) Text(tr("Left empty, Cada learns it from when you log it."), color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodySmall)
                }
                if (t == null) {
                    Text(if (kind == "buy") tr("Last bought") else tr("Last time"), style = MaterialTheme.typography.labelLarge)
                    LastTimeChips(last, "thingLast") { last = it }
                }
                OutlinedTextField(room, { room = it }, singleLine = true, label = { Text(tr("Room or group (optional)")) }, modifier = Modifier.fillMaxWidth().testTag("thingRoom"))
                val rooms = h.things.map { it.room }.filter { it.isNotBlank() }.distinctBy { it.trim().lowercase(Lang.locale) }
                if (rooms.isNotEmpty()) FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    for (r in rooms) FilterChip(room == r, { room = if (room == r) "" else r }, label = { Text(r) })
                }
            }
        },
    )
}

@Composable
private fun IdeasDialog(h: HomeView, onClose: () -> Unit, onAdd: (List<Idea>) -> Unit) {
    val have = h.things.map { it.name.lowercase(Lang.locale) }.toSet()
    val open = IDEAS.filter { tr(it.name).lowercase(Lang.locale) !in have }
    var picked by remember { mutableStateOf(setOf<String>()) }
    AlertDialog(
        onDismissRequest = onClose,
        confirmButton = {
            TextButton(onClick = { onAdd(open.filter { it.name in picked }) }, enabled = picked.isNotEmpty(), modifier = Modifier.testTag("ideasAdd")) {
                Text(if (picked.size == 1) tr("Add 1") else tr("Add {n}", "n" to picked.size))
            }
        },
        dismissButton = { TextButton(onClick = onClose) { Text(tr("Cancel")) } },
        title = { Text(tr("Ideas to add")) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                if (open.isEmpty()) Text(tr("You have all of them already."))
                for ((k, head) in listOf("do" to "Things to do", "buy" to "Things to buy again")) {
                    val rows = open.filter { it.kind == k }
                    if (rows.isEmpty()) continue
                    Text(tr(head), style = MaterialTheme.typography.labelLarge, modifier = Modifier.padding(top = 8.dp, bottom = 4.dp))
                    for (i in rows) {
                        val on = i.name in picked
                        Row(Modifier.fillMaxWidth().heightIn(min = 48.dp).toggleable(on, role = Role.Checkbox, onValueChange = { picked = if (it) picked + i.name else picked - i.name }).testTag("idea-" + i.name), verticalAlignment = Alignment.CenterVertically) {
                            Checkbox(on, null)
                            Spacer(Modifier.width(8.dp))
                            Column(Modifier.weight(1f)) {
                                Text(tr(i.name))
                                Text(if (i.every > 0) everyText(i.every) else tr("learned from when you buy it"), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                    }
                }
            }
        },
    )
}

// ---- the first screen ------------------------------------------------------------------------

/**
 * Nothing here yet: start a home (then the ideas open), join someone's, or link this device to another of one's own.
 */
@Composable
fun FirstHome(env: Env, onLinkThis: () -> Unit, onJoin: () -> Unit, onMenu: (() -> Unit)?, open: (ListItem) -> Unit) {
    fun start() {
        val node = env.node
        val l = runCatching { node.createList(null, tr("My home")) }.getOrNull() ?: return
        runCatching { node.setListStyle(l.id, homeHue(0), 1u, null) }
        open(l)
        env.changed()
    }
    Column(Modifier.fillMaxSize()) {
        Row(Modifier.fillMaxWidth().padding(start = 4.dp, top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            if (onMenu != null) IconButton(onClick = onMenu, modifier = Modifier.testTag("menu")) { Icon(Ic.Menu, tr("Menu")) } else Spacer(Modifier.width(16.dp))
            Text(tr("Cada"), style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.SemiBold, modifier = Modifier.testTag("title"))
        }
        Column(Modifier.weight(1f).padding(24.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text(tr("When did I last change the sheets? When do I buy shampoo again?"), style = MaterialTheme.typography.titleMedium)
            Text(tr("Cada remembers for you, and the whole family can share it."), color = MaterialTheme.colorScheme.onSurfaceVariant)
            Button(onClick = ::start, modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("firstStart")) { Text(tr("Start")) }
            Text(tr("Or"), color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.align(Alignment.CenterHorizontally))
            OutlinedButton(onClick = onJoin, modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("firstJoin")) { Text(tr("Join someone's home")) }
            Spacer(Modifier.weight(1f))
            // U-K9: the same words as the menu (APP-RULES 275); U-K2: Restore is here too (APP-RULES 273)
            TextButton(onClick = onLinkThis, modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("firstLink")) {
                Text(tr("Enter a link code"))
            }
            env.onRestore?.let { r ->
                TextButton(onClick = r, modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("firstRestore")) { Text(tr("Restore from a backup file")) }
            }
        }
    }
}

/** A new home's color: green first, then the next of a few distinct hues (changeable in ⋮ › Color). */
fun homeHue(index: Int): Double = listOf(150.0, 210.0, 30.0, 280.0, 340.0)[Math.floorMod(index, 5)]

/** The shared home's sync line and whether it is a warning; null before the first sync round has said anything (U-T4). */
internal fun syncLine(s: com.jurisgames.cada.core.GroupSync, firstRoundDone: Boolean): Pair<String, Boolean>? {
    if (s.onlyHere) return tr("Not sent yet: your newest changes are only on this device.") to true
    if (!firstRoundDone) return null
    val fmt = java.time.format.DateTimeFormatter.ofLocalizedDateTime(java.time.format.FormatStyle.SHORT).withLocale(Lang.locale)
    val others = s.othersLastMs?.let { tr("the others last synced {when}", "when" to fromMillis(it.toLong()).format(fmt)) }
        ?: tr("the others haven't synced yet")
    return tr("Sent") + " · " + others to false
}
