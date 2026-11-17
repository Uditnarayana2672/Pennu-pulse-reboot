package app.pennypulse.domain.budget

/** What the bell sheet shows (S-HO-14: a read-only preview in Phase 1). */
data class ReminderInfo(val timeLocal: String?, val intention: String?, val streakDays: Int, val longest: Int, val freezeCoveredYesterday: Boolean)

/** One screenful for Home (was `HomeData` in :core:data, P8 part D). */
data class HomeView(val model: HomeModel?, val hasProfile: Boolean, val loggedToday: Boolean, val reminder: ReminderInfo)
