package app.pennypulse.core.data.review

import androidx.room.withTransaction
import app.pennypulse.core.data.toDbTime
import app.pennypulse.core.database.PennyDatabase
import app.pennypulse.core.database.dao.BatchWithProposals
import app.pennypulse.core.database.entity.LearnedPreferenceEntity
import app.pennypulse.core.database.entity.ProposalBatchEntity
import app.pennypulse.core.database.entity.ProposalEntity
import app.pennypulse.core.database.entity.TxnReviewEntity
import app.pennypulse.core.database.serializedTransaction
import app.pennypulse.domain.behaviour.BehaviourLabel
import app.pennypulse.domain.behaviour.Daypart
import app.pennypulse.domain.behaviour.LabelKind
import app.pennypulse.domain.behaviour.LinkRequest
import app.pennypulse.domain.behaviour.PreferenceTarget
import app.pennypulse.domain.behaviour.PreferenceValue
import app.pennypulse.domain.behaviour.SpendPreference
import app.pennypulse.domain.behaviour.StatedTime
import app.pennypulse.domain.budget.AddMode
import app.pennypulse.domain.debt.DebtDraft
import app.pennypulse.domain.debt.DebtField
import app.pennypulse.domain.debt.DebtProblem
import app.pennypulse.domain.debt.DebtType
import app.pennypulse.domain.model.Bucket
import app.pennypulse.domain.money.Money
import app.pennypulse.domain.repo.IdGenerator
import app.pennypulse.domain.result.PennyResult
import app.pennypulse.domain.review.ActionNames
import app.pennypulse.domain.review.AtomicWrites
import app.pennypulse.domain.review.BatchStatus
import app.pennypulse.domain.review.BudgetPreview
import app.pennypulse.domain.review.ChoiceProposal
import app.pennypulse.domain.review.EntryField
import app.pennypulse.domain.review.EntryValues
import app.pennypulse.domain.review.FieldFlag
import app.pennypulse.domain.review.LearnedPreference
import app.pennypulse.domain.review.LearnedPreferences
import app.pennypulse.domain.review.LimitUse
import app.pennypulse.domain.review.PreferenceKind
import app.pennypulse.domain.review.Proposal
import app.pennypulse.domain.review.ProposalBatch
import app.pennypulse.domain.review.ProposalOrigin
import app.pennypulse.domain.review.ProposalStore
import app.pennypulse.domain.review.ReviewAccount
import app.pennypulse.domain.review.ReviewCategory
import app.pennypulse.domain.review.ReviewFacts
import app.pennypulse.domain.review.ReviewMarks
import app.pennypulse.domain.review.ReviewReason
import java.time.Clock
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import javax.inject.Inject
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import org.json.JSONArray
import org.json.JSONException
import org.json.JSONObject

/**
 * Proposal batches in `proposal_batch` / `proposal`. Each row stores its action name and its input plus review state as JSON
 * ([ProposalJson]), so every [Proposal] kind lives in the same two tables (PP-D103 R5).
 */
class RoomProposalStore @Inject constructor(private val db: PennyDatabase, private val clock: Clock) : ProposalStore {
    override fun observeOpen(): Flow<List<ProposalBatch>> = db.reviewDao().observeOpen().map { list -> list.map(::toDomain) }

    override fun observe(batchId: String): Flow<ProposalBatch?> = db.reviewDao().observe(batchId).map { it?.let(::toDomain) }

    override suspend fun get(batchId: String): ProposalBatch? = db.reviewDao().get(batchId)?.let(::toDomain)

    override suspend fun insert(batch: ProposalBatch) {
        db.serializedTransaction {
            val at = batch.createdAt.toDbTime()
            db.reviewDao().insertBatch(ProposalBatchEntity(batch.id, batch.origin.stored, batch.status.stored, batch.transcript, at, at))
            db.reviewDao().insertProposals(rows(batch.id, batch.proposals))
        }
    }

    override suspend fun replaceProposals(batchId: String, proposals: List<Proposal>) {
        db.serializedTransaction {
            db.reviewDao().deleteProposals(batchId)
            db.reviewDao().insertProposals(rows(batchId, proposals))
            db.reviewDao().touch(batchId, Instant.now(clock).toDbTime())
        }
    }

