package ao.julogic.codestudio.preview

import android.webkit.CookieManager
import android.webkit.WebStorage
import android.webkit.WebView

/**
 * Apaga os dados que o projeto guardou no WebView (o origin é próprio de cada projeto,
 * por isso nada de outros projetos é afectado).
 */
object SiteData {

    /**
     * Apaga localStorage, sessionStorage, IndexedDB/Web SQL e cookies do origin da [session].
     * [onDone] corre na thread principal quando terminar; a seguir convém recarregar a página.
     *
     * localStorage/sessionStorage são limpos primeiro a partir da própria página (a cópia em
     * memória do renderer, que de outro modo poderia ser gravada de volta).
     */
    fun clear(webView: WebView, session: PreviewSession, onDone: () -> Unit) {
        webView.evaluateJavascript("try{localStorage.clear();sessionStorage.clear()}catch(e){}") {
            WebStorage.getInstance().deleteOrigin("https://" + session.domain)
            clearCookies(session)
            onDone()
        }
    }

    /** Só vê cookies com Path=/ (o que getCookie devolve para a raiz): é o caso comum. */
    private fun clearCookies(session: PreviewSession) {
        val manager = CookieManager.getInstance()
        val url = session.baseUrl
        val header = manager.getCookie(url) ?: return
        for (pair in header.split(';')) {
            val name = pair.substringBefore('=').trim()
            if (name.isEmpty()) continue
            manager.setCookie(url, "$name=; Max-Age=0; Expires=Thu, 01 Jan 1970 00:00:00 GMT; Path=/")
        }
        manager.flush()
    }
}
