package `in`.campusone.app.data.remote

data class OwnerSecurityAlert(
    val id: String,
    val kind: String,
    val title: String,
    val detail: String,
    val createdAt: Long,
    val readAt: Long?
)

data class OwnerSecurityPage(val rows: List<OwnerSecurityAlert>, val more: Boolean)
