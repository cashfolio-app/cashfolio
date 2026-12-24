package de.girocrab.wallet

import de.girocrab.wallet.core.*
import java.io.File
import java.lang.reflect.InvocationTargetException
import kotlin.random.Random
import kotlin.reflect.KClass
import kotlin.reflect.KFunction
import kotlin.reflect.KType
import kotlin.reflect.full.callSuspend
import kotlin.reflect.full.declaredMemberFunctions
import kotlin.reflect.full.primaryConstructor
import kotlin.reflect.full.valueParameters
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking

/** What the Swift class does on iOS, on top of the same Rust object. */
private class BridgeTransport : CoreTransport {
    private val bridge = uniffi.girocrab_core.WalletBridge()
    private val scope = CoroutineScope(Dispatchers.Default)
    override fun openVault(path: String, key: ByteArray) = bridge.openVault(path, key)
    override fun call(request: String) = bridge.call(request)
    override fun callAsync(request: String, onResult: (String) -> Unit) {
        scope.launch { onResult(bridge.callAsync(request)) }
    }
    override fun release(handle: Long) = bridge.release(handle.toULong())
}

/**
 * Android talks to the Rust core through typed bindings, iOS through JSON. Both must behave
 * the same, so this makes the same random calls on two copies of a vault and compares every
 * result and error.
 */
class CoreAdaptersTest {
    private val key = ByteArray(32) { (it * 7).toByte() }
    private val dir = kotlin.io.path.createTempDirectory("vaults").toFile()
    private val typed: WalletCore = UniffiWalletCore()
    private val json: WalletCore = JsonWalletCore(BridgeTransport())

    /** These need a bank server, or are covered by their own test. */
    private val skipped = setOf(
        "beginEnableBankingEnrollment", "listEnableBankingAspsps", "beginSync", "writeBackup", "restoreBackup", "seedDemoData", "close",
    )

    /** Need an offline account or matching bookings, which random IDs don't hit. */
    private val coveredBelow = setOf(
        "addFintsConnection", "correctOfflineBalance", "mergePossibleDuplicate", "saveManualBooking", "setAccountOpeningBalance",
    )

    private fun vaultPair(): Pair<Vault, Vault> {
        val a = File(dir, "a.sqlite")
        typed.openVault(a.path, key).use { it.seedDemoData() }
        val b = File(dir, "b.sqlite")
        for (suffix in listOf("", "-wal")) File(a.path + suffix).takeIf { it.exists() }?.copyTo(File(b.path + suffix))
        return typed.openVault(a.path, key) to json.openVault(b.path, key)
    }

    private fun normalized(value: Any?): String = value.toString()
        .replace(Regex("[0-9a-fA-F]{8}-(?:[0-9a-fA-F]{4}-){3}[0-9a-fA-F]{12}"), "<uuid>")
        .replace(Regex("\\b1[789]\\d{8}(?:\\d{3})?\\b"), "<time>")
        // Default colors follow from the account's random ID. Colors set by a call stay in.
        .replace(defaultColor, "<default color>")

    private val defaultColor =
        Regex("#(?:2563EB|D97706|059669|DC2626|C026D3|65A30D|DB2777|7C3AED|0891B2|EA580C|4F46E5|0D9488)")

    private fun outcome(call: () -> Any?): String = try {
        "ok " + normalized(call())
    } catch (e: Exception) {
        val cause = if (e is InvocationTargetException) e.targetException else e
        "${cause::class.simpleName}: ${normalized(cause.message)}"
    }

    @Test
    fun randomCallsGiveTheSameResults() {
        val (a, b) = vaultPair()
        val random = Random(42)
        val methods = Vault::class.declaredMemberFunctions.filter { it.name !in skipped }.sortedBy { it.name }
        val succeeded = mutableSetOf<String>()
        repeat(60) { round ->
            for (method in methods.shuffled(random)) {
                val args = method.valueParameters.map { sample(it.type, it.name.orEmpty(), random) }
                val left = outcome { method.invokeOn(a, args) }
                val right = outcome { method.invokeOn(b, args) }
                assertEquals(left, right, "round $round: ${method.name}$args")
                if (left.startsWith("ok ")) succeeded += method.name
            }
        }
        val never = methods.map { it.name } - succeeded
        println("${methods.size} methods compared, never successful: $never")
        assertEquals(coveredBelow, never.toSet(), "Methods that only ever failed")
        a.close()
        b.close()
    }

    @Test
    fun offlineAccountsBehaveTheSame() {
        val results = vaultPair().toList().map { vault ->
            vault.use {
                val random = Random(7)
                val account = vault.createOfflineAccount("Bargeld", AccountKind.CASH, "EUR", 10_000)
                val steps = mutableListOf<String>()
                vault.setAccountOpeningBalance(account, 25_050, "2026-01-01")
                repeat(200) {
                    val setup = sample(ManualBookingSetup::class, "", random) as ManualBookingSetup
                    steps += outcome { vault.saveManualBooking(account, null, setup) }
                }
                steps += outcome { vault.correctOfflineBalance(account, -4_242) }
                steps += outcome { vault.listAccounts().single { it.id == account } }
                steps += outcome { vault.listTransactions(
                    BookingFilter(
                        accountIds = listOf(account), categoryId = null, includeSubcategories = false, uncategorizedOnly = false,
                        search = null, dateFrom = null, dateTo = null, limit = 500u, offset = 0u, scope = BookingScope.entries.first(),
                        merchantKey = null, direction = BookingDirection.entries.first(), checked = null, wholeDays = true,
                    ),
                ) }
                steps += outcome { vault.possibleDuplicates() }
                steps
            }
        }
        println("Manual bookings saved: ${results[0].count { it.startsWith("ok ") } - 4} of 200")
        assertTrue(results[0].count { it.startsWith("ok ") } > 50, results[0].take(5).toString())
        assertEquals(results[0], results[1])
    }

