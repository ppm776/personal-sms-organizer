package com.personalsmsorganizer.data

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(tableName = "sender_rules")
data class SenderRuleEntity(
    @PrimaryKey val threadId: String,
    val category: String?,
    val blocked: Boolean
)

@Entity(tableName = "deleted_keys")
data class DeletedKeyEntity(
    @PrimaryKey val dedupKey: String,
    val deletedAt: Long
)

@Entity(
    tableName = "money",
    foreignKeys = [
        ForeignKey(
            entity = MessageEntity::class,
            parentColumns = ["rowId"],
            childColumns = ["messageRowId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [Index("messageRowId")]
)
data class MoneyEntity(
    @PrimaryKey val messageRowId: Long,
    val kind: String,
    val amountMinor: Long?,
    val currency: String?,
    val accountEnding: String?,
    val merchant: String?,
    val dueDay: String?
)

@Entity(
    tableName = "money_user",
    foreignKeys = [
        ForeignKey(
            entity = MoneyEntity::class,
            parentColumns = ["messageRowId"],
            childColumns = ["messageRowId"],
            onDelete = ForeignKey.CASCADE
        )
    ]
)
data class MoneyUserEntity(
    @PrimaryKey val messageRowId: Long,
    val paid: Boolean,
    val ignored: Boolean,
    val remindedAt: Long?
)

@Entity(
    tableName = "events",
    foreignKeys = [
        ForeignKey(
            entity = MessageEntity::class,
            parentColumns = ["rowId"],
            childColumns = ["messageRowId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [Index("messageRowId")]
)
data class EventEntity(
    @PrimaryKey val eventKey: String,
    val messageRowId: Long,
    val kind: String,
    val status: String?,
    val day: String?,
    val minute: Int?,
    val route: String?,
    val seats: String?,
    val place: String?
)

@Entity(
    tableName = "event_user",
    foreignKeys = [
        ForeignKey(
            entity = EventEntity::class,
            parentColumns = ["eventKey"],
            childColumns = ["eventKey"],
            onDelete = ForeignKey.CASCADE
        )
    ]
)
data class EventUserEntity(
    @PrimaryKey val eventKey: String,
    val hidden: Boolean,
    val day: String?,
    val minute: Int?,
    val remindedAt: Long?
)

@Entity(tableName = "mms_pending", indices = [Index("expiry")])
data class MmsPendingEntity(
    @PrimaryKey val id: String,
    val location: String,
    val sender: String?,
    val subscriptionId: Int?,
    val attempts: Int,
    val state: String,
    val expiry: Long
)
