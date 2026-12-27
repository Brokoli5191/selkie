package app.brokoli5191.selkie.download

/** Lends always the same settings and knows who has not given them back. */
class FakeConnections(private val settings: ConnectionSettings = ConnectionSettings()) :
    Connections {
    var borrowed = 0
        private set

    override suspend fun <T> use(block: suspend (ConnectionSettings) -> T): T {
        borrowed++
        try {
            return block(settings)
        } finally {
            borrowed--
        }
    }
}
