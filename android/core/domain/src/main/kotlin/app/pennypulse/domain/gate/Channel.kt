package app.pennypulse.domain.gate

/**
 * Where a request came from (LLD 03). Lives in :core:domain, not :core:actions, because the data layer
 * records it on saved rows later and may depend on domain only (LLD 01).
 */
enum class Channel { MANUAL, WIDGET, VOICE, CHAT, SMS, IMPORT, AGENT }
