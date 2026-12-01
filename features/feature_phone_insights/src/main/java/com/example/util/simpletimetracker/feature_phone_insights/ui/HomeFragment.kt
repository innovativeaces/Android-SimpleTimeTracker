package com.example.util.simpletimetracker.feature_phone_insights.ui

import android.graphics.Color
import android.text.SpannableStringBuilder
import android.text.Spanned
import android.text.style.RelativeSizeSpan
import android.view.Gravity
import android.view.View
import androidx.fragment.app.Fragment
import androidx.lifecycle.lifecycleScope
import android.widget.LinearLayout
import com.example.util.simpletimetracker.feature_phone_insights.FeatureController
import com.example.util.simpletimetracker.feature_phone_insights.FeatureFlags
import com.example.util.simpletimetracker.feature_phone_insights.location.PlaceTrackingService
import com.example.util.simpletimetracker.feature_phone_insights.permissions.PermissionItem
import com.example.util.simpletimetracker.feature_phone_insights.domain.FeatureFlag
import com.example.util.simpletimetracker.feature_phone_insights.R
import com.example.util.simpletimetracker.feature_phone_insights.data.InsightsPrefs
import com.example.util.simpletimetracker.feature_phone_insights.data.UsageSnapshot
import com.example.util.simpletimetracker.feature_phone_insights.domain.AppCategory
import com.example.util.simpletimetracker.feature_phone_insights.habit.HabitBridge
import com.example.util.simpletimetracker.feature_phone_insights.habit.HabitSummary
import com.example.util.simpletimetracker.feature_phone_insights.domain.Formatters
import com.example.util.simpletimetracker.feature_phone_insights.domain.ScreenStatsCalculator
import com.example.util.simpletimetracker.feature_phone_insights.domain.TimeSplit
import com.example.util.simpletimetracker.feature_phone_insights.permissions.PermissionChecker
import com.google.android.material.card.MaterialCardView
import java.time.Instant

data class HomeData(
    val now: Long,
    val current: UsageSnapshot,
    val trendPercent: Int?,
    val trendLabel: String,
    val weekBars: List<Widgets.Bar>,
    val weekVsLastPercent: Int?,
    val categories: Map<AppCategory, Long>,
    val info: AppInfoProvider,
    val missingCount: Int,
    val status: TrackingStatus,
    val habit: HabitSummary?,
)

class HomeFragment : ScreenFragment<HomeData>() {

    private var heroCard: View? = null
    private var shownMs = 0L
    private var shownUnlocks = 0L

    override fun onDestroyView() {
        heroCard = null
        super.onDestroyView()
    }

    override fun onContentScrolled(scrollY: Int) {
        heroCard?.let { Motion.parallax(it, scrollY) }
    }

    override val screenTitle: String get() = getString(R.string.pi_app_name)

    override suspend fun load(fromMs: Long, toMs: Long, nowMs: Long): HomeData {
        val ctx = requireContext().applicationContext
        val current = repo.snapshot(fromMs, toMs, nowMs, zone)
        val length = toMs - fromMs
        val elapsed = minOf(length, nowMs - fromMs).coerceAtLeast(1L)
        val prev = repo.snapshot(fromMs - length, fromMs - length + elapsed, nowMs, zone)
        val today = TimeSplit.startOfDay(nowMs, zone)
        val dayMs = TimeSplit.startOfDay(Instant.ofEpochMilli(today).atZone(zone).toLocalDate().plusDays(1), zone) - today
        val weekFrom = TimeSplit.startOfDay(Instant.ofEpochMilli(today).atZone(zone).toLocalDate().minusDays(DAYS_BACK), zone)
        val lastWeekFrom = TimeSplit.startOfDay(Instant.ofEpochMilli(today).atZone(zone).toLocalDate().minusDays(2 * DAYS_BACK + 1), zone)
        val weekSnap = repo.snapshot(lastWeekFrom, today + dayMs, nowMs, zone)
        val info = AppInfoProvider.create(ctx, repo)
        val bars = (0..DAYS_BACK.toInt()).map { i ->
            val start = TimeSplit.startOfDay(Instant.ofEpochMilli(weekFrom).atZone(zone).toLocalDate().plusDays(i.toLong()), zone)
            val end = TimeSplit.startOfDay(Instant.ofEpochMilli(start).atZone(zone).toLocalDate().plusDays(1), zone)
            val total = ScreenStatsCalculator.calculate(weekSnap.screenEvents, weekSnap.sessions, start, end, nowMs, zone).totalScreenMs
            Widgets.Bar(start, total / HOUR_MS, dayName(start), highlight = start == today)
        }
        val thisWeek = bars.sumOf { it.valueHours.toDouble() }
        val lastWeekTotal = ScreenStatsCalculator.calculate(weekSnap.screenEvents, weekSnap.sessions, lastWeekFrom, weekFrom, nowMs, zone).totalScreenMs
        val categories = current.apps.groupBy { info.category(it.packageName) }
            .mapValues { (_, list) -> list.sumOf { it.totalMs } }
        return HomeData(
            now = nowMs,
            current = current,
            trendPercent = Formatters.percentChange(current.screen.totalScreenMs, prev.screen.totalScreenMs),
            trendLabel = trendLabel(length),
            weekBars = bars,
            weekVsLastPercent = Formatters.percentChange((thisWeek * HOUR_MS).toLong(), lastWeekTotal),
            categories = categories,
            info = info,
            missingCount = FeatureFlags.onboardingMissing(PermissionChecker(ctx)::isGranted).size,
            status = TrackingStatus.compute(ctx, nowMs),
            habit = HabitBridge.summary(nowMs, zone),
        )
    }

