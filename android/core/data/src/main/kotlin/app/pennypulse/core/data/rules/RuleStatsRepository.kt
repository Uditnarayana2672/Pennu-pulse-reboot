package app.pennypulse.core.data.rules

import app.pennypulse.core.database.PennyDatabase
import app.pennypulse.core.database.entity.CategoryAmountStatEntity
import app.pennypulse.core.database.entity.KeywordAmountStatEntity
import app.pennypulse.core.database.entity.KeywordCategoryStatEntity
import app.pennypulse.core.database.serializedTransaction
import app.pennypulse.domain.rules.AmountStat
import app.pennypulse.domain.rules.KeywordAmountStat
import app.pennypulse.domain.rules.KeywordCategoryStat
import app.pennypulse.domain.rules.RuleStatsReader
import app.pennypulse.domain.rules.RuleStatsSnapshot
import app.pennypulse.domain.rules.RuleStatsStore
import app.pennypulse.domain.rules.StatSample
import java.time.LocalDate
import javax.inject.Inject

/** The rule-engine tables behind the domain ports (LLD 06 §3). Reads are indexed lookups; writes replace rows in one transaction. */
class RuleStatsRepository @Inject constructor(private val db: PennyDatabase) :
    RuleStatsReader,
    RuleStatsStore {
    private val dao get() = db.ruleDao()

    override suspend fun keywordCategories(keywords: Collection<String>): List<KeywordCategoryStat> =
        if (keywords.isEmpty()) {
            emptyList()
        } else {
            dao.keywordCategories(keywords.distinct()).map { KeywordCategoryStat(it.keyword, it.categoryId, it.count, it.lastSeenAt) }
        }

    override suspend fun keywordAmounts(keywords: Collection<String>): List<KeywordAmountStat> =
        if (keywords.isEmpty()) {
            emptyList()
        } else {
            dao.keywordAmounts(keywords.distinct()).map { KeywordAmountStat(it.keyword, AmountStat(it.medianMinor, it.spreadMinor, it.count)) }
        }

    override suspend fun categoryAmount(categoryId: String): AmountStat? =
        dao.categoryAmount(categoryId)?.let { AmountStat(it.medianMinor, it.spreadMinor, it.count) }

    override suspend fun suppressed(patternKeys: Collection<String>): Set<String> =
        if (patternKeys.isEmpty()) emptySet() else dao.suppressed(patternKeys.distinct()).toSet()

    override suspend fun expenseSamples(): List<StatSample> =
        dao.expenseSamples().map { StatSample(it.id, it.categoryId, it.amountMinor, it.note, LocalDate.parse(it.occurredOnLocal), it.createdAt) }

    override suspend fun replaceAll(stats: RuleStatsSnapshot) = db.serializedTransaction {
        dao.clearKeywordCategories()
        dao.clearKeywordAmounts()
        dao.clearCategoryAmounts()
        insert(stats)
    }

    override suspend fun replace(categoryId: String, keywords: Set<String>, stats: RuleStatsSnapshot) = db.serializedTransaction {
        dao.deleteCategoryAmount(categoryId)
        if (keywords.isNotEmpty()) {
            dao.deleteKeywordCategories(keywords.toList())
            dao.deleteKeywordAmounts(keywords.toList())
        }
        insert(stats)
    }

    private suspend fun insert(stats: RuleStatsSnapshot) {
        dao.insertKeywordCategories(stats.keywordCategories.map { KeywordCategoryStatEntity(it.keyword, it.categoryId, it.count, it.lastSeenAt) })
        dao.insertKeywordAmounts(stats.keywordAmounts.map { KeywordAmountStatEntity(it.keyword, it.stat.medianMinor, it.stat.spreadMinor, it.stat.count) })
        dao.insertCategoryAmounts(
            stats.categoryAmounts.map {
                CategoryAmountStatEntity(it.categoryId, it.stat.medianMinor, it.stat.spreadMinor, it.stat.count)
            },
        )
    }
}
