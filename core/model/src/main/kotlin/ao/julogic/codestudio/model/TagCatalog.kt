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

/** Item leve usado pelos catálogos estáticos de tags/propriedades/palavras-chave. */
data class TagSuggestion(
    val tag: String,
    val description: String,
    val category: String? = null,
    val attributes: List<AttributeSpec> = emptyList()
)

/**
 * Catálogos estáticos de tags HTML, propriedades CSS e palavras-chave JS.
 * Descrições em Português (PT).
 */
object TagCatalog {

    val HTML_TAGS = listOf(
        TagSuggestion("a", "Define uma hiperligação para outra página ou recurso."),
        TagSuggestion("abbr", "Representa uma abreviatura ou acrónimo."),
        TagSuggestion("address", "Informações de contacto do artigo ou corpo mais próximo."),
        TagSuggestion("area", "Define uma área clicável dentro de um mapa de imagem."),
        TagSuggestion("article", "Composição autónoma dentro de um documento."),
        TagSuggestion("aside", "Conteúdo tangencialmente relacionado com o conteúdo principal."),
        TagSuggestion("audio", "Incorpora conteúdo de som no documento."),
        TagSuggestion("b", "Destaca o texto sem lhe atribuir importância adicional."),
        TagSuggestion("base", "Especifica o URL base para todos os URLs relativos."),
        TagSuggestion("blockquote", "Uma secção citada de outra fonte."),
        TagSuggestion("body", "Representa o conteúdo de um documento HTML."),
        TagSuggestion("br", "Produz uma quebra de linha no texto."),
        TagSuggestion("button", "Um botão clicável para formulários e interações."),
        TagSuggestion("canvas", "Usado para desenhar gráficos via JavaScript."),
        TagSuggestion("caption", "Especifica a legenda de uma tabela."),
        TagSuggestion("code", "Apresenta código em linha com tipo de letra monoespaçado."),
        TagSuggestion("col", "Especifica propriedades de coluna numa tabela."),
        TagSuggestion("colgroup", "Grupo de colunas numa tabela."),
        TagSuggestion("datalist", "Contém um conjunto de opções para inputs."),
        TagSuggestion("dd", "Descrição de um termo numa lista de definições."),
        TagSuggestion("details", "Widget de divulgação para informação adicional."),
        TagSuggestion("dialog", "Representa uma caixa de diálogo ou subjanela."),
        TagSuggestion("div", "Contentor genérico para conteúdo de fluxo."),
        TagSuggestion("dl", "Lista de definições com pares termo–descrição."),
        TagSuggestion("dt", "Um termo numa lista de definições."),
        TagSuggestion("em", "Marca texto com ênfase (itálico)."),
        TagSuggestion("embed", "Incorpora conteúdo externo (plugins)."),
        TagSuggestion("fieldset", "Agrupa controlos e rótulos dentro de um formulário."),
        TagSuggestion("figcaption", "Legenda para um elemento figure."),
        TagSuggestion("figure", "Conteúdo autónomo com legenda opcional."),
        TagSuggestion("footer", "Rodapé de uma secção ou página."),
        TagSuggestion("form", "Formulário interativo para entrada do utilizador."),
        TagSuggestion("h1", "Título de primeiro nível."),
        TagSuggestion("h2", "Título de segundo nível."),
        TagSuggestion("h3", "Título de terceiro nível."),
        TagSuggestion("h4", "Título de quarto nível."),
        TagSuggestion("h5", "Título de quinto nível."),
        TagSuggestion("h6", "Título de sexto nível."),
        TagSuggestion("head", "Contém metadados sobre o documento."),
        TagSuggestion("header", "Conteúdo introdutório ou ligações de navegação."),
        TagSuggestion("hr", "Uma quebra temática (linha horizontal)."),
        TagSuggestion("html", "Elemento raiz de uma página HTML."),
        TagSuggestion("i", "Texto em itálico, geralmente para termos técnicos."),
        TagSuggestion("iframe", "Incorpora outra página HTML em linha."),
        TagSuggestion("img", "Incorpora uma imagem no documento."),
        TagSuggestion("input", "Um controlo interativo para formulários."),
        TagSuggestion("label", "Rótulo para um item da interface."),
        TagSuggestion("li", "Um item de lista (ordenada ou não)."),
        TagSuggestion("link", "Define a relação entre o documento e um recurso externo."),
        TagSuggestion("main", "Conteúdo dominante do corpo do documento."),
        TagSuggestion("map", "Define um mapa de imagem com áreas clicáveis."),
        TagSuggestion("meta", "Metadados sobre o documento HTML."),
        TagSuggestion("nav", "Secção com ligações de navegação."),
        TagSuggestion("noscript", "Conteúdo alternativo para quando JavaScript está desativado."),
        TagSuggestion("object", "Incorpora um recurso externo."),
        TagSuggestion("ol", "Lista ordenada (numerada)."),
        TagSuggestion("option", "Uma opção dentro de um select."),
        TagSuggestion("p", "Um parágrafo de texto."),
        TagSuggestion("pre", "Texto pré-formatado, preservando espaços em branco."),
        TagSuggestion("progress", "Mostra o progresso de conclusão de uma tarefa."),
        TagSuggestion("script", "Incorpora ou referencia código executável."),
        TagSuggestion("section", "Uma secção autónoma de um documento."),
        TagSuggestion("select", "Controlo pendente para selecionar opções."),
        TagSuggestion("small", "Comentários laterais ou texto miudinho."),
        TagSuggestion("source", "Especifica recursos multimédia para áudio/vídeo."),
        TagSuggestion("span", "Contentor em linha para conteúdo textual."),
        TagSuggestion("strong", "Texto com forte importância (negrito)."),
        TagSuggestion("style", "Contém informação de estilos CSS."),
        TagSuggestion("summary", "Resumo para um elemento details."),
        TagSuggestion("svg", "Contentor para gráficos vetoriais SVG."),
        TagSuggestion("table", "Representa dados tabulares."),
        TagSuggestion("tbody", "Agrupa o conteúdo do corpo numa tabela."),
        TagSuggestion("td", "Uma célula numa linha de tabela."),
        TagSuggestion("template", "HTML que só é renderizado quando usado por script."),
        TagSuggestion("textarea", "Um controlo de texto multi-linha."),
        TagSuggestion("th", "Uma célula de cabeçalho numa tabela."),
        TagSuggestion("thead", "Agrupa o conteúdo do cabeçalho numa tabela."),
        TagSuggestion("title", "Define o título do documento."),
        TagSuggestion("tr", "Uma linha de células numa tabela."),
        TagSuggestion("ul", "Lista não ordenada (com marcadores)."),
        TagSuggestion("video", "Incorpora conteúdo de vídeo no documento.")
    )

