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

package ao.julogic.codestudio.apk

import ao.julogic.codestudio.util.tr
import android.widget.LinearLayout
import android.widget.EditText
import android.text.InputType
import android.provider.DocumentsContract
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.os.Environment
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.view.LayoutInflater
import android.view.View
import android.widget.ArrayAdapter
import android.widget.Spinner
import android.widget.Toast
import androidx.appcompat.app.AlertDialog
import androidx.core.content.FileProvider
import ao.julogic.codestudio.databinding.DialogCompilarBinding
import ao.julogic.codestudio.databinding.DialogProgressoApkBinding
import ao.julogic.codestudio.model.apk.FicheiroApk
import ao.julogic.codestudio.model.apk.GeradorApk
import ao.julogic.codestudio.model.apk.OpcoesApk
import ao.julogic.codestudio.util.AppDialog
import ao.julogic.codestudio.util.ProjectManager
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.io.File
import java.util.Locale
import java.util.concurrent.CancellationException
import java.util.concurrent.atomic.AtomicBoolean

/** Ecrã de opções e compilação da APK de um projeto guardado. */
object CompilarApk {

    private const val PREFS = "compilar_apk"
    private val APIS = listOf(21, 23, 24, 26, 28, 29, 30, 33, 34, 35)
    private val ORIENTACOES = listOf("auto" to tr("Automática", "Automatic"), "vertical" to tr("Vertical", "Vertical"), "horizontal" to tr("Horizontal", "Horizontal"))

    fun mostrar(
        ctx: Context,
        projeto: String,
        dir: File,
        inicio: String,
        aoExportarChave: () -> Unit,
        aoImportarChave: () -> Unit
    ) {
        val b = DialogCompilarBinding.inflate(LayoutInflater.from(ctx))
        val prefs = ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val antes = prefs.getString(dir.path, null)?.let { JSONObject(it) } ?: JSONObject()
        val sugestao = ProjectManager.slugify(projeto).replace(Regex("[^a-z0-9]"), "")
            .let { if (it.isEmpty() || !it[0].isLetter()) "app$it" else it }

        b.apkNome.setText(antes.optString("nome", projeto))
        b.apkPacote.setText(antes.optString("pacote", "ao.julogic.$sugestao"))
        b.apkVersao.setText(antes.optString("versao", "1.0"))
        b.apkCodigo.setText((antes.optInt("codigo", 0) + 1).toString())
        escolhas(b.apkMin, APIS.map { "API $it" }, APIS.indexOf(antes.optInt("min", 21)))
        escolhas(b.apkAlvo, APIS.map { "API $it" }, APIS.indexOf(antes.optInt("alvo", 35)))
        escolhas(b.apkOrientacao, ORIENTACOES.map { it.second },
            ORIENTACOES.indexOfFirst { it.first == antes.optString("orientacao", "auto") })
        b.apkInteiro.isChecked = antes.optBoolean("inteiro")
        b.apkLigado.isChecked = antes.optBoolean("ligado")

        val permissoes = listOf(
            "INTERNET" to b.permInternet, "ACCESS_NETWORK_STATE" to b.permRede, "CAMERA" to b.permCamara,
            "RECORD_AUDIO" to b.permMicrofone, "ACCESS_FINE_LOCATION" to b.permLocal, "VIBRATE" to b.permVibrar
        )
        val guardadas = antes.optString("permissoes", "INTERNET,ACCESS_NETWORK_STATE").split(',')
        permissoes.forEach { (nome, caixa) -> caixa.isChecked = nome in guardadas }

        val icone = File(dir, "icon.png")
        b.apkIcone.text = if (icone.isFile) tr("Ícone: icon.png do projeto", "Icon: the project's icon.png")
        else tr("Ícone: o padrão (ponha um icon.png na raiz do projeto para usar o seu)", "Icon: default (put an icon.png in the project root to use your own)")
        b.apkExportar.setOnClickListener { aoExportarChave() }
        b.apkImportar.setOnClickListener { aoImportarChave() }

        val dialogo = AppDialog.builder(ctx)
            .setTitle(tr("Compilar APK", "Build APK"))
            .setView(b.root)
            .setPositiveButton(tr("Compilar", "Build"), null)
            .setNegativeButton(tr("Cancelar", "Cancel"), null)
            .create()
        dialogo.show()
        dialogo.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener {
            val opcoes = OpcoesApk(
                nome = b.apkNome.text.toString().trim(),
                pacote = b.apkPacote.text.toString().trim(),
                versao = b.apkVersao.text.toString().trim(),
                codigo = b.apkCodigo.text.toString().toIntOrNull() ?: 0,
                minSdk = APIS[b.apkMin.selectedItemPosition],
                alvoSdk = APIS[b.apkAlvo.selectedItemPosition],
                permissoes = permissoes.filter { it.second.isChecked }.map { it.first }.toSet(),
                orientacao = ORIENTACOES[b.apkOrientacao.selectedItemPosition].first,
                ecraInteiro = b.apkInteiro.isChecked,
                ecraLigado = b.apkLigado.isChecked,
                inicio = inicio
            )
            val erro = GeradorApk.validar(opcoes)
            if (erro != null) {
                avisar(ctx, erro)
                return@setOnClickListener
            }
            dialogo.dismiss()
            compilar(ctx, dir, opcoes, icone)
        }
    }

