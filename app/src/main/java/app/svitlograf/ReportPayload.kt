package app.svitlograf

import org.json.JSONArray
import org.json.JSONObject

internal object ReportPayload {
    const val PROJECT = "svitlo-d2578"
    const val ROOT = "projects/$PROJECT/databases/(default)/documents"
    const val ENDPOINT = "https://firestore.googleapis.com/v1/$ROOT:commit"
    val kinds = listOf("schedule", "network", "background", "widget", "performance", "crash", "other")
    private fun string(v: String) = JSONObject().put("stringValue", v)

    fun commit(uid: String, id: String, variant: String, category: Int, body: String): String {
        require(uid.matches(Regex("[A-Za-z0-9_-]{1,128}")))
        require(id.matches(Regex("[a-f0-9]{32}")))
        require(variant in listOf("proto", "play", "github"))
        require(body.length in 12..50_000)
        fun write(path: String, fields: JSONObject, at: String) = JSONObject()
            .put("update", JSONObject().put("name", "$ROOT/$path").put("fields", fields))
            .put("updateTransforms", JSONArray().put(JSONObject().put("fieldPath", at).put("setToServerValue", "REQUEST_TIME")))
        val report = JSONObject().put("schema", JSONObject().put("integerValue", "1"))
            .put("variant", string(variant)).put("category", string(kinds.getOrElse(category) { "other" }))
            .put("body", string(body))
        val gate = JSONObject().put("id", string(id))
        return JSONObject().put("writes", JSONArray()
            .put(write("reports/$id", report, "submittedAt").put("currentDocument", JSONObject().put("exists", false)))
            .put(write("reportLimits/$uid", gate, "at"))).toString()
    }

    fun confirmed(code: Int, body: String) = code == 200 && runCatching {
        val response = JSONObject(body)
        response.getJSONArray("writeResults").length() == 2 && response.getString("commitTime").isNotBlank()
    }.getOrDefault(false)
}
