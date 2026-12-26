#!/bin/sh
# Rebuilds the context models (app/src/main/assets/context/*.ctx) from movie subtitles. With "download"
# after the folder: the language files people download instead (attach them to the release "languages").
# For Ukrainian it also rebuilds the dictionary (assets/dicts/uk.dict.gz) from the same text.
# Needs g++, python3, curl, hunspell and lmplz from https://github.com/kpu/kenlm (set LMPLZ to its path).
# Downloads about 6.7 GB, needs about 15 GB of disk and 10 GB of memory.
#
#     LMPLZ=~/kenlm/build/bin/lmplz FOREIGN=xx_XX tools/context/build.sh /some/work/folder
#
# FOREIGN: some of the Ukrainian text is really in another language. This is the LibreOffice name of
# that language's spelling dictionary: words that are valid there, but not here, give such lines away.
set -eu
HERE=$(cd "$(dirname "$0")" && pwd)
ASSETS="$HERE/../../app/src/main/assets"
LMPLZ=${LMPLZ:-lmplz}
[ "${2:-app}" = download ] || : "${FOREIGN:?has to be the name of a spelling dictionary, see above}"
OPUS=https://object.pouta.csc.fi/OPUS-OpenSubtitles
mkdir -p "$1/tmp" "$ASSETS/context"
cd "$1"
g++ -O3 -o tokenize "$HERE/tokenize.cpp"
g++ -O3 -o pack "$HERE/pack.cpp"

# Lines in the other language are dropped, what's left is counted for the dictionary. ParaCrawl adds
# words from the web.
ukrainian_dictionary() {
    for f in uk_UA/uk_UA "$FOREIGN/$FOREIGN"; do
        for x in aff dic; do
            curl -f -o "${f#*/}.$x" "https://raw.githubusercontent.com/LibreOffice/dictionaries/master/$f.$x"
        done
    done
    curl -f --retry 5 -o uk.txt.gz "$OPUS/v2024/mono/uk.txt.gz"
    curl -f --retry 5 -r 0-400000000 -o ukweb.txt.gz \
        https://object.pouta.csc.fi/OPUS-ParaCrawl-Bonus/v9/mono/uk.txt.gz
    : > none
    count() { tr ' ' '\n' | LC_ALL=C sort -S 2G -T tmp | uniq -c | awk '{ print $2, $1 }'; }
    for f in uk ukweb; do
        gzip -dc $f.txt.gz 2>/dev/null | ./tokenize uk none | count > $f.all
    done
    python3 "$HERE/foreign.py" uk_UA "$FOREIGN" uk.all ukweb.all > uk.foreign
    for f in uk ukweb; do
        gzip -dc $f.txt.gz 2>/dev/null | ./tokenize uk none 1 1 1000000000000 uk.foreign | count > $f.counts
    done
    python3 "$HERE/../build_dict.py" uk uk.counts,ukweb.counts:0.5 uk_UA "$ASSETS/dicts/uk.dict.gz"
}

# language, corpus, "keep 1 block of 2000 lines out of N", most words to use, drop rarer 1/2/3-grams
model() {
    [ -f "$1.txt.gz" ] || { curl -f --retry 5 -o "$1.part" "$OPUS/$2/mono/$1.txt.gz"; mv "$1.part" "$1.txt.gz"; }
    { python3 "$HERE/words.py" "$ASSETS/dicts/$1.dict.gz"; echo ", 0"; } > "$1.vocab"
    gzip -dc "$1.txt.gz" | ./tokenize "$1" "$1.vocab" 1 "$3" "$4" "$1.foreign" > "$1.txt"
    : > "$1.slang"
    if [ "$1" = uk ]; then python3 "$HERE/slang_text.py" uk_UA < uk.txt > uk.slang; fi
    cat "$1.txt" "$1.slang" \
        | "$LMPLZ" -o 3 -S 55% -T tmp --prune $5 --limit_vocab_file "$1.vocab" --discount_fallback \
        | ./pack "$ASSETS/context/$1.ctx"
}
# The ones people download: language, number of the file (one more for each new one), drop rarer
# 1/2/3-grams, most words to use of each corpus, then the corpora with "keep 1 block out of N"
language() {
    l=$1 number=$2 prune=$3 most=$4; shift 4
    { python3 "$HERE/words.py" "$ASSETS/dicts/$l.dict.gz"; echo ", 0"; } > "$l.vocab"
    for c in "$@"; do
        f=${c%:*}
        [ -f "$f.txt.gz" ] || { curl -f --retry 5 -o "$f.part" "$OPUS/v2018/mono/$f.txt.gz"; mv "$f.part" "$f.txt.gz"; }
        gzip -dc "$f.txt.gz" | ./tokenize "$l" "$l.vocab" 1 "${c#*:}" "$most"
    done > "$l.txt"
    "$LMPLZ" -o 3 -S 55% -T tmp --prune $prune --limit_vocab_file "$l.vocab" --discount_fallback < "$l.txt" \
        | ./pack "$l.ctx"
    python3 "$HERE/language_file.py" "$l" "$number" "$l.ctx" .
}

if [ "${2:-app}" = app ]; then
    ukrainian_dictionary
    model en v2018 8 280000000 "0 5 10"
    model pl v2024 3 260000000 "0 8 16"
    model uk v2024 1 1000000000 "0 2 3"
else
    language de 1 "0 5 10" 280000000 de:1
    language fi 1 "0 5 10" 280000000 fi:1
    language fr 1 "0 5 10" 280000000 fr:2
    language es 1 "0 5 10" 280000000 es:4
    # half from Portugal, half from Brazil
    language pt 1 "0 5 10" 140000000 pt:3 pt_br:6
fi
