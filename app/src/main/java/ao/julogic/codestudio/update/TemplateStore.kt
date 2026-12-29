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
import android.os.Handler
import android.os.Looper
import android.util.Log
import ao.julogic.codestudio.BuildConfig
import ao.julogic.codestudio.model.ProjectSnapshot
import ao.julogic.codestudio.model.ProjectStorage
import ao.julogic.codestudio.model.Template
import ao.julogic.codestudio.model.TemplateZip
import java.io.File
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.util.concurrent.Executors

/** Um template pronto a abrir. [pasta] existe só nos que vêm de um ZIP (imagens, fontes, ...). */
class TemplateAberto(val template: Template, val snapshot: ProjectSnapshot, val pasta: File?)

/** Lista de templates, descarga dos ZIP e cache (também funciona sem rede). */
object TemplateStore {

    private const val MAX_ZIP_BYTES = 30L * 1024 * 1024
    private val executor = Executors.newSingleThreadExecutor()
    private val principal = Handler(Looper.getMainLooper())

    fun todos(ctx: Context): List<Template> = RemoteTemplatesStore.load(ctx)

    private fun raiz(ctx: Context) = File(ctx.filesDir, "templates")
    private fun pastaDe(ctx: Context, t: Template) =
        File(raiz(ctx), t.id.replace(Regex("[^A-Za-z0-9_-]"), "_").take(60))

    fun miniatura(ctx: Context, t: Template): File? =
        versoes(ctx, t).map { File(it, "miniatura") }.firstOrNull { it.isFile }

    /** A versão do catálogo primeiro; depois, a mais recente que houver. */
    private fun versoes(ctx: Context, t: Template): List<File> {
        val outras = pastaDe(ctx, t).listFiles { f -> f.isDirectory && !f.name.endsWith(".tmp") }
            ?.sortedByDescending { it.lastModified() }.orEmpty()
        return outras.sortedByDescending { it.name == t.sha256 }
    }

    fun descarregado(ctx: Context, t: Template): Boolean =
        t.zip == null || t.sha256?.let { File(pastaDe(ctx, t), "$it/conteudo").isDirectory } == true

    fun limparCache(ctx: Context) {
        raiz(ctx).deleteRecursively()
    }

    /** Descarrega se for preciso. [fim] corre na thread principal; null = não foi possível. */
    fun abrir(ctx: Context, t: Template, fim: (TemplateAberto?) -> Unit) {
        val app = ctx.applicationContext
        executor.execute {
            val aberto = try {
                carregar(app, t)
            } catch (e: Exception) {
                Log.e("TemplateStore", "abrir ${t.id}", e)
                null
            }
            principal.post { fim(aberto) }
        }
    }

    private fun carregar(ctx: Context, t: Template): TemplateAberto {
        if (t.zip == null) {
            val ficheiros = t.files.map { it.copy() }
            val known = ProjectStorage.entriesOf(ficheiros, emptySet(), emptySet())
            return TemplateAberto(t, ProjectSnapshot(ficheiros, emptySet(), emptySet(), known, false), null)
        }
        if (!descarregado(ctx, t)) {
            try {
                descarregar(ctx, t)
            } catch (e: IOException) {
                if (versoes(ctx, t).isEmpty()) throw e // sem versão antiga para usar
            }
        }
        val conteudo = versoes(ctx, t).map { File(it, "conteudo") }.first { it.isDirectory }
        val snapshot = ProjectStorage.scan(conteudo) ?: throw IOException(tr("Template vazio", "Empty template"))
        if (snapshot.files.isEmpty()) throw IOException(tr("Template sem ficheiros de texto", "Template has no text files"))
        return TemplateAberto(t, snapshot, conteudo)
    }

    private fun descarregar(ctx: Context, t: Template) {
        val sha = t.sha256 ?: throw IOException(tr("Template sem sha256", "Template has no sha256"))
        if (!sha.matches(Regex("[0-9a-f]{64}"))) throw IOException(tr("sha256 inválido", "Invalid sha256"))
        val base = BuildConfig.UPDATE_BASE_URL.trimEnd('/') + "/"
        val url = URL(URL(base), t.zip)
        if (url.protocol != "https") throw IOException(tr("Só HTTPS", "HTTPS only"))

        val pasta = pastaDe(ctx, t).apply { mkdirs() }
        val zip = File.createTempFile("template", ".zip", ctx.cacheDir)
        val temporaria = File(pasta, "$sha.tmp")
        try {
            val con = url.openConnection() as HttpURLConnection
            con.connectTimeout = 10_000
            con.readTimeout = 20_000
            try {
                if (con.responseCode !in 200..299) throw IOException("HTTP ${con.responseCode}")
                con.inputStream.use { entrada ->
                    zip.outputStream().use { saida ->
                        val buffer = ByteArray(16 * 1024)
                        var total = 0L
                        while (true) {
                            val n = entrada.read(buffer)
                            if (n < 0) break
                            total += n
                            if (total > MAX_ZIP_BYTES) throw IOException(tr("ZIP demasiado grande", "ZIP too large"))
                            saida.write(buffer, 0, n)
                        }
                    }
                }
            } finally {
                con.disconnect()
            }
            if (TemplateZip.sha256(zip) != sha) throw IOException(tr("Ficheiro corrompido (sha256)", "Corrupted file (sha256)"))
            temporaria.deleteRecursively()
            TemplateZip.extrair(zip, temporaria)
            val destino = File(pasta, sha)
            destino.deleteRecursively()
            if (!temporaria.renameTo(destino)) throw IOException(tr("Não foi possível guardar", "Could not save"))
            pasta.listFiles()?.filter { it.name != sha }?.forEach { it.deleteRecursively() }
        } finally {
            zip.delete()
            temporaria.deleteRecursively()
        }
    }
}
