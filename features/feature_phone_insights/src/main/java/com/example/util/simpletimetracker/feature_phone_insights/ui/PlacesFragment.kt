package com.example.util.simpletimetracker.feature_phone_insights.ui

import android.annotation.SuppressLint
import android.content.Context
import android.location.Location
import android.location.LocationManager
import android.text.InputType
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.Toast
import androidx.appcompat.app.AlertDialog
import androidx.lifecycle.lifecycleScope
import com.example.util.simpletimetracker.feature_phone_insights.R
import com.example.util.simpletimetracker.feature_phone_insights.data.InsightsPrefs
import com.example.util.simpletimetracker.feature_phone_insights.domain.ContextTotals
import com.example.util.simpletimetracker.feature_phone_insights.domain.FeatureFlag
import com.example.util.simpletimetracker.feature_phone_insights.domain.Formatters
import com.example.util.simpletimetracker.feature_phone_insights.domain.MotionFromFixes
import com.example.util.simpletimetracker.feature_phone_insights.domain.PlaceContext
import com.example.util.simpletimetracker.feature_phone_insights.domain.PlaceInsights
import com.example.util.simpletimetracker.feature_phone_insights.domain.PlaceSegment
import com.example.util.simpletimetracker.feature_phone_insights.domain.PlaceTimeline
import com.example.util.simpletimetracker.feature_phone_insights.domain.SavedPlace
import com.example.util.simpletimetracker.feature_phone_insights.domain.Stay
import com.example.util.simpletimetracker.feature_phone_insights.location.PlaceTrackingService
import com.example.util.simpletimetracker.feature_phone_insights.permissions.PermissionChecker
import com.example.util.simpletimetracker.feature_phone_insights.permissions.PermissionItem
import kotlinx.coroutines.launch

data class PlacesData(
    val places: List<SavedPlace>,
    val perPlaceMs: Map<Long?, Long>,
    val stays: List<Stay>,
    val context: ContextTotals,
    val appsPerPlace: Map<Long?, Map<String, Long>>,
    val info: AppInfoProvider,
    val enabled: Boolean,
    val lastFixMs: Long,
)

/** Saved places, time per place, visits timeline, indoor/outdoor view and app use per place. */
class PlacesFragment : ScreenFragment<PlacesData>() {

    override val screenTitle: String = "Places"

    override suspend fun load(fromMs: Long, toMs: Long, nowMs: Long): PlacesData {
        val ctx = requireContext().applicationContext
        val places = repo.savedPlaces()
        val fixes = repo.fixes(fromMs, toMs)
        val segments: List<PlaceSegment> = PlaceTimeline.segments(fixes, places)
        var motion = repo.activityEvents(fromMs, toMs)
        if (motion.isEmpty()) motion = MotionFromFixes.estimate(fixes)
        return PlacesData(
            places = places,
            perPlaceMs = PlaceTimeline.timePerPlace(segments, fromMs, toMs),
            stays = PlaceTimeline.stays(fixes, places).reversed(),
            context = PlaceInsights.contextTotals(fixes, places, motion),
            appsPerPlace = PlaceInsights.appTimePerPlace(repo.sessions(fromMs, toMs), segments),
            info = AppInfoProvider.create(ctx, repo),
            enabled = InsightsPrefs.get(ctx).placesEnabled,
            lastFixMs = InsightsPrefs.get(ctx).lastFixMs,
        )
    }

    override fun render(data: PlacesData, container: LinearLayout) {
        controlCard(container, data)
        savedPlacesCard(container, data)
        if (data.perPlaceMs.isEmpty()) {
            if (data.enabled) ui.emptyState(ui.card(container), R.drawable.ic_place_24px, "No location data in this period yet. It builds up every few minutes.")
            return
        }
        timePerPlace(container, data)
        contextCard(container, data.context)
        timeline(container, data)
        appsPerPlace(container, data)
    }

