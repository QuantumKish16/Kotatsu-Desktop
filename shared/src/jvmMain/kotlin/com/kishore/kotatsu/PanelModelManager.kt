package com.kishore.kotatsu

import ai.onnxruntime.OrtEnvironment
import ai.onnxruntime.OrtException
import ai.onnxruntime.OrtSession
import ai.onnxruntime.TensorInfo
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.File
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URI
import java.nio.file.Files
import java.nio.file.StandardCopyOption

/** Tiny stderr logger shared by the panel-detection files. */
internal fun panelLog(message: String) {
    System.err.println("[PanelDetector] $message")
}

enum class PanelModelVariant(
    val id: String,
    val displayName: String,
    val sizeLabel: String,
    val description: String,
    val fileName: String,
    val downloadUrl: String,
    val inputSize: Int
) {
    FAST_10MB(
        id = "FAST_10MB",
        displayName = "Standard (Fast)",
        sizeLabel = "~10.1 MB",
        description = "Lightweight YOLO model. Fast on CPU and quick to download.",
        fileName = "manga_panel_yolo26n_1024.onnx",
        downloadUrl = "https://huggingface.co/mednasserallah/manga-panel-detector-yolo26n-onnx/resolve/main/manga_panel_detector_fp32_1024.onnx?download=true",
        inputSize = 1024
    ),
    HIGH_PRECISION_121MB(
        id = "HIGH_PRECISION_121MB",
        displayName = "High Precision",
        sizeLabel = "~121 MB",
        description = "RF-DETR model. Better accuracy on overlapping or complex panels.",
        fileName = "manga_panel_rfdetr_576.onnx",
        downloadUrl = "https://huggingface.co/forkger/manga-panel-rfdetr/resolve/main/manga-panel-rfdetr-med-576.onnx?download=true",
        inputSize = 576
    )
}

sealed interface ModelDownloadStatus {
    data object NotInstalled : ModelDownloadStatus
    data class Downloading(val progress: Float) : ModelDownloadStatus
    data class Installed(val actualSizeMb: Float) : ModelDownloadStatus
    data class Error(val message: String) : ModelDownloadStatus
}

class PanelModelManager(appDataDir: File) {

    private companion object {
        /** Anything smaller than this is an error page / truncated file, not a model. */
        const val MIN_VALID_BYTES = 1L * 1024 * 1024
    }

    private val modelsDir = File(appDataDir, "models").apply { mkdirs() }
    private val mutex = Mutex()
    private val downloading = mutableSetOf<PanelModelVariant>()

    private var activeVariant: PanelModelVariant? = null
    private var session: OrtSession? = null

    // OrtEnvironment is a process-wide singleton; never closed on purpose.
    private val environment: OrtEnvironment by lazy { OrtEnvironment.getEnvironment() }

    init {
        // Remove leftovers from interrupted downloads.
        modelsDir.listFiles { f -> f.name.endsWith(".tmp") }?.forEach { it.delete() }
    }

    private val _statuses = MutableStateFlow(scanDiskStatuses())
    val statuses = _statuses.asStateFlow()

    private fun fileFor(variant: PanelModelVariant) = File(modelsDir, variant.fileName)

    private fun scanDiskStatuses(): Map<PanelModelVariant, ModelDownloadStatus> =
        PanelModelVariant.entries.associateWith { variant -> diskStatus(variant) }

    private fun diskStatus(variant: PanelModelVariant): ModelDownloadStatus =
        if (isInstalled(variant)) {
            ModelDownloadStatus.Installed(fileFor(variant).length() / (1024f * 1024f))
        } else {
            ModelDownloadStatus.NotInstalled
        }

    fun isInstalled(variant: PanelModelVariant): Boolean {
        val file = fileFor(variant)
        return file.exists() && file.length() >= MIN_VALID_BYTES
    }

    fun installedVariants(): List<PanelModelVariant> =
        PanelModelVariant.entries.filter { isInstalled(it) }

