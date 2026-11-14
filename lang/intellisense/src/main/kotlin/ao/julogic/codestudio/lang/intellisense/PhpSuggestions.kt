package ao.julogic.codestudio.lang.intellisense

import ao.julogic.codestudio.model.SuggestionItem
import ao.julogic.codestudio.model.SuggestionKind
import ao.julogic.codestudio.model.syntax.PhpLexer

/** Autocompletar para código PHP (dentro de `<?php ... ?>`). */
object PhpSuggestions {
    private const val CARET = IntelliSense.CARET

    private val variableRegex = Regex("\\$[A-Za-z_][A-Za-z0-9_]*")

    private fun snippet(label: String, description: String, insertion: String) =
        SuggestionItem(label, description, SuggestionKind.SNIPPET, insertion, category = "PHP")

    private val snippets: List<SuggestionItem> = listOf(
        snippet("foreach", "Percorre um array", "foreach (\$$CARET as \$item) {\n    \n}"),
        snippet("if", "Condição", "if ($CARET) {\n    \n}"),
        snippet("ifelse", "Condição com else", "if ($CARET) {\n    \n} else {\n    \n}"),
        snippet("for", "Ciclo for", "for (\$i = 0; \$i < $CARET; \$i++) {\n    \n}"),
        snippet("while", "Ciclo while", "while ($CARET) {\n    \n}"),
        snippet("function", "Declara uma função", "function $CARET() {\n    \n}"),
        snippet("class", "Declara uma classe", "class $CARET {\n    public function __construct() {\n        \n    }\n}"),
        snippet("try", "try / catch", "try {\n    $CARET\n} catch (Exception \$e) {\n    \n}"),
        snippet("echo", "Escreve na saída", "echo $CARET;"),
        snippet("isset", "Verifica se existe", "isset(\$$CARET)"),
        snippet("_POST", "Dados do formulário (POST)", "\$_POST['$CARET']"),
        snippet("_GET", "Parâmetros do URL (GET)", "\$_GET['$CARET']"),
        snippet("_SESSION", "Dados da sessão", "\$_SESSION['$CARET']"),
        snippet("_SERVER", "Informação do servidor", "\$_SERVER['$CARET']"),
        snippet("require", "Inclui um ficheiro (obrigatório)", "require __DIR__ . '/$CARET';"),
        snippet("include", "Inclui um ficheiro", "include __DIR__ . '/$CARET';")
    )

    private val keywordItems: List<SuggestionItem> = PhpLexer.KEYWORDS
        .filter { it != "self" && it != "parent" }
        .sorted()
        .map { SuggestionItem(it, "Palavra-chave PHP", SuggestionKind.KEYWORD, it, category = "PHP") }

    private val builtinItems: List<SuggestionItem> = PhpLexer.BUILTINS
        .sorted()
        .map { SuggestionItem(it, "Função PHP", SuggestionKind.METHOD, "$it($CARET)", category = "PHP") }

    /** Quantos caracteres antes do cursor pertencem à palavra a substituir. */
    fun typedLength(beforeCursor: String): Int =
        beforeCursor.takeLastWhile { it.isLetterOrDigit() || it == '_' || it == '$' }.length

    /** Sugestões: snippets, palavras-chave, funções e as variáveis `$x` já usadas no ficheiro. */
    fun suggest(beforeCursor: String, fullText: String): List<SuggestionItem> {
        val variables = variableRegex.findAll(fullText)
            .map { it.value }
            .distinct()
            .take(100)
            .map { SuggestionItem(it, "Variável", SuggestionKind.VALUE, it, category = "PHP") }
            .toList()
        return snippets + variables + keywordItems + builtinItems
    }
}
