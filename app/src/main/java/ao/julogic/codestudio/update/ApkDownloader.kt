/*
 * Copyright 2026 JuLogic 404
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *     http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */

package ao.julogic.codestudio.update

import ao.julogic.codestudio.util.tr
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Handler
import android.os.Looper
import androidx.core.content.FileProvider
import java.io.File
import java.io.FileOutputStream
import java.net.HttpURLConnection
import java.net.URL
import javax.net.ssl.HttpsURLConnection

/**
 * Descarrega a APK da nova versão via HTTP directo para a cache privada
 * (`externalCacheDir/apk/`) e depois abre o Package Installer via
 * [FileProvider] com um `content://` URI.
 *
 * Substitui o uso anterior de [android.app.DownloadManager], que em
 * alguns dispositivos falhava silenciosamente com redirects HTTPS
 * (ex.: Vercel) ou scoped storage — resultado: notificação de "concluído"
 * mas nenhum ficheiro escrito.
 *
 * ATENÇÃO:
 *  - Requer `REQUEST_INSTALL_PACKAGES` no Manifest.
 *  - Em API 26+ o utilizador pode ter de conceder "Fontes desconhecidas"
 *    ([Callback.onInstallBlocked] cobre isso).
 */
object ApkDownloader {

    interface Callback {
        fun onStart(downloadId: Long) {}
        /** progress: 0..100 (Int); -1 quando o tamanho total é desconhecido. */
        fun onProgress(percent: Int, downloadedBytes: Long, totalBytes: Long) {}
        fun onCompleted(apkUri: Uri, localFile: File?) {}
        fun onFailed(reason: String) {}
        /** Chamado quando o SO recusa instalar por falta de permissão "Fontes desconhecidas". */
        fun onInstallBlocked() {}
    }

    private val mainHandler = Handler(Looper.getMainLooper())
    @Volatile private var cancelled: Boolean = false
    @Volatile private var currentThread: Thread? = null

    private const val MAX_REDIRECTS = 5
    private const val BUFFER = 16 * 1024
    private const val UA = "JuLogicStudio-Updater/1.0 (Android)"

    fun start(context: Context, url: String, versionName: String, callback: Callback) {
        cancelCurrent(context)
        cancelled = false

        val appCtx = context.applicationContext
        val fileName = safeFileName("JuLogicStudio-$versionName.apk")

        val targetDir = File(appCtx.externalCacheDir ?: appCtx.cacheDir, "apk").apply { mkdirs() }
        // Limpa APKs antigas para não acumular espaço.
        targetDir.listFiles()?.forEach { runCatching { it.delete() } }
        val targetFile = File(targetDir, fileName)

        mainHandler.post { callback.onStart(System.currentTimeMillis()) }

        val t = Thread({
            try {
                downloadTo(url, targetFile, callback)
                if (cancelled) return@Thread
                val installUri = FileProvider.getUriForFile(
                    appCtx, "${appCtx.packageName}.fileprovider", targetFile
                )
                mainHandler.post {
                    callback.onProgress(100, targetFile.length(), targetFile.length())
                    callback.onCompleted(installUri, targetFile)
                }
                launchInstall(appCtx, installUri, callback)
            } catch (e: Exception) {
                if (!cancelled) {
                    mainHandler.post {
                        callback.onFailed(e.message ?: e.javaClass.simpleName)
                    }
                }
            } finally {
                currentThread = null
            }
        }, "apk-downloader")
        currentThread = t
        t.start()
    }

    private fun downloadTo(startUrl: String, out: File, callback: Callback) {
        var currentUrl = startUrl
        var conn: HttpURLConnection? = null
        var redirects = 0
        while (true) {
            val u = URL(currentUrl)
            val c = u.openConnection() as HttpURLConnection
            c.instanceFollowRedirects = false
            c.connectTimeout = 20_000
            c.readTimeout = 30_000
            c.requestMethod = "GET"
            c.setRequestProperty("User-Agent", UA)
            c.setRequestProperty("Accept", "*/*")
            c.setRequestProperty("Connection", "close")
            if (c is HttpsURLConnection) { /* default SSL */ }
            val code = c.responseCode
            if (code in 300..399) {
                val loc = c.getHeaderField("Location")
                c.disconnect()
                if (loc.isNullOrBlank() || ++redirects > MAX_REDIRECTS) {
                    throw RuntimeException(tr("Redirect inválido (HTTP $code)", "Invalid redirect (HTTP $code)"))
                }
                // Resolve URL relativa se preciso.
                currentUrl = URL(u, loc).toString()
                continue
            }
            if (code !in 200..299) {
                c.disconnect()
                throw RuntimeException("HTTP $code ao descarregar")
            }
            conn = c
            break
        }

        val total = conn!!.contentLengthLong
        conn.inputStream.use { input ->
            FileOutputStream(out).use { fos ->
                val buf = ByteArray(BUFFER)
                var downloaded = 0L
                var lastReport = 0L
                while (true) {
                    if (cancelled) throw RuntimeException(tr("Cancelado", "Cancelled"))
                    val n = input.read(buf)
                    if (n <= 0) break
                    fos.write(buf, 0, n)
                    downloaded += n
                    val now = System.currentTimeMillis()
                    if (now - lastReport >= 200) {
                        lastReport = now
                        val pct = if (total > 0) ((downloaded * 100) / total).toInt().coerceIn(0, 100) else -1
                        val d = downloaded
                        mainHandler.post { callback.onProgress(pct, d, total) }
                    }
                }
                fos.flush()
            }
        }
        conn.disconnect()

        if (out.length() == 0L) throw RuntimeException(tr("Ficheiro vazio", "Empty file"))
    }

    /** Abre o Package Installer. */
    fun launchInstall(context: Context, apkUri: Uri, callback: Callback) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val canInstall = context.packageManager.canRequestPackageInstalls()
            if (!canInstall) {
                try {
                    val settings = Intent(
                        android.provider.Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                        Uri.parse("package:${context.packageName}")
                    ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    context.startActivity(settings)
                } catch (_: Exception) { /* ignora */ }
                mainHandler.post { callback.onInstallBlocked() }
                return
            }
        }

        val intent = Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(apkUri, "application/vnd.android.package-archive")
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        try {
            context.startActivity(intent)
        } catch (e: Exception) {
            mainHandler.post { callback.onFailed(tr("Não foi possível abrir o instalador: ${e.message}", "Could not open the installer: ${e.message}")) }
        }
    }

    fun cancelCurrent(@Suppress("UNUSED_PARAMETER") context: Context) {
        cancelled = true
        currentThread?.let { runCatching { it.interrupt() } }
        currentThread = null
    }

    private fun safeFileName(name: String): String =
        name.replace(Regex("[^A-Za-z0-9._-]"), "_")
}