    suspend fun downloadModel(variant: PanelModelVariant) = withContext(Dispatchers.IO) {
        // Atomic "already downloading" guard.
        synchronized(downloading) {
            if (!downloading.add(variant)) return@withContext
        }

        val targetFile = fileFor(variant)
        val tempFile = File(modelsDir, "${variant.fileName}.tmp")
        var connection: HttpURLConnection? = null

        try {
            updateStatus(variant, ModelDownloadStatus.Downloading(0f))
            if (tempFile.exists()) tempFile.delete()

            connection = (URI(variant.downloadUrl).toURL().openConnection() as HttpURLConnection).apply {
                instanceFollowRedirects = true // Hugging Face redirects to a CDN
                connectTimeout = 15_000
                readTimeout = 60_000
                setRequestProperty("User-Agent", "KotatsuDesktop/0.2")
            }

            val code = connection.responseCode
            if (code !in 200..299) throw IOException("Server returned HTTP $code")

            val expected = connection.contentLengthLong // -1 when unknown
            var downloaded = 0L
            var lastPercent = -1

            connection.inputStream.use { input ->
                tempFile.outputStream().buffered(64 * 1024).use { output ->
                    val buffer = ByteArray(64 * 1024)
                    while (true) {
                        val read = input.read(buffer)
                        if (read == -1) break
                        currentCoroutineContext().ensureActive()
                        output.write(buffer, 0, read)
                        downloaded += read
                        if (expected > 0) {
                            val percent = (downloaded * 100 / expected).toInt()
                            if (percent != lastPercent) { // throttle UI updates to 1% steps
                                lastPercent = percent
                                updateStatus(
                                    variant,
                                    ModelDownloadStatus.Downloading((downloaded.toFloat() / expected).coerceIn(0f, 1f))
                                )
                            }
                        }
                    }
                }
            }

            if (expected > 0 && downloaded != expected) {
                throw IOException("Incomplete download ($downloaded of $expected bytes)")
            }
            if (downloaded < MIN_VALID_BYTES) {
                throw IOException("Downloaded file is too small to be a model ($downloaded bytes)")
            }

            // Make sure ONNX Runtime can actually open it before declaring it installed.
            verifyModel(variant, tempFile)

            mutex.withLock {
                // On Windows a loaded model is memory-mapped and cannot be replaced.
                if (activeVariant == variant) {
                    session?.close()
                    session = null
                    activeVariant = null
                }
                try {
                    Files.move(
                        tempFile.toPath(), targetFile.toPath(),
                        StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE
                    )
                } catch (_: Exception) {
                    Files.move(tempFile.toPath(), targetFile.toPath(), StandardCopyOption.REPLACE_EXISTING)
                }
            }
            updateStatus(variant, ModelDownloadStatus.Installed(targetFile.length() / (1024f * 1024f)))
        } catch (e: CancellationException) {
            tempFile.delete()
            updateStatus(variant, diskStatus(variant))
            throw e
        } catch (e: Exception) {
            tempFile.delete()
            panelLog("Download of ${variant.id} failed: $e")
            updateStatus(variant, ModelDownloadStatus.Error(e.message ?: "Download failed"))
        } finally {
            connection?.disconnect()
            synchronized(downloading) { downloading.remove(variant) }
        }
    }

    /**
     * Runs [block] with a ready ONNX session while holding the manager lock, so the
     * session can never be closed (model switch / delete) while inference is running.
     * Returns null when the model is not installed or could not be loaded.
     */
    suspend fun <T> withSession(
        variant: PanelModelVariant,
        block: (OrtEnvironment, OrtSession) -> T
    ): T? = withContext(Dispatchers.IO) {
        mutex.withLock {
            if (!isInstalled(variant)) return@withContext null
            val s = loadSessionLocked(variant) ?: return@withContext null
            block(environment, s)
        }
    }

    /** Must be called with [mutex] held. */
    private fun loadSessionLocked(variant: PanelModelVariant): OrtSession? {
        val existing = session
        if (existing != null && activeVariant == variant) return existing

        // Close previous model session before loading the newly selected one
        session?.close()
        session = null
        activeVariant = null

        return try {
            val opts = OrtSession.SessionOptions().apply {
                setIntraOpNumThreads(Runtime.getRuntime().availableProcessors().coerceAtMost(4))
            }
            val created = opts.use { environment.createSession(fileFor(variant).absolutePath, it) }
            logModelIo(variant, created)
            session = created
            activeVariant = variant
            created
        } catch (t: Throwable) {
            panelLog("Failed to load ${variant.id}: $t")
            // A model ONNX Runtime rejects is corrupt/unsupported: delete it so the user can re-download.
            if (t is OrtException) fileFor(variant).delete()
            updateStatus(variant, ModelDownloadStatus.Error("Model failed to load: ${t.message}"))
            null
        }
    }

    private fun verifyModel(variant: PanelModelVariant, file: File) {
        try {
            OrtSession.SessionOptions().use { opts ->
                environment.createSession(file.absolutePath, opts).use { s -> logModelIo(variant, s) }
            }
        } catch (e: OrtException) {
            throw IOException("Downloaded model is invalid: ${e.message}", e)
        }
    }

    private fun logModelIo(variant: PanelModelVariant, s: OrtSession) {
        runCatching {
            val inputs = s.inputInfo.entries.joinToString { (name, info) ->
                "$name=${(info.info as? TensorInfo)?.shape?.toList()}"
            }
            val outputs = s.outputInfo.entries.joinToString { (name, info) ->
                "$name=${(info.info as? TensorInfo)?.shape?.toList()}"
            }
            panelLog("${variant.id} loaded. inputs: [$inputs] outputs: [$outputs]")
        }
    }

    suspend fun deleteModel(variant: PanelModelVariant) = withContext(Dispatchers.IO) {
        mutex.withLock {
            // Release native memory-mapped file lock if this model is currently loaded
            if (activeVariant == variant) {
                session?.close()
                session = null
                activeVariant = null
            }
            File(modelsDir, "${variant.fileName}.tmp").delete()
            fileFor(variant).delete()
            updateStatus(variant, ModelDownloadStatus.NotInstalled)
        }
    }

    /** Call on app exit to release native resources. */
    suspend fun close() = withContext(Dispatchers.IO) {
        mutex.withLock {
            runCatching { session?.close() }
            session = null
            activeVariant = null
        }
    }

    private fun updateStatus(variant: PanelModelVariant, status: ModelDownloadStatus) {
        _statuses.update { it + (variant to status) }
    }
}