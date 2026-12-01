package com.example.util.simpletimetracker.sutra

/** One ready-made activity. [colorId] indexes the app palette (see ColorMapper). */
data class PresetActivity(val name: String, val icon: String, val colorId: Int)

data class PresetGroup(val name: String, val colorId: Int, val activities: List<PresetActivity>)

/** Starter activities for iTechFixr staff: cybersecurity training, IT services and self-development. */
object SutraPresets {

    private const val BLUE = 6
    private const val INDIGO = 5
    private const val LIGHT_BLUE = 7
    private const val CYAN = 8
    private const val PURPLE = 3
    private const val DEEP_PURPLE = 4
    private const val TEAL = 9
    private const val GREEN = 10
    private const val LIGHT_GREEN = 11
    private const val ORANGE = 15
    private const val AMBER = 14
    private const val BROWN = 17
    private const val BLUE_GREY = 18

    val groups: List<PresetGroup> = listOf(
        PresetGroup(
            "Work", BLUE,
            listOf(
                PresetActivity("Meeting", "ic_groups_24px", BLUE),
                PresetActivity("Client Call", "ic_call_24px", LIGHT_BLUE),
                PresetActivity("Office Work", "ic_business_center_24px", INDIGO),
                PresetActivity("Remote / Home Work", "ic_home_24px", CYAN),
                PresetActivity("Commute / Travel", "ic_directions_car_24px", BLUE_GREY),
                PresetActivity("Documentation", "ic_description_24px", INDIGO),
                PresetActivity("Email & WhatsApp", "ic_email_24px", LIGHT_BLUE),
            ),
        ),
        PresetGroup(
            "Learning", PURPLE,
            listOf(
                PresetActivity("Training / Workshop", "ic_school_24px", PURPLE),
                PresetActivity("Learning / Study", "ic_menu_book_24px", DEEP_PURPLE),
                PresetActivity("Lab / Practice", "ic_science_24px", PURPLE),
            ),
        ),
        PresetGroup(
            "Health", GREEN,
            listOf(
                PresetActivity("Gym / Exercise", "ic_fitness_center_24px", GREEN),
                PresetActivity("Break", "ic_free_breakfast_24px", LIGHT_GREEN),
                PresetActivity("Washroom / Break", "ic_wc_24px", GREEN),
                PresetActivity("Lunch", "ic_restaurant_24px", AMBER),
                PresetActivity("Tea break", "ic_local_cafe_24px", BROWN),
                PresetActivity("Sleep", "ic_airline_seat_individual_suite_24px", TEAL),
            ),
        ),
        PresetGroup(
            "Personal", ORANGE,
            listOf(
                PresetActivity("Family", "ic_family_restroom_24px", ORANGE),
                PresetActivity("Personal Time", "ic_self_improvement_24px", AMBER),
                PresetActivity("Errands", "ic_shopping_cart_24px", BROWN),
            ),
        ),
    )

    /** Added for people who already had the first set (the picker tops these up once). */
    val offPhoneExtras: List<PresetActivity> = listOf(
        PresetActivity("Washroom / Break", "ic_wc_24px", GREEN),
        PresetActivity("Lunch", "ic_restaurant_24px", AMBER),
        PresetActivity("Tea break", "ic_local_cafe_24px", BROWN),
    )

    val activityCount: Int get() = groups.sumOf { it.activities.size }
}
