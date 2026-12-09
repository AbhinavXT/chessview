package com.abhinavxt.chessview.engine

import kotlinx.coroutines.flow.Flow

/** Seam between the engine logic and the real process, so tests can use a fake. */
interface UciProcess {
    /** stdout, one item per line; completes on EOF (process died). */
    val lines: Flow<String>

    /** Writes command + "\n" and flushes; throws IOException if the process is dead. */
    fun send(command: String)

    fun destroy()
}

fun interface UciProcessFactory {
    fun start(): UciProcess
}
