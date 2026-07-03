package com.zenithai.rtmusic.analytics

/**
 * Every analytics event name fired anywhere in the app. One object, one place to see the full
 * catalog — grep this file before adding a new instrumentation point to avoid near-duplicate
 * event names. Each constant here is wired into a real call site (ViewModel/screen/Application);
 * none of these are speculative/unused.
 */
object AnalyticsEvent {
    // App lifecycle
    const val APP_OPEN = "app_open"
    const val APP_FOREGROUND = "app_foreground"
    const val APP_BACKGROUND = "app_background"
    const val SESSION_START = "session_start"
    const val KOIN_GRAPH_LOADED = "koin_graph_loaded"

    // Screen views
    const val SCREEN_VIEW_HOME = "screen_view_home"
    const val SCREEN_VIEW_SEARCH = "screen_view_search"
    const val SCREEN_VIEW_LIBRARY = "screen_view_library"
    const val SCREEN_VIEW_ALBUM = "screen_view_album"
    const val SCREEN_VIEW_ARTIST = "screen_view_artist"
    const val SCREEN_VIEW_PLAYLIST = "screen_view_playlist"
    const val SCREEN_VIEW_LOCAL_PLAYLIST = "screen_view_local_playlist"
    const val SCREEN_VIEW_SETTINGS = "screen_view_settings"
    const val SCREEN_VIEW_LOGIN_YOUTUBE = "screen_view_login_youtube"
    const val SCREEN_VIEW_LOGIN_SPOTIFY = "screen_view_login_spotify"
    const val SCREEN_VIEW_LOGIN_DISCORD = "screen_view_login_discord"
    const val SCREEN_VIEW_SPOTIFY_IMPORT = "screen_view_spotify_import"
    const val SCREEN_VIEW_NOW_PLAYING = "screen_view_now_playing"
    const val MINI_PLAYER_EXPAND = "mini_player_expand"
    const val MINI_PLAYER_CLOSE = "mini_player_close"
    const val NOW_PLAYING_CLOSE = "now_playing_close"

    // Playback controls
    const val PLAYBACK_PLAY_PAUSE = "playback_play_pause"
    const val PLAYBACK_NEXT = "playback_next"
    const val PLAYBACK_PREVIOUS = "playback_previous"
    const val PLAYBACK_SEEK = "playback_seek"
    const val PLAYBACK_STOP = "playback_stop"
    const val PLAYBACK_SHUFFLE = "playback_shuffle"
    const val PLAYBACK_REPEAT = "playback_repeat"
    const val PLAYBACK_LOAD_FROM_TRACK = "playback_load_from_track"
    const val PLAYBACK_TOGGLE_LIKE = "playback_toggle_like"
    const val PLAYBACK_SLEEP_TIMER_SET = "playback_sleep_timer_set"
    const val PLAYBACK_SLEEP_TIMER_STOP = "playback_sleep_timer_stop"
    const val PLAYBACK_GET_FORMAT = "playback_get_format"
    const val PLAYBACK_SHUFFLE_PLAYLIST = "playback_shuffle_playlist"
    const val PLAYBACK_FORWARD = "playback_forward"
    const val PLAYBACK_BACKWARD = "playback_backward"
    const val PLAYBACK_UPDATE_VOLUME = "playback_update_volume"
    const val PLAYBACK_SKIP_TO_PREVIOUS = "playback_skip_to_previous"

    // Queue
    const val QUEUE_PLAY_ITEM = "queue_play_item"
    const val QUEUE_REORDER = "queue_reorder"
    const val QUEUE_REMOVE_ITEM = "queue_remove_item"
    const val QUEUE_SET_DATA = "queue_set_data"

    // Search
    const val SEARCH_QUERY_CHANGE = "search_query_change"
    const val SEARCH_SUBMIT = "search_submit"

    // Home
    const val HOME_LOAD = "home_load"
    const val HOME_LOAD_MORE = "home_load_more"
    const val HOME_ALBUM_CLICK = "home_album_click"
    const val HOME_ARTIST_CLICK = "home_artist_click"
    const val HOME_PLAYLIST_CLICK = "home_playlist_click"

    // Library
    const val LIBRARY_REFRESH = "library_refresh"
    const val LIBRARY_CREATE_PLAYLIST = "library_create_playlist"
    const val LIBRARY_DELETE_PLAYLIST = "library_delete_playlist"
    const val LIBRARY_OPEN_LOCAL_PLAYLIST = "library_open_local_playlist"
    const val LIBRARY_OPEN_SETTINGS = "library_open_settings"
    const val LIBRARY_OPEN_SPOTIFY_IMPORT = "library_open_spotify_import"
    const val LIBRARY_GENERATE_AI_PLAYLIST = "library_generate_ai_playlist"
    const val ERROR_LIBRARY_GENERATE_AI_PLAYLIST = "error_library_generate_ai_playlist"

    // Album / Artist / Playlist
    const val ALBUM_LOAD = "album_load"
    const val ARTIST_LOAD = "artist_load"
    const val ARTIST_TOGGLE_FOLLOW = "artist_toggle_follow"
    const val PLAYLIST_LOAD = "playlist_load"
    const val LOCAL_PLAYLIST_LOAD = "local_playlist_load"

    // Deep links
    const val DEEP_LINK_ALBUM = "deep_link_album"
    const val DEEP_LINK_ARTIST = "deep_link_artist"
    const val DEEP_LINK_PLAYLIST = "deep_link_playlist"
    const val DEEP_LINK_NOTIFICATION_TAP = "deep_link_notification_tap"
    const val DEEP_LINK_UNHANDLED = "deep_link_unhandled"

