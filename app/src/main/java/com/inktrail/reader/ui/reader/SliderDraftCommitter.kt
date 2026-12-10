package com.inktrail.reader.ui.reader

/**
 * Coordinates local UI preview vs final commit for slider/drag preference controls.
 *
 * - During drag (`onDragChange`), updates local [draft] without triggering persistence or reflow.
 * - On drag end (`onDragEnd`), invokes [commit] at most once and only if the final value differs
 *   from the latest persisted [externalValue].
 * - On external DataStore update (`onExternalUpdate`), clears stale [draft] so local preview
 *   never overwrites a newer external configuration.
 */
internal class SliderDraftCommitter<T>(initialValue: T) {
    var externalValue: T = initialValue
        private set

    var draft: T? = null
        private set

    val displayValue: T
        get() = draft ?: externalValue

    fun onExternalUpdate(latest: T) {
        if (latest != externalValue) {
            externalValue = latest
            draft = null
        } else if (draft == latest) {
            draft = null
        }
    }

    fun onDragChange(next: T) {
        draft = next
    }

    fun onDragCancel() {
        draft = null
    }

    fun onDragEnd(commit: (T) -> Unit) {
        val pending = draft ?: return
        if (pending != externalValue) {
            commit(pending)
        } else {
            draft = null
        }
    }
}
