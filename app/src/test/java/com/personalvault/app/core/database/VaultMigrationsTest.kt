package com.personalvault.app.core.database

import com.personalvault.app.core.database.migration.VaultMigrations
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class VaultMigrationsTest {

    @Test
    fun migration1To2_isRegisteredWithCorrectVersionsAndStatements() {
        assertEquals(1, VaultMigrations.MIGRATION_1_2.startVersion)
        assertEquals(2, VaultMigrations.MIGRATION_1_2.endVersion)
        assertTrue(VaultMigrations.ALL.contains(VaultMigrations.MIGRATION_1_2))

        val combinedSql = VaultMigrations.MIGRATION_1_2_STATEMENTS.joinToString("\n")
        assertTrue(combinedSql.contains("CREATE TABLE IF NOT EXISTS vault_metadata"))
        assertTrue(combinedSql.contains("CREATE TABLE IF NOT EXISTS categories"))
        assertTrue(combinedSql.contains("CREATE UNIQUE INDEX IF NOT EXISTS idx_categories_module_name"))
        assertTrue(combinedSql.contains("CREATE TABLE IF NOT EXISTS password_entries"))
        assertTrue(combinedSql.contains("FOREIGN KEY (category_id) REFERENCES categories(id)"))
        assertTrue(combinedSql.contains("CREATE INDEX IF NOT EXISTS idx_password_category_updated"))
    }

    @Test
    fun migration2To3_isRegisteredWithCorrectVersionsAndStatements() {
        assertEquals(2, VaultMigrations.MIGRATION_2_3.startVersion)
        assertEquals(3, VaultMigrations.MIGRATION_2_3.endVersion)
        assertTrue(VaultMigrations.ALL.contains(VaultMigrations.MIGRATION_2_3))

        val combinedSql = VaultMigrations.MIGRATION_2_3_STATEMENTS.joinToString("\n")
        assertTrue(combinedSql.contains("CREATE TABLE IF NOT EXISTS tutorial_links"))
        assertTrue(combinedSql.contains("CREATE INDEX IF NOT EXISTS idx_tutorial_category_created"))
        assertTrue(combinedSql.contains("CREATE TABLE IF NOT EXISTS tags"))
        assertTrue(combinedSql.contains("CREATE UNIQUE INDEX IF NOT EXISTS idx_tags_normalized_name"))
        assertTrue(combinedSql.contains("CREATE TABLE IF NOT EXISTS tutorial_link_tags"))
    }

    @Test
    fun migration3To4_isRegisteredWithCorrectVersionsAndStatements() {
        assertEquals(3, VaultMigrations.MIGRATION_3_4.startVersion)
        assertEquals(4, VaultMigrations.MIGRATION_3_4.endVersion)
        assertTrue(VaultMigrations.ALL.contains(VaultMigrations.MIGRATION_3_4))

        val combinedSql = VaultMigrations.MIGRATION_3_4_STATEMENTS.joinToString("\n")
        assertTrue(combinedSql.contains("CREATE TABLE IF NOT EXISTS finance_transactions"))
        assertTrue(combinedSql.contains("CREATE INDEX IF NOT EXISTS idx_finance_date_type"))
        assertTrue(combinedSql.contains("CREATE INDEX IF NOT EXISTS idx_finance_category_date"))
    }

    @Test
    fun migration4To5_isRegisteredWithCorrectVersionsAndStatements() {
        assertEquals(4, VaultMigrations.MIGRATION_4_5.startVersion)
        assertEquals(5, VaultMigrations.MIGRATION_4_5.endVersion)
        assertTrue(VaultMigrations.ALL.contains(VaultMigrations.MIGRATION_4_5))

        val combinedSql = VaultMigrations.MIGRATION_4_5_STATEMENTS.joinToString("\n")
        assertTrue(combinedSql.contains("CREATE TABLE IF NOT EXISTS private_notes"))
        assertTrue(combinedSql.contains("CREATE INDEX IF NOT EXISTS idx_private_notes_category_updated"))
        assertTrue(combinedSql.contains("CREATE TABLE IF NOT EXISTS note_tags"))
    }

    @Test
    fun migration5To6_isRegisteredWithCorrectVersionsAndStatements() {
        assertEquals(5, VaultMigrations.MIGRATION_5_6.startVersion)
        assertEquals(6, VaultMigrations.MIGRATION_5_6.endVersion)
        assertTrue(VaultMigrations.ALL.contains(VaultMigrations.MIGRATION_5_6))

        val combinedSql = VaultMigrations.MIGRATION_5_6_STATEMENTS.joinToString("\n")
        assertTrue(combinedSql.contains("CREATE TABLE IF NOT EXISTS documents"))
        assertTrue(combinedSql.contains("CREATE INDEX IF NOT EXISTS idx_documents_category_created"))
        assertTrue(combinedSql.contains("CREATE UNIQUE INDEX IF NOT EXISTS idx_documents_encrypted_path"))
        assertEquals(6, VaultDatabase.SCHEMA_VERSION)
    }
}
