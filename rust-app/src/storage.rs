use rusqlite::{params, Connection, OptionalExtension};
use crate::domain::{Product, Supplier, Tender};

#[derive(Debug)]
pub enum StoreError {
    Sql(rusqlite::Error),
    Json(serde_json::Error),
}
impl From<rusqlite::Error> for StoreError {
    fn from(error: rusqlite::Error) -> Self { Self::Sql(error) }
}
impl From<serde_json::Error> for StoreError {
    fn from(error: serde_json::Error) -> Self { Self::Json(error) }
}

pub struct PharmacyStore {
    pub(crate) conn: Connection,
}

impl PharmacyStore {
    pub fn open(path: &str) -> Result<Self, StoreError> {
        let conn = Connection::open(path)?;
        Self::initialize(conn)
    }

    pub fn in_memory() -> Result<Self, StoreError> {
        Self::initialize(Connection::open_in_memory()?)
    }

    fn initialize(conn: Connection) -> Result<Self, StoreError> {
        conn.pragma_update(None, "foreign_keys", "ON")?;
        conn.execute_batch(
            "BEGIN;
            CREATE TABLE IF NOT EXISTS suppliers(
                id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                name TEXT NOT NULL,
                normalized_name TEXT NOT NULL,
                phone TEXT NOT NULL DEFAULT '',
                manager_phone TEXT NOT NULL DEFAULT '',
                sales_phone TEXT NOT NULL DEFAULT '',
                warehouse_phone TEXT NOT NULL DEFAULT '',
                email TEXT NOT NULL DEFAULT '',
                address TEXT NOT NULL DEFAULT '',
                notes TEXT NOT NULL DEFAULT '',
                created_at INTEGER NOT NULL,
                updated_at INTEGER NOT NULL
            );
            CREATE TABLE IF NOT EXISTS currencies(
                code TEXT PRIMARY KEY NOT NULL,
                name_ar TEXT NOT NULL,
                name_en TEXT NOT NULL,
                flag_emoji TEXT NOT NULL DEFAULT '',
                symbol TEXT NOT NULL DEFAULT '',
                sort_order INTEGER NOT NULL DEFAULT 100,
                is_custom INTEGER NOT NULL DEFAULT 0
            );
            CREATE TABLE IF NOT EXISTS dosage_forms(
                id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                name_en TEXT NOT NULL,
                name_ar TEXT NOT NULL,
                sort_order INTEGER NOT NULL DEFAULT 100,
                is_custom INTEGER NOT NULL DEFAULT 0
            );
            CREATE TABLE IF NOT EXISTS products(
                id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                supplier_id INTEGER NOT NULL,
                name_ar TEXT NOT NULL,
                name_en TEXT NOT NULL,
                normalized_search TEXT NOT NULL,
                strength_value REAL,
                strength_unit TEXT,
                ingredient_ar TEXT NOT NULL DEFAULT '',
                ingredient_en TEXT NOT NULL DEFAULT '',
                is_compound_ingredient INTEGER NOT NULL DEFAULT 0,
                compound_components TEXT NOT NULL DEFAULT '',
                quantity REAL NOT NULL DEFAULT 0,
                dosage_form_id INTEGER,
                dosage_form_ar TEXT NOT NULL DEFAULT '',
                dosage_form_en TEXT NOT NULL DEFAULT '',
                price REAL NOT NULL DEFAULT 0,
                currency_code TEXT NOT NULL DEFAULT 'YER',
                expiry_date_epoch_day INTEGER,
                quotation_date_epoch_day INTEGER,
                manufacturer TEXT NOT NULL DEFAULT '',
                country_of_origin TEXT NOT NULL DEFAULT '',
                image_path TEXT,
                thumbnail_path TEXT,
                audio_path TEXT,
                audio_file_name TEXT,
                audio_mime_type TEXT,
                audio_size_bytes INTEGER,
                audio_duration_ms INTEGER,
                notes TEXT NOT NULL DEFAULT '',
                created_at INTEGER NOT NULL,
                updated_at INTEGER NOT NULL,
                FOREIGN KEY(supplier_id) REFERENCES suppliers(id) ON DELETE RESTRICT,
                FOREIGN KEY(dosage_form_id) REFERENCES dosage_forms(id) ON DELETE SET NULL,
                FOREIGN KEY(currency_code) REFERENCES currencies(code) ON DELETE RESTRICT
            );
            CREATE INDEX IF NOT EXISTS idx_products_supplier ON products(supplier_id);
            CREATE INDEX IF NOT EXISTS idx_products_expiry ON products(expiry_date_epoch_day);
            CREATE INDEX IF NOT EXISTS idx_products_normalized_search ON products(normalized_search);
            CREATE TABLE IF NOT EXISTS tenders(
                id INTEGER PRIMARY KEY AUTOINCREMENT,
                title TEXT NOT NULL,
                payload_json TEXT NOT NULL
            );
            CREATE TABLE IF NOT EXISTS app_settings(
                setting_key TEXT PRIMARY KEY NOT NULL,
                setting_value TEXT NOT NULL,
                updated_at INTEGER NOT NULL
            );
            INSERT OR IGNORE INTO currencies(code,name_ar,name_en,flag_emoji,symbol,sort_order,is_custom)
                VALUES('YER','ريال يمني','Yemeni Rial','🇾🇪','ر.ي',1,0);
            INSERT OR IGNORE INTO currencies(code,name_ar,name_en,flag_emoji,symbol,sort_order,is_custom)
                VALUES('SAR','ريال سعودي','Saudi Riyal','🇸🇦','ر.س',2,0);
            INSERT OR IGNORE INTO currencies(code,name_ar,name_en,flag_emoji,symbol,sort_order,is_custom)
                VALUES('USD','دولار أمريكي','US Dollar','🇺🇸','$',3,0);
            COMMIT;"
        )?;
        crate::features::initialize(&conn)?;
        Ok(Self { conn })
    }

