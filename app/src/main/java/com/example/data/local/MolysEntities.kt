package com.example.data.local

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(tableName = "threads")
data class ThreadEntity(
    @PrimaryKey val id: String,
    val title: String,
    val updatedAt: Long
)

@Entity(
    tableName = "messages",
    foreignKeys = [
        ForeignKey(
            entity = ThreadEntity::class,
            parentColumns = ["id"],
            childColumns = ["threadId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [Index(value = ["threadId", "createdAt"])]
)
data class MessageEntity(
    @PrimaryKey val id: String,
    val threadId: String,
    val role: String,
    val content: String,
    val mode: String? = null,
    val attachmentJson: String? = null,
    val filesJson: String? = null,
    val imageUrl: String? = null,
    val appHtml: String? = null,
    val appTruncated: Boolean = false,
    val appDropped: Boolean = false,
    val imageDropped: Boolean = false,
    val failed: Boolean = false,
    val sourcesJson: String? = null,
    val createdAt: Long
)
