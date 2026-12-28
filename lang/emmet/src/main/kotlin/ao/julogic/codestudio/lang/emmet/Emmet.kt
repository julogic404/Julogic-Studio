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

package ao.julogic.codestudio.lang.emmet

/**
 * Minimal-but-useful Emmet expander for the Android editor.
 *
 * Supports:
 *   tag, .class, #id, [attr=val attr2="x" attr3]
 *   {text}   — text content
 *   >        — child
 *   +        — sibling
 *   *N       — multiply
 *   $        — index placeholder (1-based; $$ for zero-padding)
 *   !        — HTML5 boilerplate (alias: html:5)
 *
 * Examples:
 *   div.container>ul>li*3
 *   ul>li.item-$*5
 *   header>h1{Title}+p{Hello world}
 *   a[href="#"]{Link}
 *   !
 */
object Emmet {

    private val VOID_TAGS = setOf(
        "area", "base", "br", "col", "embed", "hr", "img", "input",
        "link", "meta", "param", "source", "track", "wbr"
    )

    private const val HTML5_BOILERPLATE = """<!DOCTYPE html>
<html lang="en">
<head>
  <meta charset="UTF-8">
  <meta name="viewport" content="width=device-width, initial-scale=1.0">
  <title>Document</title>
</head>
<body>
  
</body>
</html>"""

    fun expand(abbr: String): String? {
        val a = abbr.trim()
        if (a.isEmpty()) return null
        if (a == "!" || a.equals("html:5", true)) return HTML5_BOILERPLATE
        resolveSnippet(a)?.let { return it }
        // Must look like an Emmet abbreviation (no spaces, starts with letter/./#)
        if (a.any { it.isWhitespace() }) return null
        val first = a.first()
        if (!first.isLetter() && first != '.' && first != '#') return null
        return try {
            val nodes = parseSiblings(a)
            if (nodes.isEmpty()) null
            else nodes.joinToString("\n") { render(it, 0) }
        } catch (_: Throwable) {
            null
        }
    }

    /**
     * Resolves a snippet keyword, optionally with `:param` modifiers.
     *
     * Supported forms:
     *   bs-modal[:sm|lg|xl][:centered|scrollable|static]
     *   bs-carousel[:N][:nocaption][:fade][:dark]
     *   bs-tabs[:N][:pills|underline]
     *   bs-dropdown[:N][:end|up|dark]
     *   bs-offcanvas[:start|end|top|bottom][:N]
     *   bs-accordion[:N][:flush]
     *   bs-navbar[:dark|light][:fluid|fixed-top|sticky-top]
     *   bs-toast[:top-start|top-end|bottom-start|bottom-end]
     *   bs-card[:N]   (N body paragraphs)
     */
    private fun resolveSnippet(raw: String): String? {
        val parts = raw.lowercase().split(':')
        val key = parts[0]
        val params = parts.drop(1).filter { it.isNotEmpty() }
        // Parameterized builders
        when (key) {
            "bs-modal", "modal"         -> return buildModal(params)
            "bs-carousel", "carousel"   -> return buildCarousel(params)
            "bs-tabs", "tabs"           -> return buildTabs(params)
            "bs-dropdown", "dropdown"   -> return buildDropdown(params)
            "bs-offcanvas", "offcanvas" -> return buildOffcanvas(params)
            "bs-accordion", "accordion" -> return buildAccordion(params)
            "bs-navbar", "navbar"       -> return buildNavbar(params)
            "bs-toast", "toast"         -> return buildToast(params)
            "bs-card", "card"           -> return buildCard(params)
        }
        // Static fallback (no params)
        return if (params.isEmpty()) SNIPPETS[key] else null
    }

    private fun intParam(params: List<String>, default: Int, min: Int = 1, max: Int = 50): Int {
        val n = params.firstNotNullOfOrNull { it.toIntOrNull() } ?: default
        return n.coerceIn(min, max)
    }

    private fun hasFlag(params: List<String>, vararg flags: String): String? =
        flags.firstOrNull { f -> params.any { it == f } }

    // ---------- Builders ----------

