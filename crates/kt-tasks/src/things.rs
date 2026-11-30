//! Cada: the things a home does or buys again, and when each was last done (the home domain on top of a list
//! document; Sobres' budget domain had the same shape: named rows and dated rows under them).
//!
//! Schema (root maps of the document, carried through epochs and rebases like any root map):
//! - `meta`: `name` (the home)
//! - `thing`: thing id -> map { `name`, `kind` ("do" | "buy"), `room` (heading it is listed under), `every`
//!   (days between two times; 0 = learn it from the log), `amt` (what one purchase is, "1 L"; text), `order` (f64),
//!   `gone` (ms when deleted; 0 = here) }. Deleted things keep their id so their log still names them.
//! - `log`: log id -> map { `t` (thing id), `d` (day "YYYY-MM-DD"), `amt` (text, a purchase's size), `note`, `by` (the
//!   name of who logged it, as their app stored it), `at` (ms when logged), `ob` (who logged it, when Undo put it back) }
//!
//! **When next is never stored**: it is read from the log (last day + the interval), so two people logging the same
//! thing at the same time can never make it disagree once they have each other's entries. The interval is the one
//! the person set, else the middle (median) of the last [`LEARN_GAPS`] gaps between days it was done, once it was
//! done on two different days.

use std::collections::BTreeMap;

use loro::{LoroDoc, LoroMap, LoroValue, ValueOrContainer};
use rand::RngCore;

use crate::{loro, Error, Result};
pub use kt_engine::replica::Authors;

pub const KINDS: [&str; 2] = ["do", "buy"];
/// Longest name, room, amount or note kept (characters).
pub const MAX_TEXT: usize = 200;
/// Longest interval a person can set: ten years.
pub const MAX_EVERY: i64 = 3660;
/// How many of the latest gaps the learned interval looks at (Ciclo's rule: recent habits, one odd gap doesn't count).
pub const LEARN_GAPS: usize = 6;
/// "This week": due within this many days after today.
pub const WEEK: i64 = 7;
/// Most things read from one home (another member's app may write any number).
pub const MAX_THINGS: usize = 2000;

#[derive(Clone, Debug, PartialEq)]
pub struct Thing {
    pub id: String,
    pub name: String,
    pub kind: String,
    pub room: String,
    /// Days between two times as set; 0 = learned from the log.
    pub every: i64,
    pub amount: String,
    pub order: f64,
}

#[derive(Clone, Debug, PartialEq, Eq)]
pub struct Log {
    pub id: String,
    pub thing: String,
    pub day: String,
    pub amount: String,
    pub note: String,
    pub by: String,
    pub at: u64,
    /// The document peer (one per device) that logged it and the one that changed it last: who logged it is shown
    /// from these, never from `by` alone (round 5, S5: `by` is text the writer's app chose).
    pub by_peer: Option<u64>,
    pub edit_peer: Option<u64>,
}

/// Where a thing sits on the home list.
#[derive(Clone, Copy, Debug, PartialEq, Eq, PartialOrd, Ord)]
pub enum Bucket {
    /// Its next day has passed.
    Late,
    Today,
    /// Due in 1..=[`WEEK`] days.
    Week,
    Later,
    /// Never logged, or logged once with no interval set: nothing to count from yet.
    Unknown,
}

impl Bucket {
    pub fn key(self) -> &'static str {
        match self {
            Bucket::Late => "late",
            Bucket::Today => "today",
            Bucket::Week => "week",
            Bucket::Later => "later",
            Bucket::Unknown => "none",
        }
    }
}

/// A thing as the home list shows it.
#[derive(Clone, Debug, PartialEq)]
pub struct Status {
    pub thing: Thing,
    /// The latest day it was done or bought.
    pub last: Option<String>,
    /// How many times it was logged.
    pub count: usize,
    /// The interval learned from the log (shown as "usually every N days" even when one is set).
    pub learned: Option<i64>,
    /// The interval used: the one set, else the learned one.
    pub interval: Option<i64>,
    pub next: Option<String>,
    /// Days from today to `next`: negative = that many days late.
    pub days_left: Option<i64>,
    pub bucket: Bucket,
}

#[derive(Clone, Debug, PartialEq)]
pub struct Home {
    pub name: String,
    /// Sorted: late (most late first), today, this week, later (soonest first), then not known yet (by name).
    pub things: Vec<Status>,
}

fn new_id() -> String {
    let mut b = [0u8; 8];
    rand::thread_rng().fill_bytes(&mut b);
    hex::encode(b)
}

fn clip(s: &str) -> String {
    crate::clean_to(s, MAX_TEXT)
}

fn s(m: &LoroMap, k: &str) -> String {
    match m.get(k) {
        Some(ValueOrContainer::Value(LoroValue::String(v))) => v.to_string(),
        _ => String::new(),
    }
}

