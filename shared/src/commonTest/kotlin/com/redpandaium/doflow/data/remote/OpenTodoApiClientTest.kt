package com.redpandaium.doflow.data.remote

import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.http.headersOf
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith

class OpenTodoApiClientTest {

    @Test
    fun loginWithCredentials_exchangesSessionCookieForBearerTokenAndLogsOut() = runTest {
        val visitedPaths = mutableListOf<String>()
        val engine = MockEngine { request ->
            val path = request.url.encodedPath
            visitedPaths += path
            when (path) {
                "/api/v1/auth/login" -> respond(
                    content = """{"mfaRequired":false,"user":{"id":"u1","name":"Ada","email":"ada@example.com","role":"member"}}""",
                    status = HttpStatusCode.OK,
                    headers = headersOf(HttpHeaders.ContentType, "application/json")
                )
                "/api/v1/tokens" -> respond(
                    content = """{"secret":"ot_secret_123","token":{"id":"t1","name":"DoFlow","scope":"full","createdAt":1000}}""",
                    status = HttpStatusCode.Created,
                    headers = headersOf(HttpHeaders.ContentType, "application/json")
                )
                "/api/v1/auth/logout" -> respond(
                    content = """{}""",
                    status = HttpStatusCode.OK,
                    headers = headersOf(HttpHeaders.ContentType, "application/json")
                )
                else -> respond("{}", HttpStatusCode.NotFound)
            }
        }

        val client = OpenTodoApiClient(HttpClientFactory.create(engine))
        val res = client.loginWithCredentials("https://todo.example.com", "ada@example.com", "pw", "DoFlow@pc")

        assertEquals("ot_secret_123", res.bearerToken)
        assertEquals("ada@example.com", res.user?.email)
        assertEquals(listOf("/api/v1/auth/login", "/api/v1/tokens", "/api/v1/auth/logout"), visitedPaths)
    }

    @Test
    fun apiErrors_andMfaRequired_throwTypedOpenTodoApiException() = runTest {
        val engine = MockEngine { request ->
            when (request.url.encodedPath) {
                "/api/v1/auth/login" -> respond(
                    content = """{"mfaRequired":true,"challenge":"c1"}""",
                    status = HttpStatusCode.OK,
                    headers = headersOf(HttpHeaders.ContentType, "application/json")
                )
                else -> respond(
                    content = """{"error":{"code":"invalid_credentials","message":"Bad password"}}""",
                    status = HttpStatusCode.Unauthorized,
                    headers = headersOf(HttpHeaders.ContentType, "application/json")
                )
            }
        }
        val client = OpenTodoApiClient(HttpClientFactory.create(engine))

        val mfaEx = assertFailsWith<OpenTodoApiException> {
            client.loginWithCredentials("https://todo.example.com", "ada@example.com", "pw", "DoFlow")
        }
        assertEquals("mfa_required", mfaEx.errorCode)

        val authEx = assertFailsWith<OpenTodoApiException> {
            client.getMe("https://todo.example.com", "ot_bad")
        }
        assertEquals(401, authEx.statusCode)
        assertEquals("invalid_credentials", authEx.errorCode)
    }
}
