package app.pennypulse.core.ui.components

import androidx.compose.runtime.compositionLocalOf

/**
 * True while a screen runs as a lock-safe quick add (PP-D21, LLD 17 §5): adding works, but nothing that shows balances, budgets or past
 * records does. The quick-add window (app shortcuts) provides true when the app lock is on; the main app never does.
 */
val LocalLockSafe = compositionLocalOf { false }
