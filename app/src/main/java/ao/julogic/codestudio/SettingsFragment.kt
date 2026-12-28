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

import ao.julogic.codestudio.util.AppDialog
import androidx.core.os.LocaleListCompat
import androidx.appcompat.app.AppCompatDelegate
import android.content.Context
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.Toast
import androidx.fragment.app.Fragment
import ao.julogic.codestudio.databinding.FragmentSettingsBinding
import ao.julogic.codestudio.update.RemoteTemplatesStore

class SettingsFragment : Fragment() {

    private var _binding: FragmentSettingsBinding? = null
    private val binding get() = _binding!!

    private fun escolherIdioma() {
        val codigos = listOf("", "pt", "en")
        val nomes = arrayOf(getString(R.string.language_system), "Português", "English")
        val atual = AppCompatDelegate.getApplicationLocales().toLanguageTags().substringBefore('-')
        AppDialog.builder(requireContext())
            .setTitle(R.string.language_title)
            .setSingleChoiceItems(nomes, codigos.indexOf(atual).coerceAtLeast(0)) { dialogo, i ->
                dialogo.dismiss()
                // O Android recria o ecrã já no idioma escolhido
                AppCompatDelegate.setApplicationLocales(LocaleListCompat.forLanguageTags(codigos[i]))
            }
            .show()
    }

    companion object {
        const val PREFS = "codestudio_settings"
        const val KEY_AUTORUN = "auto_run"
        const val KEY_AUTOSAVE = "auto_save"
        const val KEY_FONT_SIZE = "editor_font_size"
        const val KEY_KEEP_AWAKE = "keep_screen_on"
        const val KEY_AUTO_UPDATE = "auto_update_check"
        const val KEY_CONSOLE_ERROR = "console_open_on_error"
        const val KEY_WARN_UNSAVED = "warn_unsaved_exit"
        const val KEY_SPLIT_SUGGESTIONS = "split_suggestions"
        const val DEFAULT_FONT_SIZE = 14
    }

    override fun onCreateView(inflater: LayoutInflater, container: ViewGroup?, savedInstanceState: Bundle?): View {
        _binding = FragmentSettingsBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        val prefs = requireContext().getSharedPreferences(PREFS, Context.MODE_PRIVATE)

        binding.btnBack.setOnClickListener { parentFragmentManager.popBackStack() }

        binding.switchAutorun.isChecked = prefs.getBoolean(KEY_AUTORUN, true)
        binding.switchAutosave.isChecked = prefs.getBoolean(KEY_AUTOSAVE, true)
        binding.switchKeepAwake.isChecked = prefs.getBoolean(KEY_KEEP_AWAKE, false)
        binding.switchAutoUpdate.isChecked = prefs.getBoolean(KEY_AUTO_UPDATE, true)
        binding.switchConsoleError.isChecked = prefs.getBoolean(KEY_CONSOLE_ERROR, false)
        binding.switchWarnUnsaved.isChecked = prefs.getBoolean(KEY_WARN_UNSAVED, true)
        binding.switchSplitSuggestions.isChecked = prefs.getBoolean(KEY_SPLIT_SUGGESTIONS, true)

        binding.switchAutorun.setOnCheckedChangeListener { _, v ->
            prefs.edit().putBoolean(KEY_AUTORUN, v).apply()
        }
        binding.switchAutosave.setOnCheckedChangeListener { _, v ->
            prefs.edit().putBoolean(KEY_AUTOSAVE, v).apply()
        }
        binding.switchKeepAwake.setOnCheckedChangeListener { _, v ->
            prefs.edit().putBoolean(KEY_KEEP_AWAKE, v).apply()
        }
        binding.switchAutoUpdate.setOnCheckedChangeListener { _, v ->
            prefs.edit().putBoolean(KEY_AUTO_UPDATE, v).apply()
        }
        binding.switchConsoleError.setOnCheckedChangeListener { _, v ->
            prefs.edit().putBoolean(KEY_CONSOLE_ERROR, v).apply()
        }
        binding.switchWarnUnsaved.setOnCheckedChangeListener { _, v ->
            prefs.edit().putBoolean(KEY_WARN_UNSAVED, v).apply()
        }
        binding.switchSplitSuggestions.setOnCheckedChangeListener { _, v ->
            prefs.edit().putBoolean(KEY_SPLIT_SUGGESTIONS, v).apply()
        }

        val size = prefs.getInt(KEY_FONT_SIZE, DEFAULT_FONT_SIZE)
        binding.tvFontSize.text = "${size}sp"
        binding.seekFontSize.progress = size - 10
        binding.seekFontSize.setOnSeekBarChangeListener(object : android.widget.SeekBar.OnSeekBarChangeListener {
            override fun onProgressChanged(sb: android.widget.SeekBar?, p: Int, u: Boolean) {
                val v = p + 10
                binding.tvFontSize.text = "${v}sp"
                prefs.edit().putInt(KEY_FONT_SIZE, v).apply()
            }
            override fun onStartTrackingTouch(sb: android.widget.SeekBar?) {}
            override fun onStopTrackingTouch(sb: android.widget.SeekBar?) {}
        })

        
        binding.btnLanguage.setOnClickListener { escolherIdioma() }
        binding.btnClearRemoteTemplates.setOnClickListener {
            RemoteTemplatesStore.clear(requireContext())
            Toast.makeText(requireContext(), R.string.settings_cleared, Toast.LENGTH_SHORT).show()
        }

        binding.btnResetSettings.setOnClickListener {
            prefs.edit().clear().apply()
            // Reaplicar predefinições na interface
            binding.switchAutorun.isChecked = true
            binding.switchAutosave.isChecked = true
            binding.switchKeepAwake.isChecked = false
            binding.switchAutoUpdate.isChecked = true
            binding.switchConsoleError.isChecked = false
            binding.switchWarnUnsaved.isChecked = true
            binding.switchSplitSuggestions.isChecked = true
            binding.tvFontSize.text = "${DEFAULT_FONT_SIZE}sp"
            binding.seekFontSize.progress = DEFAULT_FONT_SIZE - 10
            Toast.makeText(requireContext(), R.string.settings_reset_done, Toast.LENGTH_SHORT).show()
        }
    }

    override fun onDestroyView() {
        super.onDestroyView()
        _binding = null
    }
}
