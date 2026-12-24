//! Native SQLite storage for GiroWallet transfer pairs, split-part transfer links,
//! investment portfolio positions & trades (step 77), saved filter templates (step 78),
//! and budgets over any mix of categories, accounts and labels (step 79).

use rusqlite::{Connection, OptionalExtension, params};

use crate::error::CoreError;
use crate::vault::Vault;

#[derive(Debug, Clone, PartialEq, Eq, uniffi::Record)]
#[cfg_attr(feature = "serde", derive(serde::Serialize, serde::Deserialize))]
pub struct CoreTransferPair {
    pub a_booking_id: i64,
    pub a_account_id: i64,
    pub b_booking_id: i64,
    pub b_account_id: i64,
}

#[derive(Debug, Clone, PartialEq, Eq, uniffi::Record)]
#[cfg_attr(feature = "serde", derive(serde::Serialize, serde::Deserialize))]
pub struct CoreSplitTransferLink {
    pub split_uuid: String,
    pub parent_booking_id: i64,
    pub parent_account_id: i64,
    pub mirror_booking_id: i64,
    pub target_account_id: i64,
}

#[derive(Debug, Clone, PartialEq, uniffi::Record)]
#[cfg_attr(feature = "serde", derive(serde::Serialize, serde::Deserialize))]
pub struct CorePortfolioPosition {
    pub id: String,
    pub account_id: i64,
    pub symbol: String,
    pub isin: String,
    pub name: String,
    pub shares: f64,
    pub avg_buy_price_cents: i64,
    pub last_price_cents: i64,
    pub currency: String,
    pub purchase_date: String,
    pub last_updated_unix: i64,
}

#[derive(Debug, Clone, PartialEq, uniffi::Record)]
#[cfg_attr(feature = "serde", derive(serde::Serialize, serde::Deserialize))]
pub struct CorePortfolioTrade {
    pub id: String,
    pub account_id: i64,
    pub symbol: String,
    pub isin: String,
    pub name: String,
    pub is_buy: bool,
    pub shares: f64,
    pub total_cents: i64,
    pub date_iso: String,
    pub booking_id: Option<i64>,
}

#[derive(Debug, Clone, PartialEq, Eq, uniffi::Record)]
#[cfg_attr(feature = "serde", derive(serde::Serialize, serde::Deserialize))]
pub struct CoreFilterTemplate {
    pub id: String,
    pub name: String,
    pub account_ids: Vec<i64>,
    pub include_category_ids: Vec<i64>,
    pub exclude_category_ids: Vec<i64>,
    pub include_tag_ids: Vec<i64>,
    pub exclude_tag_ids: Vec<i64>,
    pub direction: String,
    pub checked_filter: Option<bool>,
}

#[derive(Debug, Clone, PartialEq, Eq, uniffi::Record)]
#[cfg_attr(feature = "serde", derive(serde::Serialize, serde::Deserialize))]
pub struct CoreWalletBudget {
    pub id: String,
    pub name: String,
    pub period: String, // "MONTHLY" | "WEEKLY" | "YEARLY"
    pub amount_cents: i64,
    pub currency: String,
    pub category_ids: Vec<i64>, // empty = all categories
    pub account_ids: Vec<i64>,  // empty = all accounts
    pub tag_ids: Vec<i64>,      // empty = all labels
    pub notify_trending_over: bool,
    pub notify_over_budget: bool,
}

const SCHEMA_SQL: &str = "
CREATE TABLE IF NOT EXISTS transfer_pairs (
    id           INTEGER PRIMARY KEY AUTOINCREMENT,
    a_booking_id INTEGER NOT NULL REFERENCES transactions(id) ON DELETE CASCADE,
    a_account_id INTEGER NOT NULL REFERENCES accounts(id) ON DELETE CASCADE,
    b_booking_id INTEGER NOT NULL REFERENCES transactions(id) ON DELETE CASCADE,
    b_account_id INTEGER NOT NULL REFERENCES accounts(id) ON DELETE CASCADE,
    UNIQUE(a_booking_id, b_booking_id)
);
CREATE INDEX IF NOT EXISTS idx_transfer_pairs_a ON transfer_pairs(a_booking_id);
CREATE INDEX IF NOT EXISTS idx_transfer_pairs_b ON transfer_pairs(b_booking_id);

CREATE TABLE IF NOT EXISTS split_transfer_links (
    split_uuid        TEXT    PRIMARY KEY,
    parent_booking_id INTEGER NOT NULL REFERENCES transactions(id) ON DELETE CASCADE,
    parent_account_id INTEGER NOT NULL REFERENCES accounts(id) ON DELETE CASCADE,
    mirror_booking_id INTEGER NOT NULL REFERENCES transactions(id) ON DELETE CASCADE,
    target_account_id INTEGER NOT NULL REFERENCES accounts(id) ON DELETE CASCADE
);
CREATE INDEX IF NOT EXISTS idx_split_transfer_parent ON split_transfer_links(parent_booking_id);
CREATE INDEX IF NOT EXISTS idx_split_transfer_mirror ON split_transfer_links(mirror_booking_id);