    private fun buildModal(params: List<String>): String {
        val size = hasFlag(params, "sm", "lg", "xl")
        val sizeCls = size?.let { " modal-$it" } ?: ""
        val centered = if (hasFlag(params, "centered") != null) " modal-dialog-centered" else ""
        val scrollable = if (hasFlag(params, "scrollable") != null) " modal-dialog-scrollable" else ""
        val staticAttrs = if (hasFlag(params, "static") != null)
            " data-bs-backdrop=\"static\" data-bs-keyboard=\"false\"" else ""
        return """<!-- Trigger -->
<button type="button" class="btn btn-primary" data-bs-toggle="modal" data-bs-target="#exampleModal">
  Launch modal
</button>

<!-- Modal -->
<div class="modal fade" id="exampleModal" tabindex="-1" aria-labelledby="exampleModalLabel" aria-hidden="true"$staticAttrs>
  <div class="modal-dialog$sizeCls$centered$scrollable">
    <div class="modal-content">
      <div class="modal-header">
        <h1 class="modal-title fs-5" id="exampleModalLabel">Modal title</h1>
        <button type="button" class="btn-close" data-bs-dismiss="modal" aria-label="Close"></button>
      </div>
      <div class="modal-body">
        ...
      </div>
      <div class="modal-footer">
        <button type="button" class="btn btn-secondary" data-bs-dismiss="modal">Close</button>
        <button type="button" class="btn btn-primary">Save changes</button>
      </div>
    </div>
  </div>
</div>"""
    }

    private fun buildCarousel(params: List<String>): String {
        val slides = intParam(params, 3, 1, 20)
        val withCaption = hasFlag(params, "nocaption") == null
        val fade = if (hasFlag(params, "fade") != null) " carousel-fade" else ""
        val dark = if (hasFlag(params, "dark") != null) " carousel-dark" else ""
        val id = "carouselExample"
        val indicators = (0 until slides).joinToString("\n") { i ->
            val active = if (i == 0) " class=\"active\" aria-current=\"true\"" else ""
            "    <button type=\"button\" data-bs-target=\"#$id\" data-bs-slide-to=\"$i\"$active aria-label=\"Slide ${i + 1}\"></button>"
        }
        val items = (0 until slides).joinToString("\n") { i ->
            val active = if (i == 0) " active" else ""
            val caption = if (withCaption) """
      <div class="carousel-caption d-none d-md-block">
        <h5>Slide ${i + 1} label</h5>
        <p>Some representative placeholder content for slide ${i + 1}.</p>
      </div>""" else ""
            """    <div class="carousel-item$active">
      <img src="..." class="d-block w-100" alt="Slide ${i + 1}">$caption
    </div>"""
        }
        return """<div id="$id" class="carousel slide$fade$dark" data-bs-ride="carousel">
  <div class="carousel-indicators">
$indicators
  </div>
  <div class="carousel-inner">
$items
  </div>
  <button class="carousel-control-prev" type="button" data-bs-target="#$id" data-bs-slide="prev">
    <span class="carousel-control-prev-icon" aria-hidden="true"></span>
    <span class="visually-hidden">Previous</span>
  </button>
  <button class="carousel-control-next" type="button" data-bs-target="#$id" data-bs-slide="next">
    <span class="carousel-control-next-icon" aria-hidden="true"></span>
    <span class="visually-hidden">Next</span>
  </button>
</div>"""
    }

    private fun buildTabs(params: List<String>): String {
        val n = intParam(params, 3, 2, 12)
        val variant = hasFlag(params, "pills", "underline")
        val navCls = when (variant) {
            "pills" -> "nav nav-pills"
            "underline" -> "nav nav-underline"
            else -> "nav nav-tabs"
        }
        val tabs = (0 until n).joinToString("\n") { i ->
            val active = if (i == 0) " active" else ""
            val selected = if (i == 0) "true" else "false"
            """  <li class="nav-item" role="presentation">
    <button class="nav-link$active" id="tab-${i + 1}-tab" data-bs-toggle="tab" data-bs-target="#tab-${i + 1}-pane" type="button" role="tab" aria-controls="tab-${i + 1}-pane" aria-selected="$selected">Tab ${i + 1}</button>
  </li>"""
        }
        val panes = (0 until n).joinToString("\n") { i ->
            val active = if (i == 0) " show active" else ""
            """  <div class="tab-pane fade$active" id="tab-${i + 1}-pane" role="tabpanel" aria-labelledby="tab-${i + 1}-tab" tabindex="0">Tab ${i + 1} content</div>"""
        }
        return """<ul class="$navCls" id="myTab" role="tablist">
$tabs
</ul>
<div class="tab-content" id="myTabContent">
$panes
</div>"""
    }

