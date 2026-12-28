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

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

private data class Tok(val line: Int, val text: String, val type: TokenType)

private fun lexAll(lexer: LineLexer, text: String): List<Tok> {
    val out = ArrayList<Tok>()
    var state = 0L
    text.split('\n').forEachIndexed { ln, line ->
        state = lexer.lex(line, state, TokenSink { a, b, t -> out.add(Tok(ln, line.substring(a, b), t)) })
    }
    return out
}

private fun List<Tok>.has(text: String, type: TokenType) = any { it.text == text && it.type == type }

class JsLexerTest {
    private val js = JsLexer()

    @Test fun `barras duplas dentro de string nao sao comentario`() {
        val t = lexAll(js, "const s = \"a // b\"; // real\nlet n = 0x1F + 1.5e3;")
        assertTrue(t.has("const", TokenType.KEYWORD))
        assertTrue(t.has("\"a // b\"", TokenType.STRING))
        assertTrue(t.has("// real", TokenType.COMMENT))
        assertFalse(t.any { it.text == "b" && it.type == TokenType.COMMENT })
        assertTrue(t.has("0x1F", TokenType.NUMBER) && t.has("1.5e3", TokenType.NUMBER))
    }

    @Test fun `divisao nao e regex mas literal regex e`() {
        val t = lexAll(js, "x = a / b / c;\nr = /ab+c/gi.test(s);\nif (/[/]x/.test(y)) {}")
        assertFalse(t.any { it.type == TokenType.REGEX && it.line == 0 })
        assertTrue(t.has("/ab+c/gi", TokenType.REGEX))
        assertTrue(t.has("/[/]x/", TokenType.REGEX))
    }

    @Test fun `comentario de bloco e template multi-linha`() {
        val t = lexAll(js, "/* abre\nainda comentário */ let a = 1;\nconst t = `linha1\nlinha2 \${x}`; f();")
        assertTrue(t.has("/* abre", TokenType.COMMENT))
        assertTrue(t.has("ainda comentário */", TokenType.COMMENT))
        assertTrue(t.has("let", TokenType.KEYWORD))
        assertTrue(t.has("`linha1", TokenType.STRING))
        assertTrue(t.has("linha2 \${x}`", TokenType.STRING))
        assertTrue(t.has("f", TokenType.FUNCTION))
    }

    @Test fun `funcoes builtins e membros`() {
        val t = lexAll(js, "function soma(a,b){ return a+b }\nconsole.log(obj.metodo(1), arr.length);\nclass Foo extends Bar {}")
        assertTrue(t.has("soma", TokenType.FUNCTION))
        assertTrue(t.has("console", TokenType.BUILTIN))
        assertTrue(t.has("log", TokenType.FUNCTION))
        assertTrue(t.has("metodo", TokenType.FUNCTION))
        assertFalse(t.has("length", TokenType.FUNCTION))
        assertTrue(t.has("Foo", TokenType.FUNCTION))
        assertTrue(t.has("return", TokenType.KEYWORD))
    }

    @Test fun `escapes e strings nao terminadas`() {
        assertTrue(lexAll(js, "const a = 'it\\'s'; const b = \"x\";").has("'it\\'s'", TokenType.STRING))
        assertTrue(lexAll(js, "let u = \"aberta").has("\"aberta", TokenType.STRING))
    }
}

class JsonLexerTest {
    @Test fun `chaves strings numeros e constantes`() {
        val t = lexAll(JsonLexer(), "{ \"nome\": \"Ana\", \"idade\": -3.5e2, \"ok\": true, \"x\": null }")
        assertTrue(t.has("\"nome\"", TokenType.KEY))
        assertTrue(t.has("\"Ana\"", TokenType.STRING))
        assertTrue(t.has("-3.5e2", TokenType.NUMBER))
        assertTrue(t.has("true", TokenType.CONSTANT))
    }
}

class CssLexerTest {
    private val css = CssLexer()

    @Test fun `selectores propriedades cores e unidades`() {
        val t = lexAll(css, ".btn:hover, #id > a {\n  color: #ff00aa; margin: 10px 2.5em !important;\n  background: url(\"a.png\") no-repeat;\n}")
        assertTrue(t.has(".btn", TokenType.SELECTOR) && t.has("#id", TokenType.SELECTOR))
        assertTrue(t.has(":hover", TokenType.KEYWORD) && t.has("a", TokenType.TAG))
        assertTrue(t.has("color", TokenType.PROPERTY) && t.has("#ff00aa", TokenType.COLOR))
        assertTrue(t.has("10", TokenType.NUMBER) && t.has("px", TokenType.UNIT) && t.has("!important", TokenType.KEYWORD))
        assertTrue(t.has("url", TokenType.FUNCTION) && t.has("\"a.png\"", TokenType.STRING) && t.has("no-repeat", TokenType.VALUE))
    }

    @Test fun `blocos aninhados em media`() {
        val t = lexAll(css, "@media (min-width: 600px) {\n  .a { color: red }\n  .b:not(.c) { margin: 0 }\n}\nbody { x: y }")
        assertTrue(t.has("@media", TokenType.AT_RULE) && t.has("min-width", TokenType.VALUE) && t.has("600", TokenType.NUMBER))
        assertTrue(t.has(".a", TokenType.SELECTOR) && t.has(".b", TokenType.SELECTOR))
        assertTrue(t.has("color", TokenType.PROPERTY) && t.has("margin", TokenType.PROPERTY))
        assertTrue(t.has("body", TokenType.TAG) && t.has("x", TokenType.PROPERTY)) // voltou ao nível 0
    }

