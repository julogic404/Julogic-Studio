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

package ao.julogic.codestudio.model.apk;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.DataInputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.KeyFactory;
import java.security.KeyStore;
import java.security.MessageDigest;
import java.security.PrivateKey;
import java.security.cert.Certificate;
import java.security.cert.CertificateFactory;
import java.security.cert.X509Certificate;
import java.security.spec.PKCS8EncodedKeySpec;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** Abre chaves de assinatura JKS, PKCS12 ou BKS. O JKS é lido aqui porque o Android não o suporta. */
public final class Chaves {

    public static final class Chave {
        public final PrivateKey privada;
        public final X509Certificate[] cadeia;

        public Chave(PrivateKey privada, X509Certificate[] cadeia) {
            this.privada = privada;
            this.cadeia = cadeia;
        }
    }

    private Chaves() {}

    private static String tr(String pt, String en) {
        return ao.julogic.codestudio.model.IdiomaModelo.ingles ? en : pt;
    }

    /** [alias] e [senhaChave] podem ser null ou vazios. */
    public static Chave abrir(byte[] dados, char[] senha, String alias, char[] senhaChave) {
        if (senhaChave == null || senhaChave.length == 0) senhaChave = senha;
        boolean jks = dados.length > 24 && (dados[0] & 0xFF) == 0xFE && (dados[1] & 0xFF) == 0xED
                && (dados[2] & 0xFF) == 0xFE && (dados[3] & 0xFF) == 0xED;
        try {
            return jks ? abrirJks(dados, senha, alias, senhaChave) : abrirOutro(dados, senha, alias, senhaChave);
        } catch (IOException | GeneralSecurityException e) {
            throw new IllegalArgumentException(tr("Ficheiro inválido ou formato não suportado", "Invalid file or unsupported format"), e);
        }
    }

    public static byte[] paraPkcs12(Chave chave, char[] senha) throws IOException, GeneralSecurityException {
        KeyStore cofre = KeyStore.getInstance("PKCS12");
        cofre.load(null, null);
        cofre.setKeyEntry("julogic", chave.privada, senha, chave.cadeia);
        ByteArrayOutputStream saida = new ByteArrayOutputStream();
        cofre.store(saida, senha);
        return saida.toByteArray();
    }

    private static String escolher(List<String> nomes, String pedido) {
        if (nomes.isEmpty()) throw new IllegalArgumentException(tr("O ficheiro não tem nenhuma chave privada", "The file has no private key"));
        if (pedido != null && !pedido.trim().isEmpty()) {
            for (String n : nomes) if (n.equalsIgnoreCase(pedido.trim())) return n;
            throw new IllegalArgumentException(tr("Alias não encontrado. Existem: ", "Alias not found. Available: ") + String.join(", ", nomes));
        }
        if (nomes.size() > 1) throw new IllegalArgumentException(tr("Indique o alias: ", "Enter the alias: ") + String.join(", ", nomes));
        return nomes.get(0);
    }

    private static Chave abrirOutro(byte[] dados, char[] senha, String alias, char[] senhaChave)
            throws IOException, GeneralSecurityException {
        KeyStore cofre = null;
        for (String tipo : new String[] {"PKCS12", "BKS"}) {
            try {
                KeyStore c = KeyStore.getInstance(tipo);
                c.load(new ByteArrayInputStream(dados), senha);
                cofre = c;
                break;
            } catch (IOException | GeneralSecurityException ignorado) {
                // tenta o formato seguinte
            }
        }
        if (cofre == null) {
            throw new IllegalArgumentException(tr("Palavra-passe do ficheiro errada ou formato não suportado", "Wrong file password or unsupported format"));
        }
        List<String> nomes = new ArrayList<>();
        for (String n : Collections.list(cofre.aliases())) if (cofre.isKeyEntry(n)) nomes.add(n);
        String nome = escolher(nomes, alias);
        PrivateKey privada;
        try {
            privada = (PrivateKey) cofre.getKey(nome, senhaChave);
        } catch (GeneralSecurityException e) {
            throw new IllegalArgumentException(tr("Palavra-passe da chave errada", "Wrong key password"), e);
        }
        Certificate[] cadeia = cofre.getCertificateChain(nome);
        if (privada == null || cadeia == null) throw new IllegalArgumentException(tr("Chave sem certificado", "Key has no certificate"));
        X509Certificate[] x = new X509Certificate[cadeia.length];
        for (int i = 0; i < cadeia.length; i++) x[i] = (X509Certificate) cadeia[i];
        return new Chave(privada, x);
    }

