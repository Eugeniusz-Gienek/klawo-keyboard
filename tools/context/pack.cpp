// ARPA model of any order (stdin) -> compact tables for ContextModel.java ("SKL2"). Usage: pack out [load factor]
#include <cstdint>
#include <cstdio>
#include <cstdlib>
#include <cstring>
#include <cmath>
#include <string>
#include <vector>
using namespace std; typedef uint64_t u64; typedef uint32_t u32; typedef unsigned char u8;
static u64 mix(u64 h){ h^=h>>32; h*=0xd6e8feb86659fd93ull; h^=h>>32; return h; }
static u64 join(u64 a,u64 b){ return mix(a*0x9e3779b97f4a7c15ull+b); }
static u64 hashWord(const char*s,size_t n){ u64 h=0xcbf29ce484222325ull; for(size_t i=0;i<n;){ unsigned char x=s[i]; u32 k; if(x<0x80){k=x;i++;} else if(x<0xE0){k=(x&31)<<6|(s[i+1]&63);i+=2;} else {k=(x&15)<<12|(s[i+1]&63)<<6|(s[i+2]&63);i+=3;} h=(h^k)*0x100000001b3ull; } return mix(h); }
static const float PLO=-9,PST=9/255.0f,BLO=-3,BST=4/255.0f;
static u8 q(float v,float lo,float st){ int x=lround((v-lo)/st); return x<0?0:x>255?255:x; }
struct E{u64 k;u8 p,b;};
static void be32(FILE*f,u32 v){u8 b[4]={(u8)(v>>24),(u8)(v>>16),(u8)(v>>8),(u8)v};fwrite(b,1,4,f);} static void bef(FILE*f,float v){u32 x;memcpy(&x,&v,4);be32(f,x);}
int main(int c,char**v){ double load=c>2?atof(v[2]):0.78; vector<E> t[10]; int n=0,N=0; char*line=0; size_t cap=0; ssize_t len;
 while((len=getline(&line,&cap,stdin))>0){ if(line[len-1]=='\n')line[--len]=0; if(!len)continue; if(line[0]=='\\'){ n=(line[1]>='1'&&line[1]<='9')?line[1]-'0':0; if(n>N)N=n; continue; } if(!n)continue;
  char*tab=strchr(line,'\t'); if(!tab)continue; float p=atof(line); char*w=tab+1; char*tab2=strchr(w,'\t'); float b=0; if(tab2){*tab2=0;b=atof(tab2+1);}
  u64 k=0; int m=0; for(char*s=w;;){ char*e=strchr(s,' '); size_t l=e?e-s:strlen(s); u64 h=hashWord(s,l); k=m++?join(k,h):h; if(!e)break; s=e+1; }
  t[n].push_back({k,q(p,PLO,PST),q(b,BLO,BST)}); }
 FILE*f=fopen(v[1],"wb"); fwrite("SKL2",1,4,f); be32(f,N); vector<u32> size(N+1); for(int o=1;o<=N;o++){ size[o]=(u32)(t[o].size()/load)|1; be32(f,size[o]); } bef(f,PLO);bef(f,PST);bef(f,BLO);bef(f,BST);
 for(int o=1;o<=N;o++){ int w=o==N?3:4; vector<u8> d((size_t)size[o]*w,0); long clash=0; for(auto&e:t[o]){ u32 fp=e.k&0xFFFF; if(!fp)fp=1; u32 s=(e.k>>17)%size[o]; while(true){ u8*c=&d[(size_t)s*w]; u32 g=c[0]<<8|c[1]; if(!g){c[0]=fp>>8;c[1]=fp;c[2]=e.p;if(w==4)c[3]=e.b;break;} if(g==fp){clash++;break;} if(++s==size[o])s=0; } } fwrite(d.data(),1,d.size(),f); fprintf(stderr,"order %d: %zu entries, %ld clashes\n",o,t[o].size(),clash); }
 fprintf(stderr,"%.1f MB\n",ftell(f)/1e6); fclose(f); }