    pub fn save_supplier(&self, supplier: &Supplier) -> Result<i64, StoreError> {
        let normalized = crate::domain::normalize_search(&supplier.name);
        let now = now_millis();
        if supplier.id == 0 {
            self.conn.execute(
                "INSERT INTO suppliers(name,normalized_name,phone,manager_phone,sales_phone,warehouse_phone,email,address,notes,created_at,updated_at)
                 VALUES(?1,?2,?3,?4,?5,?6,'','','',?7,?7)",
                params![supplier.name, normalized, supplier.general_phone, supplier.manager_phone,
                    supplier.sales_phone, supplier.warehouse_phone, now],
            )?;
            Ok(self.conn.last_insert_rowid())
        } else {
            self.conn.execute(
                "UPDATE suppliers SET name=?1,normalized_name=?2,phone=?3,manager_phone=?4,
                 sales_phone=?5,warehouse_phone=?6,updated_at=?7 WHERE id=?8",
                params![supplier.name, normalized, supplier.general_phone, supplier.manager_phone,
                    supplier.sales_phone, supplier.warehouse_phone, now, supplier.id],
            )?;
            Ok(supplier.id)
        }
    }

    pub fn suppliers(&self) -> Result<Vec<Supplier>, StoreError> {
        let mut query = self.conn.prepare(
            "SELECT id,name,phone,manager_phone,sales_phone,warehouse_phone
             FROM suppliers ORDER BY name COLLATE NOCASE"
        )?;
        let rows = query.query_map([], |row| Ok(Supplier {
            id: row.get(0)?, name: row.get(1)?, general_phone: row.get(2)?,
            manager_phone: row.get(3)?, sales_phone: row.get(4)?, warehouse_phone: row.get(5)?,
        }))?;
        Ok(rows.collect::<Result<Vec<_>, _>>()?)
    }

    pub fn supplier(&self, id: i64) -> Result<Option<Supplier>, StoreError> {
        self.conn.query_row(
            "SELECT id,name,phone,manager_phone,sales_phone,warehouse_phone FROM suppliers WHERE id=?1",
            [id],
            |row| Ok(Supplier {
                id: row.get(0)?, name: row.get(1)?, general_phone: row.get(2)?,
                manager_phone: row.get(3)?, sales_phone: row.get(4)?, warehouse_phone: row.get(5)?,
            }),
        ).optional().map_err(StoreError::from)
    }

    fn ensure_currency(&self, code: &str) -> Result<(), StoreError> {
        let (ar, en, flag, symbol) = match code {
            "SAR" => ("ريال سعودي", "Saudi Riyal", "🇸🇦", "ر.س"),
            "USD" => ("دولار أمريكي", "US Dollar", "🇺🇸", "$"),
            "YER" => ("ريال يمني", "Yemeni Rial", "🇾🇪", "ر.ي"),
            _ => (code, code, "", code),
        };
        self.conn.execute(
            "INSERT OR IGNORE INTO currencies(code,name_ar,name_en,flag_emoji,symbol,sort_order,is_custom)
             VALUES(?1,?2,?3,?4,?5,100,1)",
            params![code, ar, en, flag, symbol],
        )?;
        Ok(())
    }

