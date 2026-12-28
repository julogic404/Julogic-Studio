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

package ao.julogic.codestudio.model.folding

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class FoldFinderTest {

    /** "cabeçalho:primeira..última escondida" por zona, para comparar facilmente. */
    private fun regions(text: String, mode: FoldMode) =
        FoldFinder.find(text, mode).map { "${it.headerLine}:${it.firstHidden}..${it.lastHidden}" }

    @Test
    fun jsFunctionsIfElseObjectsAndArrays() {
        val js = """
            function a() {
              if (x) {
                y();
              } else {
                z("}");   // }
              }
              const t = `{
             }`;
            }
            const o = {
              a: 1,
              b: [
                1,
                2
              ]
            };
        """.trimIndent()
        assertEquals(listOf("0:1..7", "1:2..2", "3:4..4", "9:10..14", "11:12..13"), regions(js, FoldMode.JS))
    }

    @Test
    fun bracesInStringsAndCommentsAreIgnored() {
        val js = "a(\"{\");\n// {\n/* { */\nb()"
        assertTrue(regions(js, FoldMode.JS).isEmpty())
    }

    @Test
    fun blocksWithNothingToHideAreNotFoldable() {
        assertTrue(regions("f() { return 1; }", FoldMode.JS).isEmpty())
        assertTrue(regions("f() {\n  return 1;\n}", FoldMode.JS).isNotEmpty()) // 1 linha escondida
        assertTrue(regions("f() {\n}", FoldMode.JS).isEmpty())                  // nada para esconder
    }

    @Test
    fun jsonObjectsAndArrays() {
        val json = "{\n \"a\": [\n  1,\n  2\n ],\n \"b\": {\n  \"c\": 1\n }\n}"
        assertEquals(listOf("0:1..7", "1:2..3", "5:6..6"), regions(json, FoldMode.JSON))
    }

    @Test
    fun cssRulesIgnoreUrlSlashes() {
        val css = "a {\n  background: url(http://x/y.png);\n  color: red;\n}\nb {\n  top: 0;\n}"
        assertEquals(listOf("0:1..2", "4:5..5"), regions(css, FoldMode.CSS))
    }

    @Test
    fun htmlTagsAndEmbeddedScriptAndStyle() {
        val html = """
            <!DOCTYPE html>
            <html>
            <head>
              <style>
                body {
                  margin: 0;
                }
              </style>
              <script>
                function f() {
                  return 1;
                }
              </script>
            </head>
            <body>
              <div
                class="a>b">
                <p>x</p>
                <br>
                <img src="a.png">
              </div>
              <!-- <div>
              </div> -->
            </body>
            </html>
        """.trimIndent()
        assertEquals(
            listOf("1:2..23", "2:3..12", "3:4..6", "4:5..5", "8:9..11", "9:10..10", "14:15..22", "16:17..19"),
            regions(html, FoldMode.HTML)
        )
    }

    @Test
    fun pythonBlocksByIndentation() {
        val py = "class A:\n    def f(self):\n        x = 1\n\n        return x\n    def g(self): # c\n        pass\ny = 2\n"
        assertEquals(listOf("0:1..6", "1:2..4", "5:6..6"), regions(py, FoldMode.PYTHON))
    }

    @Test
    fun markdownSectionsAndFencedCode() {
        val md = "# T\na\n## S1\nb\nc\n\n```js\nx\ny\n```\n## S2\nd\n# U\ne\n"
        assertEquals(listOf("0:1..11", "2:3..9", "6:7..8", "10:11..11", "12:13..13"), regions(md, FoldMode.MARKDOWN))
    }

    @Test
    fun offsetsPointAtLineBoundaries() {
        val text = "a {\n  b;\n  c;\n}\n"
        val r = FoldFinder.find(text, FoldMode.C_LIKE).single()
        assertEquals(0, r.headerStart)
        assertEquals(4, r.hiddenStart)              // depois do "a {\n"
        assertEquals(text.indexOf("}"), r.hiddenEnd) // início da linha de fecho
    }

    @Test
    fun unknownExtensionHasNoFolding() {
        assertEquals(FoldMode.NONE, FoldMode.forPath("notes.txt"))
        assertEquals(FoldMode.JS, FoldMode.forPath("src/app.min.JS"))
        assertEquals(FoldMode.HTML, FoldMode.forPath("index.html"))
        assertTrue(FoldFinder.find("{\n a\n b\n}", FoldMode.NONE).isEmpty())
    }
}