fn i(m: &LoroMap, k: &str) -> i64 {
    match m.get(k) {
        Some(ValueOrContainer::Value(LoroValue::I64(v))) => v,
        Some(ValueOrContainer::Value(LoroValue::Double(v))) if v.is_finite() && v.abs() < 9e18 => v as i64,
        _ => 0,
    }
}

fn f(m: &LoroMap, k: &str) -> f64 {
    match m.get(k) {
        Some(ValueOrContainer::Value(LoroValue::Double(v))) if v.is_finite() => v,
        Some(ValueOrContainer::Value(LoroValue::I64(v))) => v as f64,
        _ => 0.0,
    }
}

/// The entries of a root map whose values are maps: (id, map).
fn entries(doc: &LoroDoc, root: &str) -> Vec<(String, LoroMap)> {
    let mut out = Vec::new();
    doc.get_map(root).for_each(|k, v| {
        if let ValueOrContainer::Container(loro::Container::Map(m)) = v {
            out.push((k.to_string(), m));
        }
    });
    out
}

fn child(doc: &LoroDoc, root: &str, id: &str) -> Option<LoroMap> {
    match doc.get_map(root).get(id) {
        Some(ValueOrContainer::Container(loro::Container::Map(m))) => Some(m),
        _ => None,
    }
}

/// An id this app makes: 16 hex characters (another member's app may choose any id, and the screens key rows by it).
fn our_id(id: &str) -> bool {
    id.len() == 16 && id.bytes().all(|b| b.is_ascii_hexdigit())
}

// ---------- days ----------

/// Days since 0000-03-01 of a real calendar day "YYYY-MM-DD" in the years a home can mean (1900-2199).
pub fn day_number(d: &str) -> Option<i64> {
    if !crate::valid_day(d) {
        return None;
    }
    let y: i64 = d[0..4].parse().ok()?;
    let m: i64 = d[5..7].parse().ok()?;
    let day: i64 = d[8..10].parse().ok()?;
    if !(1900..=2199).contains(&y) || !(1..=12).contains(&m) || day < 1 || day > days_in_month(y, m) {
        return None;
    }
    let y = if m <= 2 { y - 1 } else { y };
    let era = y.div_euclid(400);
    let yoe = y - era * 400;
    let mp = (m + 9) % 12;
    let doy = (153 * mp + 2) / 5 + day - 1;
    let doe = yoe * 365 + yoe / 4 - yoe / 100 + doy;
    Some(era * 146_097 + doe)
}

/// The day [`day_number`] gives `z` for.
pub fn day_of(z: i64) -> String {
    let era = z.div_euclid(146_097);
    let doe = z - era * 146_097;
    let yoe = (doe - doe / 1460 + doe / 36_524 - doe / 146_096) / 365;
    let doy = doe - (365 * yoe + yoe / 4 - yoe / 100);
    let mp = (5 * doy + 2) / 153;
    let d = doy - (153 * mp + 2) / 5 + 1;
    let m = if mp < 10 { mp + 3 } else { mp - 9 };
    let y = yoe + era * 400 + if m <= 2 { 1 } else { 0 };
    format!("{y:04}-{m:02}-{d:02}")
}

pub fn days_in_month(y: i64, m: i64) -> i64 {
    match m {
        2 if (y % 4 == 0 && y % 100 != 0) || y % 400 == 0 => 29,
        2 => 28,
        4 | 6 | 9 | 11 => 30,
        _ => 31,
    }
}

pub fn valid_date(d: &str) -> bool {
    day_number(d).is_some()
}

// ---------- the rules ----------

/// How often something is done, learned from the days it was done: the middle of the last [`LEARN_GAPS`] gaps
/// between different days (two logs on one day are one time). None until it was done on two different days.
pub fn learned_interval(days: &[String]) -> Option<i64> {
    let mut n: Vec<i64> = days.iter().filter_map(|d| day_number(d)).collect();
    n.sort_unstable();
    n.dedup();
    let mut gaps: Vec<i64> = n.windows(2).map(|w| w[1] - w[0]).collect();
    if gaps.is_empty() {
        return None;
    }
    let from = gaps.len().saturating_sub(LEARN_GAPS);
    let gaps = &mut gaps[from..];
    gaps.sort_unstable();
    let k = gaps.len();
    // an even count: the mean of the two middle gaps, a half rounded up
    Some(if k % 2 == 1 { gaps[k / 2] } else { (gaps[k / 2 - 1] + gaps[k / 2] + 1) / 2 })
}

/// The next day: `last` plus `interval` days.
pub fn next_due(last: &str, interval: i64) -> Option<String> {
    if interval <= 0 {
        return None;
    }
    let z = day_number(last)?.checked_add(interval)?;
    Some(day_of(z))
}

