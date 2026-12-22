package com.sample.scoped_storage.core.utils

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.runTest
import org.junit.Test
import java.io.IOException
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertSame
import kotlin.test.assertTrue

class StorageOperationsTest {
    @Test
    fun storageFailuresKeepTheirOriginalCause() = runTest {
        for (failure in listOf(
            IOException(),
            SecurityException(),
            UnsupportedOperationException()
        )) {
            val result = storageResult<Unit> { throw failure }
            assertSame(failure, result.exceptionOrNull())
        }
    }

    @Test
    fun cancellationAndUnexpectedErrorsPropagate() = runTest {
        assertFailsWith<CancellationException> { storageResult<Unit> { throw CancellationException() } }
        assertFailsWith<AssertionError> { storageResult<Unit> { throw AssertionError() } }
        assertFailsWith<NullPointerException> { storageResult<Unit> { throw NullPointerException() } }
    }

    @Test
    fun cancelledOperationCannotPublishALateResult() = runTest {
        var published = false
        val job = launch {
            storageResult { cancel() }.onSuccess { published = true }
        }
        job.join()
        assertTrue(job.isCancelled)
        assertFalse(published)
    }

    @Test
    fun rollbackFailureDoesNotReplaceCancellation() {
        val cancellation = CancellationException()
        val cleanup = IOException()
        val failure = assertFailsWith<CancellationException> {
            writeWithRollback(rollback = { throw cleanup }) { throw cancellation }
        }
        assertSame(cancellation, failure)
        assertSame(cleanup, failure.suppressed.single())
    }
}
