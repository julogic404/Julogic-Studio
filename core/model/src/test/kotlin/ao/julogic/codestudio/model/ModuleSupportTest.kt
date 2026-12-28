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
import kotlin.test.assertNotEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class ModuleSupportTest {
    private fun f(path: String, content: String = "") = PreviewFile(path, content)

    // ---- MIME ----

    @Test fun `fontes TypeScript e JSX saem como JavaScript`() {
        for (p in listOf("a.ts", "a.tsx", "a.mts", "a.cts", "a.jsx")) {
            assertEquals("text/javascript", MimeTypes.forPath(p), p)
        }
    }

    // ---- pasta public/ ----

    @Test fun `public serve na raiz`() {
        val r = PreviewRouter(listOf(f("index.html"), f("public/robots.txt"), f("public/css/p.css")))
        assertEquals("public/robots.txt", (r.route("robots.txt") as PreviewRouter.Route.Text).file.path)
        assertEquals("public/css/p.css", (r.route("/css/p.css") as PreviewRouter.Route.Text).file.path)
    }

    @Test fun `ficheiro na raiz tem prioridade sobre public`() {
        val r = PreviewRouter(listOf(f("a.txt", "raiz"), f("public/a.txt", "public")))
        assertEquals("raiz", (r.route("a.txt") as PreviewRouter.Route.Text).file.content)
    }

    @Test fun `sem correspondencia continua a tentar o disco`() {
        val r = PreviewRouter(listOf(f("index.html"), f("public/x.txt")))
        assertTrue(r.route("assets/a.png") is PreviewRouter.Route.Disk)
    }

    // ---- deteção do projeto ----

    @Test fun `html simples nao precisa de transformacao`() {
        assertNull(ModuleProject.detect(listOf(f("index.html"), f("app.js"), f("style.css"))))
    }

    @Test fun `typescript ou vite ativam a transformacao`() {
        assertNotNull(ModuleProject.detect(listOf(f("index.html"), f("src/main.ts"))))
        assertNotNull(ModuleProject.detect(listOf(f("package.json", """{"devDependencies":{"vite":"^5"}}"""), f("main.js"))))
        assertNotNull(ModuleProject.detect(listOf(f("vite.config.js"), f("main.js"))))
    }

    @Test fun `dependencias e tsconfig`() {
        val p = ModuleProject.detect(
            listOf(
                f("package.json", """{"dependencies":{"react":"^18.2.0"},"devDependencies":{"vite":"^5","react":"x"}}"""),
                f("tsconfig.json", "{}"), f("src/a.ts")
            ),
            assetPaths = listOf("public/logo.png")
        )!!
        assertEquals("^18.2.0", p.deps["react"]) // dependencies ganha às devDependencies
        assertEquals("{}", p.tsconfig)
        assertTrue("public/logo.png" in p.paths && "src/a.ts" in p.paths)
    }

    @Test fun `a chave muda com a estrutura mas nao com o texto`() {
        val base = ModuleProject.detect(listOf(f("a.ts", "1")))!!
        assertEquals(base.key, ModuleProject.detect(listOf(f("a.ts", "2")))!!.key)
        assertNotEquals(base.key, ModuleProject.detect(listOf(f("a.ts", "1"), f("b.ts")))!!.key)
    }

    @Test fun `package json invalido nao rebenta`() {
        assertNotNull(ModuleProject.detect(listOf(f("package.json", "{nao e json"), f("a.ts"))))
    }

    @Test fun `quais ficheiros passam pelo transformador`() {
        assertTrue(ModuleProject.needsTransform("src/a.ts", 10))
        assertTrue(ModuleProject.needsTransform("src/a.tsx", 10))
        assertTrue(ModuleProject.needsTransform("main.js", 10))
        assertFalse(ModuleProject.needsTransform("vendor/lib.min.js", 10))
        assertFalse(ModuleProject.needsTransform("big.js", 500_000))
        assertFalse(ModuleProject.needsTransform("style.css", 10))
    }

    // ---- módulos virtuais ----

    @Test fun `parse de caminhos virtuais`() {
        val r = VirtualModules.parse("/@m/css/src/ui/main.css")!!
        assertEquals("css", r.kind)
        assertEquals("src/ui/main.css", r.path)
        assertNull(VirtualModules.parse("src/main.ts"))
        assertNull(VirtualModules.parse("@m/xyz/a"))
        assertNull(VirtualModules.parse("@m/css/"))
    }

    @Test fun `css vira um modulo que injeta um style`() {
        val js = VirtualModules.build(VirtualModules.Ref("css", "src/a.css"), "body{color:red}")
        assertTrue("document.createElement('style')" in js)
        assertTrue("\"body{color:red}\"" in js)
        assertTrue(js.trimEnd().endsWith("export default css;"))
    }

    @Test fun `url relativos do css passam a absolutos`() {
        val out = VirtualModules.absolutizeUrls(
            "a{background:url(../img/a.png)} b{background:url('x.png')} c{background:url(/abs.png)} d{background:url(data:image/png;base64,AA==)} e{background:url(https://x/y.png)}",
            "src/ui"
        )
        assertTrue("url(\"/src/img/a.png\")" in out)
        assertTrue("url(\"/src/ui/x.png\")" in out)
        assertTrue("url(/abs.png)" in out)
        assertTrue("url(data:image/png;base64,AA==)" in out)
        assertTrue("url(https://x/y.png)" in out)
    }

    @Test fun `json raw e url`() {
        assertEquals("export default JSON.parse(\"{\\\"a\\\":1}\");\n", VirtualModules.build(VirtualModules.Ref("json", "a.json"), "{\"a\":1}"))
        assertEquals("export default \"olá\\nmundo\";\n", VirtualModules.build(VirtualModules.Ref("raw", "a.txt"), "olá\nmundo"))
        assertEquals("export default \"/img/a%20b.png\";\n", VirtualModules.build(VirtualModules.Ref("url", "img/a b.png"), null))
    }
}
