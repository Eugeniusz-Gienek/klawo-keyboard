// Words -> what GrammarModel.java sees of them: the most common words stay, the others become "~" and their ending
// (three letters of a long word, four for -ся/-сь, two for four or five letters, one below). Same rules as
// GrammarModel.token(). Usage: grammar common-words.txt how-many cyrillic|latin < text > endings
#include <cstdio>
#include <cstdlib>
#include <cstring>
#include <string>
#include <unordered_set>
#include <vector>
using namespace std;
static vector<int> starts(const string& s) {
    vector<int> o;
    for (size_t i = 0; i < s.size();) {
        o.push_back(i);
        unsigned char c = s[i];
        i += c < 0x80 ? 1 : c < 0xE0 ? 2 : c < 0xF0 ? 3 : 4;
    }
    return o;
}
int main(int c, char** v) {
    const int most = atoi(v[2]);
    const bool latin = c > 3 && strcmp(v[3], "latin") == 0;
    unordered_set<string> common;
    {
        FILE* f = fopen(v[1], "r");
        char b[256];
        for (int n = 0; n < most && fgets(b, sizeof b, f); n++) {
            b[strcspn(b, "\n")] = 0;
            common.insert(b);
        }
    }
    char* line = 0;
    size_t cap = 0;
    ssize_t len;
    string out;
    while ((len = getline(&line, &cap, stdin)) > 0) {
        if (line[len - 1] == '\n') line[--len] = 0;
        out.clear();
        for (char* s = line; *s;) {
            while (*s == ' ') s++;
            if (!*s) break;
            char* e = s;
            while (*e && *e != ' ') e++;
            const string w(s, e - s);
            s = e;
            const unsigned char f = w[0];
            // the language's own letters: Cyrillic, or a-z and the Latin letters with marks
            const bool own = latin ? (f >= 'a' && f <= 'z') || (f >= 0xC3 && f <= 0xC5) : f >= 0xD0 && f <= 0xD3;
            string t = w;
            if (own && !common.count(w)) {
                const vector<int> p = starts(w);
                const int n = p.size();
                int k = n >= 6 ? 3 : n >= 4 ? 2 : 1;
                const string tail = w.substr(p[n >= 2 ? n - 2 : 0]);
                if (n >= 6 && (tail == "ся" || tail == "сь")) k++;
                if (k > n) k = n;
                t = "~" + w.substr(p[n - k]);
            }
            if (!out.empty()) out += ' ';
            out += t;
        }
        puts(out.c_str());
    }
}
