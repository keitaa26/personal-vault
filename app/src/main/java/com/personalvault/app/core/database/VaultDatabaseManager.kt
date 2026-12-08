package com.personalvault.app.core.database

import android.content.Context
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.sqlite.db.SupportSQLiteDatabase
import com.personalvault.app.core.common.AppResult
import com.personalvault.app.core.common.VaultError
import com.personalvault.app.core.database.entity.VaultMetadataEntity
import com.personalvault.app.core.database.migration.VaultMigrations
import net.zetetic.database.sqlcipher.SupportOpenHelperFactory
import java.io.File

/**
 * Abstraction for opening, verifying, closing, and cleaning up the encrypted vault database.
 */
interface VaultDatabaseHandle {
    suspend fun openAndVerify(dbKey: ByteArray): AppResult<Unit>
    suspend fun upsertMetadata(metadata: VaultMetadataEntity): AppResult<Unit>
    fun close()
    fun deleteDatabaseFiles()
}

/**
 * Manages the Room + SQLCipher database instance bound to the active unlocked session.
 */
class SqlCipherVaultDatabaseManager(
    context: Context
) : VaultDatabaseHandle {

    private val appContext = context.applicationContext
    private val databaseDir = File(appContext.filesDir, "vault/database")
    private val databaseFile = File(databaseDir, VaultDatabase.DATABASE_FILE_NAME)

    @Volatile
    private var activeDatabase: VaultDatabase? = null

    @Volatile
    private var activeDbKey: ByteArray? = null
    private val lock = Any()

    override suspend fun openAndVerify(dbKey: ByteArray): AppResult<Unit> {
        val keyCopy = dbKey.copyOf()
        return try {
            val db = synchronized(lock) {
                activeDatabase?.close()
                activeDatabase = null
                activeDbKey?.fill(0)
                activeDbKey = keyCopy

                if (!databaseDir.exists() && !databaseDir.mkdirs()) {
                    activeDbKey?.fill(0)
                    activeDbKey = null
                    return AppResult.Failure(VaultError.StorageUnavailable)
                }

                ensureSqlCipherLoaded()
                // Keep passphrase intact while WAL non-primary reader connections are opened; zeroized in close().
                val factory = SupportOpenHelperFactory(keyCopy, null, false)
                Room.databaseBuilder(
                    appContext,
                    VaultDatabase::class.java,
                    databaseFile.absolutePath
                )
                    .openHelperFactory(factory)
                    .addMigrations(*VaultMigrations.ALL)
                    .addCallback(object : RoomDatabase.Callback() {
                        override fun onOpen(db: SupportSQLiteDatabase) {
                            super.onOpen(db)
                            db.execSQL("PRAGMA foreign_keys=ON")
                        }
                    })
                    .build()
                    .also { activeDatabase = it }
            }

            // Force SQLCipher key verification against the encrypted file.
            db.vaultMetadataDao().getMetadata()
            AppResult.Success(Unit)
        } catch (_: Exception) {
            close()
            AppResult.Failure(VaultError.DatabaseFailure(category = "database_open"))
        }
    }

    override suspend fun upsertMetadata(metadata: VaultMetadataEntity): AppResult<Unit> {
        val db = synchronized(lock) { activeDatabase }
            ?: return AppResult.Failure(VaultError.VaultLocked)
        return try {
            db.vaultMetadataDao().upsert(metadata)
            AppResult.Success(Unit)
        } catch (_: Exception) {
            AppResult.Failure(VaultError.DatabaseFailure(category = "metadata_write"))
        }
    }

    fun requireOpenDatabase(): VaultDatabase? = synchronized(lock) { activeDatabase }

    override fun close() {
        synchronized(lock) {
            activeDatabase?.close()
            activeDatabase = null
            activeDbKey?.fill(0)
            activeDbKey = null
        }
    }

    override fun deleteDatabaseFiles() {
        close()
        val relatedFiles = listOf(
            databaseFile,
            File("${databaseFile.absolutePath}-wal"),
            File("${databaseFile.absolutePath}-shm"),
            File("${databaseFile.absolutePath}-journal")
        )
        for (file in relatedFiles) {
            if (file.exists()) {
                file.delete()
            }
        }
    }

    private fun ensureSqlCipherLoaded() {
        if (!nativeLoaded) {
            synchronized(SqlCipherVaultDatabaseManager::class.java) {
                if (!nativeLoaded) {
                    System.loadLibrary("sqlcipher")
                    nativeLoaded = true
                }
            }
        }
    }

    companion object {
        @Volatile
        private var nativeLoaded = false
    }
}
