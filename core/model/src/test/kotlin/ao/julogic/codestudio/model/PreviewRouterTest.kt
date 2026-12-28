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
import kotlin.test.assertNull
import kotlin.test.assertTrue

class PreviewRouterTest {
    private fun router(vararg paths: String) = PreviewRouter(paths.map { PreviewFile(it, "conteudo:$it") })

    private fun PreviewRouter.textPath(request: String): String? =
        (route(request) as? PreviewRouter.Route.Text)?.file?.path

    @Test fun `raiz serve index_html`() {
        val r = router("index.html", "css/a.css")
        assertEquals("index.html", r.textPath(""))
        assertEquals("index.html", r.textPath("/"))
    }

    @Test fun `raiz sem index serve o html mais raso`() {
        assertEquals("home.html", router("pages/x.html", "home.html").textPath(""))
        assertNull(router("css/a.css").textPath(""))
    }

    @Test fun `ficheiros de texto vem da memoria`() {
        val r = router("index.html", "css/a.css")
        assertEquals("css/a.css", r.textPath("css/a.css"))
        assertEquals("css/a.css", r.textPath("/css/a.css"))
    }

    @Test fun `maiusculas diferentes resolvem quando nao ha ambiguidade`() {
        assertEquals("css/a.css", router("css/a.css").textPath("CSS/A.CSS"))
    }

    @Test fun `nomes que so diferem em maiusculas nao se confundem`() {
        val r = router("A.js", "a.js")
        assertEquals("A.js", r.textPath("A.js"))
        assertEquals("a.js", r.textPath("a.js"))
        assertTrue(r.route("A.JS") is PreviewRouter.Route.Disk) // ambíguo: não adivinha
    }

    @Test fun `pasta serve o seu index_html`() {
        val r = router("index.html", "pages/index.html", "pages/about.html")
        assertEquals("pages/index.html", r.textPath("pages/"))
        assertEquals("pages/index.html", r.textPath("pages"))
    }

    @Test fun `pasta sem index e 404`() {
        val r = router("css/a.css", "index.html")
        assertTrue(r.route("css/") is PreviewRouter.Route.NotFound)
        assertTrue(r.route("css") is PreviewRouter.Route.NotFound)
    }

    @Test fun `o que nao e texto do projeto vai para o disco`() {
        val route = router("index.html").route("img/logo.png")
        assertTrue(route is PreviewRouter.Route.Disk)
        assertEquals("img/logo.png", (route as PreviewRouter.Route.Disk).path)
    }

    @Test fun `caminhos perigosos ou reservados sao 404`() {
        val r = router("index.html")
        assertTrue(r.route("../segredo.txt") is PreviewRouter.Route.NotFound)
        assertTrue(r.route("a/../../x") is PreviewRouter.Route.NotFound)
        assertTrue(r.route(".git/config") is PreviewRouter.Route.NotFound)
        assertTrue(r.route("img/") is PreviewRouter.Route.NotFound)
    }
}

class PreviewOriginTest {
    @Test fun `dominio e estavel e valido como hostname`() {
        val d = PreviewOrigin.domainFor("meu-projeto")
        assertEquals(d, PreviewOrigin.domainFor("meu-projeto"))
        assertTrue(Regex("^p[0-9a-f]{16}\\.appassets\\.androidplatform\\.net$").matches(d))
    }

    @Test fun `projetos diferentes tem origins diferentes`() {
        assertTrue(PreviewOrigin.domainFor("a") != PreviewOrigin.domainFor("b"))
    }

    @Test fun `ignora maiusculas e espacos nas pontas`() {
        assertEquals(PreviewOrigin.domainFor("Meu Projeto"), PreviewOrigin.domainFor("  meu projeto "))
    }

    @Test fun `sem nome usa o dominio de rascunho`() {
        assertEquals("draft.appassets.androidplatform.net", PreviewOrigin.domainFor(null))
        assertEquals("draft.appassets.androidplatform.net", PreviewOrigin.domainFor("   "))
    }
}

class MimeTypesTest {
    @Test fun `tipos principais`() {
        assertEquals("text/html", MimeTypes.forPath("index.html"))
        assertEquals("text/css", MimeTypes.forPath("css/a.css"))
        assertEquals("text/javascript", MimeTypes.forPath("js/app.mjs")) // módulos ES exigem MIME de JS
        assertEquals("image/svg+xml", MimeTypes.forPath("logo.SVG"))
        assertEquals("application/wasm", MimeTypes.forPath("a.wasm"))
        assertEquals("application/octet-stream", MimeTypes.forPath("ficheiro.xyz"))
        assertEquals("application/octet-stream", MimeTypes.forPath("semextensao"))
    }

    @Test fun `texto usa utf-8, binario nao`() {
        assertTrue(MimeTypes.isTextual("text/css"))
        assertTrue(MimeTypes.isTextual("application/json"))
        assertTrue(MimeTypes.isTextual("image/svg+xml"))
        assertTrue(!MimeTypes.isTextual("image/png"))
    }
}
