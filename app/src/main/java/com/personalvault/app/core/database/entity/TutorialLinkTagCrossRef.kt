package com.personalvault.app.core.database.entity

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index

@Entity(
    tableName = "tutorial_link_tags",
    primaryKeys = ["tutorial_link_id", "tag_id"],
    foreignKeys = [
        ForeignKey(
            entity = TutorialLinkEntity::class,
            parentColumns = ["id"],
            childColumns = ["tutorial_link_id"],
            onDelete = ForeignKey.CASCADE
        ),
        ForeignKey(
            entity = TagEntity::class,
            parentColumns = ["id"],
            childColumns = ["tag_id"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [
        Index(value = ["tutorial_link_id"], name = "idx_tutorial_link_tags_link_id"),
        Index(value = ["tag_id"], name = "idx_tutorial_link_tags_tag_id")
    ]
)
data class TutorialLinkTagCrossRef(
    @ColumnInfo(name = "tutorial_link_id")
    val tutorialLinkId: String,
    @ColumnInfo(name = "tag_id")
    val tagId: String
)
