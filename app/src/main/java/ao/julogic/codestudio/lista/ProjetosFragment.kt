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

import ao.julogic.codestudio.util.tr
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
        binding.listaTitulo.text = tr("Projetos", "Projects")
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
        binding.listaTextoCopia.text = copia?.let { tr("Escolha o destino para copiar \"${it.name}\"", "Choose where to copy \"${it.name}\"") }

        if (!temAcesso()) {
            binding.listaCaminho.visibility = View.GONE
            mostrar(listOf(Linha(tr("Conceder acesso aos ficheiros", "Grant file access"), tr("Necessário para ver os projetos", "Needed to see your projects"),
                { it.setImageResource(R.drawable.ic_folder) }, { pedirAcesso() })))
            return
        }
        val projetos = ProjectManager.getProjectsRoot()
        val atual = pasta?.takeIf { it.isDirectory } ?: projetos
        pasta = atual

        binding.listaCaminho.visibility = View.VISIBLE
        binding.listaCaminho.text = atual.path.removePrefix(armazenamento.path).ifEmpty { "/" }.let { tr("Armazenamento$it", "Storage$it") }

        val linhas = ArrayList<Linha>()
        if (atual.canonicalPath != armazenamento.canonicalPath) {
            linhas += Linha("..", tr("Pasta acima", "Parent folder"), { it.setImageResource(R.drawable.ic_chevron_up) }, { atual.parentFile?.let { ir(it) } })
        }
        if (atual.canonicalPath != projetos.canonicalPath) {
            linhas += Linha("JulogicStudio", tr("Os meus projetos", "My projects"),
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
                if (projeto) tr("Projeto", "Project") else tr("Pasta", "Folder"),
                { it.setImageResource(if (projeto) R.drawable.ic_code else R.drawable.ic_folder) },
                { if (projeto && origemCopia == null) abrir(dir) else ir(dir) },
                if (origemCopia == null) ({ ancora -> menu(ancora, dir) }) else null
            )
        }
        val aviso = when {
            filhos == null -> tr("Sem acesso a esta pasta", "No access to this folder")
            pastas.isEmpty() -> tr("Sem pastas aqui. ${filhos.size} ficheiro(s).", "No folders here. ${filhos.size} file(s).")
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
        menu.menu.add(tr("Abrir como projeto", "Open as project"))
        menu.menu.add(tr("Explorar pasta", "Browse folder"))
        menu.menu.add(tr("Copiar", "Copy"))
        if (!protegida) {
            menu.menu.add(tr("Renomear", "Rename"))
            menu.menu.add(tr("Apagar", "Delete"))
        }
        menu.setOnMenuItemClickListener { item ->
            when (item.title.toString()) {
                tr("Abrir como projeto", "Open as project") -> abrir(dir)
                tr("Explorar pasta", "Browse folder") -> ir(dir)
                tr("Copiar", "Copy") -> { origemCopia = dir; atualizar() }
                tr("Renomear", "Rename") -> renomear(dir)
                tr("Apagar", "Delete") -> apagar(dir)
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
                    avisar(tr("Copiado como '${it.name}'", "Copied as '${it.name}'"))
                }.onFailure { avisar(it.message ?: tr("Erro ao copiar", "Copy failed")) }
                atualizar()
            }
        }, "copiar-pasta").start()
    }

    private fun renomear(dir: File) {
        val campo = EditText(requireContext()).apply { setText(dir.name) }
        AppDialog.builder(requireContext())
            .setTitle(tr("Renomear", "Rename"))
            .setView(AppDialog.wrapInput(campo))
            .setPositiveButton(tr("Renomear", "Rename")) { _, _ ->
                val nome = campo.text.toString().trim()
                val novo = File(dir.parentFile, nome)
                when {
                    !ProjectPaths.isValidSegment(nome) -> avisar(tr("Nome inválido", "Invalid name"))
                    novo.exists() -> avisar(tr("Já existe uma pasta com este nome", "A folder with this name already exists"))
                    else -> {
                        anfitriao?.antesDeMudar(dir)
                        if (dir.renameTo(novo)) {
                            anfitriao?.pastaMudou(dir, novo) ?: EstadoEditor.pastaMudou(requireContext(), dir)
                        } else avisar(tr("Erro ao renomear", "Rename failed"))
                        atualizar()
                    }
                }
            }
            .setNegativeButton(tr("Cancelar", "Cancel"), null)
            .show()
    }

    private fun apagar(dir: File) {
        AppDialog.builder(requireContext())
            .setTitle(tr("Apagar '${dir.name}'?", "Delete '${dir.name}'?"))
            .setMessage(tr("A pasta e tudo o que está dentro dela serão apagados:\n${dir.path}\n\nNão é possível desfazer.", "The folder and everything inside it will be deleted:\n${dir.path}\n\nThis cannot be undone."))
            .setPositiveButton(tr("Apagar", "Delete")) { _, _ ->
                anfitriao?.antesDeMudar(dir)
                if (dir.deleteRecursively()) {
                    anfitriao?.pastaMudou(dir, null) ?: EstadoEditor.pastaMudou(requireContext(), dir)
                } else avisar(tr("Erro ao apagar", "Delete failed"))
                atualizar()
            }
            .setNegativeButton(tr("Cancelar", "Cancel"), null)
            .show()
    }

    private fun avisar(texto: String) = Toast.makeText(requireContext(), texto, Toast.LENGTH_SHORT).show()
}
