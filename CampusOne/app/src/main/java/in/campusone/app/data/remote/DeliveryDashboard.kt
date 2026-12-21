package `in`.campusone.app.data.remote

data class DigestFailure(val id: String, val title: String, val attempts: Int)
data class StudyDraft(val id: String, val subject: String, val scope: String, val source: String,
    val body: String, val failed: Boolean, val manual: Boolean, val provider: String, val model: String)
data class DeliveryDashboard(
    val paused: Boolean, val draftsPaused: Boolean, val pending: Int, val failed: Int,
    val accepted: Int, val inboxOnly: Int, val waiting: Int,
    val failures: List<DigestFailure>, val drafts: List<StudyDraft>,
    val history: List<Pair<String, String>>
)

internal fun decodeDeliveryDashboard(data: Map<*, *>): DeliveryDashboard {
    fun count(key: String) = (data[key] as Number).toInt()
    fun rows(key: String): List<org.json.JSONObject> {
        val array = data[key] as org.json.JSONArray
        return List(array.length()) { array.getJSONObject(it) }
    }
    return DeliveryDashboard(data["paused"] as Boolean, data["drafts_paused"] as Boolean,
        count("pending"), count("failed"), count("accepted"), count("inbox_only"), count("waiting"),
        rows("failures").map {
            DigestFailure(it.getString("id"), it.optString("title"), it.getInt("attempts"))
        },
        rows("drafts").map {
            val courses = it.optJSONArray("courses")
            val scope = if (courses == null) "" else
                List(courses.length()) { index -> courses.optString(index) }.joinToString()
            StudyDraft(it.getString("id"), it.getString("subject"),
                scope + " · " + it.optString("semesters").trim('[', ']'),
                it.getString("source_url"), it.optString("body"), it.getString("state") == "FAILED", it.optBoolean("manual"),
                it.optString("provider"), it.optString("model"))
        },
        rows("history").map { it.getString("action") to it.getString("created_at") }
    )
}
