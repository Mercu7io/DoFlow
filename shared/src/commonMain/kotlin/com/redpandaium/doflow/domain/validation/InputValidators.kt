package com.redpandaium.doflow.domain.validation

import com.redpandaium.doflow.domain.model.PomodoroConfig
import com.redpandaium.doflow.domain.recurrence.RecurrenceEngine
import com.redpandaium.doflow.util.DateHelpers

data class ValidatedTaskInput(
    val title: String,
    val description: String,
    val projectId: String?,
    val priority: Int,
    val isImportant: Boolean,
    val isMyDay: Boolean,
    val dueDate: String?,
    val dueTime: String?,
    val dueTz: String?,
    val reminderAt: Long?,
    val recurrence: String?,
    val estimateMinutes: Int?
)

data class ValidatedSubtaskInput(
    val taskId: String,
    val title: String
)

data class ValidatedProjectInput(
    val name: String,
    val colorHex: String,
    val iconName: String
)

data class ValidatedLabelInput(
    val name: String,
    val colorHex: String
)

data class ValidatedCredentialsAuth(
    val serverUrl: String,
    val emailOrUsername: String,
    val password: String
)

data class ValidatedPatAuth(
    val serverUrl: String,
    val token: String
)

data class ValidatedSectionInput(
    val projectId: String,
    val name: String
)

data class ValidatedSavedViewInput(
    val name: String,
    val query: String,
    val colorHex: String,
    val iconName: String?,
    val pinned: Boolean
)

data class ValidatedCommentInput(
    val taskId: String,
    val body: String,
    val parentId: String?
)

data class ValidatedAttachmentLinkInput(
    val taskId: String,
    val name: String,
    val url: String
)

object InputValidators {
    private val HEX_COLOR_REGEX = Regex("^#[0-9A-Fa-f]{6}$")
    private val HTTP_URL_REGEX = Regex("^https?://[A-Za-z0-9.\\-:\\[\\]]+(?::\\d{1,5})?(?:/.*)?$")

    fun validateTask(
        title: String,
        description: String = "",
        projectId: String? = null,
        priority: Int = 4,
        isImportant: Boolean = false,
        isMyDay: Boolean = false,
        dueDate: String? = null,
        dueTime: String? = null,
        dueTz: String? = null,
        reminderAt: Long? = null,
        recurrence: String? = null,
        estimateMinutes: Int? = null
    ): ValidationResult<ValidatedTaskInput> {
        val errors = mutableListOf<ValidationError>()
        val cleanTitle = title.trim()
        if (cleanTitle.isEmpty()) {
            errors += ValidationError("title", ValidationErrorCode.TASK_TITLE_BLANK)
        } else if (cleanTitle.length > 500) {
            errors += ValidationError("title", ValidationErrorCode.TASK_TITLE_TOO_LONG)
        }

        if (priority !in 1..4) {
            errors += ValidationError("priority", ValidationErrorCode.INVALID_PRIORITY)
        }

        val cleanDueDate = dueDate?.trim()?.takeIf { it.isNotEmpty() }
        if (cleanDueDate != null && DateHelpers.parseIsoDateOrNull(cleanDueDate) == null) {
            errors += ValidationError("dueDate", ValidationErrorCode.INVALID_DATE_FORMAT)
        }

        val cleanDueTime = dueTime?.trim()?.takeIf { it.isNotEmpty() }
        if (cleanDueTime != null && !DateHelpers.isValidTimeHHmm(cleanDueTime)) {
            errors += ValidationError("dueTime", ValidationErrorCode.INVALID_TIME_FORMAT)
        }

        val cleanRecurrence = recurrence?.trim()?.takeIf { it.isNotEmpty() }
        if (cleanRecurrence != null && !RecurrenceEngine.isValidRule(cleanRecurrence)) {
            errors += ValidationError("recurrence", ValidationErrorCode.INVALID_RECURRENCE_RULE)
        }

        if (estimateMinutes != null && estimateMinutes !in 1..10080) {
            errors += ValidationError("estimateMinutes", ValidationErrorCode.INVALID_ESTIMATE_MINUTES)
        }

        if (errors.isNotEmpty()) return ValidationResult.Invalid(errors)

        return ValidationResult.Valid(
            ValidatedTaskInput(
                title = cleanTitle,
                description = description.trimEnd(),
                projectId = projectId?.trim()?.takeIf { it.isNotEmpty() },
                priority = if (isImportant && priority > 2) 2 else priority,
                isImportant = isImportant || priority <= 2,
                isMyDay = isMyDay,
                dueDate = cleanDueDate,
                dueTime = if (cleanDueDate != null) cleanDueTime else null,
                dueTz = if (cleanDueDate != null && cleanDueTime != null) dueTz?.trim()?.takeIf { it.isNotEmpty() } else null,
                reminderAt = reminderAt,
                recurrence = cleanRecurrence?.let { RecurrenceEngine.canonicalize(it) },
                estimateMinutes = estimateMinutes
            )
        )
    }

