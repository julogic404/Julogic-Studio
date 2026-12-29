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

package ao.julogic.codestudio

import ao.julogic.codestudio.util.tr
import android.annotation.SuppressLint
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.SharedPreferences
import android.os.Build
import android.os.Bundle
import android.view.KeyEvent
import android.view.View
import android.view.WindowInsets
import android.view.WindowInsetsController
import android.webkit.JavascriptInterface
import android.webkit.WebSettings
import android.webkit.WebView
import android.widget.PopupMenu
import android.widget.Toast
import androidx.activity.OnBackPressedCallback
import androidx.appcompat.app.AppCompatActivity
import ao.julogic.codestudio.databinding.ActivityPreviewBinding
import ao.julogic.codestudio.preview.PreviewHost
import ao.julogic.codestudio.preview.PreviewWebViewClient
import ao.julogic.codestudio.preview.TelaCheiaChrome

/**
 * Executa o projeto activo em ecrã inteiro, com uma barra de navegador.
 *
 * Recebe só o URL da página (`EXTRA_URL`); o conteúdo é servido pelo [PreviewHost.session]
 * publicado pelo editor, por isso não há limite de tamanho do Intent e imagens, fontes,
 * `fetch` e várias páginas funcionam como num servidor.
 *
 * Gestos: arrastar para a direita volta, para a esquerda avança, para baixo no topo recarrega.
 * Voltar do sistema: recua no histórico; sem histórico, duplo toque sai. Premido, sai logo.
 */
class PreviewActivity : AppCompatActivity() {

    companion object {
        const val EXTRA_URL = "extra_url"
        private const val DOUBLE_BACK_INTERVAL_MS = 2000L
        private const val PREF_COMPUTADOR = "vista_computador"
        private const val PREF_GESTOS = "gestos"
        private const val LARGURA_COMPUTADOR = 1280
    }

    private lateinit var binding: ActivityPreviewBinding
    private lateinit var prefs: SharedPreferences
    private var lastBackPress = 0L
    private var telaCheia: TelaCheiaChrome? = null
    private var inicio = ""
    private var agenteTelemovel = ""

    private val computador get() = prefs.getBoolean(PREF_COMPUTADOR, false)

    @Volatile private var gestos = true

    @SuppressLint("SetJavaScriptEnabled")
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        ao.julogic.codestudio.model.IdiomaModelo.ingles = ao.julogic.codestudio.util.tr("pt", "en") == "en"
        binding = ActivityPreviewBinding.inflate(layoutInflater)
        setContentView(binding.root)
        enterFullscreen()

        val url = intent.getStringExtra(EXTRA_URL)
        if (url == null || PreviewHost.session == null) {
            // Acontece se o processo foi recriado: a sessão vive só em memória.
            Toast.makeText(this, tr("Pré-visualização indisponível. Execute outra vez a partir do editor.", "Preview unavailable. Run it again from the editor."), Toast.LENGTH_LONG).show()
            finish()
            return
        }
        inicio = url
        prefs = getSharedPreferences("navegador", Context.MODE_PRIVATE)
        gestos = prefs.getBoolean(PREF_GESTOS, true)

        val web = binding.webview
        web.settings.apply {
            javaScriptEnabled = true
            domStorageEnabled = true
            allowFileAccess = false
            allowContentAccess = false
            setSupportZoom(true)
            builtInZoomControls = true
            displayZoomControls = false
        }
        agenteTelemovel = web.settings.userAgentString
        aplicarVista(web.settings)

        val scriptGestos = assets.open("navegacao/gestos.js").bufferedReader().use { it.readText() }
        web.addJavascriptInterface(Navegacao(), "JLNavegacao")
        web.webViewClient = object : PreviewWebViewClient(this, { PreviewHost.session }) {
            override fun doUpdateVisitedHistory(view: WebView, url: String, isReload: Boolean) {
                binding.endereco.text = url
            }

            override fun onPageFinished(view: WebView, url: String) {
                view.evaluateJavascript(scriptGestos, null)
                if (computador) forcarLargura(view)
            }
        }
        val chrome = TelaCheiaChrome(this, gerirBarras = false)
        chrome.aoProgresso = { p ->
            binding.progresso.progress = p
            binding.progresso.visibility = if (p < 100) View.VISIBLE else View.INVISIBLE
        }
        telaCheia = chrome
        web.webChromeClient = chrome
        binding.endereco.text = url
        web.loadUrl(url)

        binding.btnFechar.setOnClickListener { finish() }
        binding.btnRecarregar.setOnClickListener { web.reload() }
        binding.btnOpcoes.setOnClickListener { mostrarOpcoes(it) }
        binding.endereco.setOnClickListener { copiarEndereco() }

