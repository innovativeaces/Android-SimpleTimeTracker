package com.example.util.simpletimetracker.feature_phone_insights.ui

import android.app.DatePickerDialog
import android.content.res.ColorStateList
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.HorizontalScrollView
import android.widget.LinearLayout
import androidx.core.graphics.ColorUtils
import androidx.core.widget.NestedScrollView
import androidx.fragment.app.Fragment
import androidx.fragment.app.activityViewModels
import androidx.lifecycle.LiveData
import androidx.lifecycle.MutableLiveData
import androidx.lifecycle.ViewModel
import androidx.lifecycle.lifecycleScope
import androidx.swiperefreshlayout.widget.SwipeRefreshLayout
import com.example.util.simpletimetracker.feature_phone_insights.R
import com.example.util.simpletimetracker.feature_phone_insights.data.InsightsGraph
import com.example.util.simpletimetracker.feature_phone_insights.data.InsightsRepository
import com.example.util.simpletimetracker.feature_phone_insights.domain.RangeResolver
import com.example.util.simpletimetracker.feature_phone_insights.domain.RangeSelection
import com.example.util.simpletimetracker.feature_phone_insights.domain.RangeType
import com.google.android.material.chip.Chip
import com.google.android.material.chip.ChipGroup
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.time.Instant
import java.time.ZoneId
import java.util.Calendar

/** Range shared by all screens, so switching screens keeps the same period. */
class RangeViewModel : ViewModel() {

    private val state = MutableLiveData(RangeSelection())
    val selection: LiveData<RangeSelection> get() = state

    fun select(value: RangeSelection) {
        state.value = value
    }
}

/**
 * Common screen: optional range chips, pull-to-refresh, shimmer skeleton while loading,
 * friendly error state and a staggered fade-in once data arrives.
 */
abstract class ScreenFragment<T : Any> : Fragment() {

    protected val ui: Ui by lazy { Ui(requireContext()) }
    protected val rangeVm: RangeViewModel by activityViewModels()
    protected val repo: InsightsRepository by lazy { InsightsGraph.repository(requireContext()) }
    protected val zone: ZoneId = com.example.util.simpletimetracker.feature_phone_insights.domain.IndiaTime.ZONE

    private lateinit var content: LinearLayout
    private lateinit var swipe: SwipeRefreshLayout
    private var loadJob: Job? = null

    /** Called while the content scrolls, for parallax effects. */
    protected open fun onContentScrolled(scrollY: Int) = Unit

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        Motion.applyScreenTransitions(this)
    }

    abstract val screenTitle: String
    open val usesRange: Boolean = true

    protected abstract suspend fun load(fromMs: Long, toMs: Long, nowMs: Long): T

    protected abstract fun render(data: T, container: LinearLayout)

    override fun onCreateView(inflater: LayoutInflater, parent: ViewGroup?, state: Bundle?): View {
        return inflater.inflate(R.layout.pi_screen, parent, false)
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        content = view.findViewById(R.id.piContent)
        if (sharedElementEnterTransition != null) view.transitionName = SHARED_CONTAINER
        view.findViewById<NestedScrollView>(R.id.piScroll)
            .setOnScrollChangeListener { _: NestedScrollView, _, y, _, _ -> onContentScrolled(y) }
        swipe = view.findViewById(R.id.piSwipe)
        swipe.setColorSchemeColors(ui.accent)
        swipe.setProgressBackgroundColorSchemeColor(ui.cardColor)
        swipe.setOnRefreshListener { refresh() }
        val rangeScroll = view.findViewById<HorizontalScrollView>(R.id.piRangeScroll)
        if (usesRange) {
            buildRangeChips(view.findViewById(R.id.piRangeGroup))
            rangeVm.selection.observe(viewLifecycleOwner) { refresh() }
        } else {
            rangeScroll.visibility = View.GONE
            refresh()
        }
    }

    override fun onResume() {
        super.onResume()
        (activity as? PhoneInsightsActivity)?.setScreenTitle(screenTitle)
        if (this::content.isInitialized && content.childCount == 0) refresh()
    }

    protected fun refresh() {
        if (!isAdded || view == null) return
        loadJob?.cancel()
        if (content.childCount == 0) ui.skeleton(content)
        loadJob = viewLifecycleOwner.lifecycleScope.launch {
            try {
                val now = System.currentTimeMillis()
                val range = RangeResolver.resolve(rangeVm.selection.value ?: RangeSelection(), now, zone)
                val data = withContext(Dispatchers.IO) { load(range.fromMs, range.toMs, now) }
                content.removeAllViews()
                render(data, content)
                onContentScrolled(0)
                ui.staggerIn(content)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                content.removeAllViews()
                ui.emptyState(content, R.drawable.ic_info_24px, "Something went wrong. Pull down to try again.")
            } finally {
                swipe.isRefreshing = false
            }
        }
    }

    private fun buildRangeChips(group: ChipGroup) {
        group.removeAllViews()
        val current = rangeVm.selection.value?.type ?: RangeType.TODAY
        RangeType.values().forEach { type ->
            val chip = Chip(requireContext()).apply {
                text = type.label
                isCheckable = true
                isCheckedIconVisible = false
                minHeight = ui.dp(40)
                chipStrokeWidth = 0f
                chipBackgroundColor = ColorStateList(
                    arrayOf(intArrayOf(android.R.attr.state_checked), intArrayOf()),
                    intArrayOf(ui.accent, ColorUtils.setAlphaComponent(ui.textPrimary, CHIP_IDLE_ALPHA)),
                )
                setTextColor(
                    ColorStateList(
                        arrayOf(intArrayOf(android.R.attr.state_checked), intArrayOf()),
                        intArrayOf(ui.onAccent, ui.textPrimary),
                    ),
                )
                isChecked = type == current
                setOnClickListener {
                    Motion.haptic(it)
                    onRangeChipClicked(type)
                }
            }
            group.addView(chip)
        }
    }

    private fun onRangeChipClicked(type: RangeType) {
        if (type == RangeType.CUSTOM) pickCustomRange() else rangeVm.select(RangeSelection(type))
    }

    private fun pickCustomRange() {
        pickDate("Start date") { from ->
            pickDate("End date") { to -> rangeVm.select(RangeSelection(RangeType.CUSTOM, from, to)) }
        }
    }

    private fun pickDate(title: String, onPicked: (Long) -> Unit) {
        val cal = Calendar.getInstance()
        DatePickerDialog(
            requireContext(),
            { _, y, m, d ->
                val ms = com.example.util.simpletimetracker.feature_phone_insights.domain.IndiaTime.startOfDay(java.time.LocalDate.of(y, m + 1, d))
                onPicked(ms)
            },
            cal.get(Calendar.YEAR), cal.get(Calendar.MONTH), cal.get(Calendar.DAY_OF_MONTH),
        ).apply {
            setTitle(title)
            show()
        }
    }

    protected fun dateText(ms: Long): String =
        com.example.util.simpletimetracker.feature_phone_insights.domain.IndiaTime.toLocalDate(ms).toString()

    companion object {
        const val SHARED_CONTAINER = "pi_shared_container"
        private const val CHIP_IDLE_ALPHA = 20
    }
}