    override suspend fun close(batchId: String, status: BatchStatus) {
        db.reviewDao().close(batchId, status.stored, Instant.now(clock).toDbTime())
    }

    override suspend fun delete(batchId: String) {
        db.serializedTransaction {
            db.reviewDao().deleteProposals(batchId)
            db.reviewDao().deleteBatch(batchId)
        }
    }

    private fun rows(batchId: String, proposals: List<Proposal>) =
        proposals.mapIndexed { i, p -> ProposalEntity(p.id, batchId, i, p.actionName, ProposalJson.encode(p)) }

    private fun toDomain(row: BatchWithProposals) = ProposalBatch(
        id = row.batch.id,
        origin = ProposalOrigin.parse(row.batch.origin),
        status = BatchStatus.parse(row.batch.status),
        transcript = row.batch.transcript,
        createdAt = Instant.parse(row.batch.createdAt),
        proposals = row.proposals.sortedBy { it.position }.mapNotNull { ProposalJson.decode(it.id, it.actionName, it.inputJson) },
    )
}

/**
 * The proposal row's JSON, one shape per [Proposal] kind, chosen by the row's `action_name`. Internal to the phone (never backed up),
 * so it can grow without a format version.
 */
internal object ProposalJson {
    fun encode(p: Proposal): String =
        when (p) {
            is Proposal.Log -> encodeLog(p)
            is Proposal.CreateCategory -> encodeCategory(p)
            is Proposal.SetLimit ->
                JSONObject().apply {
                    p.amount?.let { put("amount_minor", it.minor) }
                    put("category_id", p.categoryId ?: JSONObject.NULL)
                    put("new_category", p.newCategoryName ?: JSONObject.NULL)
                    put("flags", flagsJson(p.flags))
                    p.periodId?.let { put("period_id", it) }
                }
            is Proposal.CopyBudgets -> JSONObject().apply { p.periodId?.let { put("period_id", it) } }
            is Proposal.CreateAccount ->
                JSONObject().put("name", p.name).put("type", p.type).apply { p.opening?.let { put("opening_minor", it.minor) } }
            is Proposal.EditEntry -> JSONObject().put("txn_id", p.txnId).put("before", values(p.before)).put("after", values(p.after))
            is Proposal.SettingChange -> JSONObject().put("key", p.key).put("value", p.value)
            is ChoiceProposal -> encodeChoice(p)
        }.put("words", p.words ?: JSONObject.NULL).toString()

    /** Null for an action name this build does not know, or a row whose JSON is broken: left out, never guessed. */
    fun decode(id: String, actionName: String, json: String): Proposal? =
        try {
            decodeKnown(id, actionName, JSONObject(json))
        } catch (_: JSONException) {
            null
        }

    private fun decodeKnown(id: String, actionName: String, o: JSONObject): Proposal? {
        val words = o.text("words")
        return when (actionName) {
            ActionNames.LOG_TRANSACTION -> decodeLog(id, o)
            ActionNames.CREATE_CATEGORY -> decodeCategory(id, o, words)
            ActionNames.SET_BUDGET ->
                Proposal.SetLimit(
                    id,
                    o.text("category_id"),
                    o.money("amount_minor"),
                    o.text("new_category"),
                    words,
                    flags(o.optJSONObject("flags")),
                    o.text("period_id"),
                )
            ActionNames.COPY_BUDGETS -> Proposal.CopyBudgets(id, words, o.text("period_id"))
            ActionNames.CREATE_ACCOUNT -> Proposal.CreateAccount(id, o.getString("name"), o.getString("type"), o.money("opening_minor"), words)
            ActionNames.EDIT_TRANSACTION ->
                Proposal.EditEntry(id, o.getString("txn_id"), values(o.getJSONObject("before")), values(o.getJSONObject("after")), words)
            ActionNames.SET_SPEND_PREFERENCE -> decodePreference(id, o, words)
            ActionNames.CONFIRM_LABEL -> decodeLabel(id, o, words)
            ActionNames.CONFIRM_LINK -> o.money("amount_minor")?.let {
                ChoiceProposal.Link(id, LinkRequest(o.getString("from_id"), o.getString("to_id"), it), o.getString("title"), words)
            }
            ActionNames.DISMISS_FINDING ->
                ChoiceProposal.Dismiss(id, o.getString("signature"), o.getString("title"), words, o.optString("detector"))
            ActionNames.SET_PREFERENCE, ActionNames.CHANGE_SALARY_DATE -> Proposal.SettingChange(id, o.getString("key"), o.getString("value"), words)
            else -> null
        }
    }

