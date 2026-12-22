package org.berrymappemonde.harborspatial.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import org.berrymappemonde.harborspatial.R
import androidx.compose.ui.unit.dp
import org.berrymappemonde.harborspatial.data.BundleLoadResult
import org.berrymappemonde.harborspatial.data.LocalBundleLoader
import org.berrymappemonde.harborspatial.spatial.ChartTableScene
import org.berrymappemonde.harborspatial.ui.theme.HText
import org.berrymappemonde.harborspatial.ui.theme.Harbor

@Composable
fun SafetyBanner(spatial: Boolean = false) {
    val style = if (spatial) Harbor.type.title.copy(size = 28f, lineHeight = 36f) else Harbor.type.body
    Box(
        Modifier.widthIn(max = 1180.dp).background(Color(0xFF201A05), RoundedCornerShape(10.dp))
            .border(2.dp, Harbor.amber, RoundedCornerShape(10.dp))
            .padding(horizontal = 18.dp, vertical = 10.dp),
    ) {
        HText(stringResource(R.string.safety_notice), style, Color(0xFFFDE68A))
    }
}

@Composable
fun BundleErrorScreen(message: String, modifier: Modifier = Modifier) {
    Box(modifier, contentAlignment = Alignment.Center) {
        Column(Modifier.widthIn(max = 640.dp).background(Harbor.panel, RoundedCornerShape(14.dp)).padding(32.dp)) {
            SafetyBanner()
            HText("Bundle could not be loaded", Harbor.type.panelTitle, Harbor.fg)
            HText(message, Harbor.type.body, Harbor.fg2)
            HText("The app only reads the bundled assets/harbor_spatial_bundle.json (schema bm-harbor-spatial/bundle@1). Run python3 scripts/sync_shared.py and rebuild.", Harbor.type.meta, Harbor.fg3)
        }
    }
}

/** Loads the offline bundle once; shows the scene or the error screen. */
@Composable
fun HarborApp(modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val result = remember { LocalBundleLoader.load(context) }
    when (result) {
        is BundleLoadResult.Ok -> ChartTableScene(result.data, modifier)
        is BundleLoadResult.Failed -> BundleErrorScreen(result.message, modifier)
    }
}
