package app.brokoli5191.selkie.net

import java.io.IOException

/** A server has answered, but not with what it was asked for. */
class RefusedException(server: String, code: Int) : IOException("$server answered $code")

/** What has arrived cannot be what it was supposed to be. */
class DamagedException(message: String) : IOException(message)
