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

# Protótipo de referência do motor de realce (espelhado em Kotlin).
PLAIN,COMMENT,STRING,NUMBER,KEYWORD,CONSTANT,BUILTIN,FUNCTION,VARIABLE,OPERATOR,PUNCT,TAG,ATTR_NAME,ATTR_VALUE,ENTITY,DOCTYPE,SELECTOR,PROPERTY,VALUE,UNIT,COLOR,AT_RULE,REGEX,KEY = range(24)
NAMES="PLAIN COMMENT STRING NUMBER KEYWORD CONSTANT BUILTIN FUNCTION VARIABLE OPERATOR PUNCT TAG ATTR_NAME ATTR_VALUE ENTITY DOCTYPE SELECTOR PROPERTY VALUE UNIT COLOR AT_RULE REGEX KEY".split()

def starts_with(s,i,p): return s.startswith(p,i)
def is_digit(c): return '0'<=c<='9'
def is_alpha(c): return ('a'<=c<='z') or ('A'<=c<='Z')
def is_ident_start(c): return is_alpha(c) or c=='_' or c=='$' or ord(c)>127
def is_ident_part(c): return is_ident_start(c) or is_digit(c)
def next_non_space(s,i):
    n=len(s)
    while i<n and s[i] in ' \t': i+=1
    return s[i] if i<n else ''

class OffsetSink:
    def __init__(self,sink,base): self.sink=sink; self.base=base
    def __call__(self,a,b,t): self.sink(a+self.base,b+self.base,t)

def scan_number(s,i,allow_big=True):
    n=len(s); j=i
    if s[j]=='0' and j+1<n and s[j+1] in 'xXbBoO':
        j+=2
        while j<n and (s[j].isalnum() or s[j]=='_'): j+=1
        return j
    while j<n and (is_digit(s[j]) or s[j]=='_'): j+=1
    if j<n and s[j]=='.':
        j+=1
        while j<n and (is_digit(s[j]) or s[j]=='_'): j+=1
    if j<n and s[j] in 'eE':
        k=j+1
        if k<n and s[k] in '+-': k+=1
        if k<n and is_digit(s[k]):
            j=k
            while j<n and is_digit(s[j]): j+=1
    if allow_big and j<n and s[j]=='n': j+=1
    return j

# ───────────────────────── JavaScript ─────────────────────────
JS_KEYWORDS=set("var let const function return if else for while do switch case break continue new this super class extends import export from default try catch finally throw async await yield of in typeof instanceof void delete static get set with debugger interface type enum implements private public protected readonly as is keyof namespace declare abstract".split())
JS_REGEX_BEFORE=set("return typeof instanceof in of new delete void throw case do else yield await".split())
JS_CONSTANTS=set("true false null undefined NaN Infinity".split())
JS_BUILTINS=set("console document window Array Object String Number Boolean Math Date JSON Promise Map Set WeakMap WeakSet Symbol parseInt parseFloat isNaN isFinite setTimeout setInterval clearTimeout clearInterval requestAnimationFrame alert fetch Error TypeError RegExp localStorage sessionStorage navigator location history URL FormData Intl Reflect Proxy".split())

