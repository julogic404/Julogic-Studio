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

package ao.julogic.codestudio.adapter

import ao.julogic.codestudio.util.tr
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.ImageView
import android.widget.TextView
import android.widget.Toast
import androidx.core.content.ContextCompat
import androidx.recyclerview.widget.RecyclerView
import ao.julogic.codestudio.R
import ao.julogic.codestudio.model.ConsoleEntry
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class ConsoleAdapter(
    private val entries: List<ConsoleEntry>
) : RecyclerView.Adapter<ConsoleAdapter.ViewHolder>() {

    private val timeFormat = SimpleDateFormat("HH:mm:ss", Locale.getDefault())

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): ViewHolder {
        val view = LayoutInflater.from(parent.context).inflate(R.layout.item_console_entry, parent, false)
        return ViewHolder(view)
    }

    override fun onBindViewHolder(holder: ViewHolder, position: Int) {
        val entry = entries[position]
        val ctx = holder.itemView.context

        holder.tvTime.text = timeFormat.format(Date(entry.timestamp))
        holder.tvMessage.text = entry.message

        val (colorRes, iconRes) = when (entry.type) {
            "error" -> R.color.console_error to R.drawable.ic_close
            "warn"  -> R.color.console_warn  to R.drawable.ic_warning
            "info"  -> R.color.console_info  to R.drawable.ic_info
            else    -> R.color.console_log   to R.drawable.ic_chevron_right
        }
        val color = ContextCompat.getColor(ctx, colorRes)
        holder.ivLevel.setImageResource(iconRes)
        holder.ivLevel.setColorFilter(color)
        holder.tvMessage.setTextColor(color)

        val bgColor = when (entry.type) {
            "error" -> R.color.console_error_bg
            "warn"  -> R.color.console_warn_bg
            else    -> android.R.color.transparent
        }
        holder.itemView.setBackgroundColor(ContextCompat.getColor(ctx, bgColor))

        if (entry.count > 1) {
            holder.tvCount.visibility = View.VISIBLE
            holder.tvCount.text = "\u00D7${entry.count}"
        } else {
            holder.tvCount.visibility = View.GONE
        }

        holder.itemView.setOnLongClickListener {
            val clip = ctx.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
            clip.setPrimaryClip(ClipData.newPlainText("console", entry.message))
            Toast.makeText(ctx, tr("Mensagem copiada", "Message copied"), Toast.LENGTH_SHORT).show()
            true
        }
    }

    override fun getItemCount() = entries.size

    class ViewHolder(view: View) : RecyclerView.ViewHolder(view) {
        val ivLevel: ImageView = view.findViewById(R.id.iv_console_level)
        val tvTime: TextView = view.findViewById(R.id.tv_console_time)
        val tvMessage: TextView = view.findViewById(R.id.tv_console_message)
        val tvCount: TextView = view.findViewById(R.id.tv_console_count)
    }
}
