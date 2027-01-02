pub mod domain;
pub mod storage;
pub mod features;
pub mod restore;

slint::include_modules!();

use std::path::PathBuf;
use std::sync::{Arc, Mutex};
use crate::domain::{Product, Supplier, Tender, matches_product, normalize_search};
use crate::storage::PharmacyStore;

fn section_content(section: &str) -> (&'static str, &'static str) {
    match section {
        "inventory" => ("الأصناف والمخزون", "إدارة الأصناف والبحث والفلاتر الدوائية"),
        "suppliers" => ("الموردون", "إضافة الموردين وتعديلهم وإدارة أرقام التواصل"),
        "expiry" => ("تنبيهات الصلاحية", "عرض تواريخ الصلاحية ومتابعة الأصناف القريبة من الانتهاء"),
        "procurement" => ("المشتريات والمناقصات", "بيانات المناقصات مرتبطة بقاعدة SQLite"),
        "reports" => ("التقارير والمشاركة", "تجهيز تقارير ومشاركة بيانات المخزون"),
        "settings" => ("الإعدادات", "إعدادات قاعدة البيانات والنسخ الاحتياطي"),
        _ => ("لوحة التحكم", "اختر أحد أقسام النظام للبدء"),
    }
}

fn parse_day(value: &str) -> Option<i64> {
    let mut parts = value.trim().split('-');
    let (y, m, d) = (
        parts.next()?.parse::<i64>().ok()?,
        parts.next()?.parse::<i64>().ok()?,
        parts.next()?.parse::<i64>().ok()?,
    );
    if parts.next().is_some() || !(1..=12).contains(&m) || !(1..=31).contains(&d) {
        return None;
    }
    let y = y - if m <= 2 { 1 } else { 0 };
    let era = if y >= 0 { y } else { y - 399 } / 400;
    let yoe = y - era * 400;
    let mp = m + if m > 2 { -3 } else { 9 };
    let doy = (153 * mp + 2) / 5 + d - 1;
    let doe = yoe * 365 + yoe / 4 - yoe / 100 + doy;
    Some(era * 146097 + doe - 719468)
}

fn format_day(days: i64) -> String {
    let z = days + 719468;
    let era = if z >= 0 { z } else { z - 146096 } / 146097;
    let doe = z - era * 146097;
    let yoe = (doe - doe / 1460 + doe / 36524 - doe / 146096) / 365;
    let mut year = yoe + era * 400;
    let doy = doe - (365 * yoe + yoe / 4 - yoe / 100);
    let mp = (5 * doy + 2) / 153;
    let day = doy - (153 * mp + 2) / 5 + 1;
    let month = mp + if mp < 10 { 3 } else { -9 };
    year += if month <= 2 { 1 } else { 0 };
    format!("{year:04}-{month:02}-{day:02}")
}

