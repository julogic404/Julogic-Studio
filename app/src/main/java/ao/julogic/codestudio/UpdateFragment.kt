package ao.julogic.codestudio

import android.net.Uri
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.appcompat.app.AlertDialog
import androidx.fragment.app.Fragment
import androidx.appcompat.widget.PopupMenu
import ao.julogic.codestudio.databinding.FragmentUpdateBinding
import ao.julogic.codestudio.update.ApkDownloader
import ao.julogic.codestudio.update.UpdateService
import java.io.File
import java.util.Locale

class UpdateFragment : Fragment() {

    private var _binding: FragmentUpdateBinding? = null
    private val binding get() = _binding!!

    override fun onCreateView(inflater: LayoutInflater, container: ViewGroup?, savedInstanceState: Bundle?): View {
        _binding = FragmentUpdateBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)

        val vName = BuildConfig.VERSION_NAME
        val major = vName.substringBefore(".").ifEmpty { "1" }
        binding.tvMajor.text = major
        binding.tvVersion.text = getString(R.string.update_current_version, vName)

        binding.btnBack.setOnClickListener { parentFragmentManager.popBackStack() }
        binding.btnMenu.setOnClickListener { showOverflow(it) }
        binding.btnCheckApp.setOnClickListener { checkApp() }
        binding.btnCheckResources.setOnClickListener { checkResources() }
    }

    private fun showOverflow(anchor: View) {
        val popup = PopupMenu(requireContext(), anchor)
        popup.menu.add(getString(R.string.update_menu_info))
        popup.setOnMenuItemClickListener {
            AlertDialog.Builder(requireContext())
                .setTitle(getString(R.string.update_menu_info))
                .setMessage(
                    "JuLogic Studio ${BuildConfig.VERSION_NAME}\n" +
                    "Build ${BuildConfig.VERSION_CODE}"
                )
                .setPositiveButton("OK", null)
                .show()
            true
        }
        popup.show()
    }

    private fun setStatus(text: String) { binding.tvStatus.text = text }

    private fun clearError() { binding.tvErrorBanner.visibility = View.GONE }

    private fun showError(msg: String) {
        binding.tvErrorBanner.text = getString(R.string.update_error, msg)
        binding.tvErrorBanner.visibility = View.VISIBLE
    }

    private fun showCheckProgress(labelRes: Int) {
        binding.tvCheckLabel.setText(labelRes)
        binding.checkProgressContainer.visibility = View.VISIBLE
    }

    private fun hideCheckProgress() {
        binding.checkProgressContainer.visibility = View.GONE
    }

    private fun checkApp() {
        clearError()
        setStatus(getString(R.string.update_checking))
        showCheckProgress(R.string.update_checking)
        binding.btnCheckApp.isEnabled = false
        UpdateService.checkAppUpdate(requireContext()) { hasUpdate, info, err ->
            if (!isAdded) return@checkAppUpdate
            binding.btnCheckApp.isEnabled = true
            hideCheckProgress()
            when {
                err != null -> {
                    setStatus(getString(R.string.update_error, err))
                    showError(err)
                }
                hasUpdate && info != null -> {
                    binding.tvReleaseDate.text = getString(R.string.update_release_date, info.releaseDate ?: "--")
                    binding.tvSize.text = getString(R.string.update_size, info.size ?: "--")
                    setStatus(getString(R.string.update_new_available, info.versionName))
                    val changelog = if (info.changelog.isEmpty()) "—" else info.changelog.joinToString("\n") { "• $it" }
                    AlertDialog.Builder(requireContext())
                        .setTitle(getString(R.string.update_dialog_title, info.versionName))
                        .setMessage(changelog)
                        .setPositiveButton(R.string.update_download) { _, _ ->
                            val url = info.downloadUrl
                            if (url.isNullOrBlank()) {
                                setStatus(getString(R.string.update_no_download_url))
                                showError(getString(R.string.update_no_download_url))
                            } else {
                                startDownload(url, info.versionName)
                            }
                        }
                        .setNegativeButton(R.string.update_later, null)
                        .show()
                }
                else -> setStatus(getString(R.string.update_up_to_date))
            }
        }
    }

    private fun startDownload(url: String, versionName: String) {
        clearError()
        binding.downloadProgressContainer.visibility = View.VISIBLE
        binding.progressDownload.isIndeterminate = true
        binding.progressDownload.progress = 0
        binding.tvDownloadProgress.text = "0%"
        setStatus(getString(R.string.update_downloading_indeterminate, "…"))

        ApkDownloader.start(requireContext().applicationContext, url, versionName, object : ApkDownloader.Callback {
            override fun onProgress(percent: Int, downloadedBytes: Long, totalBytes: Long) {
                if (!isAdded) return
                if (percent >= 0) {
                    binding.progressDownload.isIndeterminate = false
                    binding.progressDownload.progress = percent
                    binding.tvDownloadProgress.text = String.format(Locale.getDefault(), "%d%%", percent)
                    setStatus(
                        getString(
                            R.string.update_downloading,
                            percent,
                            humanBytes(downloadedBytes),
                            humanBytes(totalBytes)
                        )
                    )
                } else {
                    binding.progressDownload.isIndeterminate = true
                    setStatus(getString(R.string.update_downloading_indeterminate, humanBytes(downloadedBytes)))
                }
            }

            override fun onCompleted(apkUri: Uri, localFile: File?) {
                if (!isAdded) return
                binding.progressDownload.isIndeterminate = false
                binding.progressDownload.progress = 100
                binding.tvDownloadProgress.text = "100%"
                setStatus(getString(R.string.update_download_done))
            }

            override fun onFailed(reason: String) {
                if (!isAdded) return
                binding.downloadProgressContainer.visibility = View.GONE
                setStatus(getString(R.string.update_download_failed, reason))
                showError(getString(R.string.update_download_failed, reason))
            }

            override fun onInstallBlocked() {
                if (!isAdded) return
                setStatus(getString(R.string.update_install_blocked))
                showError(getString(R.string.update_install_blocked))
            }
        })
    }

    private fun humanBytes(bytes: Long): String {
        if (bytes <= 0) return "—"
        val kb = 1024.0
        val mb = kb * 1024
        val gb = mb * 1024
        return when {
            bytes >= gb -> String.format(Locale.getDefault(), "%.2f GB", bytes / gb)
            bytes >= mb -> String.format(Locale.getDefault(), "%.1f MB", bytes / mb)
            bytes >= kb -> String.format(Locale.getDefault(), "%.0f KB", bytes / kb)
            else -> "$bytes B"
        }
    }

    private fun checkResources() {
        clearError()
        setStatus(getString(R.string.update_checking))
        showCheckProgress(R.string.update_checking)
        binding.btnCheckResources.isEnabled = false
        UpdateService.checkTemplatesUpdate(requireContext()) { hasUpdate, info, err ->
            if (!isAdded) return@checkTemplatesUpdate
            binding.btnCheckResources.isEnabled = true
            hideCheckProgress()
            when {
                err != null -> {
                    setStatus(getString(R.string.update_error, err))
                    showError(err)
                }
                hasUpdate && info != null -> {
                    setStatus(getString(R.string.update_new_templates, info.templates.size))
                }
                else -> setStatus(getString(R.string.update_templates_up_to_date))
            }
        }
    }

    override fun onDestroyView() {
        super.onDestroyView()
        _binding = null
    }
}
