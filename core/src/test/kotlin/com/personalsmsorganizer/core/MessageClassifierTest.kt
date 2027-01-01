package com.personalsmsorganizer.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Test

class MessageClassifierTest {
    @Test
    fun categorizesOtpWithCode() {
        assertEquals(
            MessageCategory.OTP,
            MessageClassifier.classify(message("Your verification code is 482915"))
        )
    }

    @Test
    fun prioritizesScamOverPromotionalLanguage() {
        assertEquals(
            MessageCategory.SPAM,
            MessageClassifier.classify(message("Account will be blocked. Enter password and click this link"))
        )
    }

    @Test
    fun identifiesTransactionsAndTravel() {
        assertEquals(
            MessageCategory.TRANSACTIONS,
            MessageClassifier.classify(message("Your bank account was debited INR 250"))
        )
        assertEquals(
            MessageCategory.TRAVEL,
            MessageClassifier.classify(message("Your flight booking is confirmed"))
        )
    }

    @Test
    fun userBlockBeatsOtpButOtpBeatsCategoryOverride() {
        val otp = message("Your OTP is 482915")
        val transactionRule = SenderRule(threadId = otp.threadId, category = MessageCategory.TRANSACTIONS)
        assertEquals(MessageCategory.OTP, MessageClassifier.classify(otp, transactionRule))
        assertEquals(
            MessageCategory.SPAM,
            MessageClassifier.classify(otp, transactionRule.copy(blocked = true))
        )
    }

    @Test
    fun groupedMessagesStayPersonalUnlessBlocked() {
        val groupMessage = message("A group update").copy(isGroupChat = true)
        assertEquals(MessageCategory.PERSONAL, MessageClassifier.classify(groupMessage))
        assertEquals(
            MessageCategory.SPAM,
            MessageClassifier.classify(
                groupMessage,
                SenderRule(threadId = groupMessage.threadId, blocked = true)
            )
        )
    }

    @Test
    fun fingerprintNormalizesWhitespaceButIncludesDirectionAndTime() {
        val first = MessageFingerprint.create(" Alice ", 100L, MessageDirection.INCOMING, "hello  there")
        assertEquals(first, MessageFingerprint.create("alice", 100L, MessageDirection.INCOMING, "hello there"))
        assertNotEquals(first, MessageFingerprint.create("alice", 100L, MessageDirection.OUTGOING, "hello there"))
        assertNotEquals(first, MessageFingerprint.create("alice", 101L, MessageDirection.INCOMING, "hello there"))
    }

    @Test
    fun knownContactsAreNotAutomaticallyMovedToSpam() {
        val knownSender = message("You won a prize, easy money!").copy(contactName = "Alex")
        assertEquals(MessageCategory.PERSONAL, MessageClassifier.classify(knownSender))
    }

    @Test
    fun scamAnalysisProvidesSpecificWarningReasons() {
        val message = message(
            "Your account will be blocked. Enter your PIN to receive money: https://bit.ly/claim"
        )
        val analysis = MessageClassifier.analyze(message)
        assertEquals(ScamLevel.RED, analysis.scamLevel)
        assertEquals(MessageCategory.SPAM, analysis.category)
        assertEquals(3, analysis.warningReasons.size)
    }

    @Test
    fun extractsLocalMoneyAndTripDetails() {
        val bankMessage = message("Your HDFC account was debited INR 1,234.50 at Shop Name")
            .copy(address = "VM-HDFCBK-S")
        val bankAnalysis = MessageClassifier.analyze(bankMessage)
        assertEquals(MessageCategory.TRANSACTIONS, bankAnalysis.category)
        assertEquals(123450L, bankAnalysis.money?.amountMinor)

        val trainMessage = message("Train ticket from Pune to Mumbai on 14/07/2026 at 18:20 seat A1 confirmed")
        val trip = MessageClassifier.analyze(trainMessage).event
        assertEquals("Pune -> Mumbai", trip?.route)
        assertEquals("14/07/2026", trip?.day)
        assertEquals(1100, trip?.minute)
        assertEquals("A1", trip?.seats)
    }

    @Test
    fun usesTraiHeaderTypesToOrganizePromotionalAndTransactionalMessages() {
        val promotional = message("New credit card benefits available")
            .copy(address = "VM-NEUCRD-P")
        val investment = message("Your SIP purchase for Folio 34825883/81 is complete")
            .copy(address = "AD-HDFCMF-S")

        assertEquals(MessageCategory.OFFERS, MessageClassifier.classify(promotional))
        assertEquals(MessageCategory.TRANSACTIONS, MessageClassifier.classify(investment))
    }

    @Test
    fun unknownFinancialLinkIsAWarningNotAnAutomaticSpamClassificationForServiceHeaders() {
        val bankMessage = message("HDFC Bank: your statement is available at https://alerts.example.in/view")
            .copy(address = "CP-HDFCBK-S")

        val analysis = MessageClassifier.analyze(bankMessage)

        assertEquals(MessageCategory.TRANSACTIONS, analysis.category)
        assertEquals(ScamLevel.YELLOW, analysis.scamLevel)
    }

    @Test
    fun highConfidenceScamStillOverridesTraiHeaderHint() {
        val scam = message(
            "Your account will be blocked. Enter your PIN to receive money."
        ).copy(address = "VM-HDFCBK-S")

        assertEquals(MessageCategory.SPAM, MessageClassifier.classify(scam))
    }

    @Test
    fun legacyRcsTransportValuesLoadAsSms() {
        assertEquals(MessageTransport.SMS, MessageTransport.fromStoredValue("RCS"))
    }

    private fun message(body: String) = MessageRecord(
        id = "sms:1",
        threadId = "1",
        address = "Example",
        contactName = null,
        body = body,
        timestamp = 0L,
        isRead = true
    )
}