    val CSS_PROPERTIES = listOf(
        TagSuggestion("align-content", "Alinha as linhas de um contentor flex no eixo transversal."),
        TagSuggestion("align-items", "Alinha itens flex no eixo transversal."),
        TagSuggestion("align-self", "Sobrepõe align-items para um item flex."),
        TagSuggestion("animation", "Abreviatura para propriedades de animação."),
        TagSuggestion("animation-delay", "Atraso antes de a animação começar."),
        TagSuggestion("animation-duration", "Duração de cada ciclo da animação."),
        TagSuggestion("animation-name", "Nome da animação @keyframes."),
        TagSuggestion("background", "Abreviatura para propriedades de fundo."),
        TagSuggestion("background-color", "Define a cor de fundo."),
        TagSuggestion("background-image", "Define uma ou mais imagens de fundo."),
        TagSuggestion("background-position", "Posição da imagem de fundo."),
        TagSuggestion("background-repeat", "Como a imagem de fundo é repetida."),
        TagSuggestion("background-size", "Tamanho da imagem de fundo."),
        TagSuggestion("border", "Abreviatura para largura, estilo e cor do contorno."),
        TagSuggestion("border-bottom", "Abreviatura para o contorno inferior."),
        TagSuggestion("border-color", "Cor do contorno."),
        TagSuggestion("border-left", "Abreviatura para o contorno esquerdo."),
        TagSuggestion("border-radius", "Arredonda os cantos de um elemento."),
        TagSuggestion("border-right", "Abreviatura para o contorno direito."),
        TagSuggestion("border-style", "Estilo do contorno (solid, dashed, etc)."),
        TagSuggestion("border-top", "Abreviatura para o contorno superior."),
        TagSuggestion("border-width", "Largura do contorno."),
        TagSuggestion("bottom", "Deslocamento inferior para elementos posicionados."),
        TagSuggestion("box-shadow", "Adiciona sombras em redor de um elemento."),
        TagSuggestion("box-sizing", "Define como a largura/altura são calculadas."),
        TagSuggestion("clear", "Indica os lados em que os floats não são permitidos."),
        TagSuggestion("color", "Define a cor do texto."),
        TagSuggestion("content", "Usado com pseudo-elementos ::before e ::after."),
        TagSuggestion("cursor", "Especifica o tipo de cursor do rato."),
        TagSuggestion("display", "Define o comportamento de exibição (block, flex, grid, etc)."),
        TagSuggestion("flex", "Abreviatura para flex-grow, flex-shrink e flex-basis."),
        TagSuggestion("flex-direction", "Direção dos itens flex (row, column)."),
        TagSuggestion("flex-grow", "Quanto um item flex cresce."),
        TagSuggestion("flex-shrink", "Quanto um item flex encolhe."),
        TagSuggestion("flex-wrap", "Se os itens flex quebram para novas linhas."),
        TagSuggestion("float", "Coloca o elemento à esquerda ou à direita."),
        TagSuggestion("font", "Abreviatura para propriedades de tipo de letra."),
        TagSuggestion("font-family", "Especifica o tipo de letra."),
        TagSuggestion("font-size", "Tamanho do tipo de letra."),
        TagSuggestion("font-style", "Estilo do tipo de letra (normal, itálico)."),
        TagSuggestion("font-weight", "Peso (espessura) do tipo de letra."),
        TagSuggestion("gap", "Define o espaçamento entre itens grid/flex."),
        TagSuggestion("grid", "Abreviatura para propriedades de grid."),
        TagSuggestion("grid-column", "Início/fim da coluna do grid."),
        TagSuggestion("grid-gap", "Espaçamento entre células do grid."),
        TagSuggestion("grid-row", "Início/fim da linha do grid."),
        TagSuggestion("grid-template-columns", "Define as colunas do grid."),
        TagSuggestion("grid-template-rows", "Define as linhas do grid."),
        TagSuggestion("height", "Define a altura de um elemento."),
        TagSuggestion("justify-content", "Alinha itens flex no eixo principal."),
        TagSuggestion("justify-items", "Alinha itens grid no eixo em linha."),
        TagSuggestion("left", "Deslocamento esquerdo para elementos posicionados."),
        TagSuggestion("letter-spacing", "Espaçamento entre caracteres."),
        TagSuggestion("line-height", "Define a altura da linha."),
        TagSuggestion("list-style", "Abreviatura para propriedades de estilo de lista."),
        TagSuggestion("margin", "Abreviatura para margem em todos os lados."),
        TagSuggestion("margin-bottom", "Margem inferior de um elemento."),
        TagSuggestion("margin-left", "Margem esquerda de um elemento."),
        TagSuggestion("margin-right", "Margem direita de um elemento."),
        TagSuggestion("margin-top", "Margem superior de um elemento."),
        TagSuggestion("max-height", "Altura máxima de um elemento."),
        TagSuggestion("max-width", "Largura máxima de um elemento."),
        TagSuggestion("min-height", "Altura mínima de um elemento."),
        TagSuggestion("min-width", "Largura mínima de um elemento."),
        TagSuggestion("object-fit", "Como o conteúdo se ajusta à sua caixa."),
        TagSuggestion("opacity", "Nível de transparência de um elemento."),
        TagSuggestion("outline", "Abreviatura para propriedades de contorno externo."),
        TagSuggestion("overflow", "O que acontece se o conteúdo transbordar."),
        TagSuggestion("overflow-x", "Comportamento do transbordo horizontal."),
        TagSuggestion("overflow-y", "Comportamento do transbordo vertical."),
        TagSuggestion("padding", "Abreviatura para preenchimento em todos os lados."),
        TagSuggestion("padding-bottom", "Preenchimento inferior de um elemento."),
        TagSuggestion("padding-left", "Preenchimento esquerdo de um elemento."),
        TagSuggestion("padding-right", "Preenchimento direito de um elemento."),
        TagSuggestion("padding-top", "Preenchimento superior de um elemento."),
        TagSuggestion("pointer-events", "Se o elemento reage a eventos do ponteiro."),
        TagSuggestion("position", "Método de posicionamento (static, relative, absolute, fixed)."),
        TagSuggestion("right", "Deslocamento direito para elementos posicionados."),
        TagSuggestion("text-align", "Alinhamento horizontal do texto."),
        TagSuggestion("text-decoration", "Decoração aplicada ao texto (sublinhado, etc)."),
        TagSuggestion("text-indent", "Indentação da primeira linha do texto."),
        TagSuggestion("text-overflow", "Como o texto transbordado é indicado (reticências)."),
        TagSuggestion("text-shadow", "Adiciona sombra ao texto."),
        TagSuggestion("text-transform", "Capitalização do texto."),
        TagSuggestion("top", "Deslocamento superior para elementos posicionados."),
        TagSuggestion("transform", "Aplica uma transformação 2D ou 3D."),
        TagSuggestion("transition", "Abreviatura para propriedades de transição."),
        TagSuggestion("transition-delay", "Atraso antes de a transição começar."),
        TagSuggestion("transition-duration", "Duração da transição."),
        TagSuggestion("transition-property", "Propriedade CSS a animar."),
        TagSuggestion("user-select", "Se o texto é selecionável."),
        TagSuggestion("vertical-align", "Alinhamento vertical de elementos em linha."),
        TagSuggestion("visibility", "Se um elemento está visível."),
        TagSuggestion("white-space", "Como os espaços em branco são tratados."),
        TagSuggestion("width", "Define a largura de um elemento."),
        TagSuggestion("word-break", "Como as palavras quebram no fim da linha."),
        TagSuggestion("word-spacing", "Espaçamento entre palavras."),
        TagSuggestion("z-index", "Ordem de empilhamento de um elemento.")
    )

