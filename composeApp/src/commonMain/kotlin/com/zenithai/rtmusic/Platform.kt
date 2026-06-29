package com.zenithai.rtmusic

enum class Platform {
    Android,
    Desktop,
    iOS,
}

expect fun getPlatform(): Platform
