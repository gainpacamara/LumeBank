package com.example.notekeeper.storage

import android.app.Application
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.example.notekeeper.data.CardMode
import com.example.notekeeper.data.Category
import com.example.notekeeper.data.ChatMessage
import com.example.notekeeper.data.Currency
import com.example.notekeeper.data.ExchangeRate
import com.example.notekeeper.data.Pocket
import com.example.notekeeper.data.RateSheet
import com.example.notekeeper.data.Transaction
import com.example.notekeeper.data.TxResult
import com.example.notekeeper.data.User
import com.example.notekeeper.data.db.BankDbHelper
import com.example.notekeeper.data.db.PocketRepository
import com.example.notekeeper.data.db.RatesDao
import com.example.notekeeper.data.db.RegisterResult
import com.example.notekeeper.data.db.ResetResult
import com.example.notekeeper.data.db.SocialResult
import com.example.notekeeper.data.db.TransactionRepository
import com.example.notekeeper.data.db.UserRepository
import com.example.notekeeper.data.prefs.AppPrefs
import com.example.notekeeper.viewmodel.BankViewModel
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

/** Runs the storage layer against the device's real SQLite and SharedPreferences. */
@RunWith(AndroidJUnit4::class)
class StorageTest {

    private val context: Context = ApplicationProvider.getApplicationContext()
    private lateinit var users: UserRepository
    private lateinit var txs: TransactionRepository
    private lateinit var prefs: AppPrefs

    @Before
    fun setUp() {
        users = UserRepository(context)
        txs = TransactionRepository(context)
        prefs = AppPrefs(context)
        context.getSharedPreferences(AppPrefs.NAME, Context.MODE_PRIVATE).edit().clear().commit()
    }

    private fun uniqueEmail() = "test${System.nanoTime()}@example.com"

    private fun newUser(email: String = uniqueEmail(), password: String = "secret123"): User =
        (users.register("Test User", email, password) as RegisterResult.Success).user

    // region Accounts

    @Test
    fun registerThenSignInWithCorrectPassword() {
        val email = uniqueEmail()
        val user = newUser(email)
        val signedIn = users.authenticate(email, "secret123")
        assertNotNull(signedIn)
        assertEquals(user.id, signedIn!!.id)
    }

    @Test
    fun wrongPasswordAndUnknownEmailAreRejected() {
        val email = uniqueEmail()
        newUser(email)
        assertNull(users.authenticate(email, "secret124"))
        assertNull(users.authenticate(uniqueEmail(), "secret123"))
    }

    @Test
    fun emailIsCaseInsensitiveForSignInAndDuplicates() {
        val email = uniqueEmail()
        newUser(email)
        assertNotNull(users.authenticate(email.uppercase(), "secret123"))
        assertEquals(RegisterResult.EmailTaken, users.register("Other", email.uppercase(), "another123"))
    }

    @Test
    fun passwordIsStoredHashedWithSalt() {
        val user = newUser(password = "secret123")
        BankDbHelper.get(context).readableDatabase.rawQuery(
            "SELECT password_hash, salt FROM users WHERE id = ?", arrayOf(user.id.toString()),
        ).use { c ->
            assertTrue(c.moveToFirst())
            val hash = c.getString(0)
            assertNotEquals("secret123", hash)
            assertFalse(hash.contains("secret123"))
            assertTrue(c.getString(1).isNotEmpty())
        }
    }

    @Test
    fun newAccountStartsWithZeroBalanceAndNoHistory() {
        val user = newUser()
        assertEquals(0L, users.findById(user.id)!!.balanceSen)
        assertTrue(txs.forUser(user.id).isEmpty())
    }

    @Test
    fun emptyPasswordIsRejectedWithoutCrashing() {
        val email = uniqueEmail()
        newUser(email)
        assertNull(users.authenticate(email, ""))
    }

    @Test
    fun socialSignInCreatesAccountOnceAndReusesIt() {
        val email = uniqueEmail()
        val first = users.socialUser(email, "Social User", emailVerified = true) as SocialResult.Success
        assertTrue(first.created)
        val second = users.socialUser(email, "Social User", emailVerified = true) as SocialResult.Success
        assertFalse(second.created)
        assertEquals(first.user.id, second.user.id)
        // The random password is thrown away, so the account can't be opened with a password.
        assertNull(users.authenticate(email, "secret123"))
    }

