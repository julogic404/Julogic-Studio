package ao.julogic.codestudio

import android.annotation.SuppressLint
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.view.Gravity
import android.view.KeyEvent
import android.view.MotionEvent
import android.view.View
import android.view.ViewConfiguration
import android.widget.FrameLayout
import android.widget.TextView
import android.view.WindowInsets
import android.view.WindowInsetsController
import android.widget.Toast
import androidx.activity.OnBackPressedCallback
import androidx.appcompat.app.AppCompatActivity
import ao.julogic.codestudio.databinding.ActivityPreviewBinding
import ao.julogic.codestudio.preview.PreviewHost
import ao.julogic.codestudio.preview.PreviewWebViewClient
import ao.julogic.codestudio.preview.TelaCheiaChrome
import kotlin.math.hypot

/**
 * Executa o projeto activo em ecrã inteiro (sem status bar / action bar).
 *
 * Recebe só o URL da página (`EXTRA_URL`); o conteúdo é servido pelo [PreviewHost.session]
 * publicado pelo editor, por isso não há limite de tamanho do Intent e imagens, fontes,
 * `fetch` e várias páginas funcionam como num servidor.
 *
 * Voltar: recua no histórico das páginas do projeto; sem histórico, exige duplo toque para sair.
 * Pressão prolongada em Voltar sai de imediato.
 */
class PreviewActivity : AppCompatActivity() {

    companion object {
        const val EXTRA_URL = "extra_url"
        private const val DOUBLE_BACK_INTERVAL_MS = 2000L
    }

    private lateinit var binding: ActivityPreviewBinding
    private var lastBackPress = 0L
    private var telaCheia: TelaCheiaChrome? = null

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
        val chrome = TelaCheiaChrome(this, gerirBarras = false)
        telaCheia = chrome
        binding.webview.webChromeClient = chrome
        binding.webview.loadUrl(url)

        if (navegacaoPorGestos()) mostrarBotaoVoltar()
        Toast.makeText(this, "Mantenha Voltar premido para sair", Toast.LENGTH_SHORT).show()

        onBackPressedDispatcher.addCallback(this, object : OnBackPressedCallback(true) {
            override fun handleOnBackPressed() = voltar()
        })
    }

    private fun voltar() {
        if (telaCheia?.sair() == true) return
        if (binding.webview.canGoBack()) {
            binding.webview.goBack()
            return
        }
        val now = System.currentTimeMillis()
        if (now - lastBackPress < DOUBLE_BACK_INTERVAL_MS) {
            finish()
        } else {
            lastBackPress = now
            Toast.makeText(this, "Pressione novamente para sair", Toast.LENGTH_SHORT).show()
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

    private fun navegacaoPorGestos(): Boolean =
        Settings.Secure.getInt(contentResolver, "navigation_mode", 0) == 2

    /**
     * Com gestos não existe botão voltar para premir: mostra um, discreto e arrastável.
     * Toque = voltar; pressão prolongada = sair.
     */
    @SuppressLint("ClickableViewAccessibility")
    private fun mostrarBotaoVoltar() {
        val dp = resources.displayMetrics.density
        val botao = TextView(this).apply {
            text = "‹"
            textSize = 24f
            gravity = Gravity.CENTER
            setTextColor(Color.WHITE)
            contentDescription = "Voltar. Pressão prolongada para sair"
            background = GradientDrawable().apply {
                shape = GradientDrawable.OVAL
                setColor(0x66000000)
            }
        }
        val lado = (40 * dp).toInt()
        (binding.root as FrameLayout).addView(botao, FrameLayout.LayoutParams(lado, lado).apply {
            leftMargin = (8 * dp).toInt()
            topMargin = (32 * dp).toInt()
        })
        botao.setOnClickListener { voltar() }
        botao.setOnLongClickListener { finish(); true }

        val folga = ViewConfiguration.get(this).scaledTouchSlop
        var inicioX = 0f
        var inicioY = 0f
        var desvioX = 0f
        var desvioY = 0f
        var aArrastar = false
        botao.setOnTouchListener { v, e ->
            when (e.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    inicioX = e.rawX
                    inicioY = e.rawY
                    desvioX = v.x - e.rawX
                    desvioY = v.y - e.rawY
                    aArrastar = false
                }
                MotionEvent.ACTION_MOVE -> {
                    if (!aArrastar && hypot(e.rawX - inicioX, e.rawY - inicioY) > folga) {
                        aArrastar = true
                        v.cancelLongPress()
                        v.isPressed = false
                    }
                    if (aArrastar) {
                        v.x = (e.rawX + desvioX).coerceIn(0f, (binding.root.width - v.width).toFloat())
                        v.y = (e.rawY + desvioY).coerceIn(0f, (binding.root.height - v.height).toFloat())
                    }
                }
            }
            aArrastar // ao arrastar, não conta como toque
        }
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
