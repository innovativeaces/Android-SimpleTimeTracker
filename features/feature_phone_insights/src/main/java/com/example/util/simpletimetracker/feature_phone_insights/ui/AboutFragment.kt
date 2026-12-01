package com.example.util.simpletimetracker.feature_phone_insights.ui

import android.content.Intent
import android.net.Uri
import android.widget.LinearLayout
import com.example.util.simpletimetracker.feature_phone_insights.data.InsightsPrefs

/** About and licenses. The GPL-3.0 licence of the time tracker underneath requires this to be easy to find. */
class AboutFragment : ScreenFragment<InsightsPrefs>() {

    override val screenTitle: String = "About and licenses"
    override val usesRange: Boolean = false

    override suspend fun load(fromMs: Long, toMs: Long, nowMs: Long): InsightsPrefs =
        InsightsPrefs.get(requireContext().applicationContext)

    override fun render(data: InsightsPrefs, container: LinearLayout) {
        val app = ui.card(container, "Sutra")
        app.addView(
            ui.muted(
                "Made by iTechFixr Infotech LLP. Sutra keeps your phone use and your timers on this phone. " +
                    "Nothing is sent anywhere unless you share a report yourself.",
            ),
        )

        val gpl = ui.card(container, "Free software, GPL-3.0")
        gpl.addView(
            ui.muted(
                "Sutra is built on Simple Time Tracker by Razeeman and contributors, and is released under the " +
                    "GNU General Public License version 3. You may use, study, change and share it under that licence. " +
                    "It comes with no warranty, to the extent the law allows.",
            ),
        )
        gpl.addView(ui.textButton("Read the licence (GPL-3.0)") { open(GPL_URL) })
        gpl.addView(ui.textButton("Get the source code") { open(SOURCE_URL) })
        gpl.addView(ui.textButton("Original Simple Time Tracker") { open(UPSTREAM_URL) })

        val libs = ui.card(container, "Open source libraries")
        libs.addView(
            ui.muted(
                "AndroidX and Jetpack (Room, WorkManager, Fragment, ViewPager2), Material Components, " +
                    "Dagger Hilt, Kotlin and kotlinx.coroutines, Apache License 2.0. The Play build also uses Google Play services " +
                    "location under its own terms.",
            ),
        )
    }

    private fun open(url: String) {
        runCatching { startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url))) }
    }

    private companion object {
        const val GPL_URL = "https://www.gnu.org/licenses/gpl-3.0.html"
        const val SOURCE_URL = "https://github.com/innovativeaces/Android-SimpleTimeTracker"
        const val UPSTREAM_URL = "https://github.com/Razeeman/Android-SimpleTimeTracker"
    }
}
