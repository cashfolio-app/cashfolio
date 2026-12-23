//! Wallet (BudgetBakers) CSV export: one row per record, semicolon CSV with
//! `account;category;currency;amount;ref_currency_amount;type;payment_type;note;date;transfer;payee;labels`.
//!
//! Parsed by the generic CSV import ([`super::moneymoney_import`]), which calls
//! in here for what differs: `amount` carries no sign (`type` says
//! `Expense`/`Income`), `labels` become tags, `account` names the source account (not a
//! counterparty IBAN), `note` holds the bank's purpose text, `payee` may end in
//! the counterparty's IBAN or creditor ID, and `date` is a UTC timestamp. The
//! source account goes through [`super::moneystats::select_account`] like the
//! other multi-account export.

use jiff::Timestamp;
use jiff::tz::TimeZone;

use super::moneymoney_import::{Field, MmRow};
use crate::connectors::fints::pain008::validate_creditor_id;
use crate::iban::{normalize_iban, validate_iban};

/// Columns of the export beyond those the generic CSV import maps.
pub(super) struct Layout {
    account: Option<usize>,
    kind: usize,
    date: Option<usize>,
    labels: Option<usize>,
}

impl Layout {
    /// Recognises the export by its normalised headers and fixes the column
    /// mapping of the generic import. `None` = another format.
    pub(super) fn detect(headers: &[String], cols: &mut [Option<Field>]) -> Option<Self> {
        let col = |name: &str| headers.iter().position(|h| h == name);
        col("refcurrencyamount")?;
        col("paymenttype")?;
        let kind = col("type")?;
        let account = col("account");
        if let Some(i) = account {
            cols[i] = None;
        }
        if let Some(i) = col("note") {
            cols[i] = Some(Field::Purpose);
        }
        Some(Self {
            account,
            kind,
            date: col("date"),
            labels: col("labels"),
        })
    }

    /// Fills in the source account, the sign, the local booking date and the
    /// counterparty's IBAN or creditor ID, and the tags.
    pub(super) fn complete(&self, row: &mut MmRow, cells: &[String]) {
        let cell = |c: Option<usize>| c.and_then(|i| cells.get(i)).map_or("", |s| s.trim());
        row.source_account = crate::text::clean_bank_text(cell(self.account));
        match cell(Some(self.kind)).to_ascii_lowercase().as_str() {
            "expense" => row.amount_cents = -row.amount_cents.abs(),
            "income" => row.amount_cents = row.amount_cents.abs(),
            _ => {}
        }
        if let Some(date) = local_date(cell(self.date), &TimeZone::system()) {
            row.booking_date = date;
        }
        split_payee(row);
        row.tags = labels(cell(self.labels));
    }
}

/// The day a UTC timestamp (`2024-01-15T23:30:00.000Z`) falls on in `tz`.
/// `None` for anything else: the generic date parsing then stands.
fn local_date(cell: &str, tz: &TimeZone) -> Option<String> {
    let ts: Timestamp = cell.parse().ok()?;
    Some(crate::dates::iso(tz.to_datetime(ts).date()))
}

/// Label names of one record, separated by `,` (`Reise, Arbeit`). A name the tags do
/// not accept (longer than 64 characters) is left out, not the record.
fn labels(cell: &str) -> Vec<String> {
    let mut out: Vec<String> = Vec::new();
    for name in cell.split(',') {
        if let Ok(name) = crate::tags::clean_name(name)
            && !out
                .iter()
                .any(|n| crate::tags::fold(n) == crate::tags::fold(&name))
        {
            out.push(name);
        }
    }
    out
}

/// `Name, DE89…`: a valid IBAN or creditor ID after the last comma moves to
/// its own field. Anything else („Muster, Max“) stays the name.
fn split_payee(row: &mut MmRow) {
    let Some((name, id)) = row.name.rsplit_once(',') else {
        return;
    };
    let id = normalize_iban(id);
    if row.iban.is_empty() && validate_iban(&id) {
        row.iban = id;
    } else if row.creditor_id.is_empty() && validate_creditor_id(&id) {
        row.creditor_id = id;
    } else {
        return;
    }
    row.name = name.trim().to_string();
}

#[cfg(test)]
mod tests {
    use std::sync::Arc;

    use super::super::moneymoney_import::parse_export;
    use super::*;
    use crate::vault::Vault;

    fn vault() -> (crate::test_support::TempDir, Arc<Vault>) {
        let dir = crate::test_support::TempDir::new("wallet");
        let path = dir.join("v.db");
        let v = Vault::open(path.to_string_lossy().to_string(), vec![5u8; 32]).unwrap();
        (dir, v)
    }

    /// Synthetic export of one account: amounts without sign, an IBAN and a
    /// creditor ID behind the payee, a payee with a comma in the name.
    const CSV: &str = "account;category;currency;amount;ref_currency_amount;type;payment_type;note;date;transfer;payee;labels
Girokonto;Groceries;EUR;12.34;12.34;Expense;Debit card;Kartenzahlung Markt;2024-01-02T09:15:00.000Z;false;Markt GmbH, DE89370400440532013000;Urlaub, Familie
Girokonto;Wage, invoices;EUR;2500.00;2500.00;Income;Transfer;Gehalt Januar;2024-01-31T10:00:00.000Z;false;Muster, Max;Arbeit
Girokonto;Public transport;EUR;49.00;49.00;Expense;Transfer;Ticket;2024-02-01T00:00:48.702Z;false;Bahn AG, DE98ZZZ09999999999;
";