    val JS_KEYWORDS = listOf(
        TagSuggestion("addEventListener", "Associa um manipulador de eventos a um elemento."),
        TagSuggestion("alert", "Mostra uma caixa de alerta com uma mensagem."),
        TagSuggestion("Array", "Cria um novo objeto array."),
        TagSuggestion("async", "Declara uma função assíncrona."),
        TagSuggestion("await", "Pausa uma função async até a promessa resolver."),
        TagSuggestion("Boolean", "Converte um valor num booleano."),
        TagSuggestion("break", "Sai de um ciclo ou de um switch."),
        TagSuggestion("case", "Define um caso num switch."),
        TagSuggestion("catch", "Captura erros de um bloco try."),
        TagSuggestion("class", "Declara uma classe."),
        TagSuggestion("clearInterval", "Cancela um temporizador setInterval."),
        TagSuggestion("clearTimeout", "Cancela um temporizador setTimeout."),
        TagSuggestion("confirm", "Mostra uma caixa de diálogo de confirmação."),
        TagSuggestion("console", "Acesso à consola de depuração."),
        TagSuggestion("console.log", "Escreve uma mensagem na consola."),
        TagSuggestion("console.error", "Escreve um erro na consola."),
        TagSuggestion("console.warn", "Escreve um aviso na consola."),
        TagSuggestion("const", "Declara uma constante com âmbito de bloco."),
        TagSuggestion("continue", "Salta para a próxima iteração de um ciclo."),
        TagSuggestion("Date", "Cria um objeto de data."),
        TagSuggestion("default", "Caso por defeito num switch."),
        TagSuggestion("delete", "Remove uma propriedade de um objeto."),
        TagSuggestion("do", "Inicia um ciclo do...while."),
        TagSuggestion("document", "Representa o documento HTML."),
        TagSuggestion("document.getElementById", "Obtém um elemento pelo seu ID."),
        TagSuggestion("document.querySelector", "Seleciona o primeiro elemento correspondente."),
        TagSuggestion("document.querySelectorAll", "Seleciona todos os elementos correspondentes."),
        TagSuggestion("document.createElement", "Cria um novo elemento HTML."),
        TagSuggestion("else", "Bloco alternativo de um if."),
        TagSuggestion("Error", "Cria um objeto de erro."),
        TagSuggestion("export", "Exporta funções/objetos de um módulo."),
        TagSuggestion("extends", "Estende uma classe (herança)."),
        TagSuggestion("false", "Valor booleano falso."),
        TagSuggestion("fetch", "Faz pedidos HTTP (devolve uma Promise)."),
        TagSuggestion("finally", "Bloco executado após try/catch."),
        TagSuggestion("for", "Cria um ciclo for."),
        TagSuggestion("forEach", "Chama uma função para cada elemento do array."),
        TagSuggestion("function", "Declara uma função."),
        TagSuggestion("if", "Instrução condicional."),
        TagSuggestion("import", "Importa funções/objetos de um módulo."),
        TagSuggestion("in", "Verifica se uma propriedade existe num objeto."),
        TagSuggestion("instanceof", "Testa se um objeto é instância de uma classe."),
        TagSuggestion("JSON", "Métodos para converter e analisar JSON."),
        TagSuggestion("JSON.parse", "Converte uma string JSON num objeto."),
        TagSuggestion("JSON.stringify", "Converte um objeto numa string JSON."),
        TagSuggestion("let", "Declara uma variável com âmbito de bloco."),
        TagSuggestion("localStorage", "API de armazenamento persistente no navegador."),
        TagSuggestion("Map", "Coleção de pares chave-valor."),
        TagSuggestion("Math", "Funções e constantes matemáticas."),
        TagSuggestion("Math.floor", "Arredonda para baixo até ao inteiro mais próximo."),
        TagSuggestion("Math.random", "Devolve um número aleatório entre 0 e 1."),
        TagSuggestion("Math.round", "Arredonda para o inteiro mais próximo."),
        TagSuggestion("new", "Cria uma nova instância de um objeto."),
        TagSuggestion("null", "Representa a ausência intencional de valor."),
        TagSuggestion("Number", "Converte um valor num número."),
        TagSuggestion("Object", "Objeto base do qual todos herdam."),
        TagSuggestion("parseInt", "Analisa uma string e devolve um inteiro."),
        TagSuggestion("parseFloat", "Analisa uma string e devolve um decimal."),
        TagSuggestion("Promise", "Representa uma operação assíncrona."),
        TagSuggestion("prompt", "Mostra uma caixa de diálogo com um campo de entrada."),
        TagSuggestion("return", "Devolve um valor de uma função."),
        TagSuggestion("Set", "Coleção de valores únicos."),
        TagSuggestion("setInterval", "Chama uma função em intervalos regulares."),
        TagSuggestion("setTimeout", "Chama uma função após um atraso."),
        TagSuggestion("String", "Converte um valor numa string."),
        TagSuggestion("super", "Chama o construtor da classe pai."),
        TagSuggestion("switch", "Instrução de ramificação múltipla."),
        TagSuggestion("this", "Refere-se ao objeto atual."),
        TagSuggestion("throw", "Lança uma exceção."),
        TagSuggestion("true", "Valor booleano verdadeiro."),
        TagSuggestion("try", "Inicia um bloco try...catch."),
        TagSuggestion("typeof", "Devolve o tipo de uma variável."),
        TagSuggestion("undefined", "Representa um valor indefinido."),
        TagSuggestion("var", "Declara uma variável com âmbito de função."),
        TagSuggestion("void", "Avalia uma expressão e devolve undefined."),
        TagSuggestion("while", "Cria um ciclo while."),
        TagSuggestion("window", "Objeto global window."),
        TagSuggestion("yield", "Pausa e retoma uma função geradora.")
    )

