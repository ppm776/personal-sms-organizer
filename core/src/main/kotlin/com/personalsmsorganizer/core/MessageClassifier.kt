package com.personalsmsorganizer.core

object MessageClassifier {
    private val otpPattern = Regex(
        """(?:\b(?:otp|verification code|one[- ]time password)\D{0,24}(\d{4,8})\b|\b(\d{4,8})\D{0,24}(?:otp|verification code|one[- ]time password)\b)""",
        RegexOption.IGNORE_CASE
    )
    private val linkPattern = Regex("""https?://[^\s<>()]+""", RegexOption.IGNORE_CASE)
    private val headerSuffixPattern = Regex("""[-_]([PGST])$""", RegexOption.IGNORE_CASE)
    private val investmentTermsPattern = Regex(
        """\b(?:SIP|folios?|mutual funds?|investments?|demat|dividends?|redemptions?|NAV|units)\b""",
        RegexOption.IGNORE_CASE
    )
    private val moneyTerms = listOf(
        "debited", "credited", "transaction", "payment", "bank", "balance", "inr", "₹"
    )
    private val travelTerms = listOf(
        "flight", "boarding", "pnr", "train", "ticket", "hotel", "booking"
    )
    private val offerTerms = listOf("offer", "discount", "sale", "coupon", "unsubscribe")
    private val shortLinkHosts = listOf("bit.ly", "tinyurl.com", "t.co", "goo.gl", "cutt.ly", "rb.gy")
    private val brands = listOf("sbi", "hdfc", "icici", "axis", "bank of baroda", "paypal")
    private val knownFinancialDomains = listOf(
        "sbi.co.in", "onlinesbi.sbi", "hdfcbank.com", "icicibank.com",
        "axisbank.com", "bankofbaroda.in", "paypal.com"
    )
    private val hostPattern = Regex("""https?://([^/:?#]+)""", RegexOption.IGNORE_CASE)
    private val secretPatterns = listOf("otp", "pin", "password", "passcode").map { secret ->
        Regex(
            """\b$secret\b.{0,32}\b(share|send|tell|provide|enter)\b|\b(share|send|tell|provide|enter)\b.{0,32}\b$secret\b"""
        )
    }
    private val oddLinkPattern = Regex("""https?://[^/]+\.(zip|top|xyz|click)(?:/|$)""")

    fun classify(message: MessageRecord, senderRule: SenderRule? = null): MessageCategory =
        analyze(message, senderRule).category

    fun analyze(message: MessageRecord, senderRule: SenderRule? = null): MessageAnalysis {
        val body = message.body.lowercase()
        val text = "${message.address} $body"
        val otp = otpPattern.find(message.body)?.let { match ->
            match.groups[1]?.value ?: match.groups[2]?.value
        }
        val warnings = scamWarnings(message, body)
        val scamLevel = when {
            warnings.size >= 3 -> ScamLevel.RED
            warnings.any { it.redFlag } -> ScamLevel.RED
            warnings.isNotEmpty() -> ScamLevel.YELLOW
            else -> ScamLevel.NONE
        }
        val trustedSender = !message.contactName.isNullOrBlank()
        val headerSuffix = headerSuffix(message.address)
        val category = when {
            message.isGroupChat && senderRule?.blocked != true ->
                senderRule?.category ?: MessageCategory.PERSONAL
            senderRule?.blocked == true -> MessageCategory.SPAM
            otp != null -> MessageCategory.OTP
            senderRule?.category != null -> senderRule.category ?: MessageCategory.PERSONAL
            !trustedSender && (scamLevel == ScamLevel.RED || looksLikeSpam(text)) ->
                MessageCategory.SPAM
            headerSuffix == 'P' -> MessageCategory.OFFERS
            headerSuffix == 'T' -> MessageCategory.TRANSACTIONS
            isBusinessSender(headerSuffix) &&
                (moneyTerms.any { it in body } || investmentTermsPattern.containsMatchIn(body)) ->
                MessageCategory.TRANSACTIONS
            isBusinessSender(headerSuffix) && offerTerms.any { it in body } ->
                MessageCategory.OFFERS
            !trustedSender && scamLevel == ScamLevel.YELLOW && headerSuffix == null ->
                if (offerTerms.any { it in body } || "job" in body || "prize" in body) {
                    MessageCategory.OFFERS
                } else {
                    MessageCategory.SPAM
                }
            moneyTerms.any { it in body } -> MessageCategory.TRANSACTIONS
            investmentTermsPattern.containsMatchIn(body) -> MessageCategory.TRANSACTIONS
            travelTerms.any { it in body } -> MessageCategory.TRAVEL
            offerTerms.any { it in body } -> MessageCategory.OFFERS
            else -> MessageCategory.PERSONAL
        }

        return MessageAnalysis(
            category = category,
            otp = otp,
            scamLevel = scamLevel,
            warningReasons = warnings.map(ScamWarning::reason),
            money = MessageDetailsExtractor.money(message, category),
            event = MessageDetailsExtractor.event(message, category)
        )
    }

