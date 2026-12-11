package com.dharmanishitrust.app

import android.content.Context
import android.util.Base64
import net.zetetic.database.sqlcipher.SQLiteDatabase
import net.zetetic.database.sqlcipher.SQLiteOpenHelper
import org.json.JSONArray
import org.json.JSONObject
import java.security.SecureRandom
import java.time.LocalDate
import java.util.UUID

sealed interface AddOutcome {
    data class Saved(val receiptNo: String?) : AddOutcome
    data class Rejected(val verdict: Verdict) : AddOutcome
}

/** Everything the screens need, read in one consistent pass. Newest entries first. */
class Snapshot(val entries: List<Entry>, val summary: Summary) {
    val cancelledIds: Set<Long> = Ledger.reversedIds(entries)
}

/**
 * SQLCipher-encrypted books. Rows are only ever added: a mistake is cancelled with a reversal row,
 * never edited or deleted. All methods block: call them off the main thread.
 */
class TrustDb(context: Context, name: String, passphrase: ByteArray) :
    SQLiteOpenHelper(context.applicationContext, name, passphrase, null, 2, 0, null, null, false) {

    override fun onCreate(db: SQLiteDatabase) = createTables(db)

    private fun createTables(db: SQLiteDatabase) {
        db.execSQL(
            """CREATE TABLE entry (
                id INTEGER PRIMARY KEY AUTOINCREMENT,
                uid TEXT NOT NULL UNIQUE,
                kind TEXT NOT NULL CHECK (kind IN ('DONATION','EXPENSE','TRANSFER')),
                method TEXT NOT NULL,
                amount_paise INTEGER NOT NULL CHECK (amount_paise > 0),
                epoch_day INTEGER NOT NULL,
                party TEXT NOT NULL,
                phone TEXT NOT NULL,
                reference TEXT NOT NULL,
                purpose TEXT NOT NULL,
                remarks TEXT NOT NULL,
                receipt_no TEXT UNIQUE,
                cheque_status TEXT CHECK (cheque_status IS NULL OR cheque_status IN ('PENDING','CLEARED','REJECTED')),
                mult INTEGER NOT NULL CHECK (mult IN (1,-1)),
                reversal_of INTEGER UNIQUE REFERENCES entry(id),
                created_at INTEGER NOT NULL
            )"""
        )
        db.execSQL(
            """CREATE TABLE alloc (
                entry_id INTEGER NOT NULL REFERENCES entry(id),
                fund TEXT NOT NULL,
                amount_paise INTEGER NOT NULL CHECK (amount_paise > 0),
                PRIMARY KEY (entry_id, fund)
            )"""
        )
        db.execSQL(
            """CREATE TABLE audit (
                id INTEGER PRIMARY KEY AUTOINCREMENT,
                entry_id INTEGER NOT NULL,
                at INTEGER NOT NULL,
                action TEXT NOT NULL,
                detail TEXT NOT NULL
            )"""
        )
        db.execSQL("CREATE INDEX idx_entry_day ON entry(epoch_day DESC, id DESC)")
        db.execSQL("CREATE INDEX idx_alloc_fund ON alloc(fund)")
    }

    override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) {
        if (oldVersion < 2) {
            createTables(db)
            // The first version kept one row per donation/expense in "tx". Carry them over as cash entries.
            db.execSQL(
                """INSERT INTO entry (uid,kind,method,amount_paise,epoch_day,party,phone,reference,purpose,remarks,
                       receipt_no,cheque_status,mult,reversal_of,created_at)
                   SELECT 'legacy-' || id, type, 'CASH', amount_paise, epoch_day, party, '', '', '', note,
                       CASE WHEN type='DONATION' THEN 'DNT/legacy/' || printf('%04d', id) ELSE NULL END,
                       NULL, 1, NULL, created_at FROM tx ORDER BY id"""
            )
            db.execSQL(
                """INSERT INTO alloc (entry_id, fund, amount_paise)
                   SELECT e.id, t.fund, t.amount_paise FROM tx t JOIN entry e ON e.uid = 'legacy-' || t.id"""
            )
            db.execSQL("ALTER TABLE tx RENAME TO tx_legacy_v1")
        }
    }

    // ───────────── reading ─────────────

    private fun loadAll(db: SQLiteDatabase): List<Entry> {
        val allocs = HashMap<Long, MutableList<Allocation>>()
        db.rawQuery("SELECT entry_id, fund, amount_paise FROM alloc", arrayOf<String>()).use { c ->
            while (c.moveToNext()) {
                val fund = Fund.fromKey(c.getString(1)) ?: continue
                allocs.getOrPut(c.getLong(0)) { ArrayList() } += Allocation(fund, c.getLong(2))
            }
        }
        val out = ArrayList<Entry>()
        db.rawQuery(
            "SELECT id,uid,kind,method,amount_paise,epoch_day,party,phone,reference,purpose,remarks," +
                "receipt_no,cheque_status,mult,reversal_of,created_at FROM entry ORDER BY id ASC",
            arrayOf<String>()
        ).use { c ->
            while (c.moveToNext()) {
                val id = c.getLong(0)
                out += Entry(
                    id = id,
                    uid = c.getString(1),
                    kind = Kind.valueOf(c.getString(2)),
                    method = Method.valueOf(c.getString(3)),
                    amountPaise = c.getLong(4),
                    epochDay = c.getLong(5),
                    party = c.getString(6),
                    phone = c.getString(7),
                    reference = c.getString(8),
                    purpose = c.getString(9),
                    remarks = c.getString(10),
                    receiptNo = if (c.isNull(11)) null else c.getString(11),
                    chequeStatus = if (c.isNull(12)) null else ChequeStatus.valueOf(c.getString(12)),
                    mult = c.getInt(13),
                    reversalOf = if (c.isNull(14)) null else c.getLong(14),
                    createdAt = c.getLong(15),
                    allocations = allocs[id] ?: emptyList()
                )
            }
        }
        return out
    }

    fun snapshot(todayEpochDay: Long): Snapshot {
        val all = loadAll(readableDatabase)
        return Snapshot(all.asReversed(), Ledger.summarize(all, todayEpochDay))
    }

    fun count(): Long =
        readableDatabase.rawQuery("SELECT COUNT(*) FROM entry", arrayOf<String>())
            .use { c -> if (c.moveToFirst()) c.getLong(0) else 0L }

    // ───────────── writing ─────────────

    private fun insertEntry(db: SQLiteDatabase, e: Entry): Long {
        db.execSQL(
            """INSERT INTO entry (uid,kind,method,amount_paise,epoch_day,party,phone,reference,purpose,remarks,
                   receipt_no,cheque_status,mult,reversal_of,created_at)
               VALUES (?,?,?,?,?,?,?,?,?,?,?,?,?,?,?)""",
            arrayOf<Any?>(
                e.uid, e.kind.name, e.method.name, e.amountPaise, e.epochDay, e.party, e.phone, e.reference,
                e.purpose, e.remarks, e.receiptNo, e.chequeStatus?.name, e.mult, e.reversalOf, e.createdAt
            )
        )
        val id = db.rawQuery("SELECT last_insert_rowid()", arrayOf<String>())
            .use { c -> c.moveToFirst(); c.getLong(0) }
        for (a in e.allocations) {
            db.execSQL(
                "INSERT INTO alloc (entry_id, fund, amount_paise) VALUES (?,?,?)",
                arrayOf<Any?>(id, a.fund.key, a.paise)
            )
        }
        return id
    }

    private fun logAudit(db: SQLiteDatabase, entryId: Long, action: String, detail: String) {
        db.execSQL(
            "INSERT INTO audit (entry_id, at, action, detail) VALUES (?,?,?,?)",
            arrayOf<Any?>(entryId, System.currentTimeMillis(), action, detail)
        )
    }

    /** Checks the rules and, if everything is fine, saves the entry. Atomic. */
    fun add(new: NewEntry, allowDuplicate: Boolean): AddOutcome {
        val today = LocalDate.now().toEpochDay()
        val db = writableDatabase
        db.beginTransaction()
        try {
            val existing = loadAll(db)
            when (val verdict = Ledger.check(existing, new, today, allowDuplicate)) {
                Verdict.Ok -> Unit
                is Verdict.AlreadySaved -> return AddOutcome.Saved(verdict.receiptNo)
                else -> return AddOutcome.Rejected(verdict)
            }
            val entry = Ledger.build(existing, new, System.currentTimeMillis())
            insertEntry(db, entry)
            db.setTransactionSuccessful()
            return AddOutcome.Saved(entry.receiptNo)
        } finally {
            db.endTransaction()
        }
    }

    /** Cancels an entry by adding a reversal. The original stays in the books. */
    fun cancel(entryId: Long, reason: String): Verdict {
        val today = LocalDate.now().toEpochDay()
        val db = writableDatabase
        db.beginTransaction()
        try {
            val existing = loadAll(db)
            val target = existing.firstOrNull { it.id == entryId } ?: return Verdict.Invalid("Entry not found.")
            val verdict = Ledger.checkReversal(existing, target, reason, today)
            if (verdict != Verdict.Ok) return verdict
            val reversal = Ledger.reversalOf(target, UUID.randomUUID().toString(), reason, System.currentTimeMillis())
            insertEntry(db, reversal)
            logAudit(db, entryId, "CANCELLED", reason.trim())
            db.setTransactionSuccessful()
            return Verdict.Ok
        } finally {
            db.endTransaction()
        }
    }

    fun setChequeStatus(entryId: Long, status: ChequeStatus): Verdict {
        val db = writableDatabase
        db.beginTransaction()
        try {
            val existing = loadAll(db)
            val target = existing.firstOrNull { it.id == entryId } ?: return Verdict.Invalid("Entry not found.")
            val verdict = Ledger.checkChequeChange(existing, target, status)
            if (verdict != Verdict.Ok) return verdict
            db.execSQL(
                "UPDATE entry SET cheque_status=? WHERE id=? AND cheque_status='PENDING'",
                arrayOf<Any?>(status.name, entryId)
            )
            logAudit(db, entryId, "CHEQUE_" + status.name, "Cheque ${target.reference} marked ${status.name.lowercase()}")
            db.setTransactionSuccessful()
            return Verdict.Ok
        } finally {
            db.endTransaction()
        }
    }

    // ───────────── backup / restore ─────────────

    fun exportJson(): JSONObject {
        val db = readableDatabase
        val entries = JSONArray()
        for (e in loadAll(db)) {
            val alloc = JSONArray()
            e.allocations.forEach { alloc.put(JSONObject().put("fund", it.fund.key).put("paise", it.paise)) }
            entries.put(
                JSONObject()
                    .put("id", e.id).put("uid", e.uid).put("kind", e.kind.name).put("method", e.method.name)
                    .put("paise", e.amountPaise).put("day", e.epochDay).put("party", e.party)
                    .put("phone", e.phone).put("ref", e.reference).put("purpose", e.purpose)
                    .put("remarks", e.remarks).put("receipt", e.receiptNo ?: JSONObject.NULL)
                    .put("cheque", e.chequeStatus?.name ?: JSONObject.NULL).put("mult", e.mult)
                    .put("revOf", e.reversalOf ?: JSONObject.NULL).put("at", e.createdAt).put("alloc", alloc)
            )
        }
        val audit = JSONArray()
        db.rawQuery("SELECT entry_id, at, action, detail FROM audit ORDER BY id ASC", arrayOf<String>()).use { c ->
            while (c.moveToNext()) {
                audit.put(
                    JSONObject().put("entry", c.getLong(0)).put("at", c.getLong(1))
                        .put("action", c.getString(2)).put("detail", c.getString(3))
                )
            }
        }
        return JSONObject().put("entries", entries).put("audit", audit)
    }

    /**
     * Restores a backup. Refuses unless this phone has no records yet, so restoring can never
     * duplicate or overwrite existing data. Everything is validated first; all-or-nothing.
     * @return number of entries restored, or -1 if records already exist.
     */
    fun importJson(data: JSONObject): Int {
        val rows = data.getJSONArray("entries")
        val parsed = ArrayList<Entry>(rows.length())
        for (i in 0 until rows.length()) {
            val o = rows.getJSONObject(i)
            val alloc = o.getJSONArray("alloc")
            val allocations = (0 until alloc.length()).map {
                val a = alloc.getJSONObject(it)
                Allocation(
                    Fund.fromKey(a.getString("fund")) ?: throw IllegalArgumentException("bad fund"),
                    a.getLong("paise").also { p -> require(p in 1..MAX_PAISE) { "bad amount" } }
                )
            }
            val entry = Entry(
                id = o.getLong("id"), uid = o.getString("uid"),
                kind = Kind.valueOf(o.getString("kind")), method = Method.valueOf(o.getString("method")),
                amountPaise = o.getLong("paise").also { require(it in 1..MAX_PAISE) { "bad amount" } },
                epochDay = o.getLong("day"), party = o.getString("party"), phone = o.getString("phone"),
                reference = o.getString("ref"), purpose = o.getString("purpose"), remarks = o.getString("remarks"),
                receiptNo = if (o.isNull("receipt")) null else o.getString("receipt"),
                chequeStatus = if (o.isNull("cheque")) null else ChequeStatus.valueOf(o.getString("cheque")),
                mult = o.getInt("mult").also { require(it == 1 || it == -1) { "bad sign" } },
                reversalOf = if (o.isNull("revOf")) null else o.getLong("revOf"),
                createdAt = o.getLong("at"), allocations = allocations
            )
            if (entry.kind != Kind.TRANSFER) require(allocations.sumOf { it.paise } == entry.amountPaise) { "split mismatch" }
            parsed += entry
        }
        val auditRows = data.optJSONArray("audit") ?: JSONArray()

        val db = writableDatabase
        db.beginTransaction()
        try {
            val existing = db.rawQuery("SELECT COUNT(*) FROM entry", arrayOf<String>())
                .use { c -> if (c.moveToFirst()) c.getLong(0) else 0L }
            if (existing > 0) return -1
            for (e in parsed) {
                db.execSQL(
                    """INSERT INTO entry (id,uid,kind,method,amount_paise,epoch_day,party,phone,reference,purpose,remarks,
                           receipt_no,cheque_status,mult,reversal_of,created_at)
                       VALUES (?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?)""",
                    arrayOf<Any?>(
                        e.id, e.uid, e.kind.name, e.method.name, e.amountPaise, e.epochDay, e.party, e.phone,
                        e.reference, e.purpose, e.remarks, e.receiptNo, e.chequeStatus?.name, e.mult,
                        e.reversalOf, e.createdAt
                    )
                )
                for (a in e.allocations) {
                    db.execSQL(
                        "INSERT INTO alloc (entry_id, fund, amount_paise) VALUES (?,?,?)",
                        arrayOf<Any?>(e.id, a.fund.key, a.paise)
                    )
                }
            }
            for (i in 0 until auditRows.length()) {
                val a = auditRows.getJSONObject(i)
                db.execSQL(
                    "INSERT INTO audit (entry_id, at, action, detail) VALUES (?,?,?,?)",
                    arrayOf<Any?>(a.getLong("entry"), a.getLong("at"), a.getString("action"), a.getString("detail"))
                )
            }
            db.setTransactionSuccessful()
            return parsed.size
        } finally {
            db.endTransaction()
        }
    }
}

