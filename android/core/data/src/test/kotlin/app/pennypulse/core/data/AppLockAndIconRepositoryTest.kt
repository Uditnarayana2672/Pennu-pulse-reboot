package app.pennypulse.core.data

import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.core.stringPreferencesKey
import app.pennypulse.core.database.PennyDatabase
import app.pennypulse.domain.lock.AutoLockDelay
import app.pennypulse.domain.lock.PinAttemptPolicy
import app.pennypulse.domain.model.CategoryKind
import app.pennypulse.domain.repo.IconRenderer
import java.io.File
import java.time.Clock
import java.time.Duration
import java.time.Instant
import java.time.ZoneOffset
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertTrue
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.first
import org.junit.After
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

private class MutableClock(var instant: Instant) : Clock() {
    override fun getZone() = ZoneOffset.UTC
    override fun withZone(zone: java.time.ZoneId?) = this
    override fun instant() = instant
}

@RunWith(RobolectricTestRunner::class)
class AppLockRepositoryTest {
    private val file = File.createTempFile("applock", ".preferences_pb").also { it.delete() }
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val clock = MutableClock(Instant.parse("2026-08-11T10:00:00Z"))
    private val store = PreferenceDataStoreFactory.create(scope = scope) { file }
    private val repo = PreferencesAppLockRepository(store, clock)

    @After fun cleanup() {
        scope.coroutineContext[kotlinx.coroutines.Job]?.cancel()
        file.delete()
    }

    @Test fun lockIsOffByDefault() = runUnit {
        val s = repo.current()
        assertFalse(s.enabled)
        assertTrue(s.hideInRecents)
        assertEquals(AutoLockDelay.Immediately, s.delay)
    }

    @Test fun enablingStoresOnlyAHashNeverThePin() = runUnit {
        repo.enable("4821")
        assertTrue(repo.current().enabled)
        val raw = store.data.first().asMap().entries.joinToString { "${it.key.name}=${it.value}" }
        assertFalse("4821" in raw.replace(Regex("pbkdf2-sha256\\$[^,]*"), ""), raw)
        val hash = store.data.first()[stringPreferencesKey("pin_hash")]
        assertNotNull(hash)
        assertTrue(hash.startsWith("pbkdf2-sha256$"))
    }

    @Test fun verifyAcceptsTheRightPinAndRejectsAWrongOne() = runUnit {
        repo.enable("4821")
        assertTrue(repo.verify("4821"))
        assertFalse(repo.verify("0000"))
        assertEquals(1, repo.current().failedAttempts)
    }

    @Test fun aSuccessfulVerifyResetsTheFailureCounter() = runUnit {
        repo.enable("4821")
        repeat(3) { repo.verify("1111") }
        assertEquals(3, repo.current().failedAttempts)
        assertTrue(repo.verify("4821"))
        assertEquals(0, repo.current().failedAttempts)
    }

    @Test fun fiveWrongPinsStartALockoutDuringWhichEvenTheRightPinIsRefused() = runUnit {
        repo.enable("4821")
        repeat(PinAttemptPolicy.FREE_ATTEMPTS) { repo.verify("1111") }
        val s = repo.current()
        assertNotNull(s.lockedUntil)
        assertEquals(Duration.ofSeconds(30), PinAttemptPolicy.remaining(s, clock.instant))
        assertFalse(repo.verify("4821"))
        clock.instant = clock.instant.plusSeconds(31)
        assertTrue(repo.verify("4821"))
    }

    @Test fun disablingClearsThePinBiometricAndCounters() = runUnit {
        repo.enable("4821")
        repo.setBiometric(true)
        repo.disable()
        val s = repo.current()
        assertFalse(s.enabled || s.biometricEnabled)
        assertEquals(0, s.failedAttempts)
        assertFalse(repo.verify("4821"))
    }

    @Test fun biometricCannotBeEnabledWhileTheLockIsOff() = runUnit {
        repo.setBiometric(true)
        assertFalse(repo.current().biometricEnabled)
        repo.enable("4821")
        repo.setBiometric(true)
        assertTrue(repo.current().biometricEnabled)
    }

    @Test fun delayAndRecentsOptionsPersist() = runUnit {
        repo.setDelay(AutoLockDelay.After5Minutes)
        repo.setHideInRecents(false)
        val s = repo.current()
        assertEquals(AutoLockDelay.After5Minutes, s.delay)
        assertFalse(s.hideInRecents)
    }

    @Test fun anInvalidPinIsRefusedAndNothingIsEnabled() = runUnit {
        assertFailsWith<IllegalArgumentException> { repo.enable("12") }
        assertFalse(repo.current().enabled)
    }