CREATE TABLE IF NOT EXISTS portfolio_positions (
    id                  TEXT    PRIMARY KEY,
    account_id          INTEGER NOT NULL REFERENCES accounts(id) ON DELETE CASCADE,
    symbol              TEXT    NOT NULL,
    isin                TEXT    NOT NULL DEFAULT '',
    name                TEXT    NOT NULL,
    shares              REAL    NOT NULL DEFAULT 0.0,
    avg_buy_price_cents INTEGER NOT NULL DEFAULT 0,
    last_price_cents    INTEGER NOT NULL DEFAULT 0,
    currency            TEXT    NOT NULL DEFAULT 'EUR',
    purchase_date       TEXT    NOT NULL DEFAULT '',
    last_updated_unix   INTEGER NOT NULL DEFAULT 0
);
CREATE INDEX IF NOT EXISTS idx_portfolio_positions_acc ON portfolio_positions(account_id);

CREATE TABLE IF NOT EXISTS portfolio_trades (
    id          TEXT    PRIMARY KEY,
    account_id  INTEGER NOT NULL REFERENCES accounts(id) ON DELETE CASCADE,
    symbol      TEXT    NOT NULL,
    isin        TEXT    NOT NULL DEFAULT '',
    name        TEXT    NOT NULL,
    is_buy      INTEGER NOT NULL DEFAULT 1,
    shares      REAL    NOT NULL DEFAULT 0.0,
    total_cents INTEGER NOT NULL DEFAULT 0,
    date_iso    TEXT    NOT NULL,
    booking_id  INTEGER REFERENCES transactions(id) ON DELETE SET NULL
);
CREATE INDEX IF NOT EXISTS idx_portfolio_trades_acc ON portfolio_trades(account_id);
CREATE INDEX IF NOT EXISTS idx_portfolio_trades_booking ON portfolio_trades(booking_id);
";

const FILTER_TEMPLATES_SCHEMA_SQL: &str = "
CREATE TABLE IF NOT EXISTS filter_templates (
    id                   TEXT    PRIMARY KEY,
    name                 TEXT    NOT NULL,
    account_ids          TEXT    NOT NULL DEFAULT '',
    include_category_ids TEXT    NOT NULL DEFAULT '',
    exclude_category_ids TEXT    NOT NULL DEFAULT '',
    include_tag_ids      TEXT    NOT NULL DEFAULT '',
    exclude_tag_ids      TEXT    NOT NULL DEFAULT '',
    direction            TEXT    NOT NULL DEFAULT 'ALL',
    checked_filter       INTEGER
);
";

const WALLET_BUDGETS_SCHEMA_SQL: &str = "
CREATE TABLE IF NOT EXISTS wallet_budgets (
    id                   TEXT    PRIMARY KEY,
    name                 TEXT    NOT NULL,
    period               TEXT    NOT NULL DEFAULT 'MONTHLY',
    amount_cents         INTEGER NOT NULL DEFAULT 0,
    currency             TEXT    NOT NULL DEFAULT 'EUR',
    category_ids         TEXT    NOT NULL DEFAULT '',
    account_ids          TEXT    NOT NULL DEFAULT '',
    tag_ids              TEXT    NOT NULL DEFAULT '',
    notify_trending_over INTEGER NOT NULL DEFAULT 0,
    notify_over_budget   INTEGER NOT NULL DEFAULT 0
);
";

fn encode_ids(ids: &[i64]) -> String {
    ids.iter().map(|id| id.to_string()).collect::<Vec<_>>().join(",")
}

fn decode_ids(raw: &str) -> Vec<i64> {
    raw.split(',')
        .filter_map(|s| s.trim().parse::<i64>().ok())
        .collect()
}

fn account_exists(conn: &Connection, id: i64) -> Result<bool, CoreError> {
    Ok(conn
        .query_row("SELECT 1 FROM accounts WHERE id = ?1", [id], |_| Ok(()))
        .optional()?
        .is_some())
}

fn booking_exists(conn: &Connection, id: i64) -> Result<bool, CoreError> {
    Ok(conn
        .query_row("SELECT 1 FROM transactions WHERE id = ?1", [id], |_| Ok(()))
        .optional()?
        .is_some())
}

pub(crate) fn delete_for_account(conn: &Connection, account_id: i64) -> Result<(), CoreError> {
    conn.execute("DELETE FROM portfolio_positions WHERE account_id = ?1", [account_id])?;
    conn.execute("DELETE FROM portfolio_trades WHERE account_id = ?1", [account_id])?;
    conn.execute(
        "DELETE FROM transfer_pairs WHERE a_account_id = ?1 OR b_account_id = ?1",
        [account_id],
    )?;
    conn.execute(
        "DELETE FROM split_transfer_links WHERE parent_account_id = ?1 OR target_account_id = ?1",
        [account_id],
    )?;
    Ok(())
}

/// Step 77: create native tables for transfers, split-transfer links, and portfolio positions/trades.
pub(crate) fn migrate(conn: &Connection) -> Result<(), CoreError> {
    conn.execute_batch(SCHEMA_SQL)?;
    Ok(())
}

/// Step 78: create native `filter_templates` table for saved instant filters.
pub(crate) fn migrate_filter_templates(conn: &Connection) -> Result<(), CoreError> {
    conn.execute_batch(FILTER_TEMPLATES_SCHEMA_SQL)?;
    Ok(())
}