fn refresh_lists(ui: &MainWindow, store: &Arc<Mutex<PharmacyStore>>, query: &str, supplier_filter: &str, origin_filter: &str, dosage_filter: &str) {
    let Ok(db) = store.lock() else {
        ui.set_status_text("تعذر الوصول إلى قاعدة البيانات".into());
        return;
    };
    match db.suppliers() {
        Ok(rows) => {
            let text = if rows.is_empty() { "لا يوجد موردون مسجلون".to_string() } else {
                rows.iter().map(|s| format!("#{}  {}\nالهاتف: {} | المدير: {} | المبيعات: {} | أمين المخازن: {}",
                    s.id, s.name, s.general_phone, s.manager_phone, s.sales_phone, s.warehouse_phone)).collect::<Vec<_>>().join("\n\n")
            };
            ui.set_supplier_list_text(text.into());
        }
        Err(e) => ui.set_supplier_list_text(format!("خطأ قراءة الموردين: {e:?}").into()),
    }
    let supplier_id = supplier_filter.trim().parse::<i64>().ok().filter(|id| *id > 0);
    match db.search_products(query) {
        Ok(rows) => {
            let suppliers = db.suppliers().unwrap_or_default();
            let origin = normalize_search(origin_filter);
            let dosage = normalize_search(dosage_filter);
            let filtered = rows.into_iter().filter(|p| {
                if supplier_id.is_some_and(|id| id != p.supplier_id) { return false; }
                if !origin.is_empty() && !normalize_search(&p.country_of_origin).contains(&origin) { return false; }
                if !dosage.is_empty() && !normalize_search(&p.dosage_form_ar).contains(&dosage) { return false; }
                let supplier = suppliers.iter().find(|s| s.id == p.supplier_id);
                supplier.is_some_and(|s| matches_product(p, s, query))
            }).collect::<Vec<_>>();
            let text = if filtered.is_empty() { "لا توجد أصناف مطابقة للبحث والفلاتر".to_string() } else {
                filtered.iter().map(|p| {
                    let supplier = suppliers.iter().find(|s| s.id == p.supplier_id).map(|s| s.name.as_str()).unwrap_or("مورد غير معروف");
                    format!("#{}  {} / {}\nالمورد: {} | التركيز: {} | الشكل: {}\nالكمية: {} | السعر: {} {} | المنشأ: {} | الصلاحية: {}",
                        p.id, p.name_ar, p.name_en, supplier, p.strength, p.dosage_form_ar, p.quantity, p.price, p.currency,
                        p.country_of_origin, p.expiry_epoch_day.map(|v| v.to_string()).unwrap_or_else(|| "غير محدد".into()))
                }).collect::<Vec<_>>().join("\n\n")
            };
            ui.set_product_list_text(text.into());
            ui.set_status_text(format!("عدد الأصناف المطابقة: {}", filtered.len()).into());
        }
        Err(e) => ui.set_product_list_text(format!("خطأ قراءة الأصناف: {e:?}").into()),
    }
}