/// Which part of the home list a thing goes in, from the days left until its next day (None = not known).
pub fn bucket(days_left: Option<i64>) -> Bucket {
    match days_left {
        None => Bucket::Unknown,
        Some(n) if n < 0 => Bucket::Late,
        Some(0) => Bucket::Today,
        Some(n) if n <= WEEK => Bucket::Week,
        Some(_) => Bucket::Later,
    }
}

/// A thing's place on the home list on `today`, from its log days (any order).
pub fn status(thing: Thing, days: &[String], today: &str) -> Status {
    let mut sorted: Vec<&String> = days.iter().filter(|d| valid_date(d)).collect();
    sorted.sort();
    let last = sorted.last().map(|d| d.to_string());
    let learned = learned_interval(days);
    let interval = if thing.every > 0 { Some(thing.every) } else { learned };
    let next = match (&last, interval) {
        (Some(l), Some(n)) => next_due(l, n),
        _ => None,
    };
    let days_left = match (&next, day_number(today)) {
        (Some(n), Some(t)) => day_number(n).map(|n| n - t),
        _ => None,
    };
    Status { bucket: bucket(days_left), count: sorted.len(), last, learned, interval, next, days_left, thing }
}

fn sort_home(v: &mut [Status]) {
    v.sort_by(|a, b| {
        a.bucket
            .cmp(&b.bucket)
            .then(a.days_left.unwrap_or(0).cmp(&b.days_left.unwrap_or(0)))
            .then(a.thing.name.to_lowercase().cmp(&b.thing.name.to_lowercase()))
            .then(a.thing.id.cmp(&b.thing.id))
    });
}

// ---------- reading ----------

fn read_thing(id: String, m: &LoroMap) -> Option<Thing> {
    if !our_id(&id) || i(m, "gone") != 0 {
        return None;
    }
    let kind = s(m, "kind");
    if !KINDS.contains(&kind.as_str()) {
        return None; // a newer version's kind: kept in the document, not shown
    }
    let name = clip(&s(m, "name"));
    if name.is_empty() {
        return None;
    }
    Some(Thing { id, name, kind, room: clip(&s(m, "room")), every: i(m, "every").clamp(0, MAX_EVERY), amount: clip(&s(m, "amt")), order: f(m, "order") })
}

/// The things of a home that are here (not deleted), in the order they were added.
pub fn things(doc: &LoroDoc) -> Vec<Thing> {
    let mut v: Vec<Thing> = entries(doc, "thing").into_iter().filter_map(|(id, m)| read_thing(id, &m)).collect();
    v.sort_by(|a, b| a.order.total_cmp(&b.order).then(a.id.cmp(&b.id)));
    v.truncate(MAX_THINGS);
    v
}

/// Every thing's name, deleted ones too (old log entries still name them).
pub fn thing_names(doc: &LoroDoc) -> BTreeMap<String, String> {
    entries(doc, "thing").into_iter().filter(|(id, _)| our_id(id)).map(|(id, m)| { let n = clip(&s(&m, "name")); (id, n) }).collect()
}

/// The home list on `today` ("YYYY-MM-DD").
pub fn home(doc: &LoroDoc, today: &str) -> Home {
    let mut days: BTreeMap<String, Vec<String>> = BTreeMap::new();
    for l in logs(doc) {
        days.entry(l.thing).or_default().push(l.day);
    }
    let mut v: Vec<Status> = things(doc).into_iter().map(|t| { let d = days.remove(&t.id).unwrap_or_default(); status(t, &d, today) }).collect();
    sort_home(&mut v);
    Home { name: clip(&s_meta(doc, "name")), things: v }
}

fn s_meta(doc: &LoroDoc, k: &str) -> String {
    match doc.get_map("meta").get(k) {
        Some(ValueOrContainer::Value(LoroValue::String(v))) => v.to_string(),
        _ => String::new(),
    }
}

/// Whether a log entry as read passes the same rules as one being written (data from another member is input from
/// a stranger). Its thing may be deleted since, so only the thing id's shape is checked.
fn readable(l: &Log) -> bool {
    our_id(&l.id) && our_id(&l.thing) && valid_date(&l.day)
}

fn read_log(id: String, m: &LoroMap) -> Option<Log> {
    read_log_by(id, m, &View::Direct)
}

/// How the writing devices of a home's log are told (round 5, S5): a document rebuild re-writes every entry under the
/// rebuilding device, so after one the table kept at the rebuild names who logged and last changed each.
enum View {
    Direct,
    Kept { rebuilder: u64, table: BTreeMap<String, Kept> },
    Unknown,
}

/// One entry as it stood right before a rebuild. 0 = not known.
#[derive(Clone, Copy, Debug, PartialEq, Eq)]
struct Kept {
    author: u64,
    editor: u64,
    at: u64,
    /// [`values_hash`] then: equal now means nobody has changed the entry since the rebuild.
    hash: u64,
}

