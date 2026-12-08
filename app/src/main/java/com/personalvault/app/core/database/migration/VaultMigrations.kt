package com.personalvault.app.core.database.migration

import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

/**
 * Explicit Room migrations for Personal Vault.
 * Destructive migrations must never be enabled for user data.
 */
object VaultMigrations {

    val MIGRATION_1_2_STATEMENTS: List<String> = listOf(
        """
        CREATE TABLE IF NOT EXISTS vault_metadata (
            id TEXT NOT NULL PRIMARY KEY,
            schema_version INTEGER NOT NULL,
            vault_format_version INTEGER NOT NULL,
            created_at INTEGER NOT NULL,
            updated_at INTEGER NOT NULL,
            key_config_version INTEGER NOT NULL
        )
        """.trimIndent(),
        """
        CREATE TABLE IF NOT EXISTS categories (
            id TEXT NOT NULL PRIMARY KEY,
            module_type TEXT NOT NULL,
            name TEXT NOT NULL,
            normalized_name TEXT NOT NULL,
            icon TEXT,
            color TEXT,
            sort_order INTEGER NOT NULL,
            is_system INTEGER NOT NULL,
            created_at INTEGER NOT NULL,
            updated_at INTEGER NOT NULL
        )
        """.trimIndent(),
        """
        CREATE UNIQUE INDEX IF NOT EXISTS idx_categories_module_name
        ON categories (module_type, normalized_name)
        """.trimIndent(),
        """
        CREATE TABLE IF NOT EXISTS password_entries (
            id TEXT NOT NULL PRIMARY KEY,
            category_id TEXT,
            service_name TEXT NOT NULL,
            username TEXT,
            password_ciphertext BLOB NOT NULL,
            password_nonce BLOB NOT NULL,
            password_crypto_version INTEGER NOT NULL,
            login_url TEXT,
            notes_ciphertext BLOB,
            notes_nonce BLOB,
            created_at INTEGER NOT NULL,
            updated_at INTEGER NOT NULL,
            FOREIGN KEY (category_id) REFERENCES categories(id) ON UPDATE NO ACTION ON DELETE SET NULL
        )
        """.trimIndent(),
        """
        CREATE INDEX IF NOT EXISTS idx_password_category_updated
        ON password_entries (category_id, updated_at)
        """.trimIndent()
    )

    val MIGRATION_2_3_STATEMENTS: List<String> = listOf(
        """
        CREATE TABLE IF NOT EXISTS tutorial_links (
            id TEXT NOT NULL PRIMARY KEY,
            category_id TEXT,
            title TEXT NOT NULL,
            url TEXT NOT NULL,
            source_type TEXT,
            description TEXT,
            notes_ciphertext BLOB,
            notes_nonce BLOB,
            created_at INTEGER NOT NULL,
            updated_at INTEGER NOT NULL,
            FOREIGN KEY (category_id) REFERENCES categories(id) ON UPDATE NO ACTION ON DELETE SET NULL
        )
        """.trimIndent(),
        """
        CREATE INDEX IF NOT EXISTS idx_tutorial_category_created
        ON tutorial_links (category_id, created_at)
        """.trimIndent(),
        """
        CREATE TABLE IF NOT EXISTS tags (
            id TEXT NOT NULL PRIMARY KEY,
            name TEXT NOT NULL,
            normalized_name TEXT NOT NULL,
            created_at INTEGER NOT NULL
        )
        """.trimIndent(),
        """
        CREATE UNIQUE INDEX IF NOT EXISTS idx_tags_normalized_name
        ON tags (normalized_name)
        """.trimIndent(),
        """
        CREATE TABLE IF NOT EXISTS tutorial_link_tags (
            tutorial_link_id TEXT NOT NULL,
            tag_id TEXT NOT NULL,
            PRIMARY KEY (tutorial_link_id, tag_id),
            FOREIGN KEY (tutorial_link_id) REFERENCES tutorial_links(id) ON UPDATE NO ACTION ON DELETE CASCADE,
            FOREIGN KEY (tag_id) REFERENCES tags(id) ON UPDATE NO ACTION ON DELETE CASCADE
        )
        """.trimIndent(),
        """
        CREATE INDEX IF NOT EXISTS idx_tutorial_link_tags_link_id
        ON tutorial_link_tags (tutorial_link_id)
        """.trimIndent(),
        """
        CREATE INDEX IF NOT EXISTS idx_tutorial_link_tags_tag_id
        ON tutorial_link_tags (tag_id)
        """.trimIndent()
    )

