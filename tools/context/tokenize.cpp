// Raw text (stdin) -> clean tokenised sentences (stdout). Same rules as ContextChecker.java.
#include <cstdint>
#include <cstdio>
#include <cstdlib>
#include <cstring>
#include <string>
#include <vector>
#include <unordered_set>
#include <fstream>
#include <iostream>
#include <algorithm>
using namespace std; typedef uint32_t u32; typedef uint64_t u64;
static u32 lo(u32 c){ if(c>='A'&&c<='Z')return c+32; if(c>=0xC0&&c<=0xDE&&c!=0xD7)return c+32; if(c>=0x100&&c<=0x137)return c|1; if(c>=0x139&&c<=0x148)return (c&1)?c+1:c; if(c>=0x14A&&c<=0x177)return c|1; if(c==0x179||c==0x17B||c==0x17D)return c+1; if(c>=0x410&&c<=0x42F)return c+32; if(c>=0x400&&c<=0x40F)return c+80; if(c==0x490)return 0x491; return c;}
static bool letter(u32 c){ return (c>='a'&&c<='z')||(c>='A'&&c<='Z')||(c>=0xC0&&c<=0x24F&&c!=0xD7&&c!=0xF7)||(c>=0x400&&c<=0x52F)||(c>=0x370&&c<=0x3FF);}
static void put(string&s,u32 c){ if(c<0x80)s+=(char)c; else if(c<0x800){s+=(char)(0xC0|c>>6);s+=(char)(0x80|(c&63));} else {s+=(char)(0xE0|c>>12);s+=(char)(0x80|((c>>6)&63));s+=(char)(0x80|(c&63));}}
static u64 H(const string&s){u64 h=1469598103934665603ull; for(unsigned char c:s){h^=c;h*=1099511628211ull;} return h;}
static bool apo(u32 c){return c=='\''||c==0x2019||c==0x2BC||c=='`'||c==0x2018||c==0x2032;}
static string lang; static unordered_set<string> V; static unordered_set<u64> seen; static bool dedup=true,noVocab=false; static unordered_set<string> F;
static long nin=0,nout=0,ntok=0,dBad=0,dOov=0,dDup=0,dBlock=0;
static unordered_set<string> asciiPl={"sie","mysle","zeby","juz","moze","tez","bedzie","jesli","cie","dziekuje","prosze","wiecej","byc","robic","gdzies","cos","ktos","ktory","ktora","ktore","wszedzie","moge","musze","chce_","takze","zreszta","wlasnie","dobrze_","rowniez","poniewaz","jestes","zyc","zycie"};
static vector<string> pend; static long letters=0,dia=0; static int plines=0;
// Some subtitles lost their accents. In 100 lines at least this share of the letters has one:
static double minDia(){ return lang=="pl"?0.035:lang=="de"?0.006:lang=="fr"?0.015:lang=="fi"?0.025:lang=="es"?0.008:lang=="pt"?0.015:-1; }
static void flush(){ static bool show=getenv("SHOW_ACCENTS"); if(show&&letters>=200)fprintf(stderr,"accents %.3f\n",(double)dia/letters);
  static double least=minDia(); bool ok = letters<200 || (double)dia/letters>least; if(ok) for(auto&s:pend){fputs(s.c_str(),stdout);fputc('\n',stdout);nout++;} else dBlock+=pend.size(); pend.clear();letters=dia=0;plines=0;}
static void emit(vector<string>&t){ while(!t.empty()&&t.back()==",")t.pop_back(); size_t a=0; while(a<t.size()&&t[a]==",")a++; if(a)t.erase(t.begin(),t.begin()+a); if(t.empty())return;
  int w=0,o=0; for(auto&x:t){ if(x==","||x=="0")continue; w++; if(F.count(x)){dBad++;t.clear();return;} if(!noVocab&&!V.count(x))o++; if(lang=="en"&&(x=="l"||x.compare(0,2,"l'")==0)){dBad++;t.clear();return;} if(lang=="pl"&&asciiPl.count(x)){dBad++;t.clear();return;} }
  if(!w||o*3>w){dOov++;t.clear();return;}
  string s; for(size_t i=0;i<t.size();i++){ if(i&&t[i]==","&&t[i-1]==",")continue; if(!s.empty())s+=' '; s+=t[i]; }
  if(dedup&&w>=5&&!seen.insert(H(s)).second){dDup++;t.clear();return;}
  ntok+=t.size(); pend.push_back(s); t.clear(); }