    #[test]
    fn maps_columns_sign_and_payee() {
        let rows = parse_export(CSV.as_bytes()).unwrap();
        assert_eq!(rows.len(), 3);
        let r = &rows[0];
        assert_eq!(r.source_account, "Girokonto");
        assert_eq!(r.amount_cents, -1234); // „Expense“ without sign
        assert_eq!(r.currency, "EUR");
        assert_eq!(r.purpose, "Kartenzahlung Markt"); // „note“ is the bank text
        assert_eq!(r.note, "");
        assert_eq!(r.name, "Markt GmbH");
        assert_eq!(r.iban, "DE89370400440532013000"); // „account“ is never the IBAN
        assert_eq!(r.category_path(), vec!["Groceries".to_string()]);
        assert_eq!(r.tags, vec!["Urlaub".to_string(), "Familie".to_string()]);
        assert_eq!(rows[1].tags, vec!["Arbeit".to_string()]);
        assert!(rows[2].tags.is_empty());

        assert_eq!(rows[1].amount_cents, 250000); // „Income“ stays positive
        assert_eq!(rows[1].name, "Muster, Max"); // no IBAN after the comma
        assert_eq!(rows[1].iban, "");

        assert_eq!(rows[2].amount_cents, -4900);
        assert_eq!(rows[2].name, "Bahn AG");
        assert_eq!(rows[2].creditor_id, "DE98ZZZ09999999999");
    }

    #[test]
    fn labels_are_split_and_cleaned() {
        assert_eq!(labels("Reise, Arbeit,  reise ,"), vec!["Reise", "Arbeit"]);
        assert!(labels(&"x".repeat(65)).is_empty());
        assert!(labels("").is_empty());
    }

    /// (tag name, booking count) of the vault, sorted by name.
    fn tag_counts(v: &Vault) -> Vec<(String, i64)> {
        v.db()
            .unwrap()
            .prepare(
                "SELECT g.name, count(*) FROM transaction_tags l JOIN tags g ON g.id = l.tag_id
                 WHERE g.deleted_ms IS NULL GROUP BY g.name ORDER BY g.name",
            )
            .unwrap()
            .query_map([], |r| Ok((r.get(0)?, r.get(1)?)))
            .unwrap()
            .collect::<Result<_, _>>()
            .unwrap()
    }

    #[test]
    fn labels_become_tags_also_on_bookings_already_there() {
        let (_dir, v) = vault();
        let a = v
            .import_moneymoney_data(
                CSV.as_bytes().to_vec(),
                "records.csv".into(),
                None,
                true,
                true,
            )
            .unwrap();
        let tags = |list: &[(&str, i64)]| -> Vec<(String, i64)> {
            list.iter().map(|(n, c)| (n.to_string(), *c)).collect()
        };
        assert_eq!(
            tag_counts(&v),
            tags(&[("Arbeit", 1), ("Familie", 1), ("Urlaub", 1)])
        );
        // a later export labels the train ticket: the booking already here gets the
        // tag, nothing is imported twice and no tag is linked twice
        let csv = CSV.replace("DE98ZZZ09999999999;", "DE98ZZZ09999999999;urlaub");
        let b = v
            .import_moneymoney_data(
                csv.into_bytes(),
                "records.csv".into(),
                Some(a.account_id),
                true,
                true,
            )
            .unwrap();
        assert_eq!((b.imported, b.duplicates, b.enriched), (0, 3, 1));
        assert_eq!(
            tag_counts(&v),
            tags(&[("Arbeit", 1), ("Familie", 1), ("Urlaub", 2)])
        );
    }

    #[test]
    fn the_date_is_the_local_day_of_the_timestamp() {
        let berlin = TimeZone::fixed(jiff::tz::offset(1));
        let new_york = TimeZone::fixed(jiff::tz::offset(-5));
        // 23:30 UTC is already the next day at UTC+1, still the same day at UTC-5
        let late = "2024-01-15T23:30:00.000Z";
        assert_eq!(local_date(late, &berlin).as_deref(), Some("2024-01-16"));
        assert_eq!(local_date(late, &new_york).as_deref(), Some("2024-01-15"));
        assert_eq!(local_date("15.01.2024", &berlin), None);
    }

    #[test]
    fn imports_into_one_account_and_reimports_nothing() {
        let (_dir, v) = vault();
        let data = || CSV.as_bytes().to_vec();
        let a = v
            .import_moneymoney_data(data(), "records.csv".into(), None, true, true)
            .unwrap();
        assert_eq!((a.total_rows, a.imported), (3, 3));
        assert_eq!(a.balance_cents, 250000 - 1234 - 4900);
        let p = v
            .preview_moneymoney_import(data(), "records.csv".into(), Some(a.account_id))
            .unwrap();
        assert_eq!((p.total_rows, p.new_bookings), (3, 0));
    }

    #[test]
    fn a_file_with_several_accounts_needs_a_choice() {
        let (_dir, v) = vault();
        let csv = CSV.replacen("Girokonto;Public", "Kreditkarte;Public", 1);
        let err = v
            .preview_moneymoney_import(csv.into_bytes(), "records.csv".into(), None)
            .unwrap_err()
            .to_string();
        assert!(err.contains("Girokonto, Kreditkarte"), "{err}");
    }
}
