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
import android.content.Context
import android.graphics.Typeface
import android.text.Editable
import android.text.SpannableString
import android.text.Spanned
import android.text.TextWatcher
import android.text.style.BackgroundColorSpan
import android.text.style.StyleSpan
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.view.WindowManager
import android.widget.BaseAdapter
import android.widget.TextView
import android.widget.Toast
import ao.julogic.codestudio.databinding.DialogPesquisaBinding
import ao.julogic.codestudio.databinding.ItemResultadoBinding
import ao.julogic.codestudio.model.Pesquisa
import ao.julogic.codestudio.model.ProjectFile
import ao.julogic.codestudio.util.AppDialog

/** Pesquisar e substituir no ficheiro aberto ou em todo o projeto. */
class PesquisaDialogo(
    private val ctx: Context,
    private val ficheiros: () -> List<ProjectFile>,
    private val atual: () -> ProjectFile?,
    private val alterar: (ProjectFile, String) -> Unit,
    private val irPara: (ProjectFile, Int, Int) -> Unit
) {

    private class Resultado(val ficheiro: ProjectFile, val o: Pesquisa.Ocorrencia)

    private val b = DialogPesquisaBinding.inflate(LayoutInflater.from(ctx))
    private val resultados = ArrayList<Resultado>()
    private val pesquisar = Runnable { procurar() }

    private val opcoes get() = Pesquisa.Opcoes(b.pesqMaiusculas.isChecked, b.pesqPalavra.isChecked)
    private val procurado get() = b.pesqTexto.text.toString()

    private fun alvo(): List<ProjectFile> =
        (if (b.pesqFicheiro.isChecked) listOfNotNull(atual()) else ficheiros()).filterNot {
            it.content // lê do disco, se ainda não foi lido
            it.loadFailed
        }

    fun mostrar(inicial: String) {
        val dialogo = AppDialog.builder(ctx)
            .setTitle(tr("Pesquisar e substituir", "Find and replace"))
            .setView(b.root)
            .setNegativeButton(tr("Fechar", "Close"), null)
            .create()

        val aberto = atual()
        b.pesqFicheiro.isEnabled = aberto != null
        if (aberto != null) b.pesqFicheiro.text = aberto.baseName
        if (aberto == null) b.pesqProjeto.isChecked = true else b.pesqFicheiro.isChecked = true
        b.pesqTexto.setText(inicial)

        b.pesqTexto.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {}
            override fun afterTextChanged(s: Editable?) {
                b.root.removeCallbacks(pesquisar)
                b.root.postDelayed(pesquisar, 250)
            }
        })
        b.pesqAmbito.setOnCheckedChangeListener { _, _ -> procurar() }
        b.pesqMaiusculas.setOnCheckedChangeListener { _, _ -> procurar() }
        b.pesqPalavra.setOnCheckedChangeListener { _, _ -> procurar() }
        b.pesqSubstituirTudo.setOnClickListener { confirmarTudo() }

        b.pesqLista.adapter = adaptador
        b.pesqLista.setOnItemClickListener { _, _, i, _ ->
            val r = resultados.getOrNull(i) ?: return@setOnItemClickListener
            dialogo.dismiss()
            irPara(r.ficheiro, r.o.inicio, r.o.fim)
        }

        dialogo.show()
        // O teclado não pode tapar os resultados
        dialogo.window?.setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE)
        procurar()
    }

    private fun procurar() {
        b.root.removeCallbacks(pesquisar)
        resultados.clear()
        val texto = procurado
        var cortado = false
        if (texto.isNotEmpty()) {
            for (f in alvo()) {
                val falta = LIMITE - resultados.size
                if (falta <= 0) {
                    cortado = true
                    break
                }
                Pesquisa.procurar(f.content, texto, opcoes, falta).forEach { resultados.add(Resultado(f, it)) }
            }
        }
        val emFicheiros = resultados.map { it.ficheiro.id }.distinct().size
        b.pesqEstado.text = when {
            texto.isEmpty() -> tr("Escreva o que procura", "Type what you are looking for")
            resultados.isEmpty() -> tr("Sem resultados", "No results")
            cortado || resultados.size >= LIMITE -> tr("Primeiros ${resultados.size} resultados", "First ${resultados.size} results")
            else -> "${resultados.size} resultado(s) em $emFicheiros ficheiro(s)"
        }
        b.pesqSubstituirTudo.isEnabled = resultados.isNotEmpty()
        adaptador.notifyDataSetChanged()
    }

    private fun substituirUm(r: Resultado) {
        val texto = r.ficheiro.content
        val o = r.o
        // O ficheiro pode ter mudado desde a pesquisa
        if (o.fim > texto.length || !texto.substring(o.inicio, o.fim).equals(procurado, !b.pesqMaiusculas.isChecked)) {
            procurar()
            return
        }
        alterar(r.ficheiro, texto.substring(0, o.inicio) + b.pesqNovo.text + texto.substring(o.fim))
        procurar()
    }

    private fun confirmarTudo() {
        val texto = procurado
        val novo = b.pesqNovo.text.toString()
        val op = opcoes
        val mudancas = alvo().mapNotNull { f ->
            val (depois, n) = Pesquisa.substituirTudo(f.content, texto, novo, op)
            if (n == 0) null else Triple(f, depois, n)
        }
        if (mudancas.isEmpty()) return
        val total = mudancas.sumOf { it.third }
        AppDialog.builder(ctx)
            .setTitle(tr("Substituir tudo", "Replace all"))
            .setMessage(
                tr("Trocar $total ocorrência(s) de «$texto» por «$novo» em ${mudancas.size} ficheiro(s)? ", "Replace $total occurrence(s) of «$texto» with «$novo» in ${mudancas.size} file(s)? ") +
                    tr("«Desfazer» repõe um ficheiro de cada vez.", "Undo restores one file at a time.")
            )
            .setPositiveButton(tr("Substituir", "Replace")) { _, _ ->
                mudancas.forEach { alterar(it.first, it.second) }
                Toast.makeText(ctx, tr("$total substituição(ões)", "$total replacement(s)"), Toast.LENGTH_SHORT).show()
                procurar()
            }
            .setNegativeButton(tr("Cancelar", "Cancel"), null)
            .show()
    }

    private val adaptador = object : BaseAdapter() {
        override fun getCount() = resultados.size
        override fun getItem(position: Int): Any = resultados[position]
        override fun getItemId(position: Int) = position.toLong()

        override fun getView(position: Int, convertView: View?, parent: ViewGroup): View {
            val item = convertView?.let { ItemResultadoBinding.bind(it) }
                ?: ItemResultadoBinding.inflate(LayoutInflater.from(parent.context), parent, false)
            val r = resultados[position]
            item.resOnde.text = "${r.ficheiro.name}:${r.o.linha}"
            item.resExcerto.setText(
                SpannableString(r.o.excerto).apply {
                    setSpan(BackgroundColorSpan(0x664ADE80), r.o.marcaInicio, r.o.marcaFim, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
                    setSpan(StyleSpan(Typeface.BOLD), r.o.marcaInicio, r.o.marcaFim, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
                },
                TextView.BufferType.SPANNABLE
            )
            item.resSubstituir.setOnClickListener { substituirUm(r) }
            return item.root
        }
    }

    private companion object {
        const val LIMITE = 500
    }
}