    override fun render(data: HomeData, container: LinearLayout) {
        if (data.missingCount > 0) {
            setupBanner(container, data.missingCount)
        }
        placesPausedCard(container)
        autoDisabledCard(container)
        batteryCard(container, data)
        expressCard(container, data)
        data.habit?.let { HabitCard.render(ui, container, it, data.now, zone) { openTimers() } }
        hero(container, data)
        if (data.current.apps.isEmpty()) {
            val body = ui.card(container)
            ui.emptyState(body, R.drawable.ic_smartphone_24px, getString(R.string.pi_t_no_app_usage_in_this_period))
        } else {
            weekCard(container, data)
            topApps(container, data)
            if (data.categories.isNotEmpty()) Widgets.categoryDonut(ui, ui.card(container, getString(R.string.pi_t_where_your_time_goes)), data.categories)
        }
        shortcuts(container)
    }

    /** Offered only after usage access is granted and the first dashboard has data. A card, never a popup. */
    private fun batteryCard(container: LinearLayout, data: HomeData) {
        val ctx = requireContext()
        val prefs = InsightsPrefs.get(ctx)
        val battery = PermissionItem.BATTERY
        if (data.missingCount > 0 || data.current.apps.isEmpty()) return
        if (PermissionChecker(ctx).isGranted(battery) || battery.name in prefs.wizardSkipped) return
        val body = ui.card(container, getString(R.string.pi_t_keep_sutra_running), getString(R.string.pi_t_phones_put_apps_to_sleep_to))
        body.addView(ui.primaryButton(getString(R.string.pi_t_continue)) { (activity as PhoneInsightsActivity).openStep(PermissionStepFragment.of(battery)) })
        body.addView(
            ui.textButton(getString(R.string.pi_t_not_now)) {
                prefs.wizardSkipped = prefs.wizardSkipped + battery.name
                refresh()
            },
        )
    }

    /** Optional shortcut for people who want everything on in one sitting. The quick start stays the default. */
    private fun expressCard(container: LinearLayout, data: HomeData) {
        val checker = PermissionChecker(requireContext())
        if (data.missingCount > 0 || FeatureFlags.expressPending(checker::isGranted).isEmpty()) return
        val body = ui.card(container, getString(R.string.pi_t_want_full_tracking), getString(R.string.pi_t_places_steps_activity_and_notification_c))
        body.addView(
            ui.primaryButton(getString(R.string.pi_t_turn_on_full_tracking)) {
                (activity as PhoneInsightsActivity).openStep(ExpressIntroFragment.of(root = false))
            },
        )
    }

