package com.github.iscle.gladendsp

import android.app.Application
import com.github.iscle.gladendsp.core.log.GladenDebugTree
import com.github.iscle.gladendsp.core.log.GladenReleaseTree
import com.github.iscle.gladendsp.data.transport.UsbAutoConnect
import dagger.hilt.android.HiltAndroidApp
import timber.log.Timber
import javax.inject.Inject

@HiltAndroidApp
class GladenDspApp : Application() {

    @Inject lateinit var usbAutoConnect: UsbAutoConnect

    override fun onCreate() {
        super.onCreate()
        if (BuildConfig.DEBUG) {
            Timber.plant(GladenDebugTree())
        } else {
            Timber.plant(GladenReleaseTree())
        }
        Timber.tag(TAG).i("Gladen DSP started (debug=%s)", BuildConfig.DEBUG)
        usbAutoConnect.start()
    }

    companion object {
        private const val TAG = "GladenDspApp"
    }
}