    private static final class Entrada {
        byte[] cifrada;
        X509Certificate[] cadeia;
    }

    private static Chave abrirJks(byte[] dados, char[] senha, String alias, char[] senhaChave)
            throws IOException, GeneralSecurityException {
        int fim = dados.length - 20;
        MessageDigest sha = MessageDigest.getInstance("SHA-1");
        sha.update(new String(senha).getBytes(StandardCharsets.UTF_16BE));
        sha.update("Mighty Aphrodite".getBytes(StandardCharsets.UTF_8));
        sha.update(dados, 0, fim);
        if (!MessageDigest.isEqual(sha.digest(), Arrays.copyOfRange(dados, fim, dados.length))) {
            throw new IllegalArgumentException(tr("Palavra-passe do ficheiro errada", "Wrong file password"));
        }

        DataInputStream in = new DataInputStream(new ByteArrayInputStream(dados, 0, fim));
        in.readInt(); // marca
        int versao = in.readInt();
        int total = in.readInt();
        CertificateFactory fabrica = CertificateFactory.getInstance("X.509");
        Map<String, Entrada> chaves = new LinkedHashMap<>();
        for (int i = 0; i < total; i++) {
            int tipo = in.readInt();
            String nome = in.readUTF();
            in.readLong(); // data
            if (tipo == 1) {
                Entrada e = new Entrada();
                e.cifrada = ler(in);
                e.cadeia = new X509Certificate[in.readInt()];
                for (int c = 0; c < e.cadeia.length; c++) e.cadeia[c] = certificado(in, versao, fabrica);
                chaves.put(nome, e);
            } else {
                certificado(in, versao, fabrica);
            }
        }
        Entrada e = chaves.get(escolher(new ArrayList<>(chaves.keySet()), alias));
        if (e.cadeia.length == 0) throw new IllegalArgumentException(tr("Chave sem certificado", "Key has no certificate"));

        PKCS8EncodedKeySpec spec = new PKCS8EncodedKeySpec(decifrar(e.cifrada, senhaChave));
        String algoritmo = e.cadeia[0].getPublicKey().getAlgorithm();
        return new Chave(KeyFactory.getInstance(algoritmo).generatePrivate(spec), e.cadeia);
    }

    private static byte[] ler(DataInputStream in) throws IOException {
        int n = in.readInt();
        if (n < 0 || n > in.available()) throw new IOException(tr("JKS danificado", "Damaged JKS"));
        byte[] b = new byte[n];
        in.readFully(b);
        return b;
    }

    private static X509Certificate certificado(DataInputStream in, int versao, CertificateFactory fabrica)
            throws IOException, GeneralSecurityException {
        if (versao == 2) in.readUTF();
        return (X509Certificate) fabrica.generateCertificate(new ByteArrayInputStream(ler(in)));
    }

    /** Protecção de chaves do JKS: os dados são o último OCTET STRING do DER (sal + cifra + resumo). */
    private static byte[] decifrar(byte[] der, char[] senha) throws GeneralSecurityException {
        int[] pos = {0};
        comprimento(der, pos, 0x30);
        int algoritmo = comprimento(der, pos, 0x30);
        pos[0] += algoritmo;
        int n = comprimento(der, pos, 0x04);
        byte[] bloco = Arrays.copyOfRange(der, pos[0], pos[0] + n);

        byte[] pw = new String(senha).getBytes(StandardCharsets.UTF_16BE);
        MessageDigest sha = MessageDigest.getInstance("SHA-1");
        byte[] x = Arrays.copyOfRange(bloco, 0, 20);
        byte[] claro = new byte[n - 40];
        for (int i = 0; i < claro.length; i++) {
            if (i % 20 == 0) {
                sha.update(pw);
                x = sha.digest(x);
            }
            claro[i] = (byte) (bloco[20 + i] ^ x[i % 20]);
        }
        sha.update(pw);
        if (!MessageDigest.isEqual(sha.digest(claro), Arrays.copyOfRange(bloco, n - 20, n))) {
            throw new IllegalArgumentException(tr("Palavra-passe da chave errada", "Wrong key password"));
        }
        return claro;
    }

    private static int comprimento(byte[] der, int[] pos, int etiqueta) {
        if ((der[pos[0]++] & 0xFF) != etiqueta) throw new IllegalArgumentException(tr("Chave danificada", "Damaged key"));
        int n = der[pos[0]++] & 0xFF;
        if (n > 127) {
            int bytes = n & 0x7F;
            n = 0;
            while (bytes-- > 0) n = (n << 8) | (der[pos[0]++] & 0xFF);
        }
        return n;
    }
}
