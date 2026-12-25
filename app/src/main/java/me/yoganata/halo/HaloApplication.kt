package me.yoganata.halo

import android.app.Application
import me.yoganata.halo.di.AppContainer

class HaloApplication : Application() {

    lateinit var container: AppContainer
        private set

    override fun onCreate() {
        super.onCreate()
        // The container is lazy: boot/background processes only create what they touch, and
        // notification channels are created by the bubble or recording service when it starts.
        container = AppContainer(this)
    }
}
