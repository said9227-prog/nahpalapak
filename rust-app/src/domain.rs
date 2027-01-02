use serde::{Deserialize, Serialize};

#[derive(Debug, Clone, Serialize, Deserialize, PartialEq)]
pub struct Supplier {
    pub id: i64,
    pub name: String,
    pub manager_phone: String,
    pub sales_phone: String,
    pub warehouse_phone: String,
    pub general_phone: String,
}

#[derive(Debug, Clone, Serialize, Deserialize, PartialEq)]
pub struct Product {
    pub id: i64,
    pub supplier_id: i64,
    pub name_ar: String,
    pub name_en: String,
    pub scientific_name_ar: String,
    pub scientific_name_en: String,
    pub strength: String,
    pub dosage_form_ar: String,
    pub quantity: f64,
    pub price: f64,
    pub currency: String,
    pub manufacturer: String,
    pub country_of_origin: String,
    pub expiry_epoch_day: Option<i64>,
    pub quotation_epoch_day: Option<i64>,
    pub image_path: Option<String>,
}

#[derive(Debug, Clone, Copy, PartialEq, Eq)]
pub enum ExpiryStatus { NoDate, Expired, Critical, Urgent, Approaching, Valid }

pub fn expiry_status(expiry_day: Option<i64>, today: i64, critical: i64, urgent: i64, notice: i64) -> ExpiryStatus {
    let Some(day) = expiry_day else { return ExpiryStatus::NoDate };
    let remaining = day - today;
    if remaining < 0 { ExpiryStatus::Expired }
    else if remaining <= critical.max(0) { ExpiryStatus::Critical }
    else if remaining <= urgent.max(critical) { ExpiryStatus::Urgent }
    else if remaining <= notice.max(urgent) { ExpiryStatus::Approaching }
    else { ExpiryStatus::Valid }
}

pub fn normalize_search(input: &str) -> String {
    input.chars().filter(|c| !matches!(*c, '\u{064B}'..='\u{065F}' | '\u{0670}' | '\u{0640}'))
        .map(|c| match c { 'أ'|'إ'|'آ'|'ٱ' => 'ا', 'ى' => 'ي', 'ؤ' => 'و', 'ئ' => 'ي', 'ة' => 'ه', c => c.to_ascii_lowercase() })
        .collect::<String>().split_whitespace().collect::<Vec<_>>().join(" ")
}

pub fn matches_product(product: &Product, supplier: &Supplier, query: &str) -> bool {
    let q = normalize_search(query);
    if q.is_empty() { return true; }
    [&product.name_ar, &product.name_en, &product.scientific_name_ar,
     &product.scientific_name_en, &product.strength, &product.manufacturer,
     &product.country_of_origin, &supplier.name]
        .iter().any(|field| normalize_search(field).contains(&q))
}

pub fn csv_escape(value: &str) -> String {
    format!("\"{}\"", value.replace('"', "\"\""))
}

#[derive(Debug, Clone, Serialize, Deserialize, PartialEq)]
pub struct TenderLine { pub product_id: i64, pub requested_quantity: f64, pub notes: String }

#[derive(Debug, Clone, Serialize, Deserialize, PartialEq)]
pub struct Tender {
    pub id: i64,
    pub title: String,
    pub organization: String,
    pub due_epoch_day: Option<i64>,
    pub lines: Vec<TenderLine>,
}

#[cfg(test)]
mod tests {
    use super::*;
    fn product() -> Product {
        Product { id:1, supplier_id:1, name_ar:"سيفترياكسون".into(), name_en:"Ceftriaxone".into(),
            scientific_name_ar:"سيفترياكسون".into(), scientific_name_en:"ceftriaxone".into(),
            strength:"1 g".into(), dosage_form_ar:"حقن".into(), quantity:12.0, price:1000.0,
            currency:"YER".into(), manufacturer:"Cotec".into(), country_of_origin:"Yemen".into(),
            expiry_epoch_day:Some(200), quotation_epoch_day:None, image_path:None }
    }
    #[test] fn arabic_and_english_search_normalize() {
        assert!(normalize_search("إِبْرَة").contains("ابره"));
        let s=Supplier{id:1,name:"Al Amal".into(),manager_phone:"".into(),sales_phone:"".into(),warehouse_phone:"".into(),general_phone:"".into()};
        assert!(matches_product(&product(),&s,"ceftriaxone"));
        assert!(matches_product(&product(),&s,"سيفترياكسون"));
    }
    #[test] fn expiry_boundaries_are_explicit() {
        assert_eq!(expiry_status(None,100,7,14,30),ExpiryStatus::NoDate);
        assert_eq!(expiry_status(Some(99),100,7,14,30),ExpiryStatus::Expired);
        assert_eq!(expiry_status(Some(105),100,7,14,30),ExpiryStatus::Critical);
        assert_eq!(expiry_status(Some(110),100,7,14,30),ExpiryStatus::Urgent);
        assert_eq!(expiry_status(Some(120),100,7,14,30),ExpiryStatus::Approaching);
        assert_eq!(expiry_status(Some(140),100,7,14,30),ExpiryStatus::Valid);
    }
    #[test] fn csv_quotes_commas_and_quotes_safely() {
        assert_eq!(csv_escape("A,\"B\""), "\"A,\"\"B\"\"\"");
    }
    #[test] fn tender_round_trips_json() {
        let t=Tender{id:4,title:"طلب توريد".into(),organization:"مستشفى".into(),due_epoch_day:None,
            lines:vec![TenderLine{product_id:1,requested_quantity:20.0,notes:String::new()}]};
        let encoded=serde_json::to_string(&t).unwrap();
        assert_eq!(serde_json::from_str::<Tender>(&encoded).unwrap(),t);
    }
}
