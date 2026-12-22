package org.berrymappemonde.harborspatial

import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import com.pico.spatial.ui.design.PicoTheme
import com.pico.spatial.ui.foundation.dsl.DefaultWindowContainer
import com.pico.spatial.ui.foundation.dsl.SpatialAppScope
import com.pico.spatial.ui.platform.metersToDp
import org.berrymappemonde.harborspatial.data.BundleLoadResult
import org.berrymappemonde.harborspatial.data.LocalBundleLoader
import org.berrymappemonde.harborspatial.spatial.SceneLayout
import org.berrymappemonde.harborspatial.ui.HarborApp
import org.berrymappemonde.harborspatial.underwater.UnderwaterTable

/**
 * Single volumetric container (manifest: style = 2 Volumetric, worldscaletype = 2 Fixed). Its size is computed from
 * token metres and converted at runtime with Float.metersToDp; no dp-per-metre ratio is hard-coded.
 * DefaultWindowContainer is configured from the manifest only (SDK docs); with resizetype = 2 (ContentSize)
 * Modifier.windowConstraints sets the real width, height and depth.
 */
fun mainApp(scope: SpatialAppScope) =
    with(scope) {
        DefaultWindowContainer {
            PicoTheme {
                val context = LocalContext.current
                val size = remember {
                    when (val r = LocalBundleLoader.load(context)) {
                        is BundleLoadResult.Ok -> SceneLayout(r.data.bundle).volumeSizeM()
                        is BundleLoadResult.Failed -> null
                    }
                }
                val m = if (size == null) Modifier else Modifier.windowConstraints(
                    width = size.x.toFloat().metersToDp,
                    height = size.y.toFloat().metersToDp,
                    depth = size.z.toFloat().metersToDp,
                )
                HarborApp(m)
                UnderwaterTable()
            }
        }
    }
