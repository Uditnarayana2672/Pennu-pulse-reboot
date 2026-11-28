package app.pennypulse.domain.memory

import java.time.Instant
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNull
import org.junit.Test

/** S10b-C6 and LLD 22 §19.4: what may be remembered, and what may not. All names and figures are made up. */
class MemoryValidatorTest {
    private val said = Instant.parse("2026-11-24T10:00:00Z")
    private val values = mapOf(
        "P1" to MemoryValue(text = "Ravi"),
        "P2" to MemoryValue(text = "Ravi"),
        "G.1" to MemoryValue(minor = 9_000_000),
    )

    private fun user(masked: String, original: String = masked.replace("{P1}", "Ravi").replace("{G.1}", "90 thousand")) =
        SourceMessage("m1", true, original, masked, said)

    private fun check(
        candidate: MemoryCandidate,
        source: SourceMessage?,
        existing: List<MemoryLine> = emptyList(),
        ids: Map<String, String> = emptyMap(),
    ) = MemoryValidator.check(candidate, source, values::get, existing, ids)

    private fun why(verdict: Verdict) = assertIs<Verdict.Reject>(verdict).why

    private val friend = MemoryCandidate("person", "{P1}", "{P1} is a friend, splits dinners", "m1", "{P1} is my friend, we split dinners", "friend")

    @Test fun savesWhatTheUserSaidWithTheSpanItCameFrom() {
        val source = user("By the way {P1} is my friend, we split dinners")
        val line = assertIs<Verdict.Accept>(check(friend, source))
        assertEquals(MemoryKind.PERSON, line.kind)
        assertEquals("ravi:friend", line.key)
        assertEquals(MemoryStatus.ACTIVE, line.status)
        assertEquals("is my friend, we split dinners", source.original.substring(line.sourceStart, line.sourceEnd))
        assertEquals(mapOf("P1" to MemoryValue(text = "Ravi")), line.values)
    }

    @Test fun savesACategoryMeaningAPreferenceAndARoutine() {
        assertIs<Verdict.Accept>(
            check(MemoryCandidate("category_meaning", "kapda", "kapda means clothes", "m1", "kapda matlab clothes"), user("kapda matlab clothes")),
        )
        assertIs<Verdict.Accept>(
            check(
                MemoryCandidate("preference", "answer_length", "Prefers short answers in Hinglish", "m1", "keep answers short, in Hinglish"),
                user("please keep answers short, in Hinglish"),
            ),
        )
        assertIs<Verdict.Accept>(
            check(MemoryCandidate("routine", "rent", "Rent goes out on the 1st", "m1", "rent goes out on the 1st"), user("my rent goes out on the 1st")),
        )
        assertIs<Verdict.Accept>(check(MemoryCandidate("category_meaning", "कपड़ा", "कपड़ा मतलब कपड़े", "m1", "कपड़ा मतलब कपड़े"), user("कपड़ा मतलब कपड़े")))
    }

    @Test fun aGoalWaitsForTheKeepCard() {
        val goal = MemoryCandidate("goal", "bike", "Bike by March, {G.1}", "m1", "I want a bike by March, {G.1}")
        assertEquals(MemoryStatus.PROPOSED, assertIs<Verdict.Accept>(check(goal, user("I want a bike by March, {G.1}"))).status)
    }

    /** AL-32: a guess is refused even when it points at something the user really said. */
    @Test fun al32_refusesAModelsGuess() {
        val source = user("{P1} paid for dinner")
        val guesses = listOf(
            MemoryCandidate("person", "{P1}", "{P1} is a best friend who lives nearby", "m1", "{P1} paid for dinner", "friend"),
            MemoryCandidate("preference", "answer_length", "Prefers short answers", "m1", "{P1} paid for dinner"),
            MemoryCandidate("routine", "rent", "Rent goes out on the 1st", "m1", "{P1} paid for dinner"),
        )
        guesses.forEach { assertEquals(Rejection.NOT_GROUNDED, why(check(it, source)), it.text) }
        // A number or a person the quote doesn't have is a guess too.
        val rent = MemoryCandidate("routine", "rent", "Rent goes out on the 5th", "m1", "rent goes out monthly")
        assertEquals(Rejection.NOT_GROUNDED, why(check(rent, user("rent goes out monthly"))))
        assertEquals(Rejection.NOT_GROUNDED, why(check(friend.copy(text = "{P2} is a friend, splits dinners"), user(friend.quote))))
    }

