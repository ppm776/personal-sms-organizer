package com.personalsmsorganizer.data

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.Fts4
import androidx.room.Index
import androidx.room.PrimaryKey
import com.personalsmsorganizer.core.MessageCategory
import com.personalsmsorganizer.core.MessageDirection
import com.personalsmsorganizer.core.MessageRecord
import com.personalsmsorganizer.core.MessageSource
import com.personalsmsorganizer.core.MessageTransport
import com.personalsmsorganizer.core.ScamLevel

@Entity(
    tableName = "messages",
    indices = [
        Index(value = ["id"], unique = true),
        Index(value = ["dedupKey"], unique = true),
        Index(value = ["threadId"]),
        Index(value = ["timestamp"])
    ]
)
data class MessageEntity(
    @PrimaryKey(autoGenerate = true) val rowId: Long = 0,
    val id: String,
    val systemId: Long?,
    val mmsId: Long?,
    val attachments: String,
    val threadId: String,
    val address: String,
    val contactName: String?,
    val sender: String?,
    val body: String,
    val timestamp: Long,
    val dateSent: Long?,
    val direction: String,
    val subscriptionId: Int?,
    val isRead: Boolean,
    val isGroupChat: Boolean,
    val transport: String,
    val dedupKey: String,
    val category: String,
    val categoryOverride: String?,
    val isSenderBlocked: Boolean,
    val otp: String?,
    val scamLevel: String,
    val warningReasons: String,
    val isArchived: Boolean,
    val source: String
) {
    fun toRecord() = MessageRecord(
        id = id,
        threadId = threadId,
        address = address,
        contactName = contactName,
        body = body,
        timestamp = timestamp,
        isRead = isRead,
        transport = MessageTransport.fromStoredValue(transport),
        direction = MessageDirection.valueOf(direction),
        dateSent = dateSent,
        subscriptionId = subscriptionId,
        systemId = systemId,
        mmsId = mmsId,
        attachments = attachments.takeIf(String::isNotBlank)?.split(REASON_SEPARATOR).orEmpty(),
        sender = sender,
        isGroupChat = isGroupChat,
        dedupKey = dedupKey,
        category = safeMessageCategory(category),
        categoryOverride = safeMessageCategoryOverride(categoryOverride),
        isSenderBlocked = isSenderBlocked,
        otp = otp,
        scamLevel = safeScamLevel(scamLevel),
        warningReasons = warningReasons.takeIf(String::isNotBlank)?.split(REASON_SEPARATOR).orEmpty(),
        isArchived = isArchived,
        source = MessageSource.valueOf(source)
    )

    private fun safeMessageCategory(category: String): MessageCategory {
        return try {
            MessageCategory.valueOf(category)
        } catch (e: IllegalArgumentException) {
            MessageCategory.PERSONAL
        }
    }

    private fun safeMessageCategoryOverride(category: String?): MessageCategory? {
        return category?.takeUnless { it.isBlank() || it == "null" }
            ?.let { try {
                MessageCategory.valueOf(it)
            } catch (e: IllegalArgumentException) {
                null
            } }
    }

    private fun safeScamLevel(scamLevel: String): ScamLevel {
        return try {
            ScamLevel.valueOf(scamLevel)
        } catch (e: IllegalArgumentException) {
            ScamLevel.NONE
        }
    }

    companion object {
        internal const val REASON_SEPARATOR = "\u001f"

        fun fromRecord(record: MessageRecord) = MessageEntity(
            id = record.id,
            systemId = record.systemId,
            mmsId = record.mmsId,
            attachments = record.attachments.joinToString(REASON_SEPARATOR),
            threadId = record.threadId,
            address = record.address,
            contactName = record.contactName,
            sender = record.sender,
            body = record.body,
            timestamp = record.timestamp,
            dateSent = record.dateSent,
            direction = record.direction.name,
            subscriptionId = record.subscriptionId,
            isRead = record.isRead,
            isGroupChat = record.isGroupChat,
            transport = record.transport.name,
            dedupKey = record.dedupKey,
            category = record.category.name,
            categoryOverride = record.categoryOverride?.name,
            isSenderBlocked = record.isSenderBlocked,
            otp = record.otp,
            scamLevel = record.scamLevel.name,
            warningReasons = record.warningReasons.joinToString(REASON_SEPARATOR),
            isArchived = record.isArchived,
            source = record.source.name
        )
    }
}

@Fts4(contentEntity = MessageEntity::class)
@Entity(tableName = "messages_fts")
data class MessageFtsEntity(
    @ColumnInfo(name = "address") val address: String,
    @ColumnInfo(name = "body") val body: String
)