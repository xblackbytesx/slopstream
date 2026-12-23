package com.xblackbytesx.slopstream.data

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.io.File

/**
 * A short list kept in memory and in one private file. The file is read before it is ever
 * written, writes happen one at a time with the newest list, and each replaces the file whole
 * (a temporary file, then a rename), so a crash leaves the last good copy.
 *
 * @param merge joins what was added while the file was read (first) with what was in it.
 */
internal class SavedList<T>(
    private val file: File,
    private val scope: CoroutineScope,
    private val decode: (String) -> List<T>,
    private val encode: (List<T>) -> String,
    merge: (added: List<T>, saved: List<T>) -> List<T>,
) {
    private val _items = MutableStateFlow<List<T>>(emptyList())
    val items: StateFlow<List<T>> = _items.asStateFlow()
    private val writes = Mutex()

    private val loaded = scope.launch {
        // Missing on the first run; an unreadable one starts empty.
        val saved = runCatching { decode(file.readText()) }.getOrDefault(emptyList())
        _items.update { merge(it, saved) }
    }

    fun update(change: (List<T>) -> List<T>) {
        _items.update(change)
        scope.launch {
            loaded.join()
            writes.withLock {
                runCatching {
                    val tmp = File(file.path + ".tmp")
                    tmp.writeText(encode(_items.value))
                    tmp.renameTo(file)
                }
            }
        }
    }
}
