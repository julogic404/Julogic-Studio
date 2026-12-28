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

package ao.julogic.codestudio.lang.intellisense

import ao.julogic.codestudio.model.SuggestionKind
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class CssHtmlSelectorSuggestionsTest {
    private val html = """
        <div id="app" class="scr">
          <button class="btn green big" data-ic="play">Jogar</button>
        </div>
    """.trimIndent()

    @Test
    fun offersSelectorsAndStatesFoundInHtmlWithEmptyRuleBodies() {
        val suggestions = IntelliSense.suggestForCss("", listOf(html))
        val byLabel = suggestions.associateBy { it.label }

        assertTrue(byLabel.keys.containsAll(listOf("#app", ".scr", ".btn", ".green", ".big", ".btn:active", "div", "button")))
        assertEquals(SuggestionKind.SELECTOR, byLabel.getValue("#app").kind)
        assertEquals("#app {\n  ${IntelliSense.CARET}\n}", byLabel.getValue("#app").insertion)
    }

    @Test
    fun omitsSelectorsAlreadyDefinedInCss() {
        val suggestions = IntelliSense.suggestForCss("", listOf(html), listOf("#app {\n}\n.btn:active {\n}"))

        assertTrue(suggestions.none { it.label == "#app" || it.label == ".btn:active" })
        assertTrue(suggestions.any { it.label == ".scr" })
    }

    @Test
    fun preservesPopulatedRulesAndSelectorsInCommaSeparatedRules() {
        val css = ".btn, .green {\n  color: red;\n}\n"

        val suggestions = IntelliSense.suggestForCss("", listOf(html), listOf(css))

        assertTrue(suggestions.none { it.label == ".btn" || it.label == ".green" })
        assertTrue(suggestions.any { it.label == ".big" })
        assertTrue(css.contains("color: red;"))
    }

    @Test
    fun rebuildsSelectorsFromLatestHtmlSources() {
        val beforeEdit = IntelliSense.suggestForCss("", listOf("<div class=\"antiga\"></div>"))
        val afterEdit = IntelliSense.suggestForCss("", listOf("<section id=\"novo\"></section>"))

        assertTrue(beforeEdit.any { it.label == ".antiga" })
        assertTrue(afterEdit.any { it.label == "#novo" })
        assertTrue(afterEdit.none { it.label == ".antiga" })
    }

    @Test
    fun stillOffersPropertiesInsideAnExistingRule() {
        val suggestions = IntelliSense.suggestForCss("#app {\n  co", listOf(html))

        assertTrue(suggestions.any { it.label == "color" && it.kind == SuggestionKind.PROPERTY })
        assertTrue(suggestions.none { it.kind == SuggestionKind.SELECTOR })
    }
}