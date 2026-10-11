package app.pennypulse.core.database

/**
 * Every table keeps its `user_id` column so export and a future sync stay compatible with the deployed
 * schema, but there is exactly one user per device: it is written with this constant and never used as a
 * query predicate (architecture F'4 #1).
 */
object LocalUser {
    const val ID = "00000000-0000-4000-8000-000000000001"
}
