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

import ao.julogic.codestudio.model.SuggestionItem
import ao.julogic.codestudio.model.SuggestionKind
import ao.julogic.codestudio.model.TagCatalog

/**
 * Motor IntelliSense profissional: sugestões sensíveis ao contexto para HTML/CSS/JS.
 *
 * Deteta o que o utilizador está a escrever (tag, nome de atributo, valor de atributo,
 * propriedade CSS, valor CSS, acesso a membro JS) e devolve uma lista focada de
 * sugestões com modelos de inserção ricos (o carácter literal "▮" marca a posição
 * do cursor após a inserção).
 */
object IntelliSense {

    // Marcador de cursor usado dentro das strings `insertion`.
    const val CARET = "▮"

    // ==============================================================
    //                          HTML
    // ==============================================================

    // Atributos comuns por tag (mais úteis primeiro).
    private val ATTRS_BY_TAG: Map<String, List<Pair<String, String>>> = mapOf(
        "a" to listOf(
            "href" to "URL para onde a hiperligação aponta.",
            "target" to "Onde abrir o documento ligado (_blank, _self).",
            "rel" to "Relação entre o documento atual e o ligado.",
            "download" to "Solicita ao utilizador para guardar o URL ligado."
        ),
        "img" to listOf(
            "src" to "URL da imagem.",
            "alt" to "Texto alternativo que descreve a imagem.",
            "width" to "Largura da imagem (px).",
            "height" to "Altura da imagem (px).",
            "loading" to "Estratégia de carregamento: lazy ou eager."
        ),
        "input" to listOf(
            "type" to "Tipo de entrada (text, email, password, number, ...).",
            "name" to "Nome do campo submetido com o formulário.",
            "value" to "Valor inicial do campo.",
            "placeholder" to "Texto de sugestão exibido quando vazio.",
            "required" to "Marca o campo como obrigatório.",
            "disabled" to "Desativa o campo.",
            "readonly" to "Torna o campo apenas de leitura.",
            "min" to "Valor mínimo (para número/data).",
            "max" to "Valor máximo (para número/data).",
            "pattern" to "Padrão regex para validação."
        ),
        "button" to listOf(
            "type" to "Tipo do botão (button, submit, reset).",
            "disabled" to "Desativa o botão.",
            "onclick" to "Manipulador de clique JavaScript.",
            "name" to "Nome do campo do formulário."
        ),
        "form" to listOf(
            "action" to "URL para onde os dados do formulário são enviados.",
            "method" to "Método HTTP (get, post).",
            "enctype" to "Tipo de codificação da submissão.",
            "autocomplete" to "Preenchimento automático on/off.",
            "novalidate" to "Desativa a validação do formulário."
        ),
        "link" to listOf(
            "rel" to "Relação (stylesheet, icon, preconnect).",
            "href" to "URL do recurso ligado.",
            "type" to "Tipo MIME do recurso ligado.",
            "media" to "Media query aplicável ao recurso."
        ),
        "script" to listOf(
            "src" to "URL de um script externo.",
            "type" to "Tipo MIME (por exemplo, module).",
            "async" to "Carrega o script de forma assíncrona.",
            "defer" to "Adia a execução até o DOM ser lido."
        ),
        "meta" to listOf(
            "name" to "Nome do metadado (viewport, description, ...).",
            "content" to "Valor do metadado.",
            "charset" to "Codificação de caracteres (normalmente UTF-8).",
            "http-equiv" to "Equivalente a um cabeçalho HTTP."
        ),
        "label" to listOf(
            "for" to "ID do campo ao qual esta etiqueta está associada."
        ),
        "video" to listOf(
            "src" to "URL do vídeo.",
            "controls" to "Mostra os controlos de reprodução.",
            "autoplay" to "Inicia a reprodução automaticamente.",
            "loop" to "Reproduz em ciclo.",
            "muted" to "Inicia sem som.",
            "poster" to "Imagem exibida antes da reprodução."
        ),
        "audio" to listOf(
            "src" to "URL do áudio.",
            "controls" to "Mostra os controlos de reprodução.",
            "autoplay" to "Inicia a reprodução automaticamente.",
            "loop" to "Reproduz em ciclo."
        )
    )

    // Atributos globais disponíveis em todos os elementos.
    private val GLOBAL_ATTRS = listOf(
        "id" to "Identificador único do elemento.",
        "class" to "Lista de classes CSS separadas por espaço.",
        "style" to "Estilos CSS inline.",
        "title" to "Informação adicional (dica).",
        "hidden" to "Oculta o elemento.",
        "tabindex" to "Ordem de tabulação do elemento.",
        "role" to "Papel ARIA para acessibilidade.",
        "aria-label" to "Rótulo acessível do elemento.",
        "data-" to "Atributo de dados personalizado.",
        "onclick" to "Manipulador de clique JavaScript.",
        "onchange" to "Manipulador de alteração JavaScript.",
        "oninput" to "Manipulador de entrada JavaScript."
    )

    // Conjuntos específicos de valores para atributos conhecidos.
    private val ATTR_VALUES: Map<String, List<Pair<String, String>>> = mapOf(
        "type" to listOf(
            "text" to "Entrada de texto de uma linha.",
            "password" to "Entrada de palavra-passe (mascarada).",
            "email" to "Entrada de endereço de e-mail.",
            "number" to "Entrada numérica.",
            "tel" to "Entrada de número telefónico.",
            "url" to "Entrada de URL.",
            "search" to "Campo de pesquisa.",
            "date" to "Seletor de data.",
            "time" to "Seletor de hora.",
            "datetime-local" to "Seletor de data e hora locais.",
            "checkbox" to "Caixa de verificação.",
            "radio" to "Botão de rádio.",
            "file" to "Seletor de ficheiros.",
            "submit" to "Botão de submissão.",
            "reset" to "Botão de reposição.",
            "button" to "Botão genérico.",
            "color" to "Seletor de cor.",
            "range" to "Barra deslizante.",
            "hidden" to "Campo oculto."
        ),
        "target" to listOf(
            "_blank" to "Abrir num novo separador.",
            "_self" to "Abrir no mesmo enquadramento (padrão).",
            "_parent" to "Abrir no enquadramento pai.",
            "_top" to "Abrir no contexto de topo."
        ),
        "rel" to listOf(
            "stylesheet" to "Folha de estilos CSS externa.",
            "icon" to "Ícone do site (favicon).",
            "noopener" to "Impede acesso a window.opener a partir da nova página.",
            "noreferrer" to "Omite o cabeçalho Referer.",
            "preconnect" to "Sugere ligação antecipada à origem.",
            "preload" to "Pré-carrega um recurso.",
            "canonical" to "URL preferido para este conteúdo."
        ),
        "method" to listOf(
            "get" to "HTTP GET.",
            "post" to "HTTP POST.",
            "dialog" to "Submeter através de <dialog>."
        ),
        "loading" to listOf(
            "lazy" to "Carrega quando próximo da viewport.",
            "eager" to "Carrega imediatamente."
        ),
        "autocomplete" to listOf(
            "on" to "Ativa o preenchimento automático.",
            "off" to "Desativa o preenchimento automático.",
            "name" to "Nome completo.",
            "email" to "Endereço de e-mail.",
            "username" to "Nome de utilizador.",
            "current-password" to "Palavra-passe atual.",
            "new-password" to "Nova palavra-passe.",
            "one-time-code" to "Código de verificação único.",
            "tel" to "Telefone.",
            "street-address" to "Morada completa.",
            "postal-code" to "Código postal.",
            "country" to "Código do país.",
            "cc-number" to "Número de cartão de crédito.",
            "cc-exp" to "Validade do cartão de crédito."
        ),
        "enctype" to listOf(
            "application/x-www-form-urlencoded" to "Formulário codificado por URL (padrão).",
            "multipart/form-data" to "Necessário para envio de ficheiros.",
            "text/plain" to "Submissão em texto simples."
        ),
        "inputmode" to listOf(
            "text" to "Teclado de texto padrão.",
            "numeric" to "Teclado numérico.",
            "decimal" to "Teclado decimal.",
            "tel" to "Teclado telefónico.",
            "email" to "Teclado para e-mail.",
            "url" to "Teclado para URL.",
            "search" to "Teclado de pesquisa.",
            "none" to "Sem teclado virtual."
        ),
        "decoding" to listOf(
            "sync" to "Descodifica sincronamente.",
            "async" to "Descodifica assincronamente.",
            "auto" to "O navegador decide."
        ),
        "crossorigin" to listOf(
            "anonymous" to "CORS sem credenciais.",
            "use-credentials" to "CORS com credenciais."
        ),
        "referrerpolicy" to listOf(
            "no-referrer" to "Nunca envia Referer.",
            "origin" to "Envia apenas a origem.",
            "strict-origin-when-cross-origin" to "Política moderna padrão.",
            "same-origin" to "Apenas em pedidos da mesma origem."
        ),
        "role" to listOf(
            "button" to "Botão interativo.",
            "link" to "Hiperligação.",
            "navigation" to "Marco de navegação.",
            "main" to "Marco do conteúdo principal.",
            "banner" to "Marco de cabeçalho do site.",
            "contentinfo" to "Marco de rodapé do site.",
            "complementary" to "Conteúdo complementar.",
            "search" to "Marco de pesquisa.",
            "dialog" to "Janela de diálogo.",
            "alert" to "Mensagem importante sensível ao tempo.",
            "status" to "Mensagem de estado.",
            "tab" to "Separador de uma lista de separadores.",
            "tabpanel" to "Painel associado a um separador.",
            "menu" to "Menu de comandos.",
            "menuitem" to "Item dentro de um menu."
        ),
        // Alguns valores comuns para atributos booleanos/simples adicionais.
        "dir" to listOf(
            "ltr" to "Da esquerda para a direita.",
            "rtl" to "Da direita para a esquerda.",
            "auto" to "O navegador decide."
        ),
        "spellcheck" to listOf(
            "true" to "Ativa verificação ortográfica.",
            "false" to "Desativa verificação ortográfica."
        ),
        "draggable" to listOf(
            "true" to "Elemento é arrastável.",
            "false" to "Elemento não é arrastável."
        ),
        "contenteditable" to listOf(
            "true" to "Conteúdo é editável pelo utilizador.",
            "false" to "Conteúdo não é editável.",
            "plaintext-only" to "Editável apenas como texto simples."
        )
    )

