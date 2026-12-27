package app.brokoli5191.selkie.net

import java.io.IOException
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response

/**
 * Sends a request and passes the answer to [read] on a background thread. Canceling the coroutine
 * closes the connection. Otherwise it would have to wait until a silent server takes too long.
 *
 * @throws IOException if there is no answer or reading it fails
 */
suspend fun <T> OkHttpClient.send(request: Request, read: suspend (Response) -> T): T =
    coroutineScope {
        val call = newCall(request)
        val canceler =
            launch(Dispatchers.IO, CoroutineStart.UNDISPATCHED) {
                try {
                    awaitCancellation()
                } finally {
                    call.cancel()
                }
            }
        try {
            withContext(Dispatchers.IO) { call.execute().use { read(it) } }
        } catch (e: IOException) {
            // A closed connection looks like a broken one.
            ensureActive()
            throw e
        } finally {
            canceler.cancel()
        }
    }
