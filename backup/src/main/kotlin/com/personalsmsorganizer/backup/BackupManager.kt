package com.personalsmsorganizer.backup

import android.content.ContentResolver
import android.net.Uri
import com.personalsmsorganizer.core.MessageRecord
import com.personalsmsorganizer.core.MessageCategory
import com.personalsmsorganizer.core.MessageDirection
import com.personalsmsorganizer.core.IngestionSummary
import com.personalsmsorganizer.core.MessageSource
import com.personalsmsorganizer.core.MessageTransport
import com.personalsmsorganizer.core.ScamLevel
import com.personalsmsorganizer.data.MessageRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.IOException

fun safeMessageCategory(category: String?): MessageCategory {
    return try {
        MessageCategory.valueOf(category ?: "PERSONAL")
    } catch (e: IllegalArgumentException) {
        MessageCategory.PERSONAL
    }
}

fun safeMessageCategoryOverride(category: String?): MessageCategory? {
    return category?.takeUnless { it.isBlank() || it == "null" }
        ?.let { try {
            MessageCategory.valueOf(it)
        } catch (e: IllegalArgumentException) {
            null
        } }
}

class BackupManager(
    private val contentResolver: ContentResolver,
    private val repository: MessageRepository
) {
    suspend fun export(uri: Uri, messages: List<MessageRecord>): Int = withContext(Dispatchers.IO) {
        val output = contentResolver.openOutputStream(uri)
            ?: throw IOException("Could not open the selected backup file for writing.")
        val document = JSONObject().put(
            "messages",
            JSONArray().apply {
                messages.forEach { message ->
                    put(
                        JSONObject()
                            .put("id", message.id)
                            .put("threadId", message.threadId)
                            .put("address", message.address)
                            .put("contactName", message.contactName)
                            .put("body", message.body)
                            .put("timestamp", message.timestamp)
                            .put("dateSent", message.dateSent)
                            .put("isRead", message.isRead)
                            .put("transport", message.transport.name)
                            .put("direction", message.direction.name)
                            .put("subscriptionId", message.subscriptionId)
                            .put("systemId", message.systemId)
                            .put("mmsId", message.mmsId)
                            .put("attachments", JSONArray(message.attachments))
                            .put("sender", message.sender)
                            .put("isGroupChat", message.isGroupChat)
                            .put("dedupKey", message.dedupKey)
                            .put("category", message.category.name)
                            .put("categoryOverride", message.categoryOverride?.name)
                            .put("isSenderBlocked", message.isSenderBlocked)
                            .put("otp", message.otp)
                            .put("scamLevel", message.scamLevel.name)
                            .put("warningReasons", JSONArray(message.warningReasons))
                            .put("isArchived", message.isArchived)
                            .put("source", message.source.name)
                    )
                }
            }
        )
        output.bufferedWriter().use { writer -> writer.write(document.toString(2)) }
        messages.size
    }

    suspend fun import(uri: Uri): IngestionSummary = withContext(Dispatchers.IO) {
        val input = contentResolver.openInputStream(uri)
            ?: throw IOException("Could not open the selected backup file.")
        val json = input.bufferedReader().use { reader -> JSONObject(reader.readText()) }
        val items = json.getJSONArray("messages")
        val records = buildList(items.length()) {
            for (index in 0 until items.length()) {
                val item = items.getJSONObject(index)
                add(
                    MessageRecord(
                        id = item.getString("id"),
                        threadId = item.getString("threadId"),
                        address = item.getString("address"),
                        contactName = item.optString("contactName").takeUnless {
                            it.isBlank() || it == "null"
                        },
                        body = item.getString("body"),
                        timestamp = item.getLong("timestamp"),
                        isRead = item.getBoolean("isRead"),
                        transport = MessageTransport.fromStoredValue(item.getString("transport")),
                        direction = MessageDirection.valueOf(item.optString("direction", "INCOMING")),
                        dateSent = item.optLong("dateSent").takeUnless { item.isNull("dateSent") },
                        subscriptionId = item.optInt("subscriptionId").takeUnless {
                            item.isNull("subscriptionId")
                        },
                        systemId = item.optLong("systemId").takeUnless { item.isNull("systemId") },
                        mmsId = item.optLong("mmsId").takeUnless { item.isNull("mmsId") },
                        attachments = item.optJSONArray("attachments")?.let { attachments ->
                            buildList(attachments.length()) {
                                for (index in 0 until attachments.length()) add(attachments.getString(index))
                            }
                        }.orEmpty(),
                        sender = item.optString("sender").takeUnless { it.isBlank() || it == "null" },
                        isGroupChat = item.optBoolean("isGroupChat"),
                        dedupKey = item.optString("dedupKey").takeUnless(String::isBlank)
                            ?: com.personalsmsorganizer.core.MessageFingerprint.create(
                                item.getString("address"),
                                item.getLong("timestamp"),
                                MessageDirection.valueOf(item.optString("direction", "INCOMING")),
                                item.getString("body")
                            ),
                        category = safeMessageCategory(item.optString("category")),
                        categoryOverride = safeMessageCategoryOverride(item.optString("categoryOverride")),
                        isSenderBlocked = item.optBoolean("isSenderBlocked"),
                        otp = item.optString("otp").takeUnless { it.isBlank() || it == "null" },
                        scamLevel = ScamLevel.valueOf(item.optString("scamLevel", "NONE")),
                        warningReasons = item.optJSONArray("warningReasons")?.let { reasons ->
                            buildList(reasons.length()) {
                                for (index in 0 until reasons.length()) add(reasons.getString(index))
                            }
                        }.orEmpty(),
                        isArchived = item.optBoolean("isArchived"),
                        source = MessageSource.IMPORTED
                    )
                )
            }
        }
        records.chunked(IMPORT_BATCH_SIZE).fold(IngestionSummary()) { summary, batch ->
            summary + repository.ingestMessages(batch)
        }
    }

    private companion object {
        const val IMPORT_BATCH_SIZE = 500
    }
}