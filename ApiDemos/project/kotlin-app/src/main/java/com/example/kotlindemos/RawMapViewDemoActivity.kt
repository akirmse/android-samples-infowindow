// Copyright 2020 Google LLC
//
// Licensed under the Apache License, Version 2.0 (the "License");
// you may not use this file except in compliance with the License.
// You may obtain a copy of the License at
//
//      http://www.apache.org/licenses/LICENSE-2.0
//
// Unless required by applicable law or agreed to in writing, software
// distributed under the License is distributed on an "AS IS" BASIS,
// WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
// See the License for the specific language governing permissions and
// limitations under the License.
package com.example.kotlindemos

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Typeface
import android.os.Bundle
import android.util.Log
import android.view.View
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import com.example.common_ui.R
import com.google.android.gms.maps.CameraUpdateFactory
import com.google.android.gms.maps.GoogleMap
import com.google.android.gms.maps.MapView
import com.google.android.gms.maps.OnMapReadyCallback
import com.google.android.gms.maps.model.BitmapDescriptorFactory
import com.google.android.gms.maps.model.LatLng
import com.google.android.gms.maps.model.Marker
import com.google.android.gms.maps.model.MarkerOptions
import com.google.android.gms.maps.model.PolylineOptions

/**
 * This shows how to create a simple activity with a raw MapView and add a marker to it. This
 * requires forwarding all the important lifecycle methods onto MapView.
 */
class RawMapViewDemoActivity :
    SamplesBaseActivity(),
    OnMapReadyCallback {
    private lateinit var mapView: MapView
    private var placeholderMarker: Marker? = null
    private var showInfoWindowOnIdle = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.raw_mapview_demo)

        // *** IMPORTANT ***
        // MapView requires that the Bundle you pass contain _ONLY_ MapView SDK
        // objects or sub-Bundles.
        val mapViewBundle = savedInstanceState?.getBundle(MAPVIEW_BUNDLE_KEY)
        mapView = findViewById(R.id.map)
        mapView.onCreate(mapViewBundle)
        mapView.getMapAsync(this)
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        val mapViewBundle = outState.getBundle(MAPVIEW_BUNDLE_KEY) ?: Bundle().also {
            outState.putBundle(MAPVIEW_BUNDLE_KEY, it)
        }
        mapView.onSaveInstanceState(mapViewBundle)
    }

    override fun onResume() {
        super.onResume()
        mapView.onResume()
    }

    override fun onStart() {
        super.onStart()
        mapView.onStart()
    }

    override fun onStop() {
        super.onStop()
        mapView.onStop()
    }

    // Reproduction for https://issuetracker.google.com/issues/592278533
    //
    // Tap one of the polylines near the bottom of the screen.  A marker with a 1x1 transparent
    // icon is added on the polyline, the camera animates to it, and at camera idle
    // showInfoWindow() is called.  Expected: a white info window appears above the screen
    // center.  Actual (often, for the first tap after the activity is created): nothing is
    // drawn, although isInfoWindowShown() is true and tapping where the window should be
    // fires OnInfoWindowClickListener (a toast says so).
    override fun onMapReady(map: GoogleMap) {
        map.uiSettings.isMapToolbarEnabled = false
        map.moveCamera(CameraUpdateFactory.newLatLngZoom(LatLng(37.46, -122.265), 10.2f))

        // About 50 markers with custom bitmap icons
        val icons = listOf(Color.rgb(140, 30, 10), Color.rgb(220, 70, 20), Color.rgb(60, 140, 20))
            .map { BitmapDescriptorFactory.fromBitmap(circleBitmap(it)) }
        for (i in 0 until 50) {
            val position = LatLng(37.33 + 0.20 * ((i * 37) % 50) / 50.0, -122.45 + 0.40 * ((i * 17) % 50) / 50.0)
            map.addMarker(MarkerOptions().position(position).icon(icons[i % icons.size]).anchor(0.5f, 0.5f))
        }

        // A few clickable polylines, south of the initial camera target
        for (i in 0 until 3) {
            val west = -122.33 + 0.06 * i
            map.addPolyline(
                PolylineOptions()
                    .add(LatLng(37.23, west), LatLng(37.20, west + 0.03), LatLng(37.17, west), LatLng(37.14, west + 0.03))
                    .color(listOf(Color.RED, Color.BLUE, Color.MAGENTA)[i])
                    .width(12f)
                    .clickable(true),
            )
        }

        map.setInfoWindowAdapter(object : GoogleMap.InfoWindowAdapter {
            override fun getInfoWindow(marker: Marker): View? {
                if (marker != placeholderMarker) return null
                Log.e(TAG, "getInfoWindow for ${marker.id}")
                return createInfoView()
            }

            override fun getInfoContents(marker: Marker): View? = null
        })

        map.setOnInfoWindowClickListener { marker ->
            Log.e(TAG, "info window clicked for ${marker.id}")
            Toast.makeText(this, "Info window clicked", Toast.LENGTH_SHORT).show()
        }

        map.setOnPolylineClickListener { polyline ->
            Log.e(TAG, "polyline clicked")
            placeholderMarker?.remove()
            val position = polyline.points[1]
            val transparentPixel = Bitmap.createBitmap(1, 1, Bitmap.Config.ARGB_8888)
            placeholderMarker = map.addMarker(
                MarkerOptions()
                    .position(position)
                    .anchor(0.5f, 0.5f)
                    .icon(BitmapDescriptorFactory.fromBitmap(transparentPixel)),
            )
            showInfoWindowOnIdle = true
            map.animateCamera(CameraUpdateFactory.newLatLng(position), 300, null)
        }

        map.setOnCameraIdleListener {
            if (showInfoWindowOnIdle) {
                showInfoWindowOnIdle = false
                placeholderMarker?.let { marker ->
                    marker.showInfoWindow()
                    Log.e(TAG, "showInfoWindow for ${marker.id}, isInfoWindowShown=${marker.isInfoWindowShown}")
                }
            }
        }
    }

    private fun circleBitmap(color: Int): Bitmap {
        val size = (20 * resources.displayMetrics.density).toInt()
        val bitmap = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply { this.color = color }
        Canvas(bitmap).drawCircle(size / 2f, size / 2f, size / 2f, paint)
        return bitmap
    }

    // A new view for every info window, about 550x420 px on a 420 dpi screen
    private fun createInfoView(): View {
        val padding = (8 * resources.displayMetrics.density).toInt()
        val layout = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(Color.WHITE)
            setPadding(padding, padding, padding, padding)
        }
        val lines = listOf(
            "Chalk Mountain 11/30/25" to true,
            "192m          Nov 30, 2025" to false,
            "Completed" to true,
            "1.4 km          +104m / -1m" to false,
            "Remaining" to true,
            "15.9 km       +836m / -587m" to false,
        )
        for ((text, bold) in lines) {
            layout.addView(
                TextView(this).apply {
                    this.text = text
                    textSize = 16f
                    setTextColor(Color.BLACK)
                    if (bold) setTypeface(typeface, Typeface.BOLD)
                },
            )
        }
        return layout
    }

    override fun onPause() {
        mapView.onPause()
        super.onPause()
    }

    override fun onDestroy() {
        mapView.onDestroy()
        super.onDestroy()
    }

    override fun onLowMemory() {
        super.onLowMemory()
        mapView.onLowMemory()
    }

    companion object {
        private const val MAPVIEW_BUNDLE_KEY = "MapViewBundleKey"
        private const val TAG = "InfoWindowRepro"
    }
}