/// Step 79: create native `wallet_budgets` table for flexible multi-category/account/label budgets.
pub(crate) fn migrate_wallet_budgets(conn: &Connection) -> Result<(), CoreError> {
    conn.execute_batch(WALLET_BUDGETS_SCHEMA_SQL)?;
    Ok(())
}

#[uniffi::export]
impl Vault {
    pub fn list_transfer_pairs(&self) -> Result<Vec<CoreTransferPair>, CoreError> {
        let db = self.db()?;
        let mut stmt = db.prepare(
            "SELECT tp.a_booking_id, tp.a_account_id, tp.b_booking_id, tp.b_account_id
               FROM transfer_pairs tp
               JOIN transactions ta ON ta.id = tp.a_booking_id AND ta.deleted_ms IS NULL
               JOIN transactions tb ON tb.id = tp.b_booking_id AND tb.deleted_ms IS NULL
              ORDER BY tp.id",
        )?;
        let rows = stmt
            .query_map([], |r| {
                Ok(CoreTransferPair {
                    a_booking_id: r.get(0)?,
                    a_account_id: r.get(1)?,
                    b_booking_id: r.get(2)?,
                    b_account_id: r.get(3)?,
                })
            })?
            .collect::<Result<Vec<_>, _>>()?;
        Ok(rows)
    }

    pub fn upsert_transfer_pair(&self, pair: CoreTransferPair) -> Result<(), CoreError> {
        if pair.a_booking_id == pair.b_booking_id {
            return Ok(());
        }
        let db = self.db()?;
        db.execute(
            "INSERT OR REPLACE INTO transfer_pairs (a_booking_id, a_account_id, b_booking_id, b_account_id)
             VALUES (?1, ?2, ?3, ?4)",
            params![
                pair.a_booking_id,
                pair.a_account_id,
                pair.b_booking_id,
                pair.b_account_id
            ],
        )?;
        Ok(())
    }

    pub fn replace_all_transfer_pairs(&self, pairs: Vec<CoreTransferPair>) -> Result<(), CoreError> {
        let mut db = self.db()?;
        let tx = db.transaction()?;
        tx.execute("DELETE FROM transfer_pairs", [])?;
        for pair in pairs {
            if pair.a_booking_id == pair.b_booking_id {
                continue;
            }
            if !booking_exists(&tx, pair.a_booking_id)?
                || !booking_exists(&tx, pair.b_booking_id)?
                || !account_exists(&tx, pair.a_account_id)?
                || !account_exists(&tx, pair.b_account_id)?
            {
                continue;
            }
            tx.execute(
                "INSERT OR IGNORE INTO transfer_pairs (a_booking_id, a_account_id, b_booking_id, b_account_id)
                 VALUES (?1, ?2, ?3, ?4)",
                params![
                    pair.a_booking_id,
                    pair.a_account_id,
                    pair.b_booking_id,
                    pair.b_account_id
                ],
            )?;
        }
        tx.commit()?;
        Ok(())
    }

    pub fn delete_transfer_pairs_for_bookings(&self, booking_ids: Vec<i64>) -> Result<(), CoreError> {
        if booking_ids.is_empty() {
            return Ok(());
        }
        let mut db = self.db()?;
        let tx = db.transaction()?;
        for id in booking_ids {
            tx.execute(
                "DELETE FROM transfer_pairs WHERE a_booking_id = ?1 OR b_booking_id = ?1",
                [id],
            )?;
        }
        tx.commit()?;
        Ok(())
    }

    pub fn list_split_transfer_links(&self) -> Result<Vec<CoreSplitTransferLink>, CoreError> {
        let db = self.db()?;
        let mut stmt = db.prepare(
            "SELECT l.split_uuid, l.parent_booking_id, l.parent_account_id, l.mirror_booking_id, l.target_account_id
               FROM split_transfer_links l
               JOIN transactions tp ON tp.id = l.parent_booking_id AND tp.deleted_ms IS NULL
               JOIN transactions tm ON tm.id = l.mirror_booking_id AND tm.deleted_ms IS NULL
              ORDER BY l.parent_booking_id, l.split_uuid",
        )?;
        let rows = stmt
            .query_map([], |r| {
                Ok(CoreSplitTransferLink {
                    split_uuid: r.get(0)?,
                    parent_booking_id: r.get(1)?,
                    parent_account_id: r.get(2)?,
                    mirror_booking_id: r.get(3)?,
                    target_account_id: r.get(4)?,
                })
            })?
            .collect::<Result<Vec<_>, _>>()?;
        Ok(rows)
    }

    pub fn replace_split_transfer_links_for_parent(
        &self,
        parent_booking_id: i64,
        links: Vec<CoreSplitTransferLink>,
    ) -> Result<(), CoreError> {
        let mut db = self.db()?;
        let tx = db.transaction()?;
        tx.execute(
            "DELETE FROM split_transfer_links WHERE parent_booking_id = ?1",
            [parent_booking_id],
        )?;
        for l in links {
            if l.split_uuid.is_empty() {
                continue;
            }
            tx.execute(
                "INSERT OR REPLACE INTO split_transfer_links
                 (split_uuid, parent_booking_id, parent_account_id, mirror_booking_id, target_account_id)
                 VALUES (?1, ?2, ?3, ?4, ?5)",
                params![
                    l.split_uuid,
                    l.parent_booking_id,
                    l.parent_account_id,
                    l.mirror_booking_id,
                    l.target_account_id
                ],
            )?;
        }
        tx.commit()?;
        Ok(())
    }

