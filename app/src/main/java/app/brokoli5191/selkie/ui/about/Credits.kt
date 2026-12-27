package app.brokoli5191.selkie.ui.about

import app.brokoli5191.selkie.util.ProjectLinks

/**
 * The work of somebody else that is in Selkie.
 *
 * @param license with the short name that is known everywhere, see https://spdx.org/licenses/
 */
data class Credit(val name: String, val license: String, val url: String)

/**
 * Everybody whose work is in Selkie. The licenses come from the files of the projects themselves,
 * in the versions that are inside of the app.
 */
object Credits {
    val origin = Credit("Seal", "JunkFood02, GPL-3.0", ProjectLinks.UPSTREAM)

    /** The programs that download and convert, and what they are packed with. */
    val programs =
        listOf(
            Credit("yt-dlp", "Unlicense", ProjectLinks.YT_DLP),
            // With Meriyah and astring inside
            Credit("yt-dlp-ejs", "Unlicense, ISC, MIT", "https://github.com/yt-dlp/ejs"),
            Credit(
                "youtubedl-android",
                "GPL-3.0",
                "https://github.com/yausername/youtubedl-android",
            ),
            Credit("Python", "PSF-2.0", "https://www.python.org/"),
            // It would be the LGPL without some of the libraries in it.
            Credit("FFmpeg", "GPL-3.0-or-later", "https://ffmpeg.org/"),
            Credit("aria2", "GPL-2.0-or-later", "https://aria2.github.io/"),
            Credit("QuickJS", "MIT", "https://bellard.org/quickjs/"),
            Credit("Mutagen", "GPL-2.0-or-later", "https://github.com/quodlibet/mutagen"),
            Credit(
                "PyCryptodomex",
                "BSD-2-Clause, Public Domain",
                "https://www.pycryptodome.org/",
            ),
            Credit("Termux", "Apache-2.0", "https://github.com/termux/termux-packages"),
        )

    /**
     * Not a part of Selkie. It is a program of its own, and it only comes when somebody wants it.
     */
    val galleryDl = Credit("gallery-dl", "GPL-2.0-only", "https://github.com/mikf/gallery-dl")

    val libraries =
        listOf(
            Credit(
                "Android Jetpack and Compose",
                "Apache-2.0",
                "https://github.com/androidx/androidx",
            ),
            Credit(
                "Material Components",
                "Apache-2.0",
                "https://github.com/material-components/material-components-android",
            ),
            Credit("Kotlin", "Apache-2.0", "https://kotlinlang.org/"),
            Credit(
                "kotlinx.coroutines",
                "Apache-2.0",
                "https://github.com/Kotlin/kotlinx.coroutines",
            ),
            Credit(
                "kotlinx.serialization",
                "Apache-2.0",
                "https://github.com/Kotlin/kotlinx.serialization",
            ),
            Credit("Koin", "Apache-2.0", "https://github.com/InsertKoinIO/koin"),
            Credit("Stately", "Apache-2.0", "https://github.com/touchlab/Stately"),
            Credit("Coil", "Apache-2.0", "https://github.com/coil-kt/coil"),
            // A part of it comes with Coil.
            Credit("Accompanist", "Apache-2.0", "https://github.com/google/accompanist"),
            Credit("OkHttp", "Apache-2.0", "https://github.com/square/okhttp"),
            Credit("Okio", "Apache-2.0", "https://github.com/square/okio"),
            // OkHttp and Selkie find out with it which hosts belong together.
            Credit("Public Suffix List", "MPL-2.0", "https://publicsuffix.org/"),
            Credit("MMKV", "BSD-3-Clause", "https://github.com/Tencent/MMKV"),
            Credit("Jackson", "Apache-2.0", "https://github.com/FasterXML/jackson"),
            Credit("Apache Commons", "Apache-2.0", "https://commons.apache.org/"),
            Credit("Guava", "Apache-2.0", "https://github.com/google/guava"),
        )

