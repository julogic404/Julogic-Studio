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

/**
 * Kind of suggestion — drives the badge color/label in the dropdown.
 * Colors are plain ARGB ints so this stays pure Kotlin (no Android deps).
 */
enum class SuggestionKind(val badge: String, val color: Int) {
    TAG("TAG", 0xFFFB923C.toInt()),
    ATTR("ATTR", 0xFF60A5FA.toInt()),
    VALUE("VAL", 0xFFA78BFA.toInt()),
    PROPERTY("PROP", 0xFF60A5FA.toInt()),
    SELECTOR("SEL", 0xFF34D399.toInt()),
    COLOR("RGB", 0xFFEC4899.toInt()),
    METHOD("FN", 0xFFFACC15.toInt()),
    KEYWORD("KEY", 0xFF4ADE80.toInt()),
    SNIPPET("SNIP", 0xFF22D3EE.toInt())
}

/** Coarse type classification of an HTML attribute value. */
enum class AttrType(val label: String) {
    STRING("string"),
    URL("url"),
    NUMBER("number"),
    BOOLEAN("boolean"),
    ENUM("enum"),
    ID_REF("idref"),
    MIME("mime"),
    EVENT("event")
}

/** Metadata for an HTML attribute exposed by a tag. */
data class AttributeSpec(
    val name: String,
    val type: AttrType,
    val description: String
)

/**
 * Rich suggestion item shown in the IntelliSense dropdown.
 *
 * [category] groups the item (e.g. "Form", "Layout", "Typography") and is
 * rendered as a small subtitle chip.
 * [attributes] is only populated for HTML tag suggestions and drives the
 * expanded info dialog.
 */
data class SuggestionItem(
    val label: String,
    val description: String,
    val kind: SuggestionKind,
    val insertion: String,
    val colorHex: String? = null,
    val category: String? = null,
    val attributes: List<AttributeSpec> = emptyList()
)
