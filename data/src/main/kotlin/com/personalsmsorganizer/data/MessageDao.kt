package com.personalsmsorganizer.data

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface MessageDao {
    @Query("SELECT * FROM messages WHERE isArchived = 0 ORDER BY timestamp DESC")
    fun observeAll(): Flow<List<MessageEntity>>

    @Query(
        """
        SELECT messages.* FROM messages
        JOIN messages_fts ON messages.rowId = messages_fts.rowid
        WHERE messages_fts MATCH :query AND messages.isArchived = 0
        ORDER BY messages.timestamp DESC
        """
    )
    fun search(query: String): Flow<List<MessageEntity>>

    @Query("SELECT * FROM messages WHERE id = :id LIMIT 1")
    suspend fun findById(id: String): MessageEntity?

    @Query("SELECT * FROM messages WHERE dedupKey = :key LIMIT 1")
    suspend fun findByDedupKey(key: String): MessageEntity?

    @Query("SELECT * FROM messages WHERE threadId IN (:threadIds)")
    suspend fun findByThreads(threadIds: List<String>): List<MessageEntity>

    @Query("SELECT dedupKey FROM messages WHERE dedupKey IN (:keys)")
    suspend fun findExistingKeys(keys: List<String>): List<String>

    @Query("SELECT dedupKey FROM deleted_keys WHERE dedupKey IN (:keys)")
    suspend fun findDeletedKeys(keys: List<String>): List<String>

    @Query("SELECT * FROM sender_rules WHERE threadId IN (:threadIds)")
    suspend fun findRules(threadIds: List<String>): List<SenderRuleEntity>

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertMessages(messages: List<MessageEntity>): List<Long>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun saveRule(rule: SenderRuleEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun saveMoney(records: List<MoneyEntity>)

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun saveMoneyUser(records: List<MoneyUserEntity>)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun saveEvents(records: List<EventEntity>)

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun saveEventUsers(records: List<EventUserEntity>)

    @Query("DELETE FROM money WHERE messageRowId = :messageRowId")
    suspend fun deleteMoney(messageRowId: Long)

    @Query("DELETE FROM events WHERE eventKey = :eventKey")
    suspend fun deleteEvent(eventKey: String)

    @Query("DELETE FROM sender_rules WHERE threadId = :threadId")
    suspend fun deleteRule(threadId: String)

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun saveDeletedKey(key: DeletedKeyEntity)

    @Query("DELETE FROM messages WHERE id = :id")
    suspend fun deleteMessage(id: String)

    @Query("UPDATE messages SET isArchived = 1 WHERE id = :id")
    suspend fun archiveMessage(id: String)

    @Query("UPDATE messages SET isRead = 1 WHERE threadId = :threadId AND isRead = 0")
    suspend fun markThreadRead(threadId: String): Int

    @Query(
        """
        UPDATE messages
        SET category = :category, categoryOverride = :categoryOverride,
            isSenderBlocked = :isSenderBlocked, otp = :otp,
            scamLevel = :scamLevel, warningReasons = :warningReasons
        WHERE id = :id
        """
    )
    suspend fun updateAnalysis(
        id: String,
        category: String,
        categoryOverride: String?,
        isSenderBlocked: Boolean,
        otp: String?,
        scamLevel: String,
        warningReasons: String
    )

    @Query("UPDATE messages SET isArchived = 1 WHERE category = 'OTP' AND timestamp < :cutoff AND isArchived = 0")
    suspend fun archiveOldOtps(cutoff: Long): Int
}