    // Classes utilitárias do Bootstrap 5 — úteis ao escrever dentro de class="…"
    private val BOOTSTRAP_CLASSES = listOf(
        "container" to "Container Bootstrap de largura fixa.",
        "container-fluid" to "Container Bootstrap de largura total.",
        "row" to "Linha da grelha Bootstrap.",
        "col" to "Coluna automática Bootstrap.",
        "col-12" to "Coluna de largura total em todos os ecrãs.",
        "col-md-6" to "Meia largura em ecrãs médios ou maiores.",
        "col-lg-4" to "Um terço em ecrãs grandes ou maiores.",
        "btn" to "Classe base de botão Bootstrap.",
        "btn-primary" to "Botão com tema primário.",
        "btn-secondary" to "Botão com tema secundário.",
        "btn-success" to "Botão com tema sucesso.",
        "btn-danger" to "Botão com tema de perigo.",
        "btn-outline-primary" to "Botão contornado primário.",
        "btn-lg" to "Botão grande.",
        "btn-sm" to "Botão pequeno.",
        "card" to "Componente de cartão Bootstrap.",
        "card-body" to "Corpo do cartão.",
        "card-title" to "Título do cartão.",
        "card-text" to "Texto do corpo do cartão.",
        "navbar" to "Barra de navegação.",
        "navbar-expand-lg" to "Navbar expande em ecrãs grandes.",
        "nav-link" to "Estilo de ligação de navegação.",
        "form-control" to "Estilo de campo de formulário Bootstrap.",
        "form-label" to "Estilo de etiqueta de formulário.",
        "form-check" to "Invólucro de campo de verificação.",
        "alert" to "Componente de alerta Bootstrap.",
        "alert-success" to "Variante de alerta de sucesso.",
        "alert-danger" to "Variante de alerta de perigo.",
        "d-flex" to "display: flex.",
        "d-none" to "display: none.",
        "d-block" to "display: block.",
        "justify-content-center" to "Flex: centrar conteúdo.",
        "align-items-center" to "Flex: alinhar itens ao centro.",
        "text-center" to "Texto centrado.",
        "text-primary" to "Cor de texto primária.",
        "text-muted" to "Cor de texto atenuada.",
        "bg-primary" to "Fundo com tema primário.",
        "bg-light" to "Fundo claro.",
        "bg-dark" to "Fundo escuro.",
        "p-3" to "padding: 1rem em todos os lados.",
        "m-3" to "margin: 1rem em todos os lados.",
        "mt-3" to "margin-top: 1rem.",
        "mb-3" to "margin-bottom: 1rem.",
        "ms-3" to "margin-start: 1rem.",
        "me-3" to "margin-end: 1rem.",
        "py-2" to "Padding vertical de 0.5rem.",
        "px-2" to "Padding horizontal de 0.5rem.",
        "g-3" to "Espaçamento da grelha de 1rem.",
        "gap-2" to "Gap de Flex/Grid de 0.5rem.",
        "rounded" to "border-radius: 0.25rem.",
        "rounded-circle" to "Totalmente arredondado (círculo).",
        "rounded-pill" to "Border-radius em forma de comprimido.",
        "shadow" to "Utilitário de sombra.",
        "shadow-sm" to "Sombra pequena.",
        "shadow-lg" to "Sombra grande.",
        "w-100" to "width: 100%.",
        "h-100" to "height: 100%.",
        "mx-auto" to "Margens horizontais automáticas (centrar).",
        "position-relative" to "position: relative.",
        "position-absolute" to "position: absolute.",
        "position-fixed" to "position: fixed.",
        "position-sticky" to "position: sticky.",
        "fixed-top" to "Fixo no topo da viewport.",
        "sticky-top" to "Colado no topo.",
        "fw-bold" to "font-weight: bold.",
        "fw-light" to "font-weight: light.",
        "fs-1" to "Escala de tamanho 1 (maior).",
        "fs-3" to "Escala de tamanho 3.",
        "fs-5" to "Escala de tamanho 5.",
        "lead" to "Destaca um parágrafo.",
        "display-1" to "Cabeçalho de destaque grande.",
        "text-uppercase" to "Transforma texto em maiúsculas.",
        "text-truncate" to "Trunca texto com reticências.",
        "text-end" to "Texto alinhado à direita.",
        "text-white" to "Cor de texto branca.",
        "text-success" to "Cor de texto de sucesso.",
        "text-danger" to "Cor de texto de perigo.",
        "text-warning" to "Cor de texto de aviso.",
        "bg-success" to "Fundo com tema sucesso.",
        "bg-danger" to "Fundo com tema perigo.",
        "bg-warning" to "Fundo com tema aviso.",
        "bg-info" to "Fundo com tema informação.",
        "bg-white" to "Fundo branco.",
        "bg-transparent" to "Fundo transparente.",
        "border" to "Adiciona uma borda de 1px.",
        "border-0" to "Remove a borda.",
        "border-primary" to "Borda com tema primário.",
        "btn-warning" to "Botão com tema aviso.",
        "btn-info" to "Botão com tema informação.",
        "btn-link" to "Botão com aspecto de ligação.",
        "btn-outline-secondary" to "Botão contornado secundário.",
        "btn-group" to "Grupo de botões.",
        "input-group" to "Agrupa campos com prefixo/sufixo.",
        "form-select" to "Estilo de seleção Bootstrap.",
        "form-check-input" to "Campo de verificação.",
        "form-check-label" to "Etiqueta de verificação.",
        "form-floating" to "Formulário com etiquetas flutuantes.",
        "modal" to "Invólucro de janela modal.",
        "modal-dialog" to "Caixa do modal.",
        "modal-content" to "Conteúdo do modal.",
        "modal-header" to "Cabeçalho do modal.",
        "modal-body" to "Corpo do modal.",
        "modal-footer" to "Rodapé do modal.",
        "carousel" to "Carrossel Bootstrap.",
        "carousel-inner" to "Invólucro interno do carrossel.",
        "carousel-item" to "Slide individual do carrossel.",
        "dropdown" to "Container do menu suspenso.",
        "dropdown-menu" to "Lista do menu suspenso.",
        "dropdown-item" to "Item do menu suspenso.",
        "list-group" to "Grupo de lista vertical.",
        "list-group-item" to "Item de grupo de lista.",
        "badge" to "Distintivo Bootstrap.",
        "alert-warning" to "Variante de alerta de aviso.",
        "alert-info" to "Variante de alerta de informação.",
        "alert-dismissible" to "Alerta dispensável.",
        "spinner-border" to "Spinner com borda.",
        "spinner-grow" to "Spinner com crescimento.",
        "progress" to "Invólucro de barra de progresso.",
        "progress-bar" to "Preenchimento da barra de progresso.",
        "table" to "Tabela Bootstrap.",
        "table-striped" to "Tabela com linhas alternadas.",
        "table-hover" to "Realce ao passar o cursor.",
        "table-bordered" to "Tabela com bordas.",
        "table-dark" to "Variante escura de tabela.",
        "nav" to "Navegação base.",
        "nav-tabs" to "Navegação em separadores.",
        "nav-pills" to "Navegação em pastilhas.",
        "nav-item" to "Item de navegação.",
        "navbar-brand" to "Marca/logotipo da navbar.",
        "navbar-toggler" to "Botão de alternância da navbar.",
        "navbar-nav" to "Lista de navegação da navbar.",
        "offcanvas" to "Barra lateral off-canvas.",
        "tooltip" to "Invólucro de tooltip.",
        "popover" to "Invólucro de popover.",
        "visually-hidden" to "Oculto visualmente, disponível a leitores de ecrã.",
        "img-fluid" to "Imagem responsiva (max-width 100%).",
        "img-thumbnail" to "Estilo de miniatura para imagens.",
        "ratio" to "Invólucro de proporção responsiva.",
        "ratio-16x9" to "Proporção 16:9.",
        "container-md" to "Container com largura de breakpoint médio.",
        "container-lg" to "Container com largura de breakpoint grande."
    )

