package com.personalsmsorganizer.core

data class TransportAvailability(
    val available: Boolean,
    val reason: String? = null
)

interface MessageTransportProvider {
    val transport: MessageTransport

    suspend fun availability(): TransportAvailability

    suspend fun send(destination: String, body: String)
}