class JsLexer:
    NORMAL,BLOCK,TEMPLATE=0,1,2
    def scan_string(self,s,i):
        q=s[i]; j=i+1; n=len(s)
        while j<n:
            c=s[j]
            if c=='\\': j+=2; continue
            if c==q: return j+1
            j+=1
        return n
    def scan_template(self,s,start):
        j=start; n=len(s)
        while j<n:
            c=s[j]
            if c=='\\': j+=2; continue
            if c=='`': return j+1
            j+=1
        return -1
    def scan_regex(self,s,i):
        n=len(s); j=i+1; in_class=False
        if j>=n: return -1
        while j<n:
            c=s[j]
            if c=='\\': j+=2; continue
            if c=='[': in_class=True
            elif c==']': in_class=False
            elif c=='/' and not in_class:
                j+=1
                while j<n and is_alpha(s[j]): j+=1
                return j
            j+=1
        return -1
    def lex(self,line,state,sink):
        n=len(line); i=0; mode=state&3
        def emit(a,b,t):
            if sink is not None and b>a: sink(a,b,t)
        if mode==self.BLOCK:
            j=line.find('*/')
            if j<0: emit(0,n,COMMENT); return self.BLOCK
            emit(0,j+2,COMMENT); i=j+2
        elif mode==self.TEMPLATE:
            j=self.scan_template(line,0)
            if j<0: emit(0,n,STRING); return self.TEMPLATE
            emit(0,j,STRING); i=j
        regex_ok=True; prev_dot=False; after_decl=False
        while i<n:
            c=line[i]
            if c==' ' or c=='\t' or c=='\r': i+=1; continue
            if c=='/' and i+1<n and line[i+1]=='/': emit(i,n,COMMENT); return 0
            if c=='/' and i+1<n and line[i+1]=='*':
                j=line.find('*/',i+2)
                if j<0: emit(i,n,COMMENT); return self.BLOCK
                emit(i,j+2,COMMENT); i=j+2; continue
            if c=='"' or c=="'":
                j=self.scan_string(line,i); emit(i,j,STRING); i=j; regex_ok=False; prev_dot=False; after_decl=False; continue
            if c=='`':
                j=self.scan_template(line,i+1)
                if j<0: emit(i,n,STRING); return self.TEMPLATE
                emit(i,j,STRING); i=j; regex_ok=False; prev_dot=False; after_decl=False; continue
            if c=='/' and regex_ok:
                j=self.scan_regex(line,i)
                if j>0: emit(i,j,REGEX); i=j; regex_ok=False; prev_dot=False; continue
            if is_digit(c) or (c=='.' and i+1<n and is_digit(line[i+1])):
                j=scan_number(line,i); emit(i,j,NUMBER); i=j; regex_ok=False; prev_dot=False; after_decl=False; continue
            if is_ident_start(c) or (c=='#' and i+1<n and is_ident_start(line[i+1])):
                j=i+1
                while j<n and is_ident_part(line[j]): j+=1
                word=line[i:j]; calls=next_non_space(line,j)=='('
                if prev_dot:
                    t=FUNCTION if calls else PLAIN; regex_ok=False; after_decl=False
                elif after_decl:
                    t=FUNCTION; regex_ok=False; after_decl=False
                elif word in JS_KEYWORDS:
                    t=KEYWORD; regex_ok=word in JS_REGEX_BEFORE; after_decl=word in ('function','class')
                elif word in JS_CONSTANTS:
                    t=CONSTANT; regex_ok=False; after_decl=False
                elif word in JS_BUILTINS:
                    t=BUILTIN; regex_ok=False; after_decl=False
                elif calls:
                    t=FUNCTION; regex_ok=False; after_decl=False
                else:
                    t=PLAIN; regex_ok=False; after_decl=False
                emit(i,j,t); i=j; prev_dot=False; continue
            if c in '(){}[];,.':
                emit(i,i+1,PUNCT); i+=1
                regex_ok = c in '(,;{['
                prev_dot = (c=='.'); after_decl=False
                continue
            if c in '+-*/%=<>!&|^~?:':
                j=i+1
                while j<n and line[j] in '+-*/%=<>!&|^~?:' and not (line[j]=='/' and j+1<n and line[j+1] in '/*'): j+=1
                emit(i,j,OPERATOR); i=j; regex_ok=True; prev_dot=False; after_decl=False; continue
            i+=1; regex_ok=False; prev_dot=False
        return 0

