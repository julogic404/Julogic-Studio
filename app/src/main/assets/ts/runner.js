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

/*
 * Transforma TypeScript/JSX em JavaScript para o preview (como o servidor de desenvolvimento do Vite):
 *  - remove tipos (ts.transpileModule, sem verificação de tipos);
 *  - reescreve imports: relativos sem extensão, aliases do tsconfig, CSS/JSON/assets (módulos virtuais
 *    /@m/...), pacotes de package.json (via esm.sh);
 *  - import.meta.env / import.meta.hot.
 *
 * API: window.__jlTransform(jsonString) -> jsonString
 *   pedido:   { key, path, code, project? }   project = { paths, deps, tsconfig } (só quando muda a chave)
 *   resposta: { ok: true, code } | { ok: false, error }
 */
(function () {
  'use strict';
  var ts = window.ts;

  var state = { key: null, pathSet: null, lowerSet: null, deps: {}, paths: [], baseUrl: '', options: {} };

  var SCRIPT_EXT = { ts: 1, tsx: 1, mts: 1, cts: 1, js: 1, jsx: 1, mjs: 1, cjs: 1 };
  var TRY_EXT = ['.ts', '.tsx', '.mts', '.js', '.jsx', '.mjs', '.json'];

  function ext(p) {
    var i = p.lastIndexOf('.');
    var s = p.lastIndexOf('/');
    return i > s ? p.slice(i + 1).toLowerCase() : '';
  }

  function normalize(p) {
    var out = [];
    p.split('/').forEach(function (s) {
      if (!s || s === '.') return;
      if (s === '..') out.pop(); else out.push(s);
    });
    return out.join('/');
  }

  function dirname(p) {
    var i = p.lastIndexOf('/');
    return i < 0 ? '' : p.slice(0, i);
  }

  function has(p) {
    return state.pathSet.has(p) ? p : (state.lowerSet.get(p.toLowerCase()) || null);
  }

  function resolveFile(base) {
    var r = has(base);
    if (r) return r;
    // import './x.js' que na verdade é x.ts (estilo ESM do TypeScript)
    var m = /\.(m?js|jsx)$/.exec(base);
    if (m) {
      var stem = base.slice(0, base.length - m[0].length);
      var alt = ['.ts', '.tsx', '.mts'];
      for (var a = 0; a < alt.length; a++) { r = has(stem + alt[a]); if (r) return r; }
    }
    for (var i = 0; i < TRY_EXT.length; i++) { r = has(base + TRY_EXT[i]); if (r) return r; }
    for (var j = 0; j < TRY_EXT.length; j++) { r = has(base + '/index' + TRY_EXT[j]); if (r) return r; }
    return null;
  }

  function urlPath(p) {
    return '/' + p.split('/').map(encodeURIComponent).join('/');
  }

  /** Para onde aponta um import que resolveu para o ficheiro [found]. */
  function targetUrl(found, query) {
    var e = ext(found);
    var q = '&' + query + '&';
    if (q.indexOf('&raw&') >= 0) return '/@m/raw' + urlPath(found);
    if (q.indexOf('&url&') >= 0) return '/@m/url' + urlPath(found);
    if (SCRIPT_EXT[e]) return urlPath(found);
    if (e === 'css') return '/@m/css' + urlPath(found);
    if (e === 'json') return '/@m/json' + urlPath(found);
    return '/@m/url' + urlPath(found); // imagens, fontes, áudio...: o import devolve o URL
  }

  function bareToUrl(spec) {
    var parts = spec.split('/');
    var name = spec[0] === '@' ? parts.slice(0, 2).join('/') : parts[0];
    var sub = spec.slice(name.length);
    var ver = state.deps[name];
    if (ver === undefined) return null;
    if (/^(workspace:|file:|link:|git|github:|http)/.test(ver)) return null;
    var v = (ver === '*' || ver === 'latest' || ver === '') ? '' : '@' + ver;
    return 'https://esm.sh/' + name + v + sub;
  }

  function aliasTarget(base) {
    for (var i = 0; i < state.paths.length; i++) {
      var pat = state.paths[i].pattern;
      var star = pat.indexOf('*');
      if (star < 0) {
        if (base === pat) return normalize(state.baseUrl + '/' + state.paths[i].targets[0]);
      } else {
        var pre = pat.slice(0, star), post = pat.slice(star + 1);
        if (base.length >= pre.length + post.length && base.indexOf(pre) === 0 &&
            base.slice(base.length - post.length) === post) {
          var rest = base.slice(pre.length, base.length - post.length);
          for (var t = 0; t < state.paths[i].targets.length; t++) {
            var cand = normalize(state.baseUrl + '/' + state.paths[i].targets[t].replace('*', rest));
            if (resolveFile(cand)) return cand;
          }
        }
      }
    }
    return null;
  }

  function rewrite(spec, importer) {
    var q = spec.indexOf('?');
    var base = q < 0 ? spec : spec.slice(0, q);
    var query = q < 0 ? '' : spec.slice(q + 1);
    if (/^([a-z][a-z0-9+.-]*:|\/\/)/i.test(base)) return spec; // https:, data:, blob:, node:...

    var target = null;
    if (base.charAt(0) === '.') {
      target = normalize(dirname(importer) + '/' + base);
    } else if (base.charAt(0) === '/') {
      target = normalize(base);
    } else {
      target = aliasTarget(base);
      if (target === null) {
        var cdn = bareToUrl(base);
        return cdn === null ? spec : cdn + (query ? '?' + query : '');
      }
    }
    var found = resolveFile(target) || (base.charAt(0) === '/' ? resolveFile('public/' + target) : null);
    if (!found) return spec;
    return targetUrl(found, query);
  }

  function makeTransformer(importer, flags) {
    return function (context) {
      var f = ts.factory;
      function visit(node) {
        if ((ts.isImportDeclaration(node) || ts.isExportDeclaration(node)) &&
            node.moduleSpecifier && ts.isStringLiteral(node.moduleSpecifier)) {
          var r = rewrite(node.moduleSpecifier.text, importer);
          if (r !== node.moduleSpecifier.text) {
            var lit = f.createStringLiteral(r);
            if (ts.isImportDeclaration(node)) {
              return f.updateImportDeclaration(node, node.modifiers, node.importClause, lit, node.attributes);
            }
            return f.updateExportDeclaration(node, node.modifiers, node.isTypeOnly, node.exportClause, lit, node.attributes);
          }
        } else if (ts.isCallExpression(node) && node.expression.kind === ts.SyntaxKind.ImportKeyword &&
                   node.arguments.length >= 1 && ts.isStringLiteralLike(node.arguments[0])) {
          var r2 = rewrite(node.arguments[0].text, importer);
          if (r2 !== node.arguments[0].text) {
            var args = [f.createStringLiteral(r2)].concat(node.arguments.slice(1));
            return f.updateCallExpression(node, node.expression, node.typeArguments, args);
          }
        } else if (ts.isPropertyAccessExpression(node) && ts.isMetaProperty(node.expression) &&
                   node.expression.keywordToken === ts.SyntaxKind.ImportKeyword) {
          if (node.name.text === 'env') {
            flags.env = true;
            return f.createPropertyAccessExpression(f.createIdentifier('globalThis'), '__JL_ENV__');
          }
          if (node.name.text === 'hot') return f.createVoidZero();
        }
        return ts.visitEachChild(node, visit, context);
      }
      return function (sf) { return ts.visitNode(sf, visit); };
    };
  }

  function setProject(p) {
    state.pathSet = new Set(p.paths);
    state.lowerSet = new Map();
    p.paths.forEach(function (x) { state.lowerSet.set(x.toLowerCase(), x); });
    state.deps = p.deps || {};
    state.paths = [];
    state.baseUrl = '';
    var opts = {};
    if (p.tsconfig) {
      try {
        var cfg = ts.parseConfigFileTextToJson('tsconfig.json', p.tsconfig);
        var co = (cfg.config && cfg.config.compilerOptions) || {};
        opts = ts.convertCompilerOptionsFromJson(co, '').options || {};
        state.baseUrl = normalize(co.baseUrl || '');
        var paths = co.paths || {};
        Object.keys(paths).forEach(function (k) { state.paths.push({ pattern: k, targets: paths[k] }); });
      } catch (e) { opts = {}; }
    }
    // Opções que só servem para resolução/saída em disco (tratadas por nós) ou que o TS 6 marca como
    // obsoletas: removê-las evita erros que não têm nada a ver com o código do utilizador.
    ['baseUrl', 'paths', 'rootDir', 'rootDirs', 'outDir', 'outFile', 'declarationDir', 'typeRoots', 'types',
      'composite', 'incremental', 'tsBuildInfoFile', 'moduleResolution', 'moduleSuffixes', 'plugins']
      .forEach(function (k) { delete opts[k]; });
    // Estas opções são sempre as do preview, seja qual for o tsconfig
    opts.target = ts.ScriptTarget.ESNext;
    opts.module = ts.ModuleKind.ESNext;
    opts.isolatedModules = true;
    opts.allowJs = true;
    opts.checkJs = false;
    opts.noResolve = true;
    opts.sourceMap = false;
    opts.inlineSourceMap = false;
    opts.declaration = false;
    opts.noEmit = false;
    opts.noEmitOnError = false;
    if (opts.jsx === undefined || opts.jsx === ts.JsxEmit.Preserve) opts.jsx = ts.JsxEmit.ReactJSX;
    state.options = opts;
  }

  function diagText(d) {
    var msg = ts.flattenDiagnosticMessageText(d.messageText, '\n');
    if (d.file && d.start !== undefined) {
      var lc = d.file.getLineAndCharacterOfPosition(d.start);
      return d.file.fileName + ':' + (lc.line + 1) + ':' + (lc.character + 1) + ' ' + msg;
    }
    return msg;
  }

  var ENV = 'globalThis.__JL_ENV__??={DEV:true,PROD:false,MODE:"development",BASE_URL:"/",SSR:false};';

  window.__jlTransform = function (requestJson) {
    try {
      var req = JSON.parse(requestJson);
      if (req.project) { setProject(req.project); state.key = req.key; }
      if (!state.pathSet) return JSON.stringify({ ok: false, error: 'projeto não definido' });

      var flags = { env: false };
      var result = ts.transpileModule(req.code, {
        compilerOptions: state.options,
        fileName: req.path,
        reportDiagnostics: true,
        transformers: { after: [makeTransformer(req.path, flags)] }
      });
      // Só erros de sintaxe do ficheiro (têm `file`); avisos de opções não são problema do utilizador
      var errors = (result.diagnostics || []).filter(function (d) {
        return d.category === ts.DiagnosticCategory.Error && d.file;
      });
      if (errors.length) {
        return JSON.stringify({ ok: false, error: errors.slice(0, 3).map(function (d) { return diagText(d); }).join('\n') });
      }
      // O cabeçalho vai na MESMA linha que o código, para não deslocar linhas
      return JSON.stringify({ ok: true, code: (flags.env ? ENV : '') + result.outputText });
    } catch (e) {
      return JSON.stringify({ ok: false, error: String(e && e.stack ? e.stack : e) });
    }
  };

  window.__jlReady = true;
})();
