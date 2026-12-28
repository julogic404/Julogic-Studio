package ao.julogic.codestudio.model

/** Conteúdo inicial dos ficheiros HTML criados pela app. */
object ModeloHtml {
    fun novo(titulo: String = "Novo"): String = """
        |<!DOCTYPE html>
        |<html lang="pt">
        |<head>
        |  <meta charset="UTF-8">
        |  <meta name="viewport" content="width=device-width, initial-scale=1.0">
        |  <title>$titulo</title>
        |</head>
        |<body>
        |  Julogic Studio
        |</body>
        |</html>
        |""".trimMargin()
}