    fn strength_parts(strength: &str) -> (Option<f64>, Option<String>) {
        let trimmed = strength.trim();
        let split = trimmed.find(|ch: char| ch.is_ascii_alphabetic() || ch == 'µ' || ch == 'م');
        match split {
            Some(index) => {
                let value = trimmed[..index].trim().parse::<f64>().ok();
                let unit = trimmed[index..].trim().to_string();
                (value, (!unit.is_empty()).then_some(unit))
            }
            None => (trimmed.parse::<f64>().ok(), None),
        }
    }

    fn product_from_row(row: &rusqlite::Row<'_>) -> rusqlite::Result<Product> {
        let value: Option<f64> = row.get(6)?;
        let unit: Option<String> = row.get(7)?;
        let strength = match (value, unit) {
            (Some(value), Some(unit)) => format!("{value} {unit}"),
            (Some(value), None) => value.to_string(),
            (None, Some(unit)) => unit,
            (None, None) => String::new(),
        };
        Ok(Product {
            id: row.get(0)?, supplier_id: row.get(1)?, name_ar: row.get(2)?, name_en: row.get(3)?,
            scientific_name_ar: row.get(4)?, scientific_name_en: row.get(5)?, strength,
            dosage_form_ar: row.get(8)?, quantity: row.get(9)?, price: row.get(10)?,
            currency: row.get(11)?, manufacturer: row.get(12)?, country_of_origin: row.get(13)?,
            expiry_epoch_day: row.get(14)?, quotation_epoch_day: row.get(15)?, image_path: row.get(16)?,
        })
    }

