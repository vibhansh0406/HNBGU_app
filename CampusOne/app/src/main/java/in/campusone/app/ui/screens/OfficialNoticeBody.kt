package `in`.campusone.app.ui.screens

/** Suppress the old ingestion template in cached notices without changing the record or read state. */
internal fun cleanOfficialNoticeBody(body: String): String {
    val text = body.replace("\r\n", "\n").trim()
    if ("\n\nClassification: " !in text || "\nOfficial source: " !in text) return text
    val source = text.substringBefore("\n\nClassification: ").trim()
    return when {
        source == "The official PDF copy is attached and available from this notice." -> ""
        source.startsWith("HNBGU listed this notice without a downloadable PDF copy") -> ""
        source.startsWith("The HNBGU listing did not include a document link.") -> ""
        else -> source
    }
}
