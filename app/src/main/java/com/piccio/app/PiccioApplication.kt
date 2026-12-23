package com.piccio.app

import android.app.Application
import androidx.lifecycle.DefaultLifecycleObserver
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.ProcessLifecycleOwner
import com.piccio.app.core.di.AppContainer

class PiccioApplication : Application() {

    lateinit var container: AppContainer
        private set

    override fun onCreate() {
        super.onCreate()
        container = AppContainer(this)

        ProcessLifecycleOwner.get().lifecycle.addObserver(
            object : DefaultLifecycleObserver {
                override fun onStart(owner: LifecycleOwner) {
                    container.onAppForegroundChanged(true)
                }

                override fun onStop(owner: LifecycleOwner) {
                    container.onAppForegroundChanged(false)
                }
            },
        )
    }
}