    /// Removes split transfer links referencing any of `booking_ids`.
    /// Returns mirror booking IDs whose parent booking was in `booking_ids` so the caller
    /// can delete those orphaned mirror legs as well. Deleting a mirror booking only unlinks it.
    pub fn delete_split_transfer_links_for_bookings(
        &self,
        booking_ids: Vec<i64>,
    ) -> Result<Vec<i64>, CoreError> {
        if booking_ids.is_empty() {
            return Ok(Vec::new());
        }
        let mut db = self.db()?;
        let tx = db.transaction()?;
        let mut orphan_mirrors = Vec::new();
        for id in &booking_ids {
            let mut stmt = tx.prepare(
                "SELECT mirror_booking_id FROM split_transfer_links WHERE parent_booking_id = ?1",
            )?;
            let mirrors: Vec<i64> = stmt
                .query_map([id], |r| r.get(0))?
                .collect::<Result<Vec<_>, _>>()?;
            orphan_mirrors.extend(mirrors);
            tx.execute(
                "DELETE FROM split_transfer_links WHERE parent_booking_id = ?1 OR mirror_booking_id = ?1",
                [id],
            )?;
        }
        tx.commit()?;
        Ok(orphan_mirrors)
    }

    pub fn list_portfolio_positions(&self) -> Result<Vec<CorePortfolioPosition>, CoreError> {
        let db = self.db()?;
        let mut stmt = db.prepare(
            "SELECT p.id, p.account_id, p.symbol, p.isin, p.name, p.shares, p.avg_buy_price_cents, p.last_price_cents,
                    p.currency, p.purchase_date, p.last_updated_unix
               FROM portfolio_positions p
               JOIN accounts a ON a.id = p.account_id AND a.deleted_ms IS NULL
              ORDER BY p.account_id, p.symbol",
        )?;
        let rows = stmt
            .query_map([], |r| {
                Ok(CorePortfolioPosition {
                    id: r.get(0)?,
                    account_id: r.get(1)?,
                    symbol: r.get(2)?,
                    isin: r.get(3)?,
                    name: r.get(4)?,
                    shares: r.get(5)?,
                    avg_buy_price_cents: r.get(6)?,
                    last_price_cents: r.get(7)?,
                    currency: r.get(8)?,
                    purchase_date: r.get(9)?,
                    last_updated_unix: r.get(10)?,
                })
            })?
            .collect::<Result<Vec<_>, _>>()?;
        Ok(rows)
    }

    pub fn replace_portfolio_positions(
        &self,
        positions: Vec<CorePortfolioPosition>,
    ) -> Result<(), CoreError> {
        let mut db = self.db()?;
        let tx = db.transaction()?;
        tx.execute("DELETE FROM portfolio_positions", [])?;
        for p in positions {
            if p.id.is_empty() || !account_exists(&tx, p.account_id)? {
                continue;
            }
            tx.execute(
                "INSERT OR REPLACE INTO portfolio_positions
                 (id, account_id, symbol, isin, name, shares, avg_buy_price_cents, last_price_cents, currency, purchase_date, last_updated_unix)
                 VALUES (?1, ?2, ?3, ?4, ?5, ?6, ?7, ?8, ?9, ?10, ?11)",
                params![
                    p.id,
                    p.account_id,
                    p.symbol,
                    p.isin,
                    p.name,
                    p.shares,
                    p.avg_buy_price_cents,
                    p.last_price_cents,
                    p.currency,
                    p.purchase_date,
                    p.last_updated_unix
                ],
            )?;
        }
        tx.commit()?;
        Ok(())
    }

    pub fn list_portfolio_trades(&self) -> Result<Vec<CorePortfolioTrade>, CoreError> {
        let db = self.db()?;
        let mut stmt = db.prepare(
            "SELECT t.id, t.account_id, t.symbol, t.isin, t.name, t.is_buy, t.shares, t.total_cents, t.date_iso, t.booking_id
               FROM portfolio_trades t
               JOIN accounts a ON a.id = t.account_id AND a.deleted_ms IS NULL
              ORDER BY t.date_iso DESC, t.id DESC",
        )?;
        let rows = stmt
            .query_map([], |r| {
                Ok(CorePortfolioTrade {
                    id: r.get(0)?,
                    account_id: r.get(1)?,
                    symbol: r.get(2)?,
                    isin: r.get(3)?,
                    name: r.get(4)?,
                    is_buy: r.get::<_, i64>(5)? != 0,
                    shares: r.get(6)?,
                    total_cents: r.get(7)?,
                    date_iso: r.get(8)?,
                    booking_id: r.get(9)?,
                })
            })?
            .collect::<Result<Vec<_>, _>>()?;
        Ok(rows)
    }

