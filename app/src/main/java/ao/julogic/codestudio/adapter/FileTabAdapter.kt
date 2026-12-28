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

import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.ImageView
import android.widget.TextView
import androidx.core.content.ContextCompat
import androidx.recyclerview.widget.RecyclerView
import ao.julogic.codestudio.R
import ao.julogic.codestudio.model.ProjectFile
import ao.julogic.codestudio.util.FileIcons

class FileTabAdapter(
    private val onSelect: (ProjectFile) -> Unit,
    private val onClose: (ProjectFile) -> Unit
) : RecyclerView.Adapter<FileTabAdapter.ViewHolder>() {

    private var files = listOf<ProjectFile>()
    private var labels = listOf<String>()
    private var activeIndex = 0

    /** [newFiles] são os separadores abertos (não todos os ficheiros do projeto). */
    fun submitList(newFiles: List<ProjectFile>, active: Int) {
        files = newFiles
        activeIndex = active
        // Nomes repetidos em pastas diferentes mostram o caminho completo
        val counts = newFiles.groupingBy { it.baseName }.eachCount()
        labels = newFiles.map { if ((counts[it.baseName] ?: 0) > 1) it.name else it.baseName }
        notifyDataSetChanged()
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): ViewHolder {
        val view = LayoutInflater.from(parent.context).inflate(R.layout.item_file_tab, parent, false)
        return ViewHolder(view)
    }

    override fun onBindViewHolder(holder: ViewHolder, position: Int) {
        val file = files[position]
        val isActive = position == activeIndex
        holder.tvName.text = labels.getOrElse(position) { file.baseName }
        holder.tvName.setTextColor(
            ContextCompat.getColor(holder.itemView.context,
                if (isActive) R.color.primary else R.color.text_muted)
        )
        holder.indicator.visibility = if (isActive) View.VISIBLE else View.INVISIBLE
        holder.icon.setImageResource(FileIcons.forName(file.baseName))
        holder.itemView.setOnClickListener { onSelect(file) }
        holder.btnClose.setOnClickListener { onClose(file) }
        holder.btnClose.visibility = if (files.size > 1) View.VISIBLE else View.GONE
    }

    override fun getItemCount() = files.size

    class ViewHolder(view: View) : RecyclerView.ViewHolder(view) {
        val tvName: TextView = view.findViewById(R.id.tv_file_name)
        val icon: ImageView = view.findViewById(R.id.iv_file_icon)
        val indicator: View = view.findViewById(R.id.active_indicator)
        val btnClose: ImageView = view.findViewById(R.id.btn_close_tab)
    }
}
