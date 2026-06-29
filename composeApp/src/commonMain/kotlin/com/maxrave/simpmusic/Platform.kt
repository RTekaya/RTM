package com.maxrave.simpmusic

enum class Platform {
    Android,
    Desktop,
    iOS,
}

expect fun getPlatform(): Platform
