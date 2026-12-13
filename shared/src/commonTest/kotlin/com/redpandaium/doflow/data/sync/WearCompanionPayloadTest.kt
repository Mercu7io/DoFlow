package com.redpandaium.doflow.data.sync

import com.redpandaium.doflow.domain.model.AuthMode
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull

class WearCompanionPayloadTest {

    @Test
    fun encodeAndDecode_roundTripsValidPayloadAndRedactsSecrets() {
        val original = WearCompanionAuthPayload(
            serverUrl = " https://todo.redpandaium.com/ ",
            authMode = AuthMode.CREDENTIALS,
            bearerToken = "super_secret_jwt_token_value",
            usernameOrEmail = "watch@redpandaium.com",
            userId = "u_watch",
            userName = "Watch User",
            e2eeKeyB64 = "ZmFrZS1lMmVlLWtleS1iNjQ=",
            defaultListId = "smart:my_day",
            updatedAt = 1765000000L
        )
        val encoded = WearCompanionProtocol.encode(original)
        assertNotNull(encoded)

        val decoded = WearCompanionProtocol.decode(encoded)
        assertNotNull(decoded)
        assertEquals("https://todo.redpandaium.com", decoded.serverUrl)
        assertEquals("super_secret_jwt_token_value", decoded.bearerToken)
        assertEquals("ZmFrZS1lMmVlLWtleS1iNjQ=", decoded.e2eeKeyB64)
        assertEquals("u_watch", decoded.userId)

        val summary = WearCompanionProtocol.redactedSummary(decoded)
        assertFalse(summary.contains("super_secret_jwt_token_value"))
        assertFalse(summary.contains("ZmFrZS1lMmVlLWtleS1iNjQ="))
    }

    @Test
    fun encodeAndDecode_rejectInvalidUrlsBlankTokensAndUnsupportedVersions() {
        assertNull(
            WearCompanionProtocol.encode(
                WearCompanionAuthPayload(
                    serverUrl = "javascript:alert(1)",
                    authMode = AuthMode.PERSONAL_ACCESS_TOKEN,
                    bearerToken = "ot_valid"
                )
            )
        )
        assertNull(
            WearCompanionProtocol.encode(
                WearCompanionAuthPayload(
                    serverUrl = "https://todo.redpandaium.com",
                    authMode = AuthMode.PERSONAL_ACCESS_TOKEN,
                    bearerToken = "   "
                )
            )
        )
        assertNull(WearCompanionProtocol.decode(ByteArray(0)))
        assertNull(WearCompanionProtocol.decode("""{"version":99,"serverUrl":"https://todo.redpandaium.com","authMode":"CREDENTIALS","bearerToken":"abc"}""".encodeToByteArray()))
    }
}
