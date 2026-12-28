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

import android.content.Context
import android.graphics.Color
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.ArrayAdapter
import android.widget.Filter
import android.widget.ImageView
import android.widget.TextView
import ao.julogic.codestudio.R
import ao.julogic.codestudio.model.SuggestionItem
import ao.julogic.codestudio.model.SuggestionKind
import ao.julogic.codestudio.util.AppDialog


class TagSuggestionAdapter(
    context: Context,
    initial: List<SuggestionItem>
) : ArrayAdapter<SuggestionItem>(context, 0, initial.toMutableList()) {

    private var allItems: List<SuggestionItem> = initial
    private var filtered = initial.toMutableList()

    /** Replace the entire suggestion list (used to swap context: tag → attr → value). */
    fun setItems(items: List<SuggestionItem>) {
        allItems = items
        filtered = items.toMutableList()
        notifyDataSetChanged()
    }

    override fun getCount() = filtered.size
    override fun getItem(position: Int): SuggestionItem? = filtered.getOrNull(position)

    override fun getView(position: Int, convertView: View?, parent: ViewGroup): View {
        val view = convertView ?: LayoutInflater.from(context)
            .inflate(R.layout.item_tag_suggestion, parent, false)

        val item = filtered.getOrNull(position) ?: return view
        val tvLabel = view.findViewById<TextView>(R.id.tv_tag_name)
        val tvDesc = view.findViewById<TextView>(R.id.tv_description)
        val tvBadge = view.findViewById<TextView>(R.id.tv_kind_badge)
        val swatch = view.findViewById<View>(R.id.color_swatch)
        val info = view.findViewById<ImageView>(R.id.iv_info)

        tvLabel.text = item.label
        tvDesc.text = if (item.category != null) {
            "${item.category} · ${item.description}"
        } else {
            item.description
        }
        tvBadge.text = item.kind.badge
        tvBadge.setBackgroundColor(item.kind.color)

        val hex = item.colorHex
        if (hex != null) {
            swatch.visibility = View.VISIBLE
            try { swatch.setBackgroundColor(Color.parseColor(hex)) } catch (_: Exception) {}
        } else {
            swatch.visibility = View.GONE
        }

        info.setOnClickListener {
            val message = buildString {
                append(item.description)
                if (item.category != null) {
                    append("\n\nCategory: ").append(item.category)
                }
                if (item.attributes.isNotEmpty()) {
                    append("\n\nAttributes:")
                    for (attr in item.attributes) {
                        append("\n  • ")
                            .append(attr.name)
                            .append(" : ")
                            .append(attr.type.label)
                            .append(" — ")
                            .append(attr.description)
                    }
                }
            }
            AppDialog.builder(context)
                .setTitle("${item.kind.badge}  ${item.label}")
                .setMessage(message)
                .setPositiveButton("OK", null)
                .show()
        }
        return view
    }

    override fun getFilter(): Filter = object : Filter() {
        override fun performFiltering(constraint: CharSequence?): FilterResults {
            // AutoCompleteTextView passes the entire editor content as the constraint.
            // Extract just the last identifier-like token the user is currently typing,
            // otherwise the fuzzy filter would try to match the whole document and
            // return nothing.
            val raw = constraint?.toString() ?: ""
            val tail = raw.takeLastWhile {
                it.isLetterOrDigit() || it == '-' || it == '_' || it == '$' || it == '.'
            }
            val query = tail.lowercase()

            fun matches(q: String): List<SuggestionItem> =
                allItems.asSequence()
                    .mapNotNull { item ->
                        val score = fuzzyScore(q, item.label.lowercase())
                        if (score > Int.MIN_VALUE) item to score else null
                    }
                    .sortedWith(
                        compareByDescending<Pair<SuggestionItem, Int>> { it.second }
                            .thenBy { it.first.label.length }
                            .thenBy { it.first.label }
                    )
                    .map { it.first }
                    .toList()

            val results: List<SuggestionItem> = if (query.isEmpty()) {
                allItems
            } else {
                matches(query)
                    .ifEmpty { matches(query.substringAfterLast('.')) } // membro: "obj.par"
                    .ifEmpty { allItems } // fall back to full list so dropdown still opens
            }
            return FilterResults().apply {
                values = results
                count = results.size
            }
        }


        @Suppress("UNCHECKED_CAST")
        override fun publishResults(constraint: CharSequence?, results: FilterResults?) {
            filtered = (results?.values as? List<SuggestionItem>)?.toMutableList() ?: mutableListOf()
            if (filtered.isNotEmpty()) notifyDataSetChanged() else notifyDataSetInvalidated()
        }

        override fun convertResultToString(resultValue: Any?): CharSequence {
            // Returning empty avoids AutoCompleteTextView replacing our text with the label —
            // we manage insertion manually in EditorFragment.onItemClickListener.
            return ""
        }
    }

    /**
     * Fuzzy subsequence scorer (VS Code / Sublime style).
     * Returns Int.MIN_VALUE if the query is not a subsequence of [target].
     * Higher = better:
     *  +100 if exact match
     *  +60  if target starts with query (prefix)
     *  +30  if target contains query as substring
     *  +15  per char matched right after a word boundary ('-', '_', '.', ':', ' ')
     *  +10  per consecutive char match
     *  +5   per char match at start of target
     *  +2   base per char matched
     *  -1   per gap character between matches
     *  -length penalty (shorter label wins on ties — handled in comparator)
     */
    private fun fuzzyScore(query: String, target: String): Int {
        if (query.isEmpty()) return 0
        if (query == target) return 1000
        if (query.length > target.length) return Int.MIN_VALUE

        var score = 0
        if (target.startsWith(query)) score += 60
        else if (target.contains(query)) score += 30

        var qi = 0
        var consecutive = false
        var gap = 0
        for (ti in target.indices) {
            if (qi >= query.length) break
            val qc = query[qi]
            val tc = target[ti]
            if (qc == tc) {
                score += 2
                if (ti == 0) score += 5
                if (consecutive) score += 10
                if (ti > 0) {
                    val prev = target[ti - 1]
                    if (prev == '-' || prev == '_' || prev == '.' || prev == ':' || prev == ' ') {
                        score += 15
                    }
                }
                qi++
                consecutive = true
                gap = 0
            } else {
                consecutive = false
                gap++
                score -= 1
            }
        }
        return if (qi == query.length) score else Int.MIN_VALUE
    }
}