    @Test
    fun verifiedSocialEmailLinksToExistingPasswordAccount() {
        val email = uniqueEmail()
        val existing = newUser(email)
        val result = users.socialUser(email.uppercase(), "Google Name", emailVerified = true) as SocialResult.Success
        assertEquals(existing.id, result.user.id)
        assertFalse(result.created)
    }

    @Test
    fun unverifiedSocialEmailCannotTakeOverPasswordAccount() {
        val email = uniqueEmail()
        newUser(email)
        assertEquals(SocialResult.EmailInUse, users.socialUser(email, "Facebook Name", emailVerified = false))
    }

    // endregion

    // region Password reset

    @Test
    fun resetPasswordKeepsSameAccountBalanceAndHistory() {
        val email = uniqueEmail()
        val user = newUser(email, "oldpass123")
        txs.record(user.id, Transaction("tx-keep", "Top-Up", "Test", 85_000, System.currentTimeMillis(), Category.TRANSFER, "FPX", "REF3"))

        val result = users.resetPassword(email.uppercase(), "newpass456")

        assertEquals(user.id, (result as ResetResult.Success).user.id)
        assertNull(users.authenticate(email, "oldpass123"))
        val signedIn = users.authenticate(email, "newpass456")!!
        assertEquals(user.id, signedIn.id)
        assertEquals(85_000L, signedIn.balanceSen)
        assertEquals(listOf("tx-keep"), txs.forUser(user.id).map { it.id })
    }

    @Test
    fun resetPasswordForUnknownEmailReportsNoAccount() {
        assertEquals(ResetResult.NoAccount, users.resetPassword(uniqueEmail(), "newpass456"))
    }

    @Test
    fun resetPasswordToCurrentPasswordIsRejected() {
        val email = uniqueEmail()
        newUser(email, "oldpass123")
        assertEquals(ResetResult.SameAsCurrent, users.resetPassword(email, "oldpass123"))
        assertNotNull(users.authenticate(email, "oldpass123"))
    }

    @Test
    fun resetPasswordLetsSocialAccountSignInWithPassword() {
        val email = uniqueEmail()
        val social = (users.socialUser(email, "Google User", emailVerified = true) as SocialResult.Success).user
        assertTrue(users.resetPassword(email, "newpass456") is ResetResult.Success)
        assertEquals(social.id, users.authenticate(email, "newpass456")!!.id)
    }

    // endregion

    // region Pockets

    @Test
    fun pocketTotalsSumOnlyThatUsersPocketMoves() {
        val a = newUser()
        val b = newUser()
        val now = System.currentTimeMillis()
        txs.record(a.id, Transaction("p1", "Moved to Travel Pocket", "t", -12_000, now, Category.SAVINGS, "Internal transfer", "R1", pocketId = "travel"))
        txs.record(a.id, Transaction("p2", "Moved to Travel Pocket", "t", -10_000, now, Category.SAVINGS, "Internal transfer", "R2", pocketId = "travel"))
        txs.record(a.id, Transaction("p3", "Moved to Emergency Fund", "t", -500, now, Category.SAVINGS, "Internal transfer", "R3", pocketId = "emergency"))
        txs.record(a.id, Transaction("f1", "Coffee", "t", -900, now, Category.FOOD, "DuitNow", "R4"))
        txs.record(b.id, Transaction("p4", "Moved to Travel Pocket", "t", -7_000, now, Category.SAVINGS, "Internal transfer", "R5", pocketId = "travel"))

        assertEquals(mapOf("travel" to 22_000L, "emergency" to 500L), txs.pocketTotals(a.id))
        assertEquals("travel", txs.forUser(a.id).first { it.id == "p1" }.pocketId)
    }