# ───────────────────────── JSON ─────────────────────────
class JsonLexer:
    def lex(self,line,state,sink):
        n=len(line); i=0
        def emit(a,b,t):
            if sink is not None and b>a: sink(a,b,t)
        while i<n:
            c=line[i]
            if c in ' \t\r': i+=1; continue
            if c=='/' and i+1<n and line[i+1]=='/': emit(i,n,COMMENT); return 0
            if c=='"':
                j=i+1
                while j<n:
                    if line[j]=='\\': j+=2; continue
                    if line[j]=='"': j+=1; break
                    j+=1
                if j>n: j=n
                emit(i,j,KEY if next_non_space(line,j)==':' else STRING); i=j; continue
            if is_digit(c) or (c=='-' and i+1<n and is_digit(line[i+1])):
                j=scan_number(line,i+1 if c=='-' else i,False); emit(i,j,NUMBER); i=j; continue
            if is_alpha(c):
                j=i+1
                while j<n and is_alpha(line[j]): j+=1
                w=line[i:j]; emit(i,j,CONSTANT if w in ('true','false','null') else PLAIN); i=j; continue
            if c in '{}[],:': emit(i,i+1,PUNCT)
            i+=1
        return 0

# ───────────────────────── CSS ─────────────────────────
CSS_LIST_AT=set("media supports layer container document keyframes -webkit-keyframes -moz-keyframes scope starting-style".split())
C_COMMENT=1; C_VALUE=2; C_PENDING=4; C_PRELUDE=8; C_DEPTH_SHIFT=4; C_MASK_SHIFT=7
def css_ident_char(c): return is_alpha(c) or is_digit(c) or c=='-' or c=='_' or ord(c)>127
class CssLexer:
    def lex(self,line,state,sink):
        n=len(line); i=0
        def emit(a,b,t):
            if sink is not None and b>a: sink(a,b,t)
        comment=state&C_COMMENT; in_value=(state&C_VALUE)!=0; pending=(state&C_PENDING)!=0; prelude=(state&C_PRELUDE)!=0
        depth=(state>>C_DEPTH_SHIFT)&7; mask=(state>>C_MASK_SHIFT)&127
        def pack():
            return (C_COMMENT if comment else 0)|(C_VALUE if in_value else 0)|(C_PENDING if pending else 0)|(C_PRELUDE if prelude else 0)|(depth<<C_DEPTH_SHIFT)|(mask<<C_MASK_SHIFT)
        if comment:
            j=line.find('*/')
            if j<0: emit(0,n,COMMENT); return pack()
            emit(0,j+2,COMMENT); i=j+2; comment=0
        in_attr=False
        while i<n:
            c=line[i]
            if c in ' \t\r': i+=1; continue
            if c=='/' and i+1<n and line[i+1]=='*':
                j=line.find('*/',i+2)
                if j<0: emit(i,n,COMMENT); comment=1; return pack()
                emit(i,j+2,COMMENT); i=j+2; continue
            if c=='"' or c=="'":
                j=i+1
                while j<n:
                    if line[j]=='\\': j+=2; continue
                    if line[j]==c: j+=1; break
                    j+=1
                if j>n: j=n
                emit(i,j,STRING); i=j; continue
            if c=='{':
                emit(i,i+1,PUNCT); i+=1
                depth=min(depth+1,7)
                if pending: mask|=(1<<(depth-1))
                else: mask&=~(1<<(depth-1))
                pending=False; prelude=False; in_value=False; continue
            if c=='}':
                emit(i,i+1,PUNCT); i+=1
                if depth>0: mask&=~(1<<(depth-1)); depth-=1
                pending=False; prelude=False; in_value=False; continue
            if c==';':
                emit(i,i+1,PUNCT); i+=1; pending=False; prelude=False; in_value=False; continue
            if c=='@':
                j=i+1
                while j<n and css_ident_char(line[j]): j+=1
                emit(i,j,AT_RULE); name=line[i+1:j].lower()
                prelude=True
                if name in CSS_LIST_AT: pending=True
                i=j; continue
            decl = depth>0 and not ((mask>>(depth-1))&1)
            if decl and not prelude and not in_value:
                if css_ident_char(c) and c!=' ':
                    j=i
                    while j<n and css_ident_char(line[j]): j+=1
                    emit(i,j,PROPERTY); i=j; continue
                if c==':': emit(i,i+1,PUNCT); in_value=True; i+=1; continue
                emit(i,i+1,PUNCT); i+=1; continue
            if decl and in_value or prelude:
                if c=='#' and not prelude:
                    j=i+1
                    while j<n and (is_digit(line[j]) or 'a'<=line[j].lower()<='f'): j+=1
                    if 4<=j-i<=9: emit(i,j,COLOR); i=j; continue
                if is_digit(c) or (c=='.' and i+1<n and is_digit(line[i+1])) or (c in '+-' and i+1<n and (is_digit(line[i+1]) or (line[i+1]=='.' and i+2<n and is_digit(line[i+2])))):
                    j=i+1
                    while j<n and (is_digit(line[j]) or line[j]=='.'): j+=1
                    emit(i,j,NUMBER); k=j
                    while k<n and (is_alpha(line[k]) or line[k]=='%'): k+=1
                    emit(j,k,UNIT); i=k; continue
                if c=='!':
                    j=i+1
                    while j<n and is_alpha(line[j]): j+=1
                    emit(i,j,KEYWORD); i=j; continue
                if css_ident_char(c):
                    j=i
                    while j<n and css_ident_char(line[j]): j+=1
                    emit(i,j,FUNCTION if j<n and line[j]=='(' else VALUE); i=j; continue
                emit(i,i+1,PUNCT); i+=1; continue
            # contexto de selector
            if c=='.' or c=='#':
                j=i+1
                while j<n and css_ident_char(line[j]): j+=1
                if j>i+1: emit(i,j,SELECTOR); i=j; continue
                emit(i,i+1,PUNCT); i+=1; continue
            if c==':':
                j=i
                while j<n and line[j]==':': j+=1
                k=j
                while k<n and css_ident_char(line[k]): k+=1
                emit(i,k,KEYWORD); i=k if k>i else i+1; continue
            if c=='[': emit(i,i+1,PUNCT); in_attr=True; i+=1; continue
            if c==']': emit(i,i+1,PUNCT); in_attr=False; i+=1; continue
            if c in '>+~,*=|^$': emit(i,i+1,OPERATOR); i+=1; continue
            if css_ident_char(c):
                j=i
                while j<n and css_ident_char(line[j]): j+=1
                if is_digit(c):
                    k=j
                    emit(i,j,NUMBER)
                    if k<n and line[k]=='%': emit(k,k+1,UNIT); j=k+1
                    i=j; continue
                emit(i,j,ATTR_NAME if in_attr else TAG); i=j; continue
            emit(i,i+1,PUNCT); i+=1
        return pack()

