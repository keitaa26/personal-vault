package com.personalvault.app.core.database

import androidx.room.Database
import androidx.room.RoomDatabase
import com.personalvault.app.core.database.dao.CategoryDao
import com.personalvault.app.core.database.dao.DocumentDao
import com.personalvault.app.core.database.dao.FinanceTransactionDao
import com.personalvault.app.core.database.dao.PasswordEntryDao
import com.personalvault.app.core.database.dao.PrivateNoteDao
import com.personalvault.app.core.database.dao.TagDao
import com.personalvault.app.core.database.dao.TutorialLinkDao
import com.personalvault.app.core.database.dao.VaultMetadataDao
import com.personalvault.app.core.database.entity.CategoryEntity
import com.personalvault.app.core.database.entity.DocumentEntity
import com.personalvault.app.core.database.entity.FinanceTransactionEntity
import com.personalvault.app.core.database.entity.NoteTagCrossRef
import com.personalvault.app.core.database.entity.PasswordEntryEntity
import com.personalvault.app.core.database.entity.PrivateNoteEntity
import com.personalvault.app.core.database.entity.TagEntity
import com.personalvault.app.core.database.entity.TutorialLinkEntity
import com.personalvault.app.core.database.entity.TutorialLinkTagCrossRef
import com.personalvault.app.core.database.entity.VaultMetadataEntity

/**
 * Encrypted local Room database backed by SQLCipher.
 * Never configure fallbackToDestructiveMigration() for user data.
 */
@Database(
    entities = [
        VaultMetadataEntity::class,
        CategoryEntity::class,
        PasswordEntryEntity::class,
        TutorialLinkEntity::class,
        TagEntity::class,
        TutorialLinkTagCrossRef::class,
        FinanceTransactionEntity::class,
        PrivateNoteEntity::class,
        NoteTagCrossRef::class,
        DocumentEntity::class
    ],
    version = VaultDatabase.SCHEMA_VERSION,
    exportSchema = true
)
abstract class VaultDatabase : RoomDatabase() {
    abstract fun vaultMetadataDao(): VaultMetadataDao
    abstract fun categoryDao(): CategoryDao
    abstract fun passwordEntryDao(): PasswordEntryDao
    abstract fun tagDao(): TagDao
    abstract fun tutorialLinkDao(): TutorialLinkDao
    abstract fun financeTransactionDao(): FinanceTransactionDao
    abstract fun privateNoteDao(): PrivateNoteDao
    abstract fun documentDao(): DocumentDao

    companion object {
        const val SCHEMA_VERSION = 6
        const val DATABASE_FILE_NAME = "personal_vault.db"
    }
}
