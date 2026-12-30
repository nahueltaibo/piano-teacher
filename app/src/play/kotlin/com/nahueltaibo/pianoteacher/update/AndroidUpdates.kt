package com.nahueltaibo.pianoteacher.update

import android.content.Context
import kotlinx.coroutines.CoroutineScope

/** Google Play updates this build, and doesn't allow an app to update itself. */
@Suppress("UNUSED_PARAMETER")
fun androidUpdater(context: Context, scope: CoroutineScope, onClear: (() -> Unit) -> Unit): Updater? = null