    private fun controlCard(container: LinearLayout, data: PlacesData) {
        val ctx = requireContext()
        val body = ui.card(
            container, "Places tracking",
            if (data.enabled) "On. A small note stays in your notifications while it runs." else "Off. Turn on to see time at Home, Office and other places.",
        )
        if (data.enabled && data.lastFixMs > 0) body.addView(ui.muted("Last location saved at ${Formatters.time(data.lastFixMs)}"))
        body.addView(ui.spacer(Ui.SPACE_2))
        body.addView(ui.primaryButton(if (data.enabled) "Turn off" else "Turn on") {
            val prefs = InsightsPrefs.get(ctx)
            if (data.enabled) {
                prefs.placesEnabled = false
                PlaceTrackingService.stop(ctx)
                refresh()
            } else if (!PermissionChecker(ctx).isGranted(PermissionItem.LOCATION)) {
                prefs.placesEnabled = true
                (activity as PhoneInsightsActivity).openStep(PermissionStepFragment.of(PermissionItem.LOCATION, FeatureFlag.PLACES))
            } else {
                prefs.placesEnabled = true
                PlaceTrackingService.ensureRunning(ctx)
                refresh()
            }
        })
    }

    private fun savedPlacesCard(container: LinearLayout, data: PlacesData) {
        val body = ui.card(container, "Saved places", "Save where you are now, for example Home or Office.")
        data.places.forEach { place ->
            val row = LinearLayout(requireContext()).apply { gravity = android.view.Gravity.CENTER_VERTICAL }
            row.addView(ui.icon(R.drawable.ic_place_24px, 24, ui.accent))
            row.addView(ui.text("${place.name}  ·  ${place.radiusM.toInt()} m", Ui.BODY, bold = true).apply {
                layoutParams = LinearLayout.LayoutParams(0, -2, 1f).apply { marginStart = ui.dp(Ui.SPACE_3) }
            })
            row.addView(ui.textButton("Remove") {
                viewLifecycleOwner.lifecycleScope.launch { repo.deletePlace(place); refresh() }
            })
            body.addView(row)
        }
        val quick = LinearLayout(requireContext())
        listOf("Home", "Office", "Other").forEach { name ->
            quick.addView(ui.textButton("+ $name") { addPlaceDialog(if (name == "Other") "" else name) })
        }
        body.addView(quick)
    }

