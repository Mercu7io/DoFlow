package com.redpandaium.doflow.domain.validation

enum class ValidationErrorCode {
    TASK_TITLE_BLANK,
    TASK_TITLE_TOO_LONG,
    SUBTASK_TITLE_BLANK,
    SUBTASK_TITLE_TOO_LONG,
    PROJECT_NAME_BLANK,
    PROJECT_NAME_TOO_LONG,
    LABEL_NAME_BLANK,
    LABEL_NAME_TOO_LONG,
    INVALID_HEX_COLOR,
    INVALID_PRIORITY,
    INVALID_DATE_FORMAT,
    INVALID_TIME_FORMAT,
    INVALID_RECURRENCE_RULE,
    INVALID_ESTIMATE_MINUTES,
    INVALID_SERVER_URL,
    INVALID_EMAIL_OR_USERNAME,
    PASSWORD_BLANK,
    PASSWORD_TOO_LONG,
    PAT_BLANK,
    INVALID_POMODORO_VALUE,
    INVALID_SYNC_INTERVAL,
    SECTION_NAME_BLANK,
    SECTION_NAME_TOO_LONG,
    VIEW_NAME_BLANK,
    COMMENT_BODY_BLANK,
    COMMENT_BODY_TOO_LONG,
    INVALID_ATTACHMENT_LINK,
    INVALID_PARENT_PROJECT
}

data class ValidationError(
    val field: String,
    val code: ValidationErrorCode
)

sealed interface ValidationResult<out T> {
    data class Valid<T>(val value: T) : ValidationResult<T>
    data class Invalid(val errors: List<ValidationError>) : ValidationResult<Nothing>
}
