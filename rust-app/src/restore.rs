use crate::domain::{Product, Supplier, Tender};
use crate::features::{ExpiryAlertSettings, ShareList};
use crate::storage::{PharmacyStore, StoreError};
use rusqlite::params;
use serde::Deserialize;

#[derive(Deserialize)]
struct Backup {
    format: String,
    schema_version: u32,
    suppliers: Vec<Supplier>,
    products: Vec<Product>,
    tenders: Vec<Tender>,
    expiry_settings: ExpiryAlertSettings,
    share_lists: Vec<ShareList>,
}

/// Validates the complete backup before touching the database, then replaces
/// the local business data atomically. Existing IDs and relationships survive.
impl PharmacyStore {
    pub fn restore_backup_json(&self, input: &str) -> Result<usize, StoreError> {
        let backup: Backup = serde_json::from_str(input)?;
        if backup.format != "nahbal-pharma-rust-backup" || backup.schema_version != 6 {
            return Err(StoreError::Sql(rusqlite::Error::InvalidParameterName(
                "unsupported backup format or schema version".into(),
            )));
        }
        let supplier_ids: std::collections::HashSet<i64> =
            backup.suppliers.iter().map(|s| s.id).collect();
        if backup.suppliers.iter().any(|s| s.id <= 0 || s.name.trim().is_empty())
            || backup.products.iter().any(|p| p.id <= 0 || !supplier_ids.contains(&p.supplier_id)
                || !p.price.is_finite() || p.price < 0.0 || !p.quantity.is_finite() || p.quantity < 0.0)
            || backup.tenders.iter().any(|t| t.id <= 0 || t.title.trim().is_empty())
            || backup.share_lists.iter().any(|l| l.product_ids.iter().any(|id|
                !backup.products.iter().any(|p| p.id == *id)))
        {
            return Err(StoreError::Sql(rusqlite::Error::InvalidParameterName(
                "backup contains invalid IDs, references, or numeric values".into(),
            )));
        }

        let tx = self.conn.unchecked_transaction()?;
        tx.execute_batch(
            "DELETE FROM share_list_items;
             DELETE FROM share_lists;
             DELETE FROM scheduled_expiry_alerts;
             DELETE FROM notification_history;
             DELETE FROM product_media;
             DELETE FROM product_ingredients;
             DELETE FROM products;
             DELETE FROM suppliers;
             DELETE FROM tenders;"
        )?;
        for s in &backup.suppliers {
            tx.execute(
                "INSERT INTO suppliers(id,name,normalized_name,phone,manager_phone,sales_phone,warehouse_phone,email,address,notes,created_at,updated_at)
                 VALUES(?1,?2,?3,?4,?5,?6,?7,'','','',?8,?8)",
                params![s.id,s.name,crate::domain::normalize_search(&s.name),s.general_phone,
                    s.manager_phone,s.sales_phone,s.warehouse_phone,now_millis()],
            )?;
        }
        for p in &backup.products {
            let (strength_value, strength_unit) = split_strength(&p.strength);
            let currency = if p.currency.trim().is_empty() { "YER" } else { p.currency.trim() };
            tx.execute(
                "INSERT OR IGNORE INTO currencies(code,name_ar,name_en,flag_emoji,symbol,sort_order,is_custom)
                 VALUES(?1,?1,?1,'',?1,100,1)", [currency],
            )?;
            let normalized = crate::domain::normalize_search(&format!(
                "{} {} {} {} {} {} {}",p.name_ar,p.name_en,p.scientific_name_ar,
                p.scientific_name_en,p.strength,p.dosage_form_ar,p.manufacturer));
            tx.execute(
                "INSERT INTO products(id,supplier_id,name_ar,name_en,normalized_search,strength_value,strength_unit,
                 ingredient_ar,ingredient_en,is_compound_ingredient,compound_components,quantity,dosage_form_id,
                 dosage_form_ar,dosage_form_en,price,currency_code,expiry_date_epoch_day,quotation_date_epoch_day,
                 manufacturer,country_of_origin,image_path,thumbnail_path,audio_path,audio_file_name,audio_mime_type,
                 audio_size_bytes,audio_duration_ms,notes,created_at,updated_at)
                 VALUES(?1,?2,?3,?4,?5,?6,?7,?8,?9,0,'',?10,NULL,?11,'',?12,?13,?14,?15,?16,?17,?18,NULL,NULL,NULL,NULL,NULL,NULL,'',?19,?19)",
                params![p.id,p.supplier_id,p.name_ar,p.name_en,normalized,strength_value,strength_unit,
                    p.scientific_name_ar,p.scientific_name_en,p.quantity,p.dosage_form_ar,p.price,currency,
                    p.expiry_epoch_day,p.quotation_epoch_day,p.manufacturer,p.country_of_origin,p.image_path,now_millis()],
            )?;
        }
        for tender in &backup.tenders {
            tx.execute("INSERT INTO tenders(id,title,payload_json) VALUES(?1,?2,?3)",
                params![tender.id,tender.title,serde_json::to_string(tender)?])?;
        }
        let settings = &backup.expiry_settings;
        tx.execute(
            "INSERT INTO expiry_alert_settings(id,alerts_enabled,early_alert_days,important_days,urgent_days,critical_days,
             expired_alert_enabled,persistent_status_notification,check_hour,check_minute,updated_at)
             VALUES(1,?1,?2,?3,?4,?5,?6,?7,?8,?9,?10)
             ON CONFLICT(id) DO UPDATE SET alerts_enabled=excluded.alerts_enabled,early_alert_days=excluded.early_alert_days,
             important_days=excluded.important_days,urgent_days=excluded.urgent_days,critical_days=excluded.critical_days,
             expired_alert_enabled=excluded.expired_alert_enabled,persistent_status_notification=excluded.persistent_status_notification,
             check_hour=excluded.check_hour,check_minute=excluded.check_minute,updated_at=excluded.updated_at",
            params![settings.alerts_enabled as i64,settings.early_alert_days,settings.important_days,
                settings.urgent_days,settings.critical_days,settings.expired_alert_enabled as i64,
                settings.persistent_status_notification as i64,settings.check_hour,settings.check_minute,now_millis()],
        )?;
        for list in &backup.share_lists {
            tx.execute("INSERT INTO share_lists(id,name,created_at,updated_at) VALUES(?1,?2,?3,?3)",
                params![list.id,list.name,now_millis()])?;
            for (order, product_id) in list.product_ids.iter().enumerate() {
                tx.execute("INSERT INTO share_list_items(list_id,product_id,display_order) VALUES(?1,?2,?3)",
                    params![list.id,product_id,order as i64])?;
            }
        }
        let restored = backup.suppliers.len() + backup.products.len() + backup.tenders.len()
            + backup.share_lists.len();
        tx.commit()?;
        Ok(restored)
    }
}

