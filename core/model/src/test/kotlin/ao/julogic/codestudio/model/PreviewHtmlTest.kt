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

package ao.julogic.codestudio.model

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class PreviewHtmlTest {
    private val console = PreviewScripts.CONSOLE

    private fun f(path: String) = PreviewFile(path, "")

    private fun prepare(html: String, htmlPath: String, vararg others: String) =
        PreviewHtml.prepare(html, htmlPath, listOf(f(htmlPath)) + others.map { f(it) }, console)

    @Test fun `console entra logo a seguir ao head e nao desloca linhas`() {
        val html = "<!DOCTYPE html>\n<html>\n<head>\n<meta charset=\"utf-8\">\n</head>\n<body>\n<p>x</p>\n</body>\n</html>"
        val out = prepare(html, "index.html").html
        assertTrue(out.contains("<head><script>"))
        assertEquals(html.count { it == '\n' }, out.count { it == '\n' })
    }

    @Test fun `header nao e confundido com head`() {
        val out = prepare("<html><body><header>x</header></body></html>", "index.html").html
        assertTrue(out.startsWith("<html><script>"))
    }

    @Test fun `sem html nem head o script vai para o inicio`() {
        assertTrue(prepare("<p>ola</p>", "index.html").html.startsWith("<script>"))
    }

    @Test fun `css e js nao referenciados da mesma pasta sao incluidos com aviso`() {
        val html = "<html><head>\n<link rel=\"stylesheet\" href=\"style.css\">\n</head><body>\n<p>x</p>\n</body></html>"
        val r = prepare(html, "index.html", "style.css", "main.js", "extra.css")
        assertEquals(2, r.notes.size)
        assertTrue(r.html.contains("<script src=\"main.js\"></script></body>"))
        assertTrue(r.html.contains("<link rel=\"stylesheet\" href=\"extra.css\"></head>"))
        assertFalse(r.html.contains("href=\"style.css\"></head>")) // o referenciado não é duplicado
        assertTrue(r.html.contains("console.warn("))
        assertEquals(html.count { it == '\n' }, r.html.count { it == '\n' })
    }

    @Test fun `ficheiros referenciados nao geram aviso`() {
        val html = "<html><head><link href='css/a.css' rel='stylesheet'></head><body><script src=\"./js/app.js\"></script></body></html>"
        val r = prepare(html, "index.html", "css/a.css", "js/app.js")
        assertTrue(r.notes.isEmpty())
        assertFalse(r.html.contains("console.warn("))
    }

    @Test fun `so considera ficheiros da mesma pasta do html`() {
        val r = prepare("<html><head></head><body></body></html>", "pages/about.html", "style.css", "pages/extra.js", "other/x.js")
        assertEquals(1, r.notes.size)
        assertTrue(r.notes[0].contains("extra.js"))
    }

    @Test fun `referencias relativas a pasta do html contam como referenciadas`() {
        val html = "<html><head><link rel=\"stylesheet\" href=\"../css/a.css\"></head><body></body></html>"
        val r = prepare(html, "pages/about.html", "css/a.css")
        assertTrue(r.notes.isEmpty())
        assertEquals(setOf("css/a.css"), PreviewHtml.referencedPaths(html, "pages"))
    }

    @Test fun `ignora cdn e links que nao sao stylesheet`() {
        val html = "<link rel=\"icon\" href=\"favicon.ico\"><link rel=\"stylesheet\" href=\"https://cdn.x.com/a.css\">" +
            "<script src=\"//cdn.x.com/a.js\"></script><script src=\"local.js?v=3\"></script>"
        assertEquals(setOf("local.js"), PreviewHtml.referencedPaths(html, ""))
    }

    @Test fun `nomes com espacos sao codificados no url`() {
        val r = prepare("<html><head></head><body></body></html>", "index.html", "Meu Estilo.css")
        assertTrue(r.html.contains("href=\"Meu%20Estilo.css\""))
    }

    @Test fun `notas informativas extra vao para console_info`() {
        val r = PreviewHtml.prepare(
            "<html><head></head><body></body></html>", "index.html",
            listOf(f("index.html")), console, extraInfo = listOf("Rota «/users/42» sem ficheiro")
        )
        assertTrue(r.html.contains(";console.info("))
        assertTrue(r.html.contains("Rota «/users/42» sem ficheiro"))
        assertFalse(r.html.contains("console.warn("))
        assertTrue(r.notes.isEmpty()) // info não conta como aviso de compatibilidade
    }

    @Test fun `script dentro de aviso nao fecha a tag da consola`() {
        val r = prepare("<html><head></head><body></body></html>", "index.html", "main.js")
        val firstClose = r.html.indexOf("</script>")
        val injected = r.html.substring(r.html.indexOf("<script>"), firstClose)
        assertTrue(injected.endsWith(")"))          // terminou no fim do último console.warn(...)
        assertTrue(injected.contains("<\\/script>")) // o "</script>" do aviso foi escapado
    }
}

class PreviewScriptsTest {
    @Test fun `script da consola e seguro para injectar`() {
        val js = PreviewScripts.CONSOLE
        assertFalse(js.contains('\n') || js.contains('\r'))          // não desloca linhas
        assertFalse(js.contains("</script", ignoreCase = true))      // não fecha a tag
        assertEquals(js.count { it == '{' }, js.count { it == '}' })
        assertEquals(js.count { it == '(' }, js.count { it == ')' })
        assertTrue(js.contains("window.AndroidConsole"))             // protegido: sem bridge não lança
    }
}