    pub fn replace_portfolio_trades(
        &self,
        trades: Vec<CorePortfolioTrade>,
    ) -> Result<(), CoreError> {
        let mut db = self.db()?;
        let tx = db.transaction()?;
        tx.execute("DELETE FROM portfolio_trades", [])?;
        for t in trades {
            if t.id.is_empty() || !account_exists(&tx, t.account_id)? {
                continue;
            }
            let booking_id = match t.booking_id {
                Some(bid) if booking_exists(&tx, bid)? => Some(bid),
                _ => None,
            };
            tx.execute(
                "INSERT OR REPLACE INTO portfolio_trades
                 (id, account_id, symbol, isin, name, is_buy, shares, total_cents, date_iso, booking_id)
                 VALUES (?1, ?2, ?3, ?4, ?5, ?6, ?7, ?8, ?9, ?10)",
                params![
                    t.id,
                    t.account_id,
                    t.symbol,
                    t.isin,
                    t.name,
                    if t.is_buy { 1 } else { 0 },
                    t.shares,
                    t.total_cents,
                    t.date_iso,
                    booking_id
                ],
            )?;
        }
        tx.commit()?;
        Ok(())
    }

    pub fn list_filter_templates(&self) -> Result<Vec<CoreFilterTemplate>, CoreError> {
        let db = self.db()?;
        let mut stmt = db.prepare(
            "SELECT id, name, account_ids, include_category_ids, exclude_category_ids,
                    include_tag_ids, exclude_tag_ids, direction, checked_filter
               FROM filter_templates
              ORDER BY name COLLATE NOCASE",
        )?;
        let rows = stmt
            .query_map([], |r| {
                let acc_s: String = r.get(2)?;
                let inc_cat_s: String = r.get(3)?;
                let exc_cat_s: String = r.get(4)?;
                let inc_tag_s: String = r.get(5)?;
                let exc_tag_s: String = r.get(6)?;
                let chk: Option<i64> = r.get(8)?;
                Ok(CoreFilterTemplate {
                    id: r.get(0)?,
                    name: r.get(1)?,
                    account_ids: decode_ids(&acc_s),
                    include_category_ids: decode_ids(&inc_cat_s),
                    exclude_category_ids: decode_ids(&exc_cat_s),
                    include_tag_ids: decode_ids(&inc_tag_s),
                    exclude_tag_ids: decode_ids(&exc_tag_s),
                    direction: r.get(7)?,
                    checked_filter: chk.map(|v| v != 0),
                })
            })?
            .collect::<Result<Vec<_>, _>>()?;
        Ok(rows)
    }

    pub fn save_filter_template(&self, template: CoreFilterTemplate) -> Result<(), CoreError> {
        if template.id.trim().is_empty() || template.name.trim().is_empty() {
            return Err(CoreError::invalid("Filter template id and name are required."));
        }
        let db = self.db()?;
        db.execute(
            "INSERT OR REPLACE INTO filter_templates
             (id, name, account_ids, include_category_ids, exclude_category_ids,
              include_tag_ids, exclude_tag_ids, direction, checked_filter)
             VALUES (?1, ?2, ?3, ?4, ?5, ?6, ?7, ?8, ?9)",
            params![
                template.id.trim(),
                template.name.trim(),
                encode_ids(&template.account_ids),
                encode_ids(&template.include_category_ids),
                encode_ids(&template.exclude_category_ids),
                encode_ids(&template.include_tag_ids),
                encode_ids(&template.exclude_tag_ids),
                template.direction,
                template.checked_filter.map(|b| if b { 1i64 } else { 0i64 }),
            ],
        )?;
        Ok(())
    }

    pub fn delete_filter_template(&self, id: String) -> Result<(), CoreError> {
        let db = self.db()?;
        db.execute("DELETE FROM filter_templates WHERE id = ?1", [id])?;
        Ok(())
    }

    pub fn list_wallet_budgets(&self) -> Result<Vec<CoreWalletBudget>, CoreError> {
        let db = self.db()?;
        let mut stmt = db.prepare(
            "SELECT id, name, period, amount_cents, currency, category_ids, account_ids, tag_ids,
                    notify_trending_over, notify_over_budget
               FROM wallet_budgets
              ORDER BY name COLLATE NOCASE",
        )?;
        let rows = stmt
            .query_map([], |r| {
                let cat_s: String = r.get(5)?;
                let acc_s: String = r.get(6)?;
                let tag_s: String = r.get(7)?;
                Ok(CoreWalletBudget {
                    id: r.get(0)?,
                    name: r.get(1)?,
                    period: r.get(2)?,
                    amount_cents: r.get(3)?,
                    currency: r.get(4)?,
                    category_ids: decode_ids(&cat_s),
                    account_ids: decode_ids(&acc_s),
                    tag_ids: decode_ids(&tag_s),
                    notify_trending_over: r.get::<_, i64>(8)? != 0,
                    notify_over_budget: r.get::<_, i64>(9)? != 0,
                })
            })?
            .collect::<Result<Vec<_>, _>>()?;
        Ok(rows)
    }