int main(int c,char**v){ lang=v[1]; { ifstream f(v[2]); string w; while(f>>w)V.insert(w);} noVocab=V.empty(); // no word list yet: keep everything, to count words
  long keep=c>3?atol(v[3]):1,every=c>4?atol(v[4]):1; long maxTok=c>5?atol(v[5]):(1L<<60); if(c>6){ ifstream f(v[6]); string w; while(f>>w)F.insert(w); } // words that give away another language
  char*line=0; size_t cap=0; ssize_t n; vector<u32>u; vector<string>t; static char ob[1<<20]; setvbuf(stdout,ob,_IOFBF,sizeof ob);
  while((n=getline(&line,&cap,stdin))>0){ long b=nin++/2000; if(b%every>=keep)continue; if(n>3000)continue; u.clear(); bool bad=false;
    for(ssize_t i=0;i<n;){unsigned char x=line[i]; u32 k; if(x<0x80){k=x;i++;} else if(x<0xE0){k=(x&31)<<6|(line[i+1]&63);i+=2;} else if(x<0xF0){k=(x&15)<<12|(line[i+1]&63)<<6|(line[i+2]&63);i+=3;} else {k=0xFFFD;i+=4;} if(lang=="uk"&&(k==0x44B||k==0x44D||k==0x44A||k==0x451||k==0x42B||k==0x42D||k==0x401))bad=true; u.push_back(k);} if(bad){dBad++;continue;}
    size_t m=u.size(); t.clear();
    for(size_t i=0;i<m;){ u32 k=u[i];
      if(letter(k)||(k>='0'&&k<='9')){ string w; bool dig=false,let=false; while(i<m){ u32 q=u[i]; if(letter(q)){u32 l=lo(q);put(w,l);let=true;letters++; if(lang=="pl"?(l>=0x100&&l<0x180||l==0xF3):l>=0xDF)dia++; i++;} else if(q>='0'&&q<='9'){dig=true;i++; if(let)w+='0';} else if(apo(q)&&let&&i+1<m&&letter(u[i+1])){w+='\'';i++;} else if(dig&&!let&&(q=='.'||q==','||q==':')&&i+1<m&&u[i+1]>='0'&&u[i+1]<='9')i++; else break; }
        // l'homme: two words, if the word list has the l' (French) and not the whole
        size_t cut=w.find('\''); if(let&&!dig&&cut!=string::npos&&!V.count(w)&&V.count(w.substr(0,cut+1))){ t.push_back(w.substr(0,cut+1)); w=w.substr(cut+1); }
        t.push_back(let?(dig?"0x"+w:w):"0"); }
      else if(k==','||k==';'||k==':'||k==0x2013||k==0x2014||(k=='-'&&(i==0||u[i-1]==' ')&&i+1<m&&u[i+1]==' ')){ if(!t.empty())t.push_back(","); i++; }
      else if(k=='.'||k=='!'||k=='?'||k==0x2026){ size_t j=i; while(j<m&&(u[j]=='.'||u[j]=='!'||u[j]=='?'||u[j]==0x2026))j++; bool strong=false; for(size_t q=i;q<j;q++)if(u[q]=='!'||u[q]=='?')strong=true; size_t q=j; while(q<m&&!letter(u[q])&&!(u[q]>='0'&&u[q]<='9'))q++; if(q>=m||strong||(letter(u[q])&&lo(u[q])!=u[q]))emit(t); i=j; }
      else i++; }
    emit(t); if(++plines>=100)flush(); if(ntok>=maxTok)break; }
  flush(); fprintf(stderr,"%s lines %ld -> sentences %ld tokens %ld | bad %ld oov %ld dup %ld block %ld\n",lang.c_str(),nin,nout,ntok,dBad,dOov,dDup,dBlock); }
