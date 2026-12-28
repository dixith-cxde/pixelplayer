package com.lostf1sh.pixelplayeross.presentation.components.hero

import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.geometry.Rect

/**
 * Where a tapped cover was in the window, so the [CollectionHeroPage] it opens can fly it from
 * there. [title] names the page until its own data is in.
 */
data class HeroCoverOrigin(
    val key: String,
    val artworkModel: Any?,
    val sourceRect: Rect,
    val sourceCornerPx: Float,
    val title: String = "",
)

@Stable
class HeroCoverFlightState {
    var activeOrigin by mutableStateOf<HeroCoverOrigin?>(null)
        private set

    fun start(origin: HeroCoverOrigin) {
        activeOrigin = origin
    }

    fun clear(key: String?) {
        if (activeOrigin?.key == key) activeOrigin = null
    }
}

/** Hands a tapped cover from the page it was on to the page it opens. */
object HeroCoverFlightBus {
    val state = HeroCoverFlightState()
}
