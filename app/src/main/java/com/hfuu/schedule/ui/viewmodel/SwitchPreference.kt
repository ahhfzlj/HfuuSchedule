package com.hfuu.schedule.ui.viewmodel

import kotlinx.coroutines.withTimeoutOrNull
import java.io.IOException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/** Render the newest intent immediately. An older write cannot clear a newer intent. */
internal class SwitchPreference(
    private val scope: CoroutineScope,
    source: Flow<Boolean>,
    initial: Boolean,
    private val save: suspend (Boolean) -> Unit,
    private val onError: () -> Unit
) {
    private class Change(val value: Boolean)
    private val pending = MutableStateFlow<Change?>(null)
    private val persisted = source.stateIn(scope, SharingStarted.Eagerly, initial)
    private val writes = Mutex()
    val value = combine(persisted, pending) { saved, change -> change?.value ?: saved }
        .stateIn(scope, SharingStarted.Eagerly, initial)

    fun set(next: Boolean) {
        val change = Change(next)
        pending.value = change
        scope.launch {
            writes.withLock {
                if (pending.value !== change) return@withLock
                try {
                    save(next)
                    // A simultaneous reset may supersede this write. Never block future input.
                    withTimeoutOrNull(2_000) { persisted.first { it == next } }
                } catch (_: IOException) {
                    if (pending.value === change) onError()
                } finally {
                    pending.compareAndSet(change, null)
                }
            }
        }
    }
}
