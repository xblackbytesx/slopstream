package com.xblackbytesx.slopstream.data

import kotlinx.coroutines.CancellationException

/** `runCatching` for suspending work: a cancelled coroutine stays cancelled instead of failing. */
internal inline fun <T> attempt(block: () -> T): Result<T> = try {
    Result.success(block())
} catch (e: CancellationException) {
    throw e
} catch (e: Exception) {
    Result.failure(e)
}
