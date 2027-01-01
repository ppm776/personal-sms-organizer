package com.personalsmsorganizer.data

import androidx.room.withTransaction
import com.personalsmsorganizer.core.IngestionSummary
import com.personalsmsorganizer.core.MessageClassifier
import com.personalsmsorganizer.core.MessageDetailsExtractor
import com.personalsmsorganizer.core.MessageRecord
import com.personalsmsorganizer.core.SenderRule
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

class MessageRepository(private val database: OrganizerDatabase) {
    private val dao = database.messageDao()

    fun observeMessages(): Flow<List<MessageRecord>> =
        dao.observeAll().map { messages -> messages.map(MessageEntity::toRecord) }

    fun searchMessages(query: String): Flow<List<MessageRecord>> {
        val terms = query.trim().split(Regex("\\s+")).filter(String::isNotBlank)
        if (terms.isEmpty()) return observeMessages()
        val ftsQuery = terms.joinToString(" ") { term ->
            "\"${term.replace("\"", "\"\"")}\""
        }
        return dao.search(ftsQuery).map { messages -> messages.map(MessageEntity::toRecord) }
    }

    suspend fun ingestMessages(messages: List<MessageRecord>): IngestionSummary =
        database.withTransaction {
            if (messages.isEmpty()) return@withTransaction IngestionSummary()

            val rules = dao.findRules(messages.map(MessageRecord::threadId).distinct())
                .associate { entity ->
                    entity.threadId to entity.toModel()
                }
            val analyzed = messages.map { message ->
                val senderRule = rules[message.threadId] ?: SenderRule(
                    threadId = message.threadId,
                    category = message.categoryOverride,
                    blocked = message.isSenderBlocked
                )
                val analysis = MessageClassifier.analyze(message, senderRule)
                message.copy(
                    category = analysis.category,
                    categoryOverride = senderRule.category,
                    isSenderBlocked = senderRule.blocked,
                    otp = analysis.otp,
                    scamLevel = analysis.scamLevel,
                    warningReasons = analysis.warningReasons
                )
            }
            val keys = analyzed.map(MessageRecord::dedupKey).distinct()
            val existing = dao.findExistingKeys(keys).toHashSet()
            val deleted = dao.findDeletedKeys(keys).toHashSet()
            val candidates = analyzed
                .filterNot { it.dedupKey in existing || it.dedupKey in deleted }
                .map(MessageEntity::fromRecord)
            val insertedIds = if (candidates.isEmpty()) emptyList() else dao.insertMessages(candidates)
            val added = insertedIds.count { it != -1L }
            val insertedMessages = candidates.zip(insertedIds)
                .filter { (_, rowId) -> rowId != -1L }
                .map { (entity, rowId) -> entity.copy(rowId = rowId) }
            val money = insertedMessages.mapNotNull { entity ->
                val message = entity.toRecord()
                MessageDetailsExtractor.money(message, message.category)?.let { details ->
                    MoneyEntity(
                        messageRowId = entity.rowId,
                        kind = details.kind,
                        amountMinor = details.amountMinor,
                        currency = details.currency,
                        accountEnding = details.accountEnding,
                        merchant = details.merchant,
                        dueDay = details.dueDay
                    )
                }
            }
            val events = insertedMessages.mapNotNull { entity ->
                val message = entity.toRecord()
                MessageDetailsExtractor.event(message, message.category)?.let { details ->
                    EventEntity(
                        eventKey = message.dedupKey,
                        messageRowId = entity.rowId,
                        kind = details.kind,
                        status = details.status,
                        day = details.day,
                        minute = details.minute,
                        route = details.route,
                        seats = details.seats,
                        place = details.place
                    )
                }
            }
            if (money.isNotEmpty()) {
                dao.saveMoney(money)
                dao.saveMoneyUser(
                    money.map { MoneyUserEntity(it.messageRowId, paid = false, ignored = false, remindedAt = null) }
                )
            }
            if (events.isNotEmpty()) {
                dao.saveEvents(events)
                dao.saveEventUsers(
                    events.map { EventUserEntity(it.eventKey, hidden = false, day = it.day, minute = it.minute, remindedAt = null) }
                )
            }

            IngestionSummary(
                read = messages.size,
                added = added,
                skipped = messages.size - added
            )
        }

    suspend fun upsertMessages(messages: List<MessageRecord>): IngestionSummary =
        ingestMessages(messages)

    suspend fun findByDedupKey(key: String): MessageRecord? =
        dao.findByDedupKey(key)?.toRecord()

    suspend fun setSenderRule(rule: SenderRule) = database.withTransaction {
        if (rule.category == null && !rule.blocked) {
            dao.deleteRule(rule.threadId)
        } else {
            dao.saveRule(rule.toEntity())
        }
        val storedRule = rule.takeUnless { it.category == null && !it.blocked }
        dao.findByThreads(listOf(rule.threadId)).forEach { entity ->
            val message = entity.toRecord()
            val analysis = MessageClassifier.analyze(message, storedRule)
            dao.updateAnalysis(
                id = message.id,
                category = analysis.category.name,
                categoryOverride = storedRule?.category?.name,
                isSenderBlocked = storedRule?.blocked == true,
                otp = analysis.otp,
                scamLevel = analysis.scamLevel.name,
                warningReasons = analysis.warningReasons.joinToString(MessageEntity.REASON_SEPARATOR)
            )
            val money = MessageDetailsExtractor.money(message, analysis.category)
            if (money == null) {
                dao.deleteMoney(entity.rowId)
            } else {
                val entityMoney = MoneyEntity(
                    messageRowId = entity.rowId,
                    kind = money.kind,
                    amountMinor = money.amountMinor,
                    currency = money.currency,
                    accountEnding = money.accountEnding,
                    merchant = money.merchant,
                    dueDay = money.dueDay
                )
                dao.saveMoney(listOf(entityMoney))
                dao.saveMoneyUser(
                    listOf(MoneyUserEntity(entity.rowId, paid = false, ignored = false, remindedAt = null))
                )
            }
            val event = MessageDetailsExtractor.event(message, analysis.category)
            if (event == null) {
                dao.deleteEvent(message.dedupKey)
            } else {
                val entityEvent = EventEntity(
                    eventKey = message.dedupKey,
                    messageRowId = entity.rowId,
                    kind = event.kind,
                    status = event.status,
                    day = event.day,
                    minute = event.minute,
                    route = event.route,
                    seats = event.seats,
                    place = event.place
                )
                dao.saveEvents(listOf(entityEvent))
                dao.saveEventUsers(
                    listOf(
                        EventUserEntity(
                            eventKey = entityEvent.eventKey,
                            hidden = false,
                            day = entityEvent.day,
                            minute = entityEvent.minute,
                            remindedAt = null
                        )
                    )
                )
            }
        }
    }

    suspend fun deleteFromOrganizer(id: String): Boolean = database.withTransaction {
        val message = dao.findById(id) ?: return@withTransaction false
        dao.saveDeletedKey(DeletedKeyEntity(message.dedupKey, System.currentTimeMillis()))
        dao.deleteMessage(id)
        true
    }

    suspend fun archiveOldOtps(cutoff: Long): Int = dao.archiveOldOtps(cutoff)

    suspend fun archiveMessage(id: String) {
        dao.archiveMessage(id)
    }

    suspend fun markThreadRead(threadId: String): Int =
        dao.markThreadRead(threadId)
}

private fun SenderRuleEntity.toModel(): SenderRule =
    SenderRule(
        threadId = threadId,
        category = category?.let { com.personalsmsorganizer.core.MessageCategory.valueOf(it) },
        blocked = blocked
    )

private fun SenderRule.toEntity(): SenderRuleEntity =
    SenderRuleEntity(
        threadId = threadId,
        category = category?.name,
        blocked = blocked
    )
