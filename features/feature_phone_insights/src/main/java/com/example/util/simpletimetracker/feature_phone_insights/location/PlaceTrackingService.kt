package com.example.util.simpletimetracker.feature_phone_insights.location

import android.annotation.SuppressLint
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.location.Location
import android.location.LocationListener
import android.location.LocationManager
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.os.Build
import android.os.Bundle
import android.os.IBinder
import android.os.Looper
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import com.example.util.simpletimetracker.feature_phone_insights.R
import com.example.util.simpletimetracker.feature_phone_insights.collector.StepRecorder
import com.example.util.simpletimetracker.feature_phone_insights.data.InsightsGraph
import com.example.util.simpletimetracker.feature_phone_insights.data.InsightsPrefs
import com.example.util.simpletimetracker.feature_phone_insights.data.LocationFixEntity
import com.example.util.simpletimetracker.feature_phone_insights.domain.Geo
import com.example.util.simpletimetracker.feature_phone_insights.domain.FeatureFlag
import com.example.util.simpletimetracker.feature_phone_insights.permissions.PermissionChecker
import com.example.util.simpletimetracker.feature_phone_insights.permissions.PermissionItem
import com.example.util.simpletimetracker.feature_phone_insights.ui.PhoneInsightsActivity
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch

/**
 * Foreground service (type location) that saves a position about every 15 minutes (low-power network + passive fixes),
 * a little faster (3 min) only while you are moving. A persistent notification is always shown.
 * Play build: Google's fused provider at balanced / low power. F-Droid build: the platform LocationManager.
 */
class PlaceTrackingService : Service() {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private lateinit var locationManager: LocationManager
    private var fastMode = false
    private var fastModeUntilMs = 0L
    private var lastSaved: Location? = null

    private val listener = object : LocationListener {
        override fun onLocationChanged(location: Location) = handleLocation(location)

        override fun onLocationChanged(locations: MutableList<Location>) {
            locations.forEach(::handleLocation)
        }

        @Deprecated("Deprecated in Java")
        override fun onStatusChanged(provider: String?, status: Int, extras: Bundle?) = Unit

        override fun onProviderEnabled(provider: String) = Unit

        override fun onProviderDisabled(provider: String) = Unit
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val prefs = InsightsPrefs.get(this)
        // startForegroundService() requires startForeground() even when we stop right away.
        if (!enterForeground()) return START_NOT_STICKY
        if (intent?.action == ACTION_STOP) {
            prefs.placesEnabled = false
            stopForegroundAndSelf()
            return START_NOT_STICKY
        }
        val granted = PermissionChecker(this).isGranted(PermissionItem.LOCATION)
        if (!granted || !prefs.hasConsent || prefs.isPaused || !prefs.gate.isEnabled(FeatureFlag.PLACES)) {
            stopForegroundAndSelf()
            return START_NOT_STICKY
        }
        locationManager = getSystemService(Context.LOCATION_SERVICE) as LocationManager
        requestUpdates(fast = false)
        running = true
        startBlocked = false
        PlacesResumeNotification.cancel(this)
        return START_STICKY
    }

    private fun stopForegroundAndSelf() {
        stopForeground(true)
        stopSelf()
    }

