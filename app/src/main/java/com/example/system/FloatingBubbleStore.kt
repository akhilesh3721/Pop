package com.example.system

import com.example.model.ActivePoppedApp
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

/**
 * In-process reactive store of currently active popped apps so both the FloatingBubbleService
 * and PopFrame's UI screens stay synchronized in real time.
 */
object FloatingBubbleStore {
    private const val MAX_ACTIVE_BUBBLES = 6

    private val _activeApps = MutableStateFlow<List<ActivePoppedApp>>(emptyList())
    val activeApps: StateFlow<List<ActivePoppedApp>> = _activeApps.asStateFlow()

    fun addOrPromote(app: ActivePoppedApp) {
        _activeApps.update { current ->
            val filtered = current.filterNot { it.packageName == app.packageName }
            (listOf(app) + filtered).take(MAX_ACTIVE_BUBBLES)
        }
    }

    fun remove(packageName: String) {
        _activeApps.update { current ->
            current.filterNot { it.packageName == packageName }
        }
    }

    fun clear() {
        _activeApps.value = emptyList()
    }
}
