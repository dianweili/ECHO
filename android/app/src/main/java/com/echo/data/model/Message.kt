package com.echo.data.model

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(
    tableName = "messages",
    foreignKeys = [ForeignKey(
        entity = Session::class,
        parentColumns = ["id"],
        childColumns = ["sessionId"],
        onDelete = ForeignKey.CASCADE,
    )],
    indices = [Index("sessionId")],
)
data class Message(
    @PrimaryKey val id: String,
    val sessionId: String,
    val role: String,   // user | assistant | system
    val content: String,
    val createdAt: Long = System.currentTimeMillis(),
    val isError: Boolean = false,
)
