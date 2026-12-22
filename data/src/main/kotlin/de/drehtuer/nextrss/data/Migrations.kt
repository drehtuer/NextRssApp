package de.drehtuer.nextrss.data

import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

/**
 * Schema 1 to 2 (design.md §11): adds `folders`, rebuilds `pending_ops` with the key `(itemId, kind)` and adds the
 * list indices. Every queued op of schema 1 is a read-mark and becomes `(READ, 1)` with the same time. Items of
 * schema 1 are all unread and need no change. Written by hand, because an auto-migration cannot change a primary key;
 * the statements match the exported `2.json`, which `NextRssDatabaseMigrationTest` validates.
 */
val MIGRATION_1_2: Migration = object : Migration(1, 2) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL(
            "CREATE TABLE IF NOT EXISTS `folders` (`id` INTEGER NOT NULL, `name` TEXT NOT NULL, PRIMARY KEY(`id`))",
        )
        db.execSQL(
            "CREATE TABLE IF NOT EXISTS `pending_ops_new` (`itemId` INTEGER NOT NULL, `kind` TEXT NOT NULL, " +
                "`value` INTEGER NOT NULL, `createdAt` INTEGER NOT NULL, PRIMARY KEY(`itemId`, `kind`))",
        )
        db.execSQL(
            "INSERT INTO `pending_ops_new` (`itemId`, `kind`, `value`, `createdAt`) " +
                "SELECT `itemId`, 'READ', 1, `createdAt` FROM `pending_ops` WHERE `op` = 'READ'",
        )
        db.execSQL("DROP TABLE `pending_ops`")
        db.execSQL("ALTER TABLE `pending_ops_new` RENAME TO `pending_ops`")
        db.execSQL(
            "CREATE INDEX IF NOT EXISTS `index_items_unread_pubDate_id` ON `items` (`unread`, `pubDate`, `id`)",
        )
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_items_starred` ON `items` (`starred`)")
    }
}
