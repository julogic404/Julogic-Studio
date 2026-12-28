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

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.activity.OnBackPressedCallback
import androidx.fragment.app.Fragment
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import ao.julogic.codestudio.databinding.FragmentListaBinding
import ao.julogic.codestudio.databinding.ItemListaBinding
import ao.julogic.codestudio.model.Template
import java.io.File

/**
 * Quem mostra uma lista dentro de si (o menu do editor). Sem anfitrião, a lista é um ecrã inteiro
 * aberto a partir da página inicial.
 */
interface AnfitriaoLista {
    fun abrirProjeto(pasta: File)
    fun abrirTemplate(template: Template)
    /** Antes de renomear ou apagar [pasta]: o projeto aberto pode estar lá dentro. */
    fun antesDeMudar(pasta: File)
    /** [nova] = null se foi apagada. */
    fun pastaMudou(antiga: File, nova: File?)
    fun fecharLista()
}

class Linha(
    val nome: String,
    val detalhe: String,
    val icone: (android.widget.ImageView) -> Unit,
    val aoTocar: () -> Unit,
    val aoPedirMais: ((View) -> Unit)? = null
)

abstract class ListaBase : Fragment() {

    private var _binding: FragmentListaBinding? = null
    protected val binding get() = _binding!!
    protected val vivo get() = _binding != null && isAdded
    protected val anfitriao get() = parentFragment as? AnfitriaoLista
    private val linhas = ArrayList<Linha>()

    override fun onCreateView(inflater: LayoutInflater, container: ViewGroup?, savedInstanceState: Bundle?): View {
        _binding = FragmentListaBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        binding.listaItens.layoutManager = LinearLayoutManager(requireContext())
        binding.listaItens.adapter = Adaptador()
        binding.listaVoltar.setOnClickListener { if (!voltar()) sair() }
        if (anfitriao == null) {
            requireActivity().onBackPressedDispatcher.addCallback(viewLifecycleOwner, object : OnBackPressedCallback(true) {
                override fun handleOnBackPressed() {
                    if (!voltar()) sair()
                }
            })
        }
    }

    /** true se a lista tratou o "voltar" sozinha (ex.: subir uma pasta). */
    open fun voltar(): Boolean = false

    private fun sair() {
        anfitriao?.fecharLista() ?: parentFragmentManager.popBackStack()
    }

    protected fun mostrar(novas: List<Linha>, aviso: String? = null) {
        linhas.clear()
        linhas.addAll(novas)
        binding.listaItens.adapter?.notifyDataSetChanged()
        binding.listaAviso.text = aviso
        binding.listaAviso.visibility = if (aviso == null) View.GONE else View.VISIBLE
    }

    override fun onDestroyView() {
        super.onDestroyView()
        _binding = null
    }

    private class Caixa(val b: ItemListaBinding) : RecyclerView.ViewHolder(b.root)

    private inner class Adaptador : RecyclerView.Adapter<Caixa>() {
        override fun getItemCount() = linhas.size

        override fun onCreateViewHolder(parent: ViewGroup, viewType: Int) =
            Caixa(ItemListaBinding.inflate(LayoutInflater.from(parent.context), parent, false))

        override fun onBindViewHolder(holder: Caixa, position: Int) {
            val linha = linhas[position]
            with(holder.b) {
                itemNome.text = linha.nome
                itemDetalhe.text = linha.detalhe
                itemDetalhe.visibility = if (linha.detalhe.isEmpty()) View.GONE else View.VISIBLE
                linha.icone(itemIcone)
                root.setOnClickListener { linha.aoTocar() }
                val mais = linha.aoPedirMais
                itemMais.visibility = if (mais == null) View.GONE else View.VISIBLE
                itemMais.setOnClickListener { mais?.invoke(itemMais) }
                root.setOnLongClickListener {
                    mais?.invoke(itemMais)
                    mais != null
                }
            }
        }
    }
}
