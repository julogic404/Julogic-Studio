package ao.julogic.codestudio.model

import org.json.JSONObject

data class Template(
    val id: String,
    val name: String,
    val description: String,
    val icon: String,
    val files: List<ProjectFile>,
    val remote: Boolean = false
) {
    companion object {
        /**
         * Constrói um Template a partir de um JSONObject com o schema definido
         * em docs/update-schemas/templates.md.
         */
        fun fromJson(obj: JSONObject, remote: Boolean = true): Template {
            val filesArr = obj.optJSONArray("files")
            val files = mutableListOf<ProjectFile>()
            if (filesArr != null) {
                for (i in 0 until filesArr.length()) {
                    val f = filesArr.getJSONObject(i)
                    val typeStr = f.optString("type", "HTML").uppercase()
                    val type = runCatching { FileType.valueOf(typeStr) }.getOrDefault(FileType.HTML)
                    files += ProjectFile(
                        name = f.optString("name", "index.html"),
                        type = type,
                        content = f.optString("content", "")
                    )
                }
            }
            return Template(
                id = obj.optString("id", "remote-${System.currentTimeMillis()}"),
                name = obj.optString("name", "Template"),
                description = obj.optString("description", ""),
                icon = obj.optString("icon", "📦"),
                files = files,
                remote = remote
            )
        }
    }
}

object Templates {

private val defaultHtml = """<!DOCTYPE html>
<html lang="pt">
<head>
  <meta charset="UTF-8">
  <meta name="viewport" content="width=device-width, initial-scale=1.0">
  <title>Angola Meu País</title>
  <link rel="stylesheet" href="style.css">
</head>

<body>
  <main class="conteiner">
    <div class="cartao">
      <h1>ANGOLA</h1>

      <button id="botao">Clique Aqui</button>
      <p id="mensagem">Bem-vindo a Angola!</p>
    </div>
  </main>

  <script src="main.js"></script>
</body>
</html>"""

private val defaultCss = """* {
  margin: 0;
  padding: 0;
  box-sizing: border-box;
}

body {
  font-family: 'Segoe UI', sans-serif;
}

.conteiner {
  min-height: 100vh;
  display: flex;
  justify-content: center;
  align-items: center;
  background: linear-gradient(
    to bottom,
    #d21034 0%,
    #d21034 50%,
    #000000 50%,
    #000000 100%
  );
}

.cartao {
  text-align: center;
  background: rgba(255,255,255,.08);
  border: 3px solid #FFD700;
  border-radius: 20px;
  padding: 40px;
  box-shadow: 0 10px 30px rgba(0,0,0,.45);
  animation: aparecer .8s ease;
}

@keyframes aparecer {
  from {
    opacity: 0;
    transform: translateY(20px);
  }
  to {
    opacity: 1;
    transform: translateY(0);
  }
}

h1 {
  color: #FFD700;
  font-size: 2.6rem;
  text-shadow: 2px 2px 8px #000;
}

p {
  color: white;
  font-size: 1.2rem;
  margin-top: 15px;
}

button {
  margin-top: 25px;
  padding: 12px 28px;
  border: none;
  border-radius: 10px;
  background: #FFD700;
  color: #000;
  font-weight: bold;
  font-size: 1rem;
  cursor: pointer;
  transition: .25s;
}

button:hover {
  transform: translateY(-3px);
  box-shadow: 0 8px 20px rgba(255,215,0,.45);
}

button:active {
  transform: scale(.95);
}

#mensagem {
  margin-top: 20px;
  color: #FFD700;
  font-weight: bold;
}"""

private val defaultJs = """const botao = document.getElementById("botao");
const mensagem = document.getElementById("mensagem");

const frases = [
  "Feito em Angola",
  "Com orgulho de ser angolano!",
  "Angola Avante!"
];

botao.addEventListener("click", () => {
  const indice = Math.floor(Math.random() * frases.length);
  mensagem.textContent = frases[indice];
});"""
    fun getDefaultFiles(): List<ProjectFile> = listOf(
        ProjectFile(name = "index.html", type = FileType.HTML, content = defaultHtml),
        ProjectFile(name = "style.css", type = FileType.CSS, content = defaultCss),
        ProjectFile(name = "main.js", type = FileType.JS, content = defaultJs)
    )

    fun getAll(): List<Template> = getBuiltin()

