package com.example.util.simpletimetracker.feature_phone_insights.ui

import android.widget.LinearLayout
import androidx.fragment.app.Fragment
import com.example.util.simpletimetracker.feature_phone_insights.FeatureController
import com.example.util.simpletimetracker.feature_phone_insights.FeatureFlags
import com.example.util.simpletimetracker.feature_phone_insights.data.InsightsPrefs
import com.example.util.simpletimetracker.feature_phone_insights.domain.FeatureFlag
import com.example.util.simpletimetracker.feature_phone_insights.permissions.PermissionChecker
import com.google.android.material.switchmaterial.SwitchMaterial

/** One switch per heavy feature, all on by default. Turning one on later asks for exactly what it needs, one page at a time. */
object FeatureToggles {

    /**
     * [beforeConsent] true: used on the consent screen. Only the saved choice changes: nothing starts and no
     * permission screen opens until the user has agreed.
     */
    fun render(fragment: Fragment, ui: Ui, container: LinearLayout, beforeConsent: Boolean = false, onChanged: () -> Unit) {
        val ctx = fragment.requireContext()
        val prefs = InsightsPrefs.get(ctx)
        val gate = prefs.gate
        val card = if (beforeConsent) {
            ui.card(container, "Choose what Sutra may collect", "These are all ON. Switch off anything you do not want; you can change this any time in Settings. After you tap Start, Sutra asks Android for the permissions of the features that are on, one page at a time.")
        } else {
            ui.card(container, "Optional features", "Switch one on and Sutra asks for just the permission it needs, on its own page. Turn it off any time.")
        }
        FeatureFlag.values().forEach { flag ->
            val parentOff = flag.dependsOn?.let { !gate.isEnabled(it) } ?: false
            val toggle = SwitchMaterial(ctx).apply {
                Ui(context).tintSwitch(this)
                text = flag.title
                textSize = Ui.BODY
                setTextColor(ui.textPrimary)
                minHeight = ui.dp(48)
                isEnabled = !parentOff
                isChecked = gate.isEnabled(flag)
                setOnCheckedChangeListener { v, checked ->
                    v.performHapticFeedback(android.view.HapticFeedbackConstants.VIRTUAL_KEY)
                    gate.setEnabled(flag, checked)
                    if (!beforeConsent) {
                        val missing = if (checked) FeatureFlags.firstStep(flag, PermissionChecker(ctx)::isGranted) else null
                        if (missing != null) {
                            // The feature starts only after its permission page succeeds.
                            (fragment.activity as? PhoneInsightsActivity)?.openStep(PermissionStepFragment.of(missing, flag))
                        } else {
                            FeatureController.apply(ctx, flag, checked)
                        }
                    }
                    onChanged()
                }
            }
            card.addView(toggle)
            card.addView(ui.muted(flag.description))
            val needs = if (!beforeConsent && gate.isEnabled(flag)) firstMissingRequired(ctx, flag) else null
            if (needs != null) {
                card.addView(
                    ui.textButton("Needs permission - tap to allow") {
                        (fragment.activity as? PhoneInsightsActivity)?.openStep(PermissionStepFragment.of(needs, flag))
                    },
                )
            }
            if (gate.wasAutoDisabled(flag)) {
                card.addView(ui.muted("Turned off automatically after repeated errors. You can try again."))
            }
        }
    }

    private fun firstMissingRequired(ctx: android.content.Context, flag: FeatureFlag) =
        flag.required.firstOrNull { !PermissionChecker(ctx).isGranted(it) }
}