    private fun buildDropdown(params: List<String>): String {
        val n = intParam(params, 3, 1, 20)
        val direction = hasFlag(params, "end", "up", "start")
        val wrapperCls = when (direction) {
            "up" -> "dropdown dropup"
            "end" -> "dropdown dropend"
            "start" -> "dropdown dropstart"
            else -> "dropdown"
        }
        val menuCls = buildString {
            append("dropdown-menu")
            if (hasFlag(params, "dark") != null) append(" dropdown-menu-dark")
            if (direction == null && hasFlag(params, "align-end") != null) append(" dropdown-menu-end")
        }
        val items = (1..n).joinToString("\n") { i ->
            "    <li><a class=\"dropdown-item\" href=\"#\">Action $i</a></li>"
        }
        return """<div class="$wrapperCls">
  <button class="btn btn-secondary dropdown-toggle" type="button" data-bs-toggle="dropdown" aria-expanded="false">
    Dropdown
  </button>
  <ul class="$menuCls">
$items
    <li><hr class="dropdown-divider"></li>
    <li><a class="dropdown-item" href="#">Something else</a></li>
  </ul>
</div>"""
    }

    private fun buildOffcanvas(params: List<String>): String {
        val placement = hasFlag(params, "start", "end", "top", "bottom") ?: "start"
        val n = intParam(params, 1, 1, 20)
        val body = if (n <= 1) "<p>Place sidebar content here.</p>"
        else (1..n).joinToString("\n    ") { "<p>Paragraph $it of offcanvas content.</p>" }
        return """<!-- Trigger -->
<button class="btn btn-primary" type="button" data-bs-toggle="offcanvas" data-bs-target="#offcanvasExample" aria-controls="offcanvasExample">
  Open offcanvas
</button>

<!-- Offcanvas -->
<div class="offcanvas offcanvas-$placement" tabindex="-1" id="offcanvasExample" aria-labelledby="offcanvasExampleLabel">
  <div class="offcanvas-header">
    <h5 class="offcanvas-title" id="offcanvasExampleLabel">Offcanvas</h5>
    <button type="button" class="btn-close" data-bs-dismiss="offcanvas" aria-label="Close"></button>
  </div>
  <div class="offcanvas-body">
    $body
  </div>
</div>"""
    }

    private fun buildAccordion(params: List<String>): String {
        val n = intParam(params, 3, 1, 20)
        val flush = if (hasFlag(params, "flush") != null) " accordion-flush" else ""
        val parentId = "accordionExample"
        val items = (1..n).joinToString("\n") { i ->
            val collapsedBtn = if (i == 1) "" else " collapsed"
            val expanded = if (i == 1) "true" else "false"
            val show = if (i == 1) " show" else ""
            """  <div class="accordion-item">
    <h2 class="accordion-header">
      <button class="accordion-button$collapsedBtn" type="button" data-bs-toggle="collapse" data-bs-target="#collapse-$i" aria-expanded="$expanded" aria-controls="collapse-$i">
        Accordion Item #$i
      </button>
    </h2>
    <div id="collapse-$i" class="accordion-collapse collapse$show" data-bs-parent="#$parentId">
      <div class="accordion-body">Item $i body.</div>
    </div>
  </div>"""
        }
        return """<div class="accordion$flush" id="$parentId">
$items
</div>"""
    }

