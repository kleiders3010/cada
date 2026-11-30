//! Cada: the home calls (kt_tasks::things over a list document). Days are "YYYY-MM-DD" in the person's own
//! calendar (the app passes `today`).

use std::time::{SystemTime, UNIX_EPOCH};

use kt_tasks::things as t;

use crate::{fail, KtError, KtNode};

#[derive(Clone, Debug, uniffi::Record)]
pub struct ThingItem {
    pub id: String,
    pub name: String,
    /// "do" or "buy".
    pub kind: String,
    pub room: String,
    /// Days as set; 0 = learned from the log.
    pub every: i64,
    pub amount: String,
    /// The latest day it was done or bought ("" = never).
    pub last: String,
    pub count: u32,
    /// Learned from the log (0 = not yet).
    pub learned: i64,
    /// The interval used (0 = none yet).
    pub interval: i64,
    /// "" = not known yet.
    pub next: String,
    /// Days until `next`; negative = late. Only meaningful when `next` isn't "".
    pub days_left: i64,
    /// "late", "today", "week", "later" or "none".
    pub bucket: String,
}

#[derive(Clone, Debug, uniffi::Record)]
pub struct DeletedHomeItem {
    pub list: crate::ListItem,
    /// Times logged in it.
    pub times: u32,
}

#[derive(Clone, Debug, uniffi::Record)]
pub struct MergedItem {
    /// Homes made for the backup's homes that had no namesake here.
    pub homes: u32,
    /// Times (log entries) added, and those already here.
    pub added: u32,
    pub same: u32,
}

#[derive(Clone, Debug, uniffi::Record)]
pub struct HomeView {
    pub name: String,
    pub things: Vec<ThingItem>,
}

#[derive(Clone, Debug, uniffi::Record)]
pub struct LogItem {
    pub id: String,
    pub thing_id: String,
    /// The thing's name (deleted ones too).
    pub thing_name: String,
    pub day: String,
    pub amount: String,
    pub note: String,
    /// Who logged it: from the device that wrote it when known here, else the name their app stored.
    pub by: String,
    /// Who changed it later, when that was someone else ("" if nobody).
    pub edited_by: String,
    pub at_ms: u64,
    /// The device that logged it (for Undo to keep it; 0 = not known).
    pub by_peer: u64,
}

/// One quoted CSV field. Control characters go; a field that, after leading spaces, starts with = + - @ would
/// start a formula in a spreadsheet and gets a leading ' (round 5, S9: texts come from every member).
fn csv_cell(s: &str) -> String {
    let clean: String = s.chars().filter(|c| !c.is_control() && !kt_tasks::is_invisible(*c)).collect();
    let lead = clean.trim_start();
    let s = if lead.starts_with(['=', '+', '-', '@']) && lead.parse::<f64>().is_err() { format!("'{clean}") } else { clean };
    format!("\"{}\"", s.replace('"', "\"\""))
}

#[cfg(test)]
mod csv_tests {
    /// pinned: no exported cell can start a formula (round 5, S9).
    #[test]
    fn formulas_are_neutralised() {
        for bad in ["=1+1", " =HYPERLINK(\"x\")", "\t=cmd", "\r@SUM(A1)", "+x", "-x"] {
            let c = super::csv_cell(bad);
            assert!(c.starts_with("\"'"), "{bad:?} -> {c}");
            assert!(!c.chars().any(char::is_control));
        }
        assert_eq!(super::csv_cell("-12.50"), "\"-12.50\"", "numbers stay numbers");
        // pinned: QR Q2-7, an invisible character can't hide a formula start
        for bad in ["\u{FEFF}=cmd", "\u{200B}+1+1", "\u{202E}@x"] {
            let c = super::csv_cell(bad);
            assert!(c.starts_with("\"'") && !c.chars().any(kt_tasks::is_invisible), "{bad:?} -> {c}");
        }
        assert_eq!(super::csv_cell("Shampoo \"Pro\""), "\"Shampoo \"\"Pro\"\"\"");
    }
}

/// Document peer (one per device) -> the person's name.
type Who = std::collections::BTreeMap<u64, String>;

fn item(s: t::Status) -> ThingItem {
    ThingItem {
        last: s.last.unwrap_or_default(),
        count: s.count as u32,
        learned: s.learned.unwrap_or(0),
        interval: s.interval.unwrap_or(0),
        days_left: s.days_left.unwrap_or(0),
        next: s.next.unwrap_or_default(),
        bucket: s.bucket.key().to_string(),
        id: s.thing.id,
        name: s.thing.name,
        kind: s.thing.kind,
        room: s.thing.room,
        every: s.thing.every,
        amount: s.thing.amount,
    }
}

