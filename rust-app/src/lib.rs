pub mod domain;
pub mod storage;

slint::include_modules!();

fn section_content(section: &str) -> (&'static str, &'static str) {
    match section {
        "inventory" => ("الأصناف والمخزون", "وحدة المخزون قيد النقل إلى Rust"),
        "suppliers" => ("الموردون", "سيتم نقل بيانات الموردين وأرقام المدير والمبيعات وأمين المخازن"),
        "expiry" => ("تنبيهات الصلاحية", "سيتم نقل جدولة التنبيهات واختبارها على Android"),
        "procurement" => ("المشتريات والمناقصات", "وحدة المشتريات قيد التنفيذ"),
        "reports" => ("التقارير والمشاركة", "سيتم نقل PDF وExcel بعد تجهيز بيانات Rust"),
        "settings" => ("الإعدادات", "سيتم نقل التفضيلات والنسخ الاحتياطي"),
        _ => ("لوحة التحكم", "اختر أحد أقسام النظام للبدء"),
    }
}

fn create_window() -> MainWindow {
    let ui = MainWindow::new().expect("Unable to create NAHBAL PHARMA window");
    let weak = ui.as_weak();

    ui.on_open_section(move |section| {
        if let Some(ui) = weak.upgrade() {
            let (title, message) = section_content(section.as_str());
            ui.set_section_title(title.into());
            ui.set_section_message(message.into());
        }
    });
    ui
}

#[cfg(target_os = "android")]
#[unsafe(no_mangle)]
fn android_main(app: slint::android::AndroidApp) {
    slint::android::init(app).expect("Slint Android initialization failed");
    create_window().run().expect("NAHBAL PHARMA UI failed");
}

#[cfg(test)]
mod tests {
    use super::section_content;

    #[test]
    fn inventory_section_is_available() {
        assert_eq!(section_content("inventory").0, "الأصناف والمخزون");
    }

    #[test]
    fn supplier_section_is_available() {
        assert!(section_content("suppliers").1.contains("أرقام المدير"));
    }

    #[test]
    fn unknown_section_falls_back_safely() {
        assert_eq!(section_content("missing").0, "لوحة التحكم");
    }
}
