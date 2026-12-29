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

    fun forget() {
        activeOrigin = null
    }

    fun clear(key: String?) {
        if (activeOrigin?.key == key) activeOrigin = null
    }
}

/** Follows a picture on screen, so that a tap can [start] its flight to the page it opens. */
class HeroCoverSource {
    private var rect = Rect.Zero

    fun placed(bounds: Rect) {
        rect = bounds
    }

    fun start(key: String, artworkModel: Any?, title: String, cornerPx: Float = rect.width / 2f) {
        if (rect.isEmpty || artworkModel == null) {
            // An earlier flight that never landed must not pass for this one.
            HeroCoverFlightBus.state.forget()
            return
        }
        HeroCoverFlightBus.state.start(HeroCoverOrigin(key, artworkModel, rect, cornerPx, title))
    }
}

/** Hands a tapped cover from the page it was on to the page it opens. */
object HeroCoverFlightBus {
    val state = HeroCoverFlightState()
}
