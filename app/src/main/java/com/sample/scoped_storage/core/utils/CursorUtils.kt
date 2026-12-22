package com.sample.scoped_storage.core.utils

import android.database.Cursor

fun Cursor.stringOrNull(index: Int): String? =
    if (index < 0 || isNull(index)) null else getString(index)

fun Cursor.longOrNull(index: Int): Long? =
    if (index < 0 || isNull(index)) null else getLong(index)

fun Cursor.getNullableStringFromColumn(column: String): String? =
    stringOrNull(getColumnIndex(column))

fun Cursor.getNullableLongFromColumn(column: String): Long? =
    longOrNull(getColumnIndex(column))
