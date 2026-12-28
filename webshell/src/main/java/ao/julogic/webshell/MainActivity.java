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

package ao.julogic.webshell;

import android.Manifest;
import android.app.Activity;
import android.content.Intent;
import android.content.pm.ActivityInfo;
import android.content.pm.PackageManager;
import android.graphics.Color;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.view.View;
import android.view.ViewGroup;
import android.view.Window;
import android.view.WindowInsets;
import android.view.WindowManager;
import android.webkit.GeolocationPermissions;
import android.webkit.PermissionRequest;
import android.webkit.ValueCallback;
import android.webkit.WebChromeClient;
import android.webkit.WebResourceRequest;
import android.webkit.WebResourceResponse;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.widget.FrameLayout;

import org.json.JSONObject;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/** Mostra o projeto web de assets/www como se viesse de um servidor HTTPS próprio. */
public class MainActivity extends Activity {

    private static final String HOST = "appassets.androidplatform.net";
    private static final int PEDIDO_FICHEIRO = 1;
    private static final int PEDIDO_PERMISSOES = 2;

    private WebView web;
    private JSONObject config = new JSONObject();
    private ValueCallback<Uri[]> escolha;
    private PermissionRequest pedidoWeb;
    private GeolocationPermissions.Callback pedidoLocal;
    private String origemLocal;
    private FrameLayout raiz;
    private View vistaCheia;
    private WebChromeClient.CustomViewCallback fimVistaCheia;

    @Override
    protected void onCreate(Bundle estado) {
        super.onCreate(estado);
        try {
            config = new JSONObject(new String(ler("julogic/config.json"), "UTF-8"));
        } catch (Exception ignored) {
            // sem configuração: usa os valores por omissão
        }
        String orientacao = config.optString("orientacao");
        if (orientacao.equals("vertical")) setRequestedOrientation(ActivityInfo.SCREEN_ORIENTATION_PORTRAIT);
        if (orientacao.equals("horizontal")) setRequestedOrientation(ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE);
        if (config.optBoolean("ecraLigado")) getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);

        web = new WebView(this);
        raiz = new FrameLayout(this);
        raiz.addView(web);
        setContentView(raiz);
        ajustarEcra(raiz);

        WebSettings s = web.getSettings();
        s.setJavaScriptEnabled(true);
        s.setDomStorageEnabled(true);
        s.setAllowFileAccess(false);
        s.setAllowContentAccess(false);
        s.setMediaPlaybackRequiresUserGesture(false);
        web.setWebViewClient(new Servidor());
        web.setWebChromeClient(new Pedidos());