# ───────────────────────── PHP (só código) ─────────────────────────
PHP_KEYWORDS=set("abstract and array as break callable case catch class clone const continue declare default do echo else elseif empty enddeclare endfor endforeach endif endswitch endwhile eval exit die extends final finally fn for foreach function global goto if implements include include_once instanceof insteadof interface isset list match namespace new or print private protected public readonly require require_once return static switch throw trait try unset use var while xor yield self parent".split())
PHP_CONSTANTS=set("true false null".split())
PHP_BUILTINS=set("strlen count array_map array_filter array_keys array_values array_merge array_push array_pop array_slice array_search in_array implode explode trim ltrim rtrim str_replace substr strpos strtolower strtoupper ucfirst sprintf printf number_format json_encode json_decode var_dump print_r file_get_contents file_put_contents fopen fclose header session_start htmlspecialchars date time strtotime preg_match preg_replace intval floatval is_array is_string is_numeric is_null mysqli_connect password_hash password_verify".split())
class PhpLexer:
    CODE,BLOCK,SQ,DQ=0,1,2,3
    def __init__(self): self.close_index=-1
    def lex(self,line,state,sink):
        self.close_index=-1
        n=len(line); i=0; mode=state&3
        def emit(a,b,t):
            if sink is not None and b>a: sink(a,b,t)
        def scan_q(start,q):
            j=start
            while j<n:
                if line[j]=='\\': j+=2; continue
                if line[j]==q: return j+1
                j+=1
            return -1
        if mode==self.BLOCK:
            j=line.find('*/')
            if j<0: emit(0,n,COMMENT); return self.BLOCK
            emit(0,j+2,COMMENT); i=j+2
        elif mode==self.SQ or mode==self.DQ:
            j=scan_q(0,"'" if mode==self.SQ else '"')
            if j<0: emit(0,n,STRING); return mode
            emit(0,j,STRING); i=j
        after_decl=False; prev_arrow=False
        while i<n:
            c=line[i]
            if c in ' \t\r': i+=1; continue
            if c=='?' and i+1<n and line[i+1]=='>': self.close_index=i; return 0
            if (c=='#' and not (i+1<n and line[i+1]=='[')) or (c=='/' and i+1<n and line[i+1]=='/'):
                j=line.find('?>',i)
                end=n if j<0 else j
                emit(i,end,COMMENT); i=end; continue
            if c=='/' and i+1<n and line[i+1]=='*':
                j=line.find('*/',i+2)
                if j<0: emit(i,n,COMMENT); return self.BLOCK
                emit(i,j+2,COMMENT); i=j+2; continue
            if c=="'" or c=='"':
                j=scan_q(i+1,c)
                if j<0: emit(i,n,STRING); return self.SQ if c=="'" else self.DQ
                emit(i,j,STRING); i=j; after_decl=False; prev_arrow=False; continue
            if c=='$' and i+1<n and is_ident_start(line[i+1]):
                j=i+1
                while j<n and is_ident_part(line[j]): j+=1
                emit(i,j,VARIABLE); i=j; prev_arrow=False; continue
            if is_digit(c) or (c=='.' and i+1<n and is_digit(line[i+1])):
                j=scan_number(line,i,False); emit(i,j,NUMBER); i=j; after_decl=False; prev_arrow=False; continue
            if is_alpha(c) or c=='_' or ord(c)>127:
                j=i+1
                while j<n and (is_alpha(line[j]) or is_digit(line[j]) or line[j]=='_' or ord(line[j])>127): j+=1
                w=line[i:j]; lw=w.lower(); calls=next_non_space(line,j)=='('
                if prev_arrow: t=FUNCTION if calls else PLAIN
                elif after_decl: t=FUNCTION
                elif lw in PHP_KEYWORDS: t=KEYWORD
                elif lw in PHP_CONSTANTS: t=CONSTANT
                elif calls and lw in PHP_BUILTINS: t=BUILTIN
                elif calls: t=FUNCTION
                elif len(w)>1 and w.upper()==w and w[0].isalpha(): t=CONSTANT
                else: t=PLAIN
                after_decl = (not prev_arrow) and lw in ('function','class','interface','trait')
                emit(i,j,t); i=j; prev_arrow=False; continue
            if c=='-' and i+1<n and line[i+1]=='>': emit(i,i+2,OPERATOR); i+=2; prev_arrow=True; continue
            if c in '(){}[];,': emit(i,i+1,PUNCT); i+=1; prev_arrow=False; after_decl=False; continue
            if c in '+-*/%=<>!&|^~?:.@\\':
                emit(i,i+1,OPERATOR); i+=1; prev_arrow=False; after_decl=False; continue
            i+=1
        return 0

