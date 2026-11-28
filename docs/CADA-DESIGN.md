# Cada: design (2026-11-27)

The ask (Kleider's mom, verbatim): "Necesito una app que me ayude a ver cuándo hice las cosas de la casa y cada cuánto
tengo que reponer cosas. Ejemplo: cuando fue la ultima vez que cambié las sábanas. Ejemplo 2: fecha tal compré un litro
de shampoo, cuando reponer. Como que me permita trackear y que me permita ver cuando tengo que volver a hacer o volver a
comprar."

Base: a clean copy of Sobres eae20fa (1.0.5): Rust engine (kt-engine, Loro sync, E2E sharing, people, undo by person),
Compose Multiplatform Android + Windows, backups, feedback, en/es. Sobres' budget domain (envelopes / entries) is
replaced by things / log entries, which have the same shape (named rows + dated rows under them).
Reminders come from Ciclo (app/shared .../ui/Reminders.kt + Android Reminders.kt / BackgroundCheck).

## Rivals (2026-11-27 search)
- LastTap (Android): days since a task was last done, one tap. No restock idea.
- Periodically (Android): event logger, warns when something should be done again.
- Flatastic (Android): shared chores + shopping list; no "last bought / when to restock".
- iOS only: LastWhen, Just Did, Choreissimo, Depletables (recurring consumables).
Gap: nothing on Android does both "when did I last do it" and "when do I buy it again" in one list, shared by a home.

## What it does
- **A thing** = something you do or buy again: name, kind (Do / Buy), optional room/group, optional "every N
  days/weeks/months", optional amount for Buy ("1 L").
- **One tap** on a row logs it today ("Done today" / "Bought today"), Undo in the snackbar. A date picker logs a past
  day ("I changed the sheets on Sunday"). Every log keeps who did it (shared homes) and an optional note/amount.
- **When next**: next = last + interval. Interval = the one the person set; if none, learned from their own history:
  the middle (median) of the last up to 6 gaps (Ciclo's rule), once there are 2 logs. With 1 log and no interval the
  row says "Log it again and Cada learns how often" and offers presets.
- **Home list** sorted by when next: Overdue (how many days late), Today, This week, Later, No schedule yet. Each row:
  name, "Last: 12 days ago (Nov 15)", "Next: in 3 days" / "3 days late". Filter Do / Buy / all, and by room.
- **A thing's page**: every date (and who), average gap, "usually every 13 days", edit interval / name / kind /
  room, delete a log, delete the thing (Undo).
- **Starter ideas** (one tap to add, in the person's language): change the sheets (2 weeks), clean the fridge
  (month), clean the bathroom (week), water the plants (3 days), change the toothbrush (3 months), water filter
  (2 months), smoke alarm battery (year), shampoo, toothpaste, toilet paper, dish soap, laundry detergent (learned).
- **Reminders**: one daily summary at a chosen time ("3 things are due: sheets, shampoo, ..."), off by default until
  asked; the lock screen shows only "Cada reminder". From Ciclo.
- **Shared home**: invite family (Sobres' sharing): everyone sees and logs; "Undo someone's changes" works on things
  and logs (S4-1 pattern).
- Backups, CSV export of every log, feedback, dark mode, English + Spanish, Windows app. No account, no ads.

## Not in it (v1)
Shopping list, prices, stock counts/inventory, photos, barcode scan. A Buy thing's "how long it lasts" comes from
the purchase gaps, not from tracking how much is left.

## Data (Loro document = one home)
- `meta`: name of the home, `v`.
- `thing` map: id -> {name, kind "do"|"buy", room, every_days (0 = learn), amount, created, gone}. Soft delete.
- `log` map: id -> {thing, day (yyyy-mm-dd), amount, note, by}. Hard delete (like Sobres tx).
Pure functions in Rust (crates/kt-tasks/src/things.rs) with tests: next_due, learned interval (median of last 6
gaps, gaps under 1 day ignored), buckets (overdue/today/week/later/none), sort, CSV.

## Checks before release
Rust unit tests (failing-first for each rule), desktop UI tests (Smoke, UX guards, PhoneFit 360 dp, plural_check,
app_rules_check, unused strings), android_launch_test on the release APK, store pictures fit-checked, hub review (new app).
