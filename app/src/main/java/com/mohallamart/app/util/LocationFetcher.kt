package com.mohallamart.app.util

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.location.Geocoder
import android.location.Location
import android.location.LocationManager
import android.net.Uri
import android.provider.Settings
import androidx.activity.result.ActivityResultCaller
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.content.ContextCompat
import androidx.core.location.LocationManagerCompat
import androidx.fragment.app.Fragment
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.lifecycleScope
import com.google.android.gms.location.LocationServices
import com.google.android.gms.location.Priority
import com.google.android.gms.tasks.CancellationTokenSource
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.util.Locale

/**
 * GPS helper (Activity ya Fragment). Class property ki tarah banao (onStart se pehle):
 *   private val loc = LocationFetcher(this)
 *   loc.fetch { geo -> if (geo == null) ... }
 */
class LocationFetcher<T>(private val host: T) where T : ActivityResultCaller, T : LifecycleOwner {

    data class Geo(val lat: Double, val lng: Double, val area: String?, val address: String?)

    private var callback: ((Geo?) -> Unit)? = null

    private val ctx: Context
        get() = when (host) {
            is Fragment -> host.requireContext()
            is Context -> host
            else -> error("LocationFetcher host must be Activity or Fragment")
        }

    private val launcher = host.registerForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { result ->
        if (result.values.any { it }) getLocation() else {
            permissionDeniedDialog()
            finish(null)
        }
    }

    fun fetch(onDone: (Geo?) -> Unit) {
        callback = onDone
        if (hasPermission()) getLocation()
        else launcher.launch(arrayOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION))
    }

    private fun hasPermission() =
        ContextCompat.checkSelfPermission(ctx, Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED ||
            ContextCompat.checkSelfPermission(ctx, Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED

    @SuppressLint("MissingPermission")
    private fun getLocation() {
        val c = ctx
        val lm = c.getSystemService(Context.LOCATION_SERVICE) as LocationManager
        if (!LocationManagerCompat.isLocationEnabled(lm)) {
            gpsOffDialog()
            finish(null)
            return
        }
        host.lifecycleScope.launch {
            val client = LocationServices.getFusedLocationProviderClient(c)
            val cts = CancellationTokenSource()
            var loc: Location? = try {
                withTimeoutOrNull(15_000) {
                    client.getCurrentLocation(Priority.PRIORITY_HIGH_ACCURACY, cts.token).await()
                }
            } catch (e: CancellationException) { throw e } catch (e: Exception) { null }
            cts.cancel()
            if (loc == null) {
                loc = try { client.lastLocation.await() }
                catch (e: CancellationException) { throw e } catch (e: Exception) { null }
            }
            if (loc == null) { finish(null); return@launch }
            val (area, addr) = reverse(c, loc)
            finish(Geo(loc.latitude, loc.longitude, area, addr))
        }
    }

    private suspend fun reverse(c: Context, loc: Location): Pair<String?, String?> =
        withContext(Dispatchers.IO) {
            try {
                if (!Geocoder.isPresent()) return@withContext null to null
                @Suppress("DEPRECATION")
                val a = Geocoder(c, Locale("en", "IN")).getFromLocation(loc.latitude, loc.longitude, 1)?.firstOrNull()
                (a?.subLocality ?: a?.locality) to a?.getAddressLine(0)
            } catch (e: Exception) { null to null }
        }

    private fun finish(g: Geo?) {
        val cb = callback
        callback = null
        cb?.invoke(g)
    }

    private fun permissionDeniedDialog() {
        MaterialAlertDialogBuilder(ctx)
            .setTitle(tr("Location permission needed", "लोकेशन की अनुमति चाहिए"))
            .setMessage(tr("Please allow Location in Settings so we can show shops near you.", "कृपया सेटिंग्स में जाकर लोकेशन की अनुमति दें, तभी आस-पास की दुकानें दिखेंगी।"))
            .setPositiveButton(tr("Settings", "सेटिंग्स")) { _, _ ->
                ctx.startActivity(
                    Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", ctx.packageName, null))
                )
            }
            .setNegativeButton(tr("Later", "बाद में"), null)
            .show()
    }

    private fun gpsOffDialog() {
        MaterialAlertDialogBuilder(ctx)
            .setTitle(tr("GPS is off", "GPS बंद है"))
            .setMessage(tr("Turn on your phone's Location (GPS) and try again.", "फ़ोन की लोकेशन (GPS) चालू करें, फिर दोबारा कोशिश करें।"))
            .setPositiveButton(tr("Turn on GPS", "GPS चालू करें")) { _, _ ->
                ctx.startActivity(Intent(Settings.ACTION_LOCATION_SOURCE_SETTINGS))
            }
            .setNegativeButton(tr("Cancel", "रद्द करें"), null)
            .show()
    }
}
