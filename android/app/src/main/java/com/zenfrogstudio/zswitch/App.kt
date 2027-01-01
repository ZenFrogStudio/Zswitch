package com.zenfrogstudio.zswitch

import android.app.Application
import android.content.Context
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob

const val CLAUDE = "com.anthropic.claude"

class App : Application() {
    /** For what has to outlive a screen: opening a project closes ours. */
    val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    val store by lazy { Store(this) }
    val ears by lazy { Ears(this) }
    val line by lazy { Line(this) { watch.ignoreForNow() } }
    val watch by lazy { Watch(this) }
    val speaker by lazy { Speaker(this, line) }
}

val Context.app get() = applicationContext as App