    // ==============================================================
    //                     Metadados: categorias
    // ==============================================================

    private val HTML_CATEGORIES: Map<String, Set<String>> = mapOf(
        "Metadados" to setOf("head", "meta", "title", "link", "base", "style", "script", "noscript", "template"),
        "Secções" to setOf("html", "body", "header", "footer", "main", "nav", "section", "article", "aside", "address"),
        "Títulos" to setOf("h1", "h2", "h3", "h4", "h5", "h6"),
        "Texto" to setOf("p", "blockquote", "pre", "hr", "br", "span", "em", "strong", "b", "i", "small", "code", "abbr", "cite", "mark", "sub", "sup"),
        "Listas" to setOf("ul", "ol", "li", "dl", "dt", "dd"),
        "Formulário" to setOf("form", "input", "button", "select", "option", "textarea", "label", "fieldset", "legend", "datalist", "output", "progress", "meter"),
        "Multimédia" to setOf("img", "audio", "video", "source", "track", "picture", "canvas", "svg", "embed", "object", "iframe", "area", "map"),
        "Tabela" to setOf("table", "thead", "tbody", "tfoot", "tr", "td", "th", "caption", "col", "colgroup"),
        "Interativo" to setOf("a", "details", "summary", "dialog", "menu"),
        "Contentor" to setOf("div", "figure", "figcaption")
    )

