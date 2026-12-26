#!/usr/bin/env bash
# Uso: publicar_repo.sh <pasta com .deb> <pasta do repositório apt>
set -euo pipefail
debs=$1; repo=$2
mkdir -p "$repo/pool"
for deb in "$debs"/*.deb; do
    # O GitHub recusa ficheiros com 100 MB ou mais
    if [ "$(stat -c%s "$deb")" -ge 99000000 ]; then
        echo "::warning::Ignorado (demasiado grande): $(basename "$deb")"; continue
    fi
    cp -f "$deb" "$repo/pool/"
done
cd "$repo"
archs=$(ls pool | sed -n 's/.*_\(aarch64\|arm\|i686\|x86_64\)\.deb$/\1/p' | sort -u | tr '\n' ' ')
for a in $archs; do
    d="dists/stable/main/binary-$a"; mkdir -p "$d"
    apt-ftparchive --arch "$a" packages pool > "$d/Packages"
    gzip -9kf "$d/Packages"
done
rm -f dists/stable/Release
apt-ftparchive -o APT::FTPArchive::Release::Suite=stable -o APT::FTPArchive::Release::Codename=stable \
    -o APT::FTPArchive::Release::Components=main \
    -o APT::FTPArchive::Release::Architectures="$archs" release dists/stable > Release.tmp
mv Release.tmp dists/stable/Release
touch .nojekyll
