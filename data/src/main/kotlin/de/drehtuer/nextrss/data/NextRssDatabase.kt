package de.drehtuer.nextrss.data

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase

/** The local copy of folders, feeds and items, and the queue of state changes for the server (doc/database.adoc). */
@Database(
    entities = [FolderEntity::class, FeedEntity::class, ItemEntity::class, PendingOpEntity::class],
    version = 2,
    exportSchema = true,
)
abstract class NextRssDatabase : RoomDatabase() {
    abstract fun entries(): EntryDao

    abstract fun sources(): SourceDao

    abstract fun pendingOps(): PendingOpDao

    companion object {
        const val NAME = "nextrss.db"

        /**
         * The database in the app's database directory, migrated from every earlier version. There is no destructive
         * fallback: a migration that fails is a bug, and dropping the queue would lose changes (design.md, Migration
         * Plan).
         */
        fun create(context: Context): NextRssDatabase =
            Room.databaseBuilder(context, NextRssDatabase::class.java, NAME).addMigrations(MIGRATION_1_2).build()
    }
}