fn create_window(store: Arc<Mutex<PharmacyStore>>) -> MainWindow {
    let ui = MainWindow::new().expect("Unable to create NAHBAL PHARMA window");
    refresh_lists(&ui, &store, "", "", "", "");

    let weak = ui.as_weak();
    ui.on_open_section(move |section| {
        if let Some(ui) = weak.upgrade() {
            let (title, message) = section_content(section.as_str());
            ui.set_section_title(title.into());
            ui.set_status_text(message.into());
        }
    });

    let weak = ui.as_weak();
    let db = store.clone();
    ui.on_save_supplier(move |id, name, phone, manager, sales, warehouse| {
        let Some(ui) = weak.upgrade() else { return; };
        let id = id.to_string().trim().parse::<i64>().unwrap_or(0);
        let name = name.to_string().trim().to_string();
        if name.is_empty() {
            ui.set_status_text("أدخل اسم المورد أولاً".into());
            return;
        }
        let supplier = Supplier {
            id, name, general_phone: phone.to_string(), manager_phone: manager.to_string(),
            sales_phone: sales.to_string(), warehouse_phone: warehouse.to_string(),
        };
        match db.lock().map_err(|_| "database lock poisoned".to_string()).and_then(|store| store.save_supplier(&supplier).map_err(|e| format!("{e:?}"))) {
            Ok(saved_id) => {
                ui.set_supplier_id(saved_id.to_string().into());
                ui.set_status_text(format!("تم حفظ المورد رقم {saved_id}").into());
                refresh_lists(&ui, &db, "", "", "", "");
            }
            Err(e) => ui.set_status_text(format!("فشل حفظ المورد: {e}").into()),
        }
    });

    let weak = ui.as_weak();
    let db = store.clone();
    ui.on_load_supplier(move |id| {
        let Some(ui) = weak.upgrade() else { return; };
        let Ok(id) = id.to_string().trim().parse::<i64>() else { ui.set_status_text("رقم المورد غير صحيح".into()); return; };
        match db.lock().map_err(|_| "database lock poisoned".to_string()).and_then(|store| store.supplier(id).map_err(|e| format!("{e:?}"))) {
            Ok(Some(s)) => {
                ui.set_supplier_id(s.id.to_string().into()); ui.set_supplier_name(s.name.into());
                ui.set_supplier_phone(s.general_phone.into()); ui.set_manager_phone(s.manager_phone.into());
                ui.set_sales_phone(s.sales_phone.into()); ui.set_warehouse_phone(s.warehouse_phone.into());
                ui.set_status_text("تم تحميل بيانات المورد للتعديل".into());
            }
            Ok(None) => ui.set_status_text("المورد غير موجود".into()),
            Err(e) => ui.set_status_text(format!("تعذر تحميل المورد: {e}").into()),
        }
    });

    let weak = ui.as_weak();
    let db = store.clone();
    ui.on_delete_supplier(move |id| {
        let Some(ui) = weak.upgrade() else { return; };
        let Ok(id) = id.to_string().trim().parse::<i64>() else { ui.set_status_text("رقم المورد غير صحيح".into()); return; };
        if id <= 0 { ui.set_status_text("أدخل رقم المورد المراد حذفه".into()); return; }
        match db.lock().map_err(|_| "database lock poisoned".to_string()).and_then(|store| store.delete_supplier(id).map_err(|e| format!("{e:?}"))) {
            Ok(true) => { ui.set_status_text("تم حذف المورد".into()); ui.set_supplier_id("0".into()); refresh_lists(&ui, &db, "", "", "", ""); }
            Ok(false) => ui.set_status_text("المورد غير موجود".into()),
            Err(_) => ui.set_status_text("تعذر الحذف: انقل الأصناف المرتبطة بالمورد أولاً".into()),
        }
    });

    let weak = ui.as_weak();
    ui.on_clear_supplier_form(move || {
        if let Some(ui) = weak.upgrade() {
            ui.set_supplier_id("0".into()); ui.set_supplier_name("".into()); ui.set_supplier_phone("".into());
            ui.set_manager_phone("".into()); ui.set_sales_phone("".into()); ui.set_warehouse_phone("".into());
            ui.set_status_text("نموذج مورد جديد".into());
        }
    });

    let weak = ui.as_weak();
    let db = store.clone();
    ui.on_save_product(move |id, supplier_id, name_ar, name_en, scientific_ar, scientific_en, strength, dosage, quantity, price, currency, manufacturer, origin, expiry, quotation| {
        let Some(ui) = weak.upgrade() else { return; };
        let id = id.to_string().trim().parse::<i64>().unwrap_or(0);
        let Ok(supplier_id) = supplier_id.to_string().trim().parse::<i64>() else { ui.set_status_text("رقم المورد غير صحيح".into()); return; };
        let Ok(quantity) = quantity.to_string().trim().parse::<f64>() else { ui.set_status_text("الكمية يجب أن تكون رقماً".into()); return; };
        let Ok(price) = price.to_string().trim().parse::<f64>() else { ui.set_status_text("السعر يجب أن يكون رقماً".into()); return; };
        if supplier_id <= 0 || quantity < 0.0 || price < 0.0 || !quantity.is_finite() || !price.is_finite() {
            ui.set_status_text("تحقق من المورد والكمية والسعر".into()); return;
        }
        let product = Product {
            id, supplier_id, name_ar: name_ar.to_string(), name_en: name_en.to_string(),
            scientific_name_ar: scientific_ar.to_string(), scientific_name_en: scientific_en.to_string(),
            strength: strength.to_string(), dosage_form_ar: dosage.to_string(), quantity, price,
            currency: currency.to_string().trim().to_uppercase().to_string().if_empty("YER"),
            manufacturer: manufacturer.to_string(), country_of_origin: origin.to_string(),
            expiry_epoch_day: parse_day(expiry.as_str()), quotation_epoch_day: parse_day(quotation.as_str()), image_path: None,
        };
        if product.name_ar.trim().is_empty() && product.name_en.trim().is_empty() {
            ui.set_status_text("أدخل الاسم العربي أو الإنجليزي للصنف".into()); return;
        }
        let result = db.lock().map_err(|_| "database lock poisoned".to_string()).and_then(|store| {
            if store.supplier(supplier_id).map_err(|e| format!("{e:?}"))?.is_none() {
                return Err("المورد المحدد غير موجود".to_string());
            }
            store.save_product(&product).map_err(|e| format!("{e:?}"))
        });
        match result {
            Ok(saved_id) => {
                ui.set_product_id(saved_id.to_string().into());
                ui.set_status_text(format!("تم حفظ الصنف رقم {saved_id}").into());
                refresh_lists(&ui, &db, "", "", "", "");
            }
            Err(e) => ui.set_status_text(format!("فشل حفظ الصنف: {e}").into()),
        }
    });

    let weak = ui.as_weak();
    let db = store.clone();
    ui.on_load_product(move |id| {
        let Some(ui) = weak.upgrade() else { return; };
        let Ok(id) = id.to_string().trim().parse::<i64>() else { ui.set_status_text("رقم الصنف غير صحيح".into()); return; };
        match db.lock().map_err(|_| "database lock poisoned".to_string()).and_then(|store| store.product(id).map_err(|e| format!("{e:?}"))) {
            Ok(Some(p)) => {
                ui.set_product_id(p.id.to_string().into()); ui.set_product_supplier_id(p.supplier_id.to_string().into());
                ui.set_name_ar(p.name_ar.into()); ui.set_name_en(p.name_en.into());
                ui.set_scientific_ar(p.scientific_name_ar.into()); ui.set_scientific_en(p.scientific_name_en.into());
                ui.set_strength(p.strength.into()); ui.set_dosage_form(p.dosage_form_ar.into());
                ui.set_quantity(p.quantity.to_string().into()); ui.set_price(p.price.to_string().into());
                ui.set_currency(p.currency.into()); ui.set_manufacturer(p.manufacturer.into());
                ui.set_origin(p.country_of_origin.into());
                ui.set_expiry_date(p.expiry_epoch_day.map(format_day).unwrap_or_default().into());
                ui.set_quotation_date(p.quotation_epoch_day.map(format_day).unwrap_or_default().into());
                ui.set_status_text("تم تحميل بيانات الصنف للتعديل".into());
            }
            Ok(None) => ui.set_status_text("الصنف غير موجود".into()),
            Err(e) => ui.set_status_text(format!("تعذر تحميل الصنف: {e}").into()),
        }
    });

    let weak = ui.as_weak();
    let db = store.clone();
    ui.on_delete_product(move |id| {
        let Some(ui) = weak.upgrade() else { return; };
        let Ok(id) = id.to_string().trim().parse::<i64>() else { ui.set_status_text("رقم الصنف غير صحيح".into()); return; };
        if id <= 0 { ui.set_status_text("أدخل رقم الصنف المراد حذفه".into()); return; }
        match db.lock().map_err(|_| "database lock poisoned".to_string()).and_then(|store| store.delete_product(id).map_err(|e| format!("{e:?}"))) {
            Ok(true) => { ui.set_status_text("تم حذف الصنف".into()); ui.set_product_id("0".into()); refresh_lists(&ui, &db, "", "", "", ""); }
            Ok(false) => ui.set_status_text("الصنف غير موجود".into()),
            Err(e) => ui.set_status_text(format!("تعذر حذف الصنف: {e}").into()),
        }
    });

    let weak = ui.as_weak();
    ui.on_clear_product_form(move || {
        if let Some(ui) = weak.upgrade() {
            ui.set_product_id("0".into()); ui.set_product_supplier_id("".into()); ui.set_name_ar("".into());
            ui.set_name_en("".into()); ui.set_scientific_ar("".into()); ui.set_scientific_en("".into());
            ui.set_strength("".into()); ui.set_dosage_form("".into()); ui.set_quantity("0".into());
            ui.set_price("0".into()); ui.set_currency("YER".into()); ui.set_manufacturer("".into());
            ui.set_origin("".into()); ui.set_expiry_date("".into()); ui.set_quotation_date("".into());
            ui.set_status_text("نموذج صنف جديد".into());
        }
    });

    let weak = ui.as_weak();
    let db = store.clone();
    ui.on_search_products(move |query, supplier, origin, dosage| {
        if let Some(ui) = weak.upgrade() {
            refresh_lists(&ui, &db, query.as_str(), supplier.as_str(), origin.as_str(), dosage.as_str());
        }
    });

    let weak = ui.as_weak();
    let db = store.clone();
    ui.on_refresh_data(move || {
        if let Some(ui) = weak.upgrade() { refresh_lists(&ui, &db, "", "", "", ""); }
    });

    let weak = ui.as_weak();
    let db = store.clone();
    ui.on_save_tender(move |id, title, organization, due| {
        let Some(ui) = weak.upgrade() else { return; };
        let id = id.to_string().trim().parse::<i64>().unwrap_or(0);
        let title = title.to_string().trim().to_string();
        let organization = organization.to_string().trim().to_string();
        if title.is_empty() || organization.is_empty() {
            ui.set_status_text("أدخل عنوان المناقصة والجهة الطالبة".into()); return;
        }
        let tender = Tender { id, title, organization, due_epoch_day: parse_day(due.as_str()), lines: Vec::new() };
        match db.lock().map_err(|_| "database lock poisoned".to_string()).and_then(|db| db.save_tender(&tender).map_err(|e| format!("{e:?}"))) {
            Ok(saved) => { ui.set_tender_id(saved.to_string().into()); ui.set_status_text(format!("تم حفظ المناقصة رقم {saved}").into()); }
            Err(e) => ui.set_status_text(format!("فشل حفظ المناقصة: {e}").into()),
        }
    });

    let weak = ui.as_weak();
    let db = store.clone();
    ui.on_export_report(move || {
        let Some(ui) = weak.upgrade() else { return; };
        let result = db.lock().map_err(|_| "database lock poisoned".to_string()).and_then(|db| db.report_csv().map_err(|e| format!("{e:?}")));
        match result {
            Ok(csv) => match export_file("nahbal-inventory-report.csv", csv.as_bytes()) {
                Ok(path) => ui.set_feature_output(format!("تم إنشاء التقرير: {}", path.display()).into()),
                Err(e) => ui.set_status_text(format!("تعذر تصدير التقرير: {e}").into()),
            },
            Err(e) => ui.set_status_text(format!("تعذر إعداد التقرير: {e}").into()),
        }
    });

    let weak = ui.as_weak();
    let db = store.clone();
    ui.on_export_excel(move || {
        let Some(ui) = weak.upgrade() else { return; };
        let result = db.lock().map_err(|_| "database lock poisoned".to_string())
            .and_then(|db| db.report_xlsx().map_err(|e| format!("{e:?}")));
        match result {
            Ok(bytes) => match export_file("nahbal-inventory-report.xlsx", &bytes) {
                Ok(path) => ui.set_feature_output(format!("تم إنشاء ملف Excel: {}", path.display()).into()),
                Err(e) => ui.set_status_text(format!("تعذر حفظ Excel: {e}").into()),
            },
            Err(e) => ui.set_status_text(format!("تعذر إنشاء Excel: {e}").into()),
        }
    });

    let weak = ui.as_weak();
    let db = store.clone();
    ui.on_backup_data(move || {
        let Some(ui) = weak.upgrade() else { return; };
        let result = db.lock().map_err(|_| "database lock poisoned".to_string()).and_then(|db| db.backup_json().map_err(|e| format!("{e:?}")));
        match result {
            Ok(json) => match export_file("nahbal-pharma-backup.json", json.as_bytes()) {
                Ok(path) => ui.set_feature_output(format!("تم إنشاء النسخة الاحتياطية: {}", path.display()).into()),
                Err(e) => ui.set_status_text(format!("فشل حفظ النسخة الاحتياطية: {e}").into()),
            },
            Err(e) => ui.set_status_text(format!("فشل تجهيز النسخة الاحتياطية: {e}").into()),
        }
    });

    let weak = ui.as_weak();
    let db = store.clone();
    ui.on_show_features(move |_| {
        let Some(ui) = weak.upgrade() else { return; };
        let result = db.lock().map_err(|_| "database lock poisoned".to_string()).and_then(|db| {
            let settings = db.expiry_settings().map_err(|e| format!("{e:?}"))?;
            let products = db.products().map_err(|e| format!("{e:?}"))?;
            let suppliers = db.suppliers().map_err(|e| format!("{e:?}"))?;
            let tenders = db.tenders().map_err(|e| format!("{e:?}"))?;
            let lists = db.share_lists().map_err(|e| format!("{e:?}"))?;
            Ok(format!("الأصناف: {} | الموردون: {} | المناقصات: {} | قوائم المشاركة: {}\\nالتنبيهات: {} | إشعار دائم: {} | مبكر: {} يوم | مهم: {} | عاجل: {} | حرج: {}\\nتنبيه: يلزم ربط جدولة إشعارات Android الفعلية قبل اعتماد التنبيهات الخلفية.", products.len(), suppliers.len(), tenders.len(), lists.len(), if settings.alerts_enabled {"مفعلة"} else {"متوقفة"}, settings.persistent_status_notification, settings.early_alert_days, settings.important_days, settings.urgent_days, settings.critical_days))
        });
        match result { Ok(text) => ui.set_feature_output(text.into()), Err(e) => ui.set_status_text(e.into()) }
    });
    ui
}