    private fun buildNavbar(params: List<String>): String {
        val theme = hasFlag(params, "dark", "light")
        val themeCls = when (theme) {
            "dark" -> " navbar-dark bg-dark"
            "light" -> " navbar-light bg-light"
            else -> " bg-body-tertiary"
        }
        val position = hasFlag(params, "fixed-top", "sticky-top", "fixed-bottom")
        val posCls = position?.let { " $it" } ?: ""
        val container = if (hasFlag(params, "fluid") != null) "container-fluid" else "container"
        return """<nav class="navbar navbar-expand-lg$themeCls$posCls">
  <div class="$container">
    <a class="navbar-brand" href="#">Brand</a>
    <button class="navbar-toggler" type="button" data-bs-toggle="collapse" data-bs-target="#navbarNav" aria-controls="navbarNav" aria-expanded="false" aria-label="Toggle navigation">
      <span class="navbar-toggler-icon"></span>
    </button>
    <div class="collapse navbar-collapse" id="navbarNav">
      <ul class="navbar-nav">
        <li class="nav-item"><a class="nav-link active" aria-current="page" href="#">Home</a></li>
        <li class="nav-item"><a class="nav-link" href="#">Features</a></li>
        <li class="nav-item"><a class="nav-link" href="#">Pricing</a></li>
      </ul>
    </div>
  </div>
</nav>"""
    }

    private fun buildToast(params: List<String>): String {
        val pos = hasFlag(
            params,
            "top-start", "top-end", "top-center",
            "bottom-start", "bottom-end", "bottom-center",
            "middle-center"
        ) ?: "bottom-end"
        val (vert, horiz) = pos.split('-').let { it[0] to it[1] }
        val vCls = when (vert) {
            "top" -> "top-0"
            "middle" -> "top-50 translate-middle-y"
            else -> "bottom-0"
        }
        val hCls = when (horiz) {
            "start" -> "start-0"
            "center" -> "start-50 translate-middle-x"
            else -> "end-0"
        }
        return """<div class="toast-container position-fixed $vCls $hCls p-3">
  <div id="liveToast" class="toast" role="alert" aria-live="assertive" aria-atomic="true">
    <div class="toast-header">
      <strong class="me-auto">Notification</strong>
      <small>just now</small>
      <button type="button" class="btn-close" data-bs-dismiss="toast" aria-label="Close"></button>
    </div>
    <div class="toast-body">Hello, world! This is a toast message.</div>
  </div>
</div>"""
    }

    private fun buildCard(params: List<String>): String {
        val n = intParam(params, 1, 1, 10)
        val paragraphs = (1..n).joinToString("\n    ") {
            "<p class=\"card-text\">Card body paragraph $it.</p>"
        }
        return """<div class="card" style="width: 18rem;">
  <img src="..." class="card-img-top" alt="...">
  <div class="card-body">
    <h5 class="card-title">Card title</h5>
    $paragraphs
    <a href="#" class="btn btn-primary">Go somewhere</a>
  </div>
</div>"""
    }