impl View {
    fn of(a: &Authors) -> View {
        match a {
            Authors::Direct => View::Direct,
            Authors::Unknown => View::Unknown,
            Authors::Kept(k) => match decode_kept(&k.table) {
                Some(table) => View::Kept { rebuilder: k.rebuilder, table },
                None => View::Unknown,
            },
        }
    }
}

fn decode_kept(mut b: &[u8]) -> Option<BTreeMap<String, Kept>> {
    let mut out = BTreeMap::new();
    let u64_at = |b: &mut &[u8]| -> Option<u64> {
        let (x, rest) = b.split_at_checked(8)?;
        *b = rest;
        Some(u64::from_le_bytes(x.try_into().ok()?))
    };
    while !b.is_empty() {
        let (n, rest) = b.split_at_checked(2)?;
        let n = u16::from_le_bytes(n.try_into().ok()?) as usize;
        let (id, rest) = rest.split_at_checked(n)?;
        let id = std::str::from_utf8(id).ok()?.to_string();
        b = rest;
        let k = Kept { author: u64_at(&mut b)?, editor: u64_at(&mut b)?, at: u64_at(&mut b)?, hash: u64_at(&mut b)? };
        out.insert(id, k);
    }
    Some(out)
}

/// FNV-1a over everything an edit can change (stable across builds: the table is kept on disk).
fn values_hash(l: &Log) -> u64 {
    fn eat(h: &mut u64, b: &[u8]) {
        for x in b.iter().chain(std::iter::once(&0xffu8)) {
            *h ^= *x as u64;
            *h = h.wrapping_mul(0x0100_0000_01b3);
        }
    }
    let mut h = 0xcbf2_9ce4_8422_2325u64;
    for f in [&l.thing, &l.day, &l.amount, &l.note] {
        eat(&mut h, f.as_bytes());
    }
    h
}

/// The table [`View::Kept`] reads, from the document right before a rebuild (`prior`: how its writers were told).
pub fn kept_authors(before: &LoroDoc, prior: &Authors) -> Vec<u8> {
    let view = View::of(prior);
    let mut out = Vec::new();
    for (id, m) in entries(before, "log") {
        let Some(l) = read_log_by(id, &m, &view) else { continue };
        let Ok(n) = u16::try_from(l.id.len()) else { continue };
        out.extend_from_slice(&n.to_le_bytes());
        out.extend_from_slice(l.id.as_bytes());
        for x in [l.by_peer.unwrap_or(0), l.edit_peer.unwrap_or(0), l.at, values_hash(&l)] {
            out.extend_from_slice(&x.to_le_bytes());
        }
    }
    out
}

fn read_log_by(id: String, m: &LoroMap, view: &View) -> Option<Log> {
    let by_peer = m.get_last_editor("at");
    let editors: Vec<u64> = ["t", "d", "amt", "note"].iter().filter_map(|k| m.get_last_editor(k)).collect();
    let edit_peer = editors.iter().copied().find(|p| Some(*p) != by_peer).or(by_peer);
    let mut l = Log {
        id,
        thing: s(m, "t"),
        day: s(m, "d"),
        amount: clip(&s(m, "amt")),
        note: clip(&s(m, "note")),
        by: clip(&s(m, "by")),
        at: i(m, "at").max(0) as u64,
        by_peer,
        edit_peer,
    };
    let nz = |p: u64| (p != 0).then_some(p);
    match view {
        // S3-4 (c): an entry put back by Undo names who logged it ("ob", written with "at" by the device that put it
        // back), and that device shows as the one that changed it, so a false "ob" is visible as its change.
        View::Direct => {
            if let (Some(ValueOrContainer::Value(LoroValue::I64(ob))), true) = (m.get("ob"), m.get_last_editor("ob") == by_peer) {
                if ob > 0 && Some(ob as u64) != by_peer {
                    l.by_peer = Some(ob as u64);
                    l.edit_peer = by_peer;
                }
            }
        }
        View::Unknown => {
            l.by_peer = None;
            l.edit_peer = editors.iter().copied().find(|p| Some(*p) != by_peer);
        }
        View::Kept { rebuilder, table } => {
            let r = *rebuilder;
            if let Some(k) = table.get(&l.id).filter(|k| by_peer == Some(r) && k.at == l.at) {
                l.by_peer = nz(k.author);
                let other = editors.iter().copied().find(|p| *p != r && Some(*p) != l.by_peer);
                let rebuilder_changed = values_hash(&l) != k.hash && editors.iter().all(|p| *p == r);
                l.edit_peer = other.or(if rebuilder_changed { Some(r) } else { nz(k.editor) }).or(l.by_peer);
            }
        }
    }
    Some(l)
}

