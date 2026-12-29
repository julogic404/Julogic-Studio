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

package ao.julogic.codestudio.model.apk

import ao.julogic.codestudio.model.tr
import java.io.ByteArrayOutputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder

/**
 * Edita o AndroidManifest.xml já compilado (formato binário AXML) de uma APK.
 * Só altera o que o gerador precisa: atributos existentes e remoção de elementos.
 */
class ManifestoBinario(dados: ByteArray) {

    private val textos: MutableList<String>
    private val utf8: Boolean
    private val blocos = ArrayList<ByteArray>() // tudo o que vem depois da lista de textos

    init {
        val b = ByteBuffer.wrap(dados).order(ByteOrder.LITTLE_ENDIAN)
        require(dados.size > 36 && b.getShort(0).toInt() == XML) { tr("não é um manifesto binário", "not a binary manifest") }
        val base = 8
        require(b.getShort(base).toInt() == TEXTOS) { tr("manifesto sem lista de textos", "manifest without a string list") }
        val tamanho = b.getInt(base + 4)
        val quantos = b.getInt(base + 8)
        require(b.getInt(base + 12) == 0) { tr("manifesto com estilos: não suportado", "manifest with styles: not supported") }
        utf8 = b.getInt(base + 16) and FLAG_UTF8 != 0
        val inicio = base + b.getInt(base + 20)
        textos = MutableList(quantos) { i ->
            var p = inicio + b.getInt(base + 28 + 4 * i)
            if (utf8) {
                p += if (dados[p].toInt() and 0x80 != 0) 2 else 1 // comprimento em UTF-16
                var n = dados[p++].toInt() and 0xFF
                if (n and 0x80 != 0) n = ((n and 0x7F) shl 8) or (dados[p++].toInt() and 0xFF)
                String(dados, p, n, Charsets.UTF_8)
            } else {
                var n = b.getShort(p).toInt() and 0xFFFF
                p += 2
                if (n and 0x8000 != 0) {
                    n = ((n and 0x7FFF) shl 16) or (b.getShort(p).toInt() and 0xFFFF)
                    p += 2
                }
                String(dados, p, n * 2, Charsets.UTF_16LE)
            }
        }
        var p = base + tamanho
        while (p + 8 <= dados.size) {
            val t = b.getInt(p + 4)
            require(t >= 8 && p + t <= dados.size) { tr("manifesto danificado", "damaged manifest") }
            blocos.add(dados.copyOfRange(p, p + t))
            p += t
        }
    }

    private fun le(d: ByteArray) = ByteBuffer.wrap(d).order(ByteOrder.LITTLE_ENDIAN)
    private fun tipo(d: ByteArray) = le(d).getShort(0).toInt()
    private fun nomeElemento(d: ByteArray) = textos[le(d).getInt(20)]

    /** Posição de cada atributo dentro de um elemento. */
    private fun atributos(d: ByteArray): List<Int> {
        val b = le(d)
        val inicio = 16 + b.getShort(24)
        val tamanho = b.getShort(26).toInt()
        return List(b.getShort(28).toInt()) { inicio + it * tamanho }
    }

    private fun atributo(d: ByteArray, nome: String) = atributos(d).firstOrNull { textos[le(d).getInt(it + 4)] == nome }

    private fun indice(texto: String): Int {
        val i = textos.indexOf(texto)
        if (i >= 0) return i
        textos.add(texto)
        return textos.lastIndex
    }

    private fun escrever(elemento: String, nome: String, tipoValor: Int, valor: Int, cru: Int) {
        var feito = false
        for (d in blocos) {
            if (tipo(d) != INICIO || nomeElemento(d) != elemento) continue
            val p = atributo(d, nome) ?: continue
            val b = le(d)
            b.putInt(p + 8, cru)
            b.put(p + 15, tipoValor.toByte())
            b.putInt(p + 16, valor)
            feito = true
        }
        require(feito) { tr("o modelo não tem o atributo $elemento/$nome", "the template lacks the attribute $elemento/$nome") }
    }

    fun texto(elemento: String, nome: String, valor: String) {
        val i = indice(valor)
        escrever(elemento, nome, VALOR_TEXTO, i, i)
    }

    fun inteiro(elemento: String, nome: String, valor: Int) = escrever(elemento, nome, VALOR_INTEIRO, valor, -1)

    /** Remove os `<elemento android:name="...">` cujo nome [remover] aceite (sem filhos). */
    fun removerPorNome(elemento: String, remover: (String) -> Boolean) {
        var i = 0
        while (i < blocos.size) {
            val d = blocos[i]
            if (tipo(d) == INICIO && nomeElemento(d) == elemento) {
                val p = atributo(d, "name")
                val cru = if (p == null) -1 else le(d).getInt(p + 8)
                if (cru >= 0 && remover(textos[cru])) {
                    check(i + 1 < blocos.size && tipo(blocos[i + 1]) == FIM) { tr("elemento com filhos", "element has children") }
                    blocos.removeAt(i + 1)
                    blocos.removeAt(i)
                    continue
                }
            }
            i++
        }
    }

    fun gerar(): ByteArray {
        val dadosTextos = ByteArrayOutputStream()
        val posicoes = IntArray(textos.size)
        textos.forEachIndexed { i, texto ->
            posicoes[i] = dadosTextos.size()
            if (utf8) {
                val bytes = texto.toByteArray(Charsets.UTF_8)
                for (n in intArrayOf(texto.length, bytes.size)) {
                    if (n > 0x7F) dadosTextos.write((n shr 8) or 0x80)
                    dadosTextos.write(n and 0xFF)
                }
                dadosTextos.write(bytes)
                dadosTextos.write(0)
            } else {
                dadosTextos.write(texto.length and 0xFF)
                dadosTextos.write((texto.length shr 8) and 0x7F)
                dadosTextos.write(texto.toByteArray(Charsets.UTF_16LE))
                dadosTextos.write(0)
                dadosTextos.write(0)
            }
        }
        while (dadosTextos.size() % 4 != 0) dadosTextos.write(0)

        val cabecalho = 28 + 4 * textos.size
        val tamanhoTextos = cabecalho + dadosTextos.size()
        val total = 8 + tamanhoTextos + blocos.sumOf { it.size }
        val saida = ByteBuffer.allocate(total).order(ByteOrder.LITTLE_ENDIAN)
        saida.putShort(XML.toShort()).putShort(8).putInt(total)
        saida.putShort(TEXTOS.toShort()).putShort(28).putInt(tamanhoTextos)
        saida.putInt(textos.size).putInt(0).putInt(if (utf8) FLAG_UTF8 else 0).putInt(cabecalho).putInt(0)
        posicoes.forEach { saida.putInt(it) }
        saida.put(dadosTextos.toByteArray())
        blocos.forEach { saida.put(it) }
        return saida.array()
    }

    private companion object {
        const val XML = 0x0003
        const val TEXTOS = 0x0001
        const val INICIO = 0x0102
        const val FIM = 0x0103
        const val FLAG_UTF8 = 0x100
        const val VALOR_TEXTO = 0x03
        const val VALOR_INTEIRO = 0x10
    }
}