    private fun encodeChoice(p: ChoiceProposal): JSONObject = JSONObject().put("title", p.title).apply {
        when (p) {
            is ChoiceProposal.Preference -> {
                put("target_kind", p.preference.target.stored).put("target", p.preference.key).put("value", p.preference.value.stored)
                p.preference.periodId?.let { put("period_id", it) }
            }
            is ChoiceProposal.Label -> put("signature", p.label.signature).put("label_kind", p.label.kind.stored).put("label", p.label.label)
            is ChoiceProposal.Dismiss -> put("signature", p.signature).put("detector", p.detector)
            is ChoiceProposal.Link -> put("from_id", p.link.fromId).put("to_id", p.link.toId).put("amount_minor", p.link.amount.minor)
        }
    }

    private fun decodePreference(id: String, o: JSONObject, words: String?): Proposal? {
        val target = PreferenceTarget.entries.firstOrNull { it.stored == o.getString("target_kind") } ?: return null
        val value = PreferenceValue.parse(o.getString("value")) ?: return null
        return ChoiceProposal.Preference(id, SpendPreference(target, o.getString("target"), value, o.text("period_id")), o.getString("title"), words)
    }

    private fun decodeLabel(id: String, o: JSONObject, words: String?): Proposal? {
        val kind = LabelKind.entries.firstOrNull { it.stored == o.getString("label_kind") } ?: return null
        return ChoiceProposal.Label(id, BehaviourLabel(o.getString("signature"), kind, o.getString("label")), o.getString("title"), words)
    }

    private fun encodeLog(e: Proposal.Log): JSONObject = JSONObject().apply {
        put("mode", e.mode.name)
        e.amount?.let { put("amount_minor", it.minor) }
        put("category_id", e.categoryId ?: JSONObject.NULL)
        put("account_id", e.accountId ?: JSONObject.NULL)
        put("date", e.date?.toString() ?: JSONObject.NULL)
        put("note", e.note ?: JSONObject.NULL)
        put("new_category", e.newCategoryName ?: JSONObject.NULL)
        put("flags", flagsJson(e.flags))
        put("duplicate", e.possibleDuplicate)
        e.preview?.let { put("preview", JSONObject().put("category", it.categoryName).put("percent", it.usedPercent)) }
        put("edited", JSONArray(e.edited.map { it.name }))
        e.time?.let { t ->
            put(
                "time",
                when (t) {
                    is StatedTime.Exact -> JSONObject().put("kind", "exact").put("at", t.time.toString())
                    is StatedTime.Approx -> JSONObject().put("kind", "approx").put("at", t.time.toString())
                    StatedTime.JustNow -> JSONObject().put("kind", "now")
                },
            )
        }
        e.daypart?.let { put("daypart", it.wire) }
    }

    /** A stored row's time words; an unreadable value is dropped (the row then saves with no stated time). */
    private fun statedTime(o: JSONObject?): StatedTime? {
        val at = o?.optString("at")?.takeIf { it.isNotEmpty() }?.let { runCatching { LocalTime.parse(it) }.getOrNull() }
        return when (o?.optString("kind")) {
            "exact" -> at?.let(StatedTime::Exact)
            "approx" -> at?.let(StatedTime::Approx)
            "now" -> StatedTime.JustNow
            else -> null
        }
    }

