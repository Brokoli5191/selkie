package app.brokoli5191.selkie.engine

import app.brokoli5191.selkie.errors.ErrorCategory
import app.brokoli5191.selkie.errors.FileErrors
import app.brokoli5191.selkie.errors.PythonErrors

/**
 * What came with the app could not be unpacked, because the phone is full or because the app itself
 * is damaged.
 *
 * @param wasWanted whether somebody has asked for another try, and this was it
 */
class NotUnpackedException(cause: Exception, wasWanted: Boolean) :
    Exception("Selkie could not unpack its programs", cause) {

    /** What it means for whoever needs one of the programs. */
    val category: ErrorCategory =
        if (FileErrors.categoryOf(cause) == ErrorCategory.StorageFull) ErrorCategory.StorageFull
        else PythonErrors.category(wasWanted)
}