    @Test
    fun simulatedBankSyncGivesTheSameSteps() = runBlocking {
        val (a, b) = vaultPair()
        val results = listOf(a, b).map { vault ->
            val steps = mutableListOf<String>()
            val connection = vault.addFintsConnection("12030000", "https://example.invalid/fints", "Demo", "user", "")
            vault.beginSync(connection, "secret", true).use { session ->
                steps += normalized(session.bankName())
                var step = session.start()
                repeat(20) {
                    steps += normalized(step)
                    step = when (step::class.simpleName) {
                        "Challenge" -> session.submitCode("123456")
                        "Finished" -> return@repeat
                        else -> session.poll()
                    }
                }
                steps += session.isFetching().toString()
            }
            steps += normalized(vault.listAccounts())
            steps
        }
        println("Sync steps: ${results[0].map { it.take(60) }.distinct()}")
        assertEquals(results[0], results[1])
        a.close()
        b.close()
    }

    @Test
    fun backupsMoveBetweenAdapters() {
        val (a, b) = vaultPair()
        val id = a.createOfflineAccount("Only in the backup", AccountKind.CASH, "EUR", 12_345)
        val backup = File(dir, "backup.sqlite").path
        a.writeBackup(backup, "correct horse")
        assertEquals(outcome { a.restoreBackup(backup, "wrong") }, outcome { b.restoreBackup(backup, "wrong") })
        b.restoreBackup(backup, "correct horse")
        assertEquals("Only in the backup", b.listAccounts().single { it.id == id }.name)
        assertEquals(normalized(a.listAccounts()), normalized(b.listAccounts()))
        a.close()
        b.close()
    }

    @Test
    fun topLevelCallsMatch() {
        assertEquals(typed.fintsPresets(), json.fintsPresets())
        assertEquals(typed.fintsBuiltinProductIdAvailable(), json.fintsBuiltinProductIdAvailable())
        for (query in listOf("DKB", "sparkasse", "12030000", "", "ü'\"\\\n")) {
            assertEquals(typed.searchBanks(query, emptyList(), 30u), json.searchBanks(query, emptyList(), 30u))
        }
        val wrongKey = ByteArray(32)
        val file = File(dir, "locked.sqlite").path
        typed.openVault(file, key).close()
        assertEquals(outcome { typed.openVault(file, wrongKey) }, outcome { json.openVault(file, wrongKey) })
    }

    private fun KFunction<*>.invokeOn(target: Any, args: List<Any?>): Any? =
        if (isSuspend) runBlocking { callSuspend(target, *args.toTypedArray()) } else call(target, *args.toTypedArray())

    private fun sample(type: KType, name: String, random: Random): Any? {
        if (type.isMarkedNullable && random.nextInt(3) == 0) return null
        return when (val cls = type.classifier as KClass<*>) {
            Long::class -> when {
                "ents" in name -> random.nextLong(-500_000, 500_000)
                "nix" in name -> 1_760_000_000L
                else -> random.nextLong(1, 12)
            }
            Int::class -> if ("year" in name) 2026 else random.nextInt(0, 40)
            UInt::class -> random.nextInt(1, 13).toUInt()
            UByte::class -> random.nextInt(0, 256).toUByte()
            Double::class -> random.nextInt(1, 100_000) / 1000.0
            Boolean::class -> random.nextBoolean()
            ByteArray::class -> "Datum;Name;Betrag;Währung\n05.0${random.nextInt(1, 9)}.2026;Bäcker „Süß“;-${random.nextInt(1, 90)},50;EUR\n".encodeToByteArray()
            String::class -> text(name, random)
            List::class -> List(random.nextInt(0, 4)) { sample(type.arguments[0].type!!, name, random) }.distinct()
            else -> when {
                cls.java.isEnum -> cls.java.enumConstants.random(random)
                cls.isSealed -> sample(cls.sealedSubclasses.random(random), name, random)
                else -> sample(cls, name, random)
            }
        }
    }

    private fun sample(cls: KClass<*>, @Suppress("UNUSED_PARAMETER") name: String, random: Random): Any =
        cls.objectInstance ?: cls.primaryConstructor!!.let { make ->
            make.callBy(make.parameters.associateWith { sample(it.type, it.name.orEmpty(), random) })
        }

    private var names = 0

    private fun text(name: String, random: Random): String = when {
        "date" in name.lowercase() || name == "from" || name == "to" -> "2026-0${random.nextInt(1, 10)}-1${random.nextInt(0, 10)}"
        "currency" in name -> "EUR"
        "color" in name -> "#1E88E5"
        name == "id" || name == "key" -> "item-${random.nextInt(1, 6)}"
        name == "mode" -> listOf("builtin", "own", "auto").random(random)
        "file" in name -> "export.csv"
        // Unique, because the core numbers equal names in the order of their random IDs.
        "name" in name.lowercase() -> "Käse & \"Brot\" \\ 🦀 ${++names}"
        else -> listOf("Miete", "Käse & Brot", "Line\nbreak \"quoted\" \\", "", "🦀 €", "abc").random(random)
    }
}
