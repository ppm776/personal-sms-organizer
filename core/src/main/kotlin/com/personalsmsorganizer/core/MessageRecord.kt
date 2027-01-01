package com.personalsmsorganizer.core

enum class MessageTransport {
    SMS,
    MMS;

    companion object {
        fun fromStoredValue(value: String): MessageTransport =
            if (value == "RCS") SMS else valueOf(value)
    }
}

enum class MessageCategory {
    PERSONAL,
    TRANSACTIONS,
    OTP,
    TRAVEL,
    OFFERS,
    SPAM
}

enum class MessageDirection {
    INCOMING,
    OUTGOING
}

enum class MessageSource {
    DEVICE,
    IMPORTED
}

enum class ScamLevel {
    NONE,
    YELLOW,
    RED
}

data class MessageRecord(
    val id: String,
    val threadId: String,
    val address: String,
    val contactName: String?,
    val body: String,
    val timestamp: Long,
    val isRead: Boolean,
    val transport: MessageTransport = MessageTransport.SMS,
    val direction: MessageDirection = MessageDirection.INCOMING,
    val dateSent: Long? = null,
    val subscriptionId: Int? = null,
    val systemId: Long? = null,
    val mmsId: Long? = null,
    val attachments: List<String> = emptyList(),
    val sender: String? = null,
    val isGroupChat: Boolean = false,
    val dedupKey: String = MessageFingerprint.create(address, timestamp, direction, body),
    val category: MessageCategory = MessageCategory.PERSONAL,
    val categoryOverride: MessageCategory? = null,
    val isSenderBlocked: Boolean = false,
    val otp: String? = null,
    val scamLevel: ScamLevel = ScamLevel.NONE,
    val warningReasons: List<String> = emptyList(),
    val isArchived: Boolean = false,
    val source: MessageSource = MessageSource.DEVICE
)

data class SenderRule(
    val threadId: String,
    val category: MessageCategory? = null,
    val blocked: Boolean = false
)

data class MessageAnalysis(
    val category: MessageCategory,
    val otp: String?,
    val scamLevel: ScamLevel,
    val warningReasons: List<String>,
    val money: MoneyDetails?,
    val event: EventDetails?
)

data class MoneyDetails(
    val kind: String,
    val amountMinor: Long?,
    val currency: String?,
    val accountEnding: String?,
    val merchant: String?,
    val dueDay: String?
)

data class EventDetails(
    val kind: String,
    val status: String?,
    val day: String?,
    val minute: Int?,
    val route: String?,
    val seats: String?,
    val place: String?
)

data class IngestionSummary(
    val read: Int = 0,
    val added: Int = 0,
    val skipped: Int = 0,
    val errors: Int = 0,
    val errorDetails: List<String> = emptyList()
) {
    operator fun plus(other: IngestionSummary) = IngestionSummary(
        read = read + other.read,
        added = added + other.added,
        skipped = skipped + other.skipped,
        errors = errors + other.errors,
        errorDetails = (errorDetails + other.errorDetails).take(MAX_ERROR_DETAILS)
    )

    companion object {
        const val MAX_ERROR_DETAILS = 5
    }
}