    @Test
    fun viewModelPocketMoveSurvivesRestart() {
        val user = newUser()
        val app = context as Application
        val main = InstrumentationRegistry.getInstrumentation()
        lateinit var vm: BankViewModel
        main.runOnMainSync {
            vm = BankViewModel(app)
            vm.loadUser(user.id) { throw AssertionError("user should exist") }
        }
        waitUntil { vm.userName.value == "Test User" }
        main.runOnMainSync {
            vm.topUp("Maybank2u", 5_000)
            vm.createPocket("Travel Pocket", "Tokyo", 800_000)
            assertTrue(vm.addToPocket(vm.pockets.value!!.single().id, 2_000) is TxResult.Success)
        }
        waitUntil { users.findById(user.id)!!.balanceSen == 3_000L }

        // A fresh ViewModel is what the next app launch gets.
        lateinit var reopened: BankViewModel
        main.runOnMainSync {
            reopened = BankViewModel(app)
            reopened.loadUser(user.id) { throw AssertionError("user should exist") }
        }
        waitUntil { reopened.userName.value == "Test User" }
        assertEquals(2_000L, reopened.pockets.value!!.single { it.name == "Travel Pocket" }.savedSen)
        assertEquals(3_000L, reopened.balance.value)
    }

    @Test
    fun upgradeFromVersion1KeepsDataAndRebuildsPockets() {
        val db = SQLiteDatabase.create(null)
        db.execSQL("CREATE TABLE users (id INTEGER PRIMARY KEY AUTOINCREMENT, name TEXT NOT NULL, email TEXT NOT NULL UNIQUE COLLATE NOCASE, password_hash TEXT NOT NULL, salt TEXT NOT NULL, balance_sen INTEGER NOT NULL, created_at INTEGER NOT NULL)")
        db.execSQL("CREATE TABLE transactions (user_id INTEGER NOT NULL REFERENCES users(id) ON DELETE CASCADE, id TEXT NOT NULL, title TEXT NOT NULL, subtitle TEXT NOT NULL, amount_sen INTEGER NOT NULL, timestamp INTEGER NOT NULL, category TEXT NOT NULL, method TEXT NOT NULL, reference TEXT NOT NULL, status TEXT NOT NULL, PRIMARY KEY (user_id, id))")
        db.execSQL("INSERT INTO users VALUES (7, 'Old User', 'old@example.com', 'h', 's', 85000, 0)")
        fun oldTx(id: String, title: String, amount: Long, category: String) = db.execSQL(
            "INSERT INTO transactions VALUES (7, ?, ?, 'sub', ?, 0, ?, 'm', 'ref', 'Successful')",
            arrayOf<Any>(id, title, amount, category),
        )
        oldTx("a", "Moved to Travel Pocket", -12_000, "SAVINGS")
        oldTx("b", "Moved to Travel Pocket", -10_000, "SAVINGS")
        oldTx("c", "Moved to Emergency Fund", -1_000, "SAVINGS")
        oldTx("d", "Coffee", -900, "FOOD")

        BankDbHelper.migrate(db, fromVersion = 1)

        db.rawQuery("SELECT id, pocket_id FROM transactions ORDER BY id", null).use { c ->
            val pockets = buildMap { while (c.moveToNext()) put(c.getString(0), c.getString(1)) }
            assertEquals(mapOf("a" to "travel", "b" to "travel", "c" to "emergency", "d" to null), pockets)
        }
        db.rawQuery("SELECT balance_sen FROM users WHERE id = 7", null).use { c ->
            assertTrue(c.moveToFirst())
            assertEquals(85_000L, c.getLong(0))
        }
        // Version 3 gives the old account the three pockets it already had, now as rows.
        db.rawQuery("SELECT id FROM pockets WHERE user_id = 7 ORDER BY created_at", null).use { c ->
            assertEquals(listOf("travel", "emergency", "laptop"), buildList { while (c.moveToNext()) add(c.getString(0)) })
        }
        db.close()
    }

    // endregion

    // region Save Pockets

