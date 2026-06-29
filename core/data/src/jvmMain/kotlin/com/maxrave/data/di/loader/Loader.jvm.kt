package com.maxrave.data.di.loader

actual fun loadMediaService() {
    com.simpmusic.media_jvm.di.loadVlcModule()
}
