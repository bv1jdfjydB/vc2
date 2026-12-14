package com.example.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import com.example.data.local.dao.*
import com.example.data.local.entities.*

@Database(
    entities = [
        UserProfileEntity::class,
        EphemeralMessageEntity::class,
        VoiceRoomEntity::class,
        SocialPostEntity::class,
        StoryEntity::class,
        KycSubmissionEntity::class,
        WholesaleProductEntity::class,
        SavedPostEntity::class,
        PendingOperationEntity::class
    ],
    version = 16,
    exportSchema = false
)
abstract class AppDatabase : RoomDatabase() {
    abstract fun userDao(): UserDao
    abstract fun messageDao(): MessageDao
    abstract fun voiceRoomDao(): VoiceRoomDao
    abstract fun socialFeedDao(): SocialFeedDao
    abstract fun kycDao(): KycDao
    abstract fun wholesaleProductDao(): WholesaleProductDao
    abstract fun savedPostDao(): SavedPostDao
    abstract fun pendingOperationDao(): PendingOperationDao

    companion object {
        @Volatile
        private var INSTANCE: AppDatabase? = null

        private fun hasColumn(db: SupportSQLiteDatabase, table: String, column: String): Boolean {
            db.query("PRAGMA table_info(`$table`)").use { cursor ->
                val nameIdx = cursor.getColumnIndex("name")
                if (nameIdx < 0) return false
                while (cursor.moveToNext()) {
                    if (cursor.getString(nameIdx) == column) return true
                }
            }
            return false
        }

        private fun ensureColumn(
            db: SupportSQLiteDatabase,
            table: String,
            column: String,
            columnDefSql: String
        ) {
            if (!hasColumn(db, table, column)) {
                db.execSQL("ALTER TABLE `$table` ADD COLUMN `$column` $columnDefSql")
            }
        }

        private fun migrateLegacyToV8(db: SupportSQLiteDatabase) {
            db.execSQL(
                """
                CREATE TABLE IF NOT EXISTS `users` (
                    `id` TEXT NOT NULL,
                    `name` TEXT NOT NULL DEFAULT '',
                    `handle` TEXT NOT NULL DEFAULT '',
                    `accountType` TEXT NOT NULL DEFAULT 'STANDARD',
                    `verificationStatus` TEXT NOT NULL DEFAULT 'UNVERIFIED',
                    `wilaya` TEXT NOT NULL DEFAULT 'الجزائر (16)',
                    `companyName` TEXT NOT NULL DEFAULT '',
                    `bio` TEXT NOT NULL DEFAULT '',
                    `portfolioValuation` TEXT NOT NULL DEFAULT '',
                    `avatarUrl` TEXT NOT NULL DEFAULT '',
                    `phone` TEXT NOT NULL DEFAULT '',
                    `email` TEXT NOT NULL DEFAULT '',
                    `firstName` TEXT NOT NULL DEFAULT '',
                    `lastName` TEXT NOT NULL DEFAULT '',
                    `isProfileCompleted` INTEGER NOT NULL DEFAULT 0,
                    `wholesaleStatus` TEXT NOT NULL DEFAULT 'NONE',
                    `wholesaleRequestedAt` INTEGER NOT NULL DEFAULT 0,
                    `wholesaleActivationAt` INTEGER NOT NULL DEFAULT 0,
                    `wholesaleStoreName` TEXT NOT NULL DEFAULT '',
                    `wholesaleLicenseNumber` TEXT NOT NULL DEFAULT '',
                    `lastSyncedAt` INTEGER NOT NULL DEFAULT 0,
                    PRIMARY KEY(`id`)
                )
                """.trimIndent()
            )
            ensureColumn(db, "users", "name", "TEXT NOT NULL DEFAULT ''")
            ensureColumn(db, "users", "handle", "TEXT NOT NULL DEFAULT ''")
            ensureColumn(db, "users", "accountType", "TEXT NOT NULL DEFAULT 'STANDARD'")
            ensureColumn(db, "users", "verificationStatus", "TEXT NOT NULL DEFAULT 'UNVERIFIED'")
            ensureColumn(db, "users", "wilaya", "TEXT NOT NULL DEFAULT 'الجزائر (16)'")
            ensureColumn(db, "users", "companyName", "TEXT NOT NULL DEFAULT ''")
            ensureColumn(db, "users", "bio", "TEXT NOT NULL DEFAULT ''")
            ensureColumn(db, "users", "portfolioValuation", "TEXT NOT NULL DEFAULT ''")
            ensureColumn(db, "users", "avatarUrl", "TEXT NOT NULL DEFAULT ''")
            ensureColumn(db, "users", "phone", "TEXT NOT NULL DEFAULT ''")
            ensureColumn(db, "users", "email", "TEXT NOT NULL DEFAULT ''")
            ensureColumn(db, "users", "firstName", "TEXT NOT NULL DEFAULT ''")
            ensureColumn(db, "users", "lastName", "TEXT NOT NULL DEFAULT ''")
            ensureColumn(db, "users", "isProfileCompleted", "INTEGER NOT NULL DEFAULT 0")
            ensureColumn(db, "users", "wholesaleStatus", "TEXT NOT NULL DEFAULT 'NONE'")
            ensureColumn(db, "users", "wholesaleRequestedAt", "INTEGER NOT NULL DEFAULT 0")
            ensureColumn(db, "users", "wholesaleActivationAt", "INTEGER NOT NULL DEFAULT 0")
            ensureColumn(db, "users", "wholesaleStoreName", "TEXT NOT NULL DEFAULT ''")
            ensureColumn(db, "users", "wholesaleLicenseNumber", "TEXT NOT NULL DEFAULT ''")
            ensureColumn(db, "users", "lastSyncedAt", "INTEGER NOT NULL DEFAULT 0")
            db.execSQL("CREATE INDEX IF NOT EXISTS `index_users_handle` ON `users` (`handle`)")
            db.execSQL("CREATE INDEX IF NOT EXISTS `index_users_email` ON `users` (`email`)")

            db.execSQL(
                """
                CREATE TABLE IF NOT EXISTS `ephemeral_messages` (
                    `id` TEXT NOT NULL,
                    `senderId` TEXT NOT NULL DEFAULT '',
                    `senderName` TEXT NOT NULL DEFAULT '',
                    `receiverId` TEXT NOT NULL DEFAULT '',
                    `content` TEXT NOT NULL DEFAULT '',
                    `mediaType` TEXT NOT NULL DEFAULT 'TEXT',
                    `createdAt` INTEGER NOT NULL DEFAULT 0,
                    `expiresAt` INTEGER NOT NULL DEFAULT 0,
                    `isRead` INTEGER NOT NULL DEFAULT 0,
                    `isSelfDestructed` INTEGER NOT NULL DEFAULT 0,
                    `isBurnOnRead` INTEGER NOT NULL DEFAULT 0,
                    `readAt` INTEGER,
                    `burnCountdownSeconds` INTEGER NOT NULL DEFAULT 5,
                    `isEncrypted` INTEGER NOT NULL DEFAULT 1,
                    `encryptionAlgorithm` TEXT NOT NULL DEFAULT 'AES-GCM-256',
                    `cachedAt` INTEGER NOT NULL DEFAULT 0,
                    PRIMARY KEY(`id`)
                )
                """.trimIndent()
            )
            ensureColumn(db, "ephemeral_messages", "isBurnOnRead", "INTEGER NOT NULL DEFAULT 0")
            ensureColumn(db, "ephemeral_messages", "readAt", "INTEGER")
            ensureColumn(db, "ephemeral_messages", "burnCountdownSeconds", "INTEGER NOT NULL DEFAULT 5")
            ensureColumn(db, "ephemeral_messages", "isEncrypted", "INTEGER NOT NULL DEFAULT 1")
            ensureColumn(db, "ephemeral_messages", "encryptionAlgorithm", "TEXT NOT NULL DEFAULT 'AES-GCM-256'")
            ensureColumn(db, "ephemeral_messages", "cachedAt", "INTEGER NOT NULL DEFAULT 0")
            db.execSQL("CREATE INDEX IF NOT EXISTS `index_ephemeral_messages_senderId_receiverId` ON `ephemeral_messages` (`senderId`, `receiverId`)")
            db.execSQL("CREATE INDEX IF NOT EXISTS `index_ephemeral_messages_receiverId_isRead` ON `ephemeral_messages` (`receiverId`, `isRead`)")
            db.execSQL("CREATE INDEX IF NOT EXISTS `index_ephemeral_messages_createdAt` ON `ephemeral_messages` (`createdAt`)")
            db.execSQL("CREATE INDEX IF NOT EXISTS `index_ephemeral_messages_expiresAt` ON `ephemeral_messages` (`expiresAt`)")

            db.execSQL(
                """
                CREATE TABLE IF NOT EXISTS `voice_rooms` (
                    `id` TEXT NOT NULL,
                    `title` TEXT NOT NULL DEFAULT '',
                    `topic` TEXT NOT NULL DEFAULT '',
                    `hostId` TEXT NOT NULL DEFAULT '',
                    `hostName` TEXT NOT NULL DEFAULT '',
                    `hostAvatar` TEXT NOT NULL DEFAULT '',
                    `hostBadge` TEXT NOT NULL DEFAULT '',
                    `speakersCount` INTEGER NOT NULL DEFAULT 0,
                    `listenersCount` INTEGER NOT NULL DEFAULT 0,
                    `isLive` INTEGER NOT NULL DEFAULT 1,
                    `region` TEXT NOT NULL DEFAULT '',
                    `pitchGoal` TEXT NOT NULL DEFAULT '',
                    PRIMARY KEY(`id`)
                )
                """.trimIndent()
            )

            db.execSQL(
                """
                CREATE TABLE IF NOT EXISTS `social_posts` (
                    `id` TEXT NOT NULL,
                    `authorId` TEXT NOT NULL DEFAULT '',
                    `authorName` TEXT NOT NULL DEFAULT '',
                    `authorHandle` TEXT NOT NULL DEFAULT '',
                    `authorType` TEXT NOT NULL DEFAULT '',
                    `authorVerification` TEXT NOT NULL DEFAULT '',
                    `content` TEXT NOT NULL DEFAULT '',
                    `imageUrl` TEXT NOT NULL DEFAULT '',
                    `videoUrl` TEXT NOT NULL DEFAULT '',
                    `thumbnailUrl` TEXT NOT NULL DEFAULT '',
                    `isReel` INTEGER NOT NULL DEFAULT 0,
                    `isBusinessPost` INTEGER NOT NULL DEFAULT 0,
                    `investmentTarget` TEXT NOT NULL DEFAULT '',
                    `wilaya` TEXT NOT NULL DEFAULT 'الجزائر (16)',
                    `likesCount` INTEGER NOT NULL DEFAULT 0,
                    `commentsCount` INTEGER NOT NULL DEFAULT 0,
                    `sharesCount` INTEGER NOT NULL DEFAULT 0,
                    `isLiked` INTEGER NOT NULL DEFAULT 0,
                    `timestamp` INTEGER NOT NULL DEFAULT 0,
                    `postType` TEXT NOT NULL DEFAULT 'GENERAL',
                    `isVoicePost` INTEGER NOT NULL DEFAULT 0,
                    `voiceDurationSeconds` INTEGER NOT NULL DEFAULT 0,
                    `priceOrBudget` TEXT NOT NULL DEFAULT '',
                    `professionTag` TEXT NOT NULL DEFAULT '',
                    `isWorkerAvailable` INTEGER NOT NULL DEFAULT 1,
                    `rating` REAL NOT NULL DEFAULT 5.0,
                    `reviewsCount` INTEGER NOT NULL DEFAULT 12,
                    PRIMARY KEY(`id`)
                )
                """.trimIndent()
            )
            ensureColumn(db, "social_posts", "videoUrl", "TEXT NOT NULL DEFAULT ''")
            ensureColumn(db, "social_posts", "thumbnailUrl", "TEXT NOT NULL DEFAULT ''")
            ensureColumn(db, "social_posts", "isReel", "INTEGER NOT NULL DEFAULT 0")
            ensureColumn(db, "social_posts", "postType", "TEXT NOT NULL DEFAULT 'GENERAL'")
            ensureColumn(db, "social_posts", "isVoicePost", "INTEGER NOT NULL DEFAULT 0")
            ensureColumn(db, "social_posts", "voiceDurationSeconds", "INTEGER NOT NULL DEFAULT 0")
            ensureColumn(db, "social_posts", "priceOrBudget", "TEXT NOT NULL DEFAULT ''")
            ensureColumn(db, "social_posts", "professionTag", "TEXT NOT NULL DEFAULT ''")
            ensureColumn(db, "social_posts", "isWorkerAvailable", "INTEGER NOT NULL DEFAULT 1")
            ensureColumn(db, "social_posts", "rating", "REAL NOT NULL DEFAULT 5.0")
            ensureColumn(db, "social_posts", "reviewsCount", "INTEGER NOT NULL DEFAULT 12")

            db.execSQL(
                """
                CREATE TABLE IF NOT EXISTS `stories` (
                    `id` TEXT NOT NULL,
                    `authorId` TEXT NOT NULL DEFAULT '',
                    `authorName` TEXT NOT NULL DEFAULT '',
                    `authorAvatar` TEXT NOT NULL DEFAULT '',
                    `mediaUrl` TEXT NOT NULL DEFAULT '',
                    `caption` TEXT NOT NULL DEFAULT '',
                    `isBusiness` INTEGER NOT NULL DEFAULT 0,
                    `createdAt` INTEGER NOT NULL DEFAULT 0,
                    `expiresAt` INTEGER NOT NULL DEFAULT 0,
                    `filterId` TEXT NOT NULL DEFAULT 'NONE',
                    `musicTitle` TEXT NOT NULL DEFAULT '',
                    `musicArtist` TEXT NOT NULL DEFAULT '',
                    `musicUri` TEXT NOT NULL DEFAULT '',
                    `musicStartMs` INTEGER NOT NULL DEFAULT 0,
                    PRIMARY KEY(`id`)
                )
                """.trimIndent()
            )
            ensureColumn(db, "stories", "filterId", "TEXT NOT NULL DEFAULT 'NONE'")
            ensureColumn(db, "stories", "musicTitle", "TEXT NOT NULL DEFAULT ''")
            ensureColumn(db, "stories", "musicArtist", "TEXT NOT NULL DEFAULT ''")
            ensureColumn(db, "stories", "musicUri", "TEXT NOT NULL DEFAULT ''")
            ensureColumn(db, "stories", "musicStartMs", "INTEGER NOT NULL DEFAULT 0")

            db.execSQL(
                """
                CREATE TABLE IF NOT EXISTS `kyc_submissions` (
                    `id` TEXT NOT NULL,
                    `userId` TEXT NOT NULL DEFAULT '',
                    `entityType` TEXT NOT NULL DEFAULT '',
                    `registrationNumber` TEXT NOT NULL DEFAULT '',
                    `taxId` TEXT NOT NULL DEFAULT '',
                    `idDocumentUri` TEXT NOT NULL DEFAULT '',
                    `status` TEXT NOT NULL DEFAULT '',
                    `submittedAt` INTEGER NOT NULL DEFAULT 0,
                    PRIMARY KEY(`id`)
                )
                """.trimIndent()
            )

            db.execSQL(
                """
                CREATE TABLE IF NOT EXISTS `wholesale_products` (
                    `id` TEXT NOT NULL,
                    `title` TEXT NOT NULL DEFAULT '',
                    `description` TEXT NOT NULL DEFAULT '',
                    `price` REAL NOT NULL DEFAULT 0.0,
                    `priceUnit` TEXT NOT NULL DEFAULT 'د.ج / كرتونة',
                    `minOrderQuantity` TEXT NOT NULL DEFAULT '5 كراتين',
                    `imageUrl` TEXT NOT NULL DEFAULT '',
                    `category` TEXT NOT NULL DEFAULT 'SUPERETTE',
                    `saleType` TEXT NOT NULL DEFAULT 'WHOLESALE',
                    `wilaya` TEXT NOT NULL DEFAULT 'الجزائر',
                    `storeName` TEXT NOT NULL DEFAULT '',
                    `sellerId` TEXT NOT NULL DEFAULT '',
                    `sellerName` TEXT NOT NULL DEFAULT '',
                    `sellerHandle` TEXT NOT NULL DEFAULT '',
                    `sellerAvatar` TEXT NOT NULL DEFAULT '',
                    `sellerPhone` TEXT NOT NULL DEFAULT '',
                    `isVerifiedStore` INTEGER NOT NULL DEFAULT 1,
                    `availableQuantity` TEXT NOT NULL DEFAULT 'متوفر',
                    `isSaved` INTEGER NOT NULL DEFAULT 0,
                    `createdAt` INTEGER NOT NULL DEFAULT 0,
                    PRIMARY KEY(`id`)
                )
                """.trimIndent()
            )
            db.execSQL("CREATE INDEX IF NOT EXISTS `index_wholesale_products_sellerId` ON `wholesale_products` (`sellerId`)")
            db.execSQL("CREATE INDEX IF NOT EXISTS `index_wholesale_products_category` ON `wholesale_products` (`category`)")
            db.execSQL("CREATE INDEX IF NOT EXISTS `index_wholesale_products_createdAt` ON `wholesale_products` (`createdAt`)")
        }

        private fun legacyMigrationTo8(fromVersion: Int) = object : Migration(fromVersion, 8) {
            override fun migrate(db: SupportSQLiteDatabase) {
                migrateLegacyToV8(db)
            }
        }

        val MIGRATION_1_8 = legacyMigrationTo8(1)
        val MIGRATION_2_8 = legacyMigrationTo8(2)
        val MIGRATION_3_8 = legacyMigrationTo8(3)
        val MIGRATION_4_8 = legacyMigrationTo8(4)
        val MIGRATION_5_8 = legacyMigrationTo8(5)
        val MIGRATION_6_8 = legacyMigrationTo8(6)
        val MIGRATION_7_8 = legacyMigrationTo8(7)

        val MIGRATION_8_9 = object : Migration(8, 9) {
            override fun migrate(db: SupportSQLiteDatabase) {
                ensureColumn(db, "stories", "showMusicSticker", "INTEGER NOT NULL DEFAULT 1")
                ensureColumn(db, "stories", "showMusicLyrics", "INTEGER NOT NULL DEFAULT 0")
                ensureColumn(db, "stories", "musicLyrics", "TEXT NOT NULL DEFAULT ''")
                ensureColumn(db, "stories", "musicPosX", "REAL NOT NULL DEFAULT 0.5")
                ensureColumn(db, "stories", "musicPosY", "REAL NOT NULL DEFAULT 0.78")
                ensureColumn(db, "stories", "fontStyleId", "TEXT NOT NULL DEFAULT 'CLASSIC'")
            }
        }

        val MIGRATION_9_10 = object : Migration(9, 10) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `saved_posts` (`userId` TEXT NOT NULL, `postId` TEXT NOT NULL, `savedAt` INTEGER NOT NULL, PRIMARY KEY(`userId`, `postId`))"
                )
            }
        }

        val MIGRATION_10_11 = object : Migration(10, 11) {
            override fun migrate(db: SupportSQLiteDatabase) {
                ensureColumn(db, "ephemeral_messages", "isSaved", "INTEGER NOT NULL DEFAULT 0")
            }
        }

        val MIGRATION_11_12 = object : Migration(11, 12) {
            override fun migrate(db: SupportSQLiteDatabase) {
                ensureColumn(db, "ephemeral_messages", "reactionsJson", "TEXT NOT NULL DEFAULT '{}'")
            }
        }

        val MIGRATION_12_13 = object : Migration(12, 13) {
            override fun migrate(db: SupportSQLiteDatabase) {
                ensureColumn(db, "users", "premiumTier", "TEXT NOT NULL DEFAULT 'FREE'")
            }
        }

        val MIGRATION_13_14 = object : Migration(13, 14) {
            override fun migrate(db: SupportSQLiteDatabase) {
                ensureColumn(db, "ephemeral_messages", "audioUrl", "TEXT NOT NULL DEFAULT ''")
                ensureColumn(db, "ephemeral_messages", "durationMs", "INTEGER NOT NULL DEFAULT 0")
                ensureColumn(db, "ephemeral_messages", "waveform", "TEXT NOT NULL DEFAULT '[]'")
            }
        }

        val MIGRATION_14_15 = object : Migration(14, 15) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `pending_operations` (`id` TEXT NOT NULL, `operationType` TEXT NOT NULL, `payloadJson` TEXT NOT NULL, `createdAt` INTEGER NOT NULL, `attempts` INTEGER NOT NULL DEFAULT 0, `lastError` TEXT NOT NULL DEFAULT '', PRIMARY KEY(`id`))"
                )
            }
        }

        val MIGRATION_15_16 = object : Migration(15, 16) {
            override fun migrate(db: SupportSQLiteDatabase) {
                ensureColumn(db, "social_posts", "audioUrl", "TEXT NOT NULL DEFAULT ''")
            }
        }

        val ALL_MIGRATIONS: Array<Migration> = arrayOf(
            MIGRATION_1_8,
            MIGRATION_2_8,
            MIGRATION_3_8,
            MIGRATION_4_8,
            MIGRATION_5_8,
            MIGRATION_6_8,
            MIGRATION_7_8,
            MIGRATION_8_9,
            MIGRATION_9_10,
            MIGRATION_10_11,
            MIGRATION_11_12,
            MIGRATION_12_13,
            MIGRATION_13_14,
            MIGRATION_14_15,
            MIGRATION_15_16
        )

        fun getDatabase(context: Context): AppDatabase {
            return INSTANCE ?: synchronized(this) {
                val instance = Room.databaseBuilder(
                    context.applicationContext,
                    AppDatabase::class.java,
                    "bizconnect_database"
                )
                    .addMigrations(*ALL_MIGRATIONS)
                    .build()
                INSTANCE = instance
                instance
            }
        }
    }
}
