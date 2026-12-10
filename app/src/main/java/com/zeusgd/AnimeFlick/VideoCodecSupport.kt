package com.zeusgd.AnimeFlick

import android.media.MediaCodecInfo
import android.media.MediaCodecList
import android.os.Build
import com.google.android.exoplayer2.Format
import com.google.android.exoplayer2.util.MimeTypes

/**
 * Algunos servidores (p. ej. MP4Upload) sirven el vídeo en AV1 de 10 bits. Sin decodificador AV1
 * por hardware, el de software de Android entrega la imagen en formato P010 (10 bits). Las GPU de
 * los móviles la muestran bien, pero la GPU virtual del emulador no (sale verde y duplicada).
 * Solo en ese caso usamos otro servidor.
 */
object VideoCodecSupport {

    /** true si el móvil tiene un decodificador AV1 por hardware que admite 10 bits (Main10). */
    val hasHardwareAv1Main10: Boolean by lazy {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) return@lazy false
        try {
            MediaCodecList(MediaCodecList.REGULAR_CODECS).codecInfos.any { info ->
                !info.isEncoder && info.isHardwareAccelerated && !info.isSoftwareOnly &&
                    info.supportedTypes.any { it.equals(MimeTypes.VIDEO_AV1, true) } &&
                    info.getCapabilitiesForType(MimeTypes.VIDEO_AV1).profileLevels.any {
                        it.profile == MediaCodecInfo.CodecProfileLevel.AV1ProfileMain10 ||
                            it.profile == MediaCodecInfo.CodecProfileLevel.AV1ProfileMain10HDR10
                    }
            }
        } catch (e: Exception) {
            false
        }
    }

    /** Bits por muestra según el código "av01.P.LLT.DD" si viene; si no se sabe, asumimos 10. */
    private fun av1BitDepth(format: Format): Int =
        format.codecs?.split('.')?.getOrNull(3)?.toIntOrNull() ?: 10

    /** ¿Este vídeo se verá mal en este móvil? */
    fun isProblematic(format: Format): Boolean =
        isEmulator && format.sampleMimeType == MimeTypes.VIDEO_AV1 && av1BitDepth(format) > 8 && !hasHardwareAv1Main10

    private val isEmulator: Boolean by lazy {
        Build.HARDWARE in setOf("ranchu", "goldfish") || Build.FINGERPRINT.startsWith("generic") ||
            Build.PRODUCT.startsWith("sdk_gphone")
    }
}
