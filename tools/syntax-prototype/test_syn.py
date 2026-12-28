# Copyright 2026 JuLogic 404
#
# Licensed under the Apache License, Version 2.0 (the "License");
# you may not use this file except in compliance with the License.
# You may obtain a copy of the License at
#
#     http://www.apache.org/licenses/LICENSE-2.0
#
# Unless required by applicable law or agreed to in writing, software
# distributed under the License is distributed on an "AS IS" BASIS,
# WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
# See the License for the specific language governing permissions and
# limitations under the License.

import random, sys
from syn import *
fails=0
def check(c,name,extra=''):
    global fails
    if not c: fails+=1
    print(('ok   ' if c else 'FALHOU'),name,(extra if not c else ''))

def lex_all(lexer,text):
    out=[]; st=0
    for ln,line in enumerate(text.split('\n')):
        st=lexer.lex(line,st,lambda a,b,t,ln=ln,line=line: out.append((ln,line[a:b],NAMES[t])))
    return out
def has(toks,txt,typ): return any(t[1]==txt and t[2]==typ for t in toks)

# ---------- JS ----------
js=JsLexer()
t=lex_all(js,'const s = "a // b"; // real\nlet n = 0x1F + 1.5e3;')
check(has(t,'const','KEYWORD') and has(t,'"a // b"','STRING') and has(t,'// real','COMMENT'),'JS: // dentro de string não é comentário')
check(not any(x[1]=='b' and x[2]=='COMMENT' for x in t),'JS: nada colorido como comentário dentro da string')
check(has(t,'0x1F','NUMBER') and has(t,'1.5e3','NUMBER'),'JS: números hex e exponencial')
t=lex_all(js,'x = a / b / c;\nr = /ab+c/gi.test(s);\nif (/[/]x/.test(y)) {}')
check(not any(x[2]=='REGEX' for x in t if x[0]==0),'JS: divisão não é regex')
check(has(t,'/ab+c/gi','REGEX') and has(t,'/[/]x/','REGEX'),'JS: regex literal (com / dentro de classe)')
t=lex_all(js,'/* abre\nainda comentário */ let a = 1;\nconst t = `linha1\nlinha2 ${x}`; f();')
check(has(t,'/* abre','COMMENT') and has(t,'ainda comentário */','COMMENT') and has(t,'let','KEYWORD'),'JS: comentário de bloco multi-linha')
check(has(t,'`linha1','STRING') and has(t,'linha2 ${x}`','STRING') and has(t,'f','FUNCTION'),'JS: template multi-linha')
t=lex_all(js,'function soma(a,b){ return a+b }\nconsole.log(obj.metodo(1), arr.length);\nclass Foo extends Bar {}')
check(has(t,'soma','FUNCTION') and has(t,'console','BUILTIN') and has(t,'log','FUNCTION') and has(t,'metodo','FUNCTION'),'JS: funções e builtins')
check(not has(t,'length','FUNCTION') and has(t,'Foo','FUNCTION'),'JS: propriedade não é função; classe declarada')
check(has(t,'return','KEYWORD') and has(t,'true','CONSTANT') is False,'JS: keywords')
t=lex_all(js,"const a = 'it\\'s'; const b = \"x\";")
check(has(t,"'it\\'s'",'STRING'),'JS: escape de aspas')
t=lex_all(js,'let u = "aberta')
check(has(t,'"aberta','STRING'),'JS: string não terminada vai até ao fim da linha')

# ---------- JSON ----------
jl=JsonLexer()
t=lex_all(jl,'{ "nome": "Ana", "idade": -3.5e2, "ok": true, "x": null }')
check(has(t,'"nome"','KEY') and has(t,'"Ana"','STRING') and has(t,'-3.5e2','NUMBER') and has(t,'true','CONSTANT'),'JSON: chaves, strings, números, constantes')

