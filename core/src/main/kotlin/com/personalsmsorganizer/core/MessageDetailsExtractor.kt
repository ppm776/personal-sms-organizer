package com.personalsmsorganizer.core

import java.math.BigDecimal

object MessageDetailsExtractor {
    private val amountPattern = Regex("""(₹|INR|Rs\.?)\s*([\d,]+(?:\.\d{1,2})?)""", RegexOption.IGNORE_CASE)
    private val accountPattern = Regex("""(?:a/c|account|acct|ending)\D{0,10}(\d{2,4})""", RegexOption.IGNORE_CASE)
    private val merchantPattern = Regex("""\b(?:at|to)\s+([A-Z][A-Za-z0-9 &.-]{2,30})""")
    private val datePattern = Regex("""\b(?:\d{4}-\d{2}-\d{2}|\d{1,2}[/-]\d{1,2}(?:[/-]\d{2,4})?)\b""")
    private val timePattern = Regex("""\b([01]?\d|2[0-3]):([0-5]\d)\b""")
    private val routePattern = Regex(
        """\bfrom\s+([A-Za-z][A-Za-z .'-]{1,24})\s+to\s+([A-Za-z][A-Za-z .'-]{1,24}?)(?=\s+(?:on|at|with)\b|[,.]|$)""",
        RegexOption.IGNORE_CASE
    )
    private val seatsPattern = Regex("""\bseats?\s*(?:no\.?|number|:)?\s*([A-Z0-9,-]+)""", RegexOption.IGNORE_CASE)
    private val placePattern = Regex("""\b(?:at|venue)\s+([A-Z][A-Za-z0-9 .'-]{2,30})""")

    fun money(message: MessageRecord, category: MessageCategory): MoneyDetails? {
        if (category != MessageCategory.TRANSACTIONS) return null
        val body = message.body
        val amountMatch = amountPattern.find(body)
        val amountMinor = amountMatch?.groupValues?.get(2)?.replace(",", "")?.let(::toMinorUnits)
        val accountEnding = accountPattern.find(body)?.groupValues?.get(1)
        val merchant = merchantPattern.find(body)?.groupValues?.get(1)?.trim()
        val matchedDate = datePattern.find(body)?.value
        val lowerBody = body.lowercase()
        val dueDay = matchedDate?.takeIf {
            listOf("due", "bill", "payment").any { term -> term in lowerBody }
        }
        val kind = when {
            "debit" in lowerBody || "spent" in lowerBody -> "DEBIT"
            "credit" in lowerBody || "received" in lowerBody -> "CREDIT"
            "due" in lowerBody -> "DUE"
            else -> "PAYMENT"
        }
        return MoneyDetails(
            kind = kind,
            amountMinor = amountMinor,
            currency = amountMatch?.groupValues?.get(1)?.let { "INR" },
            accountEnding = accountEnding,
            merchant = merchant,
            dueDay = dueDay
        )
    }

    fun event(message: MessageRecord, category: MessageCategory): EventDetails? {
        if (category != MessageCategory.TRAVEL) return null
        val lowerBody = message.body.lowercase()
        val kind = when {
            "flight" in lowerBody -> "FLIGHT"
            "train" in lowerBody || "pnr" in lowerBody -> "TRAIN"
            "hotel" in lowerBody -> "HOTEL"
            "bus" in lowerBody -> "BUS"
            else -> "TRAVEL"
        }
        val route = routePattern.find(message.body)?.let { match ->
            "${match.groupValues[1].trim()} -> ${match.groupValues[2].trim()}"
        }
        val minute = timePattern.find(message.body)?.let { match ->
            match.groupValues[1].toInt() * 60 + match.groupValues[2].toInt()
        }
        return EventDetails(
            kind = kind,
            status = when {
                "cancelled" in lowerBody -> "CANCELLED"
                "confirmed" in lowerBody -> "CONFIRMED"
                else -> null
            },
            day = datePattern.find(message.body)?.value,
            minute = minute,
            route = route,
            seats = seatsPattern.find(message.body)?.groupValues?.get(1),
            place = placePattern.find(message.body)?.groupValues?.get(1)?.trim()
        )
    }

    private fun toMinorUnits(value: String): Long? = try {
        BigDecimal(value).movePointRight(2).longValueExact()
    } catch (exception: NumberFormatException) {
        null
    } catch (exception: ArithmeticException) {
        null
    }
}