fn split_strength(value: &str) -> (Option<f64>, Option<String>) {
    let split = value.find(|c: char| c.is_ascii_alphabetic() || c == 'µ' || c == 'م');
    match split {
        Some(i) => (value[..i].trim().parse().ok(), Some(value[i..].trim().to_string())),
        None => (value.trim().parse().ok(), None),
    }
}
fn now_millis() -> i64 {
    std::time::SystemTime::now().duration_since(std::time::UNIX_EPOCH)
        .map(|d| d.as_millis().min(i64::MAX as u128) as i64).unwrap_or(0)
}

#[cfg(test)]
mod tests {
    use super::*;
    #[test]
    fn backup_restore_round_trip_and_rejects_bad_backup_without_data_loss() {
        let db = PharmacyStore::in_memory().unwrap();
        let supplier = Supplier { id:0,name:"مورد".into(),manager_phone:"".into(),sales_phone:"".into(),
            warehouse_phone:"".into(),general_phone:"123".into() };
        let sid = db.save_supplier(&supplier).unwrap();
        let product = Product { id:0,supplier_id:sid,name_ar:"دواء".into(),name_en:"Drug".into(),
            scientific_name_ar:"".into(),scientific_name_en:"".into(),strength:"500 mg".into(),
            dosage_form_ar:"أقراص".into(),quantity:5.0,price:20.0,currency:"YER".into(),
            manufacturer:"".into(),country_of_origin:"Yemen".into(),expiry_epoch_day:None,
            quotation_epoch_day:None,image_path:None };
        db.save_product(&product).unwrap();
        let backup = db.backup_json().unwrap();
        db.delete_product(1).unwrap();
        assert_eq!(db.restore_backup_json(&backup).unwrap(),2);
        assert_eq!(db.products().unwrap().len(),1);
        assert!(db.restore_backup_json("{bad json").is_err());
        assert_eq!(db.products().unwrap().len(),1);
    }
}
