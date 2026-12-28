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

package ao.julogic.codestudio.preview

import android.app.Activity
import android.graphics.Color
import android.view.View
import android.view.ViewGroup
import android.webkit.WebChromeClient
import android.webkit.WebView
import android.widget.FrameLayout
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat

/**
 * Permite `element.requestFullscreen()` no WebView (vídeos, jogos). Sem isto o JavaScript
 * recebe «Fullscreen is not supported».
 *
 * @param gerirBarras esconder/repor as barras do sistema (desligar se o ecrã já é imersivo).
 */
class TelaCheiaChrome(
    private val activity: Activity,
    private val gerirBarras: Boolean,
) : WebChromeClient() {

    /** Progresso do carregamento da página (0–100). */
    var aoProgresso: ((Int) -> Unit)? = null

    private var vista: View? = null
    private var resposta: CustomViewCallback? = null

    override fun onProgressChanged(view: WebView, newProgress: Int) {
        aoProgresso?.invoke(newProgress)
    }

    override fun onShowCustomView(view: View, callback: CustomViewCallback) {
        if (vista != null) {
            callback.onCustomViewHidden()
            return
        }
        vista = view
        resposta = callback
        view.setBackgroundColor(Color.BLACK)
        view.isClickable = true // os toques não passam para o que está por baixo
        (activity.window.decorView as ViewGroup).addView(
            view,
            FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT),
        )
        if (gerirBarras) barras().apply {
            systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
            hide(WindowInsetsCompat.Type.systemBars())
        }
    }

    override fun onHideCustomView() {
        sair()
    }

    /** Sai do ecrã inteiro. Devolve false se não estava nele. */
    fun sair(): Boolean {
        val atual = vista ?: return false
        vista = null
        (atual.parent as? ViewGroup)?.removeView(atual)
        if (gerirBarras) barras().show(WindowInsetsCompat.Type.systemBars())
        resposta?.onCustomViewHidden()
        resposta = null
        return true
    }

    private fun barras() = WindowCompat.getInsetsController(activity.window, activity.window.decorView)
}