    private fun escolhas(spinner: Spinner, nomes: List<String>, escolhida: Int) {
        spinner.adapter = ArrayAdapter(spinner.context, android.R.layout.simple_spinner_dropdown_item, nomes)
        spinner.setSelection(escolhida.coerceAtLeast(0))
    }

    private class Parado : CancellationException(tr("Compilação parada", "Build stopped"))

    /** Janela com o progresso, o registo de cada passo e a opção de parar. */
    private fun compilar(ctx: Context, dir: File, o: OpcoesApk, icone: File) {
        val b = DialogProgressoApkBinding.inflate(LayoutInflater.from(ctx))
        val dialogo = AppDialog.builder(ctx)
            .setTitle("A compilar ${o.nome}")
            .setView(b.root)
            .setCancelable(false)
            .setPositiveButton(tr("Instalar", "Install"), null)
            .setNegativeButton(tr("Parar", "Stop"), null)
            .setNeutralButton(tr("Copiar registo", "Copy log"), null)
            .create()
        dialogo.show()
        val instalarBotao = dialogo.getButton(AlertDialog.BUTTON_POSITIVE)
        val parar = dialogo.getButton(AlertDialog.BUTTON_NEGATIVE)
        instalarBotao.visibility = View.GONE
        b.root.keepScreenOn = true

        val app = ctx.applicationContext
        val principal = Handler(Looper.getMainLooper())
        val parado = AtomicBoolean(false)
        val inicio = SystemClock.elapsedRealtime()
        val registo = StringBuilder()

        // Pode ser chamado de qualquer thread
        fun passo(texto: String, percentagem: Int) {
            val linha = String.format(Locale.ROOT, "[%6.2fs] %s\n", (SystemClock.elapsedRealtime() - inicio) / 1000.0, texto)
            principal.post {
                registo.append(linha)
                b.progressoRegisto.append(linha)
                if (percentagem >= 0) {
                    b.progressoBarra.progress = percentagem
                    b.progressoEstado.text = "$percentagem%"
                }
                b.progressoRolo.post { b.progressoRolo.fullScroll(View.FOCUS_DOWN) }
            }
        }

        dialogo.getButton(AlertDialog.BUTTON_NEUTRAL).setOnClickListener {
            val area = ctx.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
            area.setPrimaryClip(ClipData.newPlainText("registo", registo.toString()))
            avisar(app, tr("Registo copiado", "Log copied"))
        }
        parar.setOnClickListener {
            parado.set(true)
            parar.isEnabled = false
            passo("A parar…", -1)
        }

        Thread({
            val resultado = runCatching {
                construir(app, dir, o, icone, ::passo) { if (parado.get()) throw Parado() }
            }
            principal.post {
                b.root.keepScreenOn = false
                parar.isEnabled = true
                parar.text = tr("Fechar", "Close")
                parar.setOnClickListener { try { dialogo.dismiss() } catch (_: Exception) { /* ecrã fechado */ } }
                resultado.onSuccess { apk ->
                    guardarOpcoes(app, dir, o)
                    passo(tr("APK pronta: ${apk.path}", "APK ready: ${apk.path}"), 100)
                    dialogo.setTitle(tr("APK pronta", "APK ready"))
                    instalarBotao.visibility = View.VISIBLE
                    instalarBotao.setOnClickListener { instalar(ctx, apk) }
                }.onFailure { erro ->
                    if (erro is Parado) {
                        dialogo.setTitle(tr("Compilação parada", "Build stopped"))
                        passo(tr("Parada. Nenhuma APK foi gravada.", "Stopped. No APK was written."), -1)
                    } else {
                        dialogo.setTitle(tr("A compilação falhou", "The build failed"))
                        passo("ERRO: ${erro.stackTraceToString().take(4000)}", -1)
                    }
                }
            }
        }, "compilar-apk").start()
    }