    // Login / auth
    const val LOGIN_YOUTUBE_COOKIE_CAPTURED = "login_youtube_cookie_captured"
    const val LOGIN_SPOTIFY_COOKIE_CAPTURED = "login_spotify_cookie_captured"
    const val LOGIN_DISCORD_TOKEN_VERIFY_START = "login_discord_token_verify_start"
    const val LOGIN_DISCORD_TOKEN_VERIFY_SUCCESS = "login_discord_token_verify_success"
    const val LOGIN_DISCORD_TOKEN_VERIFY_FAILED = "login_discord_token_verify_failed"
    const val SPOTIFY_IMPORT_PUBLIC_PLAYLIST_START = "spotify_import_public_playlist_start"
    const val SPOTIFY_IMPORT_MY_PLAYLIST_START = "spotify_import_my_playlist_start"
    const val SPOTIFY_IMPORT_RESET = "spotify_import_reset"

    // Settings
    const val SETTING_NORMALIZE_VOLUME_CHANGED = "setting_normalize_volume_changed"
    const val SETTING_SKIP_SILENT_CHANGED = "setting_skip_silent_changed"
    const val SETTING_SPONSORBLOCK_CHANGED = "setting_sponsorblock_changed"
    const val SETTING_EXPLICIT_CONTENT_CHANGED = "setting_explicit_content_changed"
    const val SETTING_SAVE_RECENT_CHANGED = "setting_save_recent_changed"
    const val SETTING_LOCAL_TRACKING_CHANGED = "setting_local_tracking_changed"
    const val SETTING_WATCH_VIDEO_CHANGED = "setting_watch_video_changed"
    const val SETTING_BLUR_BACKGROUND_CHANGED = "setting_blur_background_changed"
    const val SETTING_CROSSFADE_DURATION_CHANGED = "setting_crossfade_duration_changed"
    const val SETTING_MAX_CACHE_SIZE_CHANGED = "setting_max_cache_size_changed"
    const val SETTING_AI_PROVIDER_CHANGED = "setting_ai_provider_changed"
    const val SETTING_AI_API_KEY_SET = "setting_ai_api_key_set"
    const val SETTING_DISCORD_RPC_CHANGED = "setting_discord_rpc_changed"
    const val SETTING_DISCORD_TOKEN_SET = "setting_discord_token_set"
    const val SETTING_CLEAR_SPOTIFY_LOGIN = "setting_clear_spotify_login"
    const val SETTING_CLEAR_CACHE = "setting_clear_cache"

    // Widget
    const val WIDGET_OPEN_APP = "widget_open_app"
    const val WIDGET_PLAY_PAUSE = "widget_play_pause"
    const val WIDGET_NEXT = "widget_next"
    const val WIDGET_PREVIOUS = "widget_previous"
    const val WIDGET_UPDATE_PUSHED = "widget_update_pushed"

    // Notifications
    const val NOTIFICATION_ARTIST_RELEASE_SHOWN = "notification_artist_release_shown"
    const val NOTIFICATION_PERMISSION_GRANTED = "notification_permission_granted"
    const val NOTIFICATION_PERMISSION_DENIED = "notification_permission_denied"
    const val NOTIFY_WORK_RUN = "notify_work_run"
    const val NOTIFY_WORK_RELEASES_FOUND = "notify_work_releases_found"

    // Backup
    const val BACKUP_STARTED = "backup_started"
    const val BACKUP_COMPLETED = "backup_completed"
    const val BACKUP_FAILED = "backup_failed"
    const val BACKUP_SETTING_ENABLED_CHANGED = "backup_setting_enabled_changed"

    // Wear OS
    const val WEAR_BRIDGE_STATE_PUSHED = "wear_bridge_state_pushed"
    const val WEAR_BRIDGE_PUSH_FAILED = "wear_bridge_push_failed"
    const val WEAR_COMMAND_TOGGLE_RECEIVED = "wear_command_toggle_received"
    const val WEAR_COMMAND_NEXT_RECEIVED = "wear_command_next_received"
    const val WEAR_COMMAND_PREV_RECEIVED = "wear_command_prev_received"
    const val WEAR_COMMAND_SEEK_RECEIVED = "wear_command_seek_received"
    const val WEAR_APP_LAUNCHED = "wear_app_launched"
    const val WEAR_TOGGLE_PLAY_PAUSE_TAP = "wear_toggle_play_pause_tap"
    const val WEAR_NEXT_TAP = "wear_next_tap"
    const val WEAR_PREVIOUS_TAP = "wear_previous_tap"
    const val WEAR_STATE_RECEIVED = "wear_state_received"
    const val WEAR_COMMAND_SEND_FAILED = "wear_command_send_failed"

    // Android Auto
    const val AUTO_CONNECTED = "auto_connected"
    const val AUTO_DISCONNECTED = "auto_disconnected"

    // Errors
    const val ERROR_PLAYER = "error_player"
    const val ERROR_LOAD_ALBUM = "error_load_album"
    const val ERROR_LOAD_ARTIST = "error_load_artist"
    const val ERROR_LOAD_PLAYLIST = "error_load_playlist"
    const val ERROR_LOAD_LOCAL_PLAYLIST = "error_load_local_playlist"
    const val ERROR_SEARCH = "error_search"
    const val ERROR_HOME_LOAD = "error_home_load"
    const val ERROR_SPOTIFY_IMPORT = "error_spotify_import"
    const val ERROR_DISCORD_LOGIN = "error_discord_login"
    const val ERROR_CREATE_PLAYLIST = "error_create_playlist"
}