    /** Bootstrap 5 component snippets — trigger by typing the keyword + Tab. */
    private val SNIPPETS: Map<String, String> = mapOf(
        "bs-navbar" to """<nav class="navbar navbar-expand-lg bg-body-tertiary">
  <div class="container-fluid">
    <a class="navbar-brand" href="#">Brand</a>
    <button class="navbar-toggler" type="button" data-bs-toggle="collapse" data-bs-target="#navbarNav" aria-controls="navbarNav" aria-expanded="false" aria-label="Toggle navigation">
      <span class="navbar-toggler-icon"></span>
    </button>
    <div class="collapse navbar-collapse" id="navbarNav">
      <ul class="navbar-nav">
        <li class="nav-item"><a class="nav-link active" aria-current="page" href="#">Home</a></li>
        <li class="nav-item"><a class="nav-link" href="#">Features</a></li>
        <li class="nav-item"><a class="nav-link" href="#">Pricing</a></li>
        <li class="nav-item"><a class="nav-link disabled" aria-disabled="true">Disabled</a></li>
      </ul>
    </div>
  </div>
</nav>""",

        "bs-modal" to """<!-- Trigger -->
<button type="button" class="btn btn-primary" data-bs-toggle="modal" data-bs-target="#exampleModal">
  Launch modal
</button>

<!-- Modal -->
<div class="modal fade" id="exampleModal" tabindex="-1" aria-labelledby="exampleModalLabel" aria-hidden="true">
  <div class="modal-dialog modal-dialog-centered">
    <div class="modal-content">
      <div class="modal-header">
        <h1 class="modal-title fs-5" id="exampleModalLabel">Modal title</h1>
        <button type="button" class="btn-close" data-bs-dismiss="modal" aria-label="Close"></button>
      </div>
      <div class="modal-body">
        ...
      </div>
      <div class="modal-footer">
        <button type="button" class="btn btn-secondary" data-bs-dismiss="modal">Close</button>
        <button type="button" class="btn btn-primary">Save changes</button>
      </div>
    </div>
  </div>
</div>""",

        "bs-dropdown" to """<div class="dropdown">
  <button class="btn btn-secondary dropdown-toggle" type="button" data-bs-toggle="dropdown" aria-expanded="false">
    Dropdown
  </button>
  <ul class="dropdown-menu">
    <li><a class="dropdown-item" href="#">Action</a></li>
    <li><a class="dropdown-item" href="#">Another action</a></li>
    <li><hr class="dropdown-divider"></li>
    <li><a class="dropdown-item" href="#">Something else</a></li>
  </ul>
</div>""",

        "bs-carousel" to """<div id="carouselExample" class="carousel slide" data-bs-ride="carousel">
  <div class="carousel-indicators">
    <button type="button" data-bs-target="#carouselExample" data-bs-slide-to="0" class="active" aria-current="true" aria-label="Slide 1"></button>
    <button type="button" data-bs-target="#carouselExample" data-bs-slide-to="1" aria-label="Slide 2"></button>
    <button type="button" data-bs-target="#carouselExample" data-bs-slide-to="2" aria-label="Slide 3"></button>
  </div>
  <div class="carousel-inner">
    <div class="carousel-item active">
      <img src="..." class="d-block w-100" alt="...">
      <div class="carousel-caption d-none d-md-block">
        <h5>First slide label</h5>
        <p>Some representative placeholder content.</p>
      </div>
    </div>
    <div class="carousel-item">
      <img src="..." class="d-block w-100" alt="...">
    </div>
    <div class="carousel-item">
      <img src="..." class="d-block w-100" alt="...">
    </div>
  </div>
  <button class="carousel-control-prev" type="button" data-bs-target="#carouselExample" data-bs-slide="prev">
    <span class="carousel-control-prev-icon" aria-hidden="true"></span>
    <span class="visually-hidden">Previous</span>
  </button>
  <button class="carousel-control-next" type="button" data-bs-target="#carouselExample" data-bs-slide="next">
    <span class="carousel-control-next-icon" aria-hidden="true"></span>
    <span class="visually-hidden">Next</span>
  </button>
</div>""",

        "bs-offcanvas" to """<!-- Trigger -->
<button class="btn btn-primary" type="button" data-bs-toggle="offcanvas" data-bs-target="#offcanvasExample" aria-controls="offcanvasExample">
  Open offcanvas
</button>

<!-- Offcanvas -->
<div class="offcanvas offcanvas-start" tabindex="-1" id="offcanvasExample" aria-labelledby="offcanvasExampleLabel">
  <div class="offcanvas-header">
    <h5 class="offcanvas-title" id="offcanvasExampleLabel">Offcanvas</h5>
    <button type="button" class="btn-close" data-bs-dismiss="offcanvas" aria-label="Close"></button>
  </div>
  <div class="offcanvas-body">
    <p>Place sidebar content here.</p>
  </div>
</div>""",

        "bs-tabs" to """<ul class="nav nav-tabs" id="myTab" role="tablist">
  <li class="nav-item" role="presentation">
    <button class="nav-link active" id="home-tab" data-bs-toggle="tab" data-bs-target="#home-pane" type="button" role="tab" aria-controls="home-pane" aria-selected="true">Home</button>
  </li>
  <li class="nav-item" role="presentation">
    <button class="nav-link" id="profile-tab" data-bs-toggle="tab" data-bs-target="#profile-pane" type="button" role="tab" aria-controls="profile-pane" aria-selected="false">Profile</button>
  </li>
  <li class="nav-item" role="presentation">
    <button class="nav-link" id="contact-tab" data-bs-toggle="tab" data-bs-target="#contact-pane" type="button" role="tab" aria-controls="contact-pane" aria-selected="false">Contact</button>
  </li>
</ul>
<div class="tab-content" id="myTabContent">
  <div class="tab-pane fade show active" id="home-pane" role="tabpanel" aria-labelledby="home-tab" tabindex="0">Home content</div>
  <div class="tab-pane fade" id="profile-pane" role="tabpanel" aria-labelledby="profile-tab" tabindex="0">Profile content</div>
  <div class="tab-pane fade" id="contact-pane" role="tabpanel" aria-labelledby="contact-tab" tabindex="0">Contact content</div>
</div>""",

        "bs-card" to """<div class="card" style="width: 18rem;">
  <img src="..." class="card-img-top" alt="...">
  <div class="card-body">
    <h5 class="card-title">Card title</h5>
    <p class="card-text">Some quick example text to build on the card title.</p>
    <a href="#" class="btn btn-primary">Go somewhere</a>
  </div>
</div>""",

        "bs-accordion" to """<div class="accordion" id="accordionExample">
  <div class="accordion-item">
    <h2 class="accordion-header">
      <button class="accordion-button" type="button" data-bs-toggle="collapse" data-bs-target="#collapseOne" aria-expanded="true" aria-controls="collapseOne">
        Accordion Item #1
      </button>
    </h2>
    <div id="collapseOne" class="accordion-collapse collapse show" data-bs-parent="#accordionExample">
      <div class="accordion-body">First item body.</div>
    </div>
  </div>
  <div class="accordion-item">
    <h2 class="accordion-header">
      <button class="accordion-button collapsed" type="button" data-bs-toggle="collapse" data-bs-target="#collapseTwo" aria-expanded="false" aria-controls="collapseTwo">
        Accordion Item #2
      </button>
    </h2>
    <div id="collapseTwo" class="accordion-collapse collapse" data-bs-parent="#accordionExample">
      <div class="accordion-body">Second item body.</div>
    </div>
  </div>
</div>""",

        "bs-toast" to """<div class="toast-container position-fixed bottom-0 end-0 p-3">
  <div id="liveToast" class="toast" role="alert" aria-live="assertive" aria-atomic="true">
    <div class="toast-header">
      <strong class="me-auto">Notification</strong>
      <small>just now</small>
      <button type="button" class="btn-close" data-bs-dismiss="toast" aria-label="Close"></button>
    </div>
    <div class="toast-body">Hello, world! This is a toast message.</div>
  </div>
</div>"""
    ).let { base ->
        // Aliases without the "bs-" prefix for quicker typing.
        val out = HashMap<String, String>(base)
        for ((k, v) in base) {
            val short = k.removePrefix("bs-")
            if (short !in out) out[short] = v
        }
        out
    }

