package app.svitlograf.storage

import com.russhwolf.settings.NSUserDefaultsSettings
import platform.Foundation.NSUserDefaults

/** The preferences in the App Group suite shared by the iOS app and its extensions. */
fun PreferenceStorage(groupId: String): PreferenceStorage =
    PreferenceStorage(NSUserDefaultsSettings(NSUserDefaults(suiteName = groupId)))
