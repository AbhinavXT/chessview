package com.abhinavxt.chessview.engine

import java.io.File
import java.io.IOException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow

class NativeUciProcessFactory(private val binary: File) : UciProcessFactory {
    override fun start(): UciProcess = NativeUciProcess(ProcessBuilder(binary.path).redirectErrorStream(true).start())
}

private class NativeUciProcess(private val process: Process) : UciProcess {
    private val writer = process.outputStream.bufferedWriter()
    private val reader = process.inputStream.bufferedReader()

    // Blocking reads: the engine collects this on its IO scope; destroy() gives EOF and ends it.
    override val lines: Flow<String> = flow {
        while (true) emit(reader.readLine() ?: break)
    }

    @Synchronized
    override fun send(command: String) {
        try {
            writer.write(command)
            writer.write("\n")
            writer.flush()
        } catch (e: IOException) {
            throw IOException("engine process is dead", e)
        }
    }

    override fun destroy() = process.destroy()
}
