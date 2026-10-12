package app.pennypulse.core.ui.preview

import app.pennypulse.core.ui.components.IconResolver
import app.pennypulse.domain.repo.IconChoice
import app.pennypulse.domain.repo.IconRenderer

/**
 * Token -> glyph pairs copied from the deployed icon_asset seed, for previews and screenshot tests ONLY.
 * The app resolves icons from the database (ADR-10); never use this in production code paths.
 */
object DevIcons {
    private val pairs = mapOf(
        "tabler:utensils" to "tools-kitchen-2", "tabler:basket" to "basket", "tabler:bus" to "bus", "tabler:home" to "home",
        "tabler:bolt" to "bolt", "tabler:heart" to "heart", "tabler:sparkles" to "sparkles", "tabler:cart" to "shopping-cart",
        "tabler:film" to "movie", "tabler:book" to "book", "tabler:receipt" to "receipt", "tabler:dots" to "dots",
        "tabler:question" to "question-mark", "tabler:wallet" to "wallet", "tabler:laptop" to "device-laptop",
        "tabler:undo" to "arrow-back-up",
        "tabler:gift" to "gift", "tabler:users" to "users", "tabler:mobile" to "device-mobile", "tabler:cafe" to "coffee",
        "tabler:building-bank" to "building-bank", "tabler:cash" to "cash", "tabler:device-mobile" to "device-mobile",
        "tabler:fuel" to "gas-station", "tabler:pets" to "paw", "tabler:fitness" to "barbell", "tabler:flight" to "plane",
    )

    val choices: List<IconChoice> = pairs.map { (token, glyph) ->
        IconChoice(token, "tabler", IconRenderer.GlyphFont, "ti ti-$glyph", glyph.replace('-', ' ').replaceFirstChar(Char::uppercase))
    }

    val resolver: IconResolver get() = IconResolver(choices)
}
