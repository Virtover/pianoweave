package com.lumenchord.pianoweave.sheet

/**
 * Undo and redo of a song's chart edits for the app's run: each step is the state before and after one edit (a
 * rename, a chord change, a reset), at most [limit] of them, the oldest dropped first. A new edit clears what could be
 * redone. Undoing or redoing gives the state to keep again; the caller keeps it as a new edit (made now), so it syncs
 * as one and wins over what it replaces on every device. Nothing here is stored: it can never damage what is.
 */
class EditHistory<T>(private val limit: Int = LIMIT) {
    private class Step<T>(val before: T, val after: T, val id: Long)

    private val done = ArrayDeque<Step<T>>()
    private val undone = ArrayDeque<Step<T>>()

    private var made = 0L

    val canUndo get() = done.isNotEmpty()
    val canRedo get() = undone.isNotEmpty()
    /** The edit [undo] would take back, by a number no other edit of this run has; 0 for none. */
    val last: Long get() = done.lastOrNull()?.id ?: 0

    /** An edit made: from [before] to [after]. Its number ([last]), or 0 if it changed nothing. */
    fun record(before: T, after: T): Long {
        if (before == after) return 0
        done.addLast(Step(before, after, ++made))
        while (done.size > limit) done.removeFirst()
        undone.clear()
        return made
    }

    /** The state before the last edit, to keep again; null when there is nothing to undo, or the last edit isn't [only]. */
    fun undo(only: Long? = null): T? {
        if (only != null && last != only) return null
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
