slint::include_modules!();

fn evaluate(expression: &str) -> String {
    let normalized = expression
        .replace('×', "*")
        .replace('÷', "/")
        .replace('−', "-")
        .replace(',', ".");
    if normalized.trim().is_empty() {
        return "0".to_owned();
    }
    match meval::eval_str(&normalized) {
        Ok(value) if value.is_finite() => {
            if value.fract() == 0.0 && value.abs() < 1.0e15 {
                format!("{value:.0}")
            } else {
                format!("{value:.10}").trim_end_matches('0').trim_end_matches('.').to_owned()
            }
        }
        Ok(_) => "نتيجة غير صالحة".to_owned(),
        Err(_) => "خطأ في العملية".to_owned(),
    }
}

fn create_window() -> MainWindow {
    let ui = MainWindow::new().expect("Unable to create NAHBAL PHARMA window");

    let weak = ui.as_weak();
    ui.on_append(move |value| {
        if let Some(ui) = weak.upgrade() {
            let mut expression = ui.get_expression().to_string();
            if expression == "0" {
                expression.clear();
            }
            expression.push_str(value.as_str());
            ui.set_expression(expression.clone().into());
            ui.set_display(expression.into());
        }
    });

    let weak = ui.as_weak();
    ui.on_clear(move || {
        if let Some(ui) = weak.upgrade() {
            ui.set_expression("".into());
            ui.set_display("0".into());
        }
    });

    let weak = ui.as_weak();
    ui.on_backspace(move || {
        if let Some(ui) = weak.upgrade() {
            let mut expression = ui.get_expression().to_string();
            expression.pop();
            ui.set_display(if expression.is_empty() { "0".into() } else { expression.clone().into() });
            ui.set_expression(expression.into());
        }
    });

    let weak = ui.as_weak();
    ui.on_calculate(move || {
        if let Some(ui) = weak.upgrade() {
            let expression = ui.get_expression().to_string();
            let result = evaluate(&expression);
            ui.set_display(result.clone().into());
            if !result.starts_with("خطأ") && !result.starts_with("نتيجة") {
                ui.set_expression(result.into());
            }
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
    use super::evaluate;

    #[test]
    fn adds_numbers() {
        assert_eq!(evaluate("12+8"), "20");
    }

    #[test]
    fn respects_operator_precedence() {
        assert_eq!(evaluate("2+3*4"), "14");
    }

    #[test]
    fn handles_division() {
        assert_eq!(evaluate("15/3"), "5");
    }

    #[test]
    fn rejects_invalid_expression() {
        assert_eq!(evaluate("2+"), "خطأ في العملية");
    }

    #[test]
    fn handles_division_by_zero_without_crashing() {
        assert_eq!(evaluate("1/0"), "نتيجة غير صالحة");
    }
}