    /** The debt keys are optional: a row stored before P18 has none and reads as a plain category. */
    private fun encodeCategory(p: Proposal.CreateCategory): JSONObject =
        JSONObject().put("name", p.name).put("income", p.income).put("exists", p.alreadyExists).apply {
            p.bucket?.let { put("bucket", it.name) }
            p.debt?.let { d ->
                put(
                    "debt",
                    JSONObject().put("type", d.type.stored).put("amount", d.amount).put("emis_left", d.emisLeft).put("due_day", d.dueDay)
                        .put("counterparty", d.counterparty).put("due_on", d.dueOn?.toString() ?: JSONObject.NULL),
                )
            }
            if (p.debtProblems.isNotEmpty()) {
                put("debt_problems", JSONArray(p.debtProblems.map { JSONObject().put("field", it.field.name).put("code", it.code) }))
            }
        }

    private fun decodeCategory(id: String, o: JSONObject, words: String?): Proposal.CreateCategory {
        val debt = o.optJSONObject("debt")?.let { d ->
            DebtType.parse(d.optString("type"))?.let { type ->
                DebtDraft(
                    type,
                    d.optString("amount"),
                    d.optString("emis_left"),
                    d.optString("due_day"),
                    d.optString("counterparty"),
                    d.text("due_on")?.let { runCatching { LocalDate.parse(it) }.getOrNull() },
                )
            }
        }
        val problems = o.optJSONArray("debt_problems")?.let { a ->
            (0 until a.length()).mapNotNull { i ->
                val p = a.getJSONObject(i)
                DebtField.entries.firstOrNull { it.name == p.optString("field") }?.let { DebtProblem(it, p.optString("code")) }
            }
        }.orEmpty()
        val bucket = o.text("bucket")?.let { name -> Bucket.entries.firstOrNull { it.name == name } }
        return Proposal.CreateCategory(id, o.getString("name"), o.optBoolean("income"), words, o.optBoolean("exists"), bucket, debt, problems)
    }

    private fun decodeLog(id: String, o: JSONObject): Proposal.Log {
        val edited = o.optJSONArray("edited")?.let { a ->
            (0 until a.length()).mapNotNull { i -> EntryField.entries.firstOrNull { it.name == a.getString(i) } }
        }
        return Proposal.Log(
            id = id,
            mode = AddMode.valueOf(o.getString("mode")),
            amount = o.money("amount_minor"),
            categoryId = o.text("category_id"),
            accountId = o.text("account_id"),
            date = o.text("date")?.let(LocalDate::parse),
            note = o.text("note"),
            newCategoryName = o.text("new_category"),
            words = o.text("words"),
            flags = flags(o.optJSONObject("flags")),
            possibleDuplicate = o.optBoolean("duplicate"),
            preview = o.optJSONObject("preview")?.let { BudgetPreview(it.getString("category"), it.getInt("percent")) },
            edited = edited.orEmpty().toSet(),
            time = statedTime(o.optJSONObject("time")),
            daypart = Daypart.parse(o.text("daypart")),
        )
    }

    private fun flagsJson(flags: Map<EntryField, FieldFlag>) = JSONObject().apply { flags.forEach { (field, flag) -> put(field.name, flag.stored) } }

    private fun flags(f: JSONObject?): Map<EntryField, FieldFlag> =
        f?.keys()?.asSequence()?.mapNotNull { k ->
            val field = EntryField.entries.firstOrNull { it.name == k } ?: return@mapNotNull null
            val flag = FieldFlag.parse(f.getString(k)) ?: return@mapNotNull null
            field to flag
        }?.toMap().orEmpty()

    private fun values(v: EntryValues): JSONObject = JSONObject()
        .put("amount_minor", v.amount.minor)
        .put("category_id", v.categoryId ?: JSONObject.NULL)
        .put("account_id", v.accountId ?: JSONObject.NULL)
        .put("date", v.date.toString())
        .put("note", v.note ?: JSONObject.NULL)

    private fun values(o: JSONObject) =
        EntryValues(Money(o.getLong("amount_minor")), o.text("category_id"), o.text("account_id"), LocalDate.parse(o.getString("date")), o.text("note"))

    private fun JSONObject.money(key: String): Money? = if (has(key) && !isNull(key)) Money(getLong(key)) else null

    private fun JSONObject.text(key: String): String? = if (isNull(key)) null else optString(key).takeIf { it.isNotEmpty() }
}