    pub fn save_product(&self, product: &Product) -> Result<i64, StoreError> {
        let currency = product.currency.trim().to_uppercase();
        let currency = if currency.is_empty() { "YER".to_string() } else { currency };
        self.ensure_currency(&currency)?;
        let (strength_value, strength_unit) = Self::strength_parts(&product.strength);
        let normalized = crate::domain::normalize_search(&format!(
            "{} {} {} {} {} {} {}",
            product.name_ar, product.name_en, product.scientific_name_ar, product.scientific_name_en,
            product.strength, product.dosage_form_ar, product.manufacturer
        ));
        let now = now_millis();
        if product.id == 0 {
            self.conn.execute(
                "INSERT INTO products(
                    supplier_id,name_ar,name_en,normalized_search,strength_value,strength_unit,
                    ingredient_ar,ingredient_en,is_compound_ingredient,compound_components,quantity,
                    dosage_form_id,dosage_form_ar,dosage_form_en,price,currency_code,
                    expiry_date_epoch_day,quotation_date_epoch_day,manufacturer,country_of_origin,
                    image_path,thumbnail_path,audio_path,audio_file_name,audio_mime_type,
                    audio_size_bytes,audio_duration_ms,notes,created_at,updated_at
                 ) VALUES(?1,?2,?3,?4,?5,?6,?7,?8,0,'',?9,NULL,?10,'',?11,?12,?13,?14,?15,?16,?17,NULL,NULL,NULL,NULL,NULL,NULL,'',?18,?18)",
                params![product.supplier_id, product.name_ar, product.name_en, normalized, strength_value,
                    strength_unit, product.scientific_name_ar, product.scientific_name_en, product.quantity,
                    product.dosage_form_ar, product.price, currency, product.expiry_epoch_day,
                    product.quotation_epoch_day, product.manufacturer, product.country_of_origin,
                    product.image_path, now],
            )?;
            Ok(self.conn.last_insert_rowid())
        } else {
            self.conn.execute(
                "UPDATE products SET supplier_id=?1,name_ar=?2,name_en=?3,normalized_search=?4,
                 strength_value=?5,strength_unit=?6,ingredient_ar=?7,ingredient_en=?8,quantity=?9,
                 dosage_form_ar=?10,price=?11,currency_code=?12,expiry_date_epoch_day=?13,
                 quotation_date_epoch_day=?14,manufacturer=?15,country_of_origin=?16,image_path=COALESCE(?17,image_path),updated_at=?18
                 WHERE id=?19",
                params![product.supplier_id, product.name_ar, product.name_en, normalized, strength_value,
                    strength_unit, product.scientific_name_ar, product.scientific_name_en, product.quantity,
                    product.dosage_form_ar, product.price, currency, product.expiry_epoch_day,
                    product.quotation_epoch_day, product.manufacturer, product.country_of_origin,
                    product.image_path, now, product.id],
            )?;
            Ok(product.id)
        }
    }

    pub fn products(&self) -> Result<Vec<Product>, StoreError> {
        let mut query = self.conn.prepare(
            "SELECT id,supplier_id,name_ar,name_en,ingredient_ar,ingredient_en,strength_value,strength_unit,
             dosage_form_ar,quantity,price,currency_code,manufacturer,country_of_origin,
             expiry_date_epoch_day,quotation_date_epoch_day,image_path
             FROM products ORDER BY name_ar"
        )?;
        let rows = query.query_map([], Self::product_from_row)?;
        Ok(rows.collect::<Result<Vec<_>, _>>()?)
    }

    pub fn product(&self, id: i64) -> Result<Option<Product>, StoreError> {
        Ok(self.products()?.into_iter().find(|product| product.id == id))
    }

    pub fn search_products(&self, query: &str) -> Result<Vec<Product>, StoreError> {
        let suppliers = self.suppliers()?;
        let needle = crate::domain::normalize_search(query);
        let mut products = self.products()?;
        products.retain(|product| {
            if needle.is_empty() { return true; }
            suppliers.iter().find(|supplier| supplier.id == product.supplier_id)
                .is_some_and(|supplier| crate::domain::matches_product(product, supplier, query))
        });
        Ok(products)
    }

    pub fn products_for_supplier(&self, supplier_id: i64) -> Result<Vec<Product>, StoreError> {
        Ok(self.products()?.into_iter().filter(|product| product.supplier_id == supplier_id).collect())
    }

    pub fn supplier_product_count(&self, supplier_id: i64) -> Result<usize, StoreError> {
        let count: i64 = self.conn.query_row(
            "SELECT COUNT(*) FROM products WHERE supplier_id=?1", [supplier_id], |row| row.get(0)
        )?;
        Ok(count.max(0) as usize)
    }

    pub fn compare_prices(&self, query: &str) -> Result<Vec<(Product, Supplier)>, StoreError> {
        let suppliers = self.suppliers()?;
        let needle = crate::domain::normalize_search(query);
        let mut rows = Vec::new();
        for product in self.products()? {
            if !needle.is_empty() && ![
                &product.name_ar, &product.name_en, &product.scientific_name_ar,
                &product.scientific_name_en, &product.strength
            ].iter().any(|field| crate::domain::normalize_search(field).contains(&needle)) {
                continue;
            }
            if let Some(supplier) = suppliers.iter().find(|supplier| supplier.id == product.supplier_id) {
                rows.push((product, supplier.clone()));
            }
        }
        rows.sort_by(|a, b| {
            crate::domain::normalize_search(&a.0.name_en).cmp(&crate::domain::normalize_search(&b.0.name_en))
                .then_with(|| a.0.currency.cmp(&b.0.currency))
                .then_with(|| a.0.price.total_cmp(&b.0.price))
        });
        Ok(rows)
    }

    pub fn delete_product(&self, id: i64) -> Result<bool, StoreError> {
        Ok(self.conn.execute("DELETE FROM products WHERE id=?1", [id])? == 1)
    }

    pub fn delete_supplier(&self, id: i64) -> Result<bool, StoreError> {
        Ok(self.conn.execute("DELETE FROM suppliers WHERE id=?1", [id])? == 1)
    }

    pub fn save_tender(&self, tender: &Tender) -> Result<i64, StoreError> {
        let mut saved = tender.clone();
        if saved.id == 0 {
            let initial = serde_json::to_string(&saved)?;
            self.conn.execute("INSERT INTO tenders(title,payload_json) VALUES(?1,?2)", params![saved.title, initial])?;
            saved.id = self.conn.last_insert_rowid();
        }
        let json = serde_json::to_string(&saved)?;
        self.conn.execute(
            "INSERT INTO tenders(id,title,payload_json) VALUES(?1,?2,?3)
             ON CONFLICT(id) DO UPDATE SET title=excluded.title,payload_json=excluded.payload_json",
            params![saved.id, saved.title, json],
        )?;
        Ok(saved.id)
    }

    pub fn tender(&self, id: i64) -> Result<Option<Tender>, StoreError> {
        let json: Option<String> = self.conn.query_row(
            "SELECT payload_json FROM tenders WHERE id=?1", [id], |row| row.get(0)
        ).optional()?;
        json.map(|value| serde_json::from_str(&value).map_err(StoreError::from)).transpose()
    }

    pub fn tenders(&self) -> Result<Vec<Tender>, StoreError> {
        let mut query = self.conn.prepare("SELECT payload_json FROM tenders ORDER BY id DESC")?;
        let rows = query.query_map([], |row| row.get::<_, String>(0))?;
        rows.map(|row| {
            let json = row?;
            serde_json::from_str(&json).map_err(StoreError::from)
        }).collect()
    }

    pub fn delete_tender(&self, id: i64) -> Result<bool, StoreError> {
        Ok(self.conn.execute("DELETE FROM tenders WHERE id=?1", [id])? == 1)
    }
}

