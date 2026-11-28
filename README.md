# Cada: when you last did it, when to buy it again

A free, open-source app for Android and Windows that remembers the things a home does every so often and the things
it buys again. When did I last change the sheets? I bought a litre of shampoo on the 3rd: when do I need more? Tap ✓
when you do it or buy it, and Cada shows what is late, what is due today and what comes next. Share it with the family
and everyone sees and logs the same list on their own phone. No account, no subscription, no ads. Our small mailbox
server only ever holds encrypted copies (for 14 days), and the app works without it.

- **Things to do and things to buy:** each with a name, an optional room ("Bathroom") and how often: every N days,
  weeks, months or years. Not sure how often? Leave it, and Cada learns it from when you log it (the middle of your
  last six gaps, so one long trip doesn't throw it off).
- **One tap:** ✓ logs it today, with Undo. "Done on another day…" picks a past day on a calendar. Each time keeps
  who logged it, and for things you buy, how much ("1 L").
- **The home list:** Overdue (how many days late), Today, This week, Later and Not scheduled yet, each row saying
  when it was last done ("12 days ago, Nov 15") and when it is next. Filter by To do / To buy and by room.
- **A thing's page:** every time it was done or bought and by whom, "usually every 13 days", edit or delete
  (Undo for both).
- **Ideas to start with:** change the sheets, clean the bathroom, clean the fridge, water the plants, change the
  toothbrush and the water filter, the smoke alarm battery; shampoo, toothpaste, toilet paper, dish soap, laundry
  detergent. One tap adds the ones you pick.
- **Reminders:** one note a day at the time you choose, only on days when something is due (off until you turn it
  on; the lock screen shows only "Cada reminder").
- **Shared:** invite with a link, QR code or 8 words. Two people logging at the same time, offline, both keep theirs.
  "Undo someone's changes" puts back what one person changed.
- **No servers you depend on:** devices reach each other directly ([iroh](https://iroh.computer)), over the same
  Wi-Fi, through public Nostr relays, the Mainline DHT, other users' apps that help carry changes, and a small
  mailbox. Every layer only ever sees encrypted data (CRDTs, [Loro](https://loro.dev)).
- Backups, CSV export of every log, dark mode, English and Spanish.

Not in this first version: a shopping list, prices, counting what is left at home, photos, barcode scanning.

## Download
- Android: [Google Play](https://play.google.com/store/apps/details?id=com.jurisgames.cada) or the APK on the
  [releases page](https://github.com/kleiders3010/jurisgames/releases)
- Windows: installer on the [releases page](https://github.com/kleiders3010/jurisgames/releases)

## Build
- Rust core (`crates/`): `cargo test --workspace` (the home is `crates/kt-tasks/src/things.rs`)
- Android: `scripts/build-android-libs.sh`, then `cd app && ./gradlew :android:assemblePlayRelease`
- Desktop: `scripts/package-desktop.sh`
- Design: [docs/CADA-DESIGN.md](docs/CADA-DESIGN.md) · sync design: [docs/DESIGN.md](docs/DESIGN.md)

Cada shares its sync engine with [Tasks](https://github.com/kleiders3010/kleiders-tasks) and Sobres.

## Problems or ideas

In the app: Send feedback. If the app doesn't open at all, open an issue at https://github.com/kleiders3010/cada/issues or email hello@jurisgames.com.

## Privacy
[apps.jurisgames.com/privacy](https://apps.jurisgames.com/privacy/)

## License
Apache-2.0. Icons from Google's Material Icons (Apache-2.0).
