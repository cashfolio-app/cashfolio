//! JSON entry point to the core for the shared CashFolio app on iOS.
//!
//! No UniFFI generator produces Kotlin/Native bindings for our UniFFI version, so the
//! iOS app passes JSON strings through these few functions instead. Android keeps the
//! typed bindings. The method table in `dispatch.rs` is generated.
//!
//! Request:  `{"handle": 1, "method": "vault.list_accounts", "args": {…}}`
//! Response: `{"ok": …}` or `{"error": {"type": "NotFound", "fields": {"what": "…"}}}`

mod dispatch;

use std::collections::HashMap;
use std::sync::{Arc, Mutex};

use base64::Engine;
use serde::Serialize;
use serde::de::DeserializeOwned;
use serde_json::{Value, json};

use crate::connectors::SyncSession;
use crate::connectors::enable_banking::EnableBankingEnrollment;
use crate::error::CoreError;
use crate::vault::Vault;

#[derive(Clone)]
enum Handle {
    Vault(Arc<Vault>),
    SyncSession(Arc<SyncSession>),
    EnableBankingEnrollment(Arc<EnableBankingEnrollment>),
}

#[derive(Default)]
struct Handles {
    last: u64,
    open: HashMap<u64, Handle>,
}

#[derive(Default, uniffi::Object)]
pub struct WalletBridge {
    handles: Mutex<Handles>,
}

#[derive(serde::Deserialize)]
struct Request {
    #[serde(default)]
    handle: u64,
    method: String,
    #[serde(default)]
    args: Value,
}

#[uniffi::export(async_runtime = "tokio")]
impl WalletBridge {
    #[uniffi::constructor]
    pub fn new() -> Arc<Self> {
        Arc::new(Self::default())
    }

    /// Opens (or creates) a vault; `ok` is its handle. The key stays out of the JSON.
    pub fn open_vault(&self, path: String, key: Vec<u8>) -> String {
        respond(Vault::open(path, key).and_then(|v| reply(self.keep(Handle::Vault(v)))))
    }

    pub fn call(&self, request: String) -> String {
        respond(
            parse(request).and_then(|r| dispatch::call(self, r.handle, &r.method, &r.args)),
        )
    }

    pub async fn call_async(&self, request: String) -> String {
        respond(match parse(request) {
            Ok(r) => dispatch::call_async(self, r.handle, &r.method, &r.args).await,
            Err(e) => Err(e),
        })
    }

    /// Forgets an object. It closes once no running call uses it any more.
    pub fn release(&self, handle: u64) {
        let dropped = self.lock().open.remove(&handle);
        drop(dropped);
    }
}

impl WalletBridge {
    fn lock(&self) -> std::sync::MutexGuard<'_, Handles> {
        self.handles.lock().unwrap_or_else(|e| e.into_inner())
    }

    fn keep(&self, handle: Handle) -> u64 {
        let mut handles = self.lock();
        handles.last += 1;
        let id = handles.last;
        handles.open.insert(id, handle);
        id
    }

    fn get(&self, handle: u64) -> Option<Handle> {
        self.lock().open.get(&handle).cloned()
    }

    fn vault(&self, handle: u64) -> Result<Arc<Vault>, CoreError> {
        match self.get(handle) {
            Some(Handle::Vault(v)) => Ok(v),
            _ => Err(CoreError::invalid("The vault is closed")),
        }
    }

    fn session(&self, handle: u64) -> Result<Arc<SyncSession>, CoreError> {
        match self.get(handle) {
            Some(Handle::SyncSession(s)) => Ok(s),
            _ => Err(CoreError::SessionClosed),
        }
    }

    fn enrollment(&self, handle: u64) -> Result<Arc<EnableBankingEnrollment>, CoreError> {
        match self.get(handle) {
            Some(Handle::EnableBankingEnrollment(e)) => Ok(e),
            _ => Err(CoreError::SessionClosed),
        }
    }
}

// Requests can hold a PIN or private key, so parse errors never quote them.
fn parse(request: String) -> Result<Request, CoreError> {
    let request = zeroize::Zeroizing::new(request);
    serde_json::from_str(&request).map_err(|_| CoreError::invalid("Malformed bridge request"))
}

fn arg<T: DeserializeOwned>(args: &Value, name: &str) -> Result<T, CoreError> {
    T::deserialize(args.get(name).unwrap_or(&Value::Null))
        .map_err(|_| CoreError::invalid(format!("Invalid bridge argument: {name}")))
}

/// File contents travel as base64.
fn bytes(args: &Value, name: &str) -> Result<Vec<u8>, CoreError> {
    let text: String = arg(args, name)?;
    base64::engine::general_purpose::STANDARD
        .decode(text)
        .map_err(|_| CoreError::invalid(format!("Invalid bridge argument: {name}")))
}

fn reply(value: impl Serialize) -> Result<Value, CoreError> {
    serde_json::to_value(value).map_err(|e| CoreError::invalid(e.to_string()))
}

