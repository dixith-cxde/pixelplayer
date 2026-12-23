package com.lostf1sh.pixelplayeross.presentation.navigation

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.rememberUpdatedState
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.asSharedFlow

/**
 * Tapping the bottom bar (or rail) tab that is already open, on that tab's own screen. Screens
 * listen with [OnTabReselected] and scroll their list back to the top, as most apps do.
 */
object TabReselect {
    private val _events = MutableSharedFlow<String>(extraBufferCapacity = 1)
    val events: SharedFlow<String> = _events.asSharedFlow()

    fun emit(route: String) {
        _events.tryEmit(route)
    }
}

/** Runs [onReselect] each time the tab for [route] is tapped while its screen is open. */
@Composable
fun OnTabReselected(route: String, onReselect: suspend () -> Unit) {
    val latest = rememberUpdatedState(onReselect)
    LaunchedEffect(route) {
        TabReselect.events.collect { if (it == route) latest.value() }
    }
}
