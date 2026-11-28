//! "Undo someone's changes" in a home (Sobres safety audit 2026-11-24 S4-1: undo_by walked only the task tree, so a
//! budget always found "nothing to undo"). A home keeps things ("thing"), log entries ("log") and its name ("meta") in
//! maps: what Sam added since is removed, what Sam deleted comes back, what Sam changed goes back to how it was, and
//! what Alex did meanwhile stays.
//! pinned: names, days and ids are this test's own stand-ins; peers 1 (Alex) and 2 (Sam)

use std::collections::HashSet;
use std::time::{Duration, SystemTime, UNIX_EPOCH};

use kt_tasks::history::undo_by;
use kt_tasks::things;
use loro::LoroDoc;

const TODAY: &str = "2026-11-24";

fn days(doc: &LoroDoc) -> Vec<(String, String)> {
    let names = things::thing_names(doc);
    let mut v: Vec<(String, String)> = things::logs(doc).into_iter().map(|l| (names.get(&l.thing).cloned().unwrap_or_default(), l.day)).collect();
    v.sort();
    v
}

#[test]
fn undo_someones_home_changes() {
    let doc = LoroDoc::new();
    doc.set_peer_id(1).unwrap();
    doc.set_record_timestamp(true);
    let sheets = things::set_thing(&doc, None, "Sheets", "do", "Bedroom", 14, "").unwrap();
    let shampoo = things::set_thing(&doc, None, "Shampoo", "buy", "", 0, "1 L").unwrap();
    things::add_log(&doc, &sheets, "2026-11-01", TODAY, "", "", "Alex", 1).unwrap();
    things::add_log(&doc, &shampoo, "2026-11-02", TODAY, "1 L", "", "Alex", 2).unwrap();
    kt_tasks::rename_list(&doc, "Casa").unwrap();
    doc.commit();

    std::thread::sleep(Duration::from_millis(1100));
    let since = SystemTime::now().duration_since(UNIX_EPOCH).unwrap().as_millis() as u64;
    std::thread::sleep(Duration::from_millis(1100));

    // Sam (peer 2): renames and re-times a thing, deletes one, deletes a log entry, adds one, renames the home.
    let sam = doc.fork();
    sam.set_peer_id(2).unwrap();
    sam.set_record_timestamp(true);
    things::set_thing(&sam, Some(&sheets), "Nothing", "do", "Bedroom", 365, "").unwrap();
    let shampoo_log = things::logs(&sam).into_iter().find(|l| l.thing == shampoo).unwrap().id;
    things::delete_log(&sam, &shampoo_log).unwrap();
    things::delete_thing(&sam, &shampoo, 5, false).unwrap();
    things::add_log(&sam, &sheets, "2026-11-20", TODAY, "", "", "Sam", 6).unwrap();
    kt_tasks::rename_list(&sam, "Mine").unwrap();
    sam.commit();
    doc.import(&sam.export(loro::ExportMode::all_updates()).unwrap()).unwrap();
    // Alex also logs something after that time: kept.
    things::add_log(&doc, &sheets, "2026-11-15", TODAY, "", "", "Alex", 8).unwrap();
    doc.commit();

    let n = undo_by(&doc, &doc.fork(), &HashSet::from([2]), since).unwrap();
    assert!(n >= 5, "rename + interval, thing deletion, log deletion, log addition, home name undone (got {n})");
    assert_eq!(days(&doc), [("Shampoo".into(), "2026-11-02".into()), ("Sheets".into(), "2026-11-01".into()), ("Sheets".into(), "2026-11-15".into())]);
    let home = things::home(&doc, TODAY);
    let s = home.things.iter().find(|t| t.thing.id == sheets).unwrap();
    assert_eq!((s.thing.name.as_str(), s.thing.every), ("Sheets", 14), "name and interval go back");
    assert!(home.things.iter().any(|t| t.thing.id == shampoo), "the deleted thing is back");
    assert_eq!(home.name, "Casa");
}

#[test]
fn nothing_of_theirs_nothing_undone() {
    let doc = LoroDoc::new();
    doc.set_peer_id(1).unwrap();
    doc.set_record_timestamp(true);
    let sheets = things::set_thing(&doc, None, "Sheets", "do", "", 14, "").unwrap();
    std::thread::sleep(Duration::from_millis(1100));
    let since = SystemTime::now().duration_since(UNIX_EPOCH).unwrap().as_millis() as u64;
    std::thread::sleep(Duration::from_millis(1100));
    things::add_log(&doc, &sheets, "2026-11-20", TODAY, "", "", "Alex", 1).unwrap();
    doc.commit();
    assert_eq!(undo_by(&doc, &doc.fork(), &HashSet::from([2]), since).unwrap(), 0);
    assert_eq!(days(&doc).len(), 1);
}