    // Snippets HTML (estilo Emmet).
    private val HTML_SNIPPETS = listOf(
        SuggestionItem(
            label = "html5",
            description = "Modelo base HTML5 (documento completo).",
            kind = SuggestionKind.SNIPPET,
            insertion = "<!DOCTYPE html>\n<html lang=\"pt\">\n<head>\n  <meta charset=\"UTF-8\">\n  <meta name=\"viewport\" content=\"width=device-width, initial-scale=1.0\">\n  <title>${CARET}</title>\n</head>\n<body>\n  \n</body>\n</html>"
        ),
        SuggestionItem(
            label = "link:css",
            description = "Tag <link> para folha de estilos externa.",
            kind = SuggestionKind.SNIPPET,
            insertion = "<link rel=\"stylesheet\" href=\"${CARET}\">"
        ),
        SuggestionItem(
            label = "script:src",
            description = "Tag <script> para script externo.",
            kind = SuggestionKind.SNIPPET,
            insertion = "<script src=\"${CARET}\"></script>"
        ),
        SuggestionItem(
            label = "bootstrap-cdn",
            description = "Ligações CDN do Bootstrap 5 (CSS + JS).",
            kind = SuggestionKind.SNIPPET,
            insertion = "<link href=\"https://cdn.jsdelivr.net/npm/bootstrap@5.3.2/dist/css/bootstrap.min.css\" rel=\"stylesheet\">\n<script src=\"https://cdn.jsdelivr.net/npm/bootstrap@5.3.2/dist/js/bootstrap.bundle.min.js\"></script>${CARET}"
        ),
        SuggestionItem(
            label = "viewport",
            description = "Meta tag viewport responsiva.",
            kind = SuggestionKind.SNIPPET,
            insertion = "<meta name=\"viewport\" content=\"width=device-width, initial-scale=1.0\">${CARET}"
        ),
        SuggestionItem(
            label = "semantic-layout",
            description = "Esqueleto semântico header/nav/main/footer.",
            kind = SuggestionKind.SNIPPET,
            insertion = "<header>\n  <nav aria-label=\"Primária\">\n    ${CARET}\n  </nav>\n</header>\n<main>\n  <article>\n    \n  </article>\n</main>\n<footer>\n  \n</footer>"
        ),
        SuggestionItem(
            label = "figure-img",
            description = "Figura com imagem e legenda.",
            kind = SuggestionKind.SNIPPET,
            insertion = "<figure>\n  <img src=\"${CARET}\" alt=\"\">\n  <figcaption></figcaption>\n</figure>"
        ),
        SuggestionItem(
            label = "form-field",
            description = "Par de etiqueta + campo acessível.",
            kind = SuggestionKind.SNIPPET,
            insertion = "<label for=\"${CARET}\"></label>\n<input id=\"\" name=\"\" type=\"text\">"
        ),
        SuggestionItem(
            label = "picture-source",
            description = "<picture> responsivo com direção artística.",
            kind = SuggestionKind.SNIPPET,
            insertion = "<picture>\n  <source media=\"(min-width: 768px)\" srcset=\"${CARET}\">\n  <img src=\"\" alt=\"\">\n</picture>"
        ),
        SuggestionItem(
            label = "details-summary",
            description = "Widget nativo de divulgação.",
            kind = SuggestionKind.SNIPPET,
            insertion = "<details>\n  <summary>${CARET}</summary>\n  \n</details>"
        ),
        SuggestionItem(
            label = "dialog-modal",
            description = "Modal nativo com <dialog>.",
            kind = SuggestionKind.SNIPPET,
            insertion = "<dialog id=\"${CARET}\">\n  <form method=\"dialog\">\n    \n    <button value=\"close\">Fechar</button>\n  </form>\n</dialog>"
        ),
        SuggestionItem(
            label = "og-meta",
            description = "Meta tags Open Graph para redes sociais.",
            kind = SuggestionKind.SNIPPET,
            insertion = "<meta property=\"og:title\" content=\"${CARET}\">\n<meta property=\"og:description\" content=\"\">\n<meta property=\"og:image\" content=\"\">\n<meta property=\"og:type\" content=\"website\">"
        )
    )

    // ==============================================================
    //                          CSS
    // ==============================================================

