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
import org.json.JSONObject
import java.io.File
import java.io.FilterOutputStream
import java.io.OutputStream
import java.util.zip.CRC32
import java.util.zip.ZipEntry
import java.util.zip.ZipFile
import java.util.zip.ZipOutputStream

data class OpcoesApk(
    val nome: String,
    val pacote: String,
    val versao: String,
    val codigo: Int,
    val minSdk: Int,
    val alvoSdk: Int,
    val permissoes: Set<String>, // nomes curtos: INTERNET, CAMERA, ...
    val orientacao: String = "auto", // auto | vertical | horizontal
    val ecraInteiro: Boolean = false,
    val ecraLigado: Boolean = false,
    val inicio: String = "index.html"
)

/** Um ficheiro do projeto: vem do editor (texto) ou do disco. */
class FicheiroApk(val caminho: String, val abrir: () -> ByteArray)

object GeradorApk {

    private val PACOTE = Regex("[a-zA-Z][a-zA-Z0-9_]*(\\.[a-zA-Z][a-zA-Z0-9_]*)+")
    private val RESERVADAS = setOf(
        "abstract", "assert", "boolean", "break", "byte", "case", "catch", "char", "class", "const",
        "continue", "default", "do", "double", "else", "enum", "extends", "final", "finally", "float",
        "for", "goto", "if", "implements", "import", "instanceof", "int", "interface", "long", "native",
        "new", "package", "private", "protected", "public", "return", "short", "static", "strictfp",
        "super", "switch", "synchronized", "this", "throw", "throws", "transient", "try", "void",
        "volatile", "while"
    )

    /** Null se estiver tudo bem; senão, a razão. */
    fun validar(o: OpcoesApk): String? = when {
        o.nome.isBlank() -> tr("Indique o nome da app", "Enter the app name")
        !PACOTE.matches(o.pacote) || o.pacote.split('.').any { it in RESERVADAS } ->
            tr("Pacote inválido (ex.: ao.julogic.minhaapp)", "Invalid package (e.g. ao.julogic.myapp)")
        o.versao.isBlank() -> tr("Indique a versão", "Enter the version")
        o.codigo < 1 -> tr("O código da versão começa em 1", "Version code starts at 1")
        o.minSdk < 21 || o.alvoSdk < o.minSdk -> tr("API mínima e alvo incompatíveis", "Incompatible minimum and target API")
        else -> null
    }

    private class Contador(saida: OutputStream) : FilterOutputStream(saida) {
        var total = 0L
        override fun write(b: Int) { out.write(b); total++ }
        override fun write(b: ByteArray, off: Int, len: Int) { out.write(b, off, len); total += len }
    }

    /** Copia o [modelo], troca manifesto e ícone e junta o projeto. O resultado fica por assinar. */
    fun gerar(
        modelo: File,
        saida: File,
        o: OpcoesApk,
        ficheiros: List<FicheiroApk>,
        icone: ByteArray?,
        /** Chamado antes de cada ficheiro do projeto; lançar uma exceção aqui interrompe. */
        aoJuntar: (indice: Int, caminho: String, bytes: Int) -> Unit = { _, _, _ -> }
    ) {
        validar(o)?.let { throw IllegalArgumentException(it) }
        require(ficheiros.any { it.caminho == o.inicio }) { tr("Falta a página inicial ${o.inicio}", "Missing home page ${o.inicio}") }
        val contador = Contador(saida.outputStream().buffered())
        ZipFile(modelo).use { zip ->
            ZipOutputStream(contador).use { novo ->
                fun juntar(nome: String, dados: ByteArray, guardado: Boolean = false) {
                    val entrada = ZipEntry(nome)
                    entrada.time = 1_600_000_000_000L
                    if (guardado) {
                        entrada.method = ZipEntry.STORED
                        entrada.size = dados.size.toLong()
                        entrada.compressedSize = dados.size.toLong()
                        entrada.crc = CRC32().apply { update(dados) }.value
                        // O Android exige os dados sem compressão alinhados a 4 bytes
                        novo.flush()
                        val inicioDados = contador.total + 30 + nome.toByteArray().size
                        var folga = ((4 - inicioDados % 4) % 4).toInt()
                        if (folga != 0) {
                            folga += 4 // um campo extra tem pelo menos 4 bytes
                            entrada.extra = ByteArray(folga).also {
                                it[0] = 0x35; it[1] = 0xD9.toByte(); it[2] = (folga - 4).toByte()
                            }
                        }
                    }
                    novo.putNextEntry(entrada)
                    novo.write(dados)
                    novo.closeEntry()
                }

                for (e in zip.entries()) {
                    val nome = e.name
                    if (e.isDirectory || nome.startsWith("META-INF/") || nome.startsWith("assets/www/") ||
                        nome == "assets/julogic/config.json"
                    ) continue
                    var dados = zip.getInputStream(e).use { it.readBytes() }
                    if (nome == "AndroidManifest.xml") dados = manifesto(dados, o)
                    // O modelo só tem uma imagem: o ícone
                    if (icone != null && nome.startsWith("res/") && nome.endsWith(".png")) dados = icone
                    juntar(nome, dados, guardado = e.method == ZipEntry.STORED || nome == "resources.arsc")
                }
                val config = JSONObject()
                    .put("inicio", o.inicio)
                    .put("orientacao", o.orientacao)
                    .put("ecraInteiro", o.ecraInteiro)
                    .put("ecraLigado", o.ecraLigado)
                juntar("assets/julogic/config.json", config.toString().toByteArray())
                ficheiros.forEachIndexed { i, f ->
                    val dados = f.abrir()
                    aoJuntar(i, f.caminho, dados.size)
                    juntar("assets/www/${f.caminho}", dados)
                }
            }
        }
    }

    private fun manifesto(original: ByteArray, o: OpcoesApk): ByteArray {
        val m = ManifestoBinario(original)
        m.texto("manifest", "package", o.pacote)
        m.texto("manifest", "versionName", o.versao)
        m.inteiro("manifest", "versionCode", o.codigo)
        m.inteiro("uses-sdk", "minSdkVersion", o.minSdk)
        m.inteiro("uses-sdk", "targetSdkVersion", o.alvoSdk)
        m.texto("application", "label", o.nome)
        val manter = o.permissoes.toMutableSet()
        if ("RECORD_AUDIO" in manter) manter += "MODIFY_AUDIO_SETTINGS"
        if ("ACCESS_FINE_LOCATION" in manter) manter += "ACCESS_COARSE_LOCATION"
        m.removerPorNome("uses-permission") { it.substringAfterLast('.') !in manter }
        return m.gerar()
    }
}
