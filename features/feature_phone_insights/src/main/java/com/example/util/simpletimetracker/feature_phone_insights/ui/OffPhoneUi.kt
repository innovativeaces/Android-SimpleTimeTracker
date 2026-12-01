package com.example.util.simpletimetracker.feature_phone_insights.ui

import android.app.TimePickerDialog
import android.content.res.ColorStateList
import android.text.InputFilter
import android.text.InputType
import android.view.inputmethod.EditorInfo
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.Toast
import androidx.core.graphics.ColorUtils
import androidx.fragment.app.Fragment
import androidx.lifecycle.lifecycleScope
import com.example.util.simpletimetracker.feature_phone_insights.domain.ActivityNames
import com.example.util.simpletimetracker.feature_phone_insights.domain.Formatters
import com.example.util.simpletimetracker.feature_phone_insights.domain.IndiaTime
import com.example.util.simpletimetracker.feature_phone_insights.domain.OffPhone
import com.example.util.simpletimetracker.feature_phone_insights.domain.TimeSpan
import com.example.util.simpletimetracker.feature_phone_insights.domain.TimerBlock
import com.example.util.simpletimetracker.feature_phone_insights.habit.HabitBridge
import com.example.util.simpletimetracker.feature_phone_insights.habit.PickerActivity
import com.google.android.material.bottomsheet.BottomSheetDialog
import com.google.android.material.chip.Chip
import com.google.android.material.chip.ChipGroup
import kotlinx.coroutines.launch

/** What the Today tab needs to let people record what they did off the phone. */
data class OffPhoneState(
    val activities: List<PickerActivity>,
    /** Every manual block of the Sutra day (finished and running), used to avoid overlapping saves. */
    val blocks: List<TimerBlock>,
    val dayStartMs: Long,
    val nowMs: Long,
) {
    val running: TimerBlock? get() = blocks.filter { it.running }.maxByOrNull { it.startMs }
}

/** "Now doing" quick switch and the "What were you doing?" sheet. Typed names and chips both end up as normal timer records. */
object OffPhoneUi {

    const val TYPE_HINT = "Type what you did"
    const val FIELD_TAG = "type_field"
    const val SAVE_LABEL = "Save"
    private const val CHIP_ALPHA = 60
    private const val PULSE = 1.08f
    private const val PULSE_MS = 90L
    private const val MIN_TOUCH_DP = 48
    private const val OPAQUE = 0xFF000000.toInt()

    fun nowDoingCard(fragment: Fragment, ui: Ui, container: LinearLayout, state: OffPhoneState, reload: () -> Unit) {
        val running = state.running
        val subtitle = if (running == null) {
            "Tap what you are doing now"
        } else {
            running.name + " since " + IndiaTime.timeShort(running.startMs) + " (" + Formatters.duration(state.nowMs - running.startMs) + ")"
        }
        val body = ui.card(container, "Now doing", subtitle)
        val group = chipGroup(ui, singleLine = true)
        state.activities.forEach { a ->
            val chip = activityChip(ui, a, checked = running?.typeId == a.id)
            chip.setOnClickListener { v ->
                Motion.haptic(v)
                v.animate().scaleX(PULSE).scaleY(PULSE).setDuration(PULSE_MS)
                    .withEndAction { v.animate().scaleX(1f).scaleY(1f).setDuration(PULSE_MS).start() }.start()
                fragment.viewLifecycleOwner.lifecycleScope.launch {
                    HabitBridge.switchTo(a.id)
                    reload()
                }
            }
            group.addView(chip)
        }
        if (running != null) {
            group.addView(
                Chip(ui.context).apply {
                    text = "Stop"
                    isCheckable = false
                    chipBackgroundColor = ColorStateList.valueOf(ui.secondaryContainer)
                    setTextColor(ui.textPrimary)
                    setOnClickListener { v ->
                        Motion.haptic(v)
                        fragment.viewLifecycleOwner.lifecycleScope.launch {
                            HabitBridge.stopAll()
                            reload()
                        }
                    }
                },
            )
        }
        // One scrolling row keeps the card short, so the timeline stays on screen.
        body.addView(
            android.widget.HorizontalScrollView(ui.context).apply {
                isHorizontalScrollBarEnabled = false
                addView(group)
            },
        )
        body.addView(ui.spacer(Ui.SPACE_2))
        body.addView(
            typedField(ui) { typed ->
                fragment.viewLifecycleOwner.lifecycleScope.launch {
                    val id = HabitBridge.activityForTypedName(typed)
                    if (id == 0L) {
                        toast(ui, "Type a name with letters or numbers")
                    } else {
                        HabitBridge.switchTo(id)
                        reload()
                    }
                }
            },
        )
    }

