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

package ao.julogic.codestudio.model

/** Linha do explorador de ficheiros. */
data class TreeNode(
    val path: String,
    val name: String,
    val depth: Int,
    val isFolder: Boolean,
    /** Ficheiro editável (null para pastas e assets). */
    val file: ProjectFile? = null,
    val isAsset: Boolean = false,
    /** Nº de filhos directos (só para pastas). */
    val childCount: Int = 0
)

object ProjectTree {
    /**
     * Lista plana das linhas visíveis: em cada pasta, subpastas primeiro e depois ficheiros,
     * por ordem alfabética sem distinguir maiúsculas. Só desce em pastas que estejam em [expanded].
     */
    fun flatten(
        files: List<ProjectFile>,
        folders: Set<String>,
        assets: Set<String>,
        expanded: Set<String>
    ): List<TreeNode> {
        val allFolders = HashSet<String>()
        fun addWithParents(path: String) {
            var cur = path
            while (cur.isNotEmpty()) {
                if (!allFolders.add(cur)) break
                cur = ProjectPaths.parent(cur)
            }
        }
        for (f in files) addWithParents(ProjectPaths.parent(f.name))
        for (a in assets) addWithParents(ProjectPaths.parent(a))
        for (d in folders) addWithParents(d)

        val subFolders = HashMap<String, MutableList<String>>()
        for (d in allFolders) {
            subFolders.getOrPut(ProjectPaths.parent(d)) { ArrayList() }.add(d)
        }
        val filesByFolder = HashMap<String, MutableList<ProjectFile>>()
        for (f in files) {
            filesByFolder.getOrPut(ProjectPaths.parent(f.name)) { ArrayList() }.add(f)
        }
        val assetsByFolder = HashMap<String, MutableList<String>>()
        for (a in assets) {
            assetsByFolder.getOrPut(ProjectPaths.parent(a)) { ArrayList() }.add(a)
        }

        val out = ArrayList<TreeNode>()

        fun visit(folder: String, depth: Int) {
            val subs = (subFolders[folder] ?: ArrayList<String>())
                .sortedBy { ProjectPaths.baseName(it).lowercase() }
            for (sub in subs) {
                val count = (subFolders[sub]?.size ?: 0) +
                    (filesByFolder[sub]?.size ?: 0) +
                    (assetsByFolder[sub]?.size ?: 0)
                out.add(
                    TreeNode(
                        path = sub,
                        name = ProjectPaths.baseName(sub),
                        depth = depth,
                        isFolder = true,
                        childCount = count
                    )
                )
                if (sub in expanded) visit(sub, depth + 1)
            }
            val leaves = ArrayList<TreeNode>()
            filesByFolder[folder]?.forEach {
                leaves.add(TreeNode(it.name, it.baseName, depth, false, file = it))
            }
            assetsByFolder[folder]?.forEach {
                leaves.add(TreeNode(it, ProjectPaths.baseName(it), depth, false, isAsset = true))
            }
            leaves.sortBy { it.name.lowercase() }
            out.addAll(leaves)
        }

        visit("", 0)
        return out
    }
}