/** `learned_preference`: one row per (kind, word); a later, different answer replaces the earlier one (FC-49). */
class RoomLearnedPreferences @Inject constructor(private val db: PennyDatabase, private val clock: Clock, private val ids: IdGenerator) :
    LearnedPreferences {
    override fun observeAll(): Flow<List<LearnedPreference>> = db.reviewDao().observeLearned().map { rows -> rows.map(::toDomain) }

    override suspend fun relevant(words: Set<String>, limit: Int): List<LearnedPreference> =
        if (words.isEmpty()) emptyList() else db.reviewDao().learnedFor(words.map { it.lowercase() }, limit).map(::toDomain)

    override suspend fun record(kind: PreferenceKind, word: String, valueId: String) {
        val key = word.lowercase()
        db.serializedTransaction {
            val existing = db.reviewDao().learned(kind.stored, key)
            val at = Instant.now(clock).toDbTime()
            db.reviewDao().upsertLearned(
                when {
                    existing == null -> LearnedPreferenceEntity(ids.newId(), kind.stored, key, valueId, 1, at)
                    existing.valueId == valueId -> existing.copy(confirmations = existing.confirmations + 1, updatedAt = at)
                    else -> existing.copy(valueId = valueId, confirmations = 1, updatedAt = at)
                },
            )
        }
    }

    override suspend fun remove(id: String) = db.reviewDao().deleteLearned(id)

    override suspend fun clear() = db.reviewDao().clearLearned()

    private fun toDomain(row: LearnedPreferenceEntity) =
        LearnedPreference(row.id, PreferenceKind.parse(row.kind), row.keyNormalized, row.valueId, row.confirmations)
}

/** `txn_review`: Records → To review. Only live rows count. */
class RoomReviewMarks @Inject constructor(private val db: PennyDatabase, private val clock: Clock) : ReviewMarks {
    override fun observe(): Flow<Map<String, ReviewReason>> =
        db.reviewDao().observeMarks().map { rows -> rows.mapNotNull { r -> ReviewReason.parse(r.reason)?.let { r.txnId to it } }.toMap() }

    override suspend fun mark(txnId: String, reason: ReviewReason) =
        db.reviewDao().mark(TxnReviewEntity(txnId, reason.stored, Instant.now(clock).toDbTime()))

    override suspend fun clear(txnId: String) = db.reviewDao().clearMarks(listOf(txnId))
}

/** One Room transaction around a batch; an [PennyResult.Err] from the block rolls everything back. */
class RoomAtomicWrites @Inject constructor(private val db: PennyDatabase) : AtomicWrites {
    private class Abort(val result: PennyResult.Err) : RuntimeException()

    override suspend fun <T> run(block: suspend () -> PennyResult<T>): PennyResult<T> =
        try {
            db.serializedTransaction {
                when (val r = block()) {
                    is PennyResult.Ok -> r
                    is PennyResult.Err -> throw Abort(r)
                }
            }
        } catch (abort: Abort) {
            abort.result
        }
}

/** What the validator reads (LLD 07 §3). */
class RoomReviewFacts @Inject constructor(private val db: PennyDatabase) : ReviewFacts {
    override suspend fun categories(): List<ReviewCategory> =
        db.categoryDao().allLive().map { ReviewCategory(it.id, it.name, it.kind == "income", it.isArchived) }

    override suspend fun accounts(): List<ReviewAccount> = db.accountDao().allLive().map { ReviewAccount(it.id, it.isArchived) }

    override suspend fun similarSince(amount: Money, categoryId: String?, since: LocalDate): Boolean =
        db.reviewDao().similarSince(amount.minor, categoryId, since.toString())

    override suspend fun categoryUse(categoryId: String, on: LocalDate): LimitUse? = db.withTransaction {
        val period = db.budgetPeriodDao().covering(on.toString()) ?: return@withTransaction null
        val limit = db.budgetLimitDao().find(period.id, categoryId) ?: return@withTransaction null
        val spent = db.txnDao().spentByCategory(period.id).firstOrNull { it.categoryId == categoryId }?.spentMinor ?: 0L
        val name = db.categoryDao().get(categoryId)?.name ?: return@withTransaction null
        LimitUse(name, limit.limitMinor + limit.carriedInMinor, spent)
    }
}
