# Segurança

Não publique falhas em issues. Envie-as para **julogic404@gmail.com** com a descrição, os passos para repetir e o impacto. Só a versão mais recente recebe correcções.

## Limitações conhecidas
- A chave de assinatura fica na área privada da app, fora das cópias de segurança. Num dispositivo com root pode ser lida. Exporte-a com uma palavra-passe forte.
- O armazenamento cifrado recorre a armazenamento sem cifra se o Android Keystore falhar.
- O repositório apt do terminal é usado com `[trusted=yes]`, sem verificação de assinatura.