    fun validateSubtask(taskId: String, title: String): ValidationResult<ValidatedSubtaskInput> {
        val errors = mutableListOf<ValidationError>()
        val cleanTitle = title.trim()
        if (cleanTitle.isEmpty()) {
            errors += ValidationError("title", ValidationErrorCode.SUBTASK_TITLE_BLANK)
        } else if (cleanTitle.length > 300) {
            errors += ValidationError("title", ValidationErrorCode.SUBTASK_TITLE_TOO_LONG)
        }
        return if (errors.isNotEmpty()) {
            ValidationResult.Invalid(errors)
        } else {
            ValidationResult.Valid(ValidatedSubtaskInput(taskId = taskId.trim(), title = cleanTitle))
        }
    }

    fun validateProject(
        name: String,
        colorHex: String = "#2564CF",
        iconName: String = "list"
    ): ValidationResult<ValidatedProjectInput> {
        val errors = mutableListOf<ValidationError>()
        val cleanName = name.trim()
        if (cleanName.isEmpty()) {
            errors += ValidationError("name", ValidationErrorCode.PROJECT_NAME_BLANK)
        } else if (cleanName.length > 120) {
            errors += ValidationError("name", ValidationErrorCode.PROJECT_NAME_TOO_LONG)
        }
        val cleanColor = colorHex.trim()
        if (!HEX_COLOR_REGEX.matches(cleanColor)) {
            errors += ValidationError("colorHex", ValidationErrorCode.INVALID_HEX_COLOR)
        }
        return if (errors.isNotEmpty()) {
            ValidationResult.Invalid(errors)
        } else {
            ValidationResult.Valid(
                ValidatedProjectInput(
                    name = cleanName,
                    colorHex = cleanColor.uppercase(),
                    iconName = iconName.trim().ifEmpty { "list" }
                )
            )
        }
    }

    fun validateLabel(name: String, colorHex: String = "#64748B"): ValidationResult<ValidatedLabelInput> {
        val errors = mutableListOf<ValidationError>()
        val cleanName = name.trim()
        if (cleanName.isEmpty()) {
            errors += ValidationError("name", ValidationErrorCode.LABEL_NAME_BLANK)
        } else if (cleanName.length > 64) {
            errors += ValidationError("name", ValidationErrorCode.LABEL_NAME_TOO_LONG)
        }
        val cleanColor = colorHex.trim()
        if (!HEX_COLOR_REGEX.matches(cleanColor)) {
            errors += ValidationError("colorHex", ValidationErrorCode.INVALID_HEX_COLOR)
        }
        return if (errors.isNotEmpty()) {
            ValidationResult.Invalid(errors)
        } else {
            ValidationResult.Valid(ValidatedLabelInput(name = cleanName, colorHex = cleanColor.uppercase()))
        }
    }

    fun normalizeServerUrl(rawUrl: String): String {
        val trimmed = rawUrl.trim().trimEnd('/')
        if (trimmed.isEmpty()) return ""
        val withScheme = if (trimmed.contains("://")) trimmed else "https://$trimmed"
        return if (withScheme.endsWith("/api/v1", ignoreCase = true)) {
            withScheme.dropLast("/api/v1".length).trimEnd('/')
        } else {
            withScheme
        }
    }

    fun validateCredentialsAuth(
        serverUrl: String,
        emailOrUsername: String,
        password: String
    ): ValidationResult<ValidatedCredentialsAuth> {
        val errors = mutableListOf<ValidationError>()
        val cleanUrl = normalizeServerUrl(serverUrl)
        if (!HTTP_URL_REGEX.matches(cleanUrl)) {
            errors += ValidationError("serverUrl", ValidationErrorCode.INVALID_SERVER_URL)
        }
        val cleanUser = emailOrUsername.trim()
        if (cleanUser.length < 2) {
            errors += ValidationError("email", ValidationErrorCode.INVALID_EMAIL_OR_USERNAME)
        }
        if (password.isBlank()) {
            errors += ValidationError("password", ValidationErrorCode.PASSWORD_BLANK)
        } else if (password.encodeToByteArray().size > 1024) {
            // OpenTodo server explicitly rejects passwords > 1024 bytes
            errors += ValidationError("password", ValidationErrorCode.PASSWORD_TOO_LONG)
        }
        return if (errors.isNotEmpty()) {
            ValidationResult.Invalid(errors)
        } else {
            ValidationResult.Valid(ValidatedCredentialsAuth(cleanUrl, cleanUser, password))
        }
    }

    fun validatePatAuth(serverUrl: String, token: String): ValidationResult<ValidatedPatAuth> {
        val errors = mutableListOf<ValidationError>()
        val cleanUrl = normalizeServerUrl(serverUrl)
        if (!HTTP_URL_REGEX.matches(cleanUrl)) {
            errors += ValidationError("serverUrl", ValidationErrorCode.INVALID_SERVER_URL)
        }
        val cleanToken = token.trim()
        if (cleanToken.isEmpty()) {
            errors += ValidationError("token", ValidationErrorCode.PAT_BLANK)
        }
        return if (errors.isNotEmpty()) {
            ValidationResult.Invalid(errors)
        } else {
            ValidationResult.Valid(ValidatedPatAuth(cleanUrl, cleanToken))
        }
    }