    // ----------------------------------------------------------------
    // Internal tree
    // ----------------------------------------------------------------
    private class Node {
        var tag: String = "div"
        val classes: MutableList<String> = mutableListOf()
        var id: String? = null
        val attrs: MutableList<Pair<String, String>> = mutableListOf()
        var text: String? = null
        var multiply: Int = 1
        val children: MutableList<Node> = mutableListOf()
    }

    private fun parseSiblings(s: String): List<Node> =
        splitTopLevel(s, '+').map { parseChain(it.trim()) }

    private fun parseChain(s: String): Node {
        val parts = splitTopLevel(s, '>').map { parseNode(it.trim()) }
        for (i in 0 until parts.size - 1) parts[i].children.add(parts[i + 1])
        return parts.first()
    }

    private fun splitTopLevel(s: String, sep: Char): List<String> {
        val out = mutableListOf<String>()
        var depth = 0
        var start = 0
        for (i in s.indices) {
            when (s[i]) {
                '[', '{', '(' -> depth++
                ']', '}', ')' -> depth--
                sep -> if (depth == 0) {
                    out.add(s.substring(start, i)); start = i + 1
                }
            }
        }
        out.add(s.substring(start))
        return out
    }

    private fun parseNode(token: String): Node {
        val n = Node()
        var i = 0
        var tagParsed = false
        if (i < token.length && token[i].isLetter()) {
            val sb = StringBuilder()
            while (i < token.length && (token[i].isLetterOrDigit() || token[i] == '-')) {
                sb.append(token[i]); i++
            }
            n.tag = sb.toString()
            tagParsed = true
        }
        while (i < token.length) {
            when (token[i]) {
                '.' -> {
                    i++
                    val sb = StringBuilder()
                    while (i < token.length && (token[i].isLetterOrDigit() ||
                                token[i] == '-' || token[i] == '_' || token[i] == '$')) {
                        sb.append(token[i]); i++
                    }
                    if (sb.isNotEmpty()) n.classes.add(sb.toString())
                }
                '#' -> {
                    i++
                    val sb = StringBuilder()
                    while (i < token.length && (token[i].isLetterOrDigit() ||
                                token[i] == '-' || token[i] == '_' || token[i] == '$')) {
                        sb.append(token[i]); i++
                    }
                    if (sb.isNotEmpty()) n.id = sb.toString()
                }
                '[' -> {
                    val end = token.indexOf(']', i)
                    if (end < 0) { i = token.length; break }
                    parseAttrs(token.substring(i + 1, end)).forEach { n.attrs.add(it) }
                    i = end + 1
                }
                '{' -> {
                    val end = token.indexOf('}', i)
                    if (end < 0) { i = token.length; break }
                    n.text = token.substring(i + 1, end)
                    i = end + 1
                }
                '*' -> {
                    i++
                    val sb = StringBuilder()
                    while (i < token.length && token[i].isDigit()) { sb.append(token[i]); i++ }
                    n.multiply = sb.toString().toIntOrNull() ?: 1
                }
                else -> i++
            }
        }
        if (!tagParsed && (n.classes.isNotEmpty() || n.id != null)) n.tag = "div"
        return n
    }