    private fun scamWarnings(message: MessageRecord, body: String): List<ScamWarning> {
        val warnings = mutableListOf<ScamWarning>()
        val hasLink = linkPattern.containsMatchIn(body)
        val asksForSecret = secretPatterns.any { it.containsMatchIn(body) }
        val asksForPinToReceiveMoney = "pin" in body &&
            listOf("receive money", "get money", "accept money").any { it in body }
        val accountThreat = listOf(
            "account will be blocked", "account will be suspended", "power will be cut",
            "electricity will be disconnected", "sim will be blocked", "number will be blocked",
            "service will be terminated"
        ).any { it in body }
        val apkLink = hasLink && (".apk" in body || "install this app" in body)
        val links = linkPattern.findAll(body).map { it.value.lowercase() }.toList()
        val senderAndBody = "${message.address.lowercase()} $body"
        val copiedBrandLink = hasLink && message.contactName.isNullOrBlank() &&
            brands.any { brand -> brand in senderAndBody } &&
            links.any { link -> !isKnownFinancialDomain(link) }
        val shortOrOddLink = links.any { link ->
            shortLinkHosts.any { it in link } ||
                oddLinkPattern.containsMatchIn(link)
        }
        val prizeOrJob = listOf("claim your prize", "easy money", "guaranteed income", "job offer")
            .any { it in body }

        if (apkLink) warnings += ScamWarning(true, "A message link points to an app file or asks you to install an app.")
        if (asksForPinToReceiveMoney) warnings += ScamWarning(true, "A PIN is requested to receive money.")
        else if (asksForSecret) warnings += ScamWarning(true, "The message asks you to share or enter a one-time code or password.")
        if (accountThreat) warnings += ScamWarning(true, "The message threatens to block an account, SIM, or utility.")
        if (copiedBrandLink) warnings += ScamWarning(false, "A link uses a financial brand name but is not on the known domain list.")
        if (prizeOrJob) warnings += ScamWarning(false, "Unexpected prizes or easy-money job offers can be a warning sign.")
        if (shortOrOddLink) warnings += ScamWarning(false, "The link is shortened or uses an unusual website ending.")
        return warnings
    }

    private fun headerSuffix(address: String): Char? =
        headerSuffixPattern.find(address.trim())?.groupValues?.getOrNull(1)?.singleOrNull()?.uppercaseChar()

    private fun isBusinessSender(headerSuffix: Char?): Boolean =
        headerSuffix in setOf('P', 'G', 'S', 'T')

    private fun isKnownFinancialDomain(link: String): Boolean {
        val host = hostPattern.find(link)?.groupValues?.getOrNull(1) ?: return false
        return knownFinancialDomains.any { domain -> host == domain || host.endsWith(".$domain") }
    }

    private fun looksLikeSpam(text: String): Boolean =
        listOf(
            "claim your prize",
            "account suspended",
            "urgent action required",
            "easy money",
            "guaranteed income"
        )
            .any { it in text }

    private data class ScamWarning(val redFlag: Boolean, val reason: String)
}