    // Listas específicas de valores por propriedade CSS.
    private val CSS_VALUES: Map<String, List<Pair<String, String>>> = mapOf(
        "display" to listOf(
            "block" to "Caixa em bloco.",
            "inline" to "Caixa em linha.",
            "inline-block" to "Container em bloco de nível linha.",
            "flex" to "Container flex.",
            "inline-flex" to "Container flex em linha.",
            "grid" to "Container em grelha.",
            "inline-grid" to "Container em grelha em linha.",
            "none" to "Remove o elemento do layout."
        ),
        "position" to listOf(
            "static" to "Posição normal no fluxo (padrão).",
            "relative" to "Relativa à posição normal.",
            "absolute" to "Relativa ao ancestral posicionado mais próximo.",
            "fixed" to "Relativa à viewport.",
            "sticky" to "Alterna entre relative e fixed."
        ),
        "flex-direction" to listOf(
            "row" to "Da esquerda para a direita.",
            "row-reverse" to "Da direita para a esquerda.",
            "column" to "De cima para baixo.",
            "column-reverse" to "De baixo para cima."
        ),
        "justify-content" to listOf(
            "flex-start" to "Empacotar no início.",
            "flex-end" to "Empacotar no fim.",
            "center" to "Empacotar ao centro.",
            "space-between" to "Distribuir com extremos colados às bordas.",
            "space-around" to "Distribuir com espaços iguais em redor.",
            "space-evenly" to "Distribuir com espaços iguais em todo o lado."
        ),
        "align-items" to listOf(
            "stretch" to "Esticar para preencher (padrão).",
            "flex-start" to "Alinhar ao início do eixo transversal.",
            "flex-end" to "Alinhar ao fim do eixo transversal.",
            "center" to "Centrar no eixo transversal.",
            "baseline" to "Alinhar pela linha base do texto."
        ),
        "text-align" to listOf(
            "left" to "Texto alinhado à esquerda.",
            "right" to "Texto alinhado à direita.",
            "center" to "Texto centrado.",
            "justify" to "Texto justificado."
        ),
        "font-weight" to listOf(
            "normal" to "Peso normal (400).",
            "bold" to "Peso negrito (700).",
            "100" to "Thin.", "200" to "Extra Light.", "300" to "Light.",
            "400" to "Regular.", "500" to "Medium.", "600" to "Semi-Bold.",
            "700" to "Bold.", "800" to "Extra Bold.", "900" to "Black."
        ),
        "cursor" to listOf(
            "pointer" to "Mão (clicável).",
            "default" to "Seta padrão.",
            "text" to "Cursor de texto.",
            "move" to "Cursor de mover.",
            "grab" to "Mão aberta.",
            "grabbing" to "Mão fechada.",
            "not-allowed" to "Cursor de proibido.",
            "wait" to "Ampulheta.",
            "crosshair" to "Cruzeta."
        ),
        "overflow" to listOf(
            "visible" to "Conteúdo não é cortado (padrão).",
            "hidden" to "Conteúdo cortado, sem barras.",
            "scroll" to "Barras sempre visíveis.",
            "auto" to "Barras quando necessário."
        ),
        "border-style" to listOf(
            "none" to "Sem borda.", "solid" to "Linha sólida.",
            "dashed" to "Linha tracejada.", "dotted" to "Linha pontilhada.",
            "double" to "Linha dupla.", "groove" to "Sulco 3D.",
            "ridge" to "Crista 3D.", "inset" to "Rebaixado 3D.", "outset" to "Ressaltado 3D."
        ),
        "text-decoration" to listOf(
            "none" to "Sem decoração.",
            "underline" to "Texto sublinhado.",
            "overline" to "Texto com linha acima.",
            "line-through" to "Texto rasurado."
        ),
        "text-transform" to listOf(
            "none" to "Sem transformação.",
            "uppercase" to "TUDO EM MAIÚSCULAS.",
            "lowercase" to "tudo em minúsculas.",
            "capitalize" to "Capitaliza Cada Palavra."
        ),
        "visibility" to listOf(
            "visible" to "Elemento visível.",
            "hidden" to "Oculto mas ocupa espaço.",
            "collapse" to "Colapsa linhas/colunas de tabela."
        ),
        "object-fit" to listOf(
            "fill" to "Preencher a caixa (pode distorcer).",
            "contain" to "Encaixar na caixa mantendo a proporção.",
            "cover" to "Cobrir a caixa mantendo a proporção.",
            "none" to "Tamanho original.",
            "scale-down" to "O menor entre none/contain."
        ),
        "white-space" to listOf(
            "normal" to "Padrão: colapsar espaços, quebrar linha.",
            "nowrap" to "Sem quebra, colapsar espaços.",
            "pre" to "Preservar espaços, sem quebra.",
            "pre-wrap" to "Preservar espaços, quebrar linha.",
            "pre-line" to "Colapsar espaços, preservar quebras."
        ),
        "align-content" to listOf(
            "stretch" to "Esticar linhas para preencher (padrão).",
            "flex-start" to "Empacotar linhas no início.",
            "flex-end" to "Empacotar linhas no fim.",
            "center" to "Centrar linhas.",
            "space-between" to "Distribuir com extremos colados.",
            "space-around" to "Distribuir com espaços iguais em redor."
        ),
        "align-self" to listOf(
            "auto" to "Herdar align-items do pai.",
            "stretch" to "Esticar no eixo transversal.",
            "flex-start" to "Alinhar ao início do eixo transversal.",
            "flex-end" to "Alinhar ao fim do eixo transversal.",
            "center" to "Centrar no eixo transversal.",
            "baseline" to "Alinhar pela linha base."
        ),
        "flex-wrap" to listOf(
            "nowrap" to "Linha única (padrão).",
            "wrap" to "Múltiplas linhas.",
            "wrap-reverse" to "Quebrar em ordem inversa."
        ),
        "grid-template-columns" to listOf(
            "repeat(3, 1fr)" to "Três colunas iguais.",
            "repeat(auto-fit, minmax(200px, 1fr))" to "Colunas responsivas auto-fit.",
            "repeat(auto-fill, minmax(150px, 1fr))" to "Auto-fill com largura mínima.",
            "1fr 2fr" to "Colunas na proporção 1:2.",
            "minmax(0, 1fr)" to "Coluna flexível com truncagem."
        ),
        "background-size" to listOf(
            "auto" to "Tamanho original da imagem.",
            "cover" to "Cobrir a caixa (pode cortar).",
            "contain" to "Encaixar por inteiro na caixa.",
            "100% 100%" to "Esticar para preencher."
        ),
        "background-repeat" to listOf(
            "repeat" to "Repetir em ambas as direções.",
            "no-repeat" to "Não repetir.",
            "repeat-x" to "Repetir apenas na horizontal.",
            "repeat-y" to "Repetir apenas na vertical.",
            "space" to "Repetir com espaçamento uniforme.",
            "round" to "Repetir e escalar para encaixar."
        ),
        "background-position" to listOf(
            "center" to "Centrar a imagem.",
            "top" to "Ancorar ao topo.",
            "bottom" to "Ancorar em baixo.",
            "left" to "Ancorar à esquerda.",
            "right" to "Ancorar à direita.",
            "center center" to "Centrado em ambos os eixos."
        ),
        "transition" to listOf(
            "all 0.2s ease" to "Anima todas as propriedades.",
            "opacity 0.3s ease-in-out" to "Transição suave de opacidade.",
            "transform 0.25s cubic-bezier(0.4,0,0.2,1)" to "Transformação estilo Material."
        ),
        "transition-timing-function" to listOf(
            "ease" to "Curva padrão suave.",
            "ease-in" to "Início lento.",
            "ease-out" to "Fim lento.",
            "ease-in-out" to "Ambos os extremos lentos.",
            "linear" to "Velocidade constante.",
            "cubic-bezier(0.4,0,0.2,1)" to "Curva padrão Material.",
            "steps(4, end)" to "Animação em passos."
        ),
        "animation" to listOf(
            "spin 1s linear infinite" to "Spinner infinito.",
            "fade-in 0.3s ease-out" to "Animação de aparecimento.",
            "bounce 0.5s ease infinite alternate" to "Efeito de salto."
        ),
        "transform" to listOf(
            "translate(0, 0)" to "Translação 2D.",
            "translateY(-50%)" to "Truque de centragem vertical.",
            "scale(1)" to "Escala uniforme.",
            "rotate(0deg)" to "Rotação em torno do centro.",
            "skew(0deg, 0deg)" to "Transformação de inclinação.",
            "translate3d(0, 0, 0)" to "Transformação acelerada por GPU."
        ),
        "box-shadow" to listOf(
            "0 1px 2px rgba(0,0,0,0.1)" to "Elevação subtil.",
            "0 4px 6px -1px rgba(0,0,0,0.1)" to "Elevação média.",
            "0 10px 15px -3px rgba(0,0,0,0.1)" to "Elevação grande.",
            "inset 0 0 0 1px rgba(0,0,0,0.1)" to "Sombra interna tipo borda.",
            "none" to "Sem sombra."
        ),
        "filter" to listOf(
            "blur(8px)" to "Desfocagem gaussiana.",
            "brightness(1.2)" to "Aumentar brilho.",
            "contrast(1.1)" to "Aumentar contraste.",
            "grayscale(1)" to "Escala de cinzentos total.",
            "drop-shadow(0 2px 4px rgba(0,0,0,0.2))" to "Sombra sensível à forma.",
            "saturate(1.5)" to "Aumentar saturação.",
            "hue-rotate(90deg)" to "Rotacionar matiz."
        ),
        "backdrop-filter" to listOf(
            "blur(10px)" to "Desfocagem estilo glassmorphism.",
            "saturate(180%) blur(20px)" to "Vidro fosco estilo iOS."
        ),
        "background-image" to listOf(
            "linear-gradient(135deg, #667eea, #764ba2)" to "Gradiente diagonal.",
            "linear-gradient(to right, #00c6ff, #0072ff)" to "Gradiente horizontal.",
            "radial-gradient(circle, #fff, #000)" to "Gradiente radial.",
            "conic-gradient(from 0deg, red, yellow, green, blue, red)" to "Espectro cónico.",
            "url('')" to "URL de imagem externa.",
            "none" to "Sem imagem de fundo."
        ),
        "pointer-events" to listOf(
            "auto" to "Padrão — recebe eventos.",
            "none" to "Elemento ignora eventos de ponteiro."
        ),
        "user-select" to listOf(
            "auto" to "Seleção de texto padrão.",
            "none" to "Desativa seleção de texto.",
            "text" to "Permite selecionar texto.",
            "all" to "Selecionar tudo ao clicar."
        ),
        "word-break" to listOf(
            "normal" to "Quebras de linha padrão.",
            "break-all" to "Quebrar em qualquer sítio.",
            "keep-all" to "Sem quebra em CJK.",
            "break-word" to "Quebrar palavras longas."
        ),
        "scroll-behavior" to listOf(
            "auto" to "Deslocamento instantâneo (padrão).",
            "smooth" to "Deslocamento suave."
        ),
        "will-change" to listOf(
            "auto" to "Comportamento padrão.",
            "transform" to "Sugerir alterações de transform.",
            "opacity" to "Sugerir alterações de opacity.",
            "scroll-position" to "Sugerir alterações de scroll."
        )
    )