    val colorsAndIcons =
        listOf(
            Credit(
                "Material Color Utilities",
                "Apache-2.0",
                "https://github.com/material-foundation/material-color-utilities",
            ),
            Credit("Monet by Kyant", "Apache-2.0", "https://github.com/Kyant0/Monet"),
            Credit("Material Symbols", "Apache-2.0", "https://fonts.google.com/icons"),
        )

    /** What Python, FFmpeg and aria2 bring along, by name. */
    val insidePrograms =
        listOf(
            Credit("AV1 Codec Library", "BSD-2-Clause", "https://aomedia.googlesource.com/aom/"),
            Credit("Brotli", "MIT", "https://github.com/google/brotli"),
            Credit("bzip2", "bzip2-1.0.6", "https://sourceware.org/bzip2/"),
            Credit("c-ares", "MIT", "https://c-ares.org/"),
            Credit(
                "CA certificates of Mozilla",
                "MPL-2.0",
                "https://curl.se/docs/caextract.html",
            ),
            Credit("dav1d", "BSD-2-Clause", "https://code.videolan.org/videolan/dav1d"),
            Credit("Expat", "MIT", "https://libexpat.github.io/"),
            Credit("FFTW", "GPL-2.0-or-later", "https://www.fftw.org/"),
            Credit(
                "Fontconfig",
                "HPND-sell-variant",
                "https://www.freedesktop.org/wiki/Software/fontconfig/",
            ),
            Credit("FreeType", "FTL or GPL-2.0-or-later", "https://freetype.org/"),
            Credit("FriBidi", "LGPL-2.1-or-later", "https://github.com/fribidi/fribidi"),
            Credit(
                "Game Music Emu",
                "LGPL-2.1-or-later",
                "https://github.com/libgme/game-music-emu",
            ),
            Credit("GDBM", "GPL-3.0-or-later", "https://www.gnu.org.ua/software/gdbm/"),
            Credit("GLib", "LGPL-2.1-or-later", "https://docs.gtk.org/glib/"),
            Credit("GMP", "LGPL-3.0-or-later or GPL-2.0-or-later", "https://gmplib.org/"),
            Credit("GnuTLS", "LGPL-2.1-or-later", "https://www.gnutls.org/"),
            Credit("Graphite", "LGPL-2.1-or-later", "https://github.com/silnrsi/graphite"),
            Credit("HarfBuzz", "MIT-Modern-Variant", "https://github.com/harfbuzz/harfbuzz"),
            Credit("LAME", "LGPL-2.0-or-later", "https://lame.sourceforge.io/"),
            Credit("libandroid-glob", "BSD-3-Clause", TERMUX_PACKAGES),
            Credit("libandroid-posix-semaphore", "MIT", TERMUX_PACKAGES),
            Credit(
                "libandroid-support",
                "Apache-2.0, MIT",
                "https://github.com/termux/libandroid-support",
            ),
            Credit("libass", "ISC", "https://github.com/libass/libass"),
            Credit(
                "libbluray",
                "LGPL-2.1-or-later",
                "https://code.videolan.org/videolan/libbluray",
            ),
            Credit("libc++", "Apache-2.0 WITH LLVM-exception", "https://libcxx.llvm.org/"),
            Credit("libcrypt", "BSD-2-Clause", TERMUX_PACKAGES),
            Credit("libffi", "MIT", "https://sourceware.org/libffi/"),
            Credit("libiconv", "LGPL-2.1-or-later", "https://www.gnu.org/software/libiconv/"),
            Credit(
                "Libidn2",
                "LGPL-3.0-or-later or GPL-2.0-or-later",
                "https://www.gnu.org/software/libidn/",
            ),
            Credit("libopenmpt", "BSD-3-Clause", "https://lib.openmpt.org/libopenmpt/"),
            Credit("libpng", "libpng-2.0", "https://github.com/pnggroup/libpng"),
            Credit(
                "libsamplerate",
                "BSD-2-Clause",
                "https://libsndfile.github.io/libsamplerate/",
            ),
            Credit("libsodium", "ISC", "https://libsodium.org/"),
            Credit("libssh", "LGPL-2.1-or-later", "https://www.libssh.org/"),
            Credit(
                "libudfread",
                "LGPL-2.1-or-later",
                "https://code.videolan.org/videolan/libudfread",
            ),
            Credit(
                "libunistring",
                "LGPL-3.0-or-later or GPL-2.0-or-later",
                "https://www.gnu.org/software/libunistring/",
            ),
            Credit("libv4l", "LGPL-2.1-or-later", "https://git.linuxtv.org/v4l-utils.git"),
            Credit("libvpx", "BSD-3-Clause", "https://www.webmproject.org/"),
            Credit("libwebp", "BSD-3-Clause", "https://github.com/webmproject/libwebp"),
            Credit("libxml2", "MIT", "https://gitlab.gnome.org/GNOME/libxml2"),
            Credit("Little CMS", "MIT", "https://www.littlecms.com/"),
            Credit("mpg123", "LGPL-2.1", "https://www.mpg123.de/"),
            Credit(
                "ncurses",
                "X11-distribute-modifications-variant",
                "https://invisible-island.net/ncurses/",
            ),
            Credit(
                "Nettle",
                "LGPL-3.0-or-later or GPL-2.0-or-later",
                "https://www.lysator.liu.se/~nisse/nettle/",
            ),
            Credit("OCL-ICD", "BSD-2-Clause", "https://github.com/OCL-dev/ocl-icd"),
            Credit("Ogg", "BSD-3-Clause", "https://xiph.org/ogg/"),
            Credit(
                "OpenCORE AMR",
                "Apache-2.0",
                "https://sourceforge.net/projects/opencore-amr/",
            ),
            Credit("OpenSSL", "Apache-2.0", "https://openssl-library.org/"),
            Credit("Opus", "BSD-3-Clause", "https://opus-codec.org/"),
            Credit("PCRE2", "BSD-3-Clause", "https://github.com/PCRE2Project/pcre2"),
            Credit("rav1e", "BSD-2-Clause", "https://github.com/xiph/rav1e"),
            Credit(
                "Readline",
                "GPL-3.0-or-later",
                "https://tiswww.case.edu/php/chet/readline/rltop.html",
            ),
            Credit(
                "Rubber Band Library",
                "GPL-2.0-or-later",
                "https://breakfastquay.com/rubberband/",
            ),
            Credit(
                "SoX Resampler Library",
                "LGPL-2.1-or-later",
                "https://sourceforge.net/projects/soxr/",
            ),
            Credit("SQLite", "Public Domain", "https://www.sqlite.org/"),
            Credit("SRT", "MPL-2.0", "https://github.com/Haivision/srt"),
            Credit(
                "SVT-AV1",
                "BSD-3-Clause-Clear",
                "https://gitlab.com/AOMediaCodec/SVT-AV1",
            ),
            Credit("Theora", "BSD-3-Clause", "https://www.theora.org/"),
            Credit("vid.stab", "GPL-2.0-or-later", "https://github.com/georgmartius/vid.stab"),
            Credit("VMAF", "BSD-2-Clause-Patent", "https://github.com/Netflix/vmaf"),
            Credit(
                "VO-AMRWBENC",
                "Apache-2.0",
                "https://sourceforge.net/projects/opencore-amr/files/vo-amrwbenc/",
            ),
            Credit("Vorbis", "BSD-3-Clause", "https://xiph.org/vorbis/"),
            Credit("x264", "GPL-2.0-or-later", "https://www.videolan.org/developers/x264.html"),
            Credit("x265", "GPL-2.0-or-later", "https://www.x265.org/"),
            Credit("Xvid", "GPL-2.0-or-later", "https://www.xvid.com/"),
            Credit("XZ Utils", "0BSD", "https://tukaani.org/xz/"),
            Credit("ZeroMQ", "MPL-2.0", "https://zeromq.org/"),
            Credit("zimg", "WTFPL", "https://github.com/sekrit-twc/zimg"),
            Credit("zlib", "Zlib", "https://www.zlib.net/"),
        )
}

private const val TERMUX_PACKAGES = "https://github.com/termux/termux-packages/tree/master/packages"