fn now_millis() -> i64 {
    std::time::SystemTime::now().duration_since(std::time::UNIX_EPOCH)
        .map(|duration| duration.as_millis().min(i64::MAX as u128) as i64)
        .unwrap_or(0)
}

#[cfg(test)]
mod tests {
    use super::*;
    use crate::domain::TenderLine;

    fn supplier() -> Supplier {
        Supplier { id: 0, name: "مورد تجريبي".into(), general_phone: "1".into(),
            manager_phone: "2".into(), sales_phone: "3".into(), warehouse_phone: "4".into() }
    }
    fn product(supplier_id: i64) -> Product {
        Product { id: 0, supplier_id, name_ar: "دواء".into(), name_en: "Drug".into(),
            scientific_name_ar: "سيفترياكسون".into(), scientific_name_en: "ceftriaxone".into(),
            strength: "1 g".into(), dosage_form_ar: "حقن".into(), quantity: 10.0,
            price: 1200.0, currency: "YER".into(), manufacturer: "Cotec".into(),
            country_of_origin: "Yemen".into(), expiry_epoch_day: None,
            quotation_epoch_day: None, image_path: None }
    }

    #[test]
    fn supplier_contacts_and_product_persist_in_room_compatible_sqlite() {
        let db = PharmacyStore::in_memory().unwrap();
        let supplier_id = db.save_supplier(&supplier()).unwrap();
        let product_id = db.save_product(&product(supplier_id)).unwrap();
        let products = db.products().unwrap();
        assert_eq!(products.len(), 1);
        assert_eq!(products[0].id, product_id);
        assert_eq!(db.suppliers().unwrap()[0].warehouse_phone, "4");
    }

    #[test]
    fn supplier_delete_is_restricted_while_products_exist() {
        let db = PharmacyStore::in_memory().unwrap();
        let supplier_id = db.save_supplier(&supplier()).unwrap();
        db.save_product(&product(supplier_id)).unwrap();
        assert!(db.delete_supplier(supplier_id).is_err());
    }

    #[test]
    fn supplier_update_delete_and_normalized_search_work() {
        let db = PharmacyStore::in_memory().unwrap();
        let mut supplier = supplier();
        let supplier_id = db.save_supplier(&supplier).unwrap();
        supplier.id = supplier_id;
        supplier.name = "Eram Medical".into();
        db.save_supplier(&supplier).unwrap();
        assert_eq!(db.supplier(supplier_id).unwrap().unwrap().name, "Eram Medical");
        let mut product = product(supplier_id);
        product.name_ar = "إِبْرَة".into();
        product.name_en = "Syringe".into();
        db.save_product(&product).unwrap();
        assert_eq!(db.search_products("ابره").unwrap().len(), 1);
        assert_eq!(db.products_for_supplier(supplier_id).unwrap().len(), 1);
        assert_eq!(db.supplier_product_count(supplier_id).unwrap(), 1);
        assert_eq!(db.compare_prices("syringe").unwrap().len(), 1);
        assert!(db.delete_supplier(supplier_id).is_err());
        assert!(db.delete_product(1).unwrap());
        assert!(db.delete_supplier(supplier_id).unwrap());
    }

