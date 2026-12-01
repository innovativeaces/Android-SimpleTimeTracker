-dontobfuscate

-ignorewarnings
-dontwarn

# The UI tests switch the Sutra-first launch off through this setter, which nothing in the app itself calls.
-keep class com.example.util.simpletimetracker.feature_phone_insights.data.InsightsPrefs { *; }