/**
 * Owns the single open [TrustDb]. The database passphrase is 32 random bytes, wrapped with the
 * Android Keystore AES key (see [PinVault]) so the file is unreadable without this device's key.
 */
internal object TrustStore {
    private const val PREFS = "trust_db_key"
    private const val KEY = "wrapped_passphrase"
    private const val DB_NAME = "trust_records.db"

    private var db: TrustDb? = null
    private var libraryLoaded = false

    @Synchronized
    fun get(context: Context): TrustDb {
        db?.let { return it }
        return open(context).also { db = it }
    }

    /**
     * A separate short-lived connection for the background backup, so the nightly job never
     * shares (or closes) the connection used by the screen. The caller must close() it.
     */
    @Synchronized
    fun openTemporary(context: Context): TrustDb = open(context)

    private fun open(context: Context): TrustDb {
        if (!libraryLoaded) {
            System.loadLibrary("sqlcipher")
            libraryLoaded = true
        }
        val app = context.applicationContext
        val prefs = app.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val stored = prefs.getString(KEY, null)
        val passphrase = if (stored != null) {
            PinVault.unwrap(Base64.decode(stored, Base64.NO_WRAP))
        } else {
            val fresh = ByteArray(32).also { SecureRandom().nextBytes(it) }
            prefs.edit().putString(KEY, Base64.encodeToString(PinVault.wrap(fresh), Base64.NO_WRAP)).commit()
            fresh
        }
        return TrustDb(app, DB_NAME, passphrase)
    }

    /** Closes the database (called when the app locks). It is re-opened on the next login. */
    @Synchronized
    fun close() {
        db?.close()
        db = null
    }

    /** Irreversibly deletes all records and the key that protects them. */
    @Synchronized
    fun wipe(context: Context) {
        close()
        val app = context.applicationContext
        app.deleteDatabase(DB_NAME)
        app.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().clear().commit()
    }
}
