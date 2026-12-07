package app.svitlograf.model

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.int
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.long
import kotlinx.serialization.json.put

/** One published app version from the update feed (`latest.json`). */
data class Release(
    val versionCode: Int,
    val versionName: String,
    val file: String,
    val bytes: Long,
    val sha256: String,
    val notes: Map<String, String>,
) {
    companion object {
        /** Throws [IllegalArgumentException] when the JSON is malformed or lacks a required key. */
        fun parse(json: String): Release {
            val root = Json.parseToJsonElement(json).jsonObject
            val file = root.required("file").content
            require(file.matches(APK_FILE_NAME)) { "bad file name" }

            return Release(
                versionCode = root.required("versionCode").int,
                versionName = root.required("versionName").content,
                file = file,
                bytes = root.required("bytes").long,
                sha256 = root.required("sha256").content.lowercase(),
                notes = (root["notes"] as? JsonObject)
                    ?.mapValues { it.value.jsonPrimitive.content }
                    .orEmpty(),
            )
        }

        /**
         * A plain file name, so a tampered feed can't point the download outside the updates
         * directory.
         */
        private val APK_FILE_NAME = Regex("[A-Za-z0-9._-]+\\.apk")

        private fun JsonObject.required(key: String): JsonPrimitive =
            requireNotNull(this[key] as? JsonPrimitive) { "missing $key" }
    }

    fun notes(language: String): String? = notes[language] ?: notes["en"]

    fun toJson(): String = buildJsonObject {
        put("versionCode", versionCode)
        put("versionName", versionName)
        put("file", file)
        put("bytes", bytes)
        put("sha256", sha256)
        put("notes", buildJsonObject { notes.forEach { (language, text) -> put(language, text) } })
    }.toString()
}
