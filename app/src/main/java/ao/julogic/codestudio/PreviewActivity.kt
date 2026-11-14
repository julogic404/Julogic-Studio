package ao.julogic.codestudio

import android.os.Build
import android.os.Bundle
import android.view.View
import android.view.WindowInsets
import android.view.WindowInsetsController
import android.widget.Toast
import androidx.activity.OnBackPressedCallback
import androidx.appcompat.app.AppCompatActivity
import ao.julogic.codestudio.databinding.ActivityPreviewBinding
import ao.julogic.codestudio.preview.PreviewHost
import ao.julogic.codestudio.preview.PreviewWebViewClient

/**
 * Executa o projeto activo em ecrã inteiro (sem status bar / action bar).
 *
 * Recebe só o URL da página (`EXTRA_URL`); o conteúdo é servido pelo [PreviewHost.session]
 * publicado pelo editor, por isso não há limite de tamanho do Intent e imagens, fontes,
 * `fetch` e várias páginas funcionam como num servidor.
 *
 * Voltar: recua no histórico das páginas do projeto; sem histórico, exige duplo toque para sair.
 */
class PreviewActivity : AppCompatActivity() {

    companion object {
        const val EXTRA_URL = "extra_url"
        private const val DOUBLE_BACK_INTERVAL_MS = 2000L
    }

    private lateinit var binding: ActivityPreviewBinding
    private var lastBackPress = 0L

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityPreviewBinding.inflate(layoutInflater)
        setContentView(binding.root)
        enterFullscreen()

        val url = intent.getStringExtra(EXTRA_URL)
        if (url == null || PreviewHost.session == null) {
            // Acontece se o processo foi recriado: a sessão vive só em memória.
            Toast.makeText(this, "Pré-visualização indisponível. Execute outra vez a partir do editor.", Toast.LENGTH_LONG).show()
            finish()
            return
        }

        binding.webview.settings.apply {
            javaScriptEnabled = true
            domStorageEnabled = true
            allowFileAccess = false
            allowContentAccess = false
        }
        binding.webview.webViewClient = PreviewWebViewClient(this) { PreviewHost.session }
        binding.webview.loadUrl(url)

        onBackPressedDispatcher.addCallback(this, object : OnBackPressedCallback(true) {
            override fun handleOnBackPressed() {
                if (binding.webview.canGoBack()) {
                    binding.webview.goBack()
                    return
                }
                val now = System.currentTimeMillis()
                if (now - lastBackPress < DOUBLE_BACK_INTERVAL_MS) {
                    finish()
                } else {
                    lastBackPress = now
                    Toast.makeText(this@PreviewActivity, "Pressione novamente para sair", Toast.LENGTH_SHORT).show()
                }
            }
        })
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
