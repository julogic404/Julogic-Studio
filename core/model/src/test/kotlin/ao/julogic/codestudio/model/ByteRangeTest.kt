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
import kotlin.test.assertTrue

class ByteRangeTest {
    private fun sat(header: String?, total: Long = 1000): ByteRange.Satisfiable =
        ByteRange.parse(header, total) as ByteRange.Satisfiable

    @Test fun `sem cabecalho ou formato desconhecido serve o ficheiro inteiro`() {
        assertTrue(ByteRange.parse(null, 1000) === ByteRange.None)
        assertTrue(ByteRange.parse("", 1000) === ByteRange.None)
        assertTrue(ByteRange.parse("items=0-10", 1000) === ByteRange.None)
        assertTrue(ByteRange.parse("bytes=abc", 1000) === ByteRange.None)
        assertTrue(ByteRange.parse("bytes=-", 1000) === ByteRange.None)
        assertTrue(ByteRange.parse("bytes=x-5", 1000) === ByteRange.None)
    }

    @Test fun `ficheiro vazio nunca devolve faixa`() {
        assertTrue(ByteRange.parse("bytes=0-", 0) === ByteRange.None)
    }

    @Test fun `faixa aberta no fim`() {
        val r = sat("bytes=0-")
        assertEquals(0L, r.start); assertEquals(999L, r.end); assertEquals(1000L, r.length)
        val r2 = sat("bytes=500-")
        assertEquals(500L, r2.start); assertEquals(999L, r2.end)
    }

    @Test fun `faixa fechada e cortada ao tamanho do ficheiro`() {
        val r = sat("bytes=10-19")
        assertEquals(10L, r.start); assertEquals(19L, r.end); assertEquals(10L, r.length)
        assertEquals(999L, sat("bytes=900-5000").end)
    }

    @Test fun `ultimos N bytes`() {
        val r = sat("bytes=-100")
        assertEquals(900L, r.start); assertEquals(999L, r.end)
        assertEquals(0L, sat("bytes=-5000").start) // mais que o ficheiro: tudo
    }

    @Test fun `espacos e maiusculas sao tolerados`() {
        val r = sat("  Bytes= 5 - 9 ")
        assertEquals(5L, r.start); assertEquals(9L, r.end)
    }

    @Test fun `inicio depois do fim do ficheiro e 416`() {
        assertTrue(ByteRange.parse("bytes=1000-", 1000) === ByteRange.Unsatisfiable)
        assertTrue(ByteRange.parse("bytes=5000-6000", 1000) === ByteRange.Unsatisfiable)
        assertTrue(ByteRange.parse("bytes=-0", 1000) === ByteRange.Unsatisfiable)
    }

    @Test fun `faixa invertida e varias faixas sao ignoradas`() {
        assertTrue(ByteRange.parse("bytes=50-10", 1000) === ByteRange.None)
        assertTrue(ByteRange.parse("bytes=0-10,20-30", 1000) === ByteRange.None)
    }
}

class PreviewRouterSpaTest {
    private fun router(vararg paths: String) = PreviewRouter(paths.map { PreviewFile(it, "x") })
    private val html = "text/html,application/xhtml+xml,application/xml;q=0.9,*/*;q=0.8"

    @Test fun `url limpo serve o html com o mesmo nome`() {
        val r = router("index.html", "sobre.html", "docs/guia.html")
        assertEquals("sobre.html", ((r.route("sobre")) as PreviewRouter.Route.Text).file.path)
        assertEquals("docs/guia.html", ((r.route("docs/guia")) as PreviewRouter.Route.Text).file.path)
    }

    @Test fun `pasta tem prioridade sobre url limpo`() {
        val r = router("pages/index.html", "pages.html")
        assertEquals("pages/index.html", ((r.route("pages")) as PreviewRouter.Route.Text).file.path)
    }

    @Test fun `url limpo nao se aplica a nomes com extensao`() {
        assertTrue(router("a.css.html").route("a.css") is PreviewRouter.Route.Disk)
    }

    @Test fun `navegacao sem extensao e candidata a fallback`() {
        assertTrue(PreviewRouter.isSpaCandidate("users/42", html))
        assertTrue(PreviewRouter.isSpaCandidate("/users/42/", html))
        assertTrue(PreviewRouter.isSpaCandidate("", html))
    }

    @Test fun `pedidos de recursos nao caem no fallback`() {
        assertTrue(!PreviewRouter.isSpaCandidate("img/logo.png", html))
        assertTrue(!PreviewRouter.isSpaCandidate("js/app.js", html))
        assertTrue(!PreviewRouter.isSpaCandidate("users/john.doe", html))
        // fetch()/XHR/<img>/<script> enviam Accept sem text/html
        assertTrue(!PreviewRouter.isSpaCandidate("api/users", "*/*"))
        assertTrue(!PreviewRouter.isSpaCandidate("api/users", "application/json"))
        assertTrue(!PreviewRouter.isSpaCandidate("users/42", null))
    }
}