    @Test
    fun pocketsCanBeCreatedReadUpdatedAndDeleted() {
        val pockets = PocketRepository(context)
        val a = newUser()
        val b = newUser()
        assertTrue("a new account has no pockets", pockets.forUser(a.id).isEmpty())

        val umrah = Pocket("p-1", "Umrah Fund", "2027", 0, 1_200_000)
        pockets.create(a.id, umrah)
        assertEquals(listOf(umrah), pockets.forUser(a.id))
        assertTrue(pockets.forUser(b.id).isEmpty())

        assertFalse("another user can't change it", pockets.update(b.id, umrah.copy(name = "Stolen")))
        val renamed = umrah.copy(name = "Umrah 2028", targetSen = 1_500_000)
        assertTrue(pockets.update(a.id, renamed))
        assertEquals(listOf(renamed), pockets.forUser(a.id))

        pockets.delete(a.id, "p-1", refund = null)
        assertTrue(pockets.forUser(a.id).isEmpty())
    }

    @Test
    fun deletingAPocketReturnsItsMoneyAndSurvivesRestart() {
        val user = newUser()
        val app = context as Application
        val main = InstrumentationRegistry.getInstrumentation()
        lateinit var vm: BankViewModel
        main.runOnMainSync {
            vm = BankViewModel(app)
            vm.loadUser(user.id) { throw AssertionError("user should exist") }
        }
        waitUntil { vm.userName.value == "Test User" }
        main.runOnMainSync {
            vm.topUp("Maybank2u", 5_000)
            vm.createPocket("Laptop", "", 450_000)
            vm.addToPocket(vm.pockets.value!!.single().id, 2_000)
        }
        waitUntil { users.findById(user.id)!!.balanceSen == 3_000L }
        main.runOnMainSync { vm.deletePocket(vm.pockets.value!!.single().id) }
        assertEquals(5_000L, vm.balance.value)

        waitUntil { users.findById(user.id)!!.balanceSen == 5_000L }
        assertTrue(PocketRepository(context).forUser(user.id).isEmpty())
        assertEquals("Returned from Laptop", txs.forUser(user.id).first().title)
    }

    @Test
    fun exchangeRatesAreReplacedAndReadBack() {
        val dao = RatesDao(context)
        dao.save(RateSheet(listOf(ExchangeRate(Currency.JPY, 2.9), ExchangeRate(Currency.USD, 4.1)), 1_000))
        val newer = RateSheet(listOf(ExchangeRate(Currency.USD, 4.2)), 2_000)
        dao.save(newer)
        assertEquals(newer, dao.load())
    }

    // endregion

    // region Transactions

    @Test
    fun recordSavesTransactionAndAppliesAmountToBalance() {
        val user = newUser()
        val tx = Transaction("tx-test-1", "Coffee", "Test", -1_250, System.currentTimeMillis(), Category.FOOD, "DuitNow", "REF1")
        txs.record(user.id, tx)

        assertEquals(-1_250L, users.findById(user.id)!!.balanceSen)
        val newest = txs.forUser(user.id).first()
        assertEquals("tx-test-1", newest.id)
        assertEquals(-1_250L, newest.amountSen)
        assertEquals(Category.FOOD, newest.category)
    }

    @Test
    fun usersOnlySeeTheirOwnTransactions() {
        val a = newUser()
        val b = newUser()
        val tx = Transaction("tx-only-a", "Only A", "Test", 5_000, System.currentTimeMillis(), Category.INCOME, "FPX", "REF2")
        txs.record(a.id, tx)

        assertTrue(txs.forUser(a.id).any { it.id == "tx-only-a" })
        assertFalse(txs.forUser(b.id).any { it.id == "tx-only-a" })
        assertEquals(0L, users.findById(b.id)!!.balanceSen)
    }

    // endregion

    // region SharedPreferences

    @Test
    fun sessionDefaultsToNoneAndCanBeSetAndCleared() {
        assertNull(prefs.sessionUserId)
        prefs.sessionUserId = 42
        assertEquals(42L, AppPrefs(context).sessionUserId)
        prefs.clearSession()
        assertNull(prefs.sessionUserId)
    }

