package dev.ankiracha.importer

import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteException
import java.io.File

/**
 * [RevlogReader] sobre la copia temporal de la colección, con el SQLite de Android.
 * Solo lectura; [SqliteFile.prepare] ya quitó el modo WAL del encabezado.
 */
class AndroidRevlogReader(file: File) : RevlogReader {

    private val db: SQLiteDatabase = try {
        SQLiteDatabase.openDatabase(
            file.path,
            null,
            SQLiteDatabase.OPEN_READONLY or SQLiteDatabase.NO_LOCALIZED_COLLATORS,
        )
    } catch (e: SQLiteException) {
        throw ImportException(ImportError.DANADO, e)
    }

    override fun count(deckIds: Set<Long>?): Long = guarded {
        db.rawQuery(RevlogSql.count(deckIds), null).use { c -> if (c.moveToFirst()) c.getLong(0) else 0L }
    }

    override fun forEach(deckIds: Set<Long>?, block: (reviewIdMs: Long, cardId: Long) -> Unit) = guarded {
        db.rawQuery(RevlogSql.reviews(deckIds), null).use { c ->
            while (c.moveToNext()) block(c.getLong(0), c.getLong(1))
        }
    }

    override fun rolloverHour(): Int? {
        // Esquema 18: config.val es un blob con JSON ("4").
        runCatching {
            db.rawQuery(RevlogSql.ROLLOVER_CONFIG, null).use { c ->
                if (c.moveToFirst()) {
                    val raw = if (c.getType(0) == android.database.Cursor.FIELD_TYPE_BLOB) {
                        String(c.getBlob(0), Charsets.UTF_8)
                    } else {
                        c.getString(0)
                    }
                    RevlogSql.parseRollover(raw)?.let { return it }
                }
            }
        }
        // Esquema 11: col.conf.
        return runCatching {
            db.rawQuery(RevlogSql.ROLLOVER_LEGACY, null).use { c ->
                if (c.moveToFirst()) RevlogSql.parseRollover(c.getString(0)) else null
            }
        }.getOrNull()
    }

    override fun close() = db.close()

    /** Una tabla faltante o una base dañada se reportan como respaldo dañado. */
    private inline fun <T> guarded(block: () -> T): T = try {
        block()
    } catch (e: SQLiteException) {
        throw ImportException(ImportError.DANADO, e)
    }
}
