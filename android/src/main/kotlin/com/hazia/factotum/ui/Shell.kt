package com.hazia.factotum.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag

/**
 * The bar's destinations in SPEC:R191's order: Today · Calendar · Hub · Pages · the fifth slot, which
 * is Check-in until Edit home pins it to another screen. Placeholders: what each holds, the icons (R209)
 * and the final look (R192) come with track B's approved screens.
 */
enum class Destination(val label: String) {
    TODAY("Today"),
    CALENDAR("Calendar"),
    HUB("Hub"),
    PAGES("Pages"),
    CHECK_IN("Check-in"),
}

/** The bar as it reads on a fresh install (SPEC:R191). */
val barOnFreshInstall: List<Destination> = Destination.entries

/**
 * The app's one scaffold: the bar at the foot and the chosen destination above it. Every
 * destination is a placeholder until its screen is approved.
 */
@Composable
fun Shell(
    bar: List<Destination> = barOnFreshInstall,
    content: @Composable (Destination, Modifier) -> Unit = { d, m -> Placeholder(d, m) },
) {
    var current by rememberSaveable { mutableStateOf(Destination.TODAY) }
    Scaffold(
        bottomBar = {
            NavigationBar(Modifier.testTag("bar")) {
                bar.forEach { d ->
                    NavigationBarItem(
                        selected = d == current,
                        onClick = { current = d },
                        // No icons yet (R209): the initial stands in.
                        icon = { Text(d.label.take(1)) },
                        label = { Text(d.label) },
                        modifier = Modifier.testTag("bar:${d.name}"),
                    )
                }
            }
        },
    ) { padding ->
        content(current, Modifier.padding(padding).fillMaxSize())
    }
}

@Composable
private fun Placeholder(destination: Destination, modifier: Modifier) {
    Box(modifier.testTag("screen:${destination.name}"), contentAlignment = Alignment.Center) {
        Text(destination.label, style = MaterialTheme.typography.headlineSmall)
    }
}