    pub fn save_wallet_budget(&self, budget: CoreWalletBudget) -> Result<(), CoreError> {
        if budget.id.trim().is_empty() || budget.name.trim().is_empty() || budget.amount_cents <= 0 {
            return Err(CoreError::invalid("Budget id, name, and positive amount are required."));
        }
        let db = self.db()?;
        db.execute(
            "INSERT OR REPLACE INTO wallet_budgets
             (id, name, period, amount_cents, currency, category_ids, account_ids, tag_ids,
              notify_trending_over, notify_over_budget)
             VALUES (?1, ?2, ?3, ?4, ?5, ?6, ?7, ?8, ?9, ?10)",
            params![
                budget.id.trim(),
                budget.name.trim(),
                budget.period,
                budget.amount_cents,
                budget.currency,
                encode_ids(&budget.category_ids),
                encode_ids(&budget.account_ids),
                encode_ids(&budget.tag_ids),
                if budget.notify_trending_over { 1i64 } else { 0i64 },
                if budget.notify_over_budget { 1i64 } else { 0i64 },
            ],
        )?;
        Ok(())
    }

    pub fn delete_wallet_budget(&self, id: String) -> Result<(), CoreError> {
        let db = self.db()?;
        db.execute("DELETE FROM wallet_budgets WHERE id = ?1", [id])?;
        Ok(())
    }
}

#[cfg(test)]
mod tests {
    use super::*;
    use crate::models::AccountKind;
    use crate::offline::ManualBookingSetup;

    fn test_vault() -> (crate::test_support::TempDir, std::sync::Arc<Vault>) {
        let dir = crate::test_support::TempDir::new("wallet_ext");
        let path = dir.join("v.db");
        let v = Vault::open(path.to_string_lossy().to_string(), vec![9u8; 32]).unwrap();
        (dir, v)
    }

    #[test]
    fn split_transfer_links_and_portfolio_crud_and_cascade() {
        let (_dir, v) = test_vault();
        let checking = v
            .create_offline_account("Checking".into(), AccountKind::Checking, "EUR".into(), 0)
            .unwrap();
        let savings = v
            .create_offline_account("Savings".into(), AccountKind::Savings, "EUR".into(), 0)
            .unwrap();

        let parent_id = v
            .save_manual_booking(
                checking,
                None,
                ManualBookingSetup {
                    booking_date: "2026-05-01".into(),
                    amount_cents: -100_00,
                    counterparty: "Split Store".into(),
                    purpose: "".into(),
                    category_id: None,
                    note: "".into(),
                },
            )
            .unwrap();
        let mirror_id = v
            .save_manual_booking(
                savings,
                None,
                ManualBookingSetup {
                    booking_date: "2026-05-01".into(),
                    amount_cents: 40_00,
                    counterparty: "Transfer <- Checking".into(),
                    purpose: "".into(),
                    category_id: None,
                    note: "".into(),
                },
            )
            .unwrap();

        let link = CoreSplitTransferLink {
            split_uuid: "uuid-part-2".into(),
            parent_booking_id: parent_id,
            parent_account_id: checking,
            mirror_booking_id: mirror_id,
            target_account_id: savings,
        };
        v.replace_split_transfer_links_for_parent(parent_id, vec![link.clone()])
            .unwrap();
        assert_eq!(v.list_split_transfer_links().unwrap(), vec![link]);

        // Portfolio position + trade
        let pos = CorePortfolioPosition {
            id: "pos-1".into(),
            account_id: savings,
            symbol: "EUNL.DE".into(),
            isin: "IE00B4L5Y983".into(),
            name: "MSCI World".into(),
            shares: 10.5,
            avg_buy_price_cents: 95_00,
            last_price_cents: 102_00,
            currency: "EUR".into(),
            purchase_date: "2026-05-01".into(),
            last_updated_unix: 1_700_000_000,
        };
        v.replace_portfolio_positions(vec![pos.clone()]).unwrap();
        assert_eq!(v.list_portfolio_positions().unwrap(), vec![pos]);

        let tr = CorePortfolioTrade {
            id: "tr-1".into(),
            account_id: savings,
            symbol: "EUNL.DE".into(),
            isin: "IE00B4L5Y983".into(),
            name: "MSCI World".into(),
            is_buy: true,
            shares: 10.5,
            total_cents: 997_50,
            date_iso: "2026-05-01".into(),
            booking_id: Some(mirror_id),
        };
        v.replace_portfolio_trades(vec![tr.clone()]).unwrap();
        assert_eq!(v.list_portfolio_trades().unwrap(), vec![tr]);

        // Deleting parent returns mirror_id to clean up and removes the link
        let orphans = v
            .delete_split_transfer_links_for_bookings(vec![parent_id])
            .unwrap();
        assert_eq!(orphans, vec![mirror_id]);
        assert!(v.list_split_transfer_links().unwrap().is_empty());

        // Deleting the savings account (after archiving) cascades and removes its portfolio positions & trades
        v.set_account_archived(savings, true).unwrap();
        v.delete_account(savings).unwrap();
        assert!(v.list_portfolio_positions().unwrap().is_empty());
        assert!(v.list_portfolio_trades().unwrap().is_empty());
    }

