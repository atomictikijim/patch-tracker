package com.prolocity.patchtracker

import android.content.Context

// Small SharedPreferences-backed settings holder - a plain boolean doesn't warrant pulling in
// DataStore alongside this project's short, hand-curated dependency list.
class AppSettings(context: Context) {
    private val prefs = context.getSharedPreferences("patch_tracker_settings", Context.MODE_PRIVATE)

    var useSdCardForAwardPhotos: Boolean
        get() = prefs.getBoolean(KEY_USE_SD_CARD, false)
        set(value) = prefs.edit().putBoolean(KEY_USE_SD_CARD, value).apply()

    // League reporting. The URL is the Apps Script Web App's /exec URL; the token identifies this
    // device to the report and is per rep (never one shared league token). Both are set by the
    // owner and only matter when a rep chooses to sync.
    var syncEndpointUrl: String
        get() = prefs.getString(KEY_SYNC_ENDPOINT, "").orEmpty()
        set(value) = prefs.edit().putString(KEY_SYNC_ENDPOINT, value.trim()).apply()

    var syncToken: String
        get() = prefs.getString(KEY_SYNC_TOKEN, "").orEmpty()
        set(value) = prefs.edit().putString(KEY_SYNC_TOKEN, value.trim()).apply()

    // Who this phone reports as. The token already identifies the device to the sheet; these say
    // which person and division the phone belongs to, so each upload can be labelled ("Dana ·
    // 012") and an award logged without a division still lands on the rep's own tab. Both are
    // optional — blank falls back to the name the league owner set for the token.
    var syncReporterName: String
        get() = prefs.getString(KEY_SYNC_REPORTER_NAME, "").orEmpty()
        set(value) = prefs.edit().putString(KEY_SYNC_REPORTER_NAME, value.trim()).apply()

    // A division rep is also a roster player, and that 5-digit number is unique league-wide — the
    // one identity the sheet can trust, unlike a typed name. Blank is allowed and simply means the
    // sheet falls back to the token's name and the id on its own.
    var syncReporterPlayerNumber: String
        get() = prefs.getString(KEY_SYNC_REPORTER_PLAYER_NUMBER, "").orEmpty()
        set(value) = prefs.edit().putString(KEY_SYNC_REPORTER_PLAYER_NUMBER, value.trim()).apply()

    // The divisions this phone reports for, in the order the rep entered them. Stored comma-joined
    // under its own key, so a phone upgraded from the single-division build keeps the division it
    // used to declare (read from the old key when the new one is empty).
    var syncReporterDivisions: List<String>
        get() {
            val stored = prefs.getString(KEY_SYNC_REPORTER_DIVISIONS, "").orEmpty()
            val entered = stored.split(',').map { it.trim() }.filter { it.isNotEmpty() }
            val legacy = prefs.getString(KEY_SYNC_REPORTER_DIVISION, "").orEmpty().trim()
            return if (entered.isEmpty() && legacy.isNotEmpty()) listOf(legacy) else entered
        }
        set(value) = prefs.edit()
            .putString(KEY_SYNC_REPORTER_DIVISIONS, value.joinToString(","))
            .apply()

    companion object {
        private const val KEY_USE_SD_CARD = "use_sd_card_for_award_photos"
        private const val KEY_SYNC_ENDPOINT = "sync_endpoint_url"
        private const val KEY_SYNC_TOKEN = "sync_token"
        private const val KEY_SYNC_REPORTER_NAME = "sync_reporter_name"
        private const val KEY_SYNC_REPORTER_PLAYER_NUMBER = "sync_reporter_player_number"
        private const val KEY_SYNC_REPORTER_DIVISIONS = "sync_reporter_divisions"
        // Only read, to carry an upgraded phone's single declared division over.
        private const val KEY_SYNC_REPORTER_DIVISION = "sync_reporter_division"
    }
}
