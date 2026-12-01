package com.example.util.simpletimetracker.feature_phone_insights.ui

import com.example.util.simpletimetracker.feature_phone_insights.R

import android.widget.LinearLayout
import androidx.appcompat.app.AlertDialog
import androidx.lifecycle.lifecycleScope
import com.example.util.simpletimetracker.feature_phone_insights.collector.CollectWorker
import com.example.util.simpletimetracker.feature_phone_insights.data.InsightsPrefs
import com.example.util.simpletimetracker.feature_phone_insights.domain.Retention
import com.example.util.simpletimetracker.feature_phone_insights.habit.RecapWorker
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
        val tracking = ui.card(container, getString(R.string.pi_t_tracking))
        val pause = SwitchMaterial(ctx).apply {
            Ui(context).tintSwitch(this)
            text = getString(R.string.pi_t_pause_tracking)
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
        tracking.addView(ui.muted(getString(R.string.pi_t_while_paused_nothing_new_is_recorded)))

        FeatureToggles.render(this, ui, container) { refresh() }

        val keep = ui.card(container, getString(R.string.pi_t_keep_data_for))
        val row = LinearLayout(ctx)
        RETENTION_OPTIONS.forEach { days ->
            val active = data.retentionDays == days
            row.addView(
                ui.textButton(if (days == 365) "1 year" else "$days days") {
                    data.retentionDays = days
                    refresh()
                }.apply {
                    if (active) {
                        backgroundTintList = android.content.res.ColorStateList.valueOf(ui.accent)
                        setTextColor(ui.onAccent)
                    }
                },
            )
        }
        keep.addView(row)
        keep.addView(ui.muted(getString(R.string.pi_t_older_data_is_removed_automatically)))

        val privacy = ui.card(container, getString(R.string.pi_t_privacy))
        privacy.addView(ui.muted(getString(R.string.pi_t_everything_is_stored_only_on_this)))
        privacy.addView(ui.textButton(getString(R.string.pi_t_view_consent)) { (activity as PhoneInsightsActivity).open(ConsentFragment.readOnly()) })
        privacy.addView(ui.textButton(getString(R.string.pi_t_permissions)) { (activity as PhoneInsightsActivity).open(PermissionListFragment()) })
        privacy.addView(ui.textButton(getString(R.string.pi_t_withdraw_consent)) { confirmWithdraw() })
        privacy.addView(ui.textButton(getString(R.string.pi_t_delete_location_and_activity_data)) { deleteTracking() })
        privacy.addView(ui.textButton(getString(R.string.pi_t_delete_all_my_data)) { confirmDelete(withdraw = false) })

        container.addView(RestrictedHelp.card(ui, container))

        val about = ui.card(container, getString(R.string.pi_t_about))
        about.addView(ui.muted(getString(R.string.pi_t_sutra_by_itechfixr_open_source_gpl)))
        about.addView(ui.textButton("About and licenses") { (activity as PhoneInsightsActivity).open(AboutFragment()) })
    }

    private fun habitCard(container: LinearLayout, data: InsightsPrefs) {
        val ctx = requireContext()
        val card = ui.card(container, "Report reminder")
        card.addView(
            toggle("Remind me to share my report", data.reminderEnabled) { on ->
                data.reminderEnabled = on
                syncReminder()
                if (on && !PermissionChecker(ctx).isGranted(PermissionItem.NOTIFICATIONS)) {
                    (activity as? PhoneInsightsActivity)?.openStep(PermissionStepFragment.of(PermissionItem.NOTIFICATIONS))
                }
            },
        )
        card.addView(ui.muted("One reminder a day. It stays silent once today's report has been shared."))
        card.addView(
            toggle("Daily recap", data.recapEnabled) { on ->
                data.recapEnabled = on
                syncReminder()
            },
        )
        card.addView(ui.muted("A short summary of your day, shown on this phone only: " + recapTimeText(data) + "."))
        card.addView(
            ui.textButton("Reminder time: " + reminderTimeText(data)) {
                android.app.TimePickerDialog(ctx, { _, hour, minute ->
                    data.reminderHour = hour
                    data.reminderMinute = minute
                    syncReminder()
                    refresh()
                }, data.reminderHour, data.reminderMinute, false).show()
            },
        )
    }

    private fun reminderTimeText(data: InsightsPrefs): String {
        val zone = com.example.util.simpletimetracker.feature_phone_insights.domain.IndiaTime.ZONE
        val at = java.time.LocalDate.now(zone).atTime(data.reminderHour, data.reminderMinute).atZone(zone).toInstant().toEpochMilli()
        return com.example.util.simpletimetracker.feature_phone_insights.domain.IndiaTime.timeShort(at)
    }

    private fun recapTimeText(data: InsightsPrefs): String {
        val zone = com.example.util.simpletimetracker.feature_phone_insights.domain.IndiaTime.ZONE
        val (hour, minute) = com.example.util.simpletimetracker.feature_phone_insights.domain.RecapText
            .recapTime(data.reminderEnabled, data.reminderHour, data.reminderMinute)
        val at = java.time.LocalDate.now(zone).atTime(hour, minute).atZone(zone).toInstant().toEpochMilli()
        return com.example.util.simpletimetracker.feature_phone_insights.domain.IndiaTime.timeShort(at)
    }

    private fun toggle(label: String, checked: Boolean, onChange: (Boolean) -> Unit) = SwitchMaterial(requireContext()).apply {
        Ui(context).tintSwitch(this)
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
            runCatching { RecapWorker.sync(ctx, restart = true) }
        }
    }

    private fun confirmWithdraw() {
        AlertDialog.Builder(requireContext())
            .setTitle(getString(R.string.pi_t_withdraw_consent_2))
            .setMessage(getString(R.string.pi_t_tracking_stops_now_do_you_also))
            .setPositiveButton(getString(R.string.pi_t_withdraw_and_delete)) { _, _ -> withdraw(deleteData = true) }
            .setNeutralButton(getString(R.string.pi_t_withdraw_keep_data)) { _, _ -> withdraw(deleteData = false) }
            .setNegativeButton(getString(R.string.pi_t_cancel), null)
            .show()
    }

    private fun confirmDelete(withdraw: Boolean) {
        AlertDialog.Builder(requireContext())
            .setTitle(getString(R.string.pi_t_delete_all_data))
            .setMessage(getString(R.string.pi_t_this_removes_every_saved_session_place))
            .setPositiveButton(getString(R.string.pi_t_delete)) { _, _ -> if (withdraw) withdraw(true) else wipe() }
            .setNegativeButton(getString(R.string.pi_t_cancel), null)
            .show()
    }

    private fun deleteTracking() {
        AlertDialog.Builder(requireContext())
            .setTitle(getString(R.string.pi_t_delete_location_and_activity_data_2))
            .setMessage(getString(R.string.pi_t_removes_saved_locations_activity_steps_d))
            .setPositiveButton(getString(R.string.pi_t_delete)) { _, _ ->
                viewLifecycleOwner.lifecycleScope.launch {
                    repo.deleteTrackingData(requireContext().applicationContext)
                    android.widget.Toast.makeText(requireContext(), getString(R.string.pi_t_tracking_data_deleted), android.widget.Toast.LENGTH_SHORT).show()
                }
            }
            .setNegativeButton(getString(R.string.pi_t_cancel), null)
            .show()
    }

    private fun wipe() {
        viewLifecycleOwner.lifecycleScope.launch {
            repo.deleteEverything(requireContext().applicationContext)
            android.widget.Toast.makeText(requireContext(), getString(R.string.pi_t_all_data_deleted), android.widget.Toast.LENGTH_SHORT).show()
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
            .setTitle(getString(R.string.pi_t_turn_off_notification_access))
            .setMessage(getString(R.string.pi_t_sutra_has_stopped_counting_notifications))
            .setPositiveButton(getString(R.string.pi_t_open_settings)) { _, _ ->
                runCatching { startActivity(android.content.Intent(android.provider.Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS)) }
                (activity as? PhoneInsightsActivity)?.showRoot()
            }
            .setNegativeButton(getString(R.string.pi_t_later)) { _, _ -> (activity as? PhoneInsightsActivity)?.showRoot() }
            .setCancelable(false)
            .show()
    }

    private companion object {
        val RETENTION_OPTIONS = Retention.OPTIONS
    }
}