# ───────────────────────── HTML (com CSS/JS/PHP embutidos) ─────────────────────────
H_TEXT,H_COMMENT,H_TAG,H_ATTR_DQ,H_ATTR_SQ,H_RAW_SCRIPT,H_RAW_STYLE,H_PHP,H_DECL = range(9)
import re
ENTITY_RE=re.compile(r'&#?\w+;')
def index_of_ignore_case(s,needle,start):
    return s.lower().find(needle,start)
class HtmlLexer:
    def __init__(self,php=False):
        self.php=php; self.js=JsLexer(); self.css=CssLexer(); self.phplex=PhpLexer()
    def lex(self,line,state,sink):
        n=len(line); i=0
        mode=state&15; kind=(state>>4)&3; closing=(state>>6)&1; ret=(state>>7)&15; after_eq=(state>>11)&1; emb=state>>16
        def emit(a,b,t):
            if sink is not None and b>a: sink(a,b,t)
        def open_island(at):
            ln=5 if line.startswith('<?php',at) else (3 if line.startswith('<?=',at) else 2)
            emit(at,at+ln,TAG); return at+ln
        while i<n:
            if mode in (H_TEXT,H_TAG,H_ATTR_DQ,H_ATTR_SQ) and self.php and line.startswith('<?',i):
                ret=mode; i=open_island(i); mode=H_PHP; emb=0; continue
            if mode==H_TEXT:
                c=line[i]
                if c=='<':
                    if line.startswith('<!--',i):
                        j=line.find('-->',i+4)
                        if j<0: emit(i,n,COMMENT); mode=H_COMMENT; i=n
                        else: emit(i,j+3,COMMENT); i=j+3
                        continue
                    if line.startswith('<!',i) or line.startswith('<?',i):
                        j=line.find('>',i)
                        if j<0: emit(i,n,DOCTYPE); mode=H_DECL; i=n
                        else: emit(i,j+1,DOCTYPE); i=j+1
                        continue
                    if i+1<n and (is_alpha(line[i+1]) or (line[i+1]=='/' and i+2<n and is_alpha(line[i+2]))):
                        closing=1 if line[i+1]=='/' else 0
                        p=i+2 if closing else i+1
                        emit(i,p,PUNCT)
                        j=p
                        while j<n and (is_alpha(line[j]) or is_digit(line[j]) or line[j] in '-:._'): j+=1
                        name=line[p:j].lower()
                        kind=1 if name=='script' else (2 if name=='style' else 0)
                        emit(p,j,TAG); i=j; mode=H_TAG; after_eq=0; continue
                    i+=1; continue
                if c=='&':
                    m=ENTITY_RE.match(line,i)
                    if m: emit(i,m.end(),ENTITY); i=m.end(); continue
                i+=1; continue
            if mode==H_TAG:
                c=line[i]
                if c in ' \t\r': i+=1; continue
                if c=='/' and i+1<n and line[i+1]=='>':
                    emit(i,i+2,PUNCT); i+=2; mode=H_TEXT; kind=0; closing=0; after_eq=0; continue
                if c=='/': emit(i,i+1,PUNCT); i+=1; continue
                if c=='>':
                    emit(i,i+1,PUNCT); i+=1
                    if kind!=0 and not closing: mode=H_RAW_SCRIPT if kind==1 else H_RAW_STYLE; emb=0
                    else: mode=H_TEXT
                    kind=0; closing=0; after_eq=0; continue
                if c=='=': emit(i,i+1,PUNCT); i+=1; after_eq=1; continue
                if c=='"' or c=="'":
                    mode=H_ATTR_DQ if c=='"' else H_ATTR_SQ
                    j=i+1
                    while j<n and line[j]!=c and not (self.php and line.startswith('<?',j)): j+=1
                    if j<n and line[j]==c: emit(i,j+1,ATTR_VALUE); i=j+1; mode=H_TAG; after_eq=0
                    else: emit(i,j,ATTR_VALUE); i=j
                    continue
                j=i
                while j<n and line[j] not in ' \t\r=>"\'' and not line.startswith('/>',j) and not (self.php and line.startswith('<?',j)): j+=1
                if j==i: j=i+1
                emit(i,j,ATTR_VALUE if after_eq else ATTR_NAME); after_eq=0; i=j; continue
            if mode==H_ATTR_DQ or mode==H_ATTR_SQ:
                q='"' if mode==H_ATTR_DQ else "'"
                j=i
                while j<n and line[j]!=q and not (self.php and line.startswith('<?',j)): j+=1
                if j<n and line[j]==q: emit(i,j+1,ATTR_VALUE); i=j+1; mode=H_TAG; after_eq=0
                else: emit(i,j,ATTR_VALUE); i=j
                continue
            if mode==H_COMMENT:
                j=line.find('-->',i)
                if j<0: emit(i,n,COMMENT); i=n
                else: emit(i,j+3,COMMENT); i=j+3; mode=H_TEXT
                continue
            if mode==H_DECL:
                j=line.find('>',i)
                if j<0: emit(i,n,DOCTYPE); i=n
                else: emit(i,j+1,DOCTYPE); i=j+1; mode=H_TEXT
                continue
            if mode==H_RAW_SCRIPT or mode==H_RAW_STYLE:
                closer='</script' if mode==H_RAW_SCRIPT else '</style'
                j=index_of_ignore_case(line,closer,i)
                end=n if j<0 else j
                if end>i:
                    lexer=self.js if mode==H_RAW_SCRIPT else self.css
                    emb=lexer.lex(line[i:end],emb,(OffsetSink(sink,i) if sink is not None else None))
                if j<0: i=n
                else: mode=H_TEXT; emb=0; i=j
                continue
            if mode==H_PHP:
                sub=line[i:]
                emb=self.phplex.lex(sub,emb,(OffsetSink(sink,i) if sink is not None else None))
                close=self.phplex.close_index
                if close<0: i=n
                else:
                    emit(i+close,i+close+2,TAG); i=i+close+2; mode=ret; emb=0
                continue
            i+=1
        return mode|(kind<<4)|(closing<<6)|(ret<<7)|(after_eq<<11)|(emb<<16)

