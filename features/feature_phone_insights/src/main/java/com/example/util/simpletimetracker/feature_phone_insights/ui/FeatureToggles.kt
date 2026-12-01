package com.example.util.simpletimetracker.feature_phone_insights.ui

import android.widget.LinearLayout
import androidx.fragment.app.Fragment
import com.example.util.simpletimetracker.feature_phone_insights.FeatureController
import com.example.util.simpletimetracker.feature_phone_insights.data.InsightsPrefs
import com.example.util.simpletimetracker.feature_phone_insights.domain.FeatureFlag
import com.example.util.simpletimetracker.feature_phone_insights.permissions.PermissionChecker
import com.google.android.material.switchmaterial.SwitchMaterial

/** One switch per heavy feature. All start on; a feature that keeps failing turns itself off. */
object FeatureToggles {

    fun render(fragment: Fragment, ui: Ui, container: LinearLayout, onChanged: () -> Unit) {
        val ctx = fragment.requireContext()
        val prefs = InsightsPrefs.get(ctx)
        val gate = prefs.gate
        val card = ui.card(container, "Optional features", "On by default so Sutra can show the full picture. Turn off anything you do not want.")
        FeatureFlag.values().forEach { flag ->
            val parentOff = flag.dependsOn?.let { !gate.isEnabled(it) } ?: false
            val toggle = SwitchMaterial(ctx).apply {
                text = flag.title
                textSize = Ui.BODY
                setTextColor(ui.textPrimary)
                minHeight = ui.dp(48)
                isEnabled = !parentOff
                isChecked = gate.isEnabled(flag)
                setOnCheckedChangeListener { v, checked ->
                    v.performHapticFeedback(android.view.HapticFeedbackConstants.VIRTUAL_KEY)
                    gate.setEnabled(flag, checked)
                    FeatureController.apply(ctx, flag, checked)
                    val missing = if (checked) flag.permissions.firstOrNull { !PermissionChecker(ctx).isGranted(it) } else null
                    if (missing != null) (fragment.activity as? PhoneInsightsActivity)?.open(WizardFragment.focusOn(missing))
                    onChanged()
                }
            }
            card.addView(toggle)
            card.addView(ui.muted(flag.description))
            if (gate.wasAutoDisabled(flag)) {
                card.addView(ui.muted("Turned off automatically after repeated errors. You can try again."))
            }
        }
    }
}
