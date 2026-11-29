fn main() {
    println!("cargo:rerun-if-changed=installer.manifest");
    println!("cargo:rerun-if-changed=../../../src/main/resources/icons/hikaria.ico");
    println!("cargo:rerun-if-changed=../../../src/main/resources/icons/hikaria.png");

    #[cfg(target_os = "windows")]
    if std::env::var("CARGO_CFG_TARGET_OS").as_deref() == Ok("windows") {
        let mut res = winresource::WindowsResource::new();
        res.set_icon("../../../src/main/resources/icons/hikaria.ico");
        res.set_manifest_file("installer.manifest");
        res.set("ProductName", "Hikaria 琉光");
        res.set("FileDescription", "Hikaria 琉光桌面客户端安装与卸载程序");
        res.set("CompanyName", "7yunluo");
        res.set("LegalCopyright", "Copyright (C) 2026 7yunluo (GPL-3.0-or-later)");
        res.compile().expect("Failed to compile Windows resources");
    }
}