    /** Returns false (and stops the service) if Android refuses a location foreground service. */
    private fun enterForeground(): Boolean {
        val manager = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            manager.createNotificationChannel(
                NotificationChannel(CHANNEL_ID, "Tracking status", NotificationManager.IMPORTANCE_LOW),
            )
        }
        val notification = buildNotification()
        return try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                startForeground(NOTIFICATION_ID, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_LOCATION)
            } else {
                startForeground(NOTIFICATION_ID, notification)
            }
            InsightsPrefs.get(this).gate.recordSuccess(FeatureFlag.PLACES)
            true
        } catch (e: SecurityException) {
            // Missing permission: an OS policy refusal, not a fault in the feature. Do not count it.
            stopSelf()
            false
        } catch (e: IllegalStateException) {
            // ForegroundServiceStartNotAllowedException and background-start limits land here. Also not a fault.
            stopSelf()
            false
        }
    }

    private fun buildNotification(): Notification {
        val open = Intent(this, PhoneInsightsActivity::class.java)
        val flags = PendingIntent.FLAG_UPDATE_CURRENT or
            (if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) PendingIntent.FLAG_IMMUTABLE else 0)
        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_location_on_24px)
            .setContentTitle(getString(R.string.pi_app_name) + " is tracking your places")
            .setContentText("Location is saved only on this phone. Tap to open.")
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setCategory(NotificationCompat.CATEGORY_SERVICE)
            .addAction(0, "Turn off", PendingIntent.getService(this, 1, stopIntent(this), flags))
            .setContentIntent(PendingIntent.getActivity(this, 0, open, flags))
            .build()
    }

    @SuppressLint("MissingPermission")
    private fun requestUpdates(fast: Boolean) {
        fastMode = fast
        // Play build: Google's fused provider at balanced / low power. If it cannot start, the platform provider below runs.
        if (FusedUpdates.isSupported) {
            locationManager.removeUpdates(listener)
            if (FusedUpdates.start(this, fast, ::handleLocation)) return
        }
        try {
            locationManager.removeUpdates(listener)
            val interval = if (fast) FAST_INTERVAL_MS else BALANCED_INTERVAL_MS
            if (locationManager.isProviderEnabled(LocationManager.NETWORK_PROVIDER)) {
                locationManager.requestLocationUpdates(
                    LocationManager.NETWORK_PROVIDER, interval, MIN_UPDATE_DISTANCE_M, listener, Looper.getMainLooper(),
                )
            }
            if (fast && hasFineLocation() && locationManager.isProviderEnabled(LocationManager.GPS_PROVIDER)) {
                locationManager.requestLocationUpdates(
                    LocationManager.GPS_PROVIDER, interval, MIN_UPDATE_DISTANCE_M, listener, Looper.getMainLooper(),
                )
            }
            // Free fixes other apps already requested.
            locationManager.requestLocationUpdates(
                LocationManager.PASSIVE_PROVIDER, BALANCED_INTERVAL_MS, 0f, listener, Looper.getMainLooper(),
            )
        } catch (e: SecurityException) {
            stopSelf()
        } catch (e: IllegalArgumentException) {
            // A provider vanished while switching modes; the next worker run restarts the service.
            stopSelf()
        }
    }

    /** GPS needs the precise permission; with approximate only, the network provider is used. */
    private fun hasFineLocation(): Boolean =
        androidx.core.content.ContextCompat.checkSelfPermission(this, android.Manifest.permission.ACCESS_FINE_LOCATION) ==
            android.content.pm.PackageManager.PERMISSION_GRANTED

    private fun handleLocation(location: Location) {
        val previous = lastSaved
        if (previous != null && location.time - previous.time < MIN_SAVE_GAP_MS) return
        val moved = previous?.let { it.distanceTo(location) > MOVING_DISTANCE_M } ?: false
        val speedy = location.hasSpeed() && location.speed > MOVING_SPEED_MPS
        lastSaved = location
        saveFix(location)
        updateMode(moved || speedy)
    }

    private fun updateMode(moving: Boolean) {
        val now = System.currentTimeMillis()
        if (moving) fastModeUntilMs = now + FAST_MODE_HOLD_MS
        val wantFast = now < fastModeUntilMs
        if (wantFast != fastMode) requestUpdates(wantFast)
    }

    private fun saveFix(location: Location) {
        val onWifi = isOnWifi()
        scope.launch {
            // A failed save is a genuine fault: guard() counts it (3 in a row switch Places off) and resets on success.
            InsightsPrefs.get(applicationContext).gate.guard(FeatureFlag.PLACES) {
                InsightsGraph.database(applicationContext).placesDao().insertFix(
                    LocationFixEntity(
                        timeMs = location.time,
                        lat = location.latitude,
                        lon = location.longitude,
                        accuracyM = location.accuracy,
                        speedMps = if (location.hasSpeed()) location.speed else 0f,
                        isGps = location.provider == LocationManager.GPS_PROVIDER,
                        onWifi = onWifi,
                    ),
                )
            }
            InsightsPrefs.get(applicationContext).lastFixMs = location.time
            InsightsPrefs.get(applicationContext).gate.guard(FeatureFlag.STEPS) {
                StepRecorder(applicationContext).recordOnce()
            }
        }
    }

    private fun isOnWifi(): Boolean {
        val cm = getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager ?: return false
        val caps = cm.getNetworkCapabilities(cm.activeNetwork ?: return false) ?: return false
        return caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI)
    }

    override fun onDestroy() {
        running = false
        if (::locationManager.isInitialized) locationManager.removeUpdates(listener)
        FusedUpdates.stop(this)
        scope.cancel()
        super.onDestroy()
    }

    companion object {
        private const val ACTION_STOP = "phone_insights.STOP_PLACES"
        private const val CHANNEL_ID = "phone_insights_tracking"
        private const val NOTIFICATION_ID = 7421
        private const val BALANCED_INTERVAL_MS = 15 * 60_000L
        private const val FAST_INTERVAL_MS = 3 * 60_000L
        private const val FAST_MODE_HOLD_MS = 10 * 60_000L
        private const val MIN_SAVE_GAP_MS = 2 * 60_000L
        private const val MIN_UPDATE_DISTANCE_M = 50f
        private const val MOVING_DISTANCE_M = 150f
        private const val MOVING_SPEED_MPS = 1.5f

        @Volatile
        private var running = false

        @Volatile
        private var startBlocked = false

        /** True while the tracking service is alive in this process. A fresh process (boot, update, kill) starts false. */
        val isRunning: Boolean get() = running

        /** True when the last start was refused by Android; the screen then offers a "Resume Places" button. */
        val wasStartBlocked: Boolean get() = startBlocked

        /**
         * Starts the service if the user enabled Places and permissions allow it. Never throws.
         * Call it only while the app is on screen or from a user tap: Android 12+ forbids starting a location
         * foreground service from the background, so a call from a worker or receiver is skipped on purpose.
         */
        fun ensureRunning(context: Context) {
            val prefs = InsightsPrefs.get(context)
            if (!prefs.placesEnabled || !prefs.hasConsent || prefs.isPaused) return
            if (!PermissionChecker(context).isGranted(PermissionItem.LOCATION)) return
            if (!isAppInForeground()) {
                startBlocked = true
                return
            }
            try {
                ContextCompat.startForegroundService(context, Intent(context, PlaceTrackingService::class.java))
            } catch (e: IllegalStateException) {
                // ForegroundServiceStartNotAllowedException lands here. Reported on screen instead of failing silently.
                startBlocked = true
            } catch (e: SecurityException) {
                // Missing foreground-service-location permission at runtime.
                startBlocked = true
            }
        }

        private fun isAppInForeground(): Boolean {
            val info = android.app.ActivityManager.RunningAppProcessInfo()
            android.app.ActivityManager.getMyMemoryState(info)
            return info.importance <= android.app.ActivityManager.RunningAppProcessInfo.IMPORTANCE_FOREGROUND
        }

        fun stop(context: Context) {
            context.stopService(Intent(context, PlaceTrackingService::class.java))
        }

        private fun stopIntent(context: Context): Intent =
            Intent(context, PlaceTrackingService::class.java).setAction(ACTION_STOP)

    }
}
