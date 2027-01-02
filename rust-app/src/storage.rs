use rusqlite::{Connection, OptionalExtension, params};
use crate::domain::{Product, Supplier, Tender};

#[derive(Debug)]
pub enum StoreError { Sql(rusqlite::Error), Json(serde_json::Error) }
impl From<rusqlite::Error> for StoreError { fn from(e: rusqlite::Error)->Self{Self::Sql(e)} }
impl From<serde_json::Error> for StoreError { fn from(e: serde_json::Error)->Self{Self::Json(e)} }

pub struct PharmacyStore { conn: Connection }
impl PharmacyStore {
    pub fn open(path: &str) -> Result<Self, StoreError> {
        let conn=Connection::open(path)?;
        Self::initialize(conn)
    }
    pub fn in_memory() -> Result<Self, StoreError> {
        Self::initialize(Connection::open_in_memory()?)
    }
    fn initialize(conn: Connection) -> Result<Self, StoreError> {
        conn.pragma_update(None,"foreign_keys","ON")?;
        conn.execute_batch("BEGIN;
          CREATE TABLE IF NOT EXISTS suppliers(
            id INTEGER PRIMARY KEY, name TEXT NOT NULL, general_phone TEXT NOT NULL DEFAULT '',
            manager_phone TEXT NOT NULL DEFAULT '', sales_phone TEXT NOT NULL DEFAULT '',
            warehouse_phone TEXT NOT NULL DEFAULT '');
          CREATE TABLE IF NOT EXISTS products(
            id INTEGER PRIMARY KEY, supplier_id INTEGER NOT NULL REFERENCES suppliers(id) ON DELETE RESTRICT,
            name_ar TEXT NOT NULL DEFAULT '', name_en TEXT NOT NULL DEFAULT '',
            scientific_name_ar TEXT NOT NULL DEFAULT '', scientific_name_en TEXT NOT NULL DEFAULT '',
            strength TEXT NOT NULL DEFAULT '', dosage_form_ar TEXT NOT NULL DEFAULT '',
            quantity REAL NOT NULL DEFAULT 0 CHECK(quantity >= 0),
            price REAL NOT NULL DEFAULT 0 CHECK(price >= 0), currency TEXT NOT NULL DEFAULT 'YER',
            manufacturer TEXT NOT NULL DEFAULT '', country_of_origin TEXT NOT NULL DEFAULT '',
            expiry_epoch_day INTEGER, quotation_epoch_day INTEGER, image_path TEXT);
          CREATE INDEX IF NOT EXISTS idx_products_supplier ON products(supplier_id);
          CREATE INDEX IF NOT EXISTS idx_products_expiry ON products(expiry_epoch_day);
          CREATE TABLE IF NOT EXISTS tenders(
            id INTEGER PRIMARY KEY, title TEXT NOT NULL, payload_json TEXT NOT NULL);
          PRAGMA user_version=1;
          COMMIT;")?;
        Ok(Self{conn})
    }
    pub fn save_supplier(&self,s:&Supplier)->Result<i64,StoreError>{
        if s.id==0 {
            self.conn.execute("INSERT INTO suppliers(name,general_phone,manager_phone,sales_phone,warehouse_phone) VALUES(?1,?2,?3,?4,?5)",
                params![s.name,s.general_phone,s.manager_phone,s.sales_phone,s.warehouse_phone])?;
            Ok(self.conn.last_insert_rowid())
        } else {
            self.conn.execute("UPDATE suppliers SET name=?1,general_phone=?2,manager_phone=?3,sales_phone=?4,warehouse_phone=?5 WHERE id=?6",
                params![s.name,s.general_phone,s.manager_phone,s.sales_phone,s.warehouse_phone,s.id])?;
            Ok(s.id)
        }
    }
    pub fn suppliers(&self)->Result<Vec<Supplier>,StoreError>{
        let mut q=self.conn.prepare("SELECT id,name,general_phone,manager_phone,sales_phone,warehouse_phone FROM suppliers ORDER BY name COLLATE NOCASE")?;
        let rows=q.query_map([],|r|Ok(Supplier{id:r.get(0)?,name:r.get(1)?,general_phone:r.get(2)?,manager_phone:r.get(3)?,sales_phone:r.get(4)?,warehouse_phone:r.get(5)?}))?;
        Ok(rows.collect::<Result<Vec<_>,_>>()?)
    }
    pub fn save_product(&self,p:&Product)->Result<i64,StoreError>{
        if p.id==0 {
            self.conn.execute("INSERT INTO products(supplier_id,name_ar,name_en,scientific_name_ar,scientific_name_en,strength,dosage_form_ar,quantity,price,currency,manufacturer,country_of_origin,expiry_epoch_day,quotation_epoch_day,image_path) VALUES(?,?,?,?,?,?,?,?,?,?,?,?,?,?,?)",
                params![p.supplier_id,p.name_ar,p.name_en,p.scientific_name_ar,p.scientific_name_en,p.strength,p.dosage_form_ar,p.quantity,p.price,p.currency,p.manufacturer,p.country_of_origin,p.expiry_epoch_day,p.quotation_epoch_day,p.image_path])?;
            Ok(self.conn.last_insert_rowid())
        } else {
            self.conn.execute("UPDATE products SET supplier_id=?,name_ar=?,name_en=?,scientific_name_ar=?,scientific_name_en=?,strength=?,dosage_form_ar=?,quantity=?,price=?,currency=?,manufacturer=?,country_of_origin=?,expiry_epoch_day=?,quotation_epoch_day=?,image_path=? WHERE id=?",
                params![p.supplier_id,p.name_ar,p.name_en,p.scientific_name_ar,p.scientific_name_en,p.strength,p.dosage_form_ar,p.quantity,p.price,p.currency,p.manufacturer,p.country_of_origin,p.expiry_epoch_day,p.quotation_epoch_day,p.image_path,p.id])?;
            Ok(p.id)
        }
    }
    pub fn delete_supplier(&self,id:i64)->Result<bool,StoreError>{
        Ok(self.conn.execute("DELETE FROM suppliers WHERE id=?1",[id])?==1)
    }
    pub fn supplier(&self,id:i64)->Result<Option<Supplier>,StoreError>{
        self.conn.query_row("SELECT id,name,general_phone,manager_phone,sales_phone,warehouse_phone FROM suppliers WHERE id=?1",[id],
            |r|Ok(Supplier{id:r.get(0)?,name:r.get(1)?,general_phone:r.get(2)?,manager_phone:r.get(3)?,sales_phone:r.get(4)?,warehouse_phone:r.get(5)?}))
            .optional().map_err(StoreError::from)
    }
    pub fn products(&self)->Result<Vec<Product>,StoreError>{
        let mut q=self.conn.prepare("SELECT id,supplier_id,name_ar,name_en,scientific_name_ar,scientific_name_en,strength,dosage_form_ar,quantity,price,currency,manufacturer,country_of_origin,expiry_epoch_day,quotation_epoch_day,image_path FROM products ORDER BY name_ar")?;
        let rows=q.query_map([],|r|Ok(Product{id:r.get(0)?,supplier_id:r.get(1)?,name_ar:r.get(2)?,name_en:r.get(3)?,scientific_name_ar:r.get(4)?,scientific_name_en:r.get(5)?,strength:r.get(6)?,dosage_form_ar:r.get(7)?,quantity:r.get(8)?,price:r.get(9)?,currency:r.get(10)?,manufacturer:r.get(11)?,country_of_origin:r.get(12)?,expiry_epoch_day:r.get(13)?,quotation_epoch_day:r.get(14)?,image_path:r.get(15)?}))?;
        Ok(rows.collect::<Result<Vec<_>,_>>()?)
    }
    pub fn search_products(&self,query:&str)->Result<Vec<Product>,StoreError>{
        let needle=format!("%{}%",crate::domain::normalize_search(query));
        let mut q=self.conn.prepare("SELECT p.id,p.supplier_id,p.name_ar,p.name_en,p.scientific_name_ar,p.scientific_name_en,p.strength,p.dosage_form_ar,p.quantity,p.price,p.currency,p.manufacturer,p.country_of_origin,p.expiry_epoch_day,p.quotation_epoch_day,p.image_path
          FROM products p JOIN suppliers s ON s.id=p.supplier_id
          WHERE ?1='' OR lower(p.name_ar) LIKE lower(?2) OR lower(p.name_en) LIKE lower(?2)
          OR lower(p.scientific_name_ar) LIKE lower(?2) OR lower(p.scientific_name_en) LIKE lower(?2)
          OR lower(p.strength) LIKE lower(?2) OR lower(p.manufacturer) LIKE lower(?2)
          OR lower(p.country_of_origin) LIKE lower(?2) OR lower(s.name) LIKE lower(?2)
          ORDER BY p.name_ar")?;
        let rows=q.query_map(params![query,needle],|r|Ok(Product{id:r.get(0)?,supplier_id:r.get(1)?,name_ar:r.get(2)?,name_en:r.get(3)?,scientific_name_ar:r.get(4)?,scientific_name_en:r.get(5)?,strength:r.get(6)?,dosage_form_ar:r.get(7)?,quantity:r.get(8)?,price:r.get(9)?,currency:r.get(10)?,manufacturer:r.get(11)?,country_of_origin:r.get(12)?,expiry_epoch_day:r.get(13)?,quotation_epoch_day:r.get(14)?,image_path:r.get(15)?}))?;
        Ok(rows.collect::<Result<Vec<_>,_>>()?)
    }
    pub fn delete_product(&self,id:i64)->Result<bool,StoreError>{Ok(self.conn.execute("DELETE FROM products WHERE id=?1",[id])?==1)}
    pub fn save_tender(&self,t:&Tender)->Result<(),StoreError>{
        let json=serde_json::to_string(t)?;
        self.conn.execute("INSERT INTO tenders(id,title,payload_json) VALUES(?1,?2,?3) ON CONFLICT(id) DO UPDATE SET title=excluded.title,payload_json=excluded.payload_json",
            params![t.id,t.title,json])?; Ok(())
    }
    pub fn tender(&self,id:i64)->Result<Option<Tender>,StoreError>{
        let json:Option<String>=self.conn.query_row("SELECT payload_json FROM tenders WHERE id=?1",[id],|r|r.get(0)).optional()?;
        json.map(|v|serde_json::from_str(&v).map_err(StoreError::from)).transpose()
    }
}

#[cfg(test)]
mod tests {
 use super::*;
 use crate::domain::{TenderLine};
 fn supplier()->Supplier{Supplier{id:0,name:"مورد تجريبي".into(),general_phone:"1".into(),manager_phone:"2".into(),sales_phone:"3".into(),warehouse_phone:"4".into()}}
 fn product(sid:i64)->Product{Product{id:0,supplier_id:sid,name_ar:"دواء".into(),name_en:"Drug".into(),scientific_name_ar:"".into(),scientific_name_en:"".into(),strength:"1 g".into(),dosage_form_ar:"حقن".into(),quantity:10.0,price:1200.0,currency:"YER".into(),manufacturer:"".into(),country_of_origin:"".into(),expiry_epoch_day:None,quotation_epoch_day:None,image_path:None}}
 #[test] fn supplier_contacts_and_product_persist_in_sqlite(){
   let db=PharmacyStore::in_memory().unwrap();let sid=db.save_supplier(&supplier()).unwrap();
   let p=product(sid);let pid=db.save_product(&p).unwrap();let rows=db.products().unwrap();
   assert_eq!(rows.len(),1);assert_eq!(rows[0].id,pid);assert_eq!(db.suppliers().unwrap()[0].warehouse_phone,"4");
 }
 #[test] fn supplier_delete_is_restricted_while_products_exist(){
   let db=PharmacyStore::in_memory().unwrap();let sid=db.save_supplier(&supplier()).unwrap();db.save_product(&product(sid)).unwrap();
   assert!(db.conn.execute("DELETE FROM suppliers WHERE id=?1",[sid]).is_err());
 }
 #[test] fn supplier_update_delete_and_search_work(){
   let db=PharmacyStore::in_memory().unwrap();let mut s=supplier();let sid=db.save_supplier(&s).unwrap();
   s.id=sid;s.name="Eram Medical".into();db.save_supplier(&s).unwrap();
   assert_eq!(db.supplier(sid).unwrap().unwrap().name,"Eram Medical");
   db.save_product(&product(sid)).unwrap();
   assert_eq!(db.search_products("دواء").unwrap().len(),1);
   assert!(db.delete_supplier(sid).is_err());
   assert!(db.delete_product(1).unwrap());
   assert!(db.delete_supplier(sid).unwrap());
 }
 #[test] fn tender_is_saved_and_loaded(){
   let db=PharmacyStore::in_memory().unwrap();let t=Tender{id:9,title:"طلب".into(),organization:"مستشفى".into(),due_epoch_day:None,lines:vec![TenderLine{product_id:2,requested_quantity:5.0,notes:"".into()}]};
   db.save_tender(&t).unwrap();assert_eq!(db.tender(9).unwrap(),Some(t));
 }
}