    // Cores CSS nomeadas (subconjunto — as mais úteis).
    val CSS_NAMED_COLORS = listOf(
        "black" to "#000000", "white" to "#FFFFFF", "red" to "#FF0000",
        "green" to "#008000", "blue" to "#0000FF", "yellow" to "#FFFF00",
        "cyan" to "#00FFFF", "magenta" to "#FF00FF", "gray" to "#808080",
        "silver" to "#C0C0C0", "maroon" to "#800000", "olive" to "#808000",
        "lime" to "#00FF00", "aqua" to "#00FFFF", "teal" to "#008080",
        "navy" to "#000080", "fuchsia" to "#FF00FF", "purple" to "#800080",
        "orange" to "#FFA500", "pink" to "#FFC0CB", "brown" to "#A52A2A",
        "transparent" to "#00000000", "currentColor" to "#888888"
    )

    // Sugestões genéricas de unidades para propriedades numéricas.
    private val SIZE_UNITS = listOf(
        "px" to "Pixels (absoluto).",
        "rem" to "Relativo à font-size da raiz.",
        "em" to "Relativo à font-size do pai.",
        "%" to "Percentagem do pai.",
        "vh" to "% da altura da viewport.",
        "vw" to "% da largura da viewport.",
        "auto" to "Calculado pelo navegador.",
        "0" to "Zero (sem unidade)."
    )

    private val NUMERIC_PROPS = setOf(
        "width", "height", "min-width", "min-height", "max-width", "max-height",
        "margin", "margin-top", "margin-bottom", "margin-left", "margin-right",
        "padding", "padding-top", "padding-bottom", "padding-left", "padding-right",
        "top", "right", "bottom", "left", "font-size", "line-height",
        "border-radius", "border-width", "gap", "letter-spacing", "word-spacing"
    )

    private val COLOR_PROPS = setOf(
        "color", "background-color", "background", "border-color",
        "border-top-color", "border-bottom-color", "border-left-color",
        "border-right-color", "outline-color", "fill", "stroke", "caret-color"
    )

    // ==============================================================
    //                          JavaScript
    // ==============================================================

    // Métodos agrupados por tipo de recetor inferido / namespace.
    private val JS_MEMBERS: Map<String, List<Pair<String, String>>> = mapOf(
        "console" to listOf(
            "log" to "Envia uma mensagem para a consola.",
            "error" to "Envia uma mensagem de erro.",
            "warn" to "Envia uma mensagem de aviso.",
            "info" to "Envia uma mensagem informativa.",
            "table" to "Mostra dados em formato tabular.",
            "clear" to "Limpa a consola.",
            "group" to "Inicia um grupo recolhível.",
            "groupEnd" to "Termina o grupo atual.",
            "time" to "Inicia um cronómetro.",
            "timeEnd" to "Termina o cronómetro e regista o tempo."
        ),
        "document" to listOf(
            "getElementById" to "Devolve o elemento com o ID indicado.",
            "querySelector" to "Devolve o primeiro elemento correspondente.",
            "querySelectorAll" to "Devolve todos os elementos correspondentes (NodeList).",
            "createElement" to "Cria um novo elemento.",
            "createTextNode" to "Cria um nó de texto.",
            "addEventListener" to "Anexa um ouvinte de eventos.",
            "getElementsByClassName" to "Lista viva de elementos com a classe.",
            "getElementsByTagName" to "Lista viva de elementos pelo nome da tag.",
            "body" to "O elemento <body>.",
            "head" to "O elemento <head>.",
            "title" to "Título do documento.",
            "cookie" to "Cookies do documento."
        ),
        "window" to listOf(
            "addEventListener" to "Anexa um ouvinte de eventos na janela.",
            "alert" to "Mostra uma caixa de alerta.",
            "confirm" to "Mostra uma caixa de confirmação.",
            "prompt" to "Mostra uma caixa de introdução.",
            "innerWidth" to "Largura da viewport em pixels.",
            "innerHeight" to "Altura da viewport em pixels.",
            "location" to "URL do documento.",
            "localStorage" to "Armazenamento chave/valor persistente.",
            "sessionStorage" to "Armazenamento por sessão.",
            "scrollTo" to "Deslocar para coordenadas.",
            "open" to "Abre uma nova janela/separador."
        ),
        "Math" to listOf(
            "floor" to "Arredonda para baixo.",
            "ceil" to "Arredonda para cima.",
            "round" to "Arredonda ao inteiro mais próximo.",
            "abs" to "Valor absoluto.",
            "max" to "O maior dos argumentos.",
            "min" to "O menor dos argumentos.",
            "pow" to "Base elevada ao expoente.",
            "sqrt" to "Raiz quadrada.",
            "random" to "Número aleatório entre 0 e 1.",
            "PI" to "A constante π.",
            "E" to "Número de Euler."
        ),
        "JSON" to listOf(
            "parse" to "Converte uma string JSON num valor.",
            "stringify" to "Serializa um valor para JSON."
        ),
        "Object" to listOf(
            "keys" to "Array das chaves enumeráveis próprias.",
            "values" to "Array dos valores enumeráveis próprios.",
            "entries" to "Array de pares [chave, valor].",
            "fromEntries" to "Constrói objeto a partir de pares [chave, valor].",
            "assign" to "Copia propriedades para um objeto alvo.",
            "freeze" to "Congela um objeto (imutável).",
            "create" to "Cria objeto com o protótipo indicado."
        ),
        "Array" to listOf(
            "from" to "Cria array a partir de iterável/array-like.",
            "isArray" to "Testa se o valor é um array.",
            "of" to "Cria array a partir dos argumentos."
        ),
        "Promise" to listOf(
            "resolve" to "Devolve uma promessa resolvida.",
            "reject" to "Devolve uma promessa rejeitada.",
            "all" to "Resolve quando todas resolverem.",
            "race" to "Resolve/rejeita com a primeira concluída.",
            "allSettled" to "Resolve quando todas terminarem."
        ),
        "localStorage" to listOf(
            "getItem" to "Obtém um valor armazenado.",
            "setItem" to "Armazena um par chave/valor.",
            "removeItem" to "Remove um item armazenado.",
            "clear" to "Limpa todo o armazenamento.",
            "key" to "Devolve a chave no índice indicado."
        ),
        "sessionStorage" to listOf(
            "getItem" to "Obtém um valor de sessão.",
            "setItem" to "Armazena um par chave/valor de sessão.",
            "removeItem" to "Remove um item de sessão.",
            "clear" to "Limpa toda a sessão."
        ),
        "Number" to listOf(
            "parseInt" to "Converte string em inteiro.",
            "parseFloat" to "Converte string em número decimal.",
            "isInteger" to "Testa se o valor é inteiro.",
            "isFinite" to "Testa se o valor é finito.",
            "isNaN" to "Testa se o valor é NaN.",
            "MAX_SAFE_INTEGER" to "2^53 - 1.",
            "MIN_SAFE_INTEGER" to "-(2^53 - 1).",
            "EPSILON" to "Menor diferença representável."
        ),
        "Date" to listOf(
            "now" to "Tempo atual em milissegundos.",
            "parse" to "Interpreta uma string de data.",
            "UTC" to "Constrói timestamp UTC."
        ),
        "Set" to listOf(
            "add" to "Adiciona um elemento.",
            "delete" to "Remove um elemento.",
            "has" to "Testa se contém o elemento.",
            "clear" to "Remove todos os elementos.",
            "size" to "Número de elementos."
        ),
        "Map" to listOf(
            "get" to "Obtém valor por chave.",
            "set" to "Define um par chave/valor.",
            "has" to "Testa se a chave existe.",
            "delete" to "Remove uma chave.",
            "clear" to "Remove todas as entradas.",
            "size" to "Número de entradas.",
            "forEach" to "Itera as entradas."
        ),
        "URL" to listOf(
            "createObjectURL" to "Cria um URL blob.",
            "revokeObjectURL" to "Liberta um URL blob.",
            "canParse" to "Testa se o URL é interpretável."
        ),
        "navigator" to listOf(
            "userAgent" to "String user-agent do navegador.",
            "language" to "Idioma preferido da interface.",
            "clipboard" to "API assíncrona da área de transferência.",
            "geolocation" to "API de geolocalização.",
            "onLine" to "Estado da ligação de rede.",
            "share" to "API Web Share."
        ),
        "fetch" to listOf(
            "" to "fetch(url, init) devolve uma Promise<Response>."
        ),
        "history" to listOf(
            "pushState" to "Adiciona uma nova entrada ao histórico.",
            "replaceState" to "Substitui a entrada atual do histórico.",
            "back" to "Retroceder uma entrada.",
            "forward" to "Avançar uma entrada.",
            "go" to "Ir para um delta específico."
        ),
        "location" to listOf(
            "href" to "URL completo.",
            "pathname" to "Parte do caminho do URL.",
            "search" to "Parte da query string.",
            "hash" to "Parte do fragmento.",
            "reload" to "Recarregar a página.",
            "assign" to "Navegar para um URL.",
            "replace" to "Navegar sem adicionar ao histórico."
        )
    )

