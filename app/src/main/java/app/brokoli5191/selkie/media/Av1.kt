package app.brokoli5191.selkie.media

import android.media.MediaCodecList
import android.os.Build

/** Whether the phone has a chip for AV1. In software it would eat the battery and stutter. */
val decodesAv1: Boolean by lazy {
    Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q &&
        MediaCodecList(MediaCodecList.REGULAR_CODECS).codecInfos.any { codec ->
            !codec.isEncoder &&
                codec.isHardwareAccelerated &&
                codec.supportedTypes.any { it.equals("video/av01", ignoreCase = true) }
        }
}