pub fn logs(doc: &LoroDoc) -> Vec<Log> {
    logs_by(doc, &Authors::Direct)
}

/// The log, newest first, naming its writers as `authors` allows (from `Replica::doc_authors`).
pub fn logs_by(doc: &LoroDoc, authors: &Authors) -> Vec<Log> {
    let view = View::of(authors);
    let mut out: Vec<Log> = entries(doc, "log").into_iter().filter_map(|(id, m)| read_log_by(id, &m, &view)).filter(readable).collect();
    out.sort_by(|a, b| (&b.day, b.at, &b.id).cmp(&(&a.day, a.at, &a.id)));
    out
}

/// How many log entries could not be read (written by another app with values this one refuses).
pub fn unreadable(doc: &LoroDoc) -> usize {
    entries(doc, "log").into_iter().filter_map(|(id, m)| read_log(id, &m)).filter(|l| !readable(l)).count()
}

// ---------- writing ----------

fn next_order(doc: &LoroDoc) -> f64 {
    entries(doc, "thing").iter().map(|(_, m)| f(m, "order")).fold(0.0, f64::max) + 1.0
}

/// Create (id None) or change a thing. Returns its id.
pub fn set_thing(doc: &LoroDoc, id: Option<&str>, name: &str, kind: &str, room: &str, every: i64, amount: &str) -> Result<String> {
    let name = clip(name);
    if name.is_empty() {
        return Err(Error::Invalid("name".into()));
    }
    if !KINDS.contains(&kind) || !(0..=MAX_EVERY).contains(&every) {
        return Err(Error::Invalid("thing".into()));
    }
    let (id, m) = match id {
        Some(id) => (id.to_string(), child(doc, "thing", id).ok_or(Error::NotFound)?),
        None => {
            let id = new_id();
            let order = next_order(doc);
            let m = doc.get_map("thing").insert_container(&id, LoroMap::new()).map_err(loro)?;
            m.insert("order", order).map_err(loro)?;
            (id, m)
        }
    };
    // Only what changed is written, so two people editing different fields both keep theirs.
    for (k, v) in [("name", name), ("kind", kind.to_string()), ("room", clip(room)), ("amt", clip(amount))] {
        if s(&m, k) != v || m.get(k).is_none() {
            m.insert(k, v.as_str()).map_err(loro)?;
        }
    }
    if i(&m, "every") != every || m.get("every").is_none() {
        m.insert("every", every).map_err(loro)?;
    }
    doc.commit();
    Ok(id)
}

/// Delete a thing (its log stays, named); `undo` brings it back.
pub fn delete_thing(doc: &LoroDoc, id: &str, now_ms: u64, undo: bool) -> Result<()> {
    let m = child(doc, "thing", id).ok_or(Error::NotFound)?;
    m.insert("gone", if undo { 0 } else { now_ms.max(1) as i64 }).map_err(loro)?;
    doc.commit();
    Ok(())
}

/// Log that a thing was done or bought on `day` (not after `today`). `by` = the name of who logs it.
pub fn add_log(doc: &LoroDoc, thing: &str, day: &str, today: &str, amount: &str, note: &str, by: &str, now_ms: u64) -> Result<String> {
    check_log(doc, thing, day, today)?;
    let id = new_id();
    let m = doc.get_map("log").insert_container(&id, LoroMap::new()).map_err(loro)?;
    for (k, v) in [("t", thing.to_string()), ("d", day.to_string()), ("amt", clip(amount)), ("note", clip(note)), ("by", clip(by))] {
        m.insert(k, v.as_str()).map_err(loro)?;
    }
    m.insert("at", now_ms as i64).map_err(loro)?;
    doc.commit();
    Ok(id)
}

fn check_log(doc: &LoroDoc, thing: &str, day: &str, today: &str) -> Result<()> {
    let here = child(doc, "thing", thing).filter(|m| i(m, "gone") == 0).ok_or(Error::NotFound)?;
    let _ = here;
    match (day_number(day), day_number(today)) {
        (Some(d), Some(t)) if d <= t => Ok(()),
        _ => Err(Error::Invalid("date".into())),
    }
}

/// Change a log entry's day, amount or note.
pub fn set_log(doc: &LoroDoc, id: &str, day: &str, today: &str, amount: &str, note: &str) -> Result<()> {
    let m = child(doc, "log", id).ok_or(Error::NotFound)?;
    let thing = s(&m, "t");
    check_log(doc, &thing, day, today)?;
    for (k, v) in [("d", day.to_string()), ("amt", clip(amount)), ("note", clip(note))] {
        if s(&m, k) != v {
            m.insert(k, v.as_str()).map_err(loro)?;
        }
    }
    doc.commit();
    Ok(())
}