        onBackPressedDispatcher.addCallback(this, object : OnBackPressedCallback(true) {
            override fun handleOnBackPressed() = voltar()
        })
    }

    private fun voltar() {
        if (telaCheia?.sair() == true) return
        if (binding.barra.visibility != View.VISIBLE) {
            binding.barra.visibility = View.VISIBLE
            return
        }
        if (binding.webview.canGoBack()) {
            binding.webview.goBack()
            return
        }
        val now = System.currentTimeMillis()
        if (now - lastBackPress < DOUBLE_BACK_INTERVAL_MS) {
            finish()
        } else {
            lastBackPress = now
            Toast.makeText(this, tr("Pressione novamente para sair", "Press again to exit"), Toast.LENGTH_SHORT).show()
        }
    }

    /** Navegação por botões: manter Voltar premido fecha em qualquer página. */
    override fun onKeyLongPress(keyCode: Int, event: KeyEvent?): Boolean {
        if (keyCode == KeyEvent.KEYCODE_BACK) {
            finish()
            return true
        }
        return super.onKeyLongPress(keyCode, event)
    }

    /** Chamado por `navegacao/gestos.js`, numa thread do WebView. */
    private inner class Navegacao {
        @JavascriptInterface
        fun voltar() = agir { if (canGoBack()) goBack() }

        @JavascriptInterface
        fun avancar() = agir { if (canGoForward()) goForward() }

        @JavascriptInterface
        fun recarregar() = agir { reload() }

        private fun agir(acao: WebView.() -> Unit) {
            if (gestos) runOnUiThread { if (!isFinishing) binding.webview.acao() }
        }
    }

    private fun mostrarOpcoes(ancora: View) {
        val web = binding.webview
        PopupMenu(this, ancora).apply {
            fun item(texto: String, ativo: Boolean = true, acao: () -> Unit) =
                menu.add(texto).apply {
                    isEnabled = ativo
                    setOnMenuItemClickListener { acao(); true }
                }
            item("← Voltar", web.canGoBack()) { web.goBack() }
            item(tr("Avançar →", "Forward →"), web.canGoForward()) { web.goForward() }
            item(tr("Página inicial", "Home page")) { web.loadUrl(inicio) }
            item(tr("Vista de computador", "Desktop view")) {
                prefs.edit().putBoolean(PREF_COMPUTADOR, !computador).apply()
                aplicarVista(web.settings)
                web.reload()
            }.apply { isCheckable = true; isChecked = computador }
            item(tr("Gestos de navegação", "Navigation gestures")) {
                gestos = !gestos
                prefs.edit().putBoolean(PREF_GESTOS, gestos).apply()
            }.apply { isCheckable = true; isChecked = gestos }
            item(tr("Ocultar barra", "Hide bar")) {
                binding.barra.visibility = View.GONE
                Toast.makeText(this@PreviewActivity, tr("Prima Voltar para mostrar a barra", "Press Back to show the bar"), Toast.LENGTH_SHORT).show()
            }
            item(tr("Copiar endereço", "Copy address")) { copiarEndereco() }
            show()
        }
    }

    private fun aplicarVista(definicoes: WebSettings) {
        val pc = computador
        definicoes.useWideViewPort = pc
        definicoes.loadWithOverviewMode = pc
        definicoes.userAgentString = if (!pc) agenteTelemovel else {
            val versao = Regex("Chrome/[0-9.]+").find(agenteTelemovel)?.value ?: "Chrome/120.0.0.0"
            "Mozilla/5.0 (X11; Linux x86_64) AppleWebKit/537.36 (KHTML, like Gecko) $versao Safari/537.36"
        }
    }

    /** As páginas pedem `width=device-width`; na vista de computador troca-se por uma largura fixa. */
    private fun forcarLargura(web: WebView) {
        web.evaluateJavascript(
            "(function(){var m=document.querySelector('meta[name=viewport]');" +
                "if(!m){m=document.createElement('meta');m.name='viewport';document.head.appendChild(m);}" +
                "m.content='width=$LARGURA_COMPUTADOR';})()",
            null
        )
    }

    private fun copiarEndereco() {
        val area = getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        area.setPrimaryClip(ClipData.newPlainText("url", binding.endereco.text))
        Toast.makeText(this, tr("Endereço copiado", "Address copied"), Toast.LENGTH_SHORT).show()
    }

    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        if (hasFocus) enterFullscreen() // o menu pode trazer as barras de volta
    }

    override fun onDestroy() {
        if (::binding.isInitialized) {
            binding.webview.stopLoading()
            binding.webview.destroy()
        }
        super.onDestroy()
    }
    @Suppress("DEPRECATION")
    private fun enterFullscreen() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            window.setDecorFitsSystemWindows(false)
            window.insetsController?.let {
                it.hide(WindowInsets.Type.statusBars() or WindowInsets.Type.navigationBars())
                it.systemBarsBehavior = WindowInsetsController.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
            }
        } else {
            window.decorView.systemUiVisibility = (
                View.SYSTEM_UI_FLAG_FULLSCREEN
                    or View.SYSTEM_UI_FLAG_HIDE_NAVIGATION
                    or View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY
                    or View.SYSTEM_UI_FLAG_LAYOUT_STABLE
                    or View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN
                    or View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION
                )
        }
    }
}
