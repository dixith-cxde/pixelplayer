package com.lostf1sh.pixelplayeross.presentation.youtube

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.lostf1sh.pixelplayeross.presentation.components.ShimmerBox
import com.lostf1sh.pixelplayeross.presentation.utils.getSegmentedItemShape

// Placeholders shaped like what is loading, so nothing jumps when it arrives.

@Composable
private fun TextLine(width: Dp, height: Dp = 14.dp) {
    ShimmerBox(Modifier.width(width).height(height).clip(RoundedCornerShape(50)))
}

@Composable
private fun RowSkeleton(shape: Shape, artShape: Shape) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(14.dp),
        modifier = Modifier
            .fillMaxWidth()
            .clip(shape)
            .background(MaterialTheme.colorScheme.surfaceContainerLow)
            .padding(12.dp),
    ) {
        ShimmerBox(Modifier.size(52.dp).clip(artShape))
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            TextLine(150.dp)
            TextLine(90.dp, 11.dp)
        }
    }
}

/** A group of songs that is still loading. */
@Composable
internal fun SongRowsSkeleton(count: Int, modifier: Modifier = Modifier) {
    Column(verticalArrangement = Arrangement.spacedBy(4.dp), modifier = modifier.clearAndSetSemantics {}) {
        repeat(count) { RowSkeleton(getSegmentedItemShape(it, count), RoundedCornerShape(12.dp)) }
    }
}

/** Search results that are still loading: the artist, then songs. */
@Composable
fun SearchSkeleton(modifier: Modifier = Modifier) {
    Column(modifier = modifier.fillMaxWidth().clearAndSetSemantics {}) {
        Box(Modifier.padding(start = 4.dp, top = 18.dp, bottom = 12.dp)) { TextLine(72.dp) }
        RowSkeleton(RoundedCornerShape(26.dp), CircleShape)
        Box(Modifier.padding(start = 4.dp, top = 30.dp, bottom = 12.dp)) { TextLine(64.dp) }
        SongRowsSkeleton(count = 5)
    }
}

/** An album, playlist or artist page that is still loading. */
@Composable
internal fun DetailSkeleton(circular: Boolean) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier.fillMaxWidth().padding(16.dp).clearAndSetSemantics {},
    ) {
        ShimmerBox(Modifier.size(220.dp).clip(if (circular) CircleShape else RoundedCornerShape(28.dp)))
        Box(Modifier.padding(top = 20.dp, bottom = 20.dp)) { TextLine(180.dp, 22.dp) }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(bottom = 16.dp)) {
            repeat(3) { ShimmerBox(Modifier.weight(1f).height(40.dp).clip(CircleShape)) }
        }
        SongRowsSkeleton(count = 4)
    }
}

/** Quick picks on the home screen while the first ones load. */
@Composable
internal fun HomeFeedSkeleton() {
    Column(modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp).clipToBounds().clearAndSetSemantics {}) {
        Box(Modifier.padding(start = 20.dp, top = 14.dp, bottom = 18.dp)) { TextLine(120.dp, 20.dp) }
        Row(
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            modifier = Modifier.wrapContentWidth(Alignment.Start, unbounded = true).padding(start = 16.dp),
        ) {
            repeat(4) {
                Column(
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier
                        .clip(RoundedCornerShape(18.dp))
                        .background(MaterialTheme.colorScheme.surfaceContainerLow)
                        .padding(8.dp),
                ) {
                    ShimmerBox(Modifier.size(120.dp).clip(RoundedCornerShape(12.dp)))
                    TextLine(96.dp)
                    TextLine(64.dp, 11.dp)
                }
            }
        }
    }
}