# ───────────────────────── Documento incremental ─────────────────────────
def compute_starts(text):
    out=[0]
    i=text.find('\n')
    while i>=0:
        out.append(i+1); i=text.find('\n',i+1)
    return out
def line_text(text,starts,k):
    s=starts[k]; e=starts[k+1]-1 if k+1<len(starts) else len(text)
    return text[s:e]
def line_of(starts,offset):
    lo,hi=0,len(starts)-1
    while lo<hi:
        mid=(lo+hi+1)//2
        if starts[mid]<=offset: lo=mid
        else: hi=mid-1
    return lo

class SyntaxDocument:
    def __init__(self,lexer):
        self.lexer=lexer; self.starts=[0]; self.states=[0]; self.valid=False
        self.dirty_from=None; self.dirty_to=None
    def invalidate_all(self): self.valid=False; self.dirty_from=None; self.dirty_to=None
    def note_edit(self,start,before,count):
        if not self.valid: return
        end=start+count
        if self.dirty_from is None: self.dirty_from=start; self.dirty_to=end
        else:
            delta=count-before
            if start+before<=self.dirty_to: self.dirty_to+=delta
            else: self.dirty_to=end
            self.dirty_from=min(self.dirty_from,start)
            self.dirty_to=max(self.dirty_to,end)
    def update(self,text):
        if not self.valid:
            self.starts=compute_starts(text); self.states=self._full(text,self.starts); self.valid=True
            self.dirty_from=None; self.dirty_to=None; return
        if self.dirty_from is None: return
        old=self.states; old_count=len(old)
        starts=compute_starts(text); count=len(starts)
        df=min(self.dirty_from,len(text)); dt=min(max(self.dirty_to,df),len(text))
        dirty_line=line_of(starts,df); dirty_end=line_of(starts,dt)
        delta=count-old_count
        if dirty_line>=old_count: dirty_line=0
        states=[0]*count
        for k in range(dirty_line+1): states[k]=old[k]
        i=dirty_line
        while True:
            st=self.lexer.lex(line_text(text,starts,i),states[i],None)
            nxt=i+1
            if nxt>=count: break
            if nxt>dirty_end:
                oi=nxt-delta
                if 0<=oi<old_count and old[oi]==st:
                    for j in range(nxt,count): states[j]=old[j-delta]
                    break
            states[nxt]=st; i=nxt
        self.starts=starts; self.states=states; self.dirty_from=None; self.dirty_to=None
    def _full(self,text,starts):
        states=[0]*len(starts)
        for k in range(len(starts)-1):
            states[k+1]=self.lexer.lex(line_text(text,starts,k),states[k],None)
        return states
    def tokens(self,text,first_line,last_line,cb):
        first_line=max(0,first_line); last_line=min(last_line,len(self.starts)-1)
        for k in range(first_line,last_line+1):
            base=self.starts[k]
            self.lexer.lex(line_text(text,self.starts,k),self.states[k],lambda a,b,t,base=base: cb(a+base,b+base,t))