    @Test fun `comentario multi-linha e font-face e keyframes`() {
        var t = lexAll(css, "/* c1\n c2 */ a { b: c; }")
        assertTrue(t.has("/* c1", TokenType.COMMENT) && t.has(" c2 */", TokenType.COMMENT) && t.has("a", TokenType.TAG))
        t = lexAll(css, "@font-face { font-family: \"X\"; src: url(x.woff2); }\n@keyframes spin { from { a: 0 } 50% { a: 1 } to { a: 2 } }")
        assertTrue(t.has("font-family", TokenType.PROPERTY) && t.has("from", TokenType.TAG))
        assertTrue(t.has("50", TokenType.NUMBER) && t.has("%", TokenType.UNIT) && t.has("a", TokenType.PROPERTY))
    }
}

class HtmlLexerTest {
    private val html = HtmlLexer(false)

    @Test fun `css e js embutidos`() {
        val src = "<!DOCTYPE html>\n<html>\n<head>\n<style>\n.a { color: red; }\n</style>\n<script>\nconst x = \"</p>\"; // c\n</script>\n</head>\n" +
            "<body class=\"a b\" data-x=1>\n<!-- c\nmulti -->\n<p>&amp; texto</p><br/>\n</body>"
        val t = lexAll(html, src)
        assertTrue(t.has("<!DOCTYPE html>", TokenType.DOCTYPE))
        assertTrue(t.has(".a", TokenType.SELECTOR) && t.has("color", TokenType.PROPERTY) && t.has("red", TokenType.VALUE))
        assertTrue(t.has("const", TokenType.KEYWORD) && t.has("\"</p>\"", TokenType.STRING) && t.has("// c", TokenType.COMMENT))
        assertTrue(t.has("class", TokenType.ATTR_NAME) && t.has("\"a b\"", TokenType.ATTR_VALUE))
        assertTrue(t.has("data-x", TokenType.ATTR_NAME) && t.has("1", TokenType.ATTR_VALUE))
        assertTrue(t.has("<!-- c", TokenType.COMMENT) && t.has("multi -->", TokenType.COMMENT))
        assertTrue(t.has("&amp;", TokenType.ENTITY) && t.has("p", TokenType.TAG) && t.has("body", TokenType.TAG))
        assertFalse(t.any { it.type == TokenType.COMMENT && it.line >= 13 })
    }

    @Test fun `fecho de script termina mesmo com comentario js aberto`() {
        val t = lexAll(html, "<script>\nlet a = 1; /* bloco\n</script><p>x</p>\n<p class=\"y\">")
        assertTrue(t.any { it.line == 2 && it.text == "p" && it.type == TokenType.TAG })
    }

    @Test fun `atributo multi-linha e maiusculas`() {
        var t = lexAll(html, "<a href=\"x\ny\">l</a>")
        assertTrue(t.has("\"x", TokenType.ATTR_VALUE) && t.has("y\"", TokenType.ATTR_VALUE) && t.has("a", TokenType.TAG))
        t = lexAll(html, "<SCRIPT>var a=1</SCRIPT><p>ok</p>")
        assertTrue(t.has("var", TokenType.KEYWORD) && t.has("p", TokenType.TAG))
    }

    @Test fun `header nao e confundido com head`() {
        val t = lexAll(html, "<header><nav></nav></header>")
        assertTrue(t.has("header", TokenType.TAG) && t.has("nav", TokenType.TAG))
    }

    @Test fun `ilhas php`() {
        val t = lexAll(
            HtmlLexer(true),
            "<h1><?php echo \$nome; // olá ?></h1>\n<?php\nif (\$x > 1) { count(\$a); }\n/* bloco\n fim */\n\$s = \"txt \$v\";\n?>\n<p>fim</p>"
        )
        assertTrue(t.has("<?php", TokenType.TAG) && t.has("echo", TokenType.KEYWORD) && t.has("\$nome", TokenType.VARIABLE))
        assertTrue(t.has("// olá ", TokenType.COMMENT))
        assertTrue(t.any { it.line == 0 && it.text == "?>" && it.type == TokenType.TAG })
        assertTrue(t.has("if", TokenType.KEYWORD) && t.has("count", TokenType.BUILTIN) && t.has("\$x", TokenType.VARIABLE))
        assertTrue(t.has("/* bloco", TokenType.COMMENT) && t.has(" fim */", TokenType.COMMENT) && t.has("\"txt \$v\"", TokenType.STRING))
        assertTrue(t.has("p", TokenType.TAG)) // voltou ao HTML
    }
}

class EditorThemeTest {
    @Test fun `todos os temas tem cor propria para cada token importante`() {
        for (theme in EditorThemes.ALL) {
            for (type in TokenType.values()) {
                if (type == TokenType.PLAIN) {
                    assertEquals(theme.foreground, theme.colorFor(type), "${theme.id}: PLAIN usa a cor do texto")
                } else {
                    assertTrue(theme.colorFor(type) != 0, "${theme.id}: $type tem cor")
                }
            }
            assertEquals(0xFF, (theme.background ushr 24) and 0xFF, "${theme.id}: fundo opaco")
        }
    }

    @Test fun `ids sao unicos e byId tem fallback`() {
        assertEquals(EditorThemes.ALL.size, EditorThemes.ALL.map { it.id }.toSet().size)
        assertEquals(EditorThemes.DEFAULT, EditorThemes.byId("nao-existe"))
        assertEquals(EditorThemes.DRACULA, EditorThemes.byId("dracula"))
    }

    @Test fun `comentarios distinguem-se do texto em todos os temas`() {
        for (theme in EditorThemes.ALL) {
            assertTrue(theme.colorFor(TokenType.COMMENT) != theme.foreground, theme.id)
            assertTrue(theme.colorFor(TokenType.KEYWORD) != theme.background, theme.id)
        }
    }
}
