package com.arr3sx.kernelmanager.data

import java.io.BufferedReader
import java.io.InputStreamReader

/** Minimal root shell wrapper for reading and writing sysfs kernel control nodes. */
object RootShell {

    data class Result(val exitCode: Int, val stdout: String, val stderr: String) {
        val isSuccess: Boolean get() = exitCode == 0
    }

    fun exec(command: String): Result {
        return try {
            val process = ProcessBuilder("su", "-c", command).start()
            val stdout = BufferedReader(InputStreamReader(process.inputStream)).use { it.readText() }
            val stderr = BufferedReader(InputStreamReader(process.errorStream)).use { it.readText() }
            val code = process.waitFor()
            Result(code, stdout.trim(), stderr.trim())
        } catch (e: Exception) {
            Result(-1, "", e.message.orEmpty())
        }
    }

    fun readNode(path: String): String {
        val res = exec("cat $path 2>/dev/null")
        return if (res.isSuccess) res.stdout else ""
    }

    fun writeNode(path: String, value: String): Boolean {
        val escaped = value.replace("'", "'\\''")
        return exec("printf '%s' '$escaped' > $path").isSuccess
    }
}
