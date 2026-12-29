package app.brokoli5191.selkie.download

import java.io.DataInputStream
import java.net.InetAddress
import java.net.ServerSocket
import java.net.Socket
import java.util.concurrent.CopyOnWriteArrayList
import kotlin.concurrent.thread

/**
 * A small SOCKS5 proxy on this computer. Whatever name somebody wants, it leads there to a server
 * of the test. Nobody else knows these names, so what arrives there has come through the proxy.
 *
 * @param login for example `mira:p@ss`, or null if everybody may use it
 */
internal class SocksProxy(private val login: String? = null) : AutoCloseable {
    private val server = ServerSocket(0, 50, InetAddress.getLoopbackAddress())
    private val sockets = CopyOnWriteArrayList<Socket>()

    /** Where somebody wanted to go, for example `videos.example:80`. */
    val destinations = CopyOnWriteArrayList<String>()

    val address = "127.0.0.1:${server.localPort}"

    init {
        thread(isDaemon = true) {
            while (true) {
                val client = runCatching(server::accept).getOrNull() ?: break
                sockets += client
                thread(isDaemon = true) { client.use { runCatching { serve(it) } } }
            }
        }
    }

    override fun close() {
        server.close()
        sockets.forEach(Socket::close)
    }

    private fun serve(client: Socket) {
        val input = DataInputStream(client.getInputStream())
        val output = client.getOutputStream()
        input.skipBytes(1)
        val methods = ByteArray(input.readUnsignedByte()).also(input::readFully)
        if (login == null) output.write(byteArrayOf(5, 0))
        else if (2 !in methods) return output.write(byteArrayOf(5, -1))
        else {
            output.write(byteArrayOf(5, 2))
            input.skipBytes(1)
            val isRight = "${input.readText()}:${input.readText()}" == login
            output.write(byteArrayOf(1, if (isRight) 0 else 1))
            if (!isRight) return
        }
        input.skipBytes(3)
        check(input.readByte().toInt() == 3) { "It gets names, and not addresses" }
        val name = input.readText()
        val port = input.readUnsignedShort()
        destinations += "$name:$port"
        val website = Socket(InetAddress.getLoopbackAddress(), port).also(sockets::add)
        output.write(byteArrayOf(5, 0, 0, 1, 0, 0, 0, 0, 0, 0))
        thread(isDaemon = true) { website.pourInto(client) }
        client.pourInto(website)
    }

    private fun DataInputStream.readText(): String =
        ByteArray(readUnsignedByte()).also(::readFully).decodeToString()

    /** Whoever hangs up does it for both sides. */
    private fun Socket.pourInto(other: Socket) {
        runCatching { getInputStream().copyTo(other.getOutputStream()) }
        runCatching(::close)
        runCatching(other::close)
    }
}