    fun validatePomodoroConfig(config: PomodoroConfig): ValidationResult<PomodoroConfig> {
        val errors = mutableListOf<ValidationError>()
        if (config.workMinutes !in 1..180) {
            errors += ValidationError("workMinutes", ValidationErrorCode.INVALID_POMODORO_VALUE)
        }
        if (config.shortBreakMinutes !in 1..60) {
            errors += ValidationError("shortBreakMinutes", ValidationErrorCode.INVALID_POMODORO_VALUE)
        }
        if (config.longBreakMinutes !in 1..90) {
            errors += ValidationError("longBreakMinutes", ValidationErrorCode.INVALID_POMODORO_VALUE)
        }
        if (config.longBreakInterval !in 1..12) {
            errors += ValidationError("longBreakInterval", ValidationErrorCode.INVALID_POMODORO_VALUE)
        }
        return if (errors.isNotEmpty()) {
            ValidationResult.Invalid(errors)
        } else {
            ValidationResult.Valid(config)
        }
    }

    fun validateSyncIntervalMinutes(minutes: Int): ValidationResult<Int> {
        return if (minutes in 1..1440) {
            ValidationResult.Valid(minutes)
        } else {
            ValidationResult.Invalid(listOf(ValidationError("periodicSyncIntervalMinutes", ValidationErrorCode.INVALID_SYNC_INTERVAL)))
        }
    }

    fun validateSection(projectId: String, name: String): ValidationResult<ValidatedSectionInput> {
        val errors = mutableListOf<ValidationError>()
        val cleanName = name.trim()
        if (cleanName.isEmpty()) {
            errors += ValidationError("name", ValidationErrorCode.SECTION_NAME_BLANK)
        } else if (cleanName.length > 120) {
            errors += ValidationError("name", ValidationErrorCode.SECTION_NAME_TOO_LONG)
        }
        return if (errors.isNotEmpty()) {
            ValidationResult.Invalid(errors)
        } else {
            ValidationResult.Valid(ValidatedSectionInput(projectId = projectId.trim(), name = cleanName))
        }
    }

    fun validateSavedView(
        name: String,
        query: String,
        colorHex: String = "#2564CF",
        iconName: String? = null,
        pinned: Boolean = true
    ): ValidationResult<ValidatedSavedViewInput> {
        val errors = mutableListOf<ValidationError>()
        val cleanName = name.trim()
        if (cleanName.isEmpty()) {
            errors += ValidationError("name", ValidationErrorCode.VIEW_NAME_BLANK)
        }
        val cleanColor = colorHex.trim().ifEmpty { "#2564CF" }
        if (!HEX_COLOR_REGEX.matches(cleanColor)) {
            errors += ValidationError("colorHex", ValidationErrorCode.INVALID_HEX_COLOR)
        }
        return if (errors.isNotEmpty()) {
            ValidationResult.Invalid(errors)
        } else {
            ValidationResult.Valid(
                ValidatedSavedViewInput(
                    name = cleanName,
                    query = query.trim(),
                    colorHex = cleanColor.uppercase(),
                    iconName = iconName?.trim()?.takeIf { it.isNotEmpty() },
                    pinned = pinned
                )
            )
        }
    }

    fun validateComment(taskId: String, body: String, parentId: String? = null): ValidationResult<ValidatedCommentInput> {
        val errors = mutableListOf<ValidationError>()
        val cleanBody = body.trim()
        if (cleanBody.isEmpty()) {
            errors += ValidationError("body", ValidationErrorCode.COMMENT_BODY_BLANK)
        } else if (cleanBody.length > 4000) {
            errors += ValidationError("body", ValidationErrorCode.COMMENT_BODY_TOO_LONG)
        }
        return if (errors.isNotEmpty()) {
            ValidationResult.Invalid(errors)
        } else {
            ValidationResult.Valid(
                ValidatedCommentInput(
                    taskId = taskId.trim(),
                    body = cleanBody,
                    parentId = parentId?.trim()?.takeIf { it.isNotEmpty() }
                )
            )
        }
    }

    fun validateAttachmentLink(taskId: String, name: String, url: String): ValidationResult<ValidatedAttachmentLinkInput> {
        val errors = mutableListOf<ValidationError>()
        val cleanUrl = url.trim()
        if (!HTTP_URL_REGEX.matches(cleanUrl)) {
            errors += ValidationError("url", ValidationErrorCode.INVALID_ATTACHMENT_LINK)
        }
        val cleanName = name.trim().ifEmpty { cleanUrl.substringAfterLast('/').ifBlank { cleanUrl } }
        return if (errors.isNotEmpty()) {
            ValidationResult.Invalid(errors)
        } else {
            ValidationResult.Valid(
                ValidatedAttachmentLinkInput(
                    taskId = taskId.trim(),
                    name = cleanName.take(200),
                    url = cleanUrl
                )
            )
        }
    }
}
