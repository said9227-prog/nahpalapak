//! Extended Room-compatible feature storage for alerts, ingredients, media and sharing.
use rusqlite::{params, Connection, OptionalExtension};
use serde::{Deserialize, Serialize};
use crate::storage::{PharmacyStore, StoreError};

pub(crate) fn initialize(conn: &Connection) -> Result<(), StoreError> {
    conn.execute_batch("BEGIN;
      CREATE TABLE IF NOT EXISTS active_ingredients(id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,name_en TEXT NOT NULL,name_ar TEXT NOT NULL,normalized_en TEXT NOT NULL,normalized_ar TEXT NOT NULL,is_compound INTEGER NOT NULL DEFAULT 0,components_text TEXT NOT NULL DEFAULT '',is_custom INTEGER NOT NULL DEFAULT 0,created_at INTEGER NOT NULL DEFAULT 0); CREATE UNIQUE INDEX IF NOT EXISTS idx_active_ingredient_en ON active_ingredients(name_en); CREATE INDEX IF NOT EXISTS idx_active_ingredient_ar ON active_ingredients(name_ar); CREATE INDEX IF NOT EXISTS idx_active_ingredient_norm_en ON active_ingredients(normalized_en); CREATE INDEX IF NOT EXISTS idx_active_ingredient_norm_ar ON active_ingredients(normalized_ar);
      CREATE TABLE IF NOT EXISTS ingredient_aliases(id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,ingredient_id INTEGER NOT NULL,alias_text TEXT NOT NULL,normalized_alias TEXT NOT NULL,language TEXT NOT NULL DEFAULT 'ar',FOREIGN KEY(ingredient_id) REFERENCES active_ingredients(id) ON DELETE CASCADE); CREATE INDEX IF NOT EXISTS idx_ingredient_alias_id ON ingredient_aliases(ingredient_id); CREATE INDEX IF NOT EXISTS idx_ingredient_alias_norm ON ingredient_aliases(normalized_alias);
      CREATE TABLE IF NOT EXISTS measurement_units(id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,symbol TEXT NOT NULL,name_ar TEXT NOT NULL,name_en TEXT NOT NULL,sort_order INTEGER NOT NULL DEFAULT 100,is_compound INTEGER NOT NULL DEFAULT 0,is_custom INTEGER NOT NULL DEFAULT 0); CREATE UNIQUE INDEX IF NOT EXISTS idx_measurement_symbol ON measurement_units(symbol);
      CREATE TABLE IF NOT EXISTS product_ingredients(product_id INTEGER NOT NULL,ingredient_id INTEGER NOT NULL,display_order INTEGER NOT NULL DEFAULT 0,strength_note TEXT NOT NULL DEFAULT '',PRIMARY KEY(product_id,ingredient_id),FOREIGN KEY(product_id) REFERENCES products(id) ON DELETE CASCADE,FOREIGN KEY(ingredient_id) REFERENCES active_ingredients(id) ON DELETE RESTRICT);
      CREATE TABLE IF NOT EXISTS product_media(id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,product_id INTEGER NOT NULL,media_type TEXT NOT NULL,file_path TEXT NOT NULL,file_name TEXT NOT NULL DEFAULT '',mime_type TEXT NOT NULL DEFAULT '',size_bytes INTEGER NOT NULL DEFAULT 0,duration_ms INTEGER NOT NULL DEFAULT 0,created_at INTEGER NOT NULL DEFAULT 0,FOREIGN KEY(product_id) REFERENCES products(id) ON DELETE CASCADE);
      CREATE TABLE IF NOT EXISTS expiry_alert_settings(id INTEGER PRIMARY KEY NOT NULL DEFAULT 1,alerts_enabled INTEGER NOT NULL DEFAULT 1,early_alert_days INTEGER NOT NULL DEFAULT 60,early_alert_value INTEGER NOT NULL DEFAULT 2,early_alert_unit TEXT NOT NULL DEFAULT 'MONTHS',important_days INTEGER NOT NULL DEFAULT 30,urgent_days INTEGER NOT NULL DEFAULT 7,critical_days INTEGER NOT NULL DEFAULT 1,expired_alert_enabled INTEGER NOT NULL DEFAULT 1,persistent_status_notification INTEGER NOT NULL DEFAULT 0,exact_alarm_enabled INTEGER NOT NULL DEFAULT 0,max_audio_size_mb INTEGER NOT NULL DEFAULT 25,check_hour INTEGER NOT NULL DEFAULT 9,check_minute INTEGER NOT NULL DEFAULT 0,updated_at INTEGER NOT NULL DEFAULT 0);
      CREATE TABLE IF NOT EXISTS scheduled_expiry_alerts(id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,product_id INTEGER NOT NULL,alert_level TEXT NOT NULL,expiry_date_epoch_day INTEGER NOT NULL,scheduled_epoch_day INTEGER NOT NULL,trigger_time_millis INTEGER NOT NULL,is_triggered INTEGER NOT NULL DEFAULT 0,created_at INTEGER NOT NULL DEFAULT 0,FOREIGN KEY(product_id) REFERENCES products(id) ON DELETE CASCADE); CREATE UNIQUE INDEX IF NOT EXISTS idx_scheduled_alert_unique ON scheduled_expiry_alerts(product_id,alert_level,expiry_date_epoch_day); CREATE INDEX IF NOT EXISTS idx_scheduled_trigger ON scheduled_expiry_alerts(trigger_time_millis);
      CREATE UNIQUE INDEX IF NOT EXISTS idx_scheduled_alert_unique ON scheduled_expiry_alerts(product_id,alert_level,expiry_date_epoch_day);
      CREATE TABLE IF NOT EXISTS notification_history(id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,product_id INTEGER NOT NULL,supplier_id INTEGER,product_name_snapshot TEXT NOT NULL,supplier_name_snapshot TEXT NOT NULL,alert_level TEXT NOT NULL,expiry_date_epoch_day INTEGER NOT NULL,days_remaining INTEGER NOT NULL,title TEXT NOT NULL,message TEXT NOT NULL,sent_at_millis INTEGER NOT NULL DEFAULT 0,is_read INTEGER NOT NULL DEFAULT 0,FOREIGN KEY(product_id) REFERENCES products(id) ON DELETE CASCADE); CREATE UNIQUE INDEX IF NOT EXISTS idx_notification_unique ON notification_history(product_id,alert_level,expiry_date_epoch_day); CREATE INDEX IF NOT EXISTS idx_notification_supplier ON notification_history(supplier_id); CREATE INDEX IF NOT EXISTS idx_notification_read ON notification_history(is_read);
      CREATE TABLE IF NOT EXISTS share_lists(id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,name TEXT NOT NULL,report_title TEXT NOT NULL DEFAULT '',general_notes TEXT NOT NULL DEFAULT '',layout_mode TEXT NOT NULL DEFAULT 'DETAILED',sort_order TEXT NOT NULL DEFAULT 'SUPPLIER',group_by_supplier INTEGER NOT NULL DEFAULT 1,show_strength INTEGER NOT NULL DEFAULT 1,show_ingredient INTEGER NOT NULL DEFAULT 1,show_dosage_form INTEGER NOT NULL DEFAULT 1,show_quantity INTEGER NOT NULL DEFAULT 1,show_price INTEGER NOT NULL DEFAULT 1,show_expiry INTEGER NOT NULL DEFAULT 1,show_origin INTEGER NOT NULL DEFAULT 1,show_notes INTEGER NOT NULL DEFAULT 1,show_totals INTEGER NOT NULL DEFAULT 1,include_supplier_info INTEGER NOT NULL DEFAULT 1,supplier_order_csv TEXT NOT NULL DEFAULT '',created_at INTEGER NOT NULL DEFAULT 0,updated_at INTEGER NOT NULL DEFAULT 0);
      CREATE TABLE IF NOT EXISTS share_list_items(list_id INTEGER NOT NULL,product_id INTEGER NOT NULL,display_order INTEGER NOT NULL DEFAULT 0,PRIMARY KEY(list_id,product_id),FOREIGN KEY(list_id) REFERENCES share_lists(id) ON DELETE CASCADE,FOREIGN KEY(product_id) REFERENCES products(id) ON DELETE CASCADE);
      CREATE TABLE IF NOT EXISTS share_templates(id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,name TEXT NOT NULL,default_title TEXT NOT NULL DEFAULT '',default_notes TEXT NOT NULL DEFAULT '',layout_mode TEXT NOT NULL DEFAULT 'DETAILED',sort_order TEXT NOT NULL DEFAULT 'SUPPLIER',group_by_supplier INTEGER NOT NULL DEFAULT 1,show_strength INTEGER NOT NULL DEFAULT 1,show_ingredient INTEGER NOT NULL DEFAULT 1,show_dosage_form INTEGER NOT NULL DEFAULT 1,show_quantity INTEGER NOT NULL DEFAULT 1,show_price INTEGER NOT NULL DEFAULT 1,show_expiry INTEGER NOT NULL DEFAULT 1,show_origin INTEGER NOT NULL DEFAULT 1,show_notes INTEGER NOT NULL DEFAULT 1,show_totals INTEGER NOT NULL DEFAULT 1,include_supplier_info INTEGER NOT NULL DEFAULT 1,is_built_in INTEGER NOT NULL DEFAULT 0,created_at INTEGER NOT NULL DEFAULT 0);
      CREATE INDEX IF NOT EXISTS idx_notification_sent ON notification_history(sent_at_millis);
      CREATE INDEX IF NOT EXISTS idx_media_product ON product_media(product_id);
      COMMIT;")?;
    Ok(())
}

#[derive(Debug, Clone, Serialize, Deserialize, PartialEq)]
pub struct ExpiryAlertSettings {
    pub alerts_enabled: bool, pub early_alert_days: i64, pub important_days: i64,
    pub urgent_days: i64, pub critical_days: i64, pub expired_alert_enabled: bool,
    pub persistent_status_notification: bool, pub check_hour: i64, pub check_minute: i64,
}
impl Default for ExpiryAlertSettings {
    fn default() -> Self { Self { alerts_enabled:true,early_alert_days:60,important_days:30,urgent_days:7,critical_days:1,expired_alert_enabled:true,persistent_status_notification:false,check_hour:9,check_minute:0 } }
}
#[derive(Debug, Clone, Serialize, Deserialize)]
pub struct ShareList { pub id:i64, pub name:String, pub product_ids:Vec<i64> }

impl PharmacyStore {
    pub fn expiry_settings(&self) -> Result<ExpiryAlertSettings, StoreError> {
        let row=self.conn.query_row("SELECT alerts_enabled,early_alert_days,important_days,urgent_days,critical_days,expired_alert_enabled,persistent_status_notification,check_hour,check_minute FROM expiry_alert_settings WHERE id=1",[],|r| Ok(ExpiryAlertSettings{alerts_enabled:r.get::<_,i64>(0)?!=0,early_alert_days:r.get(1)?,important_days:r.get(2)?,urgent_days:r.get(3)?,critical_days:r.get(4)?,expired_alert_enabled:r.get::<_,i64>(5)?!=0,persistent_status_notification:r.get::<_,i64>(6)?!=0,check_hour:r.get(7)?,check_minute:r.get(8)?})).optional()?;
        Ok(row.unwrap_or_default())
    }
    pub fn save_expiry_settings(&self,s:&ExpiryAlertSettings)->Result<(),StoreError>{
        if !(0..=23).contains(&s.check_hour)||!(0..=59).contains(&s.check_minute)||s.critical_days<0||s.urgent_days<s.critical_days||s.important_days<s.urgent_days||s.early_alert_days<s.important_days{return Err(StoreError::Sql(rusqlite::Error::InvalidParameterName("invalid expiry settings".into())))}
        self.conn.execute("INSERT INTO expiry_alert_settings(id,alerts_enabled,early_alert_days,important_days,urgent_days,critical_days,expired_alert_enabled,persistent_status_notification,check_hour,check_minute,updated_at) VALUES(1,?1,?2,?3,?4,?5,?6,?7,?8,?9,?10) ON CONFLICT(id) DO UPDATE SET alerts_enabled=excluded.alerts_enabled,early_alert_days=excluded.early_alert_days,important_days=excluded.important_days,urgent_days=excluded.urgent_days,critical_days=excluded.critical_days,expired_alert_enabled=excluded.expired_alert_enabled,persistent_status_notification=excluded.persistent_status_notification,check_hour=excluded.check_hour,check_minute=excluded.check_minute,updated_at=excluded.updated_at",params![s.alerts_enabled as i64,s.early_alert_days,s.important_days,s.urgent_days,s.critical_days,s.expired_alert_enabled as i64,s.persistent_status_notification as i64,s.check_hour,s.check_minute,now()])?;Ok(())
    }
    pub fn create_share_list(&self,name:&str,product_ids:&[i64])->Result<i64,StoreError>{
        let tx=self.conn.unchecked_transaction()?;
        tx.execute("INSERT INTO share_lists(name,created_at,updated_at) VALUES(?1,?2,?2)",params![name.trim(),now()])?;
        let id=tx.last_insert_rowid();
        for (order,pid) in product_ids.iter().enumerate(){tx.execute("INSERT OR IGNORE INTO share_list_items(list_id,product_id,display_order) VALUES(?1,?2,?3)",params![id,pid,order as i64])?;}
        tx.commit()?;Ok(id)
    }
    pub fn share_lists(&self)->Result<Vec<ShareList>,StoreError>{
        let mut q=self.conn.prepare("SELECT id,name FROM share_lists ORDER BY updated_at DESC")?;
        let rows=q.query_map([],|r|Ok((r.get::<_,i64>(0)?,r.get::<_,String>(1)?)))?;
        let mut out=Vec::new();for row in rows{let(id,name)=row?;let mut s=self.conn.prepare("SELECT product_id FROM share_list_items WHERE list_id=?1 ORDER BY display_order")?;let ids=s.query_map([id],|r|r.get(0))?.collect::<Result<Vec<i64>,_>>()?;out.push(ShareList{id,name,product_ids:ids});}Ok(out)
    }
    pub fn report_csv(&self)->Result<String,StoreError>{
        let mut out=String::from("id,name_ar,name_en,supplier_id,strength,dosage_form,quantity,price,currency,manufacturer,origin,expiry_epoch_day\n");
        for p in self.products()?{let fields=[p.id.to_string(),p.name_ar,p.name_en,p.supplier_id.to_string(),p.strength,p.dosage_form_ar,p.quantity.to_string(),p.price.to_string(),p.currency,p.manufacturer,p.country_of_origin,p.expiry_epoch_day.map(|v|v.to_string()).unwrap_or_default()];out.push_str(&fields.iter().map(|v|crate::domain::csv_escape(v)).collect::<Vec<_>>().join(","));out.push('\n');}Ok(out)
    }
    /// Builds a genuine Office Open XML workbook in memory.
    pub fn report_xlsx(&self) -> Result<Vec<u8>, StoreError> {
        use rust_xlsxwriter::{Format, Workbook};
        let products = self.products()?;
        let suppliers = self.suppliers()?;
        let mut workbook = Workbook::new();
        let sheet = workbook.add_worksheet();
        sheet.set_name("المخزون").map_err(|e| StoreError::Sql(rusqlite::Error::InvalidParameterName(e.to_string())))?;
        let header = Format::new().set_bold();
        let headers = ["رقم الصنف","الاسم العربي","الاسم الإنجليزي","المورد","التركيز","الشكل الدوائي","الكمية","السعر","العملة","الشركة المصنعة","بلد المنشأ","تاريخ الصلاحية"];
        for (col, value) in headers.iter().enumerate() {
            sheet.write_string_with_format(0, col as u16, *value, &header)
                .map_err(|e| StoreError::Sql(rusqlite::Error::InvalidParameterName(e.to_string())))?;
        }
        for (index, p) in products.iter().enumerate() {
            let row = index as u32 + 1;
            let supplier = suppliers.iter().find(|s| s.id == p.supplier_id).map(|s| s.name.as_str()).unwrap_or("");
            let values = [p.name_ar.as_str(), p.name_en.as_str(), supplier, p.strength.as_str(),
                p.dosage_form_ar.as_str(), p.currency.as_str(), p.manufacturer.as_str(), p.country_of_origin.as_str()];
            sheet.write_number(row, 0, p.id as f64).map_err(xlsx_error)?;
            for (col, value) in values.iter().enumerate() {
                let target = match col { 0=>1,1=>2,2=>3,3=>4,4=>5,5=>8,6=>9,_=>10 };
                sheet.write_string(row, target, *value).map_err(xlsx_error)?;
            }
            sheet.write_number(row, 6, p.quantity).map_err(xlsx_error)?;
            sheet.write_number(row, 7, p.price).map_err(xlsx_error)?;
            if let Some(day) = p.expiry_epoch_day {
                sheet.write_number(row, 11, day as f64).map_err(xlsx_error)?;
            }
        }
        workbook.save_to_buffer().map_err(xlsx_error)
    }
    pub fn backup_json(&self)->Result<String,StoreError>{
        let value=serde_json::json!({"format":"nahbal-pharma-rust-backup","schema_version":6,"created_at":now(),"suppliers":self.suppliers()?,"products":self.products()?,"tenders":self.tenders()?,"expiry_settings":self.expiry_settings()?,"share_lists":self.share_lists()?});
        serde_json::to_string_pretty(&value).map_err(StoreError::from)
    }
}
fn now()->i64{std::time::SystemTime::now().duration_since(std::time::UNIX_EPOCH).map(|d|d.as_millis() as i64).unwrap_or(0)}
#[cfg(test)]
mod tests{
 use super::*;
 #[test]fn extended_tables_and_alert_settings_round_trip(){let db=PharmacyStore::in_memory().unwrap();let s=ExpiryAlertSettings::default();db.save_expiry_settings(&s).unwrap();assert_eq!(db.expiry_settings().unwrap(),s);let count:i64=db.conn.query_row("SELECT COUNT(*) FROM sqlite_master WHERE type='table' AND name IN ('active_ingredients','ingredient_aliases','dosage_forms','measurement_units','currencies','products','product_ingredients','product_media','expiry_alert_settings','scheduled_expiry_alerts','notification_history','share_lists','share_list_items','share_templates','suppliers')",[],|r|r.get(0)).unwrap();assert_eq!(count,15);}
 #[test]fn share_list_and_report_work(){let db=PharmacyStore::in_memory().unwrap();let id=db.create_share_list("قائمة اختبار",&[]).unwrap();assert_eq!(db.share_lists().unwrap()[0].id,id);assert!(db.report_csv().unwrap().starts_with("id,name_ar"));}
}

fn xlsx_error(error: rust_xlsxwriter::XlsxError) -> StoreError {
    StoreError::Sql(rusqlite::Error::InvalidParameterName(error.to_string()))
}
