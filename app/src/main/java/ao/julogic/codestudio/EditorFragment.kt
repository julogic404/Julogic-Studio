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

package ao.julogic.codestudio

import ao.julogic.codestudio.util.tr
import android.Manifest
import android.annotation.SuppressLint
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.content.SharedPreferences
import android.content.res.ColorStateList
import android.content.pm.PackageManager
import android.net.Uri
import android.graphics.Rect
import android.os.Build
import android.os.Bundle
import android.os.Environment
import android.os.SystemClock
import android.provider.Settings
import android.text.Editable
import android.text.TextWatcher
import android.util.Log
import android.view.KeyEvent
import android.view.LayoutInflater
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.view.ViewTreeObserver
import android.view.WindowManager
import android.view.inputmethod.EditorInfo
import android.webkit.JavascriptInterface
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.AdapterView
import android.widget.EditText
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.PopupMenu
import android.widget.TextView
import android.widget.Toast
import androidx.activity.OnBackPressedCallback
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AlertDialog
import androidx.core.content.ContextCompat
import androidx.fragment.app.Fragment
import androidx.recyclerview.widget.LinearLayoutManager
import ao.julogic.codestudio.adapter.ConsoleAdapter
import ao.julogic.codestudio.apk.CompilarApk
import ao.julogic.codestudio.adapter.FileTabAdapter
import ao.julogic.codestudio.model.SuggestionItem

import ao.julogic.codestudio.adapter.TagSuggestionAdapter
import ao.julogic.codestudio.databinding.FragmentEditorBinding
import ao.julogic.codestudio.model.ConsoleEntry
import ao.julogic.codestudio.model.FileType
import ao.julogic.codestudio.model.folding.FoldMode
import ao.julogic.codestudio.model.ModuleProject
import ao.julogic.codestudio.model.PreviewFile
import ao.julogic.codestudio.model.PreviewOrigin
import ao.julogic.codestudio.model.PreviewRouter
import ao.julogic.codestudio.model.ModeloHtml
import ao.julogic.codestudio.model.ProjectFile
import ao.julogic.codestudio.model.TextCache
import ao.julogic.codestudio.model.ProjectOps
import ao.julogic.codestudio.model.ProjectPaths
import ao.julogic.codestudio.model.ProjectSnapshot
import ao.julogic.codestudio.model.ProjectStorage
import ao.julogic.terminal.TerminalJulogic
import ao.julogic.terminal.sessao.GestorSessoes
import ao.julogic.terminal.ui.AnfitriaoTerminal
import ao.julogic.terminal.ui.FragmentTerminal
import ao.julogic.codestudio.model.ProjectTree
import ao.julogic.codestudio.model.TreeNode
import ao.julogic.codestudio.model.syntax.EditorTheme
import ao.julogic.codestudio.model.syntax.EditorThemes
import ao.julogic.codestudio.model.syntax.Lang
import ao.julogic.codestudio.model.syntax.Region
import ao.julogic.codestudio.model.syntax.SyntaxContext
import ao.julogic.codestudio.preview.PreviewHost
import ao.julogic.codestudio.util.AppDialog
import ao.julogic.codestudio.util.FileIcons
import ao.julogic.codestudio.preview.PreviewSession
import ao.julogic.codestudio.preview.PreviewWebViewClient
import ao.julogic.codestudio.preview.TelaCheiaChrome
import ao.julogic.codestudio.preview.SiteData
import ao.julogic.codestudio.model.Template
import ao.julogic.codestudio.model.ProjectFolders
import ao.julogic.codestudio.lista.AnfitriaoLista
import ao.julogic.codestudio.lista.ListaBase
import ao.julogic.codestudio.lista.ProjetosFragment
import ao.julogic.codestudio.lista.TemplatesFragment
import ao.julogic.codestudio.update.TemplateAberto
import ao.julogic.codestudio.update.TemplateStore
import ao.julogic.codestudio.util.EstadoEditor
import ao.julogic.codestudio.util.ProjectManager
import ao.julogic.codestudio.lang.emmet.Emmet
import ao.julogic.codestudio.lang.intellisense.IntelliSense
import ao.julogic.codestudio.lang.intellisense.PhpSuggestions
import ao.julogic.codestudio.lang.highlighter.EditorHighlighter
import org.json.JSONArray
import org.json.JSONObject
import org.json.JSONTokener
import java.io.File
import java.io.IOException
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

class EditorFragment : Fragment(), AnfitriaoTerminal, AnfitriaoLista {

    private var _binding: FragmentEditorBinding? = null
    private val binding get() = _binding!!

    private var files = mutableListOf<ProjectFile>()
    private var activeFileIndex = -1                     // -1 = ecrã inicial, nenhum ficheiro aberto
    private var previewStale = true                      // a pré-visualização ainda é de outro projeto
    @Volatile private var preloadGeneration = 0          // muda quando o projeto muda: pára a leitura antiga
    private var loadingFileId: String? = null            // ficheiro grande ainda a entrar no editor
    private var chunkRunnable: Runnable? = null

    // Modelo de pastas: `files` guarda o caminho relativo em ProjectFile.name.
    private val folders = linkedSetOf<String>()          // pastas explícitas (inclui vazias)
    private val assets = linkedSetOf<String>()           // ficheiros em disco que a app não edita
    private var knownOnDisk: Set<String> = emptySet()    // o que a app viu em disco (só isto pode ser apagado)
    private val openFileIds = mutableListOf<String>()    // separadores abertos (por ProjectFile.id)
    private val expandedFolders = mutableSetOf<String>() // pastas expandidas no explorador
    private var autoRun = true
    private var hasUnsavedChanges = false
    private var telaCheia: TelaCheiaChrome? = null
        set(value) {
            field = value
            if (_binding != null) updateSavedIndicator()
        }
    private var autoRunRunnable: Runnable? = null

    private lateinit var fileTabAdapter: FileTabAdapter
    private lateinit var consoleAdapter: ConsoleAdapter
    private val consoleEntries = mutableListOf<ConsoleEntry>()
    private val displayedEntries = mutableListOf<ConsoleEntry>()
    private var consoleFilter: String = "all"  // all|error|warn|info|log


    // Histórico por ficheiro (id), agrupado por pausas e com limite de memória.
    private class UndoEntry(val fileId: String, val content: String)
    private val undoStack = mutableListOf<UndoEntry>()
    private val redoStack = mutableListOf<UndoEntry>()
    private var undoChars = 0L                 // total de caracteres guardados em undoStack
    private var lastEditAt = 0L                // uptimeMillis da última digitação
    private var lastEditFileId: String? = null
    private var startsNewUndoGroup = false
    private var undoBeforeText = ""

    // Modo de vista actual (editor | preview | split) e teclado
    private var viewMode = "split"
    // Painel inferior (separadores CONSOLA | TERMINAL): recolhido no ícone da barra de estado
    private var panelShown = false
    private var panelTab = PANEL_CONSOLE
    // Estado do projeto quando o terminal abriu (base da fusão de alterações feitas no shell)
    private var terminalProjectDir: File? = null
    private var terminalBaseline: Map<String, String>? = null
    private var terminalBaseFolders: Set<String> = emptySet()
    private var terminalBaseAssets: Set<String> = emptySet()
    private var keyboardVisible = false
    private var keyboardLayoutListener: ViewTreeObserver.OnGlobalLayoutListener? = null
    private var loadingDialog: AlertDialog? = null
    private var isInternalTextChange = false
    private var highlightRunnable: Runnable? = null
    private val highlighter = EditorHighlighter()
    private var editorTheme: EditorTheme = EditorThemes.DEFAULT
    private lateinit var suggestionAdapter: TagSuggestionAdapter
    private var suppressAutocomplete = false
    private var autoSaveRunnable: Runnable? = null
    private lateinit var prefs: SharedPreferences
    private var currentProjectName: String? = null
        set(value) {
            field = value
            if (_binding != null) updateHeader()
        }
    /** Pasta do projeto aberto; pode estar em qualquer sítio do armazenamento. */
    private var currentProjectDir: File? = null
    // Template aberto: só existe em memória até ser guardado como projeto
    private var currentTemplateId: String? = null
    private var templateName: String? = null
    private var templateDir: File? = null                // imagens e fontes do template (ZIP)

    private val criarZip = registerForActivityResult(
        ActivityResultContracts.CreateDocument("application/zip")
    ) { destino -> if (destino != null) escreverZip(destino) }

    // Permission launcher
    private val exportarChave = registerForActivityResult(
        ActivityResultContracts.CreateDocument("application/x-pkcs12")
    ) { destino -> if (destino != null) context?.let { CompilarApk.exportarChave(it, destino) } }

    private val importarChave = registerForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { origem -> if (origem != null) context?.let { CompilarApk.importarChave(it, origem) } }

    private val storagePermissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { permissions ->
        val allGranted = permissions.values.all { it }
        if (allGranted) {
            pendingStorageAction?.invoke()
            pendingStorageAction = null
        } else {
            Toast.makeText(requireContext(), tr("Permissão de armazenamento necessária", "Storage permission required"), Toast.LENGTH_SHORT).show()
        }
    }