fn export_file(name: &str, bytes: &[u8]) -> Result<PathBuf, String> {
    let root = std::env::var_os("HOME").map(PathBuf::from).unwrap_or_else(|| PathBuf::from("."));
    let directory = root.join("Download").join("NAHBAL PHARMA");
    std::fs::create_dir_all(&directory).map_err(|e| e.to_string())?;
    let path = directory.join(name);
    std::fs::write(&path, bytes).map_err(|e| e.to_string())?;
    Ok(path)
}

trait EmptyFallback { fn if_empty(self, fallback: &str) -> String; }
impl EmptyFallback for String {
    fn if_empty(self, fallback: &str) -> String { if self.is_empty() { fallback.to_string() } else { self } }
}

fn open_store() -> Result<PharmacyStore, String> {
    let path = if let Some(path) = std::env::var_os("NAHBAL_DB_PATH") {
        PathBuf::from(path)
    } else {
        let base = std::env::var_os("HOME").map(PathBuf::from)
            .unwrap_or_else(|| std::env::current_dir().unwrap_or_else(|_| PathBuf::from(".")));
        std::fs::create_dir_all(&base).map_err(|error| error.to_string())?;
        base.join("nahbal_pharma.db")
    };
    if let Some(parent) = path.parent() {
        std::fs::create_dir_all(parent).map_err(|error| error.to_string())?;
    }
    PharmacyStore::open(path.to_str().ok_or_else(|| "invalid database path".to_string())?)
        .map_err(|error| format!("{error:?}"))
}

