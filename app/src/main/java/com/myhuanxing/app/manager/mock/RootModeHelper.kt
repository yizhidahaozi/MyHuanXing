package com.myhuanxing.app.manager.mock

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.BufferedReader
import java.io.InputStreamReader

/**
 * Root-only helpers for ROOT mode.
 *
 * ROOT mode does not inject into `system_server`; it uses root to grant the
 * `android:mock_location` app-op on the device itself, so [MockProviderEngine] can run
 * without LSPosed and without a computer/adb. The [MockProviderEngine] still uses only
 * Android's public test-provider API.
 */
object RootModeHelper {
    private data class ShellResult(val code: Int, val output: String)

    private fun su(command: String): ShellResult = runCatching {
        val process = Runtime.getRuntime().exec(arrayOf("su", "-c", command))
        val output = BufferedReader(InputStreamReader(process.inputStream)).use { it.readText() }
        val code = process.waitFor()
        process.destroy()
        ShellResult(code, output.trim())
    }.getOrElse { ShellResult(-1, it.message ?: "su unavailable") }

    /** True when `su` is present and reports uid 0. */
    suspend fun hasRoot(): Boolean = withContext(Dispatchers.IO) {
        su("id -u").let { it.code == 0 && it.output == "0" }
    }

    /** @return `null` on success, otherwise a short error description. */
    suspend fun grantMockLocationAppOp(packageName: String): String? = withContext(Dispatchers.IO) {
        val result = su("appops set $packageName android:mock_location allow")
        if (result.code == 0) null else result.output.ifBlank { "exit ${result.code}" }
    }
}