    private fun addPlaceDialog(defaultName: String) {
        val ctx = requireContext()
        val form = LinearLayout(ctx).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(ui.dp(24), ui.dp(Ui.SPACE_2), ui.dp(24), 0)
        }
        val name = EditText(ctx).apply { hint = "Name"; setText(defaultName); setSingleLine() }
        val radius = EditText(ctx).apply { hint = "Radius in metres"; setText(DEFAULT_RADIUS.toString()); inputType = InputType.TYPE_CLASS_NUMBER }
        form.addView(name)
        form.addView(radius)
        AlertDialog.Builder(ctx)
            .setTitle("Save current location")
            .setView(form)
            .setNegativeButton("Cancel", null)
            .setPositiveButton("Save") { _, _ -> savePlace(name.text.toString().trim(), radius.text.toString().toFloatOrNull()) }
            .show()
    }

    private fun savePlace(name: String, radius: Float?) {
        val ctx = requireContext()
        if (name.isEmpty()) return toast("Please give the place a name.")
        viewLifecycleOwner.lifecycleScope.launch {
            val here = currentLocation(ctx)
            if (here == null) {
                toast("No location yet. Turn on Places tracking, wait a few minutes, then try again.")
                return@launch
            }
            repo.addPlace(name, here.first, here.second, (radius ?: DEFAULT_RADIUS.toFloat()).coerceIn(MIN_RADIUS, MAX_RADIUS))
            refresh()
        }
    }

    @SuppressLint("MissingPermission")
    private suspend fun currentLocation(ctx: Context): Pair<Double, Double>? {
        val recent = repo.fixes(System.currentTimeMillis() - RECENT_FIX_MS, Long.MAX_VALUE).lastOrNull()
        if (recent != null) return recent.lat to recent.lon
        if (!PermissionChecker(ctx).isGranted(PermissionItem.LOCATION)) return null
        val lm = ctx.getSystemService(Context.LOCATION_SERVICE) as LocationManager
        return try {
            lm.getProviders(true).mapNotNull { lm.getLastKnownLocation(it) }
                .maxByOrNull(Location::getTime)?.let { it.latitude to it.longitude }
        } catch (e: SecurityException) {
            null
        }
    }

    private fun toast(text: String) = Toast.makeText(requireContext(), text, Toast.LENGTH_LONG).show()

    private fun timePerPlace(container: LinearLayout, data: PlacesData) {
        val body = ui.card(container, "Time per place")
        val max = data.perPlaceMs.values.maxOrNull() ?: 1L
        data.perPlaceMs.entries.sortedByDescending { it.value }.forEachIndexed { i, (id, ms) ->
            if (i > 0) body.addView(ui.spacer(Ui.SPACE_2))
            body.addView(Widgets.labelValueRow(ui, placeName(data, id), Formatters.duration(ms)))
            body.addView(ui.progressBar(ms.toFloat() / max, if (id == null) ui.textMuted else ui.accent))
        }
    }

    private fun contextCard(container: LinearLayout, totals: ContextTotals) {
        val body = ui.card(container, "Indoor and outdoor view", "Honest labels, based on saved places and movement.")
        PlaceContext.values().forEach { c ->
            body.addView(Widgets.labelValueRow(ui, c.label, Formatters.duration(totals.perContextMs[c] ?: 0L)))
        }
        if (!InsightsPrefs.get(requireContext()).gate.isEnabled(FeatureFlag.OUTDOOR_ESTIMATE)) return
        body.addView(ui.divider())
        body.addView(Widgets.labelValueRow(ui, "Probably outdoor (estimate)", Formatters.duration(totals.probablyOutdoorMs)))
        body.addView(ui.muted("An estimate from signal and movement. Phones cannot know this for sure."))
    }

    private fun timeline(container: LinearLayout, data: PlacesData) {
        val body = ui.card(container, "Visits", "Stays of 10 minutes or more")
        if (data.stays.isEmpty()) {
            body.addView(ui.muted("No stays of 10 minutes or more yet."))
            return
        }
        data.stays.take(MAX_STAYS).forEachIndexed { i, s ->
            if (i > 0) body.addView(ui.divider())
            body.addView(Widgets.labelValueRow(
                ui, "${placeName(data, s.placeId)}  ·  ${Formatters.date(s.startMs)} ${Formatters.time(s.startMs)}-${Formatters.time(s.endMs)}",
                Formatters.duration(s.durationMs),
            ))
        }
    }

    private fun appsPerPlace(container: LinearLayout, data: PlacesData) {
        if (data.appsPerPlace.isEmpty()) return
        val body = ui.card(container, "Apps by place", "What you used where")
        data.appsPerPlace.entries.sortedByDescending { e -> e.value.values.sum() }.forEach { (id, apps) ->
            body.addView(ui.text(placeName(data, id), Ui.BODY, bold = true).apply { setPadding(0, ui.dp(Ui.SPACE_2), 0, ui.dp(Ui.SPACE_1)) })
            apps.entries.sortedByDescending { it.value }.take(TOP_APPS).forEach { (pkg, ms) ->
                body.addView(Widgets.labelValueRow(ui, data.info.label(pkg), Formatters.duration(ms)))
            }
        }
    }

    private fun placeName(data: PlacesData, id: Long?): String =
        if (id == null) "Away" else data.places.firstOrNull { it.id == id }?.name ?: "Removed place"

    private companion object {
        const val DEFAULT_RADIUS = 100
        const val MIN_RADIUS = 30f
        const val MAX_RADIUS = 1000f
        const val RECENT_FIX_MS = 30 * 60_000L
        const val MAX_STAYS = 30
        const val TOP_APPS = 3
    }
}
