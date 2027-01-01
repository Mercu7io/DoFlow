package com.redpandaium.doflow.data.remote

import io.ktor.client.HttpClient
import io.ktor.client.engine.HttpClientEngine
import io.ktor.client.plugins.HttpTimeout
import io.ktor.client.plugins.contentnegotiation.ContentNegotiation
import io.ktor.client.plugins.cookies.HttpCookies
import io.ktor.client.plugins.defaultRequest
import io.ktor.client.plugins.logging.LogLevel
import io.ktor.client.plugins.logging.Logger
import io.ktor.client.plugins.logging.Logging
import io.ktor.http.ContentType
import io.ktor.http.contentType
import io.ktor.serialization.kotlinx.json.json
import kotlinx.serialization.json.Json

expect fun createPlatformHttpEngine(): HttpClientEngine

data class RuntimeLoggingConfig(val enableHttpLogging: Boolean)

object HttpClientFactory {
    val json = Json {
        ignoreUnknownKeys = true
        isLenient = true
        encodeDefaults = true
        explicitNulls = false
        coerceInputValues = true
    }

    fun create(
        engine: HttpClientEngine = createPlatformHttpEngine(),
        enableLogging: Boolean = false
    ): HttpClient {
        return HttpClient(engine) {
            install(ContentNegotiation) {
                json(json)
            }
            install(HttpCookies)
            install(HttpTimeout) {
                requestTimeoutMillis = 25_000
                connectTimeoutMillis = 12_000
                socketTimeoutMillis = 25_000
            }
            if (enableLogging) {
                install(Logging) {
                    level = LogLevel.HEADERS
                    sanitizeHeader { header ->
                        header.equals("Authorization", ignoreCase = true) ||
                            header.equals("Cookie", ignoreCase = true) ||
                            header.equals("Set-Cookie", ignoreCase = true) ||
                            header.equals("X-Api-Key", ignoreCase = true)
                    }
                    logger = object : Logger {
                        override fun log(message: String) {
                            val lower = message.lowercase()
                            if (!lower.contains("password") &&
                                !lower.contains("passphrase") &&
                                !lower.contains("\"token\"") &&
                                !lower.contains("\"secret\"")
                            ) {
                                println("[DoFlowHttp] $message")
                            }
                        }
                    }
                }
            }
            defaultRequest {
                contentType(ContentType.Application.Json)
            }
        }
    }
}
