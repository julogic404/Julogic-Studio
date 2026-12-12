package ao.julogic.codestudio

import android.content.Context
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.Toast
import androidx.fragment.app.Fragment
import ao.julogic.codestudio.databinding.FragmentHomeBinding
import ao.julogic.codestudio.terminal.ui.TerminalEcraFragment
import ao.julogic.codestudio.terminal.ui.TerminalSuporte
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
        binding.cardTerminal.visibility = if (TerminalSuporte.disponivel) View.VISIBLE else View.GONE
        binding.cardTerminal.setOnClickListener { openTerminal() }
        binding.cardSettings.setOnClickListener { openFragment(SettingsFragment()) }
        binding.cardUpdate.setOnClickListener { openFragment(UpdateFragment()) }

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

        UpdateService.checkAppUpdate(ctx) { hasUpdate, info, _ ->
            if (!isAdded) return@checkAppUpdate
            if (hasUpdate && info != null) {
                binding.badgeUpdate.visibility = View.VISIBLE
                binding.badgeUpdate.text = getString(R.string.home_badge_new_version, info.versionName)
            }
        }

        UpdateService.checkTemplatesUpdate(ctx) { hasUpdate, info, _ ->
            if (!isAdded) return@checkTemplatesUpdate
            if (hasUpdate && info != null) {
                Toast.makeText(
                    ctx,
                    getString(R.string.home_toast_new_templates, info.templates.size),
                    Toast.LENGTH_SHORT
                ).show()
                if (binding.badgeUpdate.visibility != View.VISIBLE) {
                    binding.badgeUpdate.visibility = View.VISIBLE
                    binding.badgeUpdate.text = getString(R.string.home_badge_new_resources)
                }
            }
        }
    }


    /**
     * Terminal geral (sessão "global"): abre na pasta dos projetos se estiver acessível;
     * senão na pasta privada da app. A sessão continua viva ao voltar atrás.
     */
    private fun openTerminal() {
        if (!TerminalSuporte.disponivel) return
        val projetos = try {
            ProjectManager.getProjectsRoot().takeIf { it.isDirectory && it.canWrite() }
        } catch (_: Exception) {
            null
        }
        val home = projetos ?: requireContext().filesDir
        openFragment(TerminalEcraFragment.criar("global", home, comBanner = true, projetos = projetos))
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