    fun getBuiltin(): List<Template> = listOf(
        Template(
            id = "login",
            name = "Tela de Login",
            description = "Login com formulário estilizado e validação",
            icon = "🔒",
            files = listOf(
                ProjectFile(name = "index.html", type = FileType.HTML, content = """<!DOCTYPE html>
<html>
<head>
  <meta charset="UTF-8">
  <title>Login</title>
  <link rel="stylesheet" href="style.css">
</head>
<body>
  <div class="login-container">
    <div class="login-card">
      <div class="avatar">👤</div>
      <h1>Bem-vindo</h1>
      <p class="subtitle">Faça login na sua conta</p>
      <form id="loginForm" onsubmit="handleLogin(event)">
        <div class="input-group">
          <label for="email">E-mail</label>
          <input type="email" id="email" placeholder="seu@email.com" required>
        </div>
        <div class="input-group">
          <label for="password">Senha</label>
          <input type="password" id="password" placeholder="••••••••" required>
        </div>
        <button type="submit" class="btn-login">Entrar</button>
      </form>
      <div id="message"></div>
    </div>
  </div>
</body>
<script src="main.js"></script>
</html>"""),
                ProjectFile(name = "style.css", type = FileType.CSS, content = """* { margin: 0; padding: 0; box-sizing: border-box; }
body { font-family: 'Segoe UI', sans-serif; }
.login-container {
  min-height: 100vh; display: flex; align-items: center; justify-content: center;
  background: linear-gradient(135deg, #667eea, #764ba2);
}
.login-card {
  background: white; border-radius: 16px; padding: 2.5rem; width: 380px;
  box-shadow: 0 20px 60px rgba(0,0,0,0.3); text-align: center;
}
.avatar { font-size: 3rem; margin-bottom: 0.5rem; }
h1 { color: #333; margin-bottom: 0.25rem; }
.subtitle { color: #888; margin-bottom: 1.5rem; font-size: 0.9rem; }
.input-group { text-align: left; margin-bottom: 1rem; }
.input-group label { display: block; margin-bottom: 0.3rem; color: #555; font-size: 0.85rem; font-weight: 600; }
.input-group input { width: 100%; padding: 0.75rem 1rem; border: 2px solid #e0e0e0; border-radius: 8px; font-size: 1rem; outline: none; }
.input-group input:focus { border-color: #667eea; }
.btn-login {
  width: 100%; padding: 0.85rem; border: none; border-radius: 8px;
  background: linear-gradient(135deg, #667eea, #764ba2); color: white;
  font-size: 1rem; font-weight: 600; cursor: pointer; margin-top: 1rem;
}
#message { margin-top: 1rem; padding: 0.5rem; border-radius: 8px; display: none; }
#message.success { display: block; background: #d4edda; color: #155724; }
#message.error { display: block; background: #f8d7da; color: #721c24; }"""),
                ProjectFile(name = "main.js", type = FileType.JS, content = """function handleLogin(e) {
  e.preventDefault();
  var email = document.getElementById('email').value;
  var password = document.getElementById('password').value;
  var msg = document.getElementById('message');
  if (email === 'admin@email.com' && password === '1234') {
    msg.className = 'success';
    msg.textContent = '✅ Login realizado com sucesso!';
  } else {
    msg.className = 'error';
    msg.textContent = '❌ E-mail ou senha incorretos.';
  }
  msg.style.display = 'block';
}""")
            )
        ),
        Template(
            id = "form",
            name = "Formulário Completo",
            description = "Formulário com validação e múltiplos campos",
            icon = "📝",
            files = listOf(
                ProjectFile(name = "index.html", type = FileType.HTML, content = """<!DOCTYPE html>
<html>
<head>
  <meta charset="UTF-8">
  <title>Formulário</title>
  <link rel="stylesheet" href="style.css">
</head>
<body>
  <div class="form-container">
    <h1>📋 Cadastro</h1>
    <form id="form" onsubmit="handleSubmit(event)">
      <div class="field"><label>Nome</label><input type="text" id="nome" required></div>
      <div class="field"><label>E-mail</label><input type="email" id="email" required></div>
      <div class="field"><label>Mensagem</label><textarea id="mensagem" rows="4"></textarea></div>
      <button type="submit">Enviar</button>
    </form>
    <div id="result"></div>
  </div>
</body>
<script src="main.js"></script>
</html>"""),
                ProjectFile(name = "style.css", type = FileType.CSS, content = """* { margin: 0; padding: 0; box-sizing: border-box; }
body { font-family: 'Segoe UI', sans-serif; background: #f0f2f5; }
.form-container { max-width: 600px; margin: 2rem auto; background: white; border-radius: 16px; padding: 2rem; box-shadow: 0 4px 20px rgba(0,0,0,0.08); }
h1 { text-align: center; margin-bottom: 1.5rem; color: #333; }
.field { margin-bottom: 1rem; }
.field label { display: block; margin-bottom: 0.3rem; font-weight: 600; color: #444; font-size: 0.9rem; }
.field input, .field textarea { width: 100%; padding: 0.7rem 1rem; border: 2px solid #e0e0e0; border-radius: 8px; font-size: 1rem; outline: none; }
.field input:focus, .field textarea:focus { border-color: #4f46e5; }
button { width: 100%; padding: 0.85rem; border: none; border-radius: 8px; background: #4f46e5; color: white; font-size: 1rem; font-weight: 600; cursor: pointer; }
#result { margin-top: 1rem; padding: 1rem; border-radius: 8px; display: none; background: #ecfdf5; color: #065f46; text-align: center; }"""),
                ProjectFile(name = "main.js", type = FileType.JS, content = """function handleSubmit(e) {
  e.preventDefault();
  var result = document.getElementById('result');
  result.style.display = 'block';
  result.textContent = '✅ Cadastro enviado com sucesso!';
}""")
            )
        )
    )
}

