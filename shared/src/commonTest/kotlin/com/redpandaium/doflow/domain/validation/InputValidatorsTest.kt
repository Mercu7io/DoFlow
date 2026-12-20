package com.redpandaium.doflow.domain.validation

import com.redpandaium.doflow.domain.model.PomodoroConfig
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertTrue

class InputValidatorsTest {

    @Test
    fun validateTask_acceptsValidTaskAndNormalizesFlags() {
        val result = InputValidators.validateTask(
            title = "  Buy oat milk  ",
            description = "Two cartons",
            priority = 2,
            isImportant = false,
            dueDate = "2026-12-10",
            dueTime = "09:30",
            recurrence = "Every Weekday",
            estimateMinutes = 25
        )
        val valid = assertIs<ValidationResult.Valid<ValidatedTaskInput>>(result)
        assertEquals("Buy oat milk", valid.value.title)
        assertTrue(valid.value.isImportant)
        assertEquals("every weekday", valid.value.recurrence)
    }

    @Test
    fun validateTask_rejectsBlankTitleAndInvalidDateOrRecurrence() {
        val blankRes = InputValidators.validateTask(title = "   ")
        val blankErr = assertIs<ValidationResult.Invalid>(blankRes)
        assertEquals(ValidationErrorCode.TASK_TITLE_BLANK, blankErr.errors.first().code)

        val badDateRes = InputValidators.validateTask(
            title = "Valid title",
            dueDate = "2026-02-30",
            dueTime = "25:99",
            recurrence = "forever"
        )
        val badErr = assertIs<ValidationResult.Invalid>(badDateRes)
        val codes = badErr.errors.map { it.code }
        assertTrue(ValidationErrorCode.INVALID_DATE_FORMAT in codes)
        assertTrue(ValidationErrorCode.INVALID_TIME_FORMAT in codes)
        assertTrue(ValidationErrorCode.INVALID_RECURRENCE_RULE in codes)
    }

    @Test
    fun validateProject_validatesNameAndHexColor() {
        val ok = assertIs<ValidationResult.Valid<ValidatedProjectInput>>(
            InputValidators.validateProject(name = " Groceries ", colorHex = "#3b82f6", iconName = "cart")
        )
        assertEquals("Groceries", ok.value.name)
        assertEquals("#3B82F6", ok.value.colorHex)

        val bad = assertIs<ValidationResult.Invalid>(
            InputValidators.validateProject(name = "", colorHex = "blue")
        )
        val codes = bad.errors.map { it.code }
        assertTrue(ValidationErrorCode.PROJECT_NAME_BLANK in codes)
        assertTrue(ValidationErrorCode.INVALID_HEX_COLOR in codes)
    }

    @Test
    fun validateAuth_normalizesServerUrlAndEnforcesPasswordByteLimit() {
        val ok = assertIs<ValidationResult.Valid<ValidatedCredentialsAuth>>(
            InputValidators.validateCredentialsAuth(
                serverUrl = "https://todo.example.com/api/v1/",
                emailOrUsername = "ada@example.com",
                password = "secret-password"
            )
        )
        assertEquals("https://todo.example.com", ok.value.serverUrl)

        val autoHttps = assertIs<ValidationResult.Valid<ValidatedCredentialsAuth>>(
            InputValidators.validateCredentialsAuth(
                serverUrl = "  todo.redpandaium.com/api/v1/  ",
                emailOrUsername = "ada@example.com",
                password = "secret-password"
            )
        )
        assertEquals("https://todo.redpandaium.com", autoHttps.value.serverUrl)

        val explicitHttp = assertIs<ValidationResult.Valid<ValidatedPatAuth>>(
            InputValidators.validatePatAuth(
                serverUrl = "http://192.168.1.50:8080/",
                token = "pat_123"
            )
        )
        assertEquals("http://192.168.1.50:8080", explicitHttp.value.serverUrl)

        assertEquals("", InputValidators.normalizeServerUrl("   "))
        assertEquals("https://todo.example.com:8443", InputValidators.normalizeServerUrl("todo.example.com:8443/"))

        val oversizedPassword = "a".repeat(1025)
        val bad = assertIs<ValidationResult.Invalid>(
            InputValidators.validateCredentialsAuth("ftp://bad.url", "x", oversizedPassword)
        )
        val codes = bad.errors.map { it.code }
        assertTrue(ValidationErrorCode.INVALID_SERVER_URL in codes)
        assertTrue(ValidationErrorCode.INVALID_EMAIL_OR_USERNAME in codes)
        assertTrue(ValidationErrorCode.PASSWORD_TOO_LONG in codes)

        val blankUrl = assertIs<ValidationResult.Invalid>(
            InputValidators.validatePatAuth("", "pat_123")
        )
        assertTrue(blankUrl.errors.any { it.code == ValidationErrorCode.INVALID_SERVER_URL })
    }

    @Test
    fun validatePomodoroConfig_rejectsOutOfBoundsIntervals() {
        val ok = InputValidators.validatePomodoroConfig(PomodoroConfig(25, 5, 15, 4))
        assertIs<ValidationResult.Valid<PomodoroConfig>>(ok)

        val bad = InputValidators.validatePomodoroConfig(PomodoroConfig(0, 90, 15, 0))
        assertIs<ValidationResult.Invalid>(bad)
    }
}