/// `who` names the writing devices; a device it does not know (left the home since) keeps the stored name.
fn log_item(l: t::Log, names: &std::collections::BTreeMap<String, String>, who: &Who) -> LogItem {
    let by = l.by_peer.and_then(|p| who.get(&p).cloned()).unwrap_or_else(|| l.by.clone());
    let edited_by = match (l.edit_peer, l.by_peer) {
        (Some(e), b) if Some(e) != b => who.get(&e).cloned().filter(|n| *n != by).unwrap_or_default(),
        _ => String::new(),
    };
    LogItem {
        edited_by,
        thing_name: names.get(&l.thing).cloned().unwrap_or_default(),
        by_peer: l.by_peer.unwrap_or(0),
        id: l.id,
        thing_id: l.thing,
        day: l.day,
        amount: l.amount,
        note: l.note,
        by,
        at_ms: l.at,
    }
}

fn now_ms() -> u64 {
    SystemTime::now().duration_since(UNIX_EPOCH).map(|d| d.as_millis() as u64).unwrap_or(0)
}

#[uniffi::export]
impl KtNode {
    /// The home list on `today`, sorted (late first, then today, this week, later, not known yet).
    pub fn home(&self, list_id: String, today: String) -> Result<HomeView, KtError> {
        let l = self.list(&list_id)?;
        let h = self.app.read(&l, |d| t::home(d, &today)).map_err(fail)?;
        Ok(HomeView { name: h.name, things: h.things.into_iter().map(item).collect() })
    }

    /// The whole log, newest first (`thing_id` Some = only that thing's).
    pub fn home_log(&self, list_id: String, thing_id: Option<String>) -> Result<Vec<LogItem>, KtError> {
        let l = self.list(&list_id)?;
        // A name two people share carries the short tag, as in "Shared with" (S3-4: same name, not the same person).
        let people = self.app.people(&l);
        let label = |p: &kt_tasks::app::Person| {
            if people.iter().filter(|o| o.name == p.name).count() > 1 {
                let key = p.devices.iter().min().map(|d| d.0).unwrap_or_default();
                format!("{} \u{b7} {}", p.name, kt_tasks::appearance::avatar(&key).1)
            } else {
                p.name.clone()
            }
        };
        let who: Who = people
            .iter()
            .flat_map(|p| p.devices.iter().map(|d| (kt_engine::ids::peer_id_for(d), label(p))).collect::<Vec<_>>())
            .collect();
        self.app
            .read_authored(&l, |d, authors| {
                let names = t::thing_names(d);
                t::logs_by(d, authors)
                    .into_iter()
                    .filter(|x| thing_id.as_ref().is_none_or(|id| *id == x.thing))
                    .map(|x| log_item(x, &names, &who))
                    .collect()
            })
            .map_err(fail)
    }

    /// How many log entries could not be read (another app wrote values this one refuses; round 5, S4).
    pub fn home_unreadable(&self, list_id: String) -> Result<u32, KtError> {
        let l = self.list(&list_id)?;
        self.app.read(&l, |d| t::unreadable(d) as u32).map_err(fail)
    }

    /// Add (`thing_id` None) or change a thing. Returns its id.
    pub fn set_thing(&self, list_id: String, thing_id: Option<String>, name: String, kind: String, room: String, every: i64, amount: String) -> Result<String, KtError> {
        let l = self.list(&list_id)?;
        let id = self.app.edit(&l, |d| t::set_thing(d, thing_id.as_deref(), &name, &kind, &room, every, &amount)).map_err(fail)?;
        self.notify();
        Ok(id)
    }

    pub fn delete_thing(&self, list_id: String, thing_id: String, undo: bool) -> Result<(), KtError> {
        let l = self.list(&list_id)?;
        self.app.edit(&l, |d| t::delete_thing(d, &thing_id, now_ms(), undo)).map_err(fail)?;
        self.notify();
        Ok(())
    }