    // Métodos genéricos de array/string (fallback quando o recetor é desconhecido).
    private val JS_ARRAY_METHODS = listOf(
        "map" to "Cria novo array transformando cada elemento.",
        "filter" to "Cria novo array com os elementos que passam.",
        "reduce" to "Reduz o array a um único valor.",
        "forEach" to "Chama uma função para cada elemento.",
        "find" to "Primeiro elemento que passa no teste.",
        "findIndex" to "Primeiro índice que passa no teste.",
        "some" to "Testa se pelo menos um elemento passa.",
        "every" to "Testa se todos os elementos passam.",
        "includes" to "Testa se o array contém um valor.",
        "indexOf" to "Primeiro índice de um valor.",
        "push" to "Adiciona elemento(s) ao fim.",
        "pop" to "Remove e devolve o último elemento.",
        "shift" to "Remove e devolve o primeiro elemento.",
        "unshift" to "Adiciona elemento(s) ao início.",
        "slice" to "Devolve uma cópia superficial de um trecho.",
        "splice" to "Adiciona/remove elementos in-place.",
        "concat" to "Concatena arrays.",
        "join" to "Junta elementos numa string.",
        "sort" to "Ordena o array in-place.",
        "reverse" to "Inverte o array in-place.",
        "flat" to "Achata arrays aninhados.",
        "flatMap" to "Mapeia e achata um nível.",
        "length" to "Número de elementos."
    )

    private val JS_STRING_METHODS = listOf(
        "length" to "Comprimento da string em unidades UTF-16.",
        "charAt" to "Carácter no índice indicado.",
        "charCodeAt" to "Código no índice indicado.",
        "concat" to "Concatena strings.",
        "includes" to "Testa se contém a subcadeia.",
        "indexOf" to "Índice da primeira ocorrência.",
        "lastIndexOf" to "Índice da última ocorrência.",
        "match" to "Corresponde a um padrão regex.",
        "replace" to "Substitui a subcadeia correspondente.",
        "replaceAll" to "Substitui todas as ocorrências.",
        "slice" to "Extrai uma secção da string.",
        "split" to "Divide num array por separador.",
        "startsWith" to "Testa se começa com a subcadeia.",
        "endsWith" to "Testa se termina com a subcadeia.",
        "toLowerCase" to "Converte para minúsculas.",
        "toUpperCase" to "Converte para maiúsculas.",
        "trim" to "Remove espaços nos dois extremos.",
        "trimStart" to "Remove espaços no início.",
        "trimEnd" to "Remove espaços no fim.",
        "padStart" to "Preenche do início até ao comprimento.",
        "padEnd" to "Preenche do fim até ao comprimento.",
        "repeat" to "Repete a string n vezes.",
        "substring" to "Extrai subcadeia entre índices."
    )

    // Snippets JS (estilo Emmet).
    private val JS_SNIPPETS = listOf(
        SuggestionItem("for", "Ciclo for clássico.", SuggestionKind.SNIPPET,
            "for (let i = 0; i < ${CARET}; i++) {\n  \n}"),
        SuggestionItem("forof", "Ciclo for...of sobre iterável.", SuggestionKind.SNIPPET,
            "for (const ${CARET} of items) {\n  \n}"),
        SuggestionItem("if", "Instrução if.", SuggestionKind.SNIPPET,
            "if (${CARET}) {\n  \n}"),
        SuggestionItem("ifel", "Instrução if/else.", SuggestionKind.SNIPPET,
            "if (${CARET}) {\n  \n} else {\n  \n}"),
        SuggestionItem("fn", "Declaração de função.", SuggestionKind.SNIPPET,
            "function ${CARET}() {\n  \n}"),
        SuggestionItem("afn", "Declaração de função assíncrona.", SuggestionKind.SNIPPET,
            "async function ${CARET}() {\n  \n}"),
        SuggestionItem("=>", "Função de seta.", SuggestionKind.SNIPPET,
            "(${CARET}) => {\n  \n}"),
        SuggestionItem("try", "Bloco try/catch.", SuggestionKind.SNIPPET,
            "try {\n  ${CARET}\n} catch (err) {\n  console.error(err);\n}"),
        SuggestionItem("fetchthen", "Cadeia fetch().then().", SuggestionKind.SNIPPET,
            "fetch('${CARET}')\n  .then(res => res.json())\n  .then(data => console.log(data))\n  .catch(err => console.error(err));"),
        SuggestionItem("addEv", "addEventListener.", SuggestionKind.SNIPPET,
            "${CARET}.addEventListener('click', (e) => {\n  \n});"),
        SuggestionItem("fetchasync", "Fetch assíncrono com tratamento de erro.", SuggestionKind.SNIPPET,
            "async function loadData() {\n  try {\n    const res = await fetch('${CARET}');\n    if (!res.ok) throw new Error(res.statusText);\n    const data = await res.json();\n    console.log(data);\n  } catch (err) {\n    console.error(err);\n  }\n}"),
        SuggestionItem("class", "Classe ES2015 com construtor.", SuggestionKind.SNIPPET,
            "class ${CARET} {\n  constructor() {\n    \n  }\n}"),
        SuggestionItem("classext", "Classe que estende outra.", SuggestionKind.SNIPPET,
            "class ${CARET} extends Base {\n  constructor() {\n    super();\n  }\n}"),
        SuggestionItem("import", "Importação ES module.", SuggestionKind.SNIPPET,
            "import { ${CARET} } from '';"),
        SuggestionItem("export", "Exportação padrão ES module.", SuggestionKind.SNIPPET,
            "export default ${CARET};"),
        SuggestionItem("DOMReady", "Ouvinte DOMContentLoaded.", SuggestionKind.SNIPPET,
            "document.addEventListener('DOMContentLoaded', () => {\n  ${CARET}\n});"),
        SuggestionItem("qsAll", "Ciclo forEach com querySelectorAll.", SuggestionKind.SNIPPET,
            "document.querySelectorAll('${CARET}').forEach(el => {\n  \n});"),
        SuggestionItem("setTimeout", "Callback com setTimeout.", SuggestionKind.SNIPPET,
            "setTimeout(() => {\n  ${CARET}\n}, 1000);"),
        SuggestionItem("setInterval", "Callback com setInterval.", SuggestionKind.SNIPPET,
            "const id = setInterval(() => {\n  ${CARET}\n}, 1000);"),
        SuggestionItem("promise", "Construtor new Promise.", SuggestionKind.SNIPPET,
            "new Promise((resolve, reject) => {\n  ${CARET}\n});"),
        SuggestionItem("switch", "Instrução switch/case.", SuggestionKind.SNIPPET,
            "switch (${CARET}) {\n  case 1:\n    break;\n  default:\n    break;\n}"),
        SuggestionItem("destrobj", "Desestruturação de objeto.", SuggestionKind.SNIPPET,
            "const { ${CARET} } = obj;"),
        SuggestionItem("destrarr", "Desestruturação de array.", SuggestionKind.SNIPPET,
            "const [${CARET}] = arr;"),
        SuggestionItem("jsonfetch", "Fetch JSON com opções.", SuggestionKind.SNIPPET,
            "const res = await fetch('${CARET}', {\n  method: 'POST',\n  headers: { 'Content-Type': 'application/json' },\n  body: JSON.stringify({})\n});\nconst data = await res.json();")
    )

    // ==============================================================
    //                       Deteção de contexto
    // ==============================================================

    enum class CssCtx { SELECTOR, PROPERTY, VALUE }
    enum class HtmlCtx { TAG_NAME, ATTR_NAME, ATTR_VALUE, TEXT }

