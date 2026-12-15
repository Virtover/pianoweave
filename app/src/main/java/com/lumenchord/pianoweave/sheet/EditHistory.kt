package com.lumenchord.pianoweave.sheet

/**
 * Undo and redo of a song's chart edits for the app's run: each step is the state before and after one edit (a
 * rename, a chord change, a reset), at most [limit] of them, the oldest dropped first. A new edit clears what could be
 * redone. Undoing or redoing gives the state to keep again; the caller keeps it as a new edit (made now), so it syncs
 * as one and wins over what it replaces on every device. Nothing here is stored: it can never damage what is.
 */
class EditHistory<T>(private val limit: Int = LIMIT) {
    private class Step<T>(val before: T, val after: T)

    private val done = ArrayDeque<Step<T>>()
    private val undone = ArrayDeque<Step<T>>()

    val canUndo get() = done.isNotEmpty()
    val canRedo get() = undone.isNotEmpty()

    /** An edit made: from [before] to [after]. */
    fun record(before: T, after: T) {
        if (before == after) return
        done.addLast(Step(before, after))
        while (done.size > limit) done.removeFirst()
        undone.clear()
    }

    /** The state before the last edit, to keep again; null when there is nothing to undo. */
    fun undo(): T? {
        val step = done.removeLastOrNull() ?: return null
        undone.addLast(step)
        return step.before
    }

    /** The state after the last edit undone, to keep again; null when there is nothing to redo. */
    fun redo(): T? {
        val step = undone.removeLastOrNull() ?: return null
        done.addLast(step)
        return step.after
    }

    companion object {
        const val LIMIT = 200
    }
}