    /** Opens the sheet for a gap (new record for that stretch) or, with [existing], to change a recorded block. */
    @Suppress("LongMethod")
    fun openSheet(fragment: Fragment, ui: Ui, state: OffPhoneState, span: TimeSpan, existing: TimerBlock?, reload: () -> Unit) {
        val dialog = BottomSheetDialog(ui.context)
        val root = LinearLayout(ui.context).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(ui.dp(Ui.SPACE_3), ui.dp(Ui.SPACE_3), ui.dp(Ui.SPACE_3), ui.dp(Ui.SPACE_3))
        }
        root.addView(ui.text(if (existing == null) "What were you doing?" else "Change activity or times", Ui.HEADLINE, bold = true))
        var start = span.startMs
        var end = span.endMs
        var chosen: PickerActivity? = state.activities.firstOrNull { it.id == existing?.typeId }
        val group = chipGroup(ui)
        state.activities.forEach { a ->
            val chip = activityChip(ui, a, checked = a.id == chosen?.id)
            chip.setOnClickListener {
                Motion.haptic(it)
                chosen = a
            }
            group.addView(chip)
        }
        root.addView(ui.spacer(Ui.SPACE_2))
        root.addView(group)
        var saveAction: () -> Unit = { }
        val field = typedField(ui) { saveAction() }
        root.addView(ui.spacer(Ui.SPACE_2))
        root.addView(field)
        val startBtn = ui.textButton("") { }
        val endBtn = ui.textButton("") { }
        fun refreshButtons() {
            startBtn.text = "From " + IndiaTime.timeShort(start)
            endBtn.text = "To " + IndiaTime.timeShort(end)
        }
        fun pick(current: Long, apply: (Long) -> Unit) {
            val cal = java.util.Calendar.getInstance(java.util.TimeZone.getTimeZone(IndiaTime.ZONE)).apply { timeInMillis = current }
            TimePickerDialog(
                ui.context,
                { _, h, m ->
                    apply(OffPhone.timeOnSutraDay(state.dayStartMs, h, m))
                    refreshButtons()
                },
                cal.get(java.util.Calendar.HOUR_OF_DAY),
                cal.get(java.util.Calendar.MINUTE),
                false,
            ).show()
        }
        startBtn.setOnClickListener { pick(start) { start = it } }
        endBtn.setOnClickListener { pick(end) { end = it } }
        refreshButtons()
        root.addView(
            LinearLayout(ui.context).apply {
                addView(startBtn)
                addView(endBtn)
            },
        )
        var saving = false
        saveAction = {
            if (!saving) {
                saving = true
                val typed = field.findViewWithTag<EditText>(FIELD_TAG).text.toString()
                fragment.viewLifecycleOwner.lifecycleScope.launch {
                    val typeId = if (typed.isNotBlank()) HabitBridge.activityForTypedName(typed) else chosen?.id ?: 0L
                    val problem = when {
                        typeId == 0L -> if (typed.isNotBlank()) "Type a name with letters or numbers" else "Pick or type what you did"
                        end <= start -> "The end time must be after the start time"
                        end > state.nowMs -> "That time has not happened yet"
                        else -> null
                    }
                    if (problem != null) {
                        saving = false
                        toast(ui, problem)
                    } else {
                        toast(ui, save(typeId, start, end, existing, state))
                        dialog.dismiss()
                        reload()
                    }
                }
            }
        }
        root.addView(ui.primaryButton(SAVE_LABEL) { saveAction() })
        dialog.setContentView(android.widget.ScrollView(ui.context).apply { addView(root) })
        dialog.show()
    }

    /** Saves without overlapping other blocks: only the free part is kept. Returns what to tell the person. */
    private suspend fun save(typeId: Long, start: Long, end: Long, existing: TimerBlock?, state: OffPhoneState): String {
        val editing = existing?.takeIf { it.recordId != 0L }
        // Read the blocks again: a quick double tap or Enter must not save the same range twice.
        val latest = HabitBridge.blocks(state.dayStartMs, state.nowMs).ifEmpty { state.blocks }
        val others = latest.filter { editing == null || it.recordId != editing.recordId }
        if (editing != null) {
            val taken = others.map { TimeSpan(it.startMs, if (it.running) state.nowMs else it.endMs) }
            val parts = OffPhone.freeParts(TimeSpan(start, end), taken)
            val best = parts.maxByOrNull { it.durationMs } ?: return "Nothing changed: that time is already recorded"
            HabitBridge.updateRecord(editing.recordId, typeId, best.startMs, best.endMs)
            return if (parts.size == 1 && best.startMs == start && best.endMs == end) "Saved" else "Saved, trimmed so it does not overlap"
        }
        val saved = HabitBridge.saveRange(typeId, start, end, others, state.nowMs)
        val savedMs = saved.sumOf { it.durationMs }
        return when {
            savedMs == 0L -> "Nothing saved: that time is already recorded"
            savedMs < end - start -> "Saved " + Formatters.duration(savedMs) + ", trimmed around what you already recorded"
            else -> "Saved"
        }
    }

    private fun chipGroup(ui: Ui, singleLine: Boolean = false) = ChipGroup(ui.context).apply {
        isSingleSelection = true
        isSingleLine = singleLine
        chipSpacingHorizontal = ui.dp(Ui.SPACE_2)
    }

    private fun activityChip(ui: Ui, a: PickerActivity, checked: Boolean) = Chip(ui.context).apply {
        text = a.name
        isCheckable = true
        isChecked = checked
        minHeight = ui.dp(MIN_TOUCH_DP)
        chipBackgroundColor = ColorStateList.valueOf(ColorUtils.setAlphaComponent(a.colorArgb or OPAQUE, CHIP_ALPHA))
        setTextColor(ui.textPrimary)
    }

    /** Single-line field, 40 characters at most, Enter saves. */
    private fun typedField(ui: Ui, onSave: (String) -> Unit): LinearLayout {
        val wrap = LinearLayout(ui.context)
        val edit = EditText(ui.context).apply {
            tag = FIELD_TAG
            hint = TYPE_HINT
            setSingleLine()
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_CAP_SENTENCES
            imeOptions = EditorInfo.IME_ACTION_DONE
            filters = arrayOf(InputFilter.LengthFilter(ActivityNames.MAX_LENGTH))
            setTextColor(ui.textPrimary)
            setHintTextColor(ui.textMuted)
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
            setOnEditorActionListener { v, action, event ->
                // A hardware Enter reports both key down and key up: only the first one saves.
                if (event != null && event.action != android.view.KeyEvent.ACTION_DOWN) return@setOnEditorActionListener true
                if (action == EditorInfo.IME_ACTION_DONE || event != null) {
                    onSave(v.text.toString())
                    true
                } else {
                    false
                }
            }
        }
        wrap.addView(edit)
        return wrap
    }

    private fun toast(ui: Ui, message: String) = Toast.makeText(ui.context, message, Toast.LENGTH_SHORT).show()
}
