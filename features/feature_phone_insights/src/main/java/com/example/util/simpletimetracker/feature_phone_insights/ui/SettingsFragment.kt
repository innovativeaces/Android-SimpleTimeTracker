package com.example.util.simpletimetracker.feature_phone_insights.ui

import android.widget.LinearLayout
import androidx.appcompat.app.AlertDialog
import androidx.lifecycle.lifecycleScope
import com.example.util.simpletimetracker.feature_phone_insights.collector.CollectWorker
import com.example.util.simpletimetracker.feature_phone_insights.data.InsightsPrefs
import com.example.util.simpletimetracker.feature_phone_insights.domain.Retention
import com.example.util.simpletimetracker.feature_phone_insights.habit.ReminderWorker
import com.example.util.simpletimetracker.feature_phone_insights.location.PlaceTrackingService
import com.example.util.simpletimetracker.feature_phone_insights.motion.ActivityRecognitionRegistrar
import com.example.util.simpletimetracker.feature_phone_insights.permissions.PermissionChecker
import com.example.util.simpletimetracker.feature_phone_insights.permissions.PermissionItem
import com.google.android.material.switchmaterial.SwitchMaterial
import kotlinx.coroutines.launch

/** Pause tracking, retention, view or withdraw consent, delete everything. */
class SettingsFragment : ScreenFragment<InsightsPrefs>() {

    override val screenTitle: String = "Settings and privacy"
    override val usesRange: Boolean = false

    override suspend fun load(fromMs: Long, toMs: Long, nowMs: Long): InsightsPrefs =
        InsightsPrefs.get(requireContext().applicationContext)

    override fun render(data: InsightsPrefs, container: LinearLayout) {
        val ctx = requireContext()
        habitCard(container, data)
        val tracking = ui.card(container, "Tracking")
        val pause = SwitchMaterial(ctx).apply {
            text = "Pause tracking"
            textSize = Ui.BODY
            setTextColor(ui.textPrimary)
            isChecked = data.isPaused
            minHeight = ui.dp(48)
            setOnCheckedChangeListener { v, checked ->
                v.performHapticFeedback(android.view.HapticFeedbackConstants.VIRTUAL_KEY)
                data.isPaused = checked
                if (checked) PlaceTrackingService.stop(ctx) else PlaceTrackingService.ensureRunning(ctx)
            }
        }
        tracking.addView(pause)
        tracking.addView(ui.muted("While paused nothing new is recorded. What you already have stays."))

        FeatureToggles.render(this, ui, container) { refresh() }

        val keep = ui.card(container, "Keep data for")
        val row = LinearLayout(ctx)
        RETENTION_OPTIONS.forEach { days ->
            val active = data.retentionDays == days
            row.addView(ui.textButton(if (days == 365) "1 year" else "$days days") {
                data.retentionDays = days
                refresh()
            }.apply {
                if (active) {
                    backgroundTintList = android.content.res.ColorStateList.valueOf(ui.accent)
                    setTextColor(ui.onAccent)
                }
            })
        }
        keep.addView(row)
        keep.addView(ui.muted("Older data is removed automatically."))

        val privacy = ui.card(container, "Privacy")
        privacy.addView(ui.muted("Everything is stored only on this phone. Nothing is uploaded or shared unless you export a report."))
        privacy.addView(ui.textButton("View consent") { (activity as PhoneInsightsActivity).open(ConsentFragment.readOnly()) })
        privacy.addView(ui.textButton("Permissions") { (activity as PhoneInsightsActivity).open(PermissionListFragment()) })
        privacy.addView(ui.textButton("Withdraw consent") { confirmWithdraw() })
        privacy.addView(ui.textButton("Delete location and activity data") { deleteTracking() })
        privacy.addView(ui.textButton("Delete all my data") { confirmDelete(withdraw = false) })

        container.addView(RestrictedHelp.card(ui, container))

        val about = ui.card(container, "About")
        about.addView(ui.muted("Sutra by iTechFixr. Open-source (GPL-3.0); full licence and credits are in the source repository."))
    }

    private fun habitCard(container: LinearLayout, data: InsightsPrefs) {
        val ctx = requireContext()
        val card = ui.card(container, "Daily habit")
        card.addView(toggle("Daily reminder", data.reminderEnabled) { on ->
            data.reminderEnabled = on
            syncReminder()
            if (on && !PermissionChecker(ctx).isGranted(PermissionItem.NOTIFICATIONS)) {
                (activity as? PhoneInsightsActivity)?.openStep(PermissionStepFragment.of(PermissionItem.NOTIFICATIONS))
            }
        })
        card.addView(ui.muted("One gentle nudge a day, only if you have not tracked anything yet."))
        card.addView(ui.textButton("Reminder time: ${"%02d:00".format(data.reminderHour)}") {
            android.app.TimePickerDialog(ctx, { _, hour, _ ->
                data.reminderHour = hour
                syncReminder()
                refresh()
            }, data.reminderHour, 0, true).show()
        })
        card.addView(toggle("Open Sutra dashboard first", data.openSutraFirst) { data.openSutraFirst = it })
    }

