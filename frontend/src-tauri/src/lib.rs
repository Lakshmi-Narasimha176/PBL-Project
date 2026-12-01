#[cfg_attr(mobile, tauri::mobile_entry_point)]
pub fn run() {
  tauri::Builder::default()
    .setup(|app| {
      let app_url = if cfg!(debug_assertions) {
        tauri::WebviewUrl::External(
          "http://127.0.0.1:1420"
            .parse()
            .expect("the local Vite development URL is valid"),
        )
      } else {
        tauri::WebviewUrl::App("index.html".into())
      };

      tauri::WebviewWindowBuilder::new(app, "main", app_url)
        .title("SmartStock 2.0")
        .inner_size(1100.0, 760.0)
        .min_inner_size(800.0, 600.0)
        .resizable(true)
        .fullscreen(false)
        .center()
        .on_navigation(|url| {
          let is_dev_server = cfg!(debug_assertions)
            && url.scheme() == "http"
            && url.host_str() == Some("127.0.0.1")
            && url.port() == Some(1420);
          let is_app_asset = (url.scheme() == "tauri" && url.host_str() == Some("localhost"))
            || (url.scheme() == "http" && url.host_str() == Some("tauri.localhost"));
          is_dev_server || is_app_asset
        })
        .on_new_window(|_, _| tauri::webview::NewWindowResponse::Deny)
        .build()?;

      Ok(())
    })
    .run(tauri::generate_context!())
    .expect("error while building tauri application");
}
