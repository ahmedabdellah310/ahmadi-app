package io.github.sammynashed.emran.data.local.db

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import io.github.sammynashed.emran.data.local.model.HelpChatMessageEntity
import io.github.sammynashed.emran.data.local.model.PrayerOffset
import io.github.sammynashed.emran.data.local.model.CustomTasbeeh

@Database(
    entities = [PrayerOffset::class, CustomTasbeeh::class, HelpChatMessageEntity::class],
    version = 10,
    exportSchema = false
)
abstract class AppDatabase : RoomDatabase() {

    abstract fun prayerDao(): PrayerDao
    abstract fun tasbeehDao(): TasbeehDao
    abstract fun helpChatDao(): HelpChatDao

    companion object {
        @Volatile
        private var INSTANCE: AppDatabase? = null

        /**
         * v9 drops the prayer log and the Qada tallies: Emran no longer records
         * which prayers were prayed or missed. An explicit migration rather than
         * the destructive fallback, because that fallback would also wipe the
         * Fine-Tune offsets and the user's own tasbeehs, which are kept.
         */
        private val MIGRATION_8_9 = object : Migration(8, 9) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("DROP TABLE IF EXISTS prayer_records")
                db.execSQL("DROP TABLE IF EXISTS qada_tally")
            }
        }

        /** v10 adds the «مساعد الأحمدي AI» chat cache (see HelpChatMessageEntity). */
        private val MIGRATION_9_10 = object : Migration(9, 10) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `help_chat_messages` (" +
                        "`localId` TEXT NOT NULL, `remoteId` TEXT, `sessionKey` TEXT NOT NULL, " +
                        "`direction` TEXT NOT NULL, `kind` TEXT NOT NULL, `content` TEXT NOT NULL, " +
                        "`mediaUrl` TEXT, `localMediaPath` TEXT, `replyToId` TEXT, " +
                        "`reactionsJson` TEXT NOT NULL, `deletedForJson` TEXT NOT NULL, " +
                        "`deletedForEveryone` INTEGER NOT NULL, `hiddenLocally` INTEGER NOT NULL, " +
                        "`pinnedLocally` INTEGER NOT NULL, `voiceDurationSec` INTEGER NOT NULL, " +
                        "`status` TEXT NOT NULL, `createdAt` INTEGER NOT NULL, " +
                        "PRIMARY KEY(`localId`))"
                )
            }
        }

        fun getDatabase(context: Context): AppDatabase {
            return INSTANCE ?: synchronized(this) {
                val instance = Room.databaseBuilder(
                    context.applicationContext,
                    AppDatabase::class.java,
                    "emran_salah_db"
                )
                .addMigrations(MIGRATION_8_9, MIGRATION_9_10)
                .fallbackToDestructiveMigration()
                .build()
                INSTANCE = instance
                instance
            }
        }
    }
}
