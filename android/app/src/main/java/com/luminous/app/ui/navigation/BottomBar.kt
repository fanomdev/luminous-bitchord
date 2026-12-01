package com.luminous.app.ui.navigation

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Explore
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.LibraryMusic
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.graphics.vector.ImageVector
import com.luminous.app.ui.theme.AppGlass

data class Destination(val key: String, val label: String, val icon: ImageVector)

val DESTINATIONS = listOf(
    Destination("home", "Home", Icons.Rounded.Home),
    Destination("explore", "Explore", Icons.Rounded.Explore),
    Destination("library", "Library", Icons.Rounded.LibraryMusic),
    Destination("search", "Search", Icons.Rounded.Search),
)

@Composable
fun LuminousBottomBar(current: String, onSelect: (String) -> Unit) {
    val density = LocalDensity.current
    var widthPx by remember { mutableIntStateOf(0) }
    val itemWidth: Dp = if (widthPx > 0) with(density) { (widthPx / DESTINATIONS.size).toDp() } else 0.dp
    val index = DESTINATIONS.indexOfFirst { it.key == current }.coerceAtLeast(0)

    // One calm spring for the active pill. No drag gesture, no icon scaling.
    val pillX by animateDpAsState(
        targetValue = itemWidth * index,
        animationSpec = spring(dampingRatio = 0.85f, stiffness = 320f),
        label = "dockPill",
    )

    Box(
        Modifier
            .fillMaxWidth()
            .padding(horizontal = 22.dp, vertical = 12.dp)
            .onSizeChanged { widthPx = it.width },
    ) {
        AppGlass(corner = 28.dp, modifier = Modifier.fillMaxWidth()) {
            Box(Modifier.fillMaxWidth().padding(vertical = 10.dp, horizontal = 6.dp)) {
                if (itemWidth > 0.dp) {
                    Box(
                        Modifier
                            .offset(x = pillX)
                            .width(itemWidth)
                            .height(50.dp)
                            .clip(RoundedCornerShape(20.dp)),
                    ) {
                        AppGlass(corner = 20.dp, modifier = Modifier.fillMaxWidth().height(50.dp)) {
                            Box(
                                Modifier.fillMaxWidth().height(50.dp).background(
                                    Brush.horizontalGradient(
                                        listOf(
                                            MaterialTheme.colorScheme.primary.copy(alpha = 0.30f),
                                            MaterialTheme.colorScheme.primary.copy(alpha = 0.08f),
                                        ),
                                    ),
                                ),
                            )
                        }
                    }
                }
                Row(Modifier.fillMaxWidth()) {
                    DESTINATIONS.forEachIndexed { i, dest ->
                        val selected = i == index
                        val color by animateColorAsState(
                            targetValue = if (selected) MaterialTheme.colorScheme.primary
                            else MaterialTheme.colorScheme.onSurfaceVariant,
                            label = "navColor",
                        )
                        Column(
                            modifier = Modifier
                                .weight(1f)
                                .clip(RoundedCornerShape(18.dp))
                                .clickable { onSelect(dest.key) }
                                .padding(vertical = 6.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                        ) {
                            Icon(dest.icon, contentDescription = dest.label, tint = color, modifier = Modifier.size(22.dp))
                            Spacer(Modifier.height(3.dp))
                            Text(dest.label, style = MaterialTheme.typography.labelMedium, color = color)
                        }
                    }
                }
            }
        }
    }
}