    private fun construir(
        ctx: Context,
        dir: File,
        o: OpcoesApk,
        icone: File,
        passo: (String, Int) -> Unit,
        verificar: () -> Unit
    ): File {
        val trabalho = File(ctx.cacheDir, "compilar").apply { mkdirs() }
        val modelo = File(trabalho, "modelo.apk")
        val porAssinar = File(trabalho, "por-assinar.apk")
        var parcial: File? = null
        try {
            passo("${o.pacote} ${o.versao} (${o.codigo}), API ${o.minSdk} a ${o.alvoSdk}", 0)
            passo(tr("Permissões: ${o.permissoes.joinToString().ifEmpty { "nenhuma" }}", "Permissions: ${o.permissoes.joinToString().ifEmpty { "none" }}"), 1)
            passo(tr("A extrair o modelo Android", "Extracting the Android template"), 2)
            ctx.assets.open("modelo/modelo.apk").use { entrada -> modelo.outputStream().use { entrada.copyTo(it) } }
            verificar()

            passo(tr("A procurar os ficheiros do projeto", "Looking for the project files"), 5)
            val ficheiros = dir.walkTopDown()
                .onEnter { verificar(); it == dir || (!it.name.startsWith(".") && it.name != "node_modules") }
                .filter { it.isFile && !it.name.startsWith(".") && !it.name.endsWith(".apk", ignoreCase = true) }
                .map { f -> FicheiroApk(f.relativeTo(dir).invariantSeparatorsPath) { f.readBytes() } }
                .toList()
            passo(tr("${ficheiros.size} ficheiros encontrados", "${ficheiros.size} files found"), 8)

            val imagem = if (icone.isFile) prepararIcone(icone) else null
            passo(if (imagem != null) tr("Ícone: icon.png", "Icon: icon.png") else tr("Ícone: padrão", "Icon: default"), 9)
            passo(tr("A escrever o manifesto e a empacotar", "Writing the manifest and packaging"), 10)
            GeradorApk.gerar(modelo, porAssinar, o, ficheiros, imagem) { i, caminho, bytes ->
                verificar()
                passo("+ $caminho (${tamanho(bytes.toLong())})", 10 + i * 70 / ficheiros.size)
            }
            verificar()

            val destino = File(
                Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS), "JulogicStudio"
            )
            check(destino.isDirectory || destino.mkdirs()) { tr("Não foi possível criar ${destino.path}", "Could not create ${destino.path}") }
            val apk = File(destino, "${ProjectManager.slugify(o.nome)}-${o.versao.replace(Regex("[^A-Za-z0-9._-]"), "_")}.apk")
            passo(tr("A preparar a chave de assinatura", "Preparing the signing key"), 82)
            val chave = ChaveAssinatura.obter(ctx)
            verificar()
            passo(tr("A assinar (${tamanho(porAssinar.length())}); pode demorar", "Signing (${tamanho(porAssinar.length())}); this may take a while"), 85)
            // Assina à parte: parar nunca deixa uma APK a meio nem apaga a anterior
            val temporario = File(destino, "${apk.name}.parte").also { parcial = it }
            chave.assinar(porAssinar, temporario, o.minSdk)
            verificar()
            apk.delete()
            check(temporario.renameTo(apk)) { tr("Não foi possível gravar ${apk.path}", "Could not write ${apk.path}") }
            passo(tr("Assinatura concluída (${tamanho(apk.length())})", "Signing finished (${tamanho(apk.length())})"), 98)
            return apk
        } finally {
            modelo.delete()
            porAssinar.delete()
            parcial?.delete()
        }
    }

    private fun tamanho(bytes: Long): String = when {
        bytes < 1024 -> "$bytes B"
        bytes < 1024 * 1024 -> "${bytes / 1024} KB"
        else -> String.format(Locale.ROOT, "%.1f MB", bytes / 1048576.0)
    }

    private fun prepararIcone(origem: File): ByteArray {
        val limites = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(origem.path, limites)
        val opcoes = BitmapFactory.Options().apply {
            var amostra = 1
            while (maxOf(limites.outWidth, limites.outHeight) / (amostra * 2) >= 192) amostra *= 2
            inSampleSize = amostra
        }
        val imagem = requireNotNull(BitmapFactory.decodeFile(origem.path, opcoes)) { tr("icon.png inválido", "Invalid icon.png") }
        val saida = ByteArrayOutputStream()
        Bitmap.createScaledBitmap(imagem, 192, 192, true).compress(Bitmap.CompressFormat.PNG, 100, saida)
        return saida.toByteArray()
    }

    private fun guardarOpcoes(ctx: Context, dir: File, o: OpcoesApk) {
        val json = JSONObject()
            .put("nome", o.nome).put("pacote", o.pacote).put("versao", o.versao).put("codigo", o.codigo)
            .put("min", o.minSdk).put("alvo", o.alvoSdk).put("orientacao", o.orientacao)
            .put("inteiro", o.ecraInteiro).put("ligado", o.ecraLigado)
            .put("permissoes", o.permissoes.joinToString(","))
        ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putString(dir.path, json.toString()).apply()
    }

    private fun instalar(ctx: Context, apk: File) {
        try {
            val uri = FileProvider.getUriForFile(ctx, "${ctx.packageName}.fileprovider", apk)
            ctx.startActivity(
                Intent(Intent.ACTION_VIEW)
                    .setDataAndType(uri, "application/vnd.android.package-archive")
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_GRANT_READ_URI_PERMISSION)
            )
        } catch (e: Exception) {
            avisar(ctx, tr("Abra a APK pelo gestor de ficheiros: ${apk.path}", "Open the APK with a file manager: ${apk.path}"))
        }
    }

    fun exportarChave(ctx: Context, destino: Uri) {
        val senha = campo(ctx, tr("Palavra-passe (mínimo 6 caracteres)", "Password (at least 6 characters)"), true)
        val repetir = campo(ctx, tr("Repetir a palavra-passe", "Repeat the password"), true)
        var gravada = false
        val dialogo = pedir(ctx, tr("Proteger a chave exportada", "Protect the exported key"), listOf(senha, repetir), tr("Exportar", "Export")) {
            val texto = senha.text.toString()
            require(texto.length >= 6) { tr("Use pelo menos 6 caracteres", "Use at least 6 characters") }
            require(texto == repetir.text.toString()) { tr("As palavras-passe não coincidem", "The passwords do not match") }
            val dados = ChaveAssinatura.exportar(ctx, texto.toCharArray())
            requireNotNull(ctx.contentResolver.openOutputStream(destino)).use { it.write(dados) }
            gravada = true
            avisar(ctx, tr("Chave exportada. Guarde o ficheiro e a palavra-passe: não há como recuperá-la.", "Key exported. Keep the file and the password: they cannot be recovered."))
        }
        // Cancelado: apaga o ficheiro vazio que o seletor já criou
        dialogo.setOnDismissListener {
            if (!gravada) runCatching { DocumentsContract.deleteDocument(ctx.contentResolver, destino) }
        }
    }

    fun importarChave(ctx: Context, origem: Uri) {
        val dados = try {
            requireNotNull(ctx.contentResolver.openInputStream(origem)).use { it.readBytes() }
        } catch (e: Exception) {
            avisar(ctx, tr("Não foi possível ler o ficheiro", "Could not read the file"))
            return
        }
        val senha = campo(ctx, tr("Palavra-passe do ficheiro", "File password"), true)
        val alias = campo(ctx, tr("Alias (opcional se só houver uma chave)", "Alias (optional if there is only one key)"), false)
        val senhaChave = campo(ctx, tr("Palavra-passe da chave (se for diferente)", "Key password (if different)"), true)
        pedir(ctx, tr("Importar (substitui a chave atual)", "Import (replaces the current key)"), listOf(senha, alias, senhaChave), tr("Importar", "Import")) {
            ChaveAssinatura.importar(
                ctx, dados, senha.text.toString().toCharArray(),
                alias.text.toString(), senhaChave.text.toString().toCharArray()
            )
            avisar(ctx, tr("Chave importada", "Key imported"))
        }
    }

    private fun campo(ctx: Context, dica: String, secreto: Boolean) = EditText(ctx).apply {
        hint = dica
        inputType = InputType.TYPE_CLASS_TEXT or
            if (secreto) InputType.TYPE_TEXT_VARIATION_PASSWORD else InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS
    }

    /** Diálogo que só fecha se [acao] não falhar. */
    private fun pedir(
        ctx: Context,
        titulo: String,
        campos: List<EditText>,
        botao: String,
        acao: () -> Unit
    ): AlertDialog {
        val caixa = LinearLayout(ctx).apply {
            orientation = LinearLayout.VERTICAL
            campos.forEach { addView(AppDialog.wrapInput(it)) }
        }
        val dialogo = AppDialog.builder(ctx)
            .setTitle(titulo)
            .setView(caixa)
            .setPositiveButton(botao, null)
            .setNegativeButton(tr("Cancelar", "Cancel"), null)
            .create()
        dialogo.show()
        dialogo.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener {
            try {
                acao()
                dialogo.dismiss()
            } catch (e: Exception) {
                avisar(ctx, e.message ?: tr("Não foi possível concluir", "Could not finish"))
            }
        }
        return dialogo
    }

    private fun avisar(ctx: Context, texto: String) = Toast.makeText(ctx, texto, Toast.LENGTH_LONG).show()
}
