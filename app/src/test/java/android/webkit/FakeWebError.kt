package android.webkit

/** Lies here because only this package may create one. */
class FakeWebError(private val code: Int, private val name: String) : WebResourceError() {
    override fun getErrorCode() = code

    override fun getDescription() = name
}
