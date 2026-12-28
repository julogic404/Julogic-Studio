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

import android.content.Context
import android.content.res.ColorStateList
import androidx.core.content.ContextCompat
import ao.julogic.codestudio.lista.ProjetosFragment
import ao.julogic.codestudio.lista.TemplatesFragment
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.Toast
import androidx.fragment.app.Fragment
import ao.julogic.codestudio.databinding.FragmentHomeBinding
import ao.julogic.terminal.TerminalJulogic
import ao.julogic.terminal.ui.FragmentTerminalEcra
import ao.julogic.codestudio.update.UpdateService
import ao.julogic.codestudio.util.ProjectManager

class HomeFragment : Fragment() {

    private var _binding: FragmentHomeBinding? = null
    private val binding get() = _binding!!

    override fun onCreateView(inflater: LayoutInflater, container: ViewGroup?, savedInstanceState: Bundle?): View {
        _binding = FragmentHomeBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)

        binding.tvVersion.text = getString(R.string.home_version_footer, BuildConfig.VERSION_NAME)

        binding.cardStart.setOnClickListener { openFragment(EditorFragment()) }
        binding.cardTerminal.visibility = if (TerminalJulogic.disponivel) View.VISIBLE else View.GONE
        binding.cardTerminal.setOnClickListener { openTerminal() }
        binding.cardSettings.setOnClickListener { openFragment(SettingsFragment()) }
        binding.cardProjects.setOnClickListener { openFragment(ProjetosFragment()) }
        binding.cardTemplates.setOnClickListener { openFragment(TemplatesFragment()) }
        binding.btnUpdate.setOnClickListener { openFragment(UpdateFragment()) }

        // Badges começam invisíveis. Ao encontrar novidades, mostramos.
        binding.badgeUpdate.visibility = View.GONE

        // Verificações silenciosas em background (podem ser desativadas nas definições)
        val settingsPrefs = requireContext().getSharedPreferences(SettingsFragment.PREFS, Context.MODE_PRIVATE)
        if (settingsPrefs.getBoolean(SettingsFragment.KEY_AUTO_UPDATE, true)) {
            checkForUpdatesSilently()
        }
    }


    private fun checkForUpdatesSilently() {
        val ctx = requireContext()

        var appNova = false
        UpdateService.checkAppUpdate(ctx) { hasUpdate, info, _ ->
            if (_binding == null) return@checkAppUpdate
            if (hasUpdate && info != null) {
                appNova = true
                indicar(R.color.console_warn, getString(R.string.home_badge_new_version, info.versionName))
            }
        }

        UpdateService.checkTemplatesUpdate(ctx) { hasUpdate, info, _ ->
            if (_binding == null) return@checkTemplatesUpdate
            if (hasUpdate && info != null) {
                Toast.makeText(
                    ctx,
                    getString(R.string.home_toast_new_templates, info.templates.size),
                    Toast.LENGTH_SHORT
                ).show()
                // Verde: o catálogo já foi atualizado. Âmbar (app nova) tem prioridade.
                if (!appNova) indicar(R.color.primary, getString(R.string.home_badge_new_resources))
            }
        }
    }

    private fun indicar(cor: Int, descricao: String) {
        val valor = ContextCompat.getColor(requireContext(), cor)
        binding.iconUpdate.setColorFilter(valor)
        binding.badgeUpdate.backgroundTintList = ColorStateList.valueOf(valor)
        binding.badgeUpdate.visibility = View.VISIBLE
        binding.btnUpdate.contentDescription = getString(R.string.home_card_update_title) + ": " + descricao
    }


    /**
     * Terminal geral (sessão "global"): abre na pasta dos projetos se estiver acessível;
     * senão na pasta privada da app. A sessão continua viva ao voltar atrás.
     */
    private fun openTerminal() {
        if (!TerminalJulogic.disponivel) return
        val projetos = try {
            ProjectManager.getProjectsRoot().takeIf { it.isDirectory && it.canWrite() }
        } catch (_: Exception) {
            null
        }
        val home = projetos ?: requireContext().filesDir
        openFragment(FragmentTerminalEcra.criar("global", home, comBanner = true, projetos = projetos))
    }

    private fun openFragment(f: Fragment) {
        parentFragmentManager.beginTransaction()
            .setCustomAnimations(
                android.R.anim.fade_in, android.R.anim.fade_out,
                android.R.anim.fade_in, android.R.anim.fade_out
            )
            .replace(R.id.fragment_container, f)
            .addToBackStack(null)
            .commit()
    }

    override fun onDestroyView() {
        super.onDestroyView()
        _binding = null
    }
}
