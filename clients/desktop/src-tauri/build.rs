fn main() {
  #[cfg(windows)]
  {
    println!("cargo:rerun-if-changed=windows/app.manifest");
    let mut windows = tauri_build::WindowsAttributes::new();
    windows = windows.app_manifest(include_str!("windows/app.manifest"));
    tauri_build::try_build(tauri_build::Attributes::new().windows_attributes(windows))
      .expect("failed to run tauri build script");
  }
  #[cfg(not(windows))]
  {
    tauri_build::build();
  }
}
