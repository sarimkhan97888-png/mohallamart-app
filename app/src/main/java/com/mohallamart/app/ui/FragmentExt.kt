package com.mohallamart.app.ui

import androidx.fragment.app.Fragment
import com.mohallamart.app.data.userMessage
import com.mohallamart.app.util.errorDialog

/** Fragment se API error dikhao (401 par activity login par bhej deti hai). */
fun Fragment.fail(e: Throwable) {
    val a = activity
    if (a is BaseActivity) a.fail(e) else context?.errorDialog(e.userMessage())
}
