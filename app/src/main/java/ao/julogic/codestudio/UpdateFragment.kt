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

import android.net.Uri
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.fragment.app.Fragment
import ao.julogic.codestudio.databinding.FragmentUpdateBinding
import ao.julogic.codestudio.update.ApkDownloader
import ao.julogic.codestudio.update.UpdateError
import ao.julogic.codestudio.update.UpdateService
import ao.julogic.codestudio.util.AppDialog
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
        binding.btnCheckApp.setOnClickListener { checkApp() }
        binding.btnCheckResources.setOnClickListener { checkResources() }
    }

    private fun setStatus(text: String) { binding.tvStatus.text = text }

    private fun clearError() { binding.tvErrorBanner.visibility = View.GONE }

    /**
     * Mostra SÓ a mensagem curta do tipo de erro. Nunca expõe detalhes técnicos
     * (host, URL, código HTTP, texto da exceção).
     */
    private fun showError(error: UpdateError) {
        val msg = getString(
            when (error) {
                UpdateError.CONNECTION -> R.string.update_error_connection
                UpdateError.SERVER -> R.string.update_error_server
            }
        )
        setStatus("")
        binding.tvErrorBanner.text = msg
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
                err != null -> showError(err)
                hasUpdate && info != null && info.downloadUrl.isNullOrBlank() -> {
                    // Há versão nova mas o JSON não diz onde descarregar: dados em falta no servidor.
                    showError(UpdateError.SERVER)
                }
                hasUpdate && info != null -> {
                    binding.tvReleaseDate.text = getString(R.string.update_release_date, info.releaseDate ?: "--")
                    binding.tvSize.text = getString(R.string.update_size, info.size ?: "--")
                    setStatus(getString(R.string.update_available))
                    val changelog = if (info.changelog.isEmpty()) "—" else info.changelog.joinToString("\n") { "• $it" }
                    AppDialog.builder(requireContext())
                        .setTitle(getString(R.string.update_dialog_title, info.versionName))
                        .setMessage(changelog)
                        .setPositiveButton(R.string.update_download) { _, _ ->
                            val url = info.downloadUrl
                            if (url.isNullOrBlank()) {
                                showError(UpdateError.SERVER)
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
                // Sem detalhes técnicos: sem internet = conexão; com internet = servidor/ficheiro.
                showError(
                    if (UpdateService.isOnline(requireContext())) UpdateError.SERVER else UpdateError.CONNECTION
                )
            }

            override fun onInstallBlocked() {
                if (!isAdded) return
                setStatus(getString(R.string.update_install_blocked))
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
                err != null -> showError(err)
                hasUpdate && info != null -> setStatus(getString(R.string.update_available))
                else -> setStatus(getString(R.string.update_templates_up_to_date))
            }
        }
    }

    override fun onDestroyView() {
        super.onDestroyView()
        _binding = null
    }
}
