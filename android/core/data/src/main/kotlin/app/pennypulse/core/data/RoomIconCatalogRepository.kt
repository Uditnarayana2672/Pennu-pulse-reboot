package app.pennypulse.core.data

import app.pennypulse.core.database.PennyDatabase
import app.pennypulse.core.database.dao.IconRow
import app.pennypulse.domain.model.CategoryKind
import app.pennypulse.domain.repo.IconCatalogRepository
import app.pennypulse.domain.repo.IconChoice
import app.pennypulse.domain.repo.IconRenderer
import javax.inject.Inject

/**
 * The icon picker reads the deployed `icon_pack` + `icon_asset` tables (ADR-10, S-CA-12): adding icons later is an insert,
 * not a code change. Packs and assets honour `is_enabled`, and packs honour `min_app_build`.
 */
class RoomIconCatalogRepository @Inject constructor(
    private val db: PennyDatabase,
    @AppBuild private val appBuild: Int,
) : IconCatalogRepository {
    override suspend fun search(query: String, kind: CategoryKind?): List<IconChoice> =
        db.iconDao().search(query.trim().lowercase().replace("%", "").replace("_", ""), kind?.dbValue, appBuild).map { it.toChoice() }

    override suspend fun all(): List<IconChoice> = search("", null)

    private fun IconRow.toChoice() = IconChoice(
        token = token,
        packKey = packKey,
        renderer = when (renderer) {
            "glyph_font" -> IconRenderer.GlyphFont
            "image_url" -> IconRenderer.ImageUrl
            else -> IconRenderer.Unicode
        },
        renderValue = renderValue,
        label = label,
    )
}