#[cfg(target_os = "android")]
#[unsafe(no_mangle)]
fn android_main(app: slint::android::AndroidApp) {
    if let Some(internal) = app.internal_data_path() {
        // NativeActivity exposes files/; Room stores its database beside it in databases/.
        let app_root = internal.parent().unwrap_or(&internal);
        let room_database = app_root.join("databases").join("nahbal_pharma.db");
        let _ = std::fs::create_dir_all(app_root.join("databases"));
        // Set paths before any database or UI worker is created.
        unsafe {
            std::env::set_var("HOME", &internal);
            std::env::set_var("NAHBAL_DB_PATH", &room_database);
        }
    }
    slint::android::init(app).expect("Slint Android initialization failed");
    let store = Arc::new(Mutex::new(open_store().expect("Unable to open pharmacy database")));
    create_window(store).run().expect("NAHBAL PHARMA UI failed");
}

#[cfg(not(target_os = "android"))]
pub fn run_desktop() {
    let store = Arc::new(Mutex::new(open_store().expect("Unable to open pharmacy database")));
    create_window(store).run().expect("NAHBAL PHARMA UI failed");
}

#[cfg(test)]
mod tests {
    use super::{parse_day, section_content};
    #[test] fn iso_date_parser_is_epoch_day_compatible() {
        assert_eq!(parse_day("1970-01-01"), Some(0));
        assert_eq!(parse_day("2000-01-01"), Some(10957));
        assert_eq!(parse_day("not-a-date"), None);
    }
    #[test] fn sections_are_available() {
        assert_eq!(section_content("inventory").0, "الأصناف والمخزون");
        assert!(section_content("suppliers").1.contains("أرقام التواصل"));
        assert_eq!(section_content("missing").0, "لوحة التحكم");
    }
}
