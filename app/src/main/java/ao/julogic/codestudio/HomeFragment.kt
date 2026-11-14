package ao.julogic.codestudio

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.view.Window
import android.widget.Toast
import androidx.appcompat.app.AppCompatDialog
import androidx.fragment.app.Fragment
import ao.julogic.codestudio.databinding.FragmentHomeBinding
import ao.julogic.codestudio.update.UpdateService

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

        binding.cardStart.setOnClickListener { showFacebookInviteDialog { openFragment(EditorFragment()) } }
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


    private fun showFacebookInviteDialog(onDismiss: () -> Unit) {
        val ctx = requireContext()
        val view = LayoutInflater.from(ctx).inflate(R.layout.dialog_follow_facebook, null)
        val dialog = AppCompatDialog(ctx).apply {
            requestWindowFeature(Window.FEATURE_NO_TITLE)
            setContentView(view)
            setCancelable(true)
            window?.setBackgroundDrawableResource(android.R.color.transparent)
            window?.setLayout(
                (resources.displayMetrics.widthPixels * 0.9f).toInt(),
                ViewGroup.LayoutParams.WRAP_CONTENT
            )
        }

        val handler = Handler(Looper.getMainLooper())
        val autoClose = Runnable { if (dialog.isShowing) dialog.dismiss() }

        view.findViewById<View>(R.id.btn_close).setOnClickListener { dialog.dismiss() }
        view.findViewById<View>(R.id.btn_follow).setOnClickListener {
            try {
                startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("https://facebook.com/julogic404")))
            } catch (_: Exception) {
                Toast.makeText(ctx, "Não foi possível abrir o link", Toast.LENGTH_SHORT).show()
            }
            dialog.dismiss()
        }

        dialog.setOnDismissListener {
            handler.removeCallbacks(autoClose)
            onDismiss()
        }

        dialog.show()
        handler.postDelayed(autoClose, 20_000L)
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
