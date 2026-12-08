package com.personalvault.app.core.database.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import com.personalvault.app.core.database.entity.VaultMetadataEntity

@Dao
interface VaultMetadataDao {
    @Query("SELECT * FROM vault_metadata LIMIT 1")
    suspend fun getMetadata(): VaultMetadataEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(metadata: VaultMetadataEntity)
}