        if (estado == null || web.restoreState(estado) == null) {
            web.loadUrl("https://" + HOST + "/" + Uri.encode(config.optString("inicio", "index.html"), "/"));
        }
    }

    private void ajustarEcra(View raiz) {
        if (config.optBoolean("ecraInteiro")) {
            getWindow().addFlags(WindowManager.LayoutParams.FLAG_FULLSCREEN);
            esconderBarras();
        } else {
            // Android 15 desenha por trás das barras: afastar o conteúdo
            raiz.setOnApplyWindowInsetsListener(new View.OnApplyWindowInsetsListener() {
                @Override
                @SuppressWarnings("deprecation")
                public WindowInsets onApplyWindowInsets(View v, WindowInsets i) {
                    v.setPadding(i.getSystemWindowInsetLeft(), i.getSystemWindowInsetTop(),
                            i.getSystemWindowInsetRight(), i.getSystemWindowInsetBottom());
                    return i.consumeSystemWindowInsets();
                }
            });
        }
    }

    @SuppressWarnings("deprecation")
    private void esconderBarras() {
        getWindow().getDecorView().setSystemUiVisibility(View.SYSTEM_UI_FLAG_FULLSCREEN
                | View.SYSTEM_UI_FLAG_HIDE_NAVIGATION | View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY
                | View.SYSTEM_UI_FLAG_LAYOUT_STABLE | View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN
                | View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION);
    }

    @Override
    public void onWindowFocusChanged(boolean foco) {
        super.onWindowFocusChanged(foco);
        if (foco && (vistaCheia != null || config.optBoolean("ecraInteiro"))) esconderBarras();
    }

    private byte[] ler(String caminho) throws IOException {
        InputStream entrada = getAssets().open(caminho);
        try {
            ByteArrayOutputStream saida = new ByteArrayOutputStream();
            byte[] bloco = new byte[16384];
            int n;
            while ((n = entrada.read(bloco)) > 0) saida.write(bloco, 0, n);
            return saida.toByteArray();
        } finally {
            entrada.close();
        }
    }

    private static String tipo(String nome) {
        String n = nome.toLowerCase(Locale.ROOT);
        String e = n.substring(n.lastIndexOf('.') + 1);
        switch (e) {
            case "html": case "htm": return "text/html";
            case "css": return "text/css";
            case "js": case "mjs": return "text/javascript";
            case "json": case "map": return "application/json";
            case "svg": return "image/svg+xml";
            case "png": return "image/png";
            case "jpg": case "jpeg": return "image/jpeg";
            case "gif": return "image/gif";
            case "webp": return "image/webp";
            case "ico": return "image/x-icon";
            case "woff": return "font/woff";
            case "woff2": return "font/woff2";
            case "ttf": return "font/ttf";
            case "mp3": return "audio/mpeg";
            case "ogg": return "audio/ogg";
            case "wav": return "audio/wav";
            case "mp4": return "video/mp4";
            case "webm": return "video/webm";
            case "wasm": return "application/wasm";
            case "txt": return "text/plain";
            default: return "application/octet-stream";
        }
    }

    private class Servidor extends WebViewClient {
        @Override
        public WebResourceResponse shouldInterceptRequest(WebView v, WebResourceRequest pedido) {
            Uri url = pedido.getUrl();
            if (!HOST.equals(url.getHost())) return null;
            String caminho = url.getPath() == null ? "" : url.getPath().replaceAll("^/+", "");
            if (caminho.isEmpty() || caminho.endsWith("/")) caminho += "index.html";
            try {
                return new WebResourceResponse(tipo(caminho), "UTF-8", getAssets().open("www/" + caminho));
            } catch (IOException e) {
                // Apps de página única: navegações sem ficheiro voltam à página inicial
                if (pedido.isForMainFrame()) {
                    try {
                        return new WebResourceResponse("text/html", "UTF-8",
                                getAssets().open("www/" + config.optString("inicio", "index.html")));
                    } catch (IOException ignored) {
                        // cai no 404
                    }
                }
                return new WebResourceResponse("text/plain", "UTF-8", 404, "Not Found", null,
                        new ByteArrayInputStream(new byte[0]));
            }
        }

        @Override
        @SuppressWarnings("deprecation")
        public boolean shouldOverrideUrlLoading(WebView v, String url) {
            Uri u = Uri.parse(url);
            if (HOST.equals(u.getHost())) return false;
            try {
                startActivity(new Intent(Intent.ACTION_VIEW, u));
            } catch (Exception ignored) {
                // nenhuma app abre este endereço
            }
            return true;
        }
    }

    /** true se já há todas; senão pede-as e responde em onRequestPermissionsResult. */
    private boolean temPermissoes(String... nomes) {
        if (Build.VERSION.SDK_INT < 23) return true;
        List<String> faltam = new ArrayList<>();
        for (String n : nomes) {
            if (checkSelfPermission(n) != PackageManager.PERMISSION_GRANTED) faltam.add(n);
        }
        if (faltam.isEmpty()) return true;
        requestPermissions(faltam.toArray(new String[0]), PEDIDO_PERMISSOES);
        return false;
    }

    /** Repõe a página depois de element.requestFullscreen(). */
    @SuppressWarnings("deprecation")
    private void sairEcraInteiro() {
        if (vistaCheia == null) return;
        ((ViewGroup) getWindow().getDecorView()).removeView(vistaCheia);
        vistaCheia = null;
        if (!config.optBoolean("ecraInteiro")) getWindow().getDecorView().setSystemUiVisibility(0);
        fimVistaCheia.onCustomViewHidden();
        fimVistaCheia = null;
    }

    private class Pedidos extends WebChromeClient {
        @Override
        public void onShowCustomView(View vista, CustomViewCallback fim) {
            if (vistaCheia != null) {
                fim.onCustomViewHidden();
                return;
            }
            vistaCheia = vista;
            fimVistaCheia = fim;
            vista.setBackgroundColor(Color.BLACK);
            ((ViewGroup) getWindow().getDecorView()).addView(vista, new FrameLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
            esconderBarras();
        }

        @Override
        public void onHideCustomView() {
            sairEcraInteiro();
        }

        @Override
        public void onPermissionRequest(PermissionRequest pedido) {
            List<String> nomes = new ArrayList<>();
            for (String r : pedido.getResources()) {
                if (PermissionRequest.RESOURCE_VIDEO_CAPTURE.equals(r)) nomes.add(Manifest.permission.CAMERA);
                if (PermissionRequest.RESOURCE_AUDIO_CAPTURE.equals(r)) nomes.add(Manifest.permission.RECORD_AUDIO);
            }
            pedidoWeb = pedido;
            if (temPermissoes(nomes.toArray(new String[0]))) responderWeb();
        }

        @Override
        public void onGeolocationPermissionsShowPrompt(String origem, GeolocationPermissions.Callback resposta) {
            pedidoLocal = resposta;
            origemLocal = origem;
            if (temPermissoes(Manifest.permission.ACCESS_FINE_LOCATION)) responderLocal();
        }

        @Override
        public boolean onShowFileChooser(WebView v, ValueCallback<Uri[]> resposta, FileChooserParams p) {
            if (escolha != null) escolha.onReceiveValue(null);
            escolha = resposta;
            try {
                startActivityForResult(p.createIntent(), PEDIDO_FICHEIRO);
            } catch (Exception e) {
                escolha = null;
                return false;
            }
            return true;
        }
    }

    private boolean concedida(String nome) {
        return Build.VERSION.SDK_INT < 23 || checkSelfPermission(nome) == PackageManager.PERMISSION_GRANTED;
    }

    private void responderWeb() {
        if (pedidoWeb == null) return;
        List<String> dar = new ArrayList<>();
        for (String r : pedidoWeb.getResources()) {
            if (PermissionRequest.RESOURCE_VIDEO_CAPTURE.equals(r) && concedida(Manifest.permission.CAMERA)) dar.add(r);
            if (PermissionRequest.RESOURCE_AUDIO_CAPTURE.equals(r) && concedida(Manifest.permission.RECORD_AUDIO)) dar.add(r);
        }
        if (dar.isEmpty()) pedidoWeb.deny();
        else pedidoWeb.grant(dar.toArray(new String[0]));
        pedidoWeb = null;
    }

    private void responderLocal() {
        if (pedidoLocal == null) return;
        boolean ok = concedida(Manifest.permission.ACCESS_FINE_LOCATION)
                || concedida(Manifest.permission.ACCESS_COARSE_LOCATION);
        pedidoLocal.invoke(origemLocal, ok, false);
        pedidoLocal = null;
    }

    @Override
    public void onRequestPermissionsResult(int codigo, String[] nomes, int[] resultados) {
        responderWeb();
        responderLocal();
    }

    @Override
    protected void onActivityResult(int codigo, int resultado, Intent dados) {
        if (codigo == PEDIDO_FICHEIRO && escolha != null) {
            escolha.onReceiveValue(WebChromeClient.FileChooserParams.parseResult(resultado, dados));
            escolha = null;
        }
    }

    @Override
    @SuppressWarnings("deprecation")
    public void onBackPressed() {
        if (vistaCheia != null) sairEcraInteiro();
        else if (web.canGoBack()) web.goBack();
        else super.onBackPressed();
    }

    @Override
    protected void onSaveInstanceState(Bundle estado) {
        super.onSaveInstanceState(estado);
        web.saveState(estado);
    }

    @Override
    protected void onPause() {
        super.onPause();
        web.onPause();
    }

    @Override
    protected void onResume() {
        super.onResume();
        web.onResume();
    }

    @Override
    protected void onDestroy() {
        web.destroy();
        super.onDestroy();
    }
}
