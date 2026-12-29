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

import java.io.File
import java.io.IOException

/** Operações sobre pastas do explorador de projetos (apenas java.io). */
object ProjectFolders {

    /** true se [pasta] é [base] ou está dentro dela. */
    fun dentroDe(pasta: File, base: File): Boolean {
        val p = pasta.canonicalPath
        val b = base.canonicalPath
        return p == b || p.startsWith(b + File.separator)
    }

    /**
     * Pastas que a app nunca renomeia nem apaga: a raiz do armazenamento, as pastas de topo
     * (Download, Documents, DCIM, Android, ...) e a própria pasta dos projetos.
     */
    fun protegida(pasta: File, armazenamento: File, projetos: File): Boolean {
        val p = pasta.canonicalFile
        return p == armazenamento.canonicalFile ||
            p.parentFile == armazenamento.canonicalFile ||
            p == projetos.canonicalFile
    }

    /** "nome", "nome-copia", "nome-copia-2", ... o primeiro que não exista em [destino]. */
    fun nomeLivre(destino: File, nome: String): File {
        var alvo = File(destino, nome)
        var n = 1
        while (alvo.exists()) {
            alvo = File(destino, if (n == 1) "$nome-copia" else "$nome-copia-$n")
            n++
        }
        return alvo
    }

    /** Copia [origem] para dentro de [destino] sem nunca sobrescrever. Não segue ligações simbólicas. */
    fun copiar(origem: File, destino: File): File {
        if (!origem.isDirectory) throw IOException(tr("A pasta de origem não existe", "The source folder does not exist"))
        if (dentroDe(destino, origem)) throw IOException(tr("Não é possível copiar uma pasta para dentro dela própria", "A folder cannot be copied into itself"))
        val alvo = nomeLivre(destino, origem.name)
        copiarConteudo(origem, alvo)
        return alvo
    }

    /** Copia o conteúdo de [origem] para a pasta nova [alvo]. */
    fun copiarConteudo(origem: File, alvo: File) {
        if (!alvo.mkdirs() && !alvo.isDirectory) throw IOException(tr("Não foi possível criar ${alvo.name}", "Could not create ${alvo.name}"))
        val filhos = origem.listFiles() ?: throw IOException(tr("Sem acesso a ${origem.name}", "No access to ${origem.name}"))
        for (filho in filhos) {
            if (ligacao(filho)) continue
            val destino = File(alvo, filho.name)
            if (filho.isDirectory) copiarConteudo(filho, destino) else filho.copyTo(destino)
        }
    }

    fun ligacao(f: File): Boolean {
        val pai = f.parentFile ?: return false
        return File(pai.canonicalFile, f.name).let { it.canonicalFile != it.absoluteFile }
    }
}
