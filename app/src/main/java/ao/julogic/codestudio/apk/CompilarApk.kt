package ao.julogic.codestudio.apk

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.os.Environment
import android.os.Handler
import android.os.Looper
import android.view.LayoutInflater
import android.widget.ArrayAdapter
import android.widget.Spinner
import android.widget.Toast
import androidx.appcompat.app.AlertDialog
import androidx.core.content.FileProvider
import ao.julogic.codestudio.databinding.DialogCompilarBinding
import ao.julogic.codestudio.model.apk.FicheiroApk
import ao.julogic.codestudio.model.apk.GeradorApk
import ao.julogic.codestudio.model.apk.OpcoesApk
import ao.julogic.codestudio.util.AppDialog
import ao.julogic.codestudio.util.ProjectManager
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.io.File

/** Ecrã de opções e compilação da APK de um projeto guardado. */
object CompilarApk {

    private const val PREFS = "compilar_apk"
    private val APIS = listOf(21, 23, 24, 26, 28, 29, 30, 33, 34, 35)
    private val ORIENTACOES = listOf("auto" to "Automática", "vertical" to "Vertical", "horizontal" to "Horizontal")

    private fun ficheiroChave(ctx: Context) = File(ctx.filesDir, "chaves/julogic.p12")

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
        b.apkIcone.text = if (icone.isFile) "Ícone: icon.png do projeto"
        else "Ícone: o padrão (ponha um icon.png na raiz do projeto para usar o seu)"
        b.apkExportar.setOnClickListener { aoExportarChave() }
        b.apkImportar.setOnClickListener { aoImportarChave() }

        val dialogo = AppDialog.builder(ctx)
            .setTitle("Compilar APK")
            .setView(b.root)
            .setPositiveButton("Compilar", null)
            .setNegativeButton("Cancelar", null)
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

    private fun compilar(ctx: Context, dir: File, o: OpcoesApk, icone: File) {
        val espera = AppDialog.loading(ctx, "A compilar", o.nome)
        espera.show()
        val app = ctx.applicationContext
        val principal = Handler(Looper.getMainLooper())
        Thread({
            val resultado = runCatching { construir(app, dir, o, icone) }
            principal.post {
                try { espera.dismiss() } catch (_: Exception) { /* o ecrã já foi fechado */ }
                resultado.onSuccess { apk ->
                    guardarOpcoes(app, dir, o)
                    concluido(ctx, apk)
                }.onFailure {
                    avisar(app, "Falhou: ${it.message ?: it.javaClass.simpleName}")
                }
            }
        }, "compilar-apk").start()
    }

    private fun construir(ctx: Context, dir: File, o: OpcoesApk, icone: File): File {
        val trabalho = File(ctx.cacheDir, "compilar").apply { mkdirs() }
        val modelo = File(trabalho, "modelo.apk")
        val porAssinar = File(trabalho, "por-assinar.apk")
        try {
            ctx.assets.open("modelo/modelo.apk").use { entrada -> modelo.outputStream().use { entrada.copyTo(it) } }
            val ficheiros = dir.walkTopDown()
                .onEnter { it == dir || (!it.name.startsWith(".") && it.name != "node_modules") }
                .filter { it.isFile && !it.name.startsWith(".") && !it.name.endsWith(".apk", ignoreCase = true) }
                .map { f -> FicheiroApk(f.relativeTo(dir).invariantSeparatorsPath) { f.readBytes() } }
                .toList()
            GeradorApk.gerar(modelo, porAssinar, o, ficheiros, if (icone.isFile) prepararIcone(icone) else null)

            val destino = File(
                Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS), "JulogicStudio"
            )
            check(destino.isDirectory || destino.mkdirs()) { "Não foi possível criar ${destino.path}" }
            val apk = File(destino, "${ProjectManager.slugify(o.nome)}-${o.versao.replace(Regex("[^A-Za-z0-9._-]"), "_")}.apk")
            ChaveAssinatura.obter(ficheiroChave(ctx)).assinar(porAssinar, apk, o.minSdk)
            return apk
        } finally {
            modelo.delete()
            porAssinar.delete()
        }
    }

    private fun prepararIcone(origem: File): ByteArray {
        val limites = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(origem.path, limites)
        val opcoes = BitmapFactory.Options().apply {
            var amostra = 1
            while (maxOf(limites.outWidth, limites.outHeight) / (amostra * 2) >= 192) amostra *= 2
            inSampleSize = amostra
        }
        val imagem = requireNotNull(BitmapFactory.decodeFile(origem.path, opcoes)) { "icon.png inválido" }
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

    private fun concluido(ctx: Context, apk: File) {
        try {
            AppDialog.builder(ctx)
                .setTitle("APK pronta")
                .setMessage(apk.path)
                .setPositiveButton("Instalar") { _, _ -> instalar(ctx, apk) }
                .setNegativeButton("Fechar", null)
                .show()
        } catch (_: Exception) {
            avisar(ctx.applicationContext, "APK guardada em ${apk.path}")
        }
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
            avisar(ctx, "Abra a APK pelo gestor de ficheiros: ${apk.path}")
        }
    }

    fun exportarChave(ctx: Context, destino: Uri) {
        try {
            ChaveAssinatura.obter(ficheiroChave(ctx))
            requireNotNull(ctx.contentResolver.openOutputStream(destino)).use { saida ->
                ficheiroChave(ctx).inputStream().use { it.copyTo(saida) }
            }
            avisar(ctx, "Chave exportada (palavra-passe: ${ChaveAssinatura.SENHA}). Guarde-a em segurança.")
        } catch (e: Exception) {
            avisar(ctx, "Erro ao exportar: ${e.message}")
        }
    }

    fun importarChave(ctx: Context, origem: Uri) {
        try {
            val dados = requireNotNull(ctx.contentResolver.openInputStream(origem)).use { it.readBytes() }
            ChaveAssinatura.abrir(dados) // valida antes de substituir
            ficheiroChave(ctx).apply { parentFile?.mkdirs() }.writeBytes(dados)
            avisar(ctx, "Chave importada")
        } catch (e: Exception) {
            avisar(ctx, "Este ficheiro não é uma chave do JuLogic Studio")
        }
    }

    private fun avisar(ctx: Context, texto: String) = Toast.makeText(ctx, texto, Toast.LENGTH_LONG).show()
}