    private fun toggle(label: String, checked: Boolean, onChange: (Boolean) -> Unit) = SwitchMaterial(requireContext()).apply {
        text = label
        textSize = Ui.BODY
        setTextColor(ui.textPrimary)
        isChecked = checked
        minHeight = ui.dp(48)
        setOnCheckedChangeListener { v, on ->
            v.performHapticFeedback(android.view.HapticFeedbackConstants.VIRTUAL_KEY)
            onChange(on)
        }
    }

    private fun syncReminder() {
        val ctx = requireContext().applicationContext
        viewLifecycleOwner.lifecycleScope.launch(kotlinx.coroutines.Dispatchers.IO) {
            runCatching { ReminderWorker.sync(ctx, restart = true) }
        }
    }

    private fun confirmWithdraw() {
        AlertDialog.Builder(requireContext())
            .setTitle("Withdraw consent?")
            .setMessage("Tracking stops now. Do you also want to delete everything Sutra has saved?")
            .setPositiveButton("Withdraw and delete") { _, _ -> withdraw(deleteData = true) }
            .setNeutralButton("Withdraw, keep data") { _, _ -> withdraw(deleteData = false) }
            .setNegativeButton("Cancel", null)
            .show()
    }

    private fun confirmDelete(withdraw: Boolean) {
        AlertDialog.Builder(requireContext())
            .setTitle("Delete all data?")
            .setMessage("This removes every saved session, place and count from this phone. It cannot be undone.")
            .setPositiveButton("Delete") { _, _ -> if (withdraw) withdraw(true) else wipe() }
            .setNegativeButton("Cancel", null)
            .show()
    }

    private fun deleteTracking() {
        AlertDialog.Builder(requireContext())
            .setTitle("Delete location and activity data?")
            .setMessage("Removes saved locations, activity, steps, data usage and notification counts. App usage and your saved places stay.")
            .setPositiveButton("Delete") { _, _ ->
                viewLifecycleOwner.lifecycleScope.launch {
                    repo.deleteTrackingData(requireContext().applicationContext)
                    android.widget.Toast.makeText(requireContext(), "Tracking data deleted", android.widget.Toast.LENGTH_SHORT).show()
                }
            }
            .setNegativeButton("Cancel", null)
            .show()
    }

    private fun wipe() {
        viewLifecycleOwner.lifecycleScope.launch {
            repo.deleteEverything(requireContext().applicationContext)
            android.widget.Toast.makeText(requireContext(), "All data deleted", android.widget.Toast.LENGTH_SHORT).show()
        }
    }

    private fun withdraw(deleteData: Boolean) {
        val ctx = requireContext().applicationContext
        val prefs = InsightsPrefs.get(ctx)
        prefs.consentTimeMs = 0L
        prefs.consentVersion = 0
        prefs.placesEnabled = false
        PlaceTrackingService.stop(ctx)
        ActivityRecognitionRegistrar.unregister(ctx)
        CollectWorker.cancel(ctx)
        // Nothing is collected while consent is withdrawn, and old history is never re-read later.
        prefs.startFreshFromNow()
        viewLifecycleOwner.lifecycleScope.launch {
            if (deleteData) repo.deleteEverything(ctx)
            if (PermissionChecker(ctx).isGranted(PermissionItem.NOTIFICATION_ACCESS)) {
                promptTurnOffNotificationAccess()
            } else {
                (activity as? PhoneInsightsActivity)?.showRoot()
            }
        }
    }

    private fun promptTurnOffNotificationAccess() {
        AlertDialog.Builder(requireContext())
            .setTitle("Turn off notification access?")
            .setMessage("Sutra has stopped counting notifications. To remove the access completely, switch it off for Sutra on the next screen.")
            .setPositiveButton("Open settings") { _, _ ->
                runCatching { startActivity(android.content.Intent(android.provider.Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS)) }
                (activity as? PhoneInsightsActivity)?.showRoot()
            }
            .setNegativeButton("Later") { _, _ -> (activity as? PhoneInsightsActivity)?.showRoot() }
            .setCancelable(false)
            .show()
    }

    private companion object {
        val RETENTION_OPTIONS = Retention.OPTIONS
    }
}
