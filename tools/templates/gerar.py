#!/usr/bin/env python3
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
"""Gera templates.json + um ZIP por template.

Uso: gerar.py <pasta-fonte> <pasta-saida> <versao>

Cada template é uma subpasta com template.json ({"name", "description", "icon"}),
os ficheiros do projeto e, opcionalmente, thumbnail.png (miniatura).
"""
import hashlib
import json
import pathlib
import re
import sys
import zipfile


def main(fonte, saida, versao):
    fonte, saida = pathlib.Path(fonte), pathlib.Path(saida)
    (saida / "templates").mkdir(parents=True, exist_ok=True)
    catalogo = []
    for pasta in sorted(p for p in fonte.iterdir() if p.is_dir()):
        ident = pasta.name
        if not re.fullmatch(r"[a-z0-9][a-z0-9_-]*", ident):
            sys.exit(f"error: nome de pasta inválido: {ident} (use a-z, 0-9, - e _)")
        meta_ficheiro = pasta / "template.json"
        if not meta_ficheiro.is_file():
            sys.exit(f"error: falta {meta_ficheiro}")
        meta = json.loads(meta_ficheiro.read_text(encoding="utf-8"))
        ficheiros = sorted(
            f for f in pasta.rglob("*")
            if f.is_file() and not f.is_symlink() and f != meta_ficheiro and f.name != ".DS_Store"
        )
        if not any(f.parent != pasta or f.stem not in ("thumbnail", "miniatura") for f in ficheiros):
            sys.exit(f"error: {ident} não tem ficheiros de projeto")
        destino = saida / "templates" / f"{ident}.zip"
        with zipfile.ZipFile(destino, "w", zipfile.ZIP_DEFLATED) as z:
            for f in ficheiros:
                # data fixa: o mesmo conteúdo dá sempre o mesmo sha256
                info = zipfile.ZipInfo(f.relative_to(pasta).as_posix(), (2020, 1, 1, 0, 0, 0))
                info.compress_type = zipfile.ZIP_DEFLATED
                z.writestr(info, f.read_bytes())
        catalogo.append({
            "id": ident,
            "name": meta["name"],
            "description": meta.get("description", ""),
            "icon": meta.get("icon", "📦"),
            "zip": f"templates/{ident}.zip",
            "sha256": hashlib.sha256(destino.read_bytes()).hexdigest(),
        })
    if not catalogo:
        sys.exit("error: nenhum template encontrado")
    (saida / "templates.json").write_text(
        json.dumps({"version": int(versao), "templates": catalogo}, ensure_ascii=False, indent=2),
        encoding="utf-8",
    )
    print(f"{len(catalogo)} template(s), versão {versao}")


if __name__ == "__main__":
    if len(sys.argv) != 4:
        sys.exit(__doc__)
    main(*sys.argv[1:])
