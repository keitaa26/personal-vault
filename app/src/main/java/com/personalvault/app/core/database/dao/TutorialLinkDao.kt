package com.personalvault.app.core.database.dao

import androidx.room.Dao
import androidx.room.Embedded
import androidx.room.Insert
import androidx.room.Junction
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Relation
import androidx.room.Transaction
import com.personalvault.app.core.database.entity.TagEntity
import com.personalvault.app.core.database.entity.TutorialLinkEntity
import com.personalvault.app.core.database.entity.TutorialLinkTagCrossRef
import kotlinx.coroutines.flow.Flow

data class TutorialLinkWithTags(
    @Embedded val link: TutorialLinkEntity,
    @Relation(
        parentColumn = "id",
        entityColumn = "id",
        associateBy = Junction(
            value = TutorialLinkTagCrossRef::class,
            parentColumn = "tutorial_link_id",
            entityColumn = "tag_id"
        )
    )
    val tags: List<TagEntity>
)

@Dao
interface TutorialLinkDao {
    @Transaction
    @Query("SELECT * FROM tutorial_links ORDER BY updated_at DESC, title COLLATE NOCASE ASC")
    fun observeAllWithTags(): Flow<List<TutorialLinkWithTags>>

    @Transaction
    @Query("SELECT * FROM tutorial_links WHERE id = :id LIMIT 1")
    suspend fun getByIdWithTags(id: String): TutorialLinkWithTags?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(link: TutorialLinkEntity)

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertTagCrossRefs(refs: List<TutorialLinkTagCrossRef>)

    @Query("DELETE FROM tutorial_link_tags WHERE tutorial_link_id = :linkId")
    suspend fun clearTagCrossRefs(linkId: String)

    @Query("DELETE FROM tutorial_links WHERE id = :id")
    suspend fun deleteById(id: String)

    @Query("SELECT COUNT(*) FROM tutorial_links WHERE category_id = :categoryId")
    suspend fun countByCategoryId(categoryId: String): Int

    @Query("UPDATE tutorial_links SET category_id = :toCategoryId, updated_at = :updatedAt WHERE category_id = :fromCategoryId")
    suspend fun reassignCategory(fromCategoryId: String, toCategoryId: String?, updatedAt: Long)
}
