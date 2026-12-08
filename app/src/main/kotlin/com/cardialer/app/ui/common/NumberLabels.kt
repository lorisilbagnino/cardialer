package com.cardialer.app.ui.common

import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import com.cardialer.app.R
import com.cardialer.core.model.PhoneNumber
import com.cardialer.core.model.PhoneNumberType

@Composable
fun numberTypeLabel(number: PhoneNumber): String =
    number.label?.takeIf { it.isNotBlank() } ?: stringResource(
        when (number.type) {
            PhoneNumberType.MOBILE -> R.string.type_mobile
            PhoneNumberType.HOME -> R.string.type_home
            PhoneNumberType.WORK -> R.string.type_work
            PhoneNumberType.MAIN -> R.string.type_main
            PhoneNumberType.OTHER -> R.string.type_other
        },
    )