    /** Android can stop Places after a restart or update. Say so and give a one-tap resume. */
    private fun placesPausedCard(container: LinearLayout) {
        val ctx = requireContext()
        val prefs = InsightsPrefs.get(ctx)
        if (!prefs.hasConsent || prefs.isPaused || !prefs.placesEnabled) return
        if (!PermissionChecker(ctx).isGranted(PermissionItem.LOCATION) || PlaceTrackingService.isRunning) return
        val body = ui.card(container, getString(R.string.pi_t_places_paused), getString(R.string.pi_t_places_is_not_running_right_now))
        body.addView(
            ui.primaryButton(getString(R.string.pi_t_resume_places)) {
                PlaceTrackingService.ensureRunning(ctx)
                view?.postDelayed({ if (isAdded) refresh() }, RESUME_REFRESH_MS)
            },
        )
    }

    /** A feature the safety gate switched off after repeated errors: say so here, with a one-tap way back. */
    private fun autoDisabledCard(container: LinearLayout) {
        val ctx = requireContext()
        val gate = InsightsPrefs.get(ctx).gate
        FeatureFlag.values().filter(gate::wasAutoDisabled).forEach { flag ->
            val body = ui.card(
                container,
                getString(R.string.pi_auto_disabled_title, flag.title),
                getString(R.string.pi_auto_disabled_body),
            )
            body.addView(ui.primaryButton(getString(R.string.pi_auto_disabled_action)) { reEnable(flag) })
        }
    }

    private fun reEnable(flag: FeatureFlag) {
        val ctx = requireContext()
        val gate = InsightsPrefs.get(ctx).gate
        gate.setEnabled(flag, true)
        val missing = FeatureFlags.firstStep(flag, PermissionChecker(ctx)::isGranted)
        if (missing != null) {
            (activity as? PhoneInsightsActivity)?.openStep(PermissionStepFragment.of(missing, flag))
        } else {
            FeatureController.apply(ctx, flag, true)
            refresh()
        }
    }

    private fun openTimers() = (activity as? PhoneInsightsActivity)?.openTimers()

