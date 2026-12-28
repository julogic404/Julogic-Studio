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

package ao.julogic.codestudio.lista

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Environment
import android.provider.Settings
import android.view.View
import android.widget.EditText
import android.widget.PopupMenu
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.content.ContextCompat
import ao.julogic.codestudio.EditorFragment
import ao.julogic.codestudio.R
import ao.julogic.codestudio.model.ProjectFolders
import ao.julogic.codestudio.model.ProjectPaths
import ao.julogic.codestudio.util.AppDialog
import ao.julogic.codestudio.util.EstadoEditor
import ao.julogic.codestudio.util.ProjectManager
import java.io.File

/**
 * Explorador de projetos: começa na pasta JulogicStudio e permite navegar em todo o
 * armazenamento partilhado. Também serve para escolher o destino de uma cópia.
 */
class ProjetosFragment : ListaBase() {

    private val armazenamento: File get() = Environment.getExternalStorageDirectory()
    private var pasta: File? = null
    private var origemCopia: File? = null

    private val pedirPermissoes =
        registerForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { if (vivo) atualizar() }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        pasta = savedInstanceState?.getString("pasta")?.let { File(it) }
        origemCopia = savedInstanceState?.getString("copia")?.let { File(it) }
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putString("pasta", pasta?.path)
        outState.putString("copia", origemCopia?.path)
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        binding.listaTitulo.text = "Projetos"
        binding.listaCancelarCopia.setOnClickListener { origemCopia = null; atualizar() }
        binding.listaColar.setOnClickListener { colar() }
    }

    override fun onResume() {
        super.onResume()
        atualizar() // a permissão pode ter sido concedida nas definições do sistema
    }

    private fun temAcesso(): Boolean =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) Environment.isExternalStorageManager()
        else ContextCompat.checkSelfPermission(requireContext(), Manifest.permission.WRITE_EXTERNAL_STORAGE) ==
            PackageManager.PERMISSION_GRANTED

    private fun pedirAcesso() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            val pacote = Uri.parse("package:${requireContext().packageName}")
            try {
                startActivity(Intent(Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION, pacote))
            } catch (e: Exception) {
                startActivity(Intent(Settings.ACTION_MANAGE_ALL_FILES_ACCESS_PERMISSION))
            }
        } else {
            pedirPermissoes.launch(
                arrayOf(Manifest.permission.READ_EXTERNAL_STORAGE, Manifest.permission.WRITE_EXTERNAL_STORAGE)
            )
        }
    }

    private fun atualizar() {
        if (!vivo) return
        val copia = origemCopia
        binding.listaBarraCopia.visibility = if (copia == null) View.GONE else View.VISIBLE
        binding.listaTextoCopia.text = copia?.let { "Escolha o destino para copiar \"${it.name}\"" }

        if (!temAcesso()) {
            binding.listaCaminho.visibility = View.GONE
            mostrar(listOf(Linha("Conceder acesso aos ficheiros", "Necessário para ver os projetos",
                { it.setImageResource(R.drawable.ic_folder) }, { pedirAcesso() })))
            return
        }
        val projetos = ProjectManager.getProjectsRoot()
        val atual = pasta?.takeIf { it.isDirectory } ?: projetos
        pasta = atual

        binding.listaCaminho.visibility = View.VISIBLE
        binding.listaCaminho.text = atual.path.removePrefix(armazenamento.path).ifEmpty { "/" }.let { "Armazenamento$it" }

        val linhas = ArrayList<Linha>()
        if (atual.canonicalPath != armazenamento.canonicalPath) {
            linhas += Linha("..", "Pasta acima", { it.setImageResource(R.drawable.ic_chevron_up) }, { atual.parentFile?.let { ir(it) } })
        }
        if (atual.canonicalPath != projetos.canonicalPath) {
            linhas += Linha("JulogicStudio", "Os meus projetos",
                { it.setImageResource(R.drawable.ic_folder_plus) }, { ir(projetos) })
        }
        val filhos = atual.listFiles()?.filter { !it.name.startsWith(".") }
        val pastas = filhos?.filter { it.isDirectory }.orEmpty()
        val ordenadas = if (atual.canonicalPath == projetos.canonicalPath) pastas.sortedByDescending { it.lastModified() }
        else pastas.sortedBy { it.name.lowercase() }
        for (dir in ordenadas) {
            val projeto = pareceProjeto(dir, projetos)
            linhas += Linha(
                dir.name,
                if (projeto) "Projeto" else "Pasta",
                { it.setImageResource(if (projeto) R.drawable.ic_code else R.drawable.ic_folder) },
                { if (projeto && origemCopia == null) abrir(dir) else ir(dir) },
                if (origemCopia == null) ({ ancora -> menu(ancora, dir) }) else null
            )
        }
        val aviso = when {
            filhos == null -> "Sem acesso a esta pasta"
            pastas.isEmpty() -> "Sem pastas aqui. ${filhos.size} ficheiro(s)."
            else -> null
        }
        mostrar(linhas, aviso)
    }

    private fun pareceProjeto(dir: File, projetos: File) =
        dir.parentFile?.canonicalPath == projetos.canonicalPath || File(dir, "index.html").isFile

    private fun ir(dir: File) {
        pasta = dir
        atualizar()
        binding.listaItens.scrollToPosition(0)
    }

    override fun voltar(): Boolean {
        val atual = pasta ?: return false
        if (!temAcesso()) return false
        val raiz = armazenamento.canonicalPath
        val projetos = ProjectManager.getProjectsRoot().canonicalPath
        // Em JulogicStudio (o ponto de partida) "voltar" sai, exceto a meio de uma cópia
        if (atual.canonicalPath == raiz || (atual.canonicalPath == projetos && origemCopia == null)) return false
        ir(atual.parentFile ?: return false)
        return true
    }

    private fun abrir(dir: File) {
        val dono = anfitriao
        if (dono != null) {
            dono.abrirProjeto(dir)
        } else if (!parentFragmentManager.isStateSaved) {
            parentFragmentManager.beginTransaction()
                .replace(R.id.fragment_container, EditorFragment.comProjeto(dir.path))
                .addToBackStack(null)
                .commit()
        }
    }

    private fun menu(ancora: View, dir: File) {
        val protegida = ProjectFolders.protegida(dir, armazenamento, ProjectManager.getProjectsRoot())
        val menu = PopupMenu(requireContext(), ancora)
        menu.menu.add("Abrir como projeto")
        menu.menu.add("Explorar pasta")
        menu.menu.add("Copiar")
        if (!protegida) {
            menu.menu.add("Renomear")
            menu.menu.add("Apagar")
        }
        menu.setOnMenuItemClickListener { item ->
            when (item.title.toString()) {
                "Abrir como projeto" -> abrir(dir)
                "Explorar pasta" -> ir(dir)
                "Copiar" -> { origemCopia = dir; atualizar() }
                "Renomear" -> renomear(dir)
                "Apagar" -> apagar(dir)
            }
            true
        }
        menu.show()
    }

    private fun colar() {
        val origem = origemCopia ?: return
        val destino = pasta ?: return
        val espera = AppDialog.loading(requireContext(), "A copiar", origem.name)
        espera.show()
        val principal = android.os.Handler(android.os.Looper.getMainLooper())
        Thread({
            val resultado = runCatching { ProjectFolders.copiar(origem, destino) }
            principal.post {
                if (espera.isShowing) espera.dismiss()
                if (!vivo) return@post
                resultado.onSuccess {
                    origemCopia = null
                    avisar("Copiado como '${it.name}'")
                }.onFailure { avisar(it.message ?: "Erro ao copiar") }
                atualizar()
            }
        }, "copiar-pasta").start()
    }

    private fun renomear(dir: File) {
        val campo = EditText(requireContext()).apply { setText(dir.name) }
        AppDialog.builder(requireContext())
            .setTitle("Renomear")
            .setView(AppDialog.wrapInput(campo))
            .setPositiveButton("Renomear") { _, _ ->
                val nome = campo.text.toString().trim()
                val novo = File(dir.parentFile, nome)
                when {
                    !ProjectPaths.isValidSegment(nome) -> avisar("Nome inválido")
                    novo.exists() -> avisar("Já existe uma pasta com este nome")
                    else -> {
                        anfitriao?.antesDeMudar(dir)
                        if (dir.renameTo(novo)) {
                            anfitriao?.pastaMudou(dir, novo) ?: EstadoEditor.pastaMudou(requireContext(), dir)
                        } else avisar("Erro ao renomear")
                        atualizar()
                    }
                }
            }
            .setNegativeButton("Cancelar", null)
            .show()
    }

    private fun apagar(dir: File) {
        AppDialog.builder(requireContext())
            .setTitle("Apagar '${dir.name}'?")
            .setMessage("A pasta e tudo o que está dentro dela serão apagados:\n${dir.path}\n\nNão é possível desfazer.")
            .setPositiveButton("Apagar") { _, _ ->
                anfitriao?.antesDeMudar(dir)
                if (dir.deleteRecursively()) {
                    anfitriao?.pastaMudou(dir, null) ?: EstadoEditor.pastaMudou(requireContext(), dir)
                } else avisar("Erro ao apagar")
                atualizar()
            }
            .setNegativeButton("Cancelar", null)
            .show()
    }

    private fun avisar(texto: String) = Toast.makeText(requireContext(), texto, Toast.LENGTH_SHORT).show()
}