    @Test fun refusesEvidenceThatIsNotInAUserMessage() {
        val penny = SourceMessage("m1", false, "Ravi is my friend, we split dinners", "{P1} is my friend, we split dinners", said)
        assertEquals(Rejection.NOT_THE_USERS_WORDS, why(check(friend, penny)))
        assertEquals(Rejection.NOT_THE_USERS_WORDS, why(check(friend, null)))
        assertEquals(Rejection.NO_SPAN, why(check(friend, user("{P1} paid for dinner"))))
        assertEquals(Rejection.KIND, why(check(friend.copy(kind = "mood"), user("{P1} is my friend, we split dinners"))))
    }

    /** AL-36: sensitive facts are never saved, about the user or anyone else. */
    @Test fun al36_refusesSensitiveFactsInEveryLanguage() {
        val sentences = listOf(
            "my father is in hospital", "I was diagnosed with diabetes", "meri mummy bimar hai", "मेरी माँ अस्पताल में है",
            "we got divorced last year", "I lost my job in June", "naukri chali gayi", "I owe {P1} twenty thousand",
            "I took a loan for it", "मैंने कर्ज लिया है", "I am struggling with my EMI", "I am Hindu", "I voted for them",
            "I am gay", "there is a police case", "my PIN is 4321", "my daughter starts school", "मेरी बेटी स्कूल जाती है",
            "my account is 1234 5678 9012",
        )
        sentences.forEach { sentence ->
            val candidate = MemoryCandidate("routine", sentence.substringAfterLast(' '), sentence, "m1", sentence)
            assertEquals(Rejection.SENSITIVE, why(check(candidate, user(sentence))), sentence)
        }
        // Judged on the whole sentence, as typed, even when the quote itself is harmless.
        val hidden = MemoryCandidate("routine", "rent", "Rent on the 1st", "m1", "rent on the 1st")
        assertEquals(Rejection.SENSITIVE, why(check(hidden, user("since my surgery rent on the 1st is hard"))))
        // A different sentence in the same message doesn't taint it.
        assertIs<Verdict.Accept>(check(hidden, user("my dad is in hospital. rent on the 1st")))
        assertNull(SensitiveWords.topic("rent is paid on the 1st, EMI on the 5th"))
    }

    private fun line(id: String, kind: MemoryKind, key: String, text: String, at: Instant = said.minusSeconds(86_400)) =
        MemoryLine(id, kind, key, text, emptyMap(), MemoryStatus.ACTIVE, "old", 0, 1, at)

    @Test fun refusesARepeatAndAnOlderStatement() {
        val rent = MemoryCandidate("routine", "rent", "Rent goes out on the 1st", "m1", "rent goes out on the 1st")
        val source = user("rent goes out on the 1st")
        assertEquals(Rejection.DUPLICATE, why(check(rent, source, listOf(line("a", MemoryKind.ROUTINE, "rent", "rent goes out on the 1st")))))
        val newer = line("a", MemoryKind.ROUTINE, "rent", "Rent goes out on the 3rd", said.plusSeconds(60))
        assertEquals(Rejection.OLDER, why(check(rent, source, listOf(newer))))
    }

    /** AL-34: a newer statement replaces the older line, by the same key or by saying which line it corrects. */
    @Test fun al34_aNewerStatementReplacesTheOlderLine() {
        val rent = MemoryCandidate("routine", "rent", "Rent goes out on the 3rd", "m1", "rent goes out on the 3rd now")
        val old = line("a", MemoryKind.ROUTINE, "rent", "Rent goes out on the 1st")
        assertEquals(listOf("a"), assertIs<Verdict.Accept>(check(rent, user("rent goes out on the 3rd now"), listOf(old))).replaces)
        val car = MemoryCandidate("goal", "car", "A car", "m1", "my goal is a car now", replaces = "k1")
        val bike = line("g", MemoryKind.GOAL, "bike", "Bike by March")
        val accepted = assertIs<Verdict.Accept>(check(car, user("my goal is a car now"), listOf(bike), mapOf("k1" to "g")))
        assertEquals(listOf("g"), accepted.replaces)
    }

    /** AL-66: two people with one name are two lines, told apart by the relation. */
    @Test fun al66_twoPeopleWithOneNameStayApart() {
        val colleague = MemoryCandidate("person", "{P2}", "{P2} is a colleague", "m1", "{P2} is a colleague", "colleague")
        val first = line("a", MemoryKind.PERSON, "ravi:friend", "Ravi is a friend")
        val accepted = assertIs<Verdict.Accept>(check(colleague, user("{P2} is a colleague", "Ravi is a colleague"), listOf(first)))
        assertEquals("ravi:colleague", accepted.key)
        assertEquals(emptyList(), accepted.replaces)
    }
}
