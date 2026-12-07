package app.svitlograf.storage

import android.content.Context
import com.russhwolf.settings.SharedPreferencesSettings

/** The app's preferences: the SharedPreferences [PreferenceStorage.NAME], as every version. */
fun PreferenceStorage(ctx: Context): PreferenceStorage {
    val preferences = ctx.getSharedPreferences(PreferenceStorage.NAME, Context.MODE_PRIVATE)

    return PreferenceStorage(
        settings = SharedPreferencesSettings(preferences),
        legacyIntSet = { key ->
            preferences
                .getStringSet(key, emptySet())
                .orEmpty()
                .mapNotNull { it.toIntOrNull() }
                .toSet()
        },
    )
}