# ---------- CSS ----------
css=CssLexer()
t=lex_all(css,'.btn:hover, #id > a {\n  color: #ff00aa; margin: 10px 2.5em !important;\n  background: url("a.png") no-repeat;\n}')
check(has(t,'.btn','SELECTOR') and has(t,'#id','SELECTOR') and has(t,':hover','KEYWORD') and has(t,'a','TAG'),'CSS: selectores')
check(has(t,'color','PROPERTY') and has(t,'#ff00aa','COLOR') and has(t,'10','NUMBER') and has(t,'px','UNIT') and has(t,'!important','KEYWORD'),'CSS: propriedade, cor, número+unidade, !important')
check(has(t,'url','FUNCTION') and has(t,'"a.png"','STRING') and has(t,'no-repeat','VALUE'),'CSS: funções, strings e valores')
t=lex_all(css,'@media (min-width: 600px) {\n  .a { color: red }\n  .b:not(.c) { margin: 0 }\n}\nbody { x: y }')
check(has(t,'@media','AT_RULE') and has(t,'min-width','VALUE') and has(t,'600','NUMBER'),'CSS: prelúdio de @media')
check(has(t,'.a','SELECTOR') and has(t,'.b','SELECTOR') and has(t,'color','PROPERTY') and has(t,'margin','PROPERTY'),'CSS: regras dentro de @media')
check(has(t,'body','TAG') and has(t,'x','PROPERTY'),'CSS: volta ao nível 0 depois do @media')
t=lex_all(css,'/* c1\n c2 */ a { b: c; }')
check(has(t,'/* c1','COMMENT') and has(t,' c2 */','COMMENT') and has(t,'a','TAG'),'CSS: comentário multi-linha')
t=lex_all(css,'@font-face { font-family: "X"; src: url(x.woff2); }\n@keyframes spin { from { a: 0 } 50% { a: 1 } to { a: 2 } }')
check(has(t,'font-family','PROPERTY') and has(t,'from','TAG') and has(t,'50','NUMBER') and has(t,'%','UNIT') and has(t,'a','PROPERTY'),'CSS: @font-face e @keyframes')

# ---------- PHP ----------
ph=HtmlLexer(True)
t=lex_all(ph,'<h1><?php echo $nome; // olá ?></h1>\n<?php\nif ($x > 1) { count($a); }\n/* bloco\n fim */\n$s = "txt $v";\n?>\n<p>fim</p>')
check(has(t,'<?php','TAG') and has(t,'echo','KEYWORD') and has(t,'$nome','VARIABLE'),'PHP: ilha inline')
check(has(t,'// olá ','COMMENT') and any(x[1]=='?>' and x[2]=='TAG' for x in t if x[0]==0),'PHP: comentário // termina em ?>')
check(has(t,'if','KEYWORD') and has(t,'count','BUILTIN') and has(t,'$x','VARIABLE'),'PHP: multi-linha')
check(has(t,'/* bloco','COMMENT') and has(t,' fim */','COMMENT') and has(t,'"txt $v"','STRING'),'PHP: comentário de bloco e string')
check(has(t,'p','TAG') and has(t,'fim','PLAIN') is False,'PHP: volta ao HTML depois de ?>')

# ---------- HTML ----------
ht=HtmlLexer(False)
src='<!DOCTYPE html>\n<html>\n<head>\n<style>\n.a { color: red; }\n</style>\n<script>\nconst x = "</p>"; // c\n</script>\n</head>\n<body class="a b" data-x=1>\n<!-- c\nmulti -->\n<p>&amp; texto</p><br/>\n</body>'
t=lex_all(ht,src)
check(has(t,'<!DOCTYPE html>','DOCTYPE'),'HTML: doctype')
check(has(t,'.a','SELECTOR') and has(t,'color','PROPERTY') and has(t,'red','VALUE'),'HTML: CSS dentro de <style>')
check(has(t,'const','KEYWORD') and has(t,'"</p>"','STRING') and has(t,'// c','COMMENT'),'HTML: JS dentro de <script> (com </p> numa string)')
check(has(t,'class','ATTR_NAME') and has(t,'"a b"','ATTR_VALUE') and has(t,'data-x','ATTR_NAME') and has(t,'1','ATTR_VALUE'),'HTML: atributos, valor entre aspas e sem aspas')
check(has(t,'<!-- c','COMMENT') and has(t,'multi -->','COMMENT'),'HTML: comentário multi-linha')
check(has(t,'&amp;','ENTITY') and has(t,'p','TAG') and has(t,'body','TAG'),'HTML: entidades e tags')
check(not any(x[2]=='COMMENT' and x[0]>=13 for x in t),'HTML: estado limpo depois do comentário')
t=lex_all(ht,'<script>\nlet a = 1; /* bloco\n</script><p>x</p>\n<p class="y">')
check(has(t,'p','TAG') and any(x[0]==3 and x[1]=='p' and x[2]=='TAG' for x in t),'HTML: </script> fecha mesmo com comentário JS aberto')
t=lex_all(ht,'<a href="x\ny">l</a>')
check(has(t,'"x','ATTR_VALUE') and has(t,'y"','ATTR_VALUE') and has(t,'a','TAG'),'HTML: atributo multi-linha')
t=lex_all(ht,'<SCRIPT>var a=1</SCRIPT><p>ok</p>')
check(has(t,'var','KEYWORD') and has(t,'p','TAG'),'HTML: <SCRIPT> em maiúsculas')
t=lex_all(ht,'<header><nav></nav></header>')
check(has(t,'header','TAG') and has(t,'nav','TAG'),'HTML: header não confundido com head')

