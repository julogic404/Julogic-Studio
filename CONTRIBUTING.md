# Como contribuir

Obrigado por ajudar o JuLogic Studio.

## Reportar um problema
Abra uma *issue* com: versão do Android, modelo do telemóvel, versão da app, passos para repetir, resultado esperado, resultado obtido e o log relevante. Não inclua palavras-passe, tokens nem dados pessoais.

Falhas de segurança **não** vão em issues públicas. Ver [SECURITY.md](SECURITY.md).

## Enviar código
1. Faça um fork e crie um ramo a partir de `main`.
2. Faça alterações pequenas, com um só objectivo.
3. Corra `./gradlew test :app:assembleDebug` e, se mexeu nos scripts, teste-os (`bash -n ficheiro.sh`).
4. Abra um *pull request* a explicar o que mudou e como testou.

## Regras do código
- Kotlin e scripts no estilo já existente; texto e comentários em português.
- No módulo `terminal`, recursos com o prefixo `jlt_`.
- Ficheiros novos levam o mesmo cabeçalho de copyright dos existentes.
- Não adicione código de terceiros sem indicar a origem e a licença. Código GPL não pode entrar neste código-fonte.

## Licença das contribuições
Salvo indicação explícita em contrário, as contribuições enviadas são licenciadas sob a [Apache License 2.0](LICENSE) (secção 5). Ao contribuir, declara que tem o direito de o fazer.

Ao participar, aceita o [Código de Conduta](CODE_OF_CONDUCT.md).