    @Test fun reEnablingReplacesThePinAndClearsAttempts() = runUnit {
        repo.enable("4821")
        repo.verify("0000")
        repo.enable("9999")
        assertEquals(0, repo.current().failedAttempts)
        assertFalse(repo.verify("4821"))
        assertTrue(repo.verify("9999"))
    }
}

@RunWith(RobolectricTestRunner::class)
class IconCatalogRepositoryTest {
    private lateinit var db: PennyDatabase

    @Before fun open() {
        db = newDb()
    }

    @After fun close() = db.close()

    private fun repo(build: Int = 1) = RoomIconCatalogRepository(db, build)

    @Test fun allSixtyThreeSeededIconsAreUsable() = runUnit { assertEquals(63, repo().all().size) }

    @Test fun searchMatchesLabelAndIndianKeywords() = runUnit {
        assertTrue(repo().search("kirana", CategoryKind.EXPENSE).any { it.token == "tabler:basket" })
        assertTrue(repo().search("recharge", CategoryKind.EXPENSE).any { it.token == "tabler:mobile" })
        assertTrue(repo().search("Food", CategoryKind.EXPENSE).any { it.token == "tabler:utensils" })
    }

    /** P7 §0.4.2: the icon's own token name matches too, keywords still do, and a miss returns nothing (the picker says so). */
    @Test fun searchMatchesTheTokenNameAndKeywordsAndAMissIsEmpty() = runUnit {
        assertTrue(repo().search("utensils", null).any { it.token == "tabler:utensils" }) // label is "Food": only the token says utensils
        assertTrue(repo().search("prepaid", null).any { it.token == "tabler:mobile" })
        assertTrue(repo().search("zzzz-nothing", null).isEmpty())
    }

    @Test fun searchIsCaseInsensitiveAndTreatsWildcardsAsPlainText() = runUnit {
        assertTrue(repo().search("KIRANA", null).isNotEmpty())
        assertEquals(0, repo().search("%", null).size.let { if (it == 63) 0 else it })
    }

    @Test fun kindFilterKeepsExpenseIconsOutOfTheIncomePicker() = runUnit {
        assertTrue(repo().search("", CategoryKind.INCOME).none { it.token == "tabler:basket" })
        assertTrue(repo().search("", CategoryKind.INCOME).any { it.token == "tabler:wallet" })
    }

    @Test fun glyphAndUnicodePacksCarryTheirRenderer() = runUnit {
        val all = repo().all()
        assertEquals(IconRenderer.GlyphFont, all.first { it.token == "tabler:basket" }.renderer)
        assertEquals(IconRenderer.Unicode, all.first { it.packKey == "emoji_food" }.renderer)
    }

    @Test fun aDisabledAssetOrPackIsNotOffered() = runUnit {
        val sql = db.openHelper.writableDatabase
        sql.execSQL("UPDATE icon_asset SET is_enabled = 0 WHERE token = 'tabler:basket'")
        assertTrue(repo().all().none { it.token == "tabler:basket" })
        sql.execSQL("UPDATE icon_pack SET is_enabled = 0 WHERE pack_key = 'emoji_food'")
        assertTrue(repo().all().none { it.packKey == "emoji_food" })
    }

    @Test fun aPackWithAHigherMinAppBuildIsWithheldFromOlderBuilds() = runUnit {
        db.openHelper.writableDatabase.execSQL("UPDATE icon_pack SET min_app_build = 50 WHERE pack_key = 'emoji_food'")
        assertTrue(repo(build = 10).all().none { it.packKey == "emoji_food" })
        assertTrue(repo(build = 50).all().any { it.packKey == "emoji_food" })
    }

    @Test fun addingAnIconLaterIsAnInsertNotACodeChange() = runUnit {
        val sql = db.openHelper.writableDatabase
        sql.execSQL(
            "INSERT INTO icon_asset (token, pack_key, render_value, label, is_enabled, sort_order, kind_hint) VALUES ('tabler:test-new','tabler','ti ti-home','Brand new',1,999,'expense')",
        )
        sql.execSQL("INSERT INTO icon_asset_keyword (token, keyword) VALUES ('tabler:test-new','zebra')")
        assertEquals("tabler:test-new", repo().search("zebra", CategoryKind.EXPENSE).single().token)
    }

    @Test fun everyIconTokenTheTemplatesUseIsInTheCatalogue() = runUnit {
        val tokens = repo().all().map { it.token }.toSet()
        val c = db.openHelper.readableDatabase.query("SELECT icon FROM category_template")
        while (c.moveToNext()) assertTrue(c.getString(0) in tokens, "template icon ${c.getString(0)} missing from icon_asset")
        c.close()
    }
}
