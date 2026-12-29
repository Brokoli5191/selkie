package app.brokoli5191.selkie.engine

import android.content.Context
import java.io.File

/**
 * Where the programs from youtubedl-android are and what they need in their environment.
 *
 * Android starts programs only from the folder for native libraries, that is why they are named
 * like libraries. [EngineSetup] unpacks the files that belong to them. The environment is the one
 * that `YoutubeDL.executeImpl` of the library sets up.
 */
class PythonRuntime(nativeLibraries: File, val packages: File, val ytDlp: File, temporary: File) {

    constructor(
        context: Context,
    ) : this(
        nativeLibraries = File(context.applicationInfo.nativeLibraryDir),
        packages = File(context.noBackupFilesDir, "youtubedl-android/packages"),
        ytDlp = File(context.noBackupFilesDir, "youtubedl-android/yt-dlp/yt-dlp"),
        temporary = context.cacheDir,
    )

    val python: String = File(nativeLibraries, "libpython.so").path
    val ffmpeg: String = File(nativeLibraries, "libffmpeg.so").path
    val quickJs: String = File(nativeLibraries, "libqjs.so").path
    val certificates: String = File(packages, "python/usr/etc/tls/cert.pem").path

    /** The script that yt-dlp is started with. [unpackEngine] puts it there. */
    val starter = File(ytDlp.parentFile, "start_yt_dlp.py")

    val environment: Map<String, String> = run {
        val home = File(packages, "python/usr").path
        val libraries =
            listOf("python", "ffmpeg", "aria2c").map { File(packages, "$it/usr/lib").path }
        mapOf(
            "LD_LIBRARY_PATH" to libraries.joinToString(":"),
            "SSL_CERT_FILE" to certificates,
            "PATH" to listOfNotNull(System.getenv("PATH"), nativeLibraries.path).joinToString(":"),
            "PYTHONHOME" to home,
            "HOME" to home,
            "TMPDIR" to temporary.path,
        )
    }
}
