package com.github.iscle.gladendsp.core.log

import android.util.Log
import timber.log.Timber

class GladenReleaseTree : Timber.Tree() {

    override fun isLoggable(tag: String?, priority: Int): Boolean =
        priority >= Log.INFO

    override fun log(priority: Int, tag: String?, message: String, t: Throwable?) {
        Log.println(priority, tag ?: "GladenDSP", message)
        if (t != null) Log.println(priority, tag ?: "GladenDSP", Log.getStackTraceString(t))
    }
}