    private val CSS_CATEGORIES: Map<String, (String) -> Boolean> = mapOf(
        "Layout" to { p: String ->
            p.startsWith("flex") || p.startsWith("grid") || p.startsWith("justify") || p.startsWith("align") ||
                p in setOf("display", "position", "float", "clear", "gap", "top", "right", "bottom", "left", "z-index", "order")
        },
        "Caixa" to { p: String ->
            p.startsWith("margin") || p.startsWith("padding") || p.startsWith("border") ||
                p in setOf("width", "height", "min-width", "min-height", "max-width", "max-height", "box-sizing", "box-shadow", "outline")
        },
        "Tipografia" to { p: String ->
            p.startsWith("font") || p.startsWith("text") || p.startsWith("word") || p.startsWith("letter") ||
                p in setOf("line-height", "white-space", "vertical-align", "list-style")
        },
        "Cor" to { p: String ->
            p == "color" || p == "opacity" || p.startsWith("background")
        },
        "Efeitos" to { p: String ->
            p.startsWith("transform") || p.startsWith("transition") || p.startsWith("animation") || p == "filter" || p == "cursor"
        },
        "Overflow" to { p: String -> p.startsWith("overflow") || p == "visibility" || p == "clip-path" }
    )

    private val JS_GLOBAL_OBJECTS = setOf(
        "console", "document", "window", "Math", "JSON", "Date", "Array", "Object",
        "String", "Number", "Boolean", "Map", "Set", "Promise", "Error", "localStorage"
    )
    private val JS_CONTROL_FLOW = setOf(
        "if", "else", "for", "while", "do", "switch", "case", "default", "break",
        "continue", "return", "try", "catch", "finally", "throw"
    )
    private val JS_DECLARATIONS = setOf(
        "var", "let", "const", "function", "class", "extends", "super", "new",
        "async", "await", "yield", "import", "export", "this"
    )

