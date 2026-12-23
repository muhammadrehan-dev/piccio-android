package com.piccio.app.core.config

object AppConfig {
    const val APP_NAME = "Piccio"
    const val PLATFORM = "android"

    const val REST_BASE_URL = "https://piccio.muhammadrehan-dev.me/api/v1"
    const val WS_BASE_URL = "wss://piccio.muhammadrehan-dev.me/ws"
    const val DEFAULT_LIVEKIT_URL = "wss://piccio.muhammadrehan-dev.me"
    const val HEALTH_URL = "https://piccio.muhammadrehan-dev.me/health"

    const val INITIAL_OPK_BATCH_SIZE = 100
    const val MIN_OPK_THRESHOLD = 20
    const val REPLENISH_OPK_BATCH_SIZE = 80
    const val MAX_MEDIA_UPLOAD_BYTES = 25 * 1024 * 1024 // 25 MB

    const val WS_PING_INTERVAL_MS = 8_000L
    const val WS_PONG_TIMEOUT_MS = 5_000L
    const val WS_RECONNECT_BASE_MS = 1_000L
    const val WS_RECONNECT_MAX_MS = 15_000L
    const val TYPING_STOP_DEBOUNCE_MS = 3_000L
    const val REMOTE_TYPING_TIMEOUT_MS = 5_000L
}
