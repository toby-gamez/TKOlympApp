package com.tkolymp.tkolympapp

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Navigation requests that arrive while the app is already running (iOS widget taps via `tkolymp://`).
 * [AppContent] picks up [pending], so a link sent before the UI exists is used once the user is logged in.
 * Android passes its deep link as `initialRoute` instead.
 */
object DeepLinks {
    /** Same allow-list as Android MainActivity: an app route, never an arbitrary URL. */
    private val ROUTE_PATTERN = Regex("^[a-z][A-Za-z0-9_-]{0,40}(/[A-Za-z0-9_-]{1,40}){0,3}(\\?[A-Za-z0-9_=&-]{1,80})?$")

    private val _pending = MutableStateFlow<String?>(null)
    val pending: StateFlow<String?> = _pending.asStateFlow()

    /** Returns false (and ignores the link) when [route] isn't a well-formed app route. */
    fun open(route: String): Boolean {
        if (!ROUTE_PATTERN.matches(route)) return false
        _pending.value = route
        return true
    }

    internal fun consume(): String? = _pending.value.also { _pending.value = null }
}
