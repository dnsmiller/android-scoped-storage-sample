package com.sample.scoped_storage.core.utils

import com.arkivanov.essenty.lifecycle.LifecycleOwner
import com.arkivanov.essenty.lifecycle.LifecycleRegistry
import com.arkivanov.essenty.lifecycle.destroy
import com.arkivanov.essenty.lifecycle.resume
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class ComponentCoroutineScopeTest {
    private val owner = object : LifecycleOwner {
        override val lifecycle = LifecycleRegistry()
    }

    @Before
    fun setUp() {
        Dispatchers.setMain(StandardTestDispatcher())
        owner.lifecycle.resume()
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    @Test
    fun destroyingComponentCancelsPendingWorkBeforeItCanPublish() = runTest {
        var started = false
        var published = false
        val job = owner.componentCoroutineScope().launch {
            started = true
            delay(1_000)
            published = true
        }
        runCurrent()
        assertTrue(started)
        owner.lifecycle.destroy()
        advanceUntilIdle()
        assertTrue(job.isCancelled)
        assertFalse(published)
    }

    @Test
    fun destroyedComponentCannotStartNewWork() = runTest {
        owner.lifecycle.destroy()
        val scope = owner.componentCoroutineScope()
        assertFalse(scope.isActive)
        assertTrue(scope.launch { error("Unexpected work") }.isCancelled)
    }
}
