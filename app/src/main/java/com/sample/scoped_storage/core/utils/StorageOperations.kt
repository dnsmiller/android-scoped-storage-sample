package com.sample.scoped_storage.core.utils

import android.database.SQLException
import android.os.OperationCanceledException
import android.os.RemoteException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import java.io.IOException

// Only failures expected at the file system or content provider boundary belong in the UI.
internal suspend fun <T> storageResult(action: suspend () -> T): Result<T> {
    val result = runCatching { action() }.onFailure { error ->
        when (error) {
            is CancellationException -> throw error
            is IOException, is SecurityException, is RemoteException, is SQLException,
            is IllegalArgumentException, is IllegalStateException, is UnsupportedOperationException,
            is OperationCanceledException -> Unit

            else -> throw error
        }
    }
    currentCoroutineContext().ensureActive()
    return result
}

// Roll back even on cancellation, preserving the original failure if cleanup also fails.
internal inline fun writeWithRollback(rollback: () -> Unit, write: () -> Unit) {
    runCatching(write).onFailure { failure ->
        runCatching(rollback).exceptionOrNull()?.let(failure::addSuppressed)
    }.getOrThrow()
}
