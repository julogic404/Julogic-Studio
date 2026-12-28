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

import org.json.JSONObject

data class Template(
    val id: String,
    val name: String,
    val description: String,
    val icon: String,
    val files: List<ProjectFile>,
    val remote: Boolean = false,
    /** Endereço do ZIP (absoluto ou relativo ao catálogo); null = ficheiros dentro do próprio JSON. */
    val zip: String? = null,
    val sha256: String? = null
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
                remote = remote,
                zip = obj.optString("zip").ifBlank { null },
                sha256 = obj.optString("sha256").ifBlank { null }?.lowercase()
            )
        }
    }
}

object Templates {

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

