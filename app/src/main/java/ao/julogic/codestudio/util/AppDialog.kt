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

package ao.julogic.codestudio.util

import android.content.Context
import android.util.TypedValue
import android.view.LayoutInflater
import android.view.View
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.TextView
import androidx.appcompat.app.AlertDialog
import androidx.core.content.ContextCompat
import ao.julogic.codestudio.R
import com.google.android.material.dialog.MaterialAlertDialogBuilder

/**
 * Ponto único para criar diálogos, para todos terem o mesmo aspecto
 * (superfície escura arredondada, título/corpo/botões do tema
 * `ThemeOverlay.CodeStudio.MaterialAlertDialog`).
 *
 * Usar sempre [builder] em vez de `AlertDialog.Builder`.
 */
object AppDialog {

    fun builder(context: Context): MaterialAlertDialogBuilder = MaterialAlertDialogBuilder(context)

    /**
     * Dá ao [edit] o aspecto padrão dos campos dos diálogos e devolve o contentor
     * (com margens) a passar a `setView(...)`. Não altera o texto nem a seleção.
     */
    fun wrapInput(edit: EditText): View {
        val ctx = edit.context
        val density = ctx.resources.displayMetrics.density
        fun px(dp: Int) = (dp * density).toInt()

        edit.setBackgroundResource(R.drawable.bg_dialog_input)
        edit.setTextColor(ContextCompat.getColor(ctx, R.color.text_foreground))
        edit.setHintTextColor(ContextCompat.getColor(ctx, R.color.text_dim))
        edit.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f)
        edit.setPadding(px(14), px(12), px(14), px(12))

        return FrameLayout(ctx).apply {
            setPadding(px(24), px(8), px(24), 0)
            addView(
                edit,
                FrameLayout.LayoutParams(
                    FrameLayout.LayoutParams.MATCH_PARENT,
                    FrameLayout.LayoutParams.WRAP_CONTENT
                )
            )
        }
    }

    /**
     * Diálogo de espera (não cancelável) com indicador de progresso.
     * Chamar `.show()` e depois `.dismiss()` quando o trabalho terminar.
     */
    fun loading(context: Context, title: String, hint: String? = null): AlertDialog {
        val view = LayoutInflater.from(context).inflate(R.layout.dialog_loading, null)
        view.findViewById<TextView>(R.id.tv_loading_title).text = title
        view.findViewById<TextView>(R.id.tv_loading_hint).apply {
            if (hint.isNullOrBlank()) visibility = View.GONE else text = hint
        }
        return builder(context).setView(view).setCancelable(false).create()
    }
}
