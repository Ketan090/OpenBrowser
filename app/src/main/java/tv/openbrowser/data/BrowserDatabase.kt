package tv.openbrowser.data

import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper

/**
 * Plain SQLite via SQLiteOpenHelper. Room would add an annotation processor and
 * extra runtime code for a handful of tiny tables; this keeps the APK small and
 * startup fast while remaining fully structured.
 */
class BrowserDatabase private constructor(context: Context) :
    SQLiteOpenHelper(context.applicationContext, NAME, null, VERSION) {

    override fun onCreate(db: SQLiteDatabase) {
        db.execSQL(
            "CREATE TABLE history (" +
                "id INTEGER PRIMARY KEY AUTOINCREMENT," +
                "url TEXT NOT NULL," +
                "title TEXT," +
                "visited_at INTEGER NOT NULL," +
                "favicon BLOB)"
        )
        db.execSQL("CREATE INDEX idx_history_visited ON history(visited_at DESC)")
        db.execSQL("CREATE INDEX idx_history_url ON history(url)")

        db.execSQL(
            "CREATE TABLE bookmarks (" +
                "id INTEGER PRIMARY KEY AUTOINCREMENT," +
                "url TEXT NOT NULL UNIQUE," +
                "title TEXT," +
                "created_at INTEGER NOT NULL)"
        )

        db.execSQL(
            "CREATE TABLE shortcuts (" +
                "id INTEGER PRIMARY KEY AUTOINCREMENT," +
                "url TEXT NOT NULL UNIQUE," +
                "title TEXT," +
                "position INTEGER NOT NULL," +
                "accent INTEGER NOT NULL)"
        )
    }

    override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) {
        // Version 1 is the first public schema. Future migrations go here.
    }

    override fun onConfigure(db: SQLiteDatabase) {
        super.onConfigure(db)
        db.setForeignKeyConstraintsEnabled(true)
    }

    companion object {
        private const val NAME = "openbrowser.db"
        private const val VERSION = 1

        @Volatile
        private var instance: BrowserDatabase? = null

        fun get(context: Context): BrowserDatabase {
            return instance ?: synchronized(this) {
                instance ?: BrowserDatabase(context).also { instance = it }
            }
        }
    }
}