    data class HtmlContext(
        val ctx: HtmlCtx,
        val tag: String? = null,
        val attr: String? = null,
        // A parte já escrita, usada pelo chamador para saber quantos
        // caracteres apagar antes de inserir.
        val typed: String = ""
    )

    /** Deteta o contexto de edição HTML com base no texto até ao cursor. */
    fun detectHtmlContext(beforeCursor: String): HtmlContext {
        // Procurar o último '<' sem '>' correspondente após ele.
        val lastOpen = beforeCursor.lastIndexOf('<')
        val lastClose = beforeCursor.lastIndexOf('>')
        if (lastOpen < 0 || lastClose > lastOpen) {
            // Contexto TEXT.
            val word = beforeCursor.takeLastWhile { it.isLetterOrDigit() || it == '-' || it == '_' }
            return HtmlContext(HtmlCtx.TEXT, typed = word)
        }
        // Estamos dentro de uma tag: lastOpen..cursor
        val inside = beforeCursor.substring(lastOpen + 1)
        // Nome da tag = primeiro token
        val tagMatch = Regex("^([a-zA-Z][a-zA-Z0-9-]*)").find(inside)
        if (tagMatch == null || tagMatch.range.last == inside.length - 1) {
            // Ainda a escrever o nome da tag.
            return HtmlContext(HtmlCtx.TAG_NAME, typed = inside)
        }
        val tag = tagMatch.value.lowercase()
        val rest = inside.substring(tagMatch.range.last + 1)

        // Dentro de um valor de atributo? Procurar pares de aspas em `rest`.
        val attrValueRegex = Regex("""([a-zA-Z_:][\w:.-]*)\s*=\s*(["'])([^"']*)$""")
        val avMatch = attrValueRegex.find(rest)
        if (avMatch != null) {
            val attrName = avMatch.groupValues[1].lowercase()
            val rawValue = avMatch.groupValues[3]
            // Para o atributo `style` mantemos o token depois do último ';' para
            // sabermos se estamos a escrever a propriedade ou o valor.
            val typed = when (attrName) {
                "style" -> rawValue.substringAfterLast(';').trimStart()
                "class" -> rawValue.substringAfterLast(' ')
                else -> rawValue.substringAfterLast(' ')
            }
            return HtmlContext(
                HtmlCtx.ATTR_VALUE,
                tag = tag,
                attr = attrName,
                typed = typed
            )
        }
        // Caso contrário, estamos a escrever um nome de atributo.
        val typed = rest.takeLastWhile { it.isLetterOrDigit() || it == '-' || it == '_' }
        return HtmlContext(HtmlCtx.ATTR_NAME, tag = tag, typed = typed)
    }

    /** Deteta o contexto CSS (propriedade vs valor). */
    fun detectCssContext(beforeCursor: String): Pair<CssCtx, String?> {
        if (cssBraceDepth(beforeCursor) == 0) return CssCtx.SELECTOR to null

        val lineStart = maxOf(
            beforeCursor.lastIndexOf('{'),
            beforeCursor.lastIndexOf(';'),
            beforeCursor.lastIndexOf('\n')
        )
        val decl = beforeCursor.substring(lineStart + 1)
        val colonIdx = decl.indexOf(':')
        return if (colonIdx >= 0) {
            val prop = decl.substring(0, colonIdx).trim().lowercase()
            CssCtx.VALUE to prop
        } else {
            CssCtx.PROPERTY to null
        }
    }

    private fun cssBraceDepth(source: String): Int {
        var depth = 0
        var inComment = false
        var quote: Char? = null
        var escaped = false
        var index = 0
        while (index < source.length) {
            val char = source[index]
            val next = source.getOrNull(index + 1)
            if (inComment) {
                if (char == '*' && next == '/') {
                    inComment = false
                    index++
                }
            } else if (quote != null) {
                if (escaped) escaped = false
                else if (char == '\\') escaped = true
                else if (char == quote) quote = null
            } else if (char == '/' && next == '*') {
                inComment = true
                index++
            } else if (char == '"' || char == '\'') {
                quote = char
            } else if (char == '{') {
                depth++
            } else if (char == '}') {
                depth = (depth - 1).coerceAtLeast(0)
            }
            index++
        }
        return depth
    }

    /** Deteta acesso a membro JS: `recetor.parcial`. Devolve (recetor, parcial) ou null. */
    fun detectJsMember(beforeCursor: String): Pair<String, String>? {
        val match = Regex("""([A-Za-z_$][\w$]*)\.([\w$]*)$""").find(beforeCursor) ?: return null
        return match.groupValues[1] to match.groupValues[2]
    }

    // ==============================================================
    //                      Construtores de sugestões
    // ==============================================================

    fun suggestForHtml(beforeCursor: String): List<SuggestionItem> {
        val ctx = detectHtmlContext(beforeCursor)
        return when (ctx.ctx) {
            HtmlCtx.TAG_NAME -> {
                val voidTags = setOf(
                    "area", "base", "br", "col", "embed", "hr", "img", "input",
                    "link", "meta", "param", "source", "track", "wbr"
                )
                val tags = TagCatalog.HTML_TAGS.map {
                    val insertion = when {
                        it.tag in voidTags -> "<${it.tag}${CARET}>"
                        else -> "<${it.tag}>${CARET}</${it.tag}>"
                    }
                    SuggestionItem(
                        label = it.tag,
                        description = it.description,
                        kind = SuggestionKind.TAG,
                        insertion = insertion,
                        category = TagCatalog.categoryForHtmlTag(it.tag),
                        attributes = TagCatalog.attributesFor(it.tag)
                    )
                }
                tags + HTML_SNIPPETS
            }

            HtmlCtx.ATTR_NAME -> {
                val tagAttrs = ATTRS_BY_TAG[ctx.tag] ?: emptyList()
                val all = tagAttrs + GLOBAL_ATTRS
                all.distinctBy { it.first }.map { (name, desc) ->
                    SuggestionItem(
                        label = name,
                        description = desc,
                        kind = SuggestionKind.ATTR,
                        insertion = if (name == "data-") "data-${CARET}" else "$name=\"${CARET}\""
                    )
                }
            }
            HtmlCtx.ATTR_VALUE -> {
                val attr = ctx.attr ?: return emptyList()
                when (attr) {
                    "class" -> BOOTSTRAP_CLASSES.map { (c, d) ->
                        SuggestionItem(c, d, SuggestionKind.VALUE, c)
                    }
                    "style" -> {
                        // Dentro de style="…": se já existe um ':' na declaração
                        // atual, sugerir valores CSS para essa propriedade;
                        // caso contrário, sugerir propriedades CSS.
                        val declaration = ctx.typed
                        val colonIdx = declaration.indexOf(':')
                        if (colonIdx >= 0) {
                            val prop = declaration.substring(0, colonIdx).trim().lowercase()
                            val specific = CSS_VALUES[prop]?.map {
                                SuggestionItem(it.first, it.second, SuggestionKind.VALUE, it.first)
                            } ?: emptyList()
                            val extras = mutableListOf<SuggestionItem>()
                            if (prop in NUMERIC_PROPS) {
                                extras += SIZE_UNITS.map {
                                    SuggestionItem("16${it.first}", it.second, SuggestionKind.VALUE, "16${it.first}")
                                }
                            }
                            if (prop in COLOR_PROPS) {
                                extras += CSS_NAMED_COLORS.map { (name, hex) ->
                                    SuggestionItem(name, "Cor $hex", SuggestionKind.COLOR, name, hex)
                                }
                                extras += SuggestionItem("#000000", "Cor hexadecimal.", SuggestionKind.COLOR, "#${CARET}", "#000000")
                                extras += SuggestionItem("rgb(0,0,0)", "Cor RGB.", SuggestionKind.COLOR, "rgb(${CARET})", "#000000")
                                extras += SuggestionItem("rgba(0,0,0,1)", "Cor RGBA com alfa.", SuggestionKind.COLOR, "rgba(${CARET})", "#000000")
                            }
                            specific + extras
                        } else {
                            TagCatalog.CSS_PROPERTIES.map {
                                SuggestionItem(
                                    label = it.tag,
                                    description = it.description,
                                    kind = SuggestionKind.PROPERTY,
                                    insertion = "${it.tag}: ${CARET};",
                                    category = TagCatalog.categoryForCssProperty(it.tag)
                                )
                            }
                        }
                    }
                    else -> (ATTR_VALUES[attr] ?: emptyList()).map { (v, d) ->
                        SuggestionItem(v, d, SuggestionKind.VALUE, v)
                    }
                }
            }
            HtmlCtx.TEXT -> emptyList()
        }
    }