    private fun parseAttrs(s: String): List<Pair<String, String>> {
        val out = mutableListOf<Pair<String, String>>()
        var i = 0
        while (i < s.length) {
            while (i < s.length && s[i].isWhitespace()) i++
            if (i >= s.length) break
            val name = StringBuilder()
            while (i < s.length && s[i] != '=' && !s[i].isWhitespace()) {
                name.append(s[i]); i++
            }
            var value = ""
            if (i < s.length && s[i] == '=') {
                i++
                if (i < s.length && (s[i] == '"' || s[i] == '\'')) {
                    val q = s[i]; i++
                    val v = StringBuilder()
                    while (i < s.length && s[i] != q) { v.append(s[i]); i++ }
                    if (i < s.length) i++
                    value = v.toString()
                } else {
                    val v = StringBuilder()
                    while (i < s.length && !s[i].isWhitespace()) { v.append(s[i]); i++ }
                    value = v.toString()
                }
            }
            if (name.isNotEmpty()) out.add(name.toString() to value)
        }
        return out
    }

    // ----------------------------------------------------------------
    // Render
    // ----------------------------------------------------------------
    private fun render(node: Node, depth: Int): String {
        if (node.multiply > 1) {
            val n = node.multiply
            return (1..n).joinToString("\n") { idx ->
                val cloned = cloneWithIndex(node, idx)
                cloned.multiply = 1
                render(cloned, depth)
            }
        }
        val indent = "  ".repeat(depth)
        val attrs = buildString {
            node.id?.let { append(" id=\"").append(it).append('"') }
            if (node.classes.isNotEmpty())
                append(" class=\"").append(node.classes.joinToString(" ")).append('"')
            for ((k, v) in node.attrs) {
                append(' ').append(k)
                if (v.isNotEmpty()) append("=\"").append(v).append('"')
            }
        }
        val tag = node.tag
        if (tag.lowercase() in VOID_TAGS) return "$indent<$tag$attrs>"
        return if (node.children.isEmpty()) {
            val inner = node.text ?: ""
            "$indent<$tag$attrs>$inner</$tag>"
        } else {
            val kids = node.children.joinToString("\n") { render(it, depth + 1) }
            "$indent<$tag$attrs>\n$kids\n$indent</$tag>"
        }
    }

    private fun cloneWithIndex(node: Node, idx: Int): Node {
        fun sub(s: String) = s.replace(Regex("\\$+")) { m ->
            idx.toString().padStart(m.value.length, '0')
        }
        val c = Node()
        c.tag = sub(node.tag)
        c.id = node.id?.let(::sub)
        node.classes.forEach { c.classes.add(sub(it)) }
        node.attrs.forEach { (k, v) -> c.attrs.add(sub(k) to sub(v)) }
        c.text = node.text?.let(::sub)
        c.multiply = node.multiply
        node.children.forEach { c.children.add(cloneWithIndex(it, idx)) }
        return c
    }
}
