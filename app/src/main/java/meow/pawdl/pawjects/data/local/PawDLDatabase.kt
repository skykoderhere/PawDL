package meow.pawdl.pawjects.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

@Database(
    entities = [DownloadTaskEntity::class],
    version = 3,
    exportSchema = false
)
abstract class PawDLDatabase : RoomDatabase() {
    abstract fun downloadTaskDao(): DownloadTaskDao

    companion object {
        @Volatile
        private var instance: PawDLDatabase? = null

        /**
         * Safe non-destructive migration adding HTTP Range, pause/resume,
         * category routing, header forwarding, and SHA-256 verification columns.
         */
        val MIGRATION_2_3 = object : Migration(2, 3) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE download_tasks ADD COLUMN taskKind TEXT NOT NULL DEFAULT 'MEDIA'")
                db.execSQL("ALTER TABLE download_tasks ADD COLUMN fileCategory TEXT NOT NULL DEFAULT 'VIDEO'")
                db.execSQL("ALTER TABLE download_tasks ADD COLUMN mimeType TEXT DEFAULT NULL")
                db.execSQL("ALTER TABLE download_tasks ADD COLUMN bytesDownloaded INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE download_tasks ADD COLUMN totalBytes INTEGER NOT NULL DEFAULT -1")
                db.execSQL("ALTER TABLE download_tasks ADD COLUMN etag TEXT DEFAULT NULL")
                db.execSQL("ALTER TABLE download_tasks ADD COLUMN lastModified TEXT DEFAULT NULL")
                db.execSQL("ALTER TABLE download_tasks ADD COLUMN acceptsRanges INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE download_tasks ADD COLUMN tempFilePath TEXT DEFAULT NULL")
                db.execSQL("ALTER TABLE download_tasks ADD COLUMN headersJson TEXT DEFAULT NULL")
                db.execSQL("ALTER TABLE download_tasks ADD COLUMN expectedSha256 TEXT DEFAULT NULL")
                db.execSQL("ALTER TABLE download_tasks ADD COLUMN actualSha256 TEXT DEFAULT NULL")
            }
        }

        fun getInstance(context: Context): PawDLDatabase {
            return instance ?: synchronized(this) {
                instance ?: Room.databaseBuilder(
                    context.applicationContext,
                    PawDLDatabase::class.java,
                    "pawdl.db"
                )
                    .addMigrations(MIGRATION_2_3)
                    .fallbackToDestructiveMigration(dropAllTables = true)
                    .build()
                    .also { instance = it }
            }
        }
    }
}
