package com.fidelity.cards.data.local

import androidx.room.migration.Migration

/**
 * Room migrations, in order.
 *
 * The database is currently at version 1, so there is nothing to migrate yet.
 * When an entity changes: bump `version` in [FidelityDatabase], add a Migration
 * here and append it to [ALL]. Example:
 *
 * ```
 * val MIGRATION_1_2 = object : Migration(1, 2) {
 *     override fun migrate(db: SupportSQLiteDatabase) {
 *         db.execSQL("ALTER TABLE fidelity_cards ADD COLUMN note TEXT NOT NULL DEFAULT ''")
 *     }
 * }
 * val ALL: Array<Migration> = arrayOf(MIGRATION_1_2)
 * ```
 */
object Migrations {
    val ALL: Array<Migration> = emptyArray()
}
