# Protótipo de referência do motor de realce

`syn.py` é a versão Python dos lexers (`core/model/.../syntax/`) e do documento incremental.
Foi escrita primeiro, para validar o algoritmo sem compilador Android; o Kotlin é uma tradução
linha a linha. `test_syn.py` tem os mesmos casos que os testes Kotlin, mais um teste aleatório que
compara a actualização incremental com o recálculo completo.

    python3 test_syn.py

Se mudares um lexer em Kotlin, muda-o aqui também e corre este teste: é muito mais rápido de iterar.