    val MIGRATION_3_4_STATEMENTS: List<String> = listOf(
        """
        CREATE TABLE IF NOT EXISTS finance_transactions (
            id TEXT NOT NULL PRIMARY KEY,
            category_id TEXT,
            transaction_type TEXT NOT NULL,
            amount_minor INTEGER NOT NULL,
            currency_code TEXT NOT NULL,
            transaction_date INTEGER NOT NULL,
            description TEXT,
            notes_ciphertext BLOB,
            notes_nonce BLOB,
            created_at INTEGER NOT NULL,
            updated_at INTEGER NOT NULL,
            FOREIGN KEY (category_id) REFERENCES categories(id) ON UPDATE NO ACTION ON DELETE SET NULL
        )
        """.trimIndent(),
        """
        CREATE INDEX IF NOT EXISTS idx_finance_date_type
        ON finance_transactions (transaction_date, transaction_type)
        """.trimIndent(),
        """
        CREATE INDEX IF NOT EXISTS idx_finance_category_date
        ON finance_transactions (category_id, transaction_date)
        """.trimIndent()
    )

    val MIGRATION_4_5_STATEMENTS: List<String> = listOf(
        """
        CREATE TABLE IF NOT EXISTS private_notes (
            id TEXT NOT NULL PRIMARY KEY,
            category_id TEXT,
            title_ciphertext BLOB NOT NULL,
            title_nonce BLOB NOT NULL,
            body_ciphertext BLOB NOT NULL,
            body_nonce BLOB NOT NULL,
            crypto_version INTEGER NOT NULL,
            created_at INTEGER NOT NULL,
            updated_at INTEGER NOT NULL,
            FOREIGN KEY (category_id) REFERENCES categories(id) ON UPDATE NO ACTION ON DELETE SET NULL
        )
        """.trimIndent(),
        """
        CREATE INDEX IF NOT EXISTS idx_private_notes_category_updated
        ON private_notes (category_id, updated_at)
        """.trimIndent(),
        """
        CREATE TABLE IF NOT EXISTS note_tags (
            note_id TEXT NOT NULL,
            tag_id TEXT NOT NULL,
            PRIMARY KEY (note_id, tag_id),
            FOREIGN KEY (note_id) REFERENCES private_notes(id) ON UPDATE NO ACTION ON DELETE CASCADE,
            FOREIGN KEY (tag_id) REFERENCES tags(id) ON UPDATE NO ACTION ON DELETE CASCADE
        )
        """.trimIndent(),
        """
        CREATE INDEX IF NOT EXISTS idx_note_tags_note_id
        ON note_tags (note_id)
        """.trimIndent(),
        """
        CREATE INDEX IF NOT EXISTS idx_note_tags_tag_id
        ON note_tags (tag_id)
        """.trimIndent()
    )

    val MIGRATION_5_6_STATEMENTS: List<String> = listOf(
        """
        CREATE TABLE IF NOT EXISTS documents (
            id TEXT NOT NULL PRIMARY KEY,
            category_id TEXT,
            display_name_ciphertext BLOB NOT NULL,
            display_name_nonce BLOB NOT NULL,
            mime_type TEXT,
            size_bytes INTEGER NOT NULL,
            encrypted_relative_path TEXT NOT NULL,
            file_crypto_version INTEGER NOT NULL,
            file_nonce BLOB NOT NULL,
            created_at INTEGER NOT NULL,
            updated_at INTEGER NOT NULL,
            FOREIGN KEY (category_id) REFERENCES categories(id) ON UPDATE NO ACTION ON DELETE SET NULL
        )
        """.trimIndent(),
        """
        CREATE INDEX IF NOT EXISTS idx_documents_category_created
        ON documents (category_id, created_at)
        """.trimIndent(),
        """
        CREATE UNIQUE INDEX IF NOT EXISTS idx_documents_encrypted_path
        ON documents (encrypted_relative_path)
        """.trimIndent()
    )

    val MIGRATION_1_2 = object : Migration(1, 2) {
        override fun migrate(db: SupportSQLiteDatabase) {
            for (sql in MIGRATION_1_2_STATEMENTS) {
                db.execSQL(sql)
            }
        }
    }

    val MIGRATION_2_3 = object : Migration(2, 3) {
        override fun migrate(db: SupportSQLiteDatabase) {
            for (sql in MIGRATION_2_3_STATEMENTS) {
                db.execSQL(sql)
            }
        }
    }

    val MIGRATION_3_4 = object : Migration(3, 4) {
        override fun migrate(db: SupportSQLiteDatabase) {
            for (sql in MIGRATION_3_4_STATEMENTS) {
                db.execSQL(sql)
            }
        }
    }

    val MIGRATION_4_5 = object : Migration(4, 5) {
        override fun migrate(db: SupportSQLiteDatabase) {
            for (sql in MIGRATION_4_5_STATEMENTS) {
                db.execSQL(sql)
            }
        }
    }

    val MIGRATION_5_6 = object : Migration(5, 6) {
        override fun migrate(db: SupportSQLiteDatabase) {
            for (sql in MIGRATION_5_6_STATEMENTS) {
                db.execSQL(sql)
            }
        }
    }

    val ALL: Array<Migration> = arrayOf(
        MIGRATION_1_2,
        MIGRATION_2_3,
        MIGRATION_3_4,
        MIGRATION_4_5,
        MIGRATION_5_6
    )
}
