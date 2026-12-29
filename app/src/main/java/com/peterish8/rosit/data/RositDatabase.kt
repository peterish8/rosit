package com.peterish8.rosit.data

import androidx.room.Database
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

@Database(entities = [MemoryEntity::class, AssetEntity::class, MemoryAssetEntity::class, BucketEntity::class, MemoryBucketEntity::class, PersonEntity::class, TagEntity::class, MemoryPersonEntity::class, MemoryTagEntity::class, DraftEntity::class, DraftAssetEntity::class, SaveReceiptEntity::class, ImportBatchEntity::class, ImportItemEntity::class, SettingEntity::class, SharedCacheEntity::class, JobEntity::class, PhotoTintEntity::class, BookEntity::class, BookFileEntity::class, BookNoteEntity::class, MeaningEntity::class, JournalRow::class, StoryRow::class], version = 13, exportSchema = true)
abstract class RositDatabase : RoomDatabase() {
    abstract fun stories(): StoriesDao
    abstract fun memoryDao(): MemoryDao
    abstract fun settingsDao(): SettingsDao
    abstract fun sharedCacheDao(): SharedCacheDao
    abstract fun v2Dao(): V2Dao
    abstract fun bookDao(): BookDao

    companion object {
        /** A staged voice must keep its chosen memory when Android recreates Rosit. */
        val MIGRATION_12_13 = object : Migration(12, 13) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE drafts ADD COLUMN recordingTargetId TEXT")
            }
        }
        val MIGRATION_11_12 = object : Migration(11, 12) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("CREATE TABLE IF NOT EXISTS journal_entries (id TEXT NOT NULL PRIMARY KEY, day TEXT NOT NULL, created INTEGER NOT NULL, zone TEXT NOT NULL, started INTEGER, ended INTEGER)")
                db.execSQL("CREATE TABLE IF NOT EXISTS life_stories (id TEXT NOT NULL PRIMARY KEY, kind TEXT NOT NULL, title TEXT NOT NULL, description TEXT NOT NULL, start TEXT, end TEXT, refs TEXT NOT NULL, created INTEGER NOT NULL, updated INTEGER NOT NULL)")
            }
        }
        val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("CREATE TABLE IF NOT EXISTS people (id TEXT NOT NULL, name TEXT NOT NULL, createdAt INTEGER NOT NULL, PRIMARY KEY(id))")
                db.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS index_people_name ON people(name)")
                db.execSQL("CREATE TABLE IF NOT EXISTS tags (id TEXT NOT NULL, name TEXT NOT NULL, createdAt INTEGER NOT NULL, PRIMARY KEY(id))")
                db.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS index_tags_name ON tags(name)")
                db.execSQL("CREATE TABLE IF NOT EXISTS memory_people (memoryId TEXT NOT NULL, personId TEXT NOT NULL, PRIMARY KEY(memoryId, personId), FOREIGN KEY(memoryId) REFERENCES memories(id) ON UPDATE NO ACTION ON DELETE CASCADE, FOREIGN KEY(personId) REFERENCES people(id) ON UPDATE NO ACTION ON DELETE CASCADE)")
                db.execSQL("CREATE INDEX IF NOT EXISTS index_memory_people_personId ON memory_people(personId)")
                db.execSQL("CREATE TABLE IF NOT EXISTS memory_tags (memoryId TEXT NOT NULL, tagId TEXT NOT NULL, PRIMARY KEY(memoryId, tagId), FOREIGN KEY(memoryId) REFERENCES memories(id) ON UPDATE NO ACTION ON DELETE CASCADE, FOREIGN KEY(tagId) REFERENCES tags(id) ON UPDATE NO ACTION ON DELETE CASCADE)")
                db.execSQL("CREATE INDEX IF NOT EXISTS index_memory_tags_tagId ON memory_tags(tagId)")
                db.execSQL("CREATE TABLE IF NOT EXISTS drafts (id TEXT NOT NULL, clientSaveId TEXT NOT NULL, title TEXT, body TEXT, eventDate INTEGER NOT NULL, favorite INTEGER NOT NULL, updatedAt INTEGER NOT NULL, PRIMARY KEY(id))")
                db.execSQL("CREATE INDEX IF NOT EXISTS index_drafts_updatedAt ON drafts(updatedAt)")
                db.execSQL("CREATE TABLE IF NOT EXISTS draft_assets (draftId TEXT NOT NULL, stagingId TEXT NOT NULL, mimeType TEXT NOT NULL, byteCount INTEGER NOT NULL, sha256 TEXT NOT NULL, PRIMARY KEY(draftId, stagingId), FOREIGN KEY(draftId) REFERENCES drafts(id) ON UPDATE NO ACTION ON DELETE CASCADE)")
            }
        }
        val MIGRATION_2_3 = object : Migration(2, 3) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("CREATE TABLE IF NOT EXISTS save_receipts (clientSaveId TEXT NOT NULL, memoryId TEXT NOT NULL, savedAt INTEGER NOT NULL, PRIMARY KEY(clientSaveId))")
                db.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS index_save_receipts_clientSaveId ON save_receipts(clientSaveId)")
                db.execSQL("CREATE TABLE IF NOT EXISTS import_batches (id TEXT NOT NULL, createdAt INTEGER NOT NULL, completedAt INTEGER, PRIMARY KEY(id))")
                db.execSQL("CREATE TABLE IF NOT EXISTS import_items (batchId TEXT NOT NULL, ordinal INTEGER NOT NULL, stagingId TEXT, sourceLabel TEXT NOT NULL, state TEXT NOT NULL, failure TEXT, PRIMARY KEY(batchId, ordinal), FOREIGN KEY(batchId) REFERENCES import_batches(id) ON UPDATE NO ACTION ON DELETE CASCADE)")
                db.execSQL("CREATE TABLE IF NOT EXISTS settings (key TEXT NOT NULL, value TEXT NOT NULL, PRIMARY KEY(key))")
                db.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS index_settings_key ON settings(key)")
            }
        }
        val MIGRATION_3_4 = object : Migration(3, 4) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE import_items ADD COLUMN mimeType TEXT")
                db.execSQL("ALTER TABLE import_items ADD COLUMN byteCount INTEGER")
                db.execSQL("ALTER TABLE import_items ADD COLUMN sha256 TEXT")
            }
        }
        val MIGRATION_4_5 = object : Migration(4, 5) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE memories ADD COLUMN story TEXT")
                db.execSQL("ALTER TABLE memories ADD COLUMN transcript TEXT")
                db.execSQL("ALTER TABLE drafts ADD COLUMN story TEXT")
                db.execSQL("ALTER TABLE drafts ADD COLUMN transcript TEXT")
            }
        }
        val MIGRATION_5_6 = object : Migration(5, 6) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE drafts ADD COLUMN peopleIdsCsv TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE drafts ADD COLUMN tagIdsCsv TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE drafts ADD COLUMN bucketIdsCsv TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE draft_assets ADD COLUMN position INTEGER NOT NULL DEFAULT 0")
            }
        }
        val MIGRATION_6_7 = object : Migration(6, 7) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("CREATE TABLE IF NOT EXISTS shared_cache (uid TEXT NOT NULL, cacheKey TEXT NOT NULL, payload TEXT NOT NULL, updatedAt INTEGER NOT NULL, PRIMARY KEY(uid, cacheKey))")
            }
        }
        /** v2 only adds tables. Nothing the old app wrote is changed, moved or dropped. */
        val MIGRATION_7_8 = object : Migration(7, 8) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("CREATE TABLE IF NOT EXISTS jobs (draftId TEXT NOT NULL, state TEXT NOT NULL, attempts INTEGER NOT NULL, startedAt INTEGER NOT NULL, updatedAt INTEGER NOT NULL, voice INTEGER NOT NULL, message TEXT, PRIMARY KEY(draftId))")
                db.execSQL("CREATE TABLE IF NOT EXISTS photo_tints (assetId TEXT NOT NULL, color INTEGER NOT NULL, PRIMARY KEY(assetId))")
            }
        }
        /** Books, and what the search models made of each text. Only adds tables. */
        val MIGRATION_8_9 = object : Migration(8, 9) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("CREATE TABLE IF NOT EXISTS books (id TEXT NOT NULL, title TEXT NOT NULL, said TEXT NOT NULL, felt TEXT NOT NULL, createdAt INTEGER NOT NULL, updatedAt INTEGER NOT NULL, kept INTEGER NOT NULL, trashedAt INTEGER, PRIMARY KEY(id))")
                db.execSQL("CREATE TABLE IF NOT EXISTS book_files (bookId TEXT NOT NULL, part TEXT NOT NULL, position INTEGER NOT NULL, relativePath TEXT NOT NULL, mimeType TEXT NOT NULL, byteCount INTEGER NOT NULL, sha256 TEXT NOT NULL, PRIMARY KEY(bookId, part, position), FOREIGN KEY(bookId) REFERENCES books(id) ON UPDATE NO ACTION ON DELETE CASCADE)")
                db.execSQL("CREATE TABLE IF NOT EXISTS meaning (kind TEXT NOT NULL, owner TEXT NOT NULL, model TEXT NOT NULL, stamp TEXT NOT NULL, data BLOB NOT NULL, PRIMARY KEY(kind, owner, model))")
            }
        }
        /** More thoughts about one book. Only adds a table. */
        val MIGRATION_9_10 = object : Migration(9, 10) {
            override fun migrate(db: SupportSQLiteDatabase) = db.execSQL("CREATE TABLE IF NOT EXISTS book_notes (bookId TEXT NOT NULL, part TEXT NOT NULL, text TEXT NOT NULL, createdAt INTEGER NOT NULL, PRIMARY KEY(bookId, part), FOREIGN KEY(bookId) REFERENCES books(id) ON UPDATE NO ACTION ON DELETE CASCADE)")
        }
        /** Keeps typed source words apart from the letter that may be restyled. */
        val MIGRATION_10_11 = object : Migration(10, 11) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE memories ADD COLUMN sourceText TEXT")
                db.execSQL("ALTER TABLE drafts ADD COLUMN sourceText TEXT")
            }
        }
    }
}