    /// Log that a thing was done or bought on `day` (today or before). Returns the entry's id (for Undo).
    pub fn add_log(&self, list_id: String, thing_id: String, day: String, today: String, amount: String, note: String) -> Result<String, KtError> {
        let l = self.list(&list_id)?;
        let by = self.app.display_name();
        let id = self.app.edit(&l, |d| t::add_log(d, &thing_id, &day, &today, &amount, &note, &by, now_ms())).map_err(fail)?;
        self.notify();
        Ok(id)
    }

    pub fn set_log(&self, list_id: String, log_id: String, day: String, today: String, amount: String, note: String) -> Result<(), KtError> {
        let l = self.list(&list_id)?;
        self.app.edit(&l, |d| t::set_log(d, &log_id, &day, &today, &amount, &note)).map_err(fail)?;
        self.notify();
        Ok(())
    }

    pub fn delete_log(&self, list_id: String, log_id: String) -> Result<(), KtError> {
        let l = self.list(&list_id)?;
        self.app.edit(&l, |d| t::delete_log(d, &log_id)).map_err(fail)?;
        self.notify();
        Ok(())
    }

    /// Undo a delete: the entry as `home_log` showed it.
    pub fn restore_log(&self, list_id: String, log: LogItem) -> Result<(), KtError> {
        let l = self.list(&list_id)?;
        let x = t::Log {
            id: log.id,
            thing: log.thing_id,
            day: log.day,
            amount: log.amount,
            note: log.note,
            by: log.by,
            at: log.at_ms,
            by_peer: (log.by_peer != 0).then_some(log.by_peer),
            edit_peer: None,
        };
        self.app.edit(&l, |d| t::restore_log(d, &x)).map_err(fail)?;
        self.notify();
        Ok(())
    }

    /// The log as CSV (day, thing, kind, room, amount, note, by): one line per time done or bought.
    /// `spanish`: headers and kinds in Spanish and ";" between cells (Excel in Spanish splits on ";"; U-K8). The file
    /// starts with a UTF-8 byte order mark so Excel reads "Baño" as written.
    pub fn export_csv(&self, list_id: String, spanish: bool) -> Result<String, KtError> {
        let l = self.list(&list_id)?;
        let things: std::collections::BTreeMap<String, (String, String)> =
            self.app.read(&l, |d| t::things(d).into_iter().map(|x| (x.id, (x.kind, x.room))).collect()).map_err(fail)?;
        let q = csv_cell;
        let (sep, head, todo, tobuy) = if spanish {
            (";", "Día;Qué;Tipo;Lugar;Cantidad;Nota;Quién", "Para hacer", "Para comprar")
        } else {
            (",", "Day,Thing,Kind,Room,Amount,Note,By", "To do", "To buy")
        };
        let mut out = String::from("\u{FEFF}");
        out.push_str(head);
        out.push('\n');
        for x in self.home_log(list_id, None)? {
            let (kind, room) = things.get(&x.thing_id).cloned().unwrap_or_default();
            let kind = match kind.as_str() { "do" => todo, "buy" => tobuy, _ => "" };
            out.push_str(&[q(&x.day), q(&x.thing_name), q(kind), q(&room), q(&x.amount), q(&x.note), q(&x.by)].join(sep));
            out.push('\n');
        }
        Ok(out)
    }

    /// Deleted homes (cold UX review U-K4: "Deleted homes" with Put back), each with how many times were logged in
    /// it; put one back with `restore_list`.
    pub fn deleted_homes(&self) -> Vec<DeletedHomeItem> {
        self.app
            .deleted_lists()
            .into_iter()
            .map(|l| {
                let n = self.app.read(&l, |d| t::logs(d).len()).unwrap_or(0) as u32;
                DeletedHomeItem { list: self.list_item(l), times: n }
            })
            .collect()
    }

    /// Restore a backup on a device already in use (cold UX review U-K2): its homes' things and times are added to
    /// the homes here with the same names (new homes for the others); the same file twice adds nothing.
    pub fn merge_backup(&self, backup: Vec<u8>, password: Option<String>) -> Result<MergedItem, KtError> {
        let b = match kt_engine::replica::backup::open_with(&backup, password.as_deref()) {
            Ok(b) => b,
            Err(_) if kt_engine::replica::backup::needs_password(&backup) => return Err(fail(kt_engine::replica::backup::WRONG_PASSWORD)),
            Err(_) => return Err(fail("This isn't a Cada backup file.")),
        };
        let (homes, added, same) = self.app.merge_backup(&b).map_err(fail)?;
        self.notify();
        Ok(MergedItem { homes: homes as u32, added: added as u32, same: same as u32 })
    }
}
