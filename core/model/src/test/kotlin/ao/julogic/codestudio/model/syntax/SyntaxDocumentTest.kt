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

package ao.julogic.codestudio.model.syntax

import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

class SyntaxContextTest {
    private fun ctx(path: String, text: String): SyntaxContext? {
        val profile = SyntaxLanguages.forPath(path) ?: return null
        return SyntaxDocument(profile.lexer, profile.lang).contextAt(text, text.length)
    }

    private fun assertCtx(lang: Lang, region: Region, path: String, text: String) =
        assertEquals(SyntaxContext(lang, region), ctx(path, text), "$path: ${text.replace('\n', '⏎')}")

    @Test fun `html com css js e php embutidos`() {
        assertCtx(Lang.HTML, Region.CODE, "a.html", "<div>")
        assertCtx(Lang.JS, Region.CODE, "a.html", "<script>\nconst a = ")
        assertCtx(Lang.CSS, Region.CODE, "a.html", "<style>\n.a { col")
        assertCtx(Lang.HTML, Region.CODE, "a.html", "<script>\nlet a = 1\n</script>\n<p")
        assertCtx(Lang.PHP, Region.CODE, "a.php", "<p><?php \$a = ")
        assertCtx(Lang.HTML, Region.CODE, "a.php", "<p><?php echo 1 ?> <b")
    }

    @Test fun `comentarios e strings`() {
        assertCtx(Lang.JS, Region.COMMENT, "a.html", "<script>\n// nota")
        assertCtx(Lang.JS, Region.STRING, "a.html", "<script>\nlet a = \"ab")
        assertCtx(Lang.JS, Region.CODE, "a.html", "<script>\nlet a = \"ab\" ")
        assertCtx(Lang.JS, Region.COMMENT, "a.js", "/* abc\n def")
        assertCtx(Lang.JS, Region.CODE, "a.js", "/* abc */")
        assertCtx(Lang.PHP, Region.COMMENT, "a.php", "<?php\n// x")
        assertCtx(Lang.HTML, Region.COMMENT, "a.html", "<!-- abc")
        assertCtx(Lang.CSS, Region.COMMENT, "a.css", "/* x")
        assertCtx(Lang.JSON, Region.STRING, "a.json", "{ \"a")
    }

    @Test fun `texto simples nao tem lexer`() {
        assertNull(SyntaxLanguages.forPath("notas.txt"))
        assertNull(SyntaxLanguages.forPath("README"))
        assertTrue(SyntaxLanguages.forPath("a/b/c.PHP") != null)
    }
}

class SyntaxDocumentIncrementalTest {
    private val samples = mapOf(
        "a.html" to "<!DOCTYPE html>\n<html>\n<head>\n<style>\n.a{color:red}\n/* c */\n</style>\n<script>\nlet a=`x\ny`; /* b\nc */ f(/re/);\n</script></head>\n<body class=\"a\nb\"><!-- c\nd -->\n<p>&amp;</p></body></html>",
        "a.css" to "@media (a:b) {\n .x { c: d; /* e\n f */ g: h }\n @media (z) { .y { k: l } }\n}\nbody { m: n }",
        "a.js" to "const a = `t1\nt2`;\n/* c1\nc2 */\nfunction f() {\n  return /x/g.test(\"s\");\n}\nclass A { m() { return 1 } }",
        "a.php" to "<h1><?php echo \"a\nb\"; /* c\nd */ ?></h1>\n<?php if (\$x) { ?>\n<p class=\"<?php echo \$c ?>\">z</p>\n<?php } ?>"
    )
    private val fragments = listOf(
        "\n", "\"", "'", "`", "/*", "*/", "//", "<!--", "-->", "<script>", "</script>", "<style>", "</style>",
        "{", "}", "<?php", "?>", "<p>", "</p>", "x", "=", "(", ")", ";", " ", "\\", "#", " <div class=\"", "\">"
    )

    private fun fullStates(path: String, text: String): SyntaxDocument {
        val p = SyntaxLanguages.forPath(path)!!
        return SyntaxDocument(p.lexer, p.lang).also { it.update(text) }
    }

    /** Tokens de todo o documento, para comparar documentos entre si. */
    private fun dump(doc: SyntaxDocument, text: String): List<String> {
        val out = ArrayList<String>()
        doc.forEachToken(text, 0, doc.lineCount - 1) { a, b, t -> out.add("$a-$b-$t") }
        return out
    }

    @Test fun `actualizacao incremental coincide com recalculo completo`() {
        val rnd = Random(1234)
        for ((path, src) in samples) {
            repeat(120) {
                val profile = SyntaxLanguages.forPath(path)!!
                val doc = SyntaxDocument(profile.lexer, profile.lang)
                var text = src
                doc.update(text)
                repeat(rnd.nextInt(1, 5)) {
                    repeat(rnd.nextInt(1, 4)) {
                        val start = rnd.nextInt(0, text.length + 1)
                        val before = rnd.nextInt(0, minOf(6, text.length - start) + 1)
                        val ins = buildString { repeat(rnd.nextInt(0, 4)) { append(fragments[rnd.nextInt(fragments.size)]) } }
                        text = text.substring(0, start) + ins + text.substring(start + before)
                        doc.noteEdit(start, before, ins.length)
                    }
                    doc.update(text)
                    val ref = fullStates(path, text)
                    assertContentEquals(dump(ref, text), dump(doc, text), "$path: ${text.take(60)}")
                }
            }
        }
    }

    @Test fun `abrir comentario no topo recolore o resto do ficheiro`() {
        val p = SyntaxLanguages.forPath("a.js")!!
        val doc = SyntaxDocument(p.lexer, p.lang)
        var text = "let a = 1;\nlet b = 2;\nlet c = 3;"
        doc.update(text)
        text = "/*" + text
        doc.noteEdit(0, 0, 2)
        doc.update(text)
        val kinds = HashSet<TokenType>()
        doc.forEachToken(text, 0, doc.lineCount - 1) { _, _, t -> kinds.add(t) }
        assertEquals(setOf(TokenType.COMMENT), kinds)
    }

    @Test fun `ficheiro grande nao rebenta e linhas sao contadas`() {
        val p = SyntaxLanguages.forPath("a.js")!!
        val doc = SyntaxDocument(p.lexer, p.lang)
        val text = (1..20000).joinToString("\n") { "const v$it = foo($it, \"s\"); // c" }
        doc.update(text)
        assertEquals(20000, doc.lineCount)
        assertEquals(19999, doc.lineOfOffset(text.length))
    }
}