    #[test]
    fn opening_existing_room_v6_database_preserves_existing_records_and_media() {
        let conn = Connection::open_in_memory().unwrap();
        conn.execute_batch(
            "PRAGMA foreign_keys=ON;
             CREATE TABLE suppliers(
                id INTEGER PRIMARY KEY NOT NULL,name TEXT NOT NULL,normalized_name TEXT NOT NULL,
                phone TEXT NOT NULL,manager_phone TEXT NOT NULL,sales_phone TEXT NOT NULL,
                warehouse_phone TEXT NOT NULL,email TEXT NOT NULL,address TEXT NOT NULL,notes TEXT NOT NULL,
                created_at INTEGER NOT NULL,updated_at INTEGER NOT NULL
             );
             CREATE TABLE currencies(
                code TEXT PRIMARY KEY NOT NULL,name_ar TEXT NOT NULL,name_en TEXT NOT NULL,
                flag_emoji TEXT NOT NULL,symbol TEXT NOT NULL,sort_order INTEGER NOT NULL,is_custom INTEGER NOT NULL
             );
             CREATE TABLE dosage_forms(
                id INTEGER PRIMARY KEY NOT NULL,name_en TEXT NOT NULL,name_ar TEXT NOT NULL,
                sort_order INTEGER NOT NULL,is_custom INTEGER NOT NULL
             );
             CREATE TABLE products(
                id INTEGER PRIMARY KEY NOT NULL,supplier_id INTEGER NOT NULL,name_ar TEXT NOT NULL,
                name_en TEXT NOT NULL,normalized_search TEXT NOT NULL,strength_value REAL,strength_unit TEXT,
                ingredient_ar TEXT NOT NULL,ingredient_en TEXT NOT NULL,is_compound_ingredient INTEGER NOT NULL,
                compound_components TEXT NOT NULL,quantity REAL NOT NULL,dosage_form_id INTEGER,
                dosage_form_ar TEXT NOT NULL,dosage_form_en TEXT NOT NULL,price REAL NOT NULL,
                currency_code TEXT NOT NULL,expiry_date_epoch_day INTEGER,quotation_date_epoch_day INTEGER,
                manufacturer TEXT NOT NULL,country_of_origin TEXT NOT NULL,image_path TEXT,thumbnail_path TEXT,
                audio_path TEXT,audio_file_name TEXT,audio_mime_type TEXT,audio_size_bytes INTEGER,
                audio_duration_ms INTEGER,notes TEXT NOT NULL,created_at INTEGER NOT NULL,updated_at INTEGER NOT NULL,
                FOREIGN KEY(supplier_id) REFERENCES suppliers(id) ON DELETE RESTRICT,
                FOREIGN KEY(currency_code) REFERENCES currencies(code) ON DELETE RESTRICT
             );
             INSERT INTO currencies VALUES('YER','ريال يمني','Yemeni Rial','','ر.ي',1,0);
             INSERT INTO suppliers VALUES(7,'مورد قديم','مورد قديم','777','111','222','333','','','',100,100);
             INSERT INTO products VALUES(
                12,7,'صنف قديم','Old Product','old product',1.0,'g','مادة علمية','ingredient',0,'',5,
                NULL,'حقن','injection',1200,'YER',21000,NULL,'Factory','Yemen',
                '/data/old-image.jpg','/data/old-thumb.jpg','/data/old-audio.m4a','old.m4a','audio/mp4',1234,5000,'ملاحظات',100,100
             );
             PRAGMA user_version=6;"
        ).unwrap();

        let db = PharmacyStore::initialize(conn).unwrap();
        assert_eq!(db.supplier(7).unwrap().unwrap().warehouse_phone, "333");
        let mut old = db.product(12).unwrap().unwrap();
        assert_eq!(old.image_path.as_deref(), Some("/data/old-image.jpg"));
        assert_eq!(old.scientific_name_en, "ingredient");
        old.price = 1300.0;
        old.image_path = None;
        db.save_product(&old).unwrap();
        let check = db.product(12).unwrap().unwrap();
        assert_eq!(check.price, 1300.0);
        assert_eq!(check.image_path.as_deref(), Some("/data/old-image.jpg"));
        let version: i64 = db.conn.query_row("PRAGMA user_version", [], |row| row.get(0)).unwrap();
        assert_eq!(version, 6);
    }

    #[test]
    fn tender_is_saved_and_loaded() {
        let db = PharmacyStore::in_memory().unwrap();
        let tender = Tender { id: 9, title: "طلب".into(), organization: "مستشفى".into(),
            due_epoch_day: None, lines: vec![TenderLine { product_id: 2, requested_quantity: 5.0, notes: String::new() }] };
        db.save_tender(&tender).unwrap();
        assert_eq!(db.tender(9).unwrap(), Some(tender));
    }
}
