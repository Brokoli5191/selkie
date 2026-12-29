package app.brokoli5191.selkie.update

import app.brokoli5191.selkie.engine.DoesNotStartException
import app.brokoli5191.selkie.engine.NotUnpackedException
import app.brokoli5191.selkie.errors.ErrorCategory
import app.brokoli5191.selkie.errors.FileErrors
import app.brokoli5191.selkie.errors.PythonErrors
import app.brokoli5191.selkie.errors.withCauses
import app.brokoli5191.selkie.net.DamagedException
import app.brokoli5191.selkie.net.RefusedException
import java.io.EOFException
import java.net.ProtocolException
import java.net.SocketException
import java.net.SocketTimeoutException
import java.net.UnknownHostException
import javax.net.ssl.SSLException
import kotlinx.serialization.SerializationException

/**
 * Why an update of Selkie or one of its programs did not work, as far as somebody can do something
 * about it. They come from GitHub or from PyPI.
 */
sealed interface UpdateProblem {
    /** The server cannot be reached, or the connection broke. */
    data object Offline : UpdateProblem

    /** The server does not want to answer, for example because too many people ask it. */
    data object Refused : UpdateProblem

    /** What the server has sent is not what it was supposed to be. */
    data object Damaged : UpdateProblem

    data object PhoneFull : UpdateProblem

    /**
     * The new version cannot run on this phone, or nothing can because Python does not start.
     *
     * @param message with what it has said instead
     */
    data class DoesNotStart(
        val message: String,
        val category: ErrorCategory = ErrorCategory.DoesNotStart,
    ) : UpdateProblem

    /** @param message in the words of a program, because nobody knows more */
    data class Unknown(val message: String) : UpdateProblem

    companion object {
        fun of(e: Throwable): UpdateProblem =
            when {
                e is RefusedException -> Refused
                e is DamagedException || e is SerializationException -> Damaged
                e is DoesNotStartException -> doesNotStart(e.message.orEmpty())
                // Before the network, because a damaged ZIP file can end too early as well.
                e is NotUnpackedException ->
                    if (e.category == ErrorCategory.StorageFull) PhoneFull
                    else DoesNotStart(e.withCauses(), e.category)

                e.isBrokenConnection() -> Offline
                e is Exception && FileErrors.categoryOf(e) == ErrorCategory.StorageFull -> PhoneFull
                else -> Unknown(e.message ?: e.toString())
            }

        /** The new version is not to blame if nothing starts. */
        private fun doesNotStart(message: String) =
            DoesNotStart(message, PythonErrors.categoryOf(message) ?: ErrorCategory.DoesNotStart)

        /** OkHttp says some of it only in the cause. */
        private fun Throwable.isBrokenConnection(): Boolean =
            generateSequence(this, Throwable::cause).any {
                it is UnknownHostException ||
                    it is SocketException ||
                    it is SocketTimeoutException ||
                    it is SSLException ||
                    it is ProtocolException ||
                    it is EOFException
            }
    }
}
