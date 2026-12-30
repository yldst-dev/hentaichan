import os

app_path = defines.get("app", "desktopApp/build/compose/binaries/main-release/app/HentaiChan.app")
app_name = os.path.basename(app_path)
bg_path = defines.get("background", "packaging/macos/dmg_background.png")
icon_path = defines.get("icon", "desktopApp/src/main/resources/icon.icns")

format = "UDZO"
compression_level = 9
size = None

files = [app_path]
symlinks = {"Applications": "/Applications"}

icon = icon_path

background = bg_path
show_status_bar = False
show_tab_view = False
show_toolbar = False
show_pathbar = False
show_sidebar = False
sidebar_width = 180

window_rect = ((180, 120), (660, 420))
default_view = "icon-view"
show_icon_preview = False
include_icon_view_settings = "auto"
include_list_view_settings = "auto"
arrange_by = None
grid_offset = (0, 0)
grid_spacing = 100
scroll_position = (0, 0)
label_pos = "bottom"
text_size = 13
icon_size = 112

icon_locations = {
    app_name: (175, 212),
    "Applications": (485, 212),
}
