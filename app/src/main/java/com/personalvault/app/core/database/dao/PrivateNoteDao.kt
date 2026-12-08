package com.personalvault.app.core.database.dao

import androidx.room.Dao
import androidx.room.Embedded
import androidx.room.Insert
import androidx.room.Junction
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Relation
import androidx.room.Transaction
import com.personalvault.app.core.database.entity.NoteTagCrossRef
import com.personalvault.app.core.database.entity.PrivateNoteEntity
import com.personalvault.app.core.database.entity.TagEntity
import kotlinx.coroutines.flow.Flow

data class PrivateNoteWithTags(
    @Embedded val note: PrivateNoteEntity,
    @Relation(
        parentColumn = "id",
        entityColumn = "id",
        associateBy = Junction(
            value = NoteTagCrossRef::class,
            parentColumn = "note_id",
            entityColumn = "tag_id"
        )
    )
    val tags: List<TagEntity>
)

@Dao
interface PrivateNoteDao {
    @Transaction
    @Query("SELECT * FROM private_notes ORDER BY updated_at DESC")
    fun observeAllWithTags(): Flow<List<PrivateNoteWithTags>>

    @Transaction
    @Query("SELECT * FROM private_notes WHERE id = :id LIMIT 1")
    suspend fun getByIdWithTags(id: String): PrivateNoteWithTags?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(entity: PrivateNoteEntity)

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertTagCrossRefs(refs: List<NoteTagCrossRef>)

    @Query("DELETE FROM note_tags WHERE note_id = :noteId")
    suspend fun clearTagCrossRefs(noteId: String)

    @Query("DELETE FROM private_notes WHERE id = :id")
    suspend fun deleteById(id: String)

    @Query("SELECT COUNT(*) FROM private_notes WHERE category_id = :categoryId")
    suspend fun countByCategoryId(categoryId: String): Int

    @Query("UPDATE private_notes SET category_id = :toCategoryId, updated_at = :updatedAt WHERE category_id = :fromCategoryId")
    suspend fun reassignCategory(fromCategoryId: String, toCategoryId: String?, updatedAt: Long)
}