    #[test]
    fn filter_templates_crud() {
        let (_dir, v) = test_vault();
        let tpl = CoreFilterTemplate {
            id: "tpl-1".into(),
            name: "No Vacation".into(),
            account_ids: vec![1, 2],
            include_category_ids: vec![10],
            exclude_category_ids: vec![20, 21],
            include_tag_ids: vec![],
            exclude_tag_ids: vec![5],
            direction: "EXPENSE".into(),
            checked_filter: Some(true),
        };
        v.save_filter_template(tpl.clone()).unwrap();
        let loaded = v.list_filter_templates().unwrap();
        assert_eq!(loaded, vec![tpl]);

        v.delete_filter_template("tpl-1".into()).unwrap();
        assert!(v.list_filter_templates().unwrap().is_empty());
    }

    #[test]
    fn wallet_budgets_crud() {
        let (_dir, v) = test_vault();
        let b = CoreWalletBudget {
            id: "bud-1".into(),
            name: "Leben".into(),
            period: "MONTHLY".into(),
            amount_cents: 2020_00,
            currency: "EUR".into(),
            category_ids: vec![1, 2, 3],
            account_ids: vec![10, 11],
            tag_ids: vec![5],
            notify_trending_over: true,
            notify_over_budget: true,
        };
        v.save_wallet_budget(b.clone()).unwrap();
        assert_eq!(v.list_wallet_budgets().unwrap(), vec![b]);

        v.delete_wallet_budget("bud-1".into()).unwrap();
        assert!(v.list_wallet_budgets().unwrap().is_empty());
    }

    #[test]
    fn second_csv_import_into_existing_offline_account_updates_balance() {
        let (_dir, v) = test_vault();
        let acc = v
            .create_offline_account("Wallet".into(), AccountKind::Cash, "EUR".into(), 0)
            .unwrap();
        let csv1 = "account;category;currency;amount;ref_currency_amount;type;payment_type;note;date;transfer;payee;labels\n\
                    Wallet;Groceries;EUR;10.00;10.00;Expense;Cash;First;2026-05-01T10:00:00.000Z;false;Shop;\n";
        v.import_moneymoney_data(csv1.as_bytes().to_vec(), "a.csv".into(), Some(acc), true, true)
            .unwrap();
        let b1 = v.list_accounts().unwrap().into_iter().find(|a| a.id == acc).unwrap().balance_cents;
        assert_eq!(b1, -10_00);

        let csv2 = "account;category;currency;amount;ref_currency_amount;type;payment_type;note;date;transfer;payee;labels\n\
                    Wallet;Others;EUR;25.00;25.00;Income;Cash;Second;2026-05-02T10:00:00.000Z;false;Friend;\n";
        v.import_moneymoney_data(csv2.as_bytes().to_vec(), "b.csv".into(), Some(acc), true, true)
            .unwrap();
        let b2 = v.list_accounts().unwrap().into_iter().find(|a| a.id == acc).unwrap().balance_cents;
        assert_eq!(b2, 15_00);
    }

    #[test]
    fn close_and_reopen_account_preserves_bookings_and_balance() {
        let (_dir, v) = test_vault();
        let acc = v
            .create_offline_account("Main".into(), AccountKind::Checking, "EUR".into(), 100_00)
            .unwrap();
        let booking_id = v
            .save_manual_booking(
                acc,
                None,
                ManualBookingSetup {
                    booking_date: "2026-05-01".into(),
                    amount_cents: -25_00,
                    counterparty: "Bakery".into(),
                    purpose: "Bread".into(),
                    category_id: None,
                    note: "".into(),
                },
            )
            .unwrap();

        let initial = v.list_accounts().unwrap().into_iter().find(|a| a.id == acc).unwrap();
        assert!(initial.archived_unix.is_none());
        assert_eq!(initial.balance_cents, 75_00);

        // Close (archive) the account
        v.set_account_archived(acc, true).unwrap();
        let closed = v.list_accounts().unwrap().into_iter().find(|a| a.id == acc).unwrap();
        assert!(closed.archived_unix.is_some());
        assert_eq!(closed.balance_cents, 75_00);

        let page_while_closed = v
            .list_transactions(crate::models::BookingFilter {
                account_ids: vec![acc],
                limit: 50,
                exclude_archived_accounts: false,
                ..Default::default()
            })
            .unwrap();
        assert_eq!(page_while_closed.transactions.len(), 1);
        assert_eq!(page_while_closed.transactions[0].id, booking_id);

        // Reopen (unarchive) the account
        v.set_account_archived(acc, false).unwrap();
        let reopened = v.list_accounts().unwrap().into_iter().find(|a| a.id == acc).unwrap();
        assert!(reopened.archived_unix.is_none());
        assert_eq!(reopened.balance_cents, 75_00);

        let page_after_reopen = v
            .list_transactions(crate::models::BookingFilter {
                account_ids: vec![acc],
                limit: 50,
                exclude_archived_accounts: true,
                ..Default::default()
            })
            .unwrap();
        assert_eq!(page_after_reopen.transactions.len(), 1);
        assert_eq!(page_after_reopen.transactions[0].id, booking_id);
    }

