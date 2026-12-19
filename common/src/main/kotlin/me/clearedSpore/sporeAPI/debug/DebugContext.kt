package me.clearedSpore.sporeAPI.debug

import kotlinx.coroutines.asContextElement
import kotlinx.coroutines.withContext
import java.util.Collections
import java.util.WeakHashMap

// Copyright (c) 2025-2026 ClearedSpore
// Licensed under the MIT License. See LICENSE file in the project root for details.

object DebugContext {

    private const val MAX_DEPTH = 16

    private val trail: ThreadLocal<List<String>> = ThreadLocal.withInitial { emptyList() }

    /**
     * The trail each escaping error was thrown inside. Callers report errors after the frame has closed and the
     * trail has been restored, so [current] alone would name the frame around the failure, not the failure.
     */
    private val failures: MutableMap<Throwable, List<String>> = Collections.synchronizedMap(WeakHashMap())

    fun current(): List<String> = trail.get()

    /** The trail [error] escaped from, or null if it was never thrown out of an [inside] frame. */
    fun trailOf(error: Throwable): List<String>? = failures[error]

    fun <T> inside(operation: String, block: () -> T): T {
        val previous = trail.get()
        val extended = extend(previous, operation)
        trail.set(extended)

        try {
            return block()
        } catch (error: Throwable) {
            remember(error, extended)
            throw error
        } finally {
            trail.set(previous)
        }
    }

    suspend fun <T> insideSuspending(operation: String, block: suspend () -> T): T {
        val extended = extend(current(), operation)

        return withContext(trail.asContextElement(extended)) {
            try {
                block()
            } catch (error: Throwable) {
                remember(error, current())
                throw error
            }
        }
    }

    /** The innermost frame wins: outer frames see the error after it was already recorded. */
    private fun remember(error: Throwable, at: List<String>) {
        var cause: Throwable? = error
        var depth = 0
        while (cause != null && depth++ < MAX_DEPTH) {
            failures.putIfAbsent(cause, at)
            cause = cause.cause?.takeIf { it !== cause }
        }
    }

    private fun extend(trail: List<String>, operation: String): List<String> =
        if (trail.lastOrNull() == operation) trail else (trail + operation).takeLast(MAX_DEPTH)
}
