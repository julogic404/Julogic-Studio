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
import android.graphics.BitmapFactory
import android.os.Bundle
import android.view.View
import android.widget.ImageView
import android.widget.Toast
import ao.julogic.codestudio.EditorFragment
import ao.julogic.codestudio.R
import ao.julogic.codestudio.model.Template
import ao.julogic.codestudio.update.TemplateStore
import ao.julogic.codestudio.util.AppDialog
import java.io.File

class TemplatesFragment : ListaBase() {

    private var aDescarregar = false

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        binding.listaTitulo.text = "Templates"
        atualizar()
    }

    private fun atualizar() {
        val ctx = requireContext()
        val linhas = TemplateStore.todos(ctx).map { t ->
            val detalhe = when {
                t.zip != null && !TemplateStore.descarregado(ctx, t) -> tr("${t.description} · por descarregar", "${t.description} · not downloaded")
                else -> t.description
            }
            Linha(t.name, detalhe, { miniatura(it, t) }, { escolher(t) })
        }
        mostrar(linhas, if (linhas.isEmpty()) tr("Sem templates. Verifique as atualizações de recursos.", "No templates. Check for resource updates.") else null)
    }

    /** Miniatura em cache; sem ela, o ícone da app. */
    private fun miniatura(vista: ImageView, t: Template) {
        val ficheiro = TemplateStore.miniatura(vista.context, t)
        val imagem = ficheiro?.let { decodificar(it) }
        if (imagem != null) vista.setImageBitmap(imagem) else vista.setImageResource(R.mipmap.ic_launcher)
    }

    private fun decodificar(ficheiro: File): android.graphics.Bitmap? {
        val medidas = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(ficheiro.path, medidas)
        var amostra = 1
        while (maxOf(medidas.outWidth, medidas.outHeight) / amostra > 192) amostra *= 2
        return BitmapFactory.decodeFile(ficheiro.path, BitmapFactory.Options().apply { inSampleSize = amostra })
    }

    private fun escolher(t: Template) {
        if (aDescarregar) return
        val ctx = requireContext()
        aDescarregar = true
        val espera = if (TemplateStore.descarregado(ctx, t)) null
        else AppDialog.loading(ctx, "A descarregar", t.name).also { it.show() }
        TemplateStore.abrir(ctx, t) { aberto ->
            aDescarregar = false
            if (espera?.isShowing == true) espera.dismiss()
            if (!vivo) return@abrir
            atualizar() // a miniatura acabada de chegar
            if (aberto == null) {
                Toast.makeText(requireContext(), tr("Não foi possível obter o template. Verifique a ligação.", "Could not get the template. Check your connection."), Toast.LENGTH_LONG).show()
                return@abrir
            }
            val dono = anfitriao
            if (dono != null) {
                dono.abrirTemplate(t)
            } else if (!parentFragmentManager.isStateSaved) {
                parentFragmentManager.beginTransaction()
                    .replace(R.id.fragment_container, EditorFragment.comTemplate(t.id))
                    .addToBackStack(null)
                    .commit()
            }
        }
    }
}
