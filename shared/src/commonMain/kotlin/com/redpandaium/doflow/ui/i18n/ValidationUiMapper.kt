package com.redpandaium.doflow.ui.i18n

import com.redpandaium.doflow.domain.validation.ValidationError
import com.redpandaium.doflow.domain.validation.ValidationErrorCode
import com.redpandaium.doflow.resources.Res
import com.redpandaium.doflow.resources.err_invalid_date
import com.redpandaium.doflow.resources.err_invalid_email
import com.redpandaium.doflow.resources.err_invalid_parent_project
import com.redpandaium.doflow.resources.err_invalid_pomodoro
import com.redpandaium.doflow.resources.err_invalid_recurrence
import com.redpandaium.doflow.resources.err_invalid_url
import com.redpandaium.doflow.resources.err_password_blank
import com.redpandaium.doflow.resources.err_password_long
import com.redpandaium.doflow.resources.err_pat_blank
import com.redpandaium.doflow.resources.err_project_name_blank
import com.redpandaium.doflow.resources.err_subtask_title_blank
import com.redpandaium.doflow.resources.err_task_title_blank
import com.redpandaium.doflow.resources.err_task_title_long
import org.jetbrains.compose.resources.StringResource

fun ValidationError.toStringResource(): StringResource = when (code) {
    ValidationErrorCode.TASK_TITLE_BLANK -> Res.string.err_task_title_blank
    ValidationErrorCode.TASK_TITLE_TOO_LONG -> Res.string.err_task_title_long
    ValidationErrorCode.SUBTASK_TITLE_BLANK,
    ValidationErrorCode.SUBTASK_TITLE_TOO_LONG -> Res.string.err_subtask_title_blank
    ValidationErrorCode.PROJECT_NAME_BLANK,
    ValidationErrorCode.PROJECT_NAME_TOO_LONG,
    ValidationErrorCode.LABEL_NAME_BLANK,
    ValidationErrorCode.LABEL_NAME_TOO_LONG,
    ValidationErrorCode.INVALID_HEX_COLOR -> Res.string.err_project_name_blank
    ValidationErrorCode.INVALID_SERVER_URL -> Res.string.err_invalid_url
    ValidationErrorCode.INVALID_EMAIL_OR_USERNAME -> Res.string.err_invalid_email
    ValidationErrorCode.PASSWORD_BLANK -> Res.string.err_password_blank
    ValidationErrorCode.PASSWORD_TOO_LONG -> Res.string.err_password_long
    ValidationErrorCode.PAT_BLANK -> Res.string.err_pat_blank
    ValidationErrorCode.INVALID_DATE_FORMAT,
    ValidationErrorCode.INVALID_TIME_FORMAT -> Res.string.err_invalid_date
    ValidationErrorCode.INVALID_RECURRENCE_RULE -> Res.string.err_invalid_recurrence
    ValidationErrorCode.INVALID_POMODORO_VALUE,
    ValidationErrorCode.INVALID_ESTIMATE_MINUTES,
    ValidationErrorCode.INVALID_PRIORITY,
    ValidationErrorCode.INVALID_SYNC_INTERVAL -> Res.string.err_invalid_pomodoro
    ValidationErrorCode.SECTION_NAME_BLANK,
    ValidationErrorCode.SECTION_NAME_TOO_LONG,
    ValidationErrorCode.VIEW_NAME_BLANK -> Res.string.err_project_name_blank
    ValidationErrorCode.COMMENT_BODY_BLANK,
    ValidationErrorCode.COMMENT_BODY_TOO_LONG -> Res.string.err_task_title_blank
    ValidationErrorCode.INVALID_ATTACHMENT_LINK -> Res.string.err_invalid_url
    ValidationErrorCode.INVALID_PARENT_PROJECT -> Res.string.err_invalid_parent_project
}