    fun categoryForHtmlTag(tag: String): String? =
        HTML_CATEGORIES.entries.firstOrNull { tag in it.value }?.key

    fun categoryForCssProperty(prop: String): String? =
        CSS_CATEGORIES.entries.firstOrNull { it.value(prop) }?.key ?: "Diversos"

    fun categoryForJsKeyword(name: String): String? = when {
        name in JS_GLOBAL_OBJECTS || name.substringBefore('.') in JS_GLOBAL_OBJECTS -> "Global"
        name in JS_CONTROL_FLOW -> "Controlo de fluxo"
        name in JS_DECLARATIONS -> "Declaração"
        name.contains('.') -> "Método"
        name.first().isUpperCase() -> "Construtor"
        name in setOf("true", "false", "null", "undefined") -> "Literal"
        else -> "Função"
    }

    // ==============================================================
    //                     Metadados: atributos
    // ==============================================================

    private val HTML_ATTR_META: Map<String, List<AttributeSpec>> = mapOf(
        "a" to listOf(
            AttributeSpec("href", AttrType.URL, "URL para onde a hiperligação aponta."),
            AttributeSpec("target", AttrType.ENUM, "Onde abrir a ligação (_blank, _self)."),
            AttributeSpec("rel", AttrType.ENUM, "Relação entre o documento atual e o destino."),
            AttributeSpec("download", AttrType.STRING, "Pede ao utilizador para guardar o URL.")
        ),
        "img" to listOf(
            AttributeSpec("src", AttrType.URL, "URL da imagem."),
            AttributeSpec("alt", AttrType.STRING, "Texto alternativo que descreve a imagem."),
            AttributeSpec("width", AttrType.NUMBER, "Largura da imagem (px)."),
            AttributeSpec("height", AttrType.NUMBER, "Altura da imagem (px)."),
            AttributeSpec("loading", AttrType.ENUM, "Estratégia de carregamento: lazy ou eager.")
        ),
        "input" to listOf(
            AttributeSpec("type", AttrType.ENUM, "Tipo do input (text, email, password, number, ...)."),
            AttributeSpec("name", AttrType.STRING, "Nome do campo submetido com o formulário."),
            AttributeSpec("value", AttrType.STRING, "Valor inicial do input."),
            AttributeSpec("placeholder", AttrType.STRING, "Texto de dica mostrado quando vazio."),
            AttributeSpec("required", AttrType.BOOLEAN, "Marca o campo como obrigatório."),
            AttributeSpec("disabled", AttrType.BOOLEAN, "Desativa o input."),
            AttributeSpec("readonly", AttrType.BOOLEAN, "Torna o input só de leitura."),
            AttributeSpec("min", AttrType.NUMBER, "Valor mínimo (para number/date)."),
            AttributeSpec("max", AttrType.NUMBER, "Valor máximo (para number/date).")
        ),
        "button" to listOf(
            AttributeSpec("type", AttrType.ENUM, "Tipo do botão (button, submit, reset)."),
            AttributeSpec("disabled", AttrType.BOOLEAN, "Desativa o botão."),
            AttributeSpec("onclick", AttrType.EVENT, "Manipulador JavaScript do clique."),
            AttributeSpec("name", AttrType.STRING, "Nome do campo de formulário.")
        ),
        "form" to listOf(
            AttributeSpec("action", AttrType.URL, "URL para onde os dados são submetidos."),
            AttributeSpec("method", AttrType.ENUM, "Método HTTP (get, post)."),
            AttributeSpec("enctype", AttrType.MIME, "Tipo de codificação da submissão."),
            AttributeSpec("autocomplete", AttrType.ENUM, "Autocompletar do formulário on/off."),
            AttributeSpec("novalidate", AttrType.BOOLEAN, "Desativa a validação do formulário.")
        ),
        "link" to listOf(
            AttributeSpec("rel", AttrType.ENUM, "Relação (stylesheet, icon, preconnect)."),
            AttributeSpec("href", AttrType.URL, "URL do recurso ligado."),
            AttributeSpec("type", AttrType.MIME, "Tipo MIME do recurso."),
            AttributeSpec("media", AttrType.STRING, "Media query para o recurso.")
        ),
        "script" to listOf(
            AttributeSpec("src", AttrType.URL, "URL de um script externo."),
            AttributeSpec("type", AttrType.MIME, "Tipo MIME (ex.: module)."),
            AttributeSpec("async", AttrType.BOOLEAN, "Carrega o script de forma assíncrona."),
            AttributeSpec("defer", AttrType.BOOLEAN, "Adia a execução até o DOM ser analisado.")
        ),
        "meta" to listOf(
            AttributeSpec("name", AttrType.STRING, "Nome do metadado (viewport, description, ...)."),
            AttributeSpec("content", AttrType.STRING, "Valor do metadado."),
            AttributeSpec("charset", AttrType.ENUM, "Codificação de caracteres (normalmente UTF-8)."),
            AttributeSpec("http-equiv", AttrType.ENUM, "Equivalente a um cabeçalho HTTP.")
        ),
        "label" to listOf(
            AttributeSpec("for", AttrType.ID_REF, "ID do input a que este rótulo pertence.")
        ),
        "video" to listOf(
            AttributeSpec("src", AttrType.URL, "URL do vídeo."),
            AttributeSpec("controls", AttrType.BOOLEAN, "Mostra os controlos de reprodução."),
            AttributeSpec("autoplay", AttrType.BOOLEAN, "Inicia a reprodução automaticamente."),
            AttributeSpec("loop", AttrType.BOOLEAN, "Repete a reprodução."),
            AttributeSpec("muted", AttrType.BOOLEAN, "Inicia sem som."),
            AttributeSpec("poster", AttrType.URL, "Imagem mostrada antes da reprodução.")
        ),
        "audio" to listOf(
            AttributeSpec("src", AttrType.URL, "URL do áudio."),
            AttributeSpec("controls", AttrType.BOOLEAN, "Mostra os controlos de reprodução."),
            AttributeSpec("autoplay", AttrType.BOOLEAN, "Inicia a reprodução automaticamente."),
            AttributeSpec("loop", AttrType.BOOLEAN, "Repete a reprodução.")
        ),
        "iframe" to listOf(
            AttributeSpec("src", AttrType.URL, "URL a incorporar."),
            AttributeSpec("width", AttrType.NUMBER, "Largura do frame."),
            AttributeSpec("height", AttrType.NUMBER, "Altura do frame."),
            AttributeSpec("allow", AttrType.STRING, "Política de permissões."),
            AttributeSpec("loading", AttrType.ENUM, "lazy ou eager.")
        )
    )

    /** Atributos documentados para [tag], ou vazio se nada específico for conhecido. */
    fun attributesFor(tag: String): List<AttributeSpec> = HTML_ATTR_META[tag] ?: emptyList()
}
