package `in`.campusone.app.data.preferences

enum class DashboardSection { NEXT_CLASS, TODAY, ATTENDANCE, NOTICES, DEADLINES, EVENTS, QUICK_ACTIONS }

enum class HomeShortcut { ASSIGNMENTS, EXAMS, NOTES, LOST_FOUND, DIRECTORY }

private val DEFAULT_SHORTCUTS = listOf(
    HomeShortcut.ASSIGNMENTS,
    HomeShortcut.EXAMS,
    HomeShortcut.NOTES,
    HomeShortcut.LOST_FOUND
)

data class DashboardPrefs(
    val order: List<DashboardSection> = DashboardSection.entries,
    val hidden: Set<DashboardSection> = emptySet(),
    val shortcuts: List<HomeShortcut> = DEFAULT_SHORTCUTS
) {
    val visibleSections: List<DashboardSection>
        get() = order.filterNot { it in hidden }

    fun isVisible(section: DashboardSection): Boolean = section !in hidden

    fun withSectionVisible(section: DashboardSection, visible: Boolean): DashboardPrefs =
        copy(hidden = if (visible) hidden - section else hidden + section)

    fun moveSection(section: DashboardSection, delta: Int): DashboardPrefs {
        val current = order.toMutableList()
        val from = current.indexOf(section)
        if (from < 0) return this
        val to = (from + delta).coerceIn(0, current.lastIndex)
        if (from == to) return this
        current.removeAt(from)
        current.add(to, section)
        return copy(order = current)
    }

    fun toggleShortcut(shortcut: HomeShortcut): DashboardPrefs {
        if (shortcut in shortcuts) return copy(shortcuts = shortcuts - shortcut)
        if (shortcuts.size >= MAX_SHORTCUTS) return this
        return copy(shortcuts = shortcuts + shortcut)
    }

    companion object {
        const val MAX_SHORTCUTS = 4

        fun decode(order: String?, hidden: String?, shortcuts: String?): DashboardPrefs {
            val parsedOrder = order?.split(',')
                ?.mapNotNull { name -> DashboardSection.entries.firstOrNull { it.name == name } }
                ?.distinct()
                .orEmpty()
            val completeOrder = parsedOrder + DashboardSection.entries.filterNot { it in parsedOrder }
            val parsedHidden = hidden?.split(',')
                ?.mapNotNull { name -> DashboardSection.entries.firstOrNull { it.name == name } }
                ?.toSet()
                .orEmpty()
            val parsedShortcuts = if (shortcuts == null) {
                DEFAULT_SHORTCUTS
            } else {
                shortcuts.split(',')
                    .mapNotNull { name -> HomeShortcut.entries.firstOrNull { it.name == name } }
                    .distinct()
                    .take(MAX_SHORTCUTS)
            }
            return DashboardPrefs(
                order = completeOrder,
                hidden = parsedHidden,
                shortcuts = parsedShortcuts
            )
        }

        fun encodeOrder(order: List<DashboardSection>): String = order.joinToString(",") { it.name }

        fun encodeHidden(hidden: Set<DashboardSection>): String = hidden.joinToString(",") { it.name }

        fun encodeShortcuts(shortcuts: List<HomeShortcut>): String = shortcuts.joinToString(",") { it.name }
    }
}
