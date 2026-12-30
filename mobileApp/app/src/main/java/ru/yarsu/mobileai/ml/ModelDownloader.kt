package ru.yarsu.mobileai.ml

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL

/**
 * Загружает `.tflite`-файлы моделей по HTTPS (GitHub Releases / Hugging Face Hub)
 * во временный `.part`-файл с поддержкой прогресса и отмены.
 */
object ModelDownloader {
    private const val CONNECT_TIMEOUT_MS = 20_000
    private const val READ_TIMEOUT_MS = 60_000
    private const val MAX_REDIRECTS = 5
    private const val BUFFER_SIZE = 32 * 1024

    suspend fun downloadModel(
        context: Context,
        spec: ModelSpec,
        onProgress: (downloadedBytes: Long, totalBytes: Long) -> Unit = { _, _ -> },
    ): File = downloadFile(
        url = ModelStorage.downloadUrl(context, spec),
        target = ModelStorage.modelFile(context, spec),
        expectedBytes = ModelStorage.expectedSizeBytes(spec),
        onProgress = onProgress,
    )

    suspend fun downloadTrainingModel(
        context: Context,
        family: ModelFamily,
        onProgress: (downloadedBytes: Long, totalBytes: Long) -> Unit = { _, _ -> },
    ): File = downloadFile(
        url = ModelStorage.trainingDownloadUrl(context, family),
        target = ModelStorage.trainingModelFile(context, family),
        expectedBytes = ModelStorage.expectedTrainingSizeBytes(family),
        onProgress = onProgress,
    )

    private suspend fun downloadFile(
        url: String,
        target: File,
        expectedBytes: Long,
        onProgress: (downloadedBytes: Long, totalBytes: Long) -> Unit,
    ): File = withContext(Dispatchers.IO) {
        target.parentFile?.mkdirs()
        val partFile = File(target.parentFile, "${target.name}.part")
        if (partFile.exists()) partFile.delete()

        var connection: HttpURLConnection? = null
        try {
            connection = openFollowingRedirects(url)
            val responseCode = connection.responseCode
            if (responseCode !in 200..299) {
                throw IOException("Ошибка сервера HTTP $responseCode при загрузке $url")
            }

            val contentLength = connection.contentLengthLong.let { if (it > 0L) it else expectedBytes }
            var downloaded = 0L
            onProgress(0L, contentLength)

            connection.inputStream.use { input ->
                FileOutputStream(partFile).use { output ->
                    val buffer = ByteArray(BUFFER_SIZE)
                    while (true) {
                        currentCoroutineContext().ensureActive()
                        val read = input.read(buffer)
                        if (read == -1) break
                        output.write(buffer, 0, read)
                        downloaded += read
                        onProgress(downloaded, contentLength)
                    }
                    output.flush()
                }
            }

            if (downloaded <= 0L) {
                throw IOException("Скачан пустой файл")
            }

            if (target.exists()) target.delete()
            if (!partFile.renameTo(target)) {
                partFile.copyTo(target, overwrite = true)
                partFile.delete()
            }
            target
        } catch (error: Throwable) {
            if (partFile.exists()) partFile.delete()
            throw error
        } finally {
            connection?.disconnect()
        }
    }

    private fun openFollowingRedirects(initialUrl: String): HttpURLConnection {
        var currentUrl = initialUrl
        repeat(MAX_REDIRECTS) {
            val conn = (URL(currentUrl).openConnection() as HttpURLConnection).apply {
                connectTimeout = CONNECT_TIMEOUT_MS
                readTimeout = READ_TIMEOUT_MS
                instanceFollowRedirects = true
                setRequestProperty("User-Agent", "test-cnn-Android")
            }
            val code = conn.responseCode
            if (code in listOf(301, 302, 303, 307, 308)) {
                val location = conn.getHeaderField("Location")
                conn.disconnect()
                if (location.isNullOrBlank()) {
                    throw IOException("Пустой redirect для $currentUrl")
                }
                currentUrl = URL(URL(currentUrl), location).toString()
            } else {
                return conn
            }
        }
        throw IOException("Слишком много перенаправлений при загрузке $initialUrl")
    }
}
