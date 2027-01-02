use slint_build::{compile_with_config, CompilerConfiguration, EmbedResourcesKind};

fn main() {
    let config = CompilerConfiguration::default()
        .embed_resources(EmbedResourcesKind::EmbedForSoftwareRenderer);
    compile_with_config("ui/main.slint", config)
        .expect("Slint UI compilation failed");
}