    private fun setupBanner(container: LinearLayout, missing: Int) {
        val body = ui.card(container)
        val row = LinearLayout(requireContext()).apply { gravity = Gravity.CENTER_VERTICAL }
        row.addView(ui.badge(R.drawable.ic_security_24px, ui.accent, 44))
        val texts = LinearLayout(requireContext()).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = LinearLayout.LayoutParams(0, -2, 1f).apply { marginStart = ui.dp(Ui.SPACE_3) }
        }
        texts.addView(ui.text(getString(R.string.pi_t_finish_setup), Ui.HEADLINE, bold = true))
        texts.addView(ui.muted("$missing quick step${if (missing > 1) "s" else ""} left. Sutra works partly until then."))
        row.addView(texts)
        body.addView(row)
        body.addView(ui.spacer(Ui.SPACE_2))
        body.addView(
            ui.primaryButton(getString(R.string.pi_t_continue_setup)) {
                (activity as PhoneInsightsActivity).openStep(PermissionStepFragment.of(PermissionItem.USAGE_ACCESS))
            },
        )
    }

    private fun hero(container: LinearLayout, data: HomeData) {
        val body = ui.card(container)
        val card = body.parent as MaterialCardView
        card.setCardBackgroundColor(Color.TRANSPARENT)
        heroCard = card
        Motion.pressSpring(card)
        body.background = ui.heroGradient()
        body.setPadding(ui.dp(Ui.SPACE_3 + 8), ui.dp(Ui.SPACE_3 + 8), ui.dp(Ui.SPACE_3 + 8), ui.dp(Ui.SPACE_3 + 8))
        val label = rangeLabel()
        body.addView(ui.text("Screen time · $label", Ui.BODY, color = HERO_MUTED))
        body.addView(ui.spacer(Ui.SPACE_2))
        val big = ui.text(bigDuration(data.current.screen.totalScreenMs), Ui.DISPLAY, bold = true, color = Color.WHITE)
        big.contentDescription = Formatters.duration(data.current.screen.totalScreenMs)
        body.addView(big)
        Motion.countUp(big, shownMs, data.current.screen.totalScreenMs) { bigDuration(it) }
        shownMs = data.current.screen.totalScreenMs
        body.addView(ui.spacer(Ui.SPACE_2 + 4))
        val chips = LinearLayout(requireContext()).apply { gravity = Gravity.CENTER_VERTICAL }
        Widgets.trendChip(ui, data.trendPercent, darkBackground = true)?.let {
            chips.addView(it)
            chips.addView(ui.text("  ${data.trendLabel}", Ui.CAPTION, color = HERO_MUTED))
        }
        body.addView(chips)
        body.addView(ui.spacer(Ui.SPACE_3))
        val s = data.current.screen
        body.addView(
            Widgets.tileRow(
                ui,
                heroTile(getString(R.string.pi_t_unlocks), s.unlocks.toString(), countUpFrom = shownUnlocks),
                heroTile(getString(R.string.pi_t_first_use), s.firstUseMs?.let { Formatters.time(it) } ?: "-"),
                heroTile(getString(R.string.pi_t_last_use), s.lastUseMs?.let { Formatters.time(it) } ?: "-"),
            ),
        )
        body.addView(ui.spacer(Ui.SPACE_3))
        body.addView(statusPill(data.status))
        shownUnlocks = s.unlocks.toLong()
    }

    private fun heroTile(label: String, value: String, countUpFrom: Long? = null): View {
        val box = LinearLayout(requireContext()).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = LinearLayout.LayoutParams(0, -2, 1f)
        }
        box.addView(ui.text(label, Ui.CAPTION, color = HERO_MUTED))
        box.addView(ui.spacer(Ui.SPACE_1))
        val valueView = ui.text(value, Ui.HEADLINE, bold = true, color = Color.WHITE)
        box.addView(valueView)
        value.toLongOrNull()?.let { target ->
            if (countUpFrom != null) Motion.countUp(valueView, countUpFrom, target) { it.toString() }
        }
        return box
    }

    private fun statusPill(status: TrackingStatus): View {
        val color = if (status.healthy) HERO_OK else HERO_WARN
        return ui.chip(status.text, color, androidx.core.content.ContextCompat.getColor(requireContext(), R.color.pi_blue_indigo)).apply {
            contentDescription = "Tracking status: ${status.text}"
        }
    }

    private fun weekCard(container: LinearLayout, data: HomeData) {
        val vs = data.weekVsLastPercent
        val body = ui.card(container, getString(R.string.pi_t_last_7_days), vs?.let { "${Formatters.signedPercent(it)} vs the 7 days before" })
        Widgets.barChart(ui, body, data.weekBars)
    }

    private fun topApps(container: LinearLayout, data: HomeData) {
        val body = ui.card(container, getString(R.string.pi_t_top_apps))
        body.setPadding(0, body.paddingTop, 0, body.paddingBottom)
        val max = data.current.apps.firstOrNull()?.totalMs ?: 1L
        data.current.apps.take(TOP_APPS).forEach { app ->
            body.addView(
                Widgets.appRow(ui, data.info, viewLifecycleOwner.lifecycleScope, app, max) {
                    (activity as PhoneInsightsActivity).open(AppDetailFragment.of(app.packageName), it)
                },
            )
        }
        body.addView(ui.textButton("See all ${data.current.apps.size} apps") { (activity as PhoneInsightsActivity).open(AppsFragment()) })
    }

    private fun shortcuts(container: LinearLayout) {
        val body = ui.card(container, getString(R.string.pi_t_explore))
        val items = mutableListOf<Triple<String, Int, () -> Fragment>>(
            Triple(getString(R.string.pi_t_weekly_report_and_share), R.drawable.ic_analytics_24px) { ReportFragment() },
            Triple(getString(R.string.pi_t_categories), R.drawable.ic_pie_chart_24px) { CategoriesFragment() },
        )
        val gate = InsightsPrefs.get(requireContext()).gate
        if (gate.isEnabled(FeatureFlag.DATA_USAGE)) {
            items += Triple(getString(R.string.pi_t_data_usage), R.drawable.ic_data_usage_24px) { DataUsageFragment() }
        }
        if (gate.isEnabled(FeatureFlag.NOTIFICATION_COUNTS)) {
            items += Triple(getString(R.string.pi_t_notifications), R.drawable.ic_notifications_24px) { NotificationsFragment() }
        }
        if (gate.isEnabled(FeatureFlag.PLACES)) {
            items += Triple(getString(R.string.pi_t_places), R.drawable.ic_place_24px) { PlacesFragment() }
        }
        if (gate.isEnabled(FeatureFlag.ACTIVITY) || gate.isEnabled(FeatureFlag.STEPS)) {
            items += Triple(getString(R.string.pi_t_activity_and_steps), R.drawable.ic_directions_walk_24px) { ActivityFragment() }
        }
        items += Triple(getString(R.string.pi_t_settings_and_privacy), R.drawable.ic_settings_24px) { SettingsFragment() }
        items.forEachIndexed { index, (title, icon, factory) ->
            if (index > 0) body.addView(ui.divider())
            body.addView(shortcutRow(title, icon) { (activity as PhoneInsightsActivity).open(factory()) })
        }
        if (FeatureFlag.values().any { !gate.isEnabled(it) }) moreFeaturesHint(body)
    }

    private fun moreFeaturesHint(body: LinearLayout) {
        body.addView(ui.divider())
        body.addView(
            ui.text(getString(R.string.pi_t_more_tools), Ui.CAPTION, bold = true, color = ui.accent).apply {
                setPadding(0, ui.dp(Ui.SPACE_3), 0, ui.dp(Ui.SPACE_1))
            },
        )
        val gate = InsightsPrefs.get(requireContext()).gate
        val off = FeatureFlag.values().filter { !gate.isEnabled(it) }.joinToString(", ") { it.title.lowercase() }
        body.addView(ui.muted("Switched off: $off. Turn them on in Settings and privacy."))
    }

    private fun shortcutRow(title: String, icon: Int, onClick: () -> Unit): View {
        val row = LinearLayout(requireContext()).apply {
            gravity = Gravity.CENTER_VERTICAL
            minimumHeight = ui.dp(56)
        }
        ui.makeTappable(row, onClick)
        row.addView(ui.icon(icon, 24, ui.accent))
        row.addView(
            ui.text(title, Ui.BODY, bold = true).apply {
                layoutParams = LinearLayout.LayoutParams(0, -2, 1f).apply { marginStart = ui.dp(Ui.SPACE_3) }
            },
        )
        row.addView(ui.muted("›", Ui.TITLE))
        return row
    }

    private fun rangeLabel(): String = rangeVm.selection.value?.type?.label ?: "Today"

    private fun trendLabel(lengthMs: Long): String {
        return if (lengthMs <= DAY_MS_APPROX) "vs same time yesterday" else "vs the previous period"
    }

    private fun dayName(startMs: Long): String =
        Instant.ofEpochMilli(startMs).atZone(zone).dayOfWeek.getDisplayName(java.time.format.TextStyle.SHORT, com.example.util.simpletimetracker.feature_phone_insights.domain.IndiaTime.LOCALE)

    private fun bigDuration(ms: Long): CharSequence {
        val totalMin = ms / MIN_MS
        val h = totalMin / 60
        val m = totalMin % 60
        val sb = SpannableStringBuilder()
        fun part(number: Long, unit: String) {
            sb.append(number.toString())
            val start = sb.length
            sb.append(unit)
            sb.setSpan(RelativeSizeSpan(UNIT_SCALE), start, sb.length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
        }
        if (h > 0) part(h, "h ")
        part(m, "m")
        return sb
    }

    private companion object {
        const val DAYS_BACK = 6L
        const val RESUME_REFRESH_MS = 800L
        const val TOP_APPS = 5
        const val HOUR_MS = 3_600_000f
        const val MIN_MS = 60_000L
        const val UNIT_SCALE = 0.45f
        const val DAY_MS_APPROX = 25L * 3_600_000
        val HERO_MUTED = Color.argb(190, 255, 255, 255)
        val HERO_OK = Color.parseColor("#7DF5C4")
        val HERO_WARN = Color.parseColor("#FFD27D")
    }
}

/** "Tracking healthy", "Last updated HH:MM" or "Tracking paused" for the home screen. */
data class TrackingStatus(val healthy: Boolean, val text: String) {
    companion object {
        private const val STALE_MS = 45 * 60_000L

        fun compute(context: android.content.Context, nowMs: Long): TrackingStatus {
            val prefs = InsightsPrefs.get(context)
            val last = prefs.lastCollectMs
            return when {
                prefs.isPaused -> TrackingStatus(false, "Tracking paused" + (if (last > 0) " since ${Formatters.time(last)}" else ""))
                !PermissionChecker(context).hasUsageAccess() -> TrackingStatus(false, "Needs usage access")
                last == 0L -> TrackingStatus(true, "Getting started")
                nowMs - last > STALE_MS -> TrackingStatus(false, "Last updated ${Formatters.time(last)}")
                else -> TrackingStatus(true, "Tracking healthy")
            }
        }
    }
}
