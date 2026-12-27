@file:OptIn(androidx.media3.common.util.UnstableApi::class)

package com.example

import android.content.Context
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.util.Log
import androidx.media3.common.Effect
import androidx.media3.common.MediaItem
import androidx.media3.common.MimeTypes
import androidx.media3.effect.Presentation
import androidx.media3.effect.ScaleAndRotateTransformation
import androidx.media3.transformer.Composition
import androidx.media3.transformer.EditedMediaItem
import androidx.media3.transformer.Effects
import androidx.media3.transformer.ExportException
import androidx.media3.transformer.ExportResult
import androidx.media3.transformer.ProgressHolder
import androidx.media3.transformer.Transformer
import java.io.File
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicReference

enum class AspectMode {
    LANDSCAPE,
    PORTRAIT_9_16
}

data class ExportedClip(
    val file: File,
    val aspect: AspectMode,
    val width: Int,
    val height: Int,
    val durationMs: Long,
    val sizeBytes: Long,
    val exportPath: String = ""
)

object ClipExporter {

    private const val TAG = "ClipExporter"

    private fun resolveExportPathLabel(exportResult: ExportResult): String {
        return when {
            exportResult.optimizationResult == ExportResult.OPTIMIZATION_SUCCEEDED -> "trim-optimized"
            exportResult.videoEncoderName != null -> "transcode"
            else -> "transmux"
        }
    }

    // Blocking call: invoke from a background thread (e.g. Dispatchers.IO).
    fun exportClip(
        context: Context,
        segment: DownloadedSegment,
        aspect: AspectMode,
        outFile: File,
        trimOptimization: Boolean = true,
        onPathResolved: (String) -> Unit = {},
        onProgress: (percent: Int) -> Unit = {},
        isCancelled: () -> Boolean = { false }
    ): ExportedClip {
        val appContext = context.applicationContext
        outFile.parentFile?.mkdirs()
        if (outFile.exists()) outFile.delete()

        val mediaItem = MediaItem.Builder()
            .setUri(Uri.fromFile(segment.playlistFile))
            .setClippingConfiguration(
                MediaItem.ClippingConfiguration.Builder()
                    .setStartPositionMs(segment.clipStartMs)
                    .setEndPositionMs(segment.clipEndMs)
                    .build()
            )
            .build()

        val editedBuilder = EditedMediaItem.Builder(mediaItem)
        when (aspect) {
            AspectMode.PORTRAIT_9_16 -> {
                val cropEffect: Effect = Presentation.createForWidthAndHeight(
                    720,
                    1280,
                    Presentation.LAYOUT_SCALE_TO_FIT_WITH_CROP
                )
                editedBuilder.setEffects(Effects(emptyList(), listOf(cropEffect)))
            }
            AspectMode.LANDSCAPE -> {
                if (!trimOptimization) {
                    // Force a real GL decode + re-encode pipeline when fast landscape mode is OFF
                    val forcedTranscodeEffect: Effect = ScaleAndRotateTransformation.Builder()
                        .setScale(1.001f, 1.001f)
                        .build()
                    editedBuilder.setEffects(Effects(emptyList(), listOf(forcedTranscodeEffect)))
                }
            }
        }
        val editedMediaItem = editedBuilder.build()

        val mainHandler = Handler(Looper.getMainLooper())
        val latch = CountDownLatch(1)
        val errorRef = AtomicReference<Throwable?>(null)
        val transformerRef = AtomicReference<Transformer?>(null)
        val pathRef = AtomicReference("")

        mainHandler.post {
            try {
                val builder = Transformer.Builder(appContext)
                    .setLooper(Looper.getMainLooper())
                    .setVideoMimeType(MimeTypes.VIDEO_H264)
                    .setAudioMimeType(MimeTypes.AUDIO_AAC)
                    .addListener(object : Transformer.Listener {
                        override fun onCompleted(composition: Composition, exportResult: ExportResult) {
                            val label = resolveExportPathLabel(exportResult)
                            pathRef.set(label)
                            onPathResolved(label)
                            latch.countDown()
                        }

                        override fun onError(
                            composition: Composition,
                            exportResult: ExportResult,
                            exportException: ExportException
                        ) {
                            val label = resolveExportPathLabel(exportResult)
                            pathRef.set(label)
                            onPathResolved(label)
                            Log.e(
                                TAG,
                                "Export failed (path=$label, errorCodeName=${exportException.errorCodeName}, cause=${exportException.cause?.message})",
                                exportException
                            )
                            errorRef.set(exportException)
                            latch.countDown()
                        }
                    })

                if (aspect == AspectMode.LANDSCAPE) {
                    builder.experimentalSetTrimOptimizationEnabled(trimOptimization)
                }

                val transformer = builder.build()
                transformerRef.set(transformer)
                transformer.start(editedMediaItem, outFile.absolutePath)
            } catch (t: Throwable) {
                Log.e(TAG, "Failed to start Transformer export", t)
                errorRef.set(t)
                latch.countDown()
            }
        }

        val progressHolder = ProgressHolder()
        while (!latch.await(250, TimeUnit.MILLISECONDS)) {
            if (isCancelled()) {
                mainHandler.post { transformerRef.get()?.cancel() }
                outFile.delete()
                throw IllegalStateException("Cancelled")
            }
            mainHandler.post {
                val t = transformerRef.get() ?: return@post
                if (t.getProgress(progressHolder) == Transformer.PROGRESS_STATE_AVAILABLE) {
                    onProgress(progressHolder.progress.coerceIn(0, 100))
                }
            }
        }

        errorRef.get()?.let { err ->
            outFile.delete()
            throw err
        }

        if (!outFile.exists() || outFile.length() == 0L) {
            throw IllegalStateException("Export finished but output MP4 is missing or empty")
        }

        var width = 0
        var height = 0
        var durationMs = 0L
        val mmr = MediaMetadataRetriever()
        try {
            mmr.setDataSource(outFile.absolutePath)
            width = mmr.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_WIDTH)?.toIntOrNull() ?: 0
            height = mmr.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_HEIGHT)?.toIntOrNull() ?: 0
            durationMs = mmr.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull() ?: 0L
        } finally {
            mmr.release()
        }

        return ExportedClip(
            file = outFile,
            aspect = aspect,
            width = width,
            height = height,
            durationMs = durationMs,
            sizeBytes = outFile.length(),
            exportPath = pathRef.get()
        )
    }
}
