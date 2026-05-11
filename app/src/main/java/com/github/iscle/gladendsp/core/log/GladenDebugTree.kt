package com.github.iscle.gladendsp.core.log

import timber.log.Timber

class GladenDebugTree : Timber.DebugTree() {

    override fun createStackElementTag(element: StackTraceElement): String {
        val cls = element.className.substringAfterLast('.').substringBefore('$')
        return "GladenDSP/$cls"
    }
}