    @Test
    fun rememberMeLastEmailAndHiddenBalanceArePersisted() {
        assertTrue(prefs.rememberMe)
        assertEquals("", prefs.lastEmail)
        assertFalse(prefs.balanceHidden)

        prefs.rememberMe = false
        prefs.lastEmail = "aisyah@gmail.com"
        prefs.balanceHidden = true

        val reread = AppPrefs(context)
        assertFalse(reread.rememberMe)
        assertEquals("aisyah@gmail.com", reread.lastEmail)
        assertTrue(reread.balanceHidden)
    }

    @Test
    fun cardSettingsAreStoredPerUser() {
        prefs.setCardFrozen(1, true)
        prefs.setCardMode(1, CardMode.PAYLATER)
        prefs.setCardDailyLimitSen(1, 300_000)

        assertTrue(prefs.cardFrozen(1, false))
        assertEquals(CardMode.PAYLATER, prefs.cardMode(1, CardMode.DEBIT))
        assertEquals(300_000L, prefs.cardDailyLimitSen(1, 150_000))

        // User 2 still gets the defaults.
        assertFalse(prefs.cardFrozen(2, false))
        assertEquals(CardMode.DEBIT, prefs.cardMode(2, CardMode.DEBIT))
        assertEquals(150_000L, prefs.cardDailyLimitSen(2, 150_000))
    }

    // endregion

    // region ViewModel end to end

    @Test
    fun viewModelLoadsUserAndSavesNewTransfer() {
        val user = newUser()
        prefs.setCardFrozen(user.id, true)
        val app = context as Application
        val main = InstrumentationRegistry.getInstrumentation()
        lateinit var vm: BankViewModel
        main.runOnMainSync {
            vm = BankViewModel(app)
            vm.loadUser(user.id) { throw AssertionError("user should exist") }
        }
        waitUntil { vm.userName.value == "Test User" }
        assertEquals(0L, vm.balance.value)
        assertEquals(true, vm.card.value!!.frozen)

        var result: TxResult? = null
        main.runOnMainSync { result = vm.sendDuitNow("Amelia", 2_000, "") }
        assertTrue("a new account has nothing to send", result is TxResult.Failure)

        main.runOnMainSync { result = vm.topUp("Maybank2u", 5_000) }
        assertTrue(result is TxResult.Success)
        main.runOnMainSync { result = vm.sendDuitNow("Amelia", 2_000, "") }
        assertTrue(result is TxResult.Success)

        waitUntil { users.findById(user.id)!!.balanceSen == 3_000L }
        val saved = (result as TxResult.Success).transaction
        val history = txs.forUser(user.id)
        assertEquals(2, history.size)
        assertTrue(history.any { it.id == saved.id && it.amountSen == -2_000L })
    }

    @Test
    fun viewModelShowsNoNameUntilTheAccountLoads() {
        val main = InstrumentationRegistry.getInstrumentation()
        lateinit var vm: BankViewModel
        main.runOnMainSync { vm = BankViewModel(context as Application) }
        assertEquals("", vm.userName.value)
        assertEquals("", vm.card.value!!.holder)
        val greeting = (vm.chat.value!!.single() as ChatMessage.Bot).text
        assertTrue(greeting, greeting.startsWith("Hi, I'm Solis AI."))

        val user = newUser()
        main.runOnMainSync { vm.loadUser(user.id) { throw AssertionError("user should exist") } }
        waitUntil { vm.userName.value == "Test User" }
        assertEquals("TEST USER", vm.card.value!!.holder)
        assertTrue((vm.chat.value!!.single() as ChatMessage.Bot).text.startsWith("Hi Test, I'm Solis AI."))
    }

    @Test
    fun viewModelReportsMissingUser() {
        val main = InstrumentationRegistry.getInstrumentation()
        var missing = false
        main.runOnMainSync { BankViewModel(context as Application).loadUser(Long.MAX_VALUE) { missing = true } }
        waitUntil { missing }
    }

    private fun waitUntil(timeoutMs: Long = 5_000, condition: () -> Boolean) {
        val end = System.currentTimeMillis() + timeoutMs
        while (System.currentTimeMillis() < end) {
            if (condition()) return
            Thread.sleep(50)
        }
        throw AssertionError("Condition not met within $timeoutMs ms")
    }

    // endregion
}
