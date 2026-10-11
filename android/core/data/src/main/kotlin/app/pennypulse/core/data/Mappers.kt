package app.pennypulse.core.data

import app.pennypulse.core.database.entity.CategoryEntity
import app.pennypulse.core.database.entity.CategoryTemplateEntity
import app.pennypulse.domain.model.Bucket
import app.pennypulse.domain.model.Category
import app.pennypulse.domain.model.CategoryKind
import app.pennypulse.domain.model.CategoryTemplate
import java.time.Instant
import java.time.temporal.ChronoUnit

/** Timestamps are ISO-8601 UTC text at second precision, e.g. `2026-08-11T12:00:00Z` (architecture F'3). */
internal fun Instant.toDbTime(): String = truncatedTo(ChronoUnit.SECONDS).toString()

internal fun CategoryEntity.toDomain() = Category(
    id = id,
    name = name,
    shortLabel = shortLabel,
    icon = icon,
    colour = colour,
    kind = CategoryKind.valueOf(kind.uppercase()),
    bucket = defaultBucket?.let(Bucket::parse),
    flexibility = flexibility,
    pinned = isPinned,
    archived = isArchived,
    system = isSystem,
    templateKey = templateKey,
    mergedIntoCategoryId = mergedIntoCategoryId,
    sortOrder = sortOrder,
)

internal fun CategoryTemplateEntity.toDomain() = CategoryTemplate(
    key = templateKey,
    kind = CategoryKind.valueOf(kind.uppercase()),
    name = name,
    shortLabel = shortLabel,
    icon = icon,
    colour = colour,
    bucket = defaultBucket?.let(Bucket::parse),
    flexibility = flexibility,
    suggestedSharePct = suggestedSharePct,
    sortOrder = sortOrder,
    isStarter = isStarter,
)