# ───────────────────────── Linguagens e contexto ─────────────────────────
L_HTML,L_CSS,L_JS,L_PHP,L_JSON,L_PLAIN=range(6)
R_CODE,R_COMMENT,R_STRING=range(3)
def lexer_for_path(path):
    ext=path.rsplit('/',1)[-1].rsplit('.',1)[-1].lower() if '.' in path.rsplit('/',1)[-1] else ''
    if ext in ('html','htm','svg','xml'): return HtmlLexer(False),L_HTML
    if ext in ('php','phtml'): return HtmlLexer(True),L_HTML
    if ext=='css': return CssLexer(),L_CSS
    if ext in ('js','mjs','jsx','ts','tsx'): return JsLexer(),L_JS
    if ext in ('json','webmanifest','map'): return JsonLexer(),L_JSON
    return None,L_PLAIN

def context_at(doc,base_lang,text,offset):
    """Linguagem e região (código/comentário/string) no cursor."""
    doc.update(text)
    k=line_of(doc.starts,offset); col=offset-doc.starts[k]
    prefix=line_text(text,doc.starts,k)[:col]
    toks=[]
    end_state=doc.lexer.lex(prefix,doc.states[k],lambda a,b,t: toks.append((a,b,t)))
    lang=base_lang; region=R_CODE
    if isinstance(doc.lexer,HtmlLexer):
        mode=end_state&15; emb=end_state>>16
        if mode==H_RAW_SCRIPT:
            lang=L_JS; m=emb&3
            region=R_COMMENT if m==1 else (R_STRING if m==2 else R_CODE)
        elif mode==H_RAW_STYLE:
            lang=L_CSS; region=R_COMMENT if (emb&C_COMMENT) else R_CODE
        elif mode==H_PHP:
            lang=L_PHP; m=emb&3
            region=R_COMMENT if m==1 else (R_STRING if m in (2,3) else R_CODE)
        elif mode==H_COMMENT: region=R_COMMENT
    elif isinstance(doc.lexer,JsLexer):
        m=end_state&3; region=R_COMMENT if m==1 else (R_STRING if m==2 else R_CODE)
    elif isinstance(doc.lexer,CssLexer):
        region=R_COMMENT if (end_state&C_COMMENT) else R_CODE
    if region==R_CODE and toks:
        a,b,t=toks[-1]
        if b==col:
            txt=prefix[a:b]
            if t==COMMENT:
                closed=(txt.startswith('/*') and txt.endswith('*/') and len(txt)>=4) or (txt.startswith('<!--') and txt.endswith('-->'))
                if not closed: region=R_COMMENT
            elif t in (STRING,) or (t==KEY):
                closed=len(txt)>=2 and txt[-1]==txt[0]
                if not closed: region=R_STRING
    return lang,region
