package com.mohallamart.app.util

import android.content.Context
import android.content.pm.ApplicationInfo
import android.os.Debug
import com.mohallamart.app.BuildConfig

/** Halka tamper check (release build me): debuggable ya debugger laga hua ho to app chalne se mana. */
object Integrity {
    fun isTampered(ctx: Context): Boolean {
        if (BuildConfig.DEBUG) return false
        val debuggable = (ctx.applicationInfo.flags and ApplicationInfo.FLAG_DEBUGGABLE) != 0
        return debuggable || Debug.isDebuggerConnected() || Debug.waitingForDebugger()
    }
}
