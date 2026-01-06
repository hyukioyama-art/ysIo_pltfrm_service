package com.example.myapplication

import kotlinx.coroutines.DelicateCoroutinesApi
import kotlinx.coroutines.ExecutorCoroutineDispatcher
import kotlinx.coroutines.newFixedThreadPoolContext
import kotlinx.coroutines.newSingleThreadContext
import org.junit.After
import org.junit.Assert.assertNotNull
import org.junit.Test

class WebtypeUnitTest {

    private lateinit var threadContext: ExecutorCoroutineDispatcher

    @OptIn(DelicateCoroutinesApi::class)
    @Test
    fun testSingleThreadContext() {
        // Creates a context with a single thread
        threadContext = newSingleThreadContext("TestThread")

        // Verification (This was missing in your original file)
        assertNotNull("Thread context should be initialized", threadContext)
        println("Single thread context created: $threadContext")
    }

    @OptIn(DelicateCoroutinesApi::class)
    @Test
    fun testFixedThreadPoolContext() {
        // Creates a context with a pool of 4 threads
        threadContext = newFixedThreadPoolContext(4, "TestPool")

        // Verification
        assertNotNull("Thread pool should be initialized", threadContext)
        println("Thread pool created: $threadContext")
    }

    @After
    fun tearDown() {
        // Safe cleanup to prevent memory leaks
        if (::threadContext.isInitialized) {
            threadContext.close()
        }
    }
}