/// Delete a log entry (Undo = [`restore_log`] with the entry as it was read).
pub fn delete_log(doc: &LoroDoc, id: &str) -> Result<()> {
    child(doc, "log", id).ok_or(Error::NotFound)?;
    doc.get_map("log").delete(id).map_err(loro)?;
    doc.commit();
    Ok(())
}

/// Put a deleted log entry back with its id, who logged it and when (Undo).
pub fn restore_log(doc: &LoroDoc, l: &Log) -> Result<()> {
    if !our_id(&l.id) || !our_id(&l.thing) || !valid_date(&l.day) {
        return Err(Error::Invalid("log".into()));
    }
    let m = doc.get_map("log").insert_container(&l.id, LoroMap::new()).map_err(loro)?;
    for (k, v) in [("t", &l.thing), ("d", &l.day), ("amt", &l.amount), ("note", &l.note), ("by", &l.by)] {
        m.insert(k, v.as_str()).map_err(loro)?;
    }
    m.insert("at", l.at as i64).map_err(loro)?;
    if let Some(ob) = l.by_peer.filter(|p| *p < (1u64 << 63)) {
        m.insert("ob", ob as i64).map_err(loro)?; // who logged it, not who pressed Undo (S3-4 c)
    }
    doc.commit();
    Ok(())
}

/// A backup's home added into a home here (cold UX review U-K2, APP-RULES 273): each thing joins the one with the
/// same id, else the same name and kind, else it is added; each log entry keeps its id, so the same file twice adds
/// nothing. Returns (things added, log entries added, log entries already here).
pub fn merge_into(doc: &LoroDoc, things_in: &[Thing], logs_in: &[Log]) -> Result<(usize, usize, usize)> {
    let here = things(doc);
    let mut map: BTreeMap<String, String> = BTreeMap::new();
    let mut added_things = 0;
    for t in things_in {
        let id = if child(doc, "thing", &t.id).is_some() {
            t.id.clone()
        } else if let Some(h) = here.iter().find(|h| h.kind == t.kind && h.name.trim().to_lowercase() == t.name.trim().to_lowercase()) {
            h.id.clone()
        } else {
            added_things += 1;
            set_thing(doc, None, &t.name, &t.kind, &t.room, t.every, &t.amount)?
        };
        map.insert(t.id.clone(), id);
    }
    let (mut added, mut same) = (0, 0);
    for l in logs_in {
        let Some(thing) = map.get(&l.thing) else { continue };
        if child(doc, "log", &l.id).is_some() {
            same += 1;
            continue;
        }
        let copy = Log { thing: thing.clone(), by_peer: None, edit_peer: None, ..l.clone() };
        if restore_log(doc, &copy).is_ok() {
            added += 1;
        }
    }
    Ok((added_things, added, same))
}

#[cfg(test)]
mod merge_tests {
    use super::*;

    #[test]
    fn a_backup_merges_into_a_home_in_use() {
        // pinned: a person who already started on the new phone restores last month's backup
        let old = LoroDoc::new();
        let sheets = set_thing(&old, None, "Change the sheets", "do", "Bedroom", 14, "").unwrap();
        let soap = set_thing(&old, None, "Shampoo", "buy", "", 0, "1 L").unwrap();
        add_log(&old, &sheets, "2026-11-01", "2026-11-30", "", "", "Ana", 1).unwrap();
        add_log(&old, &sheets, "2026-11-15", "2026-11-30", "", "", "Ana", 2).unwrap();
        add_log(&old, &soap, "2026-11-10", "2026-11-30", "1 L", "", "Ana", 3).unwrap();
        let new = LoroDoc::new();
        let mine = set_thing(&new, None, "change the sheets", "do", "", 14, "").unwrap();
        add_log(&new, &mine, "2026-11-29", "2026-11-30", "", "", "Ana", 4).unwrap();
        let (t, a, s) = merge_into(&new, &things(&old), &logs(&old)).unwrap();
        assert_eq!((t, a, s), (1, 3, 0), "Shampoo is new, the sheets join the one here");
        assert_eq!(things(&new).len(), 2);
        assert_eq!(logs(&new).iter().filter(|l| l.thing == mine).count(), 3);
        assert_eq!(merge_into(&new, &things(&old), &logs(&old)).unwrap(), (0, 0, 3), "the same file twice adds nothing");
    }
}

#[cfg(test)]
mod tests {
    use super::*;

    fn d(v: &[&str]) -> Vec<String> {
        v.iter().map(|s| s.to_string()).collect()
    }

    fn thing(every: i64) -> Thing {
        Thing { id: "00000000000000aa".into(), name: "Sheets".into(), kind: "do".into(), room: String::new(), every, amount: String::new(), order: 1.0 }
    }