    fun suggestForCss(
        beforeCursor: String,
        htmlSources: List<String> = emptyList(),
        existingCss: List<String> = emptyList()
    ): List<SuggestionItem> {
        val (ctx, prop) = detectCssContext(beforeCursor)
        return when (ctx) {
            CssCtx.SELECTOR -> suggestCssSelectors(htmlSources, existingCss)
            CssCtx.PROPERTY -> TagCatalog.CSS_PROPERTIES.map {
                SuggestionItem(
                    label = it.tag,
                    description = it.description,
                    kind = SuggestionKind.PROPERTY,
                    insertion = "${it.tag}: ${CARET};",
                    category = TagCatalog.categoryForCssProperty(it.tag)
                )
            }
            CssCtx.VALUE -> {
                val key = prop ?: return emptyList()
                val specific = CSS_VALUES[key]?.map {
                    SuggestionItem(it.first, it.second, SuggestionKind.VALUE, it.first)
                } ?: emptyList()
                val extras = mutableListOf<SuggestionItem>()
                if (key in NUMERIC_PROPS) {
                    extras += SIZE_UNITS.map {
                        SuggestionItem("16${it.first}", it.second, SuggestionKind.VALUE, "16${it.first}")
                    }
                }
                if (key in COLOR_PROPS) {
                    extras += CSS_NAMED_COLORS.map { (name, hex) ->
                        SuggestionItem(name, "Cor $hex", SuggestionKind.COLOR, name, hex)
                    }
                    extras += SuggestionItem("#000000", "Cor hexadecimal.", SuggestionKind.COLOR, "#${CARET}", "#000000")
                    extras += SuggestionItem("rgb(0,0,0)", "Cor RGB.", SuggestionKind.COLOR, "rgb(${CARET})", "#000000")
                    extras += SuggestionItem("rgba(0,0,0,1)", "Cor RGBA com alfa.", SuggestionKind.COLOR, "rgba(${CARET})", "#000000")
                }
                specific + extras
            }
        }
    }

    private fun suggestCssSelectors(htmlSources: List<String>, existingCss: List<String>): List<SuggestionItem> {
        if (htmlSources.isEmpty()) return emptyList()

        val selectors = linkedMapOf<String, String>()
        fun add(selector: String, description: String) {
            selectors.putIfAbsent(selector, description)
        }

        val html = htmlSources.joinToString("\n")
            .replace(Regex("(?s)<!--.*?-->"), "")
            .replace(Regex("(?is)<script\\b[^>]*>.*?</script\\s*>"), "")
        val tagRegex = Regex("(?is)<([a-z][a-z0-9:-]*)\\b([^<>]*)>")
        val attrRegex = Regex("""(?:^|\s)(id|class)\s*=\s*(?:"([^"]*)"|'([^']*)'|([^\s"'=<>`]+))""", RegexOption.IGNORE_CASE)
        val interactiveTags = setOf("a", "button", "input", "select", "textarea", "summary")
        val elements = tagRegex.findAll(html).map { match ->
            val tag = match.groupValues[1].lowercase()
            val attrs = match.groupValues[2]
            val id = attrRegex.findAll(attrs).firstOrNull {
                it.groupValues[1].equals("id", ignoreCase = true)
            }?.let(::attributeValue)
            val classes = attrRegex.findAll(attrs).firstOrNull {
                it.groupValues[1].equals("class", ignoreCase = true)
            }?.let(::attributeValue)?.split(Regex("\\s+"))?.filter(String::isNotBlank).orEmpty()
            Triple(tag, id, classes)
        }.toList()

        for ((_, id, classes) in elements) {
            id?.takeIf(String::isNotBlank)?.let {
                add("#${escapeCssIdentifier(it)}", "ID #$it encontrado no HTML.")
            }
            classes.forEach { name ->
                add(".${escapeCssIdentifier(name)}", "Classe .$name encontrada no HTML.")
            }
        }
        for ((tag, id, classes) in elements) {
            val states = if (tag in interactiveTags) listOf(":hover", ":active", ":focus") else listOf(":hover")
            id?.takeIf(String::isNotBlank)?.let { value ->
                val base = "#${escapeCssIdentifier(value)}"
                states.forEach { state -> add("$base$state", "Estado $state para o elemento #$value.") }
            }
            if (tag in interactiveTags) {
                classes.forEach { name ->
                    val base = ".${escapeCssIdentifier(name)}"
                    listOf(":hover", ":active", ":focus").forEach { state ->
                        add("$base$state", "Estado $state para a classe .$name.")
                    }
                }
            }
        }
        elements.map { it.first }.distinct().forEach { tag ->
            add(tag, "Elemento <$tag> encontrado no HTML.")
        }

        val cssWithoutComments = existingCss.joinToString("\n").replace(Regex("(?s)/\\*.*?\\*/"), "")
        val definedSelectors = Regex("(?m)(?:^|})\\s*([^{}]+?)\\s*\\{")
            .findAll(cssWithoutComments)
            .flatMap { match -> splitSelectorList(match.groupValues[1].trim()).asSequence() }
            .filter { it.isNotBlank() && !it.startsWith('@') }
            .toSet()
        return selectors.mapNotNull { (selector, description) ->
            if (selector in definedSelectors) null else SuggestionItem(
                label = selector,
                description = description,
                kind = SuggestionKind.SELECTOR,
                insertion = "$selector {\n  ${CARET}\n}"
            )
        }
    }

    private fun splitSelectorList(prelude: String): List<String> {
        val selectors = mutableListOf<String>()
        var start = 0
        var parentheses = 0
        var brackets = 0
        var quote: Char? = null
        var escaped = false
        prelude.forEachIndexed { index, char ->
            if (escaped) {
                escaped = false
            } else if (char == '\\') {
                escaped = true
            } else if (quote != null) {
                if (char == quote) quote = null
            } else when (char) {
                '\'', '"' -> quote = char
                '(' -> parentheses++
                ')' -> parentheses = (parentheses - 1).coerceAtLeast(0)
                '[' -> brackets++
                ']' -> brackets = (brackets - 1).coerceAtLeast(0)
                ',' -> if (parentheses == 0 && brackets == 0) {
                    selectors += prelude.substring(start, index).trim()
                    start = index + 1
                }
            }
        }
        selectors += prelude.substring(start).trim()
        return selectors
    }

    private fun attributeValue(match: MatchResult): String =
        match.groupValues.drop(2).firstOrNull(String::isNotEmpty).orEmpty()

    private fun escapeCssIdentifier(value: String): String = buildString {
        value.forEachIndexed { index, char ->
            when {
                index == 0 && char.isDigit() -> append("\\3").append(char).append(' ')
                char.isLetterOrDigit() || char == '-' || char == '_' -> append(char)
                else -> append('\\').append(char)
            }
        }
    }

    fun suggestForJs(beforeCursor: String): List<SuggestionItem> {
        val member = detectJsMember(beforeCursor)
        if (member != null) {
            val (receiver, _) = member
            JS_MEMBERS[receiver]?.let { list ->
                return list.map { SuggestionItem(it.first, it.second, SuggestionKind.METHOD, it.first) }
            }
            val lower = receiver.lowercase()
            return when {
                lower.endsWith("s") || lower.contains("list") || lower.contains("arr") || lower.contains("items") ->
                    JS_ARRAY_METHODS.map { SuggestionItem(it.first, it.second, SuggestionKind.METHOD, it.first) }
                lower.contains("str") || lower.contains("name") || lower.contains("text") || lower.contains("message") ->
                    JS_STRING_METHODS.map { SuggestionItem(it.first, it.second, SuggestionKind.METHOD, it.first) }
                else -> {
                    val combined = (JS_ARRAY_METHODS + JS_STRING_METHODS).distinctBy { it.first }
                    combined.map { SuggestionItem(it.first, it.second, SuggestionKind.METHOD, it.first) }
                }
            }
        }
        val keywords = TagCatalog.JS_KEYWORDS.map {
            SuggestionItem(
                label = it.tag,
                description = it.description,
                kind = if (it.tag.first().isUpperCase() || it.tag.contains('.')) SuggestionKind.METHOD else SuggestionKind.KEYWORD,
                insertion = it.tag,
                category = TagCatalog.categoryForJsKeyword(it.tag)
            )
        }
        return keywords + JS_SNIPPETS
    }
}