fn unknown(method: &str) -> CoreError {
    CoreError::invalid(format!("Unknown bridge method: {method}"))
}

fn respond(result: Result<Value, CoreError>) -> String {
    match result {
        Ok(value) => json!({ "ok": value }),
        Err(e) => json!({ "error": error_json(e) }),
    }
    .to_string()
}

fn error_json(e: CoreError) -> Value {
    let (kind, fields) = match e {
        CoreError::Database { message } => ("Database", json!({ "message": message })),
        CoreError::WrongKey => ("WrongKey", json!({})),
        CoreError::NotFound { what } => ("NotFound", json!({ "what": what })),
        CoreError::InvalidInput { message } => ("InvalidInput", json!({ "message": message })),
        CoreError::MissingSetting { key } => ("MissingSetting", json!({ "key": key })),
        CoreError::Network { message } => ("Network", json!({ "message": message })),
        CoreError::Bank { code, message } => ("Bank", json!({ "code": code, "message": message })),
        CoreError::Authentication { message } => ("Authentication", json!({ "message": message })),
        CoreError::Protocol { message } => ("Protocol", json!({ "message": message })),
        CoreError::BrowserLoginRequired { message } => {
            ("BrowserLoginRequired", json!({ "message": message }))
        }
        CoreError::SessionClosed => ("SessionClosed", json!({})),
        CoreError::BankingBlocked { message } => ("BankingBlocked", json!({ "message": message })),
        CoreError::SchemaTooNew { vault_version, app_version } => (
            "SchemaTooNew",
            json!({ "vault_version": vault_version, "app_version": app_version }),
        ),
    };
    json!({ "type": kind, "fields": fields })
}

#[cfg(test)]
mod tests {
    use super::*;

    fn bridge() -> (crate::test_support::TempDir, Arc<WalletBridge>, u64) {
        let dir = crate::test_support::TempDir::new("wallet_bridge");
        let path = dir.join("v.db").to_string_lossy().to_string();
        let b = WalletBridge::new();
        let opened: Value = serde_json::from_str(&b.open_vault(path, vec![9u8; 32])).unwrap();
        let handle = opened["ok"].as_u64().expect("vault handle");
        (dir, b, handle)
    }

    fn call(b: &WalletBridge, handle: u64, method: &str, args: Value) -> Value {
        let request = json!({ "handle": handle, "method": method, "args": args }).to_string();
        serde_json::from_str(&b.call(request)).unwrap()
    }

    #[test]
    fn creates_and_lists_an_account() {
        let (_dir, b, v) = bridge();
        let id = call(&b, v, "vault.create_offline_account",
            json!({ "name": "Cash", "kind": "Cash", "currency": "EUR", "opening_cents": 1234 }));
        let list = call(&b, v, "vault.list_accounts", json!({}));
        assert_eq!(list["ok"][0]["id"], id["ok"]);
        assert_eq!(list["ok"][0]["balance_cents"], 1234);
    }

    #[test]
    fn reports_errors_without_quoting_the_request() {
        let (_dir, b, v) = bridge();
        let e = call(&b, v, "vault.set_connection_pin", json!({ "connection_id": "1", "pin": "98765" }));
        assert_eq!(e["error"]["type"], "InvalidInput");
        assert!(!e.to_string().contains("98765"));
        let bad: Value = serde_json::from_str(&b.call("{\"pin\":\"98765\"".into())).unwrap();
        assert_eq!(bad["error"]["type"], "InvalidInput");
        assert!(!bad.to_string().contains("98765"));
    }

    #[test]
    fn released_handles_are_closed_and_the_vault_can_be_reopened() {
        let (dir, b, v) = bridge();
        b.release(v);
        assert_eq!(call(&b, v, "vault.list_accounts", json!({}))["error"]["type"], "InvalidInput");
        let path = dir.join("v.db").to_string_lossy().to_string();
        let again: Value = serde_json::from_str(&b.open_vault(path, vec![9u8; 32])).unwrap();
        assert!(again["ok"].is_u64());
    }

    #[test]
    fn a_wrong_key_is_reported() {
        let (dir, b, v) = bridge();
        b.release(v);
        let path = dir.join("v.db").to_string_lossy().to_string();
        let r: Value = serde_json::from_str(&b.open_vault(path, vec![1u8; 32])).unwrap();
        assert_eq!(r["error"]["type"], "WrongKey");
    }

    #[tokio::test]
    async fn runs_a_demo_sync() {
        let (_dir, b, v) = bridge();
        let id = call(&b, v, "vault.add_bank_connection",
            json!({ "connector": "Comdirect", "display_name": "Demo", "login_name": "demo" }));
        let s = call(&b, v, "vault.begin_sync",
            json!({ "connection_id": id["ok"], "secret": "12345", "demo": true }));
        let request = json!({ "handle": s["ok"], "method": "session.start", "args": {} }).to_string();
        let step: Value = serde_json::from_str(&b.call_async(request).await).unwrap();
        assert!(step["ok"].is_object(), "{step}");
    }
}
