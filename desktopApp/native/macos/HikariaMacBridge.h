#ifndef HIKARIA_MAC_BRIDGE_H
#define HIKARIA_MAC_BRIDGE_H

#include <stdint.h>

#ifdef __cplusplus
extern "C" {
#endif

typedef void (*hikaria_tray_click_cb)(int32_t node_id);
typedef void (*hikaria_notif_action_cb)(int64_t room_id, int32_t action_kind);
typedef void (*hikaria_notif_reply_cb)(int64_t room_id, const char* reply_utf8);
typedef void (*hikaria_notif_auth_cb)(int32_t granted);
typedef void (*hikaria_fullscreen_cb)(int32_t is_fullscreen);
typedef void (*hikaria_theme_cb)(int32_t is_dark);
typedef void (*hikaria_panel_done_cb)(const char* json_utf8);
typedef void (*hikaria_mic_auth_cb)(int32_t granted);

int32_t hikaria_mac_bridge_version(void);
int32_t hikaria_mac_has_bundle_id(void);
void hikaria_mac_free_string(char* ptr);
void hikaria_mac_free_bytes(void* ptr);

void hikaria_mac_activate_app(void);
void hikaria_mac_hide_app(void);
void hikaria_mac_set_dock_badge(const char* label_utf8);
void hikaria_mac_request_user_attention(int32_t critical);

int32_t hikaria_mac_tray_init(hikaria_tray_click_cb callback);
int32_t hikaria_mac_tray_set_icon(
    const uint8_t* png2x,
    int32_t len2x,
    const uint8_t* png3x,
    int32_t len3x,
    const char* tooltip_utf8
);
int32_t hikaria_mac_tray_update_menu(const char* menu_json_utf8);
void hikaria_mac_tray_destroy(void);

int32_t hikaria_mac_notif_init(
    hikaria_notif_action_cb action_cb,
    hikaria_notif_reply_cb reply_cb,
    hikaria_notif_auth_cb auth_cb
);
void hikaria_mac_notif_request_auth(void);
int32_t hikaria_mac_notif_send(
    const char* id_utf8,
    const char* thread_id_utf8,
    int64_t room_id,
    const char* title_utf8,
    const char* body_utf8,
    const char* category_utf8,
    const char* attachments_json_utf8
);
void hikaria_mac_notif_remove_by_id(const char* id_utf8);
void hikaria_mac_notif_remove_by_thread(const char* thread_id_utf8);

int32_t hikaria_mac_window_configure(
    int64_t ns_window_ptr,
    int32_t title_bar_mode,
    int32_t is_dark,
    int32_t follow_system_theme,
    hikaria_fullscreen_cb fullscreen_cb
);
void hikaria_mac_window_perform_zoom(int64_t ns_window_ptr);
void hikaria_mac_window_toggle_fullscreen(int64_t ns_window_ptr);
int32_t hikaria_mac_window_is_fullscreen(int64_t ns_window_ptr);

int32_t hikaria_mac_is_dark_theme(void);
int32_t hikaria_mac_theme_observe(hikaria_theme_cb cb);
void hikaria_mac_theme_unobserve(void);

int32_t hikaria_mac_reveal_in_finder(const char* path_utf8);
int32_t hikaria_mac_clipboard_write_image(
    const uint8_t* gif_bytes,
    int32_t gif_len,
    const uint8_t* png_bytes,
    int32_t png_len
);
int32_t hikaria_mac_clipboard_read_image(
    void** out_ptr,
    int32_t* out_len,
    char* out_mime,
    int32_t out_mime_cap
);
char* hikaria_mac_clipboard_read_files(void);
void hikaria_mac_open_panel_async(
    const char* title_utf8,
    int32_t multi_selection,
    int32_t directories_only,
    const char* extensions_csv_utf8,
    hikaria_panel_done_cb done_cb
);
void hikaria_mac_save_panel_async(
    const char* title_utf8,
    const char* default_name_utf8,
    hikaria_panel_done_cb done_cb
);

int32_t hikaria_mac_mic_auth_status(void);
void hikaria_mac_mic_request_access(hikaria_mic_auth_cb cb);
int32_t hikaria_mac_open_mic_settings(void);

int32_t hikaria_mac_login_item_status(void);
int32_t hikaria_mac_login_item_set(int32_t enabled);

#ifdef __cplusplus
}
#endif

#endif // HIKARIA_MAC_BRIDGE_H
