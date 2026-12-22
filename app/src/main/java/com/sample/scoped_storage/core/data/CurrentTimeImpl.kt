package com.sample.scoped_storage.core.data

import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class CurrentTimeImpl : CurrentTime {

    override val currentTimeString: String
        get() {
            val dateFormatter = SimpleDateFormat(FILE_DATE_PATTERN, Locale.getDefault())
            val date = Date(System.currentTimeMillis())
            return dateFormatter.format(date)
        }
}
