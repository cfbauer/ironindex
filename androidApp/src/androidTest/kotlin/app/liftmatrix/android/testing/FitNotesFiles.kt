package app.liftmatrix.android.testing

import android.database.sqlite.SQLiteDatabase
import app.liftmatrix.core.backup.FitNotesFixture
import java.io.File

/** FitNotes files for the device tests, from the shared tests' builder ([FitNotesFixture], SC-011). */
object FitNotesFiles {
    /** The FitNotes fixture written to [file] as a FitNotes backup would be, without Android's `android_metadata`. */
    fun write(file: File, without: Set<String> = emptySet()): File {
        val flags = SQLiteDatabase.CREATE_IF_NECESSARY or SQLiteDatabase.NO_LOCALIZED_COLLATORS
        SQLiteDatabase.openDatabase(file.path, null, flags).use { db ->
            db.beginTransaction()
            try {
                FitNotesFixture.statements(without).forEach { db.execSQL(it.sql, it.args.toTypedArray()) }
                db.setTransactionSuccessful()
            } finally {
                db.endTransaction()
            }
        }
        return file
    }
}