    #[test]
    fn days_count_across_months_and_leap_years() {
        // pinned: 2028 is a leap year, 2100 is not
        assert_eq!(day_number("2028-03-01").unwrap() - day_number("2028-02-28").unwrap(), 2);
        assert_eq!(day_number("2100-03-01").unwrap() - day_number("2100-02-28").unwrap(), 1);
        assert_eq!(day_of(day_number("2026-12-31").unwrap() + 1), "2027-01-01");
        for bad in ["2026-02-30", "2026-13-01", "0206-01-01", "2026-1-01", "", "2026-00-10"] {
            assert!(day_number(bad).is_none(), "{bad}");
        }
    }

    #[test]
    fn next_is_last_plus_the_interval() {
        // pinned: sheets every 14 days, changed Nov 15 -> Nov 29; across a year end too
        assert_eq!(next_due("2026-11-15", 14).as_deref(), Some("2026-11-29"));
        assert_eq!(next_due("2026-12-25", 10).as_deref(), Some("2027-01-04"));
        assert_eq!(next_due("2026-11-15", 0), None, "no interval, no next day");
        assert_eq!(next_due("not a day", 3), None);
    }

    #[test]
    fn learned_interval_is_the_middle_of_the_last_six_gaps() {
        assert_eq!(learned_interval(&d(&["2026-11-01"])), None, "one time teaches nothing");
        // pinned: gaps 30, 31 -> an even count takes the mean of the two middle gaps, a half rounded up: 31
        assert_eq!(learned_interval(&d(&["2026-09-01", "2026-10-01", "2026-11-01"])), Some(31));
        // pinned: gaps 10, 10, 40 (one long trip) -> 10, the odd gap doesn't count
        assert_eq!(learned_interval(&d(&["2026-01-01", "2026-01-11", "2026-01-21", "2026-03-02"])), Some(10));
        // pinned: only the last 6 gaps: 7 old gaps of 100 days, then 6 gaps of 5 days -> 5
        let mut v = Vec::new();
        let mut z = day_number("2020-01-01").unwrap();
        for _ in 0..8 {
            v.push(day_of(z));
            z += 100;
        }
        z -= 100;
        for _ in 0..6 {
            z += 5;
            v.push(day_of(z));
        }
        assert_eq!(learned_interval(&v), Some(5));
        // pinned: two logs on one day are one time; any order is fine
        assert_eq!(learned_interval(&d(&["2026-11-20", "2026-11-06", "2026-11-20"])), Some(14));
        assert_eq!(learned_interval(&d(&["2026-11-20", "2026-11-20"])), None);
        // pinned: unreadable days are left out, not counted as gaps
        assert_eq!(learned_interval(&d(&["2026-11-01", "garbage", "2026-11-04"])), Some(3));
    }

    #[test]
    fn buckets_from_days_left() {
        // pinned: -1 late, 0 today, 1..=7 this week, 8+ later, unknown = none
        assert_eq!(bucket(Some(-1)), Bucket::Late);
        assert_eq!(bucket(Some(-400)), Bucket::Late);
        assert_eq!(bucket(Some(0)), Bucket::Today);
        assert_eq!(bucket(Some(1)), Bucket::Week);
        assert_eq!(bucket(Some(7)), Bucket::Week);
        assert_eq!(bucket(Some(8)), Bucket::Later);
        assert_eq!(bucket(None), Bucket::Unknown);
    }

    #[test]
    fn a_set_interval_wins_over_the_learned_one() {
        let days = d(&["2026-11-01", "2026-11-04", "2026-11-07"]);
        let st = status(thing(14), &days, "2026-11-10");
        // pinned: last Nov 7 + 14 = Nov 21, 11 days left -> later; learned 3 still reported
        assert_eq!(st.next.as_deref(), Some("2026-11-21"));
        assert_eq!((st.days_left, st.bucket, st.learned, st.count), (Some(11), Bucket::Later, Some(3), 3));
        let st = status(thing(0), &days, "2026-11-10");
        // pinned: learned 3 -> Nov 10 = today
        assert_eq!((st.next.as_deref(), st.bucket), (Some("2026-11-10"), Bucket::Today));
        let st = status(thing(0), &d(&["2026-11-01"]), "2026-11-10");
        assert_eq!((st.next, st.bucket, st.last.as_deref()), (None, Bucket::Unknown, Some("2026-11-01")));
        let st = status(thing(30), &[], "2026-11-10");
        assert_eq!((st.next, st.bucket, st.count), (None, Bucket::Unknown, 0), "never done: nothing to count from");
    }