    private val manageStorageLauncher = registerForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R && Environment.isExternalStorageManager()) {
            pendingStorageAction?.invoke()
            pendingStorageAction = null
        }
    }

    private var pendingStorageAction: (() -> Unit)? = null

    companion object {
        private const val TAG = "EditorFragment"
        private const val PREFS_NAME = "codestudio_project"
        private const val KEY_FILES = "files_json"
        private const val ARG_PROJETO = "abrir_projeto"
        private const val ARG_TEMPLATE = "abrir_template"

        fun comProjeto(caminho: String) = EditorFragment().apply {
            arguments = Bundle().apply { putString(ARG_PROJETO, caminho) }
        }

        fun comTemplate(id: String) = EditorFragment().apply {
            arguments = Bundle().apply { putString(ARG_TEMPLATE, id) }
        }
        private const val KEY_FOLDERS = "folders_json"
        private const val KEY_ASSETS = "assets_json"
        private const val KEY_DISK_KNOWN = "disk_known_json"
        private const val KEY_PREVIEW_SPA = "preview_spa_fallback"
        private const val KEY_EDITOR_THEME = "editor_theme"
        private const val PANEL_CONSOLE = 0
        private const val PANEL_TERMINAL = 1
        private const val SUGGESTIONS_DELAY_MS = 120L
        private const val CONTEXT_CHARS = 8_000
        private const val LARGE_FILE_CHARS = 60_000
        private const val FIRST_CHUNK_CHARS = 30_000     // o que aparece de imediato
        private const val CHUNK_CHARS = 20_000           // o resto, um bloco por fotograma
        private const val STATE_ACTIVE_FILE = "active_file"
        private val saveExecutor = java.util.concurrent.Executors.newSingleThreadExecutor()
        private const val UNDO_GROUP_MS = 900L          // pausa que fecha um grupo de digitação
        private const val MAX_UNDO_ENTRIES = 200
        private const val MAX_UNDO_CHARS = 6_000_000L   // ~12 MB de texto no pior caso
    }

    override fun onCreateView(inflater: LayoutInflater, container: ViewGroup?, savedInstanceState: Bundle?): View {
        logDebug("onCreateView: inflating binding")
        _binding = FragmentEditorBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        logDebug("onViewCreated: start")
        runLoggedStep("init_prefs") {
            prefs = requireContext().getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            // Definições: manter ecrã ligado enquanto edita
            val settingsPrefs = requireContext().getSharedPreferences(SettingsFragment.PREFS, Context.MODE_PRIVATE)
            if (settingsPrefs.getBoolean(SettingsFragment.KEY_KEEP_AWAKE, false)) {
                requireActivity().window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
            }
        }

        // Botão voltar do sistema: avisar quando há alterações por guardar
        requireActivity().onBackPressedDispatcher.addCallback(
            viewLifecycleOwner,
            object : OnBackPressedCallback(true) {
                override fun handleOnBackPressed() {
                    if (isHidden) { // as Definições estão por cima: o voltar é delas
                        isEnabled = false
                        requireActivity().onBackPressedDispatcher.onBackPressed()
                        isEnabled = true
                        return
                    }
                    if (telaCheia?.sair() == true) return
                    val lista = listaNoMenu()
                    if (lista != null) {
                        if (!binding.drawerLayout.isDrawerOpen(binding.navDrawer)) fecharLista()
                        else {
                            if (!lista.voltar()) fecharLista()
                            return
                        }
                    }
                    if (binding.drawerLayout.isDrawerOpen(binding.navDrawer)) {
                        binding.drawerLayout.closeDrawers()
                        return
                    }
                    if (panelShown) {          // 1.º recolhe o painel (consola/terminal)
                        setPanelShown(false)
                        return
                    }
                    confirmarSaidaDoEditor(this)
                }
            }
        )

        runLoggedStep("restore_project") {
            // Um template aberto vive em memória: não há nada a repor das preferências
            val templateEmMemoria = currentTemplateId != null
            val savedFiles = if (templateEmMemoria) null else loadProjectFromPrefs()
            if (savedFiles != null) {
                setupProject(savedFiles)
                folders.addAll(readStringSet(KEY_FOLDERS).filter { ProjectPaths.normalize(it) == it })
                assets.addAll(readStringSet(KEY_ASSETS).filter { ProjectPaths.normalize(it) == it })
                knownOnDisk = readStringSet(KEY_DISK_KNOWN)
                currentProjectName = prefs.getString(EstadoEditor.KEY_PROJECT_NAME, null)
                currentProjectDir = prefs.getString(EstadoEditor.KEY_PROJECT_DIR, null)?.let { File(it) }
                    ?: currentProjectName?.let { ProjectManager.projectDir(it) }
                preloadProject()
                logDebug("Restored project: files=${files.size}, name=$currentProjectName")
            }
            // Só volta a abrir um ficheiro se o sistema recriou este ecrã
            if (savedFiles != null || templateEmMemoria) {
                val open = savedInstanceState?.getString(STATE_ACTIVE_FILE)
                activeFileIndex = files.indexOfFirst { it.name == open }
                files.getOrNull(activeFileIndex)?.let { expandAncestors(it.name) }
                previewStale = true
            }
        }

        runLoggedStep("setup_webview") { setupWebView() }
        runLoggedStep("setup_file_tabs") { setupFileTabs() }
        runLoggedStep("setup_console") { setupConsole() }
        runLoggedStep("setup_toolbar") { setupToolbar() }
        runLoggedStep("setup_editor_toolbar") { setupEditorToolbar() }
        runLoggedStep("setup_keyboard_toolbar") { setupKeyboardAwareToolbar() }
        runLoggedStep("setup_editor") { setupEditor() }
        runLoggedStep("setup_drawer") { setupDrawer() }
        runLoggedStep("setup_explorer") { setupExplorer() }
        runLoggedStep("setup_theme") { setupThemePicker() }
        runLoggedStep("setup_status_bar") { setupStatusBar() }
        runLoggedStep("setup_symbol_keys") { setupSymbolKeys() }
        runLoggedStep("setup_console_repl") { setupConsoleRepl() }
        runLoggedStep("setup_preview_header") {
            binding.btnPreviewRefresh.setOnClickListener { refreshPreview() }
            binding.btnPreviewMore.setOnClickListener { showPreviewMenu(it) }
        }
        runLoggedStep("welcome") {
            binding.welcomeOpenCard.setOnClickListener {
                updateHeader()
                binding.drawerLayout.openDrawer(binding.navDrawer)
            }
            applyWorkspaceLayout()
            if (files.getOrNull(activeFileIndex) != null) refreshPreview()
        }
        runLoggedStep("abrir_inicial") {
            // "Começar" com um projeto aberto: mostra logo o index.html da raiz, se existir
            val semPedido = arguments?.getString(ARG_PROJETO) == null && arguments?.getString(ARG_TEMPLATE) == null
            if (savedInstanceState == null && semPedido && activeFileIndex < 0) {
                files.firstOrNull { it.name.equals("index.html", ignoreCase = true) }?.let { openFile(it) }
            }
        }
        runLoggedStep("abrir_pedido") { abrirPedido() }
        runLoggedStep("definicoes") { aplicarDefinicoes() }
        logDebug("onViewCreated: completed")
    }

    // region — Persistence

    private fun filesToJsonString(list: List<ProjectFile>): String {
        val arr = JSONArray()
        for (f in list) {
            val obj = JSONObject()
            obj.put("name", f.name)
            obj.put("type", f.type.name)
            // Ficheiro igual ao do disco: guarda só o caminho (o arranque não o tem de ler)
            val source = f.source
            if (source != null) obj.put("source", source.path) else obj.put("content", f.content)
            arr.put(obj)
        }
        return arr.toString()
    }

    private fun jsonStringToFiles(json: String): List<ProjectFile>? {
        return try {
            val arr = JSONArray(json)
            val list = mutableListOf<ProjectFile>()
            for (i in 0 until arr.length()) {
                val obj = arr.getJSONObject(i)
                val name = obj.getString("name")
                val type = FileType.valueOf(obj.getString("type"))
                val path = obj.optString("source")
                if (path.isEmpty()) {
                    list.add(ProjectFile(name = name, type = type, content = obj.getString("content")))
                } else {
                    val source = File(path)
                    if (source.isFile) list.add(ProjectFile.lazy(name, type, source))
                }
            }
            list
        } catch (e: Exception) {
            logError("jsonStringToFiles", e)
            null
        }
    }

    /**
     * Guarda o projecto. A cópia dos dados é feita já; a conversão para JSON (pesada em
     * projectos grandes) corre em segundo plano, por ordem.
     * [wait] = true espera que termine (ex.: ao sair do ecrã).
     */
    private fun saveProjectToPrefs(wait: Boolean = false) {
        val store = prefs
        val filesCopy = files.map { it.copy() }
        val foldersCopy = folders.toSet()
        val assetsCopy = assets.toSet()
        val diskCopy = knownOnDisk.toSet()
        val name = currentProjectName
        if (currentTemplateId != null) {
            // Template: nada fica guardado (nem o projeto anterior)
            saveExecutor.submit {}.get()
            EstadoEditor.esquecer(requireContext())
            return
        }
        val dirPath = currentProjectDir?.path
        val task = saveExecutor.submit {
            try {
                store.edit()
                    .putString(KEY_FILES, filesToJsonString(filesCopy))
                    .putString(KEY_FOLDERS, stringSetToJson(foldersCopy))
                    .putString(KEY_ASSETS, stringSetToJson(assetsCopy))
                    .putString(KEY_DISK_KNOWN, stringSetToJson(diskCopy))
                    .putString(EstadoEditor.KEY_PROJECT_NAME, name)
                    .putString(EstadoEditor.KEY_PROJECT_DIR, dirPath)
                    .apply()
            } catch (t: Throwable) {
                logError("saveProjectToPrefs", t)
            }
        }
        if (wait) task.get()
    }

    private fun loadProjectFromPrefs(): List<ProjectFile>? {
        val json = prefs.getString(KEY_FILES, null) ?: return null
        val list = jsonStringToFiles(json) ?: return null
        if (list.isEmpty() && prefs.getString(EstadoEditor.KEY_PROJECT_NAME, null) == null) return null
        return list
    }

    private fun clearSavedProject() {
        saveExecutor.submit {}.get() // uma gravação pendente não pode repor o que vamos apagar
        EstadoEditor.esquecer(requireContext())
        currentTemplateId = null
        templateName = null
        templateDir = null
    }

    private fun scheduleAutoSave() {
        autoSaveRunnable?.let { binding.editCode.removeCallbacks(it) }
        autoSaveRunnable = Runnable {
            saveProjectToPrefs()
            guardarAutomaticamente()
        }
        binding.editCode.postDelayed(autoSaveRunnable!!, 1500)
    }

    // endregion

    /** «Guardar automático»: além do rascunho, grava o projeto já guardado nos seus ficheiros. */
    private fun guardarAutomaticamente() {
        val nome = currentProjectName ?: return
        if (_binding == null || loadingFileId != null || !hasUnsavedChanges) return
        if (!definicoes().getBoolean(SettingsFragment.KEY_AUTOSAVE, true)) return
        try {
            saveCurrentFile()
            persistToDisk(nome)
            saveProjectToPrefs()
            hasUnsavedChanges = false
        } catch (e: Exception) {
            logError("guardarAutomaticamente", e) // ex.: sem permissão; o rascunho mantém-se
        }
    }

    // region — Pesquisar e substituir

    private fun abrirPesquisa() {
        if (loadingFileId != null) {
            toastError(tr("Aguarde que o ficheiro acabe de carregar", "Wait until the file finishes loading"))
            return
        }
        if (files.isEmpty()) {
            toastError(tr("Ainda não há ficheiros", "No files yet"))
            return
        }
        saveCurrentFile()
        // Com texto selecionado, começa por ele
        val editor = binding.editCode
        val selecao = if (files.getOrNull(activeFileIndex) == null) "" else {
            editor.text?.substring(editor.selectionStart.coerceAtLeast(0), editor.selectionEnd.coerceAtLeast(0))
                ?.takeIf { it.length <= 100 && '\n' !in it }.orEmpty()
        }
        hideKeyboard()
        PesquisaDialogo(
            requireContext(),
            ficheiros = { files.toList() },
            atual = { files.getOrNull(activeFileIndex) },
            alterar = ::substituirConteudo,
            irPara = ::irParaOcorrencia
        ).mostrar(selecao)
    }

    /** Uma substituição: é um passo de «Desfazer» e conta como alteração por guardar. */
    private fun substituirConteudo(file: ProjectFile, novo: String) {
        if (_binding == null || file.content == novo) return
        pushUndo(file.id, file.content)
        lastEditAt = 0L
        file.content = novo
        if (files.getOrNull(activeFileIndex)?.id == file.id) loadActiveFileInEditor()
        hasUnsavedChanges = true
        updateUndoRedoState()
        scheduleAutoSave()
        scheduleAutoRun()
    }

    private fun irParaOcorrencia(file: ProjectFile, inicio: Int, fim: Int) {
        if (_binding == null) return
        if (viewMode == "preview") showView("editor")
        openFile(file)
        val selecionar = object : Runnable {
            override fun run() {
                val b = _binding ?: return
                if (files.getOrNull(activeFileIndex)?.id != file.id) return
                if (loadingFileId != null) { // ficheiro grande: ainda a carregar
                    b.editCode.postDelayed(this, 100L)
                    return
                }
                if (fim > (b.editCode.text?.length ?: 0)) return
                b.editCode.requestFocus()
                b.editCode.revealOffset(inicio)
                b.editCode.setSelection(inicio, fim)
                b.editCode.post { _binding?.editCode?.bringPointIntoView(inicio) }
            }
        }
        binding.editCode.postDelayed(selecionar, 150L) // depois de o ficheiro abrir no topo
    }

    // endregion

    // region — Definições

    private fun definicoes() =
        requireContext().getSharedPreferences(SettingsFragment.PREFS, Context.MODE_PRIVATE)

    /** Aplica o que está nas Definições: ao criar o ecrã e ao voltar delas. */
    private fun aplicarDefinicoes() {
        val d = definicoes()
        val fonte = d.getInt(SettingsFragment.KEY_FONT_SIZE, SettingsFragment.DEFAULT_FONT_SIZE)
        binding.editCode.textSize = fonte.toFloat()
        binding.tvFontSize.text = fonte.toString()
        autoRun = d.getBoolean(SettingsFragment.KEY_AUTORUN, true)
        binding.switchAutoRun.isChecked = autoRun
        val janela = requireActivity().window
        if (d.getBoolean(SettingsFragment.KEY_KEEP_AWAKE, false)) {
            janela.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        } else {
            janela.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        }
        editorTheme = EditorThemes.byId(d.getString(KEY_EDITOR_THEME, null))
        applyEditorTheme()
        applySuggestionMode()
    }

    /** Abre as Definições por cima do editor, que fica tal como está. */
    private fun abrirDefinicoes() {
        saveCurrentFile()
        hideKeyboard()
        parentFragmentManager.beginTransaction()
            .add(R.id.fragment_container, SettingsFragment())
            .hide(this)
            .addToBackStack(null)
            .commit()
    }

    override fun onHiddenChanged(hidden: Boolean) {
        super.onHiddenChanged(hidden)
        if (!hidden && _binding != null) runLoggedStep("definicoes") { aplicarDefinicoes() }
    }

    // endregion

    // region — Storage Permission

    private fun ensureStoragePermission(action: () -> Unit) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            if (Environment.isExternalStorageManager()) {
                action()
            } else {
                pendingStorageAction = action
                try {
                    val intent = Intent(Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION).apply {
                        data = Uri.parse("package:${requireContext().packageName}")
                    }
                    manageStorageLauncher.launch(intent)
                } catch (e: Exception) {
                    val intent = Intent(Settings.ACTION_MANAGE_ALL_FILES_ACCESS_PERMISSION)
                    manageStorageLauncher.launch(intent)
                }
            }
        } else {
            val readPerm = ContextCompat.checkSelfPermission(requireContext(), Manifest.permission.READ_EXTERNAL_STORAGE)
            val writePerm = ContextCompat.checkSelfPermission(requireContext(), Manifest.permission.WRITE_EXTERNAL_STORAGE)
            if (readPerm == PackageManager.PERMISSION_GRANTED && writePerm == PackageManager.PERMISSION_GRANTED) {
                action()
            } else {
                pendingStorageAction = action
                storagePermissionLauncher.launch(
                    arrayOf(
                        Manifest.permission.READ_EXTERNAL_STORAGE,
                        Manifest.permission.WRITE_EXTERNAL_STORAGE
                    )
                )
            }
        }
    }

    // endregion

    // region — Project Management

    private fun setupProject(
        projectFiles: List<ProjectFile>,
        newFolders: Set<String> = emptySet(),
        newAssets: Set<String> = emptySet(),
        known: Set<String> = emptySet()
    ) {
        files.clear()
        files.addAll(projectFiles)
        folders.clear()
        folders.addAll(newFolders)
        assets.clear()
        assets.addAll(newAssets)
        knownOnDisk = known
        openFileIds.clear()
        expandedFolders.clear()
        cancelChunkedLoad()
        preloadGeneration++
        activeFileIndex = -1
        previewStale = true
        clearUndoHistory()
        // Sem ficheiro aberto: expande só até à página inicial, para estar à vista no explorador
        ProjectPaths.pickEntryHtml(files)?.let { expandAncestors(it.name) }
        _binding?.webviewPreview?.loadUrl("about:blank")
    }

    /**
     * Lê em segundo plano o que ainda não foi lido (página inicial primeiro), para os
     * ficheiros abrirem de imediato, e guarda um pacote em cache para o próximo arranque.
     */
    private fun preloadProject() {
        val generation = preloadGeneration
        val dir = currentProjectDir ?: return
        val pending = files.filter { it.source != null && !it.isLoaded }
        if (pending.isEmpty()) return
        val main = ProjectPaths.pickEntryHtml(files)
        val pack = File(requireContext().cacheDir, "projects/" + Integer.toHexString(dir.path.hashCode()) + ".pack")
        val all = files.mapNotNull { it.source }
        Thread({
            android.os.Process.setThreadPriority(android.os.Process.THREAD_PRIORITY_BACKGROUND)
            try {
                TextCache.loadPack(pack)
                for (file in pending.sortedByDescending { it === main }) {
                    if (generation != preloadGeneration) return@Thread
                    file.content
                }
                TextCache.savePack(pack, all)
            } catch (t: Throwable) {
                logError("preloadProject", t)
            }
        }, "preload-project").start()
    }

    /** Antes de mover ou apagar a pasta do projeto aberto: traz tudo para a memória. */
    private fun detachFromDisk() {
        saveCurrentFile()
        preloadGeneration++
        files.forEach { it.detach() }
    }

    /** Executa o pedido com que o ecrã foi aberto (a partir das listas da página inicial). */
    private fun abrirPedido() {
        val args = arguments ?: return
        val projeto = args.getString(ARG_PROJETO)
        val template = args.getString(ARG_TEMPLATE)
        args.remove(ARG_PROJETO)
        args.remove(ARG_TEMPLATE)
        if (projeto != null) abrirProjeto(File(projeto))
        if (template != null) {
            TemplateStore.todos(requireContext()).firstOrNull { it.id == template }?.let { abrirTemplate(it) }
        }
    }

    // AnfitriaoLista --------------------------------------------------------------

    override fun abrirProjeto(pasta: File) {
        fecharLista()
        ensureStoragePermission { sePodeDescartarTemplate { openProjectFromStorage(pasta) } }
    }

    override fun abrirTemplate(template: Template) {
        fecharLista()
        sePodeDescartarTemplate {
            TemplateStore.abrir(requireContext(), template) { aberto ->
                if (!isAdded || _binding == null) return@abrir
                if (aberto == null) toastError(tr("Não foi possível abrir o template", "Could not open the template")) else loadTemplate(aberto)
            }
        }
    }

    override fun antesDeMudar(pasta: File) {
        val aberta = currentProjectDir ?: return
        if (!ProjectFolders.dentroDe(aberta, pasta)) return
        saveCurrentFile()
        try { currentProjectName?.let { persistToDisk(it) } } catch (e: Exception) { logError("antesDeMudar", e) }
        detachFromDisk()
    }

    override fun pastaMudou(antiga: File, nova: File?) {
        val aberta = currentProjectDir ?: return
        if (aberta.path != antiga.path && !aberta.path.startsWith(antiga.path + File.separator)) return
        if (nova == null) {
            performCloseProject()
        } else {
            val destino = File(nova.path + aberta.path.removePrefix(antiga.path))
            currentProjectDir = destino
            currentProjectName = destino.name
            saveProjectToPrefs()
        }
    }

    override fun fecharLista() {
        if (_binding == null) return
        listaNoMenu()?.let { childFragmentManager.beginTransaction().remove(it).commitNowAllowingStateLoss() }
        binding.drawerPanel.visibility = View.GONE
        binding.drawerMenu.visibility = View.VISIBLE
    }

    private fun listaNoMenu(): ListaBase? = childFragmentManager.findFragmentById(R.id.drawer_panel) as? ListaBase

    /** Mostra Projetos ou Templates no próprio menu, em vez de um diálogo. */
    private fun mostrarLista(lista: ListaBase) {
        hideKeyboard()
        binding.drawerMenu.visibility = View.GONE
        binding.drawerPanel.visibility = View.VISIBLE
        childFragmentManager.beginTransaction().replace(R.id.drawer_panel, lista).commit()
    }

    private fun sePodeDescartarTemplate(acao: () -> Unit) {
        if (currentTemplateId == null || !hasUnsavedChanges) {
            acao()
            return
        }
        AppDialog.builder(requireContext())
            .setTitle(tr("Template não guardado", "Template not saved"))
            .setMessage(tr("As alterações ao template perdem-se. Use Guardar para o transformar num projeto.", "Changes to the template will be lost. Use Save to turn it into a project."))
            .setPositiveButton(tr("Descartar", "Discard")) { _, _ -> hasUnsavedChanges = false; acao() }
            .setNegativeButton(tr("Ficar", "Stay"), null)
            .show()
    }

    private fun loadTemplate(aberto: TemplateAberto) {
        // Primeiro fica gravado o projeto que estava aberto
        saveCurrentFile()
        try { currentProjectName?.let { persistToDisk(it) } } catch (e: Exception) { logError("loadTemplate", e) }
        terminalProjectDir = null
        terminalBaseline = null

        currentTemplateId = aberto.template.id
        templateName = aberto.template.name
        templateDir = aberto.pasta
        currentProjectDir = null
        currentProjectName = null
        val snap = aberto.snapshot
        setupProject(snap.files, snap.folders, snap.assets, snap.knownOnDisk)
        hasUnsavedChanges = false
        refreshTabs()
        loadActiveFileInEditor()
        saveProjectToPrefs()
        updateHeader()
        binding.drawerLayout.closeDrawers()
    }

    /** O botão voltar pede sempre confirmação antes de sair do editor. */
    private fun confirmarSaidaDoEditor(voltar: OnBackPressedCallback) {
        val porGuardar = hasUnsavedChanges && isWarnUnsavedEnabled()
        AppDialog.builder(requireContext())
            .setTitle(if (porGuardar) tr("Alterações por guardar", "Unsaved changes") else tr("Sair do editor", "Leave the editor"))
            .setMessage(
                if (porGuardar) tr("Existem alterações ainda não guardadas no dispositivo. Ao sair agora, podem perder-se. Deseja sair mesmo assim?", "Some changes are not yet saved on the device. If you leave now, they may be lost. Leave anyway?")
                else tr("Quer mesmo sair?", "Do you really want to leave?")
            )
            .setPositiveButton(tr("Sair", "Leave")) { _, _ ->
                hasUnsavedChanges = false
                voltar.isEnabled = false
                requireActivity().onBackPressedDispatcher.onBackPressed()
            }
            .setNegativeButton(tr("Ficar", "Stay"), null)
            .show()
    }

    private fun closeProject() {
        if (hasUnsavedChanges && isWarnUnsavedEnabled()) {
            AppDialog.builder(requireContext())
                .setTitle(tr("Alterações por guardar", "Unsaved changes"))
                .setMessage(tr("Existem alterações ainda não guardadas no dispositivo. Ao sair agora, podem perder-se. Deseja sair mesmo assim?", "Some changes are not yet saved on the device. If you leave now, they may be lost. Leave anyway?"))
                .setPositiveButton(tr("Sair", "Leave")) { _, _ -> performCloseProject() }
                .setNegativeButton(tr("Ficar", "Stay"), null)
                .show()
        } else {
            confirmCloseProject()
        }
    }

    private fun confirmCloseProject() {
        AppDialog.builder(requireContext())
            .setTitle(tr("Sair do projeto", "Exit project"))
            .setMessage(tr("Tem certeza que deseja sair? Todo código não salvo será perdido.", "Are you sure you want to exit? All unsaved code will be lost."))
            .setPositiveButton(tr("Sair", "Exit")) { _, _ -> performCloseProject() }
            .setNegativeButton(tr("Cancelar", "Cancel"), null)
            .show()
    }

    private fun performCloseProject() {
        hasUnsavedChanges = false
        clearSavedProject()
        currentProjectName = null
        currentProjectDir = null
        setupProject(emptyList())
        refreshTabs()
        loadActiveFileInEditor()
        updateHeader()
    }

    private fun showNewProjectDialog() {
        // First, save current project to storage if it has a name
        val input = EditText(requireContext()).apply {
            hint = tr("Nome do projeto", "Project name")
        }

        AppDialog.builder(requireContext())
            .setTitle(tr("Novo projeto", "New project"))
            .setMessage(tr("O projeto atual será salvo automaticamente. Digite o nome do novo projeto:", "The current project will be saved automatically. Enter the name of the new project:"))
            .setView(AppDialog.wrapInput(input))
            .setPositiveButton(tr("Criar", "Create")) { _, _ ->
                val name = input.text.toString().trim()
                if (name.isEmpty()) {
                    Toast.makeText(requireContext(), tr("Nome não pode ser vazio", "Name cannot be empty"), Toast.LENGTH_SHORT).show()
                    return@setPositiveButton
                }

                ensureStoragePermission {
                    if (ProjectManager.projectDir(name).exists()) {
                        Toast.makeText(requireContext(), tr("Já existe um projeto com este nome", "A project with this name already exists"), Toast.LENGTH_LONG).show()
                        return@ensureStoragePermission
                    }
                    // Save current project first
                    saveCurrentFile()
                    try {
                        // um template aberto nunca é gravado sozinho
                        if (currentTemplateId == null) {
                            val atual = currentProjectName
                            if (atual != null) persistToDisk(atual)
                            else if (files.isNotEmpty()) persistToDisk("projeto-sem-nome")
                        }
                    } catch (e: Exception) {
                        // Ignore save errors for current project
                    }

                    // Create new project
                    currentProjectName = name
                    currentProjectDir = ProjectManager.projectDir(name)
                    currentTemplateId = null
                    templateName = null
                    templateDir = null
                    val emptyHtml = ProjectFile(
                        name = "index.html",
                        type = FileType.HTML,
                        content = ModeloHtml.novo(name)
                    )
                    setupProject(listOf(emptyHtml))
                    refreshTabs()
                    loadActiveFileInEditor()
                    saveProjectToPrefs()

                    // Also save new project to storage
                    try {
                        persistToDisk(name)
                    } catch (_: Exception) {}

                    Toast.makeText(requireContext(), tr("Projeto '$name' criado!", "Project '$name' created!"), Toast.LENGTH_SHORT).show()
                    binding.drawerLayout.closeDrawers()
                }
            }
            .setNegativeButton(tr("Cancelar", "Cancel"), null)
            .show()
    }

    /**
     * Abrir um projeto pode envolver muitos ficheiros: gravar o actual e ler o novo (E/S)
     * corre numa thread de fundo, com um diálogo de carregamento a indicar que a app
     * está a trabalhar. Só a aplicação do resultado volta à thread principal.
     */
    private fun openProjectFromStorage(projectDir: File) {
        syncFromTerminal(blocking = true)
        saveCurrentFile()
        val ctx = requireContext()

        // Cópias para a thread de fundo (a UI pode continuar a existir sem partilhar estado)
        val currentDir = currentProjectDir.takeIf { currentProjectName != null }
        val filesCopy = files.map { it.copy() }
        val foldersCopy = folders.toSet()
        val assetsCopy = assets.toSet()
        val knownCopy = knownOnDisk

        val loading = AppDialog.loading(
            ctx,
            getString(R.string.dialog_loading_project_title),
            projectDir.name + "\n" + getString(R.string.dialog_loading_project_hint)
        )
        loadingDialog = loading
        loading.show()

        Thread({
            if (currentDir != null) {
                try {
                    ProjectManager.saveProject(currentDir, filesCopy, foldersCopy, assetsCopy, knownCopy)
                } catch (_: Exception) { /* falha a gravar o projeto anterior não impede de abrir o novo */ }
            }
            var snapshot: ProjectSnapshot? = null
            var failed = false
            try {
                snapshot = ProjectManager.loadSnapshot(projectDir, lazy = true)
            } catch (t: Throwable) {
                failed = true
                logError("openProjectFromStorage.load", t)
            }
            activity?.runOnUiThread {
                if (!isAdded || _binding == null) {
                    if (loading.isShowing) loading.dismiss()
                    return@runOnUiThread
                }
                applyOpenedProject(projectDir, snapshot, failed)
                // Fecha o diálogo depois de a UI ter processado o conteúdo novo
                binding.root.post {
                    if (loading.isShowing) loading.dismiss()
                    if (loadingDialog === loading) loadingDialog = null
                }
            }
        }, "open-project").start()
    }

    private fun applyOpenedProject(projectDir: File, snapshot: ProjectSnapshot?, failed: Boolean) {
        if (snapshot != null) {
            currentProjectName = projectDir.name
            currentProjectDir = projectDir
            currentTemplateId = null
            templateName = null
            templateDir = null
            hasUnsavedChanges = false
            setupProject(snapshot.files, snapshot.folders, snapshot.assets, snapshot.knownOnDisk)
            refreshTabs()
            loadActiveFileInEditor()
            saveProjectToPrefs()
            preloadProject()
            Toast.makeText(requireContext(), tr("Projeto '${projectDir.name}' aberto", "Project '${projectDir.name}' opened"), Toast.LENGTH_SHORT).show()
            if (snapshot.truncated) {
                Toast.makeText(requireContext(), tr("Projeto muito grande: só parte foi carregada (o resto não é tocado)", "Very large project: only part of it was loaded (the rest is left untouched)"), Toast.LENGTH_LONG).show()
            }
        } else if (failed) {
            Toast.makeText(requireContext(), tr("Não foi possível abrir o projeto", "Could not open the project"), Toast.LENGTH_SHORT).show()
        } else {
            Toast.makeText(requireContext(), tr("Projeto vazio ou sem ficheiros de texto editáveis", "Empty project or no editable text files"), Toast.LENGTH_SHORT).show()
        }
        binding.drawerLayout.closeDrawers()
    }

    // endregion

    // region — WebView / Preview

    @SuppressLint("SetJavaScriptEnabled")
    private fun setupWebView() {
        logDebug("setupWebView: configuring WebView")
        binding.webviewPreview.settings.apply {
            javaScriptEnabled = true
            domStorageEnabled = true
            allowFileAccess = false
            allowContentAccess = false
            setSupportZoom(true)
            builtInZoomControls = true
            displayZoomControls = false
        }
        binding.webviewPreview.webViewClient = PreviewWebViewClient(requireContext()) { PreviewHost.session }
        val chrome = TelaCheiaChrome(requireActivity(), gerirBarras = true)
        telaCheia = chrome
        binding.webviewPreview.webChromeClient = chrome
        try {
            binding.webviewPreview.removeJavascriptInterface("AndroidConsole")
        } catch (_: Exception) {
        }
        binding.webviewPreview.addJavascriptInterface(ConsoleCapture(), "AndroidConsole")
        logDebug("setupWebView: WebView ready")
    }

    /**
     * Publica o estado actual do projeto para o servidor do preview.
     * Os textos são copiados (strings imutáveis), por isso o WebView pode lê-los noutra thread.
     */
    private fun publishPreviewSession(): PreviewSession {
        val key = currentProjectName ?: currentTemplateId
        val dir = (currentProjectDir ?: templateDir)?.takeIf { it.isDirectory }
        val previewFiles = files.map { it to it.content }
            .filterNot { (file, _) -> file.loadFailed }
            .map { (file, text) -> PreviewFile(file.name, text) }
        val session = PreviewSession(
            domain = PreviewOrigin.domainFor(key),
            router = PreviewRouter(previewFiles),
            projectDir = dir,
            spaFallback = isSpaFallbackEnabled(),
            // TypeScript/Vite: transforma os scripts ao serem pedidos (null em projetos HTML/CSS/JS simples)
            module = ModuleProject.detect(previewFiles, assets)
        )
        PreviewHost.session = session
        return session
    }

    /** Página a mostrar: o HTML aberto no editor; se for outro tipo de ficheiro, a página inicial. */
    private fun previewTargetPath(): String? {
        val active = files.getOrNull(activeFileIndex)
        if (active != null && active.type == FileType.HTML) return active.name
        return ProjectPaths.pickEntryHtml(files)?.name
    }

    private fun refreshPreview(force: Boolean = false) {
        logDebug("refreshPreview: start")
        consoleEntries.clear()
        if (::consoleAdapter.isInitialized) {
            consoleAdapter.notifyDataSetChanged()
        }
        updateConsoleCount()

        previewStale = false
        val session = publishPreviewSession()
        val target = previewTargetPath()
        val webView = binding.webviewPreview
        if (target == null) {
            webView.loadDataWithBaseURL(
                null,
                "<html><body style=\"font-family:sans-serif;color:#666;padding:24px\">Este projeto não tem nenhuma página HTML.</body></html>",
                "text/html", "UTF-8", null
            )
            return
        }
        // A editar CSS/JS: recarrega a página em que o utilizador está (pode ter navegado por links).
        val activeIsHtml = files.getOrNull(activeFileIndex)?.type == FileType.HTML
        val current = webView.url
        if (!force && !activeIsHtml && current != null && current.startsWith(session.baseUrl)) {
            webView.reload()
        } else {
            webView.loadUrl(session.urlFor(target))
        }
        logDebug("refreshPreview: ${session.urlFor(target)}")
    }

    private fun isSpaFallbackEnabled(): Boolean =
        requireContext().getSharedPreferences(SettingsFragment.PREFS, Context.MODE_PRIVATE)
            .getBoolean(KEY_PREVIEW_SPA, true)

    private fun setSpaFallbackEnabled(enabled: Boolean) {
        requireContext().getSharedPreferences(SettingsFragment.PREFS, Context.MODE_PRIVATE)
            .edit().putBoolean(KEY_PREVIEW_SPA, enabled).apply()
    }

    private fun showPreviewMenu(anchor: View) {
        val popup = PopupMenu(requireContext(), anchor)
        popup.menu.add(0, 1, 0, tr("Limpar dados do site…", "Clear site data…"))
        val spa = popup.menu.add(0, 2, 1, tr("Rotas de página única (SPA)", "Single-page app routes (SPA)"))
        spa.isCheckable = true
        spa.isChecked = isSpaFallbackEnabled()
        popup.setOnMenuItemClickListener { item ->
            when (item.itemId) {
                1 -> confirmClearSiteData()
                2 -> {
                    setSpaFallbackEnabled(!isSpaFallbackEnabled())
                    refreshPreview(force = true)
                }
            }
            true
        }
        popup.show()
    }

    private fun confirmClearSiteData() {
        AppDialog.builder(requireContext())
            .setTitle(tr("Limpar dados do site", "Clear site data"))
            .setMessage(
                tr("Apaga localStorage, sessionStorage, IndexedDB e cookies que este projeto guardou na ", "Deletes localStorage, sessionStorage, IndexedDB and cookies that this project stored in the ") +
                    tr("pré-visualização. Os ficheiros do projeto e outros projetos não são afectados.", "preview. Project files and other projects are not affected.")
            )
            .setPositiveButton(tr("Limpar", "Clear")) { _, _ -> clearSiteData() }
            .setNegativeButton(tr("Cancelar", "Cancel"), null)
            .show()
    }

    private fun clearSiteData() {
        val session = publishPreviewSession()
        SiteData.clear(binding.webviewPreview, session) {
            if (!isAdded || _binding == null) return@clear
            Toast.makeText(requireContext(), tr("Dados do site apagados", "Site data deleted"), Toast.LENGTH_SHORT).show()
            refreshPreview(force = true) // recarrega do zero, sem o estado antigo
        }
    }

    private fun isConsoleOpenOnErrorEnabled(): Boolean {
        return requireContext()
            .getSharedPreferences(SettingsFragment.PREFS, Context.MODE_PRIVATE)
            .getBoolean(SettingsFragment.KEY_CONSOLE_ERROR, false)
    }

    private fun isWarnUnsavedEnabled(): Boolean {
        return requireContext()
            .getSharedPreferences(SettingsFragment.PREFS, Context.MODE_PRIVATE)
            .getBoolean(SettingsFragment.KEY_WARN_UNSAVED, true)
    }


    inner class ConsoleCapture {
        @JavascriptInterface
        fun onConsoleMessage(type: String, message: String) {
            activity?.runOnUiThread {
                val bindingRef = _binding ?: run {
                    logDebug("ConsoleCapture.onConsoleMessage ignored: binding null")
                    return@runOnUiThread
                }
                if (!::consoleAdapter.isInitialized) {
                    logDebug("ConsoleCapture.onConsoleMessage ignored: consoleAdapter not initialized")
                    return@runOnUiThread
                }
                // Agrupar mensagens repetidas consecutivas
                val last = consoleEntries.lastOrNull()
                if (last != null && last.type == type && last.message == message) {
                    last.count += 1
                } else {
                    consoleEntries.add(
                        ConsoleEntry(
                            type = type,
                            message = message,
                            timestamp = System.currentTimeMillis()
                        )
                    )
                }
                refreshConsoleView()
                updateConsoleCount()

                // Expandir automaticamente ao surgir um erro (conforme definições)
                if (type == "error" && isConsoleOpenOnErrorEnabled() && !panelShown) {
                    panelTab = PANEL_CONSOLE
                    setPanelShown(true)
                }
                if (displayedEntries.isNotEmpty()) {
                    bindingRef.recyclerConsole.scrollToPosition(displayedEntries.size - 1)
                }
            }
        }

        @JavascriptInterface
        fun onConsoleClear() {
            activity?.runOnUiThread {
                if (_binding == null || !::consoleAdapter.isInitialized) {
                    logDebug("ConsoleCapture.onConsoleClear ignored: view not ready")
                    return@runOnUiThread
                }
                consoleEntries.clear()
                refreshConsoleView()
                updateConsoleCount()
            }
        }
    }

    // endregion

    // region — File Tabs

    private fun setupFileTabs() {
        fileTabAdapter = FileTabAdapter(
            onSelect = { file -> openFile(file) },
            onClose = { file -> closeTab(file) }
        )
        binding.recyclerFileTabs.apply {
            layoutManager = LinearLayoutManager(context, LinearLayoutManager.HORIZONTAL, false)
            adapter = fileTabAdapter
        }
        refreshTabs()
    }

    // endregion

    // region — Console

    private fun setupConsole() {
        consoleAdapter = ConsoleAdapter(displayedEntries)
        binding.recyclerConsole.apply {
            layoutManager = LinearLayoutManager(context)
            adapter = consoleAdapter
        }
        // Ícone da barra de estado: abre/recolhe o painel (separadores CONSOLA | TERMINAL)
        binding.btnStatusConsole.setOnClickListener { setPanelShown(!panelShown) }
        binding.btnPanelClose.setOnClickListener { setPanelShown(false) }
        binding.panelTabConsole.setOnClickListener { selectPanelTab(PANEL_CONSOLE) }
        binding.panelTabTerminal.visibility = if (TerminalJulogic.disponivel) View.VISIBLE else View.GONE
        binding.panelTabTerminal.setOnClickListener { selectPanelTab(PANEL_TERMINAL) }
        // A altura da consola acompanha o espaço de trabalho (divisor, teclado, rotação)
        binding.splitRoot.addOnLayoutChangeListener { _, _, _, _, _, _, _, _, _ ->
            if (panelShown && panelTab == PANEL_CONSOLE) applyConsoleHeight()
        }
        binding.btnConsoleClear.setOnClickListener {
            consoleEntries.clear()
            refreshConsoleView()
            updateConsoleCount()
        }
        binding.btnConsoleCopy.setOnClickListener {
            if (consoleEntries.isEmpty()) {
                Toast.makeText(requireContext(), tr("Console vazio", "Console is empty"), Toast.LENGTH_SHORT).show()
                return@setOnClickListener
            }
            val text = consoleEntries.joinToString("\n") { e ->
                val prefix = when (e.type) {
                    "error" -> "[ERRO]"
                    "warn"  -> "[AVISO]"
                    "info"  -> "[INFO]"
                    else    -> "[LOG]"
                }
                val suffix = if (e.count > 1) " (\u00D7${e.count})" else ""
                "$prefix ${e.message}$suffix"
            }
            val clip = requireContext().getSystemService(android.content.Context.CLIPBOARD_SERVICE) as android.content.ClipboardManager
            clip.setPrimaryClip(android.content.ClipData.newPlainText("console", text))
            Toast.makeText(requireContext(), tr("Console copiado", "Console copied"), Toast.LENGTH_SHORT).show()
        }
        binding.btnConsoleExport.setOnClickListener { exportAndShareConsole() }

        val chips = listOf(
            binding.chipFilterAll to "all",
            binding.chipFilterError to "error",
            binding.chipFilterWarn to "warn",
            binding.chipFilterInfo to "info",
            binding.chipFilterLog to "log",
        )
        chips.forEach { (view, key) ->
            view.setOnClickListener {
                consoleFilter = key
                updateFilterChipStyles()
                refreshConsoleView()
            }
        }
        updateFilterChipStyles()
        refreshConsoleView()
        updateConsoleCount()
    }

    // ------------------------------------------------------------------ painel inferior

    private fun setPanelShown(show: Boolean) {
        val wasTerminal = panelShown && panelTab == PANEL_TERMINAL
        panelShown = show
        afterPanelChange(wasTerminal)
    }

    private fun selectPanelTab(tab: Int) {
        val wasTerminal = panelShown && panelTab == PANEL_TERMINAL
        panelTab = tab
        afterPanelChange(wasTerminal)
    }

    private fun afterPanelChange(wasTerminal: Boolean) {
        val nowTerminal = panelShown && panelTab == PANEL_TERMINAL
        if (nowTerminal && !wasTerminal) openTerminalTab()
        applyWorkspaceLayout()
        if (wasTerminal && !nowTerminal) {
            hideKeyboard()
            syncFromTerminal(blocking = false)
        }
        updateConsoleCount() // cor do ícone (activo/inactivo)
    }

    /**
     * Combina o que está visível: editor, preview, divisor e painel inferior.
     * Com o TERMINAL aberto o painel ocupa todo o espaço de trabalho (precisa de espaço e teclado).
     */
    private fun applyWorkspaceLayout() {
        val b = _binding ?: return
        val terminalFull = panelShown && panelTab == PANEL_TERMINAL
        val consoleOpen = panelShown && panelTab == PANEL_CONSOLE

        val noFile = files.getOrNull(activeFileIndex) == null
        val showWorkspace = !terminalFull && !noFile
        b.welcomeView.visibility = if (noFile && !terminalFull) View.VISIBLE else View.GONE
        b.fileBar.visibility = if (noFile) View.GONE else View.VISIBLE
        b.fileBarDivider.visibility = if (noFile) View.GONE else View.VISIBLE
        b.statusFileInfo.visibility = if (noFile) View.INVISIBLE else View.VISIBLE
        b.tvStatusLang.visibility = if (noFile) View.GONE else View.VISIBLE
        b.editorContainer.visibility = if (showWorkspace && viewMode != "preview") View.VISIBLE else View.GONE
        b.previewContainer.visibility = if (showWorkspace && viewMode != "editor") View.VISIBLE else View.GONE
        b.splitDivider.visibility = if (showWorkspace && viewMode == "split") View.VISIBLE else View.GONE
        if (viewMode == "split") applySplitRatio()

        b.bottomPanel.visibility = if (panelShown) View.VISIBLE else View.GONE
        val lp = b.bottomPanel.layoutParams as LinearLayout.LayoutParams
        lp.height = if (terminalFull) 0 else ViewGroup.LayoutParams.WRAP_CONTENT
        lp.weight = if (terminalFull) 1f else 0f
        b.bottomPanel.layoutParams = lp

        b.panelTabConsole.isSelected = panelTab == PANEL_CONSOLE
        b.panelTabTerminal.isSelected = panelTab == PANEL_TERMINAL
        b.consoleActions.visibility = if (panelTab == PANEL_CONSOLE) View.VISIBLE else View.GONE
        b.consoleFiltersScroll.visibility = if (consoleOpen) View.VISIBLE else View.GONE
        b.consoleBody.visibility = if (consoleOpen) View.VISIBLE else View.GONE
        b.terminalHost.visibility = if (terminalFull) View.VISIBLE else View.GONE
        if (consoleOpen) {
            applyConsoleHeight()
            if (displayedEntries.isNotEmpty()) b.recyclerConsole.scrollToPosition(displayedEntries.size - 1)
        }
        applySuggestionMode()
    }

    private fun applyConsoleHeight() {
        val b = _binding ?: return
        val density = resources.displayMetrics.density
        val full = (200 * density).toInt()
        // Nunca mais de ~35% do espaço de trabalho (o editor/preview têm de continuar utilizáveis)
        val target = (b.splitRoot.height * 0.35f).toInt().coerceIn((96 * density).toInt(), full)
        val lp = b.consoleBody.layoutParams
        if (lp.height != target) {
            lp.height = target
            b.consoleBody.layoutParams = lp
        }
    }

    private fun hideKeyboard() {
        val b = _binding ?: return
        val imm = requireContext().getSystemService(Context.INPUT_METHOD_SERVICE) as android.view.inputmethod.InputMethodManager
        imm.hideSoftInputFromWindow(b.root.windowToken, 0)
    }

    // ------------------------------------------------------------------ terminal (módulo :terminal)

    private fun projectsRootOrNull(): File? = try {
        ProjectManager.getProjectsRoot().takeIf { it.isDirectory && it.canWrite() }
    } catch (_: Exception) {
        null
    }

    /**
     * Prepara o separador TERMINAL: grava o projeto em disco (para o shell ver os ficheiros
     * actuais), guarda a "base" para fundir depois as alterações feitas no shell e garante
     * o fragmento do terminal (a mesma chave reabre o mesmo shell).
     */
    private fun openTerminalTab() {
        // Alterações de uma sessão anterior ainda por fundir não podem ser sobrepostas
        syncFromTerminal(blocking = true)
        saveCurrentFile()

        val name = currentProjectName
        val dir: File? = if (name != null) {
            try { persistToDisk(name).also { saveProjectToPrefs() } } catch (e: Exception) {
                logError("openTerminalTab.persist", e)
                null
            }
        } else null

        val projetos = projectsRootOrNull()
        val key: String
        val home: File
        if (name != null && dir != null) {
            key = "projeto:" + dir.path
            home = dir
            terminalProjectDir = dir
            terminalBaseline = files.associate { it.name to it.content }
            terminalBaseFolders = folders.toSet()
            terminalBaseAssets = assets.toSet()
        } else {
            // Projeto ainda sem pasta (ou sem permissão de armazenamento): terminal geral
            key = "global"
            home = projetos ?: requireContext().filesDir
            terminalProjectDir = null
            terminalBaseline = null
        }

        val tag = "terminal:$key"
        val fm = childFragmentManager
        var existing = fm.findFragmentByTag(tag)
        // Sessão terminada (ex.: "Sair" na notificação): descarta a vista antiga para abrir um shell novo
        if (existing != null && !GestorSessoes.temSessoes(key)) {
            fm.beginTransaction().remove(existing).commitNowAllowingStateLoss()
            existing = null
        }
        if (existing == null) {
            fm.beginTransaction()
                .replace(R.id.terminal_host, FragmentTerminal.criar(key, home, comBanner = key == "global", projetos = projetos), tag)
                .commitNowAllowingStateLoss()
        }
    }

    /**
     * Traz para o editor o que o shell fez na pasta do projeto, sem nunca perder trabalho:
     * fusão a 3 vias (base = estado quando o terminal abriu).
     *  - ficheiro alterado/apagado no disco e NÃO tocado no editor → segue o disco;
     *  - ficheiro novo no disco → entra no projeto;
     *  - ficheiro alterado nos dois lados → fica a versão do editor.
     */
    private fun syncFromTerminal(blocking: Boolean) {
        val dir = terminalProjectDir ?: return
        val baseline = terminalBaseline ?: return
        val baseFolders = terminalBaseFolders
        val baseAssets = terminalBaseAssets
        val name = currentProjectName
        terminalProjectDir = null
        terminalBaseline = null

        if (blocking) {
            val snap = try { ProjectStorage.scan(dir) } catch (_: Throwable) { null } ?: return
            mergeFromDisk(snap, baseline, baseFolders, baseAssets)
            return
        }
        Thread({
            val snap = try { ProjectStorage.scan(dir) } catch (_: Throwable) { null }
            if (snap != null) {
                activity?.runOnUiThread {
                    if (isAdded && _binding != null && currentProjectName == name) {
                        mergeFromDisk(snap, baseline, baseFolders, baseAssets)
                    }
                }
            }
        }, "terminal-sync").start()
    }

    private fun mergeFromDisk(
        snap: ProjectSnapshot,
        baseline: Map<String, String>,
        baseFolders: Set<String>,
        baseAssets: Set<String>
    ) {
        var changed = false
        val disk = snap.files.associateBy { it.name }

        val toRemove = ArrayList<ProjectFile>()
        for (f in files) {
            val base = baseline[f.name] ?: continue          // criado no editor depois: não tocar
            val d = disk[f.name]
            when {
                d == null -> if (f.content == base) toRemove += f
                d.content != base && f.content == base -> { f.content = d.content; changed = true }
            }
        }
        // Nunca deixa o projeto sem ficheiros
        if (toRemove.isNotEmpty() && toRemove.size < files.size) {
            files.removeAll(toRemove.toSet())
            changed = true
        }
        val have = files.map { it.name }.toHashSet()
        for (d in snap.files) {
            if (d.name !in have && d.name !in baseline) { files.add(d.copy()); changed = true }
        }
        val newFolders = snap.folders.filter { it !in folders && it !in baseFolders }
        val newAssets = snap.assets.filter { it !in assets && it !in baseAssets }
        if (newFolders.isNotEmpty()) { folders.addAll(newFolders); changed = true }
        if (newAssets.isNotEmpty()) { assets.addAll(newAssets); changed = true }
        if (!changed) return

        knownOnDisk = knownOnDisk + snap.knownOnDisk
        val activeId = files.getOrNull(activeFileIndex)?.id
        openFileIds.retainAll(files.map { it.id }.toSet())
        activeFileIndex = if (activeId == null) -1 else files.indexOfFirst { it.id == activeId }
            .takeIf { it >= 0 } ?: files.indexOfFirst { it.id in openFileIds }.coerceAtLeast(0)
        clearUndoHistory()
        updateUndoRedoState()
        refreshTabs()
        loadActiveFileInEditor()
        saveProjectToPrefs()
        scheduleAutoRun()
        Toast.makeText(requireContext(), tr("Projeto atualizado com as alterações do terminal", "Project updated with the changes from the terminal"), Toast.LENGTH_SHORT).show()
    }

    // AnfitriaoTerminal ----------------------------------------------------------

    /** O shell terminou (`exit`): remove o fragmento e volta ao separador CONSOLA. */
    override fun terminalTerminou() {
        if (!isAdded || _binding == null) return
        childFragmentManager.findFragmentById(R.id.terminal_host)?.let {
            childFragmentManager.beginTransaction().remove(it).commitAllowingStateLoss()
        }
        if (panelShown && panelTab == PANEL_TERMINAL) selectPanelTab(PANEL_CONSOLE) else syncFromTerminal(blocking = false)
    }

    /** Comandos do shell para a app (ex.: `executar` abre a pré-visualização). */
    override fun terminalComando(comando: String) {
        if (comando == "executar" && _binding != null) binding.btnFullscreen.performClick()
    }

    private fun updateFilterChipStyles() {
        if (_binding == null) return
        val map = mapOf(
            "all" to binding.chipFilterAll,
            "error" to binding.chipFilterError,
            "warn" to binding.chipFilterWarn,
            "info" to binding.chipFilterInfo,
            "log" to binding.chipFilterLog,
        )
        for ((key, chip) in map) {
            val active = key == consoleFilter
            chip.setBackgroundResource(if (active) R.drawable.bg_pill_primary else R.drawable.bg_pill_outline)
            chip.setTextColor(
                androidx.core.content.ContextCompat.getColor(
                    requireContext(),
                    if (active) R.color.editor_bg else R.color.text_muted
                )
            )
        }
    }

    private fun refreshConsoleView() {
        if (_binding == null || !::consoleAdapter.isInitialized) return
        displayedEntries.clear()
        val filtered = when (consoleFilter) {
            "all" -> consoleEntries
            else -> consoleEntries.filter { it.type == consoleFilter }
        }
        displayedEntries.addAll(filtered)
        consoleAdapter.notifyDataSetChanged()
        binding.tvConsoleEmpty.visibility = if (displayedEntries.isEmpty()) View.VISIBLE else View.GONE
        binding.recyclerConsole.visibility = if (displayedEntries.isEmpty()) View.GONE else View.VISIBLE
    }

    private fun updateConsoleCount() {
        val errors = consoleEntries.sumOf { if (it.type == "error") it.count else 0 }
        val warns = consoleEntries.sumOf { if (it.type == "warn") it.count else 0 }
        binding.badgeErrors.apply {
            text = errors.toString()
            visibility = if (errors > 0) View.VISIBLE else View.GONE
        }
        binding.badgeWarnings.apply {
            text = warns.toString()
            visibility = if (warns > 0) View.VISIBLE else View.GONE
        }

        // Ícone da barra de estado: "(n)" só quando há erros/avisos; cor = gravidade
        val ctx = context ?: return
        val total = errors + warns
        val colorRes = when {
            errors > 0 -> R.color.console_error
            warns > 0 -> R.color.console_warn
            panelShown -> R.color.primary
            else -> R.color.text_muted
        }
        val color = ContextCompat.getColor(ctx, colorRes)
        binding.iconStatusConsole.setColorFilter(color)
        binding.tvStatusConsoleCount.apply {
            if (total > 0) {
                text = "($total)"
                setTextColor(color)
                visibility = View.VISIBLE
            } else {
                visibility = View.GONE
            }
        }
    }

    private fun exportAndShareConsole() {
        if (consoleEntries.isEmpty()) {
            Toast.makeText(requireContext(), tr("Console vazio — nada para exportar", "Console is empty — nothing to export"), Toast.LENGTH_SHORT).show()
            return
        }
        try {
            val ctx = requireContext()
            val tsFmt = java.text.SimpleDateFormat("yyyy-MM-dd HH:mm:ss.SSS", java.util.Locale.getDefault())
            val fileFmt = java.text.SimpleDateFormat("yyyyMMdd_HHmmss", java.util.Locale.getDefault())
            val now = java.util.Date()

            val header = buildString {
                append(tr("JuLogic Studio — Registos do Console\n", "JuLogic Studio — Console logs\n"))
                append(tr("Projeto: ${currentProjectName ?: "(sem nome)"}\n", "Project: ${currentProjectName ?: "(unnamed)"}\n"))
                append(tr("Exportado em: ${tsFmt.format(now)}\n", "Exported on: ${tsFmt.format(now)}\n"))
                append(tr("Total de entradas: ${consoleEntries.size}\n", "Total entries: ${consoleEntries.size}\n"))
                append("----------------------------------------\n")
            }
            val body = consoleEntries.joinToString("\n") { e ->
                val level = when (e.type) {
                    "error" -> "ERRO "
                    "warn"  -> "AVISO"
                    "info"  -> "INFO "
                    else    -> "LOG  "
                }
                val suffix = if (e.count > 1) " (\u00D7${e.count})" else ""
                "[${tsFmt.format(java.util.Date(e.timestamp))}] [$level] ${e.message}$suffix"
            }

            val dir = java.io.File(ctx.externalCacheDir ?: ctx.cacheDir, "logs").apply { mkdirs() }
            val file = java.io.File(dir, "console_${fileFmt.format(now)}.txt")
            file.writeText(header + body, Charsets.UTF_8)

            val uri = androidx.core.content.FileProvider.getUriForFile(
                ctx, "${ctx.packageName}.fileprovider", file
            )
            val share = Intent(Intent.ACTION_SEND).apply {
                type = "text/plain"
                putExtra(Intent.EXTRA_STREAM, uri)
                putExtra(Intent.EXTRA_SUBJECT, tr("Registos do Console — JuLogic Studio", "Console logs — JuLogic Studio"))
                putExtra(Intent.EXTRA_TEXT, tr("Registos exportados a ${tsFmt.format(now)}", "Logs exported at ${tsFmt.format(now)}"))
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            startActivity(Intent.createChooser(share, tr("Partilhar registos do console", "Share console logs")))
        } catch (e: Exception) {
            logError("exportAndShareConsole", e)
            Toast.makeText(requireContext(), tr("Falha ao exportar: ${e.message}", "Export failed: ${e.message}"), Toast.LENGTH_LONG).show()
        }
    }


    // endregion

    // region — Editor

    private fun setupEditor() {
        logDebug("setupEditor: creating dynamic IntelliSense adapter")
        suggestionAdapter = TagSuggestionAdapter(requireContext(), emptyList())
        binding.editCode.setAdapter(suggestionAdapter)
        binding.editCode.threshold = 1

        // When user selects a suggestion: replace the "typed" portion with the
        // suggestion's `insertion` template (▮ marks final caret position).
        binding.editCode.onItemClickListener = AdapterView.OnItemClickListener { _, _, position, _ ->
            if (loadingFileId != null) return@OnItemClickListener
            val selected = suggestionAdapter.getItem(position) ?: return@OnItemClickListener
            val currentFile = files.getOrNull(activeFileIndex) ?: return@OnItemClickListener
            val text = binding.editCode.text?.toString() ?: return@OnItemClickListener
            val cursor = binding.editCode.selectionStart.coerceIn(0, text.length)
            val beforeCursor = text.substring(0, cursor)

            val syntaxCtx = highlighter.contextAt(text, cursor)
            val typedLen = if (syntaxCtx?.lang == Lang.PHP) {
                PhpSuggestions.typedLength(beforeCursor)
            } else {
                computeTypedLength(beforeCursor, effectiveType(syntaxCtx, currentFile.type))
            }
            val replaceFrom = cursor - typedLen

            val rawInsertion = selected.insertion
            val caretMarker = IntelliSense.CARET
            val caretIdx = rawInsertion.indexOf(caretMarker)
            val insertion = if (caretIdx >= 0) rawInsertion.replace(caretMarker, "") else rawInsertion
            val finalCaret = if (caretIdx >= 0) replaceFrom + caretIdx else replaceFrom + insertion.length

            pushUndo(currentFile.id, text)   // aceitar uma sugestão é um passo próprio de "desfazer"
            lastEditAt = 0L
            isInternalTextChange = true
            try {
                binding.editCode.text?.replace(replaceFrom, cursor, insertion)
                binding.editCode.setSelection(finalCaret.coerceAtMost(binding.editCode.text?.length ?: 0))
            } catch (t: Throwable) {
                logError("onItemClick.replace", t)
            } finally {
                isInternalTextChange = false
            }

            files[activeFileIndex].content = binding.editCode.text.toString()
            applySyntaxHighlighting()
            scheduleAutoRun()
            scheduleAutoSave()
        }

        // Tab key → try to expand Emmet abbreviation in HTML files.
        binding.editCode.setOnKeyListener { _, keyCode, event ->
            if (loadingFileId == null && event.action == KeyEvent.ACTION_DOWN && keyCode == KeyEvent.KEYCODE_TAB) {
                val file = files.getOrNull(activeFileIndex)
                val editable = binding.editCode.text
                val syntaxCtx = if (editable != null) highlighter.contextAt(editable, binding.editCode.selectionStart) else null
                val type = if (file != null) effectiveType(syntaxCtx, file.type) else null
                if (type == FileType.HTML && syntaxCtx?.region != Region.COMMENT && tryExpandEmmet()) {
                    return@setOnKeyListener true
                }
            }
            false
        }


        // Regista TODA a alteração de texto (incluindo as internas): o realce incremental
        // precisa de saber exactamente o que mudou. Tem de ficar registado antes do watcher abaixo.
        binding.editCode.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {
                highlighter.noteEdit(start, before, count)
            }
            override fun afterTextChanged(s: Editable?) {}
        })
        binding.editCode.onScrolled = { scheduleHighlight(60L) }

        binding.editCode.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {
                if (isInternalTextChange || loadingFileId != null) return
                // Nova "entrada" de histórico só após uma pausa (ou ao mudar de ficheiro):
                // assim desfazer reverte um bloco de escrita, não uma tecla, e não se
                // guarda uma cópia do ficheiro inteiro a cada tecla.
                val now = SystemClock.uptimeMillis()
                val fileId = files.getOrNull(activeFileIndex)?.id
                startsNewUndoGroup = fileId != lastEditFileId ||
                    now - lastEditAt > UNDO_GROUP_MS ||
                    undoStack.isEmpty()
                if (startsNewUndoGroup) undoBeforeText = s?.toString() ?: ""
            }
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {
                if (isInternalTextChange || loadingFileId != null) return
                val text = s?.toString() ?: return
                val cursor = (start + count).coerceIn(0, text.length)
                if (cursor <= 0) return

                val file = files.getOrNull(activeFileIndex) ?: return
                val syntaxCtx = highlighter.contextAt(text, cursor)
                val fileType = effectiveType(syntaxCtx, file.type)
                val lastChar = text[cursor - 1]

                // Auto-close: only on single-char insert (not paste/delete)
                if (before == 0 && count == 1) {
                    tryAutoClose(lastChar, cursor, fileType)
                }

                // Sugestões só quando há uma breve pausa: não atrasam cada tecla
                scheduleSuggestions()
            }
            override fun afterTextChanged(s: Editable?) {
                if (isInternalTextChange || loadingFileId != null) return
                hasUnsavedChanges = true
                val text = s?.toString() ?: ""
                val currentFile = files.getOrNull(activeFileIndex) ?: return
                if (startsNewUndoGroup) {
                    pushUndo(currentFile.id, undoBeforeText)
                    startsNewUndoGroup = false
                } else if (redoStack.isNotEmpty()) {
                    redoStack.clear()
                    updateUndoRedoState()
                }
                lastEditAt = SystemClock.uptimeMillis()
                lastEditFileId = currentFile.id
                currentFile.content = text
                scheduleHighlight()
                scheduleAutoRun()
                scheduleAutoSave()
            }
        })
        applySuggestionMode() // o limiar acima é reposto a 1: reaplica a regra do modo actual
        loadActiveFileInEditor()
    }

    private val suggestionsRunnable = Runnable { runSuggestions() }

    private fun scheduleSuggestions() {
        val editor = _binding?.editCode ?: return
        editor.removeCallbacks(suggestionsRunnable)
        editor.postDelayed(suggestionsRunnable, SUGGESTIONS_DELAY_MS)
    }

    private fun runSuggestions() {
        val editor = _binding?.editCode ?: return
        if (loadingFileId != null) return
        val file = files.getOrNull(activeFileIndex) ?: return
        val text = editor.text?.toString() ?: return
        val cursor = editor.selectionStart.coerceIn(0, text.length)
        if (cursor <= 0) return
        val syntaxCtx = highlighter.contextAt(text, cursor)
        val fileType = effectiveType(syntaxCtx, file.type)
        // Só o CSS precisa de todo o texto anterior (contar chavetas); o resto usa o que está perto
        val from = if (fileType == FileType.CSS) 0 else maxOf(0, cursor - CONTEXT_CHARS)
        refreshContextualSuggestions(text.substring(from, cursor), fileType, text[cursor - 1], text, syntaxCtx)
    }

    /**
     * Computes how many characters before the cursor belong to the "currently
     * typed token" that should be replaced when a suggestion is accepted.
     */
    private fun computeTypedLength(beforeCursor: String, fileType: FileType): Int {
        return when (fileType) {
            FileType.HTML -> {
                val ctx = IntelliSense.detectHtmlContext(beforeCursor)
                when (ctx.ctx) {
                    IntelliSense.HtmlCtx.TAG_NAME -> ctx.typed.length + 1 // +1 for the '<'
                    IntelliSense.HtmlCtx.ATTR_NAME -> ctx.typed.length
                    IntelliSense.HtmlCtx.ATTR_VALUE -> ctx.typed.length
                    IntelliSense.HtmlCtx.TEXT -> ctx.typed.length
                }
            }
            FileType.CSS -> {
                val (cssCtx, _) = IntelliSense.detectCssContext(beforeCursor)
                when (cssCtx) {
                    IntelliSense.CssCtx.SELECTOR ->
                        beforeCursor.takeLastWhile { !it.isWhitespace() && it !in "{},;" }.length
                    IntelliSense.CssCtx.PROPERTY ->
                        beforeCursor.takeLastWhile { it.isLetterOrDigit() || it == '-' }.length
                    IntelliSense.CssCtx.VALUE ->
                        beforeCursor.takeLastWhile { it.isLetterOrDigit() || it == '-' || it == '#' || it == '.' }.length
                }
            }
            FileType.JS -> {
                val member = IntelliSense.detectJsMember(beforeCursor)
                if (member != null) member.second.length
                else beforeCursor.takeLastWhile { it.isLetterOrDigit() || it == '_' || it == '$' }.length
            }
            FileType.TEXT -> 0
        }
    }

    /**
     * Recomputes the suggestion list for the current cursor context and shows
     * the dropdown if there's anything relevant.
     */
    private fun refreshContextualSuggestions(
        beforeCursor: String,
        fileType: FileType,
        lastChar: Char,
        currentText: String,
        syntaxCtx: SyntaxContext? = null
    ) {
        if (suppressAutocomplete) return
        // Sem sugestões dentro de comentários e strings (JS/CSS/PHP/JSON)
        if (syntaxCtx != null && syntaxCtx.region != Region.CODE) {
            try { binding.editCode.dismissDropDown() } catch (_: Exception) {}
            return
        }
        val isPhp = syntaxCtx != null && syntaxCtx.lang == Lang.PHP
        val items: List<SuggestionItem> = try {
            if (isPhp) {
                PhpSuggestions.suggest(beforeCursor, currentText)
            } else when (fileType) {
                FileType.HTML -> IntelliSense.suggestForHtml(beforeCursor)
                FileType.CSS -> IntelliSense.suggestForCss(
                    beforeCursor = beforeCursor,
                    htmlSources = files.filter { it.type == FileType.HTML }.map { it.content },
                    existingCss = files.mapIndexed { index, file ->
                        if (index == activeFileIndex) currentText else file.content
                    }.filterIndexed { index, _ -> files[index].type == FileType.CSS }
                )
                FileType.JS -> IntelliSense.suggestForJs(beforeCursor)
                FileType.TEXT -> emptyList<SuggestionItem>()
            }
        } catch (t: Throwable) {
            logError("refreshContextualSuggestions", t)
            return
        }

        if (items.isEmpty()) {
            try { binding.editCode.dismissDropDown() } catch (_: Exception) {}
            return
        }

        // Decide whether to actually pop the dropdown. Avoid popping for plain text
        // or whitespace where there's nothing useful to filter against.
        val shouldShow = if (isPhp) {
            lastChar.isLetterOrDigit() || lastChar == '_' || lastChar == '$'
        } else when (fileType) {
            FileType.HTML -> {
                val ctx = IntelliSense.detectHtmlContext(beforeCursor)
                ctx.ctx != IntelliSense.HtmlCtx.TEXT &&
                    (lastChar == '<' || lastChar == ' ' || lastChar == '"' || lastChar == '\'' ||
                        lastChar == '=' || lastChar.isLetterOrDigit() || lastChar == '-')
            }
                FileType.CSS -> {
                    val cssContext = IntelliSense.detectCssContext(beforeCursor).first
                    when (cssContext) {
                        IntelliSense.CssCtx.SELECTOR -> lastChar == '#' || lastChar == '.' ||
                            lastChar == ':' || lastChar == '*' || lastChar == '>' || lastChar == '+' ||
                            lastChar == '~' || lastChar == '[' || lastChar == ']' || lastChar.isLetterOrDigit() ||
                            lastChar == '-' || lastChar == ' ' || lastChar == '\n' || lastChar == '}'
                        IntelliSense.CssCtx.PROPERTY -> lastChar == ':' || lastChar == ';' || lastChar == '{' ||
                            lastChar == '\n' || lastChar.isLetterOrDigit() || lastChar == '-' || lastChar == ' '
                        IntelliSense.CssCtx.VALUE -> lastChar == ':' || lastChar == ';' || lastChar == '{' ||
                            lastChar == '\n' || lastChar.isLetterOrDigit() || lastChar == '-' || lastChar == ' '
                    }
                }
            FileType.JS -> lastChar == '.' || lastChar.isLetterOrDigit() || lastChar == '_' || lastChar == '$'
            FileType.TEXT -> false
        }
        if (!shouldShow) {
            try { binding.editCode.dismissDropDown() } catch (_: Exception) {}
            return
        }

        suggestionAdapter.setItems(items)
        binding.editCode.refilter()
        safeShowSuggestions()
    }

    /**
     * Auto-close brackets, quotes and HTML tags when user types a single char.
     * Inserts the closing pair AFTER the cursor and keeps cursor where it is.
     */
    private fun tryAutoClose(typed: Char, cursorPos: Int, fileType: FileType) {
        try {
            val editable = binding.editCode.text ?: return
            val text = editable.toString()
            val nextChar = if (cursorPos < text.length) text[cursorPos] else ' '

            val pairs = mapOf('(' to ')', '[' to ']', '{' to '}', '"' to '"', '\'' to '\'')

            pairs[typed]?.let { close ->
                if (typed == '"' || typed == '\'') {
                    val prev = if (cursorPos - 2 >= 0) text[cursorPos - 2] else ' '
                    if (prev.isLetterOrDigit()) return
                    if (nextChar == typed) return
                }
                if (nextChar.isLetterOrDigit()) return
                insertAtCursor(close.toString(), cursorPos)
                return
            }

            // HTML tag auto-close on '>'
            if (fileType == FileType.HTML && typed == '>') {
                val openIdx = text.lastIndexOf('<', cursorPos - 2)
                if (openIdx < 0) return
                // Ensure no '>' between openIdx and cursor (already-closed tag)
                if (text.substring(openIdx + 1, cursorPos - 1).contains('>')) return
                val inner = text.substring(openIdx + 1, cursorPos - 1)
                if (inner.isEmpty()) return
                if (inner.startsWith("/") || inner.startsWith("!") || inner.startsWith("?")) return
                if (inner.endsWith("/")) return
                val tagMatch = Regex("^([a-zA-Z][a-zA-Z0-9-]*)").find(inner) ?: return
                val tag = tagMatch.value
                val voidTags = setOf(
                    "area", "base", "br", "col", "embed", "hr", "img", "input",
                    "link", "meta", "param", "source", "track", "wbr"
                )
                if (tag.lowercase() in voidTags) return
                insertAtCursor("</$tag>", cursorPos)
            }
        } catch (t: Throwable) {
            logError("tryAutoClose", t)
        }
    }

    private fun insertAtCursor(insertion: String, cursorPos: Int) {
        val editable = binding.editCode.text ?: return
        isInternalTextChange = true
        try {
            editable.insert(cursorPos, insertion)
            binding.editCode.setSelection(cursorPos)
        } catch (t: Throwable) {
            logError("insertAtCursor", t)
        } finally {
            isInternalTextChange = false
        }
    }

    /**
     * Try to expand the Emmet abbreviation immediately before the cursor.
     * Returns true if expansion happened (Tab key should be consumed).
     */
    private fun tryExpandEmmet(): Boolean {
        return try {
            val text = binding.editCode.text?.toString() ?: return false
            val cursor = binding.editCode.selectionStart.coerceIn(0, text.length)
            if (cursor <= 0) return false
            val before = text.substring(0, cursor)
            // Token = run of non-whitespace, no '<' or '>' before the cursor.
            val token = before.takeLastWhile { !it.isWhitespace() && it != '<' && it != '>' }
            if (token.isBlank()) return false
            val expanded = Emmet.expand(token) ?: return false

            // Preserve indent of current line for multi-line output.
            val lineStart = before.lastIndexOf('\n') + 1
            val baseIndent = text.substring(lineStart, cursor - token.length)
                .takeWhile { it == ' ' || it == '\t' }
            val finalText = expanded.lineSequence()
                .mapIndexed { i, l -> if (i == 0) l else baseIndent + l }
                .joinToString("\n")

            try { binding.editCode.dismissDropDown() } catch (_: Exception) {}
            isInternalTextChange = true
            try {
                binding.editCode.text?.replace(cursor - token.length, cursor, finalText)
                val newPos = (cursor - token.length + finalText.length)
                    .coerceAtMost(binding.editCode.text?.length ?: 0)
                binding.editCode.setSelection(newPos)
            } finally {
                isInternalTextChange = false
            }
            files[activeFileIndex].content = binding.editCode.text.toString()
            applySyntaxHighlighting()
            scheduleAutoRun()
            scheduleAutoSave()
            true
        } catch (t: Throwable) {
            logError("tryExpandEmmet", t)
            false
        }
    }

    private fun updateAutocompleteAdapter() {
        // Single dynamic adapter — items are swapped per cursor context.
        if (::suggestionAdapter.isInitialized) {

            binding.editCode.setAdapter(suggestionAdapter)
        }
    }

    private fun scheduleHighlight(delayMs: Long = 150L) {
        val b = _binding ?: return
        highlightRunnable?.let { b.editCode.removeCallbacks(it) }
        val runnable = Runnable { applySyntaxHighlighting() }
        highlightRunnable = runnable
        b.editCode.postDelayed(runnable, delayMs)
    }

    /**
     * Aplica o realce à zona visível. O estado dos lexers é incremental (ver EditorHighlighter),
     * por isso não há limite de tamanho do ficheiro.
     */
    private fun applySyntaxHighlighting(retry: Boolean = true) {
        val b = _binding ?: return
        val editable = b.editCode.text ?: return
        if (files.getOrNull(activeFileIndex) == null) {
            logDebug("applySyntaxHighlighting aborted: invalid activeFileIndex=$activeFileIndex, files=${files.size}")
            return
        }
        val visible = b.editCode.visibleOffsets()
        val from = visible?.first ?: 0
        val to = visible?.second ?: minOf(editable.length, 6000)
        isInternalTextChange = true
        // SEM beginBatchEdit/endBatchEdit: ao terminar, o TextView faz updateAfterEdit() -> registerForPreDraw()
        // -> bringPointIntoView(cursor), e o scroll saltava de volta para o cursor logo após o utilizador
        // navegar (era este o "volta para onde estava o marcador"). Mudar só spans de cor fora de um
        // batch apenas invalida o desenho.
        try {
            highlighter.highlight(editable, from, to)
        } catch (t: Throwable) {
            logError("applySyntaxHighlighting", t)
        } finally {
            isInternalTextChange = false
        }
        // O layout ainda pode não existir (acabou de carregar o ficheiro): tenta uma vez mais
        if (visible == null && retry) b.editCode.post { applySyntaxHighlighting(retry = false) }
    }

    /** Tipo "efectivo" no cursor: dentro de <script> é JS, dentro de <style> é CSS, etc. */
    private fun effectiveType(ctx: SyntaxContext?, fallback: FileType): FileType {
        if (ctx == null) return fallback
        return when (ctx.lang) {
            Lang.HTML -> FileType.HTML
            Lang.CSS -> FileType.CSS
            Lang.JS -> FileType.JS
            Lang.PHP, Lang.JSON, Lang.PLAIN -> FileType.TEXT
        }
    }

    // region — Tema do editor

    private fun setupThemePicker() {
        editorTheme = EditorThemes.byId(
            requireContext().getSharedPreferences(SettingsFragment.PREFS, Context.MODE_PRIVATE)
                .getString(KEY_EDITOR_THEME, null)
        )
        applyEditorTheme()
        binding.navBtnTheme.setOnClickListener { showThemeDialog() }
    }

    private fun applyEditorTheme() {
        val b = _binding ?: return
        highlighter.setTheme(editorTheme)
        b.editCode.applyTheme(editorTheme)
        b.editorContainer.setBackgroundColor(editorTheme.background)
        b.tvThemeName.text = editorTheme.name
        scheduleHighlight(0L)
    }

    private fun showThemeDialog() {
        val themes = EditorThemes.ALL
        val names = themes.map { it.name }.toTypedArray()
        val current = themes.indexOfFirst { it.id == editorTheme.id }.coerceAtLeast(0)
        AppDialog.builder(requireContext())
            .setTitle(tr("Tema do editor", "Editor theme"))
            .setSingleChoiceItems(names, current) { dialog, which ->
                editorTheme = themes[which]
                requireContext().getSharedPreferences(SettingsFragment.PREFS, Context.MODE_PRIVATE)
                    .edit().putString(KEY_EDITOR_THEME, editorTheme.id).apply()
                applyEditorTheme()
                dialog.dismiss()
            }
            .setNegativeButton(tr("Cancelar", "Cancel"), null)
            .show()
    }

    // endregion

    private fun safeShowSuggestions() {
        if (suppressAutocomplete || !isAdded || _binding == null) {
            logDebug("safeShowSuggestions skipped: suppress=$suppressAutocomplete, isAdded=$isAdded, binding=${_binding != null}")
            return
        }
        binding.editCode.post {
            if (
                suppressAutocomplete ||
                !isAdded ||
                view == null ||
                !binding.editCode.isAttachedToWindow ||
                !binding.editCode.hasWindowFocus() ||
                binding.editCode.adapter == null ||
                binding.editCode.windowToken == null ||
                binding.editCode.text == null ||
                !binding.editCode.enoughToFilter() ||
                binding.editCode.isPopupShowing
            ) {
                logDebug(
                    "safeShowSuggestions aborted: attached=${binding.editCode.isAttachedToWindow}, focus=${binding.editCode.hasWindowFocus()}, " +
                        "adapter=${binding.editCode.adapter != null}, windowToken=${binding.editCode.windowToken != null}, " +
                        "enoughToFilter=${binding.editCode.enoughToFilter()}, popup=${binding.editCode.isPopupShowing}"
                )
                return@post
            }

            try {
                logDebug("safeShowSuggestions: showDropDown")
                binding.editCode.showDropDown()
            } catch (e: Exception) {
                logError("safeShowSuggestions.showDropDown", e)
            }
        }
    }

    private fun loadActiveFileInEditor() {
        cancelChunkedLoad()
        var candidate = files.getOrNull(activeFileIndex)
        if (candidate != null) {
            candidate.content // lê do disco, se ainda não foi lido
            if (candidate.loadFailed) {
                toastError(tr("Não foi possível ler «${candidate.baseName}» como texto", "Could not read «${candidate.baseName}» as text"))
                openFileIds.remove(candidate.id)
                activeFileIndex = -1
                candidate = null
                refreshTabs()
            }
        }
        val currentFile = candidate
        if (currentFile == null) {
            showNoFile()
            return
        }
        applyWorkspaceLayout()
        logDebug("loadActiveFileInEditor: file=${currentFile.name}, type=${currentFile.type}, length=${currentFile.content.length}")
        updateHeader()
        binding.editCode.removeCallbacks(suggestionsRunnable)
        highlighter.setLanguageFor(currentFile.name)
        binding.editCode.foldMode = FoldMode.forPath(currentFile.name) // code folding conforme a extensão
        suppressAutocomplete = true
        isInternalTextChange = true
        try {
            binding.editCode.dismissDropDown()
            binding.editCode.setAdapter(null)
            val content = currentFile.content
            if (content.length <= LARGE_FILE_CHARS) {
                binding.editCode.setText(content, false)
                binding.editCode.setSelection(0) // abre sempre na primeira linha
            } else {
                loadInChunks(currentFile.id, content)
            }
        } catch (t: Throwable) {
            logError("loadActiveFileInEditor.setText(${currentFile.name})", t)
            throw t
        } finally {
            isInternalTextChange = false
        }
        // Apply syntax highlighting after loading and only then restore autocomplete
        binding.editCode.post {
            if (_binding == null) {
                logDebug("loadActiveFileInEditor.post ignored: binding null")
                return@post
            }
            try {
                binding.editCode.scrollTo(0, 0)
                updateAutocompleteAdapter()
                applySyntaxHighlighting()
            } catch (t: Throwable) {
                logError("loadActiveFileInEditor.post(${currentFile.name})", t)
                throw t
            } finally {
                suppressAutocomplete = false
            }
            if (previewStale) refreshPreview()
            if (currentFile.type == FileType.CSS && loadingFileId == null) {
                val text = binding.editCode.text?.toString().orEmpty()
                val cursor = binding.editCode.selectionStart.coerceIn(0, text.length)
                val beforeCursor = text.substring(0, cursor)
                if (IntelliSense.detectCssContext(beforeCursor).first == IntelliSense.CssCtx.SELECTOR) {
                    refreshContextualSuggestions(
                        beforeCursor = beforeCursor,
                        fileType = FileType.CSS,
                        lastChar = beforeCursor.lastOrNull() ?: '\n',
                        currentText = text
                    )
                }
            }
        }
        updateUndoRedoState()
    }

    private fun showNoFile() {
        val editor = binding.editCode
        editor.removeCallbacks(suggestionsRunnable)
        autoRunRunnable?.let { editor.removeCallbacks(it) }
        isInternalTextChange = true
        try {
            editor.dismissDropDown()
            editor.setText("", false)
        } finally {
            isInternalTextChange = false
        }
        hideKeyboard()
        updateHeader()
        updateUndoRedoState()
        applyWorkspaceLayout()
    }

    /**
     * Ficheiros grandes: mostra logo o início e acrescenta o resto bloco a bloco, sem prender
     * a app. Até terminar pode-se ler e deslizar, mas não editar (o texto está incompleto).
     */
    private fun loadInChunks(fileId: String, content: String) {
        val editor = binding.editCode
        var position = chunkEnd(content, 0, FIRST_CHUNK_CHARS)
        editor.setText(content.substring(0, position), false)
        editor.setSelection(0)
        loadingFileId = fileId
        // Rejeita qualquer alteração enquanto o texto não está completo
        var appending = false
        editor.filters = arrayOf(android.text.InputFilter { _, _, _, dest, from, to ->
            if (appending) null else dest.subSequence(from, to)
        })
        val step = object : Runnable {
            override fun run() {
                val b = _binding ?: return
                val end = chunkEnd(content, position, CHUNK_CHARS)
                appending = true
                isInternalTextChange = true
                try {
                    b.editCode.text?.append(content, position, end)
                } finally {
                    isInternalTextChange = false
                    appending = false
                }
                position = end
                if (position < content.length) {
                    b.tvStatusSaved.text = "A carregar ${position * 100L / content.length}%"
                    b.editCode.postDelayed(this, 16L)
                } else {
                    cancelChunkedLoad()
                    scheduleHighlight(0L)
                }
            }
        }
        chunkRunnable = step
        editor.postDelayed(step, 50L)
    }

    /** Fim do bloco: de preferência numa quebra de linha e nunca a meio de um carácter. */
    private fun chunkEnd(text: String, start: Int, size: Int): Int {
        if (text.length - start <= size) return text.length
        val newline = text.lastIndexOf('\n', start + size)
        if (newline > start) return newline + 1
        val end = start + size
        return if (Character.isHighSurrogate(text[end - 1])) end - 1 else end
    }

    private fun cancelChunkedLoad() {
        val b = _binding
        chunkRunnable?.let { b?.editCode?.removeCallbacks(it) }
        chunkRunnable = null
        if (loadingFileId != null) {
            loadingFileId = null
            b?.editCode?.filters = emptyArray<android.text.InputFilter>()
            updateSavedIndicator()
        }
    }

    private fun saveCurrentFile() {
        if (loadingFileId != null) return // o editor ainda só tem parte do texto
        val file = files.getOrNull(activeFileIndex) ?: return
        file.content = binding.editCode.text.toString()
    }

    private fun scheduleAutoRun() {
        if (!autoRun) return
        autoRunRunnable?.let { binding.editCode.removeCallbacks(it) }
        autoRunRunnable = Runnable { refreshPreview() }
        // Ficheiros grandes: espera por uma pausa maior antes de recarregar a pré-visualização
        val large = (binding.editCode.text?.length ?: 0) > LARGE_FILE_CHARS
        binding.editCode.postDelayed(autoRunRunnable!!, if (large) 2000L else 800L)
    }

    // endregion

    // region — Undo / Redo

    private fun clearUndoHistory() {
        undoStack.clear()
        redoStack.clear()
        undoChars = 0L
        lastEditAt = 0L
        lastEditFileId = null
    }

    /** Nova edição do utilizador: guarda o estado anterior e invalida o "refazer". */
    private fun pushUndo(fileId: String, contentBefore: String) {
        redoStack.clear()
        addUndo(UndoEntry(fileId, contentBefore))
        updateUndoRedoState()
    }

    private fun addUndo(entry: UndoEntry) {
        undoStack.add(entry)
        undoChars += entry.content.length
        // Limites: nº de passos e memória total (ficheiros grandes não podem crescer sem fim).
        while (undoStack.size > 1 && (undoStack.size > MAX_UNDO_ENTRIES || undoChars > MAX_UNDO_CHARS)) {
            undoChars -= undoStack.removeAt(0).content.length
        }
    }

    private fun performUndo() = stepHistory(undo = true)

    private fun performRedo() = stepHistory(undo = false)

    /**
     * Desfaz/refaz um passo. As entradas são por ficheiro: se o passo pertence a outro
     * ficheiro, esse ficheiro é aberto primeiro. Entradas de ficheiros que já não existem
     * são descartadas.
     */
    private fun stepHistory(undo: Boolean) {
        if (loadingFileId != null) return
        val from = if (undo) undoStack else redoStack
        while (from.isNotEmpty()) {
            val entry = from.removeAt(from.lastIndex)
            if (undo) undoChars -= entry.content.length
            val idx = files.indexOfFirst { it.id == entry.fileId }
            if (idx < 0) continue

            saveCurrentFile()
            val file = files[idx]
            val before = file.content

            // O estado actual passa para a pilha oposta
            if (undo) redoStack.add(UndoEntry(file.id, before)) else addUndo(UndoEntry(file.id, before))

            file.content = entry.content
            if (idx != activeFileIndex) {
                openFile(file) // abre o separador e carrega o conteúdo já restaurado
            } else {
                val cursor = entry.content.length - commonSuffixLength(before, entry.content)
                suppressAutocomplete = true
                isInternalTextChange = true
                try {
                    binding.editCode.dismissDropDown()
                    binding.editCode.setText(entry.content, false)
                    binding.editCode.setSelection(cursor.coerceIn(0, binding.editCode.text?.length ?: 0))
                } finally {
                    isInternalTextChange = false
                }
                binding.editCode.post { suppressAutocomplete = false }
                scheduleHighlight(0L)
            }
            hasUnsavedChanges = true
            lastEditAt = 0L // a próxima digitação abre um novo grupo
            scheduleAutoRun()
            scheduleAutoSave()
            break
        }
        updateUndoRedoState()
    }

    /** Tamanho do sufixo comum (sem sobrepor o prefixo comum): põe o cursor no fim da zona alterada. */
    private fun commonSuffixLength(a: String, b: String): Int {
        val max = minOf(a.length, b.length)
        var prefix = 0
        while (prefix < max && a[prefix] == b[prefix]) prefix++
        var suffix = 0
        while (suffix < max - prefix && a[a.length - 1 - suffix] == b[b.length - 1 - suffix]) suffix++
        return suffix
    }

    private fun updateUndoRedoState() {
        binding.btnToolbarUndo.isEnabled = undoStack.isNotEmpty()
        binding.btnToolbarRedo.isEnabled = redoStack.isNotEmpty()
        binding.btnToolbarUndo.alpha = if (undoStack.isNotEmpty()) 1f else 0.3f
        binding.btnToolbarRedo.alpha = if (redoStack.isNotEmpty()) 1f else 0.3f
    }

    // endregion

    // region — Toolbar Actions

    private fun setupToolbar() {
        binding.btnMenu.setOnClickListener {
            updateHeader()
            binding.drawerLayout.openDrawer(binding.navDrawer)
        }
        binding.btnRun.setOnClickListener { compilarApk() }
        binding.btnFullscreen.setOnClickListener {
            saveCurrentFile()
            // Ecrã inteiro: o conteúdo é servido pela sessão publicada (sem limite de tamanho do Intent)
            val target = previewTargetPath()
            if (target == null) {
                Toast.makeText(requireContext(), tr("Este projeto não tem nenhuma página HTML", "This project has no HTML page"), Toast.LENGTH_SHORT).show()
            } else {
                val session = publishPreviewSession()
                val intent = android.content.Intent(requireContext(), PreviewActivity::class.java)
                    .putExtra(PreviewActivity.EXTRA_URL, session.urlFor(target))
                startActivity(intent)
            }
        }

        binding.btnNewFile.setOnClickListener { showNewFileDialog() }
        binding.btnSave.setOnClickListener { saveProjectToStorageAction() }
        binding.btnCloseProject.setOnClickListener { closeProject() }

        // View toggle
        binding.btnViewEditor.setOnClickListener { showView("editor") }
        binding.btnViewPreview.setOnClickListener { showView("preview") }
        binding.btnViewSplit.setOnClickListener { showView("split") }

        setupSplitDivider()
        showView("split")
    }

    private fun setupEditorToolbar() {
        binding.btnToolbarUndo.setOnClickListener { performUndo() }
        binding.btnToolbarRedo.setOnClickListener { performRedo() }
        binding.btnToolbarCopy.setOnClickListener {
            val sel = binding.editCode.text?.substring(
                binding.editCode.selectionStart,
                binding.editCode.selectionEnd
            ) ?: ""
            if (sel.isNotEmpty()) {
                val clip = requireContext().getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                clip.setPrimaryClip(ClipData.newPlainText("code", sel))
                Toast.makeText(requireContext(), tr("Copiado!", "Copied!"), Toast.LENGTH_SHORT).show()
            }
        }
        binding.btnToolbarIndent.setOnClickListener { insertAtCursor("  ") }
        binding.btnToolbarOutdent.setOnClickListener {
            if (loadingFileId != null) return@setOnClickListener
            val text = binding.editCode.text?.toString() ?: return@setOnClickListener
            val cursor = binding.editCode.selectionStart
            val lineStart = text.lastIndexOf('\n', cursor - 1) + 1
            if (text.substring(lineStart).startsWith("  ")) {
                isInternalTextChange = true
                binding.editCode.text?.delete(lineStart, lineStart + 2)
                isInternalTextChange = false
                files[activeFileIndex].content = binding.editCode.text.toString()
                scheduleAutoRun()
                scheduleAutoSave()
            }
        }
        binding.btnToolbarTag.setOnClickListener { insertAtCursor("<>") }
        binding.btnToolbarBrace.setOnClickListener { insertAtCursor("{}") }
        binding.btnToolbarParen.setOnClickListener { insertAtCursor("()") }
        binding.btnToolbarQuote.setOnClickListener { insertAtCursor("\"\"") }
    }

    private fun insertAtCursor(text: String) {
        val start = binding.editCode.selectionStart
        binding.editCode.text?.insert(start, text)
        if (text.length == 2) {
            binding.editCode.setSelection(start + 1)
        }
    }

    private fun showView(mode: String) {
        binding.btnViewEditor.isSelected = mode == "editor"
        binding.btnViewPreview.isSelected = mode == "preview"
        binding.btnViewSplit.isSelected = mode == "split"
        viewMode = mode

        // Editor, preview, divisor e painel inferior numa só regra
        applyWorkspaceLayout()
    }

    // endregion

    // region — Sugestões e barra de símbolos conforme o modo/teclado

    private fun isSplitSuggestionsEnabled(): Boolean {
        val settings = requireContext().getSharedPreferences(SettingsFragment.PREFS, Context.MODE_PRIVATE)
        return settings.getBoolean(SettingsFragment.KEY_SPLIT_SUGGESTIONS, true)
    }

    /**
     * No modo Dividido o editor fica por baixo do preview. Para as sugestões não cobrirem o
     * preview, o popup abre ancorado ao divisor (por cima do editor) com altura limitada ao
     * editor. Nas Definições pode desligar-se por completo (limiar impossível = nunca abre).
     */
    private fun applySuggestionMode() {
        val b = _binding ?: return
        val split = viewMode == "split"
        b.editCode.setDropDownAnchor(if (split) R.id.split_divider else View.NO_ID)
        if (!split) b.editCode.dropDownHeight = ViewGroup.LayoutParams.WRAP_CONTENT
        val enabled = !split || isSplitSuggestionsEnabled()
        b.editCode.threshold = if (enabled) 1 else Int.MAX_VALUE
        if (!enabled) {
            try { b.editCode.dismissDropDown() } catch (_: Exception) {}
        }
    }

    /** A barra de símbolos só aparece enquanto o teclado está aberto. */
    private fun setupKeyboardAwareToolbar() {
        val root = binding.root
        val listener = ViewTreeObserver.OnGlobalLayoutListener {
            val b = _binding ?: return@OnGlobalLayoutListener
            val frame = Rect()
            b.root.getWindowVisibleDisplayFrame(frame)
            val screenHeight = b.root.rootView.height
            val hidden = screenHeight - frame.bottom
            val visible = hidden > screenHeight * 0.15f
            if (visible != keyboardVisible) {
                keyboardVisible = visible
                updateSymbolBarVisibility()
            }
        }
        keyboardLayoutListener = listener
        root.viewTreeObserver.addOnGlobalLayoutListener(listener)
        updateSymbolBarVisibility()
    }

    private fun updateSymbolBarVisibility() {
        val b = _binding ?: return
        b.symbolBarContainer.visibility = if (keyboardVisible) View.VISIBLE else View.GONE
    }

    // endregion

    // region — Divisor arrastável (modo Dividido)

    /** Fracção da altura da área de trabalho ocupada pela pré-visualização (em cima). */
    private var splitPreviewRatio = 0.45f

    /** Aplica [splitPreviewRatio] como pesos: pré-visualização em cima, editor em baixo. */
    private fun applySplitRatio() {
        val b = _binding ?: return
        val previewLp = b.previewContainer.layoutParams as LinearLayout.LayoutParams
        val editorLp = b.editorContainer.layoutParams as LinearLayout.LayoutParams
        previewLp.weight = splitPreviewRatio
        editorLp.weight = 1f - splitPreviewRatio
        b.previewContainer.layoutParams = previewLp
        b.editorContainer.layoutParams = editorLp
    }

    @SuppressLint("ClickableViewAccessibility")
    private fun setupSplitDivider() {
        val ctx = requireContext()
        val density = resources.displayMetrics.density
        val minPreviewPx = 96 * density   // cabeçalho + algum preview + consola recolhida
        val minEditorPx = 160 * density   // algumas linhas de código + barra de símbolos
        val idleTint = ColorStateList.valueOf(ContextCompat.getColor(ctx, R.color.text_muted))
        val activeTint = ColorStateList.valueOf(ContextCompat.getColor(ctx, R.color.primary))
        val divider = binding.splitDivider
        val handle = divider.getChildAt(1) // a "pílula" central

        // Em modo Dividido o popup de sugestões não pode passar de metade do editor
        binding.editCode.addOnLayoutChangeListener { v, _, top, _, bottom, _, _, _, _ ->
            if (viewMode == "split") {
                val max = ((bottom - top) * 0.5f).toInt().coerceAtLeast((120 * density).toInt())
                (v as? android.widget.AutoCompleteTextView)?.dropDownHeight = max
            }
        }

        divider.setOnTouchListener { v, event ->
            val b = _binding ?: return@setOnTouchListener false
            when (event.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    // Impede que o pai (ou um scroll) rouba o gesto enquanto se arrasta
                    v.parent?.requestDisallowInterceptTouchEvent(true)
                    handle.backgroundTintList = activeTint
                    true
                }
                MotionEvent.ACTION_MOVE -> {
                    val root = b.splitRoot
                    val panelPx = if (b.bottomPanel.visibility == View.VISIBLE) b.bottomPanel.height else 0
                    val available = (root.height - v.height - panelPx).toFloat()
                    if (available > 0f) {
                        val rootTop = IntArray(2).also { root.getLocationOnScreen(it) }[1]
                        // Altura que a pré-visualização passa a ter (dedo = centro do divisor)
                        val previewPx = event.rawY - rootTop - v.height / 2f
                        var lo = minPreviewPx / available
                        var hi = 1f - minEditorPx / available
                        if (lo >= hi) { lo = 0.25f; hi = 0.75f } // ecrã muito pequeno
                        splitPreviewRatio = (previewPx / available).coerceIn(lo, hi)
                        applySplitRatio()
                    }
                    true
                }
                MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                    v.parent?.requestDisallowInterceptTouchEvent(false)
                    handle.backgroundTintList = idleTint
                    if (event.actionMasked == MotionEvent.ACTION_UP) v.performClick()
                    true
                }
                else -> false
            }
        }
    }

    // endregion

    // region — Editor v2: cabeçalho, barra de estado, símbolos e REPL

    /** Actualiza nome do projecto, ficheiro activo, linguagem e cartão da gaveta. */
    private fun updateHeader() {
        val b = _binding ?: return
        val file = files.getOrNull(activeFileIndex)
        val projectLabel = currentProjectName ?: templateName?.let { "Template: $it" } ?: tr("Projeto sem nome", "Untitled project")
        b.tvProjectName.text = projectLabel
        b.tvActiveFile.text = file?.name.orEmpty()
        b.tvActiveFile.visibility = if (file == null) View.GONE else View.VISIBLE
        b.tvStatusLang.text = file?.languageLabel.orEmpty()
        b.tvDrawerProjectName.text = projectLabel
        val count = if (files.size == 1) "1 ficheiro" else "${files.size} ficheiros"
        val kinds = files.map { it.languageLabel }.distinct().joinToString(", ")
        updateSavedIndicator()
        b.tvDrawerProjectMeta.text = if (kinds.isEmpty()) count else "$count · $kinds"
    }

    private fun updateSavedIndicator() {
        val b = _binding ?: return
        val ctx = context ?: return
        if (files.getOrNull(activeFileIndex) == null) {
            b.tvStatusSaved.text = "● Pronto"
            b.tvStatusSaved.setTextColor(ContextCompat.getColor(ctx, R.color.primary))
        } else if (hasUnsavedChanges) {
            b.tvStatusSaved.text = tr("● Por guardar", "● Unsaved")
            b.tvStatusSaved.setTextColor(ContextCompat.getColor(ctx, R.color.console_warn))
        } else {
            b.tvStatusSaved.text = tr("Sem alterações", "No changes")
            b.tvStatusSaved.setTextColor(ContextCompat.getColor(ctx, R.color.text_muted))
        }
    }

    private fun setupStatusBar() {
        binding.editCode.onCursorChanged = { line, col ->
            _binding?.tvStatusCursor?.text = "Lin $line, Col $col"
        }
        // Posição inicial (a selecção já foi definida antes de o callback existir)
        binding.editCode.post {
            val b = _binding ?: return@post
            val (line, col) = b.editCode.cursorPosition()
            b.tvStatusCursor.text = "Lin $line, Col $col"
        }
        updateSavedIndicator()
    }

    /** Liga todos os botões da barra de símbolos que tenham android:tag. */
    private fun setupSymbolKeys() {
        val bar = binding.symbolBar
        for (i in 0 until bar.childCount) {
            val child = bar.getChildAt(i)
            val symbol = child.tag as? String ?: continue
            child.setOnClickListener { insertSymbol(symbol) }
        }
    }

    private fun insertSymbol(raw: String) {
        val editor = binding.editCode
        val editable = editor.text ?: return
        val start = editor.selectionStart.coerceAtLeast(0)
        val end = editor.selectionEnd.coerceAtLeast(start)
        val text = if (raw == "TAB") "  " else raw
        editable.replace(start, end, text)
        editor.setSelection((start + text.length).coerceAtMost(editable.length))
    }

    private fun setupConsoleRepl() {
        fun submit() {
            val code = binding.editConsoleInput.text?.toString()?.trim().orEmpty()
            if (code.isNotEmpty()) {
                binding.editConsoleInput.setText("")
                evaluateInPreview(code)
            }
        }
        binding.btnConsoleRun.setOnClickListener { submit() }
        binding.editConsoleInput.setOnEditorActionListener { _, actionId, event ->
            val isEnter = event != null &&
                event.keyCode == KeyEvent.KEYCODE_ENTER &&
                event.action == KeyEvent.ACTION_DOWN
            if (actionId == EditorInfo.IME_ACTION_SEND || isEnter) {
                submit()
                true
            } else {
                false
            }
        }
    }

    /**
     * Executa uma expressão no contexto global da página em pré-visualização.
     * Usa eval indirecto, por isso vê as variáveis let/const/function declaradas
     * ao nível global dos scripts do projecto.
     */
    private fun evaluateInPreview(code: String) {
        val capture = ConsoleCapture()
        capture.onConsoleMessage("info", "› $code")
        val errorTag = "@@ERR@@"
        val js = "(function(){try{var r=(0,eval)(" + JSONObject.quote(code) + ");" +
            "if(r===undefined)return 'undefined';" +
            "if(typeof r==='function')return String(r);" +
            "if(typeof r==='object'&&r!==null){try{return JSON.stringify(r,null,2)}catch(e){return String(r)}}" +
            "return String(r)}catch(e){return '" + errorTag + "'+(e&&e.message?e.message:String(e))}})()"
        binding.webviewPreview.evaluateJavascript(js) { raw ->
            val result = try {
                JSONTokener(raw ?: "null").nextValue()?.toString() ?: "null"
            } catch (_: Exception) {
                raw.orEmpty()
            }
            if (result.startsWith(errorTag)) {
                capture.onConsoleMessage("error", result.removePrefix(errorTag))
            } else {
                capture.onConsoleMessage("log", result)
            }
        }
    }

    // endregion

    // region — Pastas: separadores abertos, explorador e gravação segura

    /** Grava o projeto em disco sem nunca apagar o que a app não conhecia. */
    private fun persistToDisk(name: String): File {
        syncFromTerminal(blocking = true) // alterações do shell por fundir não podem ser sobrepostas
        val aberto = name == currentProjectName
        val known: Set<String> = if (aberto) knownOnDisk else emptySet<String>()
        val destino = currentProjectDir.takeIf { aberto } ?: ProjectManager.projectDir(name)
        val outcome = ProjectManager.saveProject(destino, files.toList(), folders.toSet(), assets.toSet(), known)
        knownOnDisk = outcome.knownOnDisk
        return outcome.dir
    }

    private fun stringSetToJson(set: Set<String>): String {
        val arr = JSONArray()
        for (item in set) arr.put(item)
        return arr.toString()
    }

    private fun readStringSet(key: String): Set<String> {
        val json = prefs.getString(key, null) ?: return emptySet()
        return try {
            val arr = JSONArray(json)
            val out = LinkedHashSet<String>()
            for (i in 0 until arr.length()) out.add(arr.getString(i))
            out
        } catch (e: Exception) {
            logError("readStringSet($key)", e)
            emptySet()
        }
    }

    private fun expandAncestors(path: String) {
        expandedFolders.addAll(ProjectPaths.ancestors(path))
    }

    /** Separadores = ficheiros abertos. Fechar um separador NÃO apaga o ficheiro. */
    private fun refreshTabs() {
        val active = files.getOrNull(activeFileIndex)
        openFileIds.retainAll(files.map { it.id }.toSet())
        if (active != null && active.id !in openFileIds) openFileIds.add(active.id)
        val openFiles = openFileIds.mapNotNull { id -> files.firstOrNull { it.id == id } }
        val tabIndex = openFiles.indexOfFirst { it.id == active?.id }.coerceAtLeast(0)
        fileTabAdapter.submitList(openFiles, tabIndex)
        refreshExplorer()
    }

    private fun openFile(file: ProjectFile) {
        val idx = files.indexOfFirst { it.id == file.id }
        if (idx < 0) return
        if (idx != activeFileIndex) saveCurrentFile()
        activeFileIndex = idx
        if (file.id !in openFileIds) openFileIds.add(file.id)
        expandAncestors(file.name)
        refreshTabs()
        loadActiveFileInEditor()
    }

    private fun closeTab(file: ProjectFile) {
        if (openFileIds.size <= 1) return
        val pos = openFileIds.indexOf(file.id)
        if (pos < 0) return
        saveCurrentFile()
        val wasActive = files.getOrNull(activeFileIndex)?.id == file.id
        openFileIds.removeAt(pos)
        if (wasActive) {
            val nextId = openFileIds.getOrNull((pos - 1).coerceAtLeast(0)) ?: openFileIds.first()
            activeFileIndex = files.indexOfFirst { it.id == nextId }.coerceAtLeast(0)
            refreshTabs()
            loadActiveFileInEditor()
        } else {
            refreshTabs()
        }
        scheduleAutoSave()
    }

    /** Depois de criar/renomear/mover/eliminar: o disco já não corresponde ao modelo. */
    private fun onStructureChanged() {
        clearUndoHistory()
        updateUndoRedoState()
        hasUnsavedChanges = true
        refreshTabs()
        scheduleAutoSave()
        scheduleAutoRun()
    }

    private fun setupExplorer() {
        binding.btnExplorerNewFile.setOnClickListener { showNewFileDialog() }
        binding.btnExplorerNewFolder.setOnClickListener { showNewFolderDialog() }
        refreshExplorer()
    }

    private fun refreshExplorer() {
        val b = _binding ?: return
        val ctx = context ?: return
        val container = b.explorerContainer
        container.removeAllViews()
        val inflater = LayoutInflater.from(ctx)
        val density = resources.displayMetrics.density
        val activeId = files.getOrNull(activeFileIndex)?.id
        val rows = ProjectTree.flatten(files, folders, assets, expandedFolders)

        for (node in rows) {
            val row = inflater.inflate(R.layout.item_tree_node, container, false)
            row.setPaddingRelative(((6 + node.depth * 14) * density).toInt(), 0, 0, 0)
            val chevron = row.findViewById<ImageView>(R.id.iv_tree_chevron)
            val icon = row.findViewById<ImageView>(R.id.iv_tree_icon)
            val name = row.findViewById<TextView>(R.id.tv_tree_name)
            val more = row.findViewById<View>(R.id.btn_tree_more)
            name.text = node.name

            val nodeFile = node.file
            if (node.isFolder) {
                val open = node.path in expandedFolders
                chevron.setImageResource(if (open) R.drawable.ic_chevron_down else R.drawable.ic_chevron_right)
                chevron.visibility = View.VISIBLE
                icon.setImageResource(R.drawable.ic_folder)
                icon.setColorFilter(ContextCompat.getColor(ctx, R.color.text_muted))
            } else {
                chevron.visibility = View.INVISIBLE
                icon.clearColorFilter()
                icon.setImageResource(FileIcons.forName(node.name))
            }

            val isActive = nodeFile != null && nodeFile.id == activeId
            if (isActive) {
                row.setBackgroundColor(ContextCompat.getColor(ctx, R.color.primary_soft))
                name.setTextColor(ContextCompat.getColor(ctx, R.color.primary))
            } else if (node.isAsset) {
                name.setTextColor(ContextCompat.getColor(ctx, R.color.text_dim))
            }

            row.setOnClickListener {
                if (node.isFolder) {
                    if (!expandedFolders.add(node.path)) expandedFolders.remove(node.path)
                    refreshExplorer()
                } else if (nodeFile != null) {
                    openFile(nodeFile)
                    _binding?.drawerLayout?.closeDrawers()
                } else {
                    Toast.makeText(
                        requireContext(),
                        tr("«${node.name}» não é editável aqui (imagem ou ficheiro binário)", "«${node.name}» cannot be edited here (image or binary file)"),
                        Toast.LENGTH_SHORT
                    ).show()
                }
            }
            more.setOnClickListener { showNodeMenu(it, node) }
            container.addView(row)
        }
    }

    private fun showNodeMenu(anchor: View, node: TreeNode) {
        val popup = PopupMenu(requireContext(), anchor)
        if (node.isFolder) {
            popup.menu.add(0, 1, 0, tr("Novo ficheiro aqui", "New file here"))
            popup.menu.add(0, 2, 1, tr("Nova pasta aqui", "New folder here"))
        }
        if (!node.isAsset) popup.menu.add(0, 3, 2, tr("Renomear / mover", "Rename / move"))
        popup.menu.add(0, 4, 3, tr("Eliminar", "Delete"))
        popup.setOnMenuItemClickListener { item ->
            when (item.itemId) {
                1 -> showNewFileDialog(node.path + "/")
                2 -> showNewFolderDialog(node.path + "/")
                3 -> showRenameDialog(node)
                4 -> confirmDelete(node)
            }
            true
        }
        popup.show()
    }

    private fun toastError(message: String?) {
        Toast.makeText(requireContext(), message ?: tr("Operação inválida", "Invalid operation"), Toast.LENGTH_LONG).show()
    }

    /** [prefix]: pasta onde criar (ex.: "css/"). Por omissão, a pasta do ficheiro activo. */
    private fun showNewFileDialog(prefix: String? = null) {
        val folderPrefix = prefix ?: run {
            val folder = files.getOrNull(activeFileIndex)?.folder.orEmpty()
            if (folder.isEmpty()) "" else "$folder/"
        }
        val suffix = ".html"
        val input = EditText(requireContext()).apply {
            hint = "pasta/nome.ext"
            setText(folderPrefix + "novo" + suffix)
            setSelection(folderPrefix.length, folderPrefix.length + "novo".length)
        }
        AppDialog.builder(requireContext())
            .setTitle(tr("Novo ficheiro", "New file"))
            .setMessage(tr("Use / para criar pastas (ex.: css/main.css). O tipo vem da extensão.", "Use / to create folders (e.g. css/main.css). The type comes from the extension."))
            .setView(AppDialog.wrapInput(input))
            .setPositiveButton(tr("Criar", "Create")) { _, _ ->
                saveCurrentFile()
                val result = ProjectOps.createFile(files, folders, assets, input.text.toString())
                val path = result.path
                if (!result.ok || path == null) {
                    toastError(result.error)
                    return@setPositiveButton
                }
                activeFileIndex = files.indexOfFirst { it.name == path }.coerceAtLeast(0)
                expandAncestors(path)
                onStructureChanged()
                loadActiveFileInEditor()
                _binding?.drawerLayout?.closeDrawers()
            }
            .setNegativeButton(tr("Cancelar", "Cancel"), null)
            .show()
    }

    private fun showNewFolderDialog(prefix: String = "") {
        val input = EditText(requireContext()).apply {
            hint = "pasta/subpasta"
            setText(prefix + "nova-pasta")
            setSelection(prefix.length, text.length)
        }
        AppDialog.builder(requireContext())
            .setTitle(tr("Nova pasta", "New folder"))
            .setView(AppDialog.wrapInput(input))
            .setPositiveButton(tr("Criar", "Create")) { _, _ ->
                val result = ProjectOps.createFolder(files, folders, assets, input.text.toString())
                val path = result.path
                if (!result.ok || path == null) {
                    toastError(result.error)
                    return@setPositiveButton
                }
                expandedFolders.addAll(ProjectPaths.ancestors(path))
                expandedFolders.add(path)
                hasUnsavedChanges = true
                refreshExplorer()
                scheduleAutoSave()
            }
            .setNegativeButton(tr("Cancelar", "Cancel"), null)
            .show()
    }

    private fun showRenameDialog(node: TreeNode) {
        val input = EditText(requireContext()).apply {
            hint = "novo/caminho/nome"
            setText(node.path)
            setSelection(node.path.length - node.name.length, node.path.length)
        }
        AppDialog.builder(requireContext())
            .setTitle(if (node.isFolder) tr("Renomear / mover pasta", "Rename / move folder") else tr("Renomear / mover ficheiro", "Rename / move file"))
            .setMessage(tr("Para mover, escreva o novo caminho (ex.: js/app.js).", "To move it, type the new path (e.g. js/app.js)."))
            .setView(AppDialog.wrapInput(input))
            .setPositiveButton(tr("Aplicar", "Apply")) { _, _ ->
                saveCurrentFile()
                val oldPath = node.path
                val result = ProjectOps.rename(files, folders, assets, oldPath, input.text.toString())
                val newPath = result.path
                if (!result.ok || newPath == null) {
                    toastError(result.error)
                    return@setPositiveButton
                }
                if (node.isFolder && newPath != oldPath) {
                    val prefix = "$oldPath/"
                    val remapped = expandedFolders.map {
                        when {
                            it == oldPath -> newPath
                            it.startsWith(prefix) -> newPath + "/" + it.removePrefix(prefix)
                            else -> it
                        }
                    }
                    expandedFolders.clear()
                    expandedFolders.addAll(remapped)
                    expandedFolders.addAll(ProjectPaths.ancestors(newPath))
                    expandedFolders.add(newPath)
                } else {
                    expandAncestors(newPath)
                }
                onStructureChanged()
                loadActiveFileInEditor() // o tipo (realce) pode ter mudado com a extensão
            }
            .setNegativeButton(tr("Cancelar", "Cancel"), null)
            .show()
    }

    private fun confirmDelete(node: TreeNode) {
        val prefix = node.path + "/"
        val message = if (node.isFolder) {
            val count = files.count { it.name.startsWith(prefix) } + assets.count { it.startsWith(prefix) }
            tr("Eliminar a pasta «${node.path}» e os $count ficheiro(s) que contém? ", "Delete the folder «${node.path}» and the $count file(s) it contains? ") +
                tr("Serão removidos do disco quando o projeto for guardado.", "They will be removed from disk when the project is saved.")
        } else {
            tr("Eliminar «${node.path}»? Será removido do disco quando o projeto for guardado.", "Delete «${node.path}»? It will be removed from disk when the project is saved.")
        }
        AppDialog.builder(requireContext())
            .setTitle(tr("Eliminar", "Delete"))
            .setMessage(message)
            .setPositiveButton(tr("Eliminar", "Delete")) { _, _ ->
                saveCurrentFile()
                val activeId = files.getOrNull(activeFileIndex)?.id
                ProjectOps.delete(files, folders, assets, node.path)
                expandedFolders.removeAll { it == node.path || it.startsWith(prefix) }
                if (files.isEmpty()) {
                    files.add(
                        ProjectFile(
                            name = "index.html",
                            type = FileType.HTML,
                            content = ModeloHtml.novo()
                        )
                    )
                }
                openFileIds.retainAll(files.map { it.id }.toSet())
                val keep = if (activeId != null) files.indexOfFirst { it.id == activeId } else -1
                activeFileIndex = when {
                    activeId == null -> -1
                    keep >= 0 -> keep
                    else -> files.indexOfFirst { it.id in openFileIds }.coerceAtLeast(0)
                }
                onStructureChanged()
                loadActiveFileInEditor()
            }
            .setNegativeButton(tr("Cancelar", "Cancel"), null)
            .show()
    }

    // endregion

    // region — Drawer / Navigation

    private fun setupDrawer() {
        // Project management
        binding.navBtnNewProject.setOnClickListener {
            showNewProjectDialog()
        }

        binding.navBtnProjects.setOnClickListener {
            mostrarLista(ProjetosFragment())
        }

        // File management
        binding.navBtnTemplates.setOnClickListener {
            mostrarLista(TemplatesFragment())
        }
        listaNoMenu()?.let {
            binding.drawerMenu.visibility = View.GONE
            binding.drawerPanel.visibility = View.VISIBLE
        }


        binding.switchAutoRun.isChecked = autoRun
        binding.switchAutoRun.setOnCheckedChangeListener { _, checked ->
            autoRun = checked
            definicoes().edit().putBoolean(SettingsFragment.KEY_AUTORUN, checked).apply()
        }

        binding.editCode.onFontSizeChanged = { sp ->
            definicoes().edit().putInt(SettingsFragment.KEY_FONT_SIZE, sp).apply()
            binding.tvFontSize.text = sp.toString()
        }
        binding.btnFontDecrease.setOnClickListener {
            val size = binding.editCode.textSize / resources.displayMetrics.scaledDensity
            if (size > 10) {
                binding.editCode.textSize = size - 1
                definicoes().edit().putInt(SettingsFragment.KEY_FONT_SIZE, (size - 1).toInt()).apply()
                binding.tvFontSize.text = (size - 1).toInt().toString()
            }
        }
        binding.btnFontIncrease.setOnClickListener {
            val size = binding.editCode.textSize / resources.displayMetrics.scaledDensity
            if (size < 24) {
                binding.editCode.textSize = size + 1
                definicoes().edit().putInt(SettingsFragment.KEY_FONT_SIZE, (size + 1).toInt()).apply()
                binding.tvFontSize.text = (size + 1).toInt().toString()
            }
        }
        binding.tvFontSize.text = (binding.editCode.textSize / resources.displayMetrics.scaledDensity).toInt().toString()

        binding.navBtnSettings.setOnClickListener {
            binding.drawerLayout.closeDrawers()
            abrirDefinicoes()
        }

        binding.navBtnSearch.setOnClickListener {
            binding.drawerLayout.closeDrawers()
            abrirPesquisa()
        }
        binding.btnToolbarSearch.setOnClickListener { abrirPesquisa() }

        binding.navBtnDownload.setOnClickListener {
            downloadZip()
            binding.drawerLayout.closeDrawers()
        }

        binding.navBtnCloseProject.setOnClickListener {
            closeProject()
            binding.drawerLayout.closeDrawers()
        }
    }

    // endregion

    // region — Compilar APK

    private fun compilarApk() {
        saveCurrentFile()
        val nome = currentProjectName
        if (nome == null) {
            Toast.makeText(requireContext(), tr("Guarde primeiro o projeto para o compilar", "Save the project before building it"), Toast.LENGTH_LONG).show()
            saveProjectToStorageAction()
            return
        }
        ensureStoragePermission {
            if (files.any { it.loadFailed }) {
                toastError(tr("Há ficheiros que não foi possível ler", "Some files could not be read"))
                return@ensureStoragePermission
            }
            val textos = files.map { PreviewFile(it.name, it.content) }
            if (ModuleProject.detect(textos, assets) != null) {
                toastError(tr("Projetos TypeScript/Vite ainda não podem ser compilados: compile primeiro para HTML/JS", "TypeScript/Vite projects cannot be built yet: compile to HTML/JS first"))
                return@ensureStoragePermission
            }
            val dir = try {
                persistToDisk(nome).also { saveProjectToPrefs(); hasUnsavedChanges = false }
            } catch (e: Exception) {
                toastError(tr("Erro ao guardar: ${e.message}", "Error while saving: ${e.message}"))
                return@ensureStoragePermission
            }
            val inicio = files.firstOrNull { it.name.equals("index.html", ignoreCase = true) }
                ?: ProjectPaths.pickEntryHtml(files)
            if (inicio == null) {
                toastError(tr("Este projeto não tem nenhuma página HTML", "This project has no HTML page"))
                return@ensureStoragePermission
            }
            CompilarApk.mostrar(
                requireContext(), nome, dir, inicio.name,
                aoExportarChave = { exportarChave.launch("julogic-chave.p12") },
                aoImportarChave = { importarChave.launch(arrayOf("*/*")) }
            )
        }
    }

    // endregion

    // region — Download

    /** O utilizador escolhe onde guardar, no seletor do Android. */
    private fun downloadZip() {
        saveCurrentFile()
        if (files.isEmpty()) {
            Toast.makeText(requireContext(), tr("Ainda não há nada para guardar", "Nothing to save yet"), Toast.LENGTH_SHORT).show()
            return
        }
        val nome = currentProjectName ?: templateName ?: "projeto"
        criarZip.launch(ProjectManager.slugify(nome) + ".zip")
    }

    private fun escreverZip(destino: Uri) {
        saveCurrentFile()
        val ctx = requireContext().applicationContext
        val textos = files.map { it.name to it.content }
        val pastas = folders.toList()
        val extras = assets.toList()
        val origem = currentProjectDir ?: templateDir
        Thread({
            val erro = try {
                val saida = ctx.contentResolver.openOutputStream(destino, "wt") ?: throw IOException(tr("sem acesso", "no access"))
                ZipOutputStream(saida).use { zos ->
                    for (folder in pastas) {
                        zos.putNextEntry(ZipEntry("$folder/"))
                        zos.closeEntry()
                    }
                    for ((nome, texto) in textos) {
                        zos.putNextEntry(ZipEntry(nome))
                        zos.write(texto.toByteArray())
                        zos.closeEntry()
                    }
                    // Assets (imagens, etc.) vêm do disco
                    for (path in extras) {
                        val src = origem?.let { File(it, path) }
                        if (src != null && src.isFile) {
                            zos.putNextEntry(ZipEntry(path))
                            src.inputStream().use { it.copyTo(zos) }
                            zos.closeEntry()
                        }
                    }
                }
                null
            } catch (e: Exception) {
                logError("escreverZip", e)
                e.message ?: "erro"
            }
            activity?.runOnUiThread {
                val texto = if (erro == null) tr("ZIP guardado", "ZIP saved") else tr("Erro ao guardar: $erro", "Error while saving: $erro")
                Toast.makeText(ctx, texto, Toast.LENGTH_LONG).show()
            }
        }, "exportar-zip").start()
    }

    private fun saveProjectToStorageAction() {
        saveCurrentFile()
        val existingName = currentProjectName
        if (existingName == null && files.isEmpty()) {
            Toast.makeText(requireContext(), tr("Ainda não há nada para guardar", "Nothing to save yet"), Toast.LENGTH_SHORT).show()
            return
        }
        if (existingName != null) {
            ensureStoragePermission {
                try {
                    val dir = persistToDisk(existingName)
                    saveProjectToPrefs()
                    hasUnsavedChanges = false
                    Toast.makeText(requireContext(), tr("Salvo em ${dir.name}", "Saved in ${dir.name}"), Toast.LENGTH_SHORT).show()
                } catch (e: Exception) {
                    Toast.makeText(requireContext(), tr("Erro ao salvar: ${e.message}", "Error while saving: ${e.message}"), Toast.LENGTH_LONG).show()
                }
            }
            return
        }
        val input = EditText(requireContext()).apply {
            hint = tr("Nome do projeto", "Project name")
        }
        AppDialog.builder(requireContext())
            .setTitle(tr("Salvar projeto", "Save project"))
            .setMessage(tr("Dê um nome ao projeto para criar a pasta:", "Name the project to create its folder:"))
            .setView(AppDialog.wrapInput(input))
            .setPositiveButton(tr("Salvar", "Save")) { _, _ ->
                val name = input.text.toString().trim()
                if (name.isEmpty()) {
                    Toast.makeText(requireContext(), tr("Nome não pode ser vazio", "Name cannot be empty"), Toast.LENGTH_SHORT).show()
                    return@setPositiveButton
                }
                ensureStoragePermission {
                    if (name != currentProjectName && ProjectManager.projectDir(name).exists()) {
                        Toast.makeText(requireContext(), tr("Já existe um projeto com este nome", "A project with this name already exists"), Toast.LENGTH_LONG).show()
                        return@ensureStoragePermission
                    }
                    try {
                        // Template: os ficheiros que a app não edita (imagens) vão com o projeto
                        val destino = ProjectManager.projectDir(name)
                        templateDir?.let { ProjectFolders.copiarConteudo(it, destino) }
                        val outcome = ProjectManager.saveProject(
                            destino, files.toList(), folders.toSet(), assets.toSet(), knownOnDisk
                        )
                        knownOnDisk = outcome.knownOnDisk
                        val dir = outcome.dir
                        currentProjectDir = destino
                        currentTemplateId = null
                        templateName = null
                        templateDir = null
                        currentProjectName = name
                        saveProjectToPrefs()
                        hasUnsavedChanges = false
                        Toast.makeText(requireContext(), tr("Projeto salvo em ${dir.name}", "Project saved in ${dir.name}"), Toast.LENGTH_SHORT).show()
                    } catch (e: Exception) {
                        Toast.makeText(requireContext(), tr("Erro ao salvar: ${e.message}", "Error while saving: ${e.message}"), Toast.LENGTH_LONG).show()
                    }
                }
            }
            .setNegativeButton(tr("Cancelar", "Cancel"), null)
            .show()
    }

    // endregion

    override fun onResume() {
        super.onResume()
        // O utilizador pode ter mudado as Definições (ex.: sugestões no modo dividido)
        if (_binding != null) applySuggestionMode()
    }

    override fun onPause() {
        super.onPause()
        logDebug("onPause: persisting project state")
        saveCurrentFile()
        // Primeiro o disco: o estado guardado aponta para os ficheiros já gravados
        currentProjectName?.let { name ->
            try { persistToDisk(name) } catch (_: Exception) {}
        }
        saveProjectToPrefs(wait = true)
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putString(STATE_ACTIVE_FILE, files.getOrNull(activeFileIndex)?.name)
    }

    override fun onDestroyView() {
        telaCheia?.sair()
        telaCheia = null
        activity?.window?.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        super.onDestroyView()
        logDebug("onDestroyView: clearing callbacks and binding")
        cancelChunkedLoad()
        preloadGeneration++
        autoRunRunnable?.let { binding.editCode.removeCallbacks(it) }
        autoSaveRunnable?.let { binding.editCode.removeCallbacks(it) }
        highlightRunnable?.let { binding.editCode.removeCallbacks(it) }
        binding.editCode.removeCallbacks(suggestionsRunnable)
        binding.editCode.onScrolled = null
        binding.editCode.onFontSizeChanged = null
        keyboardLayoutListener?.let { l ->
            val vto = binding.root.viewTreeObserver
            if (vto.isAlive) vto.removeOnGlobalLayoutListener(l)
        }
        keyboardLayoutListener = null
        keyboardVisible = false
        loadingDialog?.let { if (it.isShowing) it.dismiss() }
        loadingDialog = null
        try {
            binding.webviewPreview.stopLoading()
            binding.webviewPreview.loadUrl("about:blank")
            binding.webviewPreview.removeJavascriptInterface("AndroidConsole")
            binding.webviewPreview.destroy()
        } catch (e: Exception) {
            logError("onDestroyView.webViewCleanup", e)
        }
        _binding = null
    }

    private fun logDebug(message: String) {
        Log.d(TAG, message)
    }

    private fun logError(stage: String, throwable: Throwable) {
        Log.e(TAG, "Failure at $stage", throwable)
    }

    private inline fun runLoggedStep(step: String, block: () -> Unit) {
        logDebug("START $step")
        try {
            block()
            logDebug("OK $step")
        } catch (t: Throwable) {
            logError(step, t)
            throw t
        }
    }
}
