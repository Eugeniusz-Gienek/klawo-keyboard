#!/bin/sh
# Builds the endings models (app/src/main/assets/context/uk.gram and pl.gram) from the text that build.sh prepared
# for the context models (uk.txt and pl.txt in its work folder). Needs g++ and lmplz from KenLM, see build.sh.
#
#     LMPLZ=~/kenlm/build/bin/lmplz tools/context/grammar.sh /some/work/folder
set -eu
HERE=$(cd "$(dirname "$0")" && pwd)
ASSETS="$HERE/../../app/src/main/assets"
LMPLZ=${LMPLZ:-lmplz}
cd "$1"
g++ -O3 -o grammar "$HERE/grammar.cpp"
g++ -O3 -o pack "$HERE/pack.cpp"
# language, letters, drop rarer 1/2/3-grams: the 80 most common words stay as they are
for spec in "uk cyrillic 0 2 5" "pl latin 0 8 30"; do
    set -- $spec
    tr ' ' '\n' < "$1.txt" | grep -v '^[0-9]' | LC_ALL=C sort -S 2G -T tmp | uniq -c | sort -k1,1nr \
        | awk '{ print $2 }' | head -80 > "$1.common"
    ./grammar "$1.common" 80 "$2" < "$1.txt" \
        | "$LMPLZ" -o 3 -S 40% -T tmp --prune "$3" "$4" "$5" --discount_fallback \
        | ./pack "$ASSETS/context/$1.gram"
done