    #[test]
    fn home_list_order_and_logging() {
        let doc = LoroDoc::new();
        let sheets = set_thing(&doc, None, "Sheets", "do", "Bedroom", 14, "").unwrap();
        let shampoo = set_thing(&doc, None, "Shampoo", "buy", "Bathroom", 0, "1 L").unwrap();
        let plants = set_thing(&doc, None, "Plants", "do", "", 3, "").unwrap();
        let _new = set_thing(&doc, None, "Fridge", "do", "Kitchen", 30, "").unwrap();
        add_log(&doc, &sheets, "2026-11-01", "2026-11-20", "", "", "Ana", 1).unwrap(); // next Nov 15: 5 late
        add_log(&doc, &plants, "2026-11-17", "2026-11-20", "", "", "Ana", 2).unwrap(); // next Nov 20: today
        add_log(&doc, &shampoo, "2026-09-20", "2026-11-20", "1 L", "", "Ana", 3).unwrap();
        add_log(&doc, &shampoo, "2026-10-20", "2026-11-20", "1 L", "", "Ana", 4).unwrap(); // learned 30: next Nov 19: 1 late
        let h = home(&doc, "2026-11-20");
        let names: Vec<(&str, &str)> = h.things.iter().map(|s| (s.thing.name.as_str(), s.bucket.key())).collect();
        // pinned: most late first, then today, then never done
        assert_eq!(names, vec![("Sheets", "late"), ("Shampoo", "late"), ("Plants", "today"), ("Fridge", "none")]);
        assert_eq!(h.things[0].days_left, Some(-5));
        // a future day is refused; a deleted thing can't be logged and leaves the list, its log stays
        assert!(add_log(&doc, &sheets, "2026-11-21", "2026-11-20", "", "", "Ana", 5).is_err());
        delete_thing(&doc, &plants, 9, false).unwrap();
        assert!(add_log(&doc, &plants, "2026-11-20", "2026-11-20", "", "", "Ana", 6).is_err());
        assert_eq!(home(&doc, "2026-11-20").things.len(), 3);
        assert_eq!(logs(&doc).len(), 4);
        assert_eq!(thing_names(&doc).get(&plants).map(String::as_str), Some("Plants"));
        delete_thing(&doc, &plants, 9, true).unwrap();
        assert_eq!(home(&doc, "2026-11-20").things.len(), 4);
    }

    #[test]
    fn delete_and_restore_a_log_keeps_who_and_when() {
        let doc = LoroDoc::new();
        let t = set_thing(&doc, None, "Sheets", "do", "", 14, "").unwrap();
        let id = add_log(&doc, &t, "2026-11-01", "2026-11-20", "", "clean ones", "Ana", 77).unwrap();
        let before = logs(&doc).remove(0);
        delete_log(&doc, &id).unwrap();
        assert!(logs(&doc).is_empty());
        restore_log(&doc, &before).unwrap();
        let after = logs(&doc).remove(0);
        assert_eq!((after.id, after.day, after.note, after.by, after.at), (before.id, before.day, before.note, before.by, before.at));
    }

    #[test]
    fn foreign_values_are_not_read() {
        let doc = LoroDoc::new();
        let t = set_thing(&doc, None, "Sheets", "do", "", 14, "").unwrap();
        // Another member's app wrote a log with a bad day, a bad id and a thing id that isn't ours.
        for (id, thing, day) in [("0000000000000001", t.as_str(), "2026-02-30"), ("not-ours", t.as_str(), "2026-11-01"), ("0000000000000002", "x", "2026-11-01")] {
            let m = doc.get_map("log").insert_container(id, LoroMap::new()).unwrap();
            m.insert("t", thing).unwrap();
            m.insert("d", day).unwrap();
        }
        let m = doc.get_map("thing").insert_container("0000000000000003", LoroMap::new()).unwrap();
        m.insert("name", "\u{202E}Odd").unwrap();
        m.insert("kind", "rent").unwrap();
        m.insert("every", 1_000_000_000i64).unwrap();
        doc.commit();
        assert!(logs(&doc).is_empty());
        assert_eq!(unreadable(&doc), 3, "the bad day, the id this app doesn't make and the bad thing id");
        assert_eq!(things(&doc).len(), 1, "a kind this version doesn't know is not shown");
        m.insert("kind", "do").unwrap();
        doc.commit();
        let odd = things(&doc).into_iter().find(|x| x.id == "0000000000000003").unwrap();
        // pinned: direction characters go, the interval is held to ten years
        assert_eq!((odd.name.as_str(), odd.every), ("Odd", MAX_EVERY));
    }

    #[test]
    fn set_thing_refuses_bad_input() {
        let doc = LoroDoc::new();
        assert!(set_thing(&doc, None, "  ", "do", "", 0, "").is_err());
        assert!(set_thing(&doc, None, "X", "rent", "", 0, "").is_err());
        assert!(set_thing(&doc, None, "X", "do", "", -1, "").is_err());
        assert!(set_thing(&doc, None, "X", "do", "", MAX_EVERY + 1, "").is_err());
        assert!(set_thing(&doc, Some("0000000000000009"), "X", "do", "", 0, "").is_err());
    }
}