# ---------- contexto (para o autocompletar) ----------
def ctx(path,text,off=None):
    lex,lang=lexer_for_path(path)
    if lex is None: return (L_PLAIN,R_CODE)
    d=SyntaxDocument(lex)
    off=len(text) if off is None else off
    return context_at(d,lang,text,off)
check(ctx('a.html','<div>')==(L_HTML,R_CODE),'ctx: texto HTML')
check(ctx('a.html','<script>\nconst a = ')==(L_JS,R_CODE),'ctx: JS dentro de <script>')
check(ctx('a.html','<style>\n.a { col')==(L_CSS,R_CODE),'ctx: CSS dentro de <style>')
check(ctx('a.html','<script>\n// nota')==(L_JS,R_COMMENT),'ctx: comentário // em JS')
check(ctx('a.html','<script>\nlet a = "ab')==(L_JS,R_STRING),'ctx: dentro de string JS')
check(ctx('a.html','<script>\nlet a = "ab" ')==(L_JS,R_CODE),'ctx: depois de string fechada')
check(ctx('a.js','/* abc\n def')==(L_JS,R_COMMENT),'ctx: comentário de bloco aberto')
check(ctx('a.js','/* abc */')==(L_JS,R_CODE),'ctx: comentário de bloco fechado')
check(ctx('a.php','<p><?php $a = ')==(L_PHP,R_CODE),'ctx: PHP inline')
check(ctx('a.php','<p><?php echo 1 ?> <b')==(L_HTML,R_CODE),'ctx: HTML depois de ?>')
check(ctx('a.php','<?php\n// x')==(L_PHP,R_COMMENT),'ctx: comentário PHP')
check(ctx('a.html','<!-- abc')==(L_HTML,R_COMMENT),'ctx: comentário HTML')
check(ctx('a.css','/* x')==(L_CSS,R_COMMENT),'ctx: comentário CSS')
check(ctx('a.json','{ "a')==(L_JSON,R_STRING),'ctx: string JSON')
check(ctx('a.html','<script>\nlet a = 1\n</script>\n<p')==(L_HTML,R_CODE),'ctx: HTML depois de </script>')
check(ctx('a.txt','abc')==(L_PLAIN,R_CODE) and lexer_for_path('a.txt')[0] is None,'ctx: texto simples')

# ---------- incremental == completo ----------
SAMPLES={
 'a.html':['<!DOCTYPE html>\n<html>\n<head>\n<style>\n.a{color:red}\n/* c */\n</style>\n<script>\nlet a=`x\ny`; /* b\nc */ f(/re/);\n</script></head>\n<body class="a\nb"><!-- c\nd -->\n<p>&amp;</p></body></html>'],
 'a.css':['@media (a:b) {\n .x { c: d; /* e\n f */ g: h }\n @media (z) { .y { k: l } }\n}\nbody { m: n }'],
 'a.js':['const a = `t1\nt2`;\n/* c1\nc2 */\nfunction f() {\n  return /x/g.test("s");\n}\nclass A { m() { return 1 } }'],
 'a.php':['<h1><?php echo "a\nb"; /* c\nd */ ?></h1>\n<?php if ($x) { ?>\n<p class="<?php echo $c ?>">z</p>\n<?php } ?>'],
}
rnd=random.Random(1234)
FRAG=['\n','"',"'",'`','/*','*/','//','<!--','-->','<script>','</script>','<style>','</style>','{','}','<?php','?>','<p>','</p>','x','=','(',')',';',' ','\\','#',' <div class="','">']
total=0; bad=0
for path,srcs in SAMPLES.items():
    for src in srcs:
        for trial in range(250):
            lex,lang=lexer_for_path(path); doc=SyntaxDocument(lex)
            text=src; doc.update(text)
            for step in range(rnd.randint(1,4)):
                # 1-3 edições acumuladas antes de actualizar (como o debounce do editor)
                for _ in range(rnd.randint(1,3)):
                    start=rnd.randint(0,len(text)); before=rnd.randint(0,min(6,len(text)-start))
                    ins=''.join(rnd.choice(FRAG) for _ in range(rnd.randint(0,3)))
                    text=text[:start]+ins+text[start+before:]
                    doc.note_edit(start,before,len(ins))
                doc.update(text)
                ref=SyntaxDocument(lexer_for_path(path)[0]); ref.update(text)
                total+=1
                if doc.states!=ref.states or doc.starts!=ref.starts:
                    bad+=1
                    if bad<=3: print('  divergência em',path,repr(text[:80]))
check(bad==0,f'incremental == completo ({total} cenários aleatórios, {bad} divergências)')
print('\nTUDO OK' if fails==0 else f'\n{fails} FALHAS'); sys.exit(1 if fails else 0)