    #[test]
    fn transfer_pair_with_archived_account_persists_until_deleted() {
        let (_dir, v) = test_vault();
        let open_acc = v
            .create_offline_account("Open Checking".into(), AccountKind::Checking, "EUR".into(), 0)
            .unwrap();
        let closed_acc = v
            .create_offline_account("Old Savings".into(), AccountKind::Savings, "EUR".into(), 0)
            .unwrap();

        let out_id = v
            .save_manual_booking(
                open_acc,
                None,
                ManualBookingSetup {
                    booking_date: "2026-04-15".into(),
                    amount_cents: -200_00,
                    counterparty: "Transfer -> Old Savings".into(),
                    purpose: "".into(),
                    category_id: None,
                    note: "".into(),
                },
            )
            .unwrap();
        let in_id = v
            .save_manual_booking(
                closed_acc,
                None,
                ManualBookingSetup {
                    booking_date: "2026-04-15".into(),
                    amount_cents: 200_00,
                    counterparty: "Transfer <- Open Checking".into(),
                    purpose: "".into(),
                    category_id: None,
                    note: "".into(),
                },
            )
            .unwrap();

        let pair = CoreTransferPair {
            a_booking_id: out_id,
            a_account_id: open_acc,
            b_booking_id: in_id,
            b_account_id: closed_acc,
        };
        v.upsert_transfer_pair(pair.clone()).unwrap();

        // Archive the second account
        v.set_account_archived(closed_acc, true).unwrap();

        // Transfer pair must remain intact while the account is archived
        assert_eq!(v.list_transfer_pairs().unwrap(), vec![pair]);

        // list_transactions with exclude_archived_accounts = false returns both bookings
        let page = v
            .list_transactions(crate::models::BookingFilter {
                limit: 50,
                exclude_archived_accounts: false,
                ..Default::default()
            })
            .unwrap();
        let ids: std::collections::HashSet<i64> =
            page.transactions.iter().map(|b| b.id).collect();
        assert!(ids.contains(&out_id));
        assert!(ids.contains(&in_id));

        // Permanently deleting the archived account cleans up the transfer pair
        v.delete_account(closed_acc).unwrap();
        assert!(v.list_transfer_pairs().unwrap().is_empty());
    }

    #[test]
    fn historical_balance_trend_includes_closed_account_on_past_dates() {
        let (_dir, v) = test_vault();
        let open_acc = v
            .create_offline_account("Open Checking".into(), AccountKind::Checking, "EUR".into(), 0)
            .unwrap();
        let closed_acc = v
            .create_offline_account("Closed Savings".into(), AccountKind::Savings, "EUR".into(), 0)
            .unwrap();

        // Open account: +1000 EUR on 2026-04-01, -100 EUR on 2026-04-10
        v.save_manual_booking(
            open_acc,
            None,
            ManualBookingSetup {
                booking_date: "2026-04-01".into(),
                amount_cents: 1000_00,
                counterparty: "Salary".into(),
                purpose: "".into(),
                category_id: None,
                note: "".into(),
            },
        )
        .unwrap();
        v.save_manual_booking(
            open_acc,
            None,
            ManualBookingSetup {
                booking_date: "2026-04-10".into(),
                amount_cents: -100_00,
                counterparty: "Groceries".into(),
                purpose: "".into(),
                category_id: None,
                note: "".into(),
            },
        )
        .unwrap();

        // Closed account: +500 EUR on 2026-04-01, -500 EUR on 2026-04-05 (emptied before closing)
        v.save_manual_booking(
            closed_acc,
            None,
            ManualBookingSetup {
                booking_date: "2026-04-01".into(),
                amount_cents: 500_00,
                counterparty: "Deposit".into(),
                purpose: "".into(),
                category_id: None,
                note: "".into(),
            },
        )
        .unwrap();
        v.save_manual_booking(
            closed_acc,
            None,
            ManualBookingSetup {
                booking_date: "2026-04-05".into(),
                amount_cents: -500_00,
                counterparty: "Closing Withdrawal".into(),
                purpose: "".into(),
                category_id: None,
                note: "".into(),
            },
        )
        .unwrap();

        // Archive the closed account
        v.set_account_archived(closed_acc, true).unwrap();

        // Query combined historical balance trend explicitly including both accounts
        let page = v
            .list_transactions(crate::models::BookingFilter {
                account_ids: vec![open_acc, closed_acc],
                limit: 100,
                with_balances: true,
                respect_in_total: false,
                exclude_archived_accounts: false,
                ..Default::default()
            })
            .unwrap();

        let by_date: std::collections::HashMap<String, i64> = page
            .day_balances
            .into_iter()
            .map(|d| (d.date, d.balance_cents))
            .collect();

        assert_eq!(by_date.get("2026-04-01"), Some(&1500_00));
        assert_eq!(by_date.get("2026-04-05"), Some(&1000_00));
        assert_eq!(by_date.get("2026-04-10"), Some(&900_00));

        // Sanity check: querying only the open account excludes the closed account's historical 500 EUR
        let open_only = v
            .list_transactions(crate::models::BookingFilter {
                account_ids: vec![open_acc],
                limit: 100,
                with_balances: true,
                respect_in_total: false,
                exclude_archived_accounts: false,
                ..Default::default()
            })
            .unwrap();
        let open_by_date: std::collections::HashMap<String, i64> = open_only
            .day_balances
            .into_iter()
            .map(|d| (d.date, d.balance_cents))
            .collect();
        assert_eq!(open_by_date.get("2026-04-01"), Some(&1000_00));
        assert_eq!(open_by_date.get("2026-04-10"), Some(&900_00));
    }
}
