import os,numpy as np,data,real,features as F
from emb import windows,load,whole
from final import TIERS,G,ranks,pct,SC,O
# 1. one phrasing of the question instead of two (old questions only)
src=open('features.py').read().replace('q=n(q1+q2)','q=q1'); ns={}; exec(compile(src,'f1','exec'),ns)
O1={m:ns['build'](m,['dev','exam']) for m in ('light','balanced','best')}
for t,f in TIERS.items():
    for s,n in (('dev','practice'),('exam','real')): print(t,'ONE phrasing',n,pct(ranks(sum(w*O1[m][s][k] for m,k,w in f),G[s])))
# 2. the fixed formula on 200 random halves of the real books
rng=np.random.default_rng(0)
for t,S in SC.items():
    r=ranks(S['exam'],G['exam']); v=[]
    for _ in range(200):
        half=rng.permutation(50)<25; v.append(100*(r[half[G['exam']]]<=3).mean())
    print(t,'fixed formula, random halves: mean %.0f worst %.0f'%(np.mean(v),min(v)))
# 3. sizes
B=data.B+real.B
win=np.mean([len(windows(b[1]))+len(windows(b[2])) for b in B]); c=load('light')
wd=np.mean([len(c[whole(b)][1][0]) for b in B]); import lex
ct=np.mean([sum(w not in lex.STOP for w in c[whole(b)][1][0]) for b in B])
print('windows per entry %.1f, words %.1f, content words %.1f, words in said+felt %.1f'%(win,wd,ct,np.mean([len((b[1]+' '+b[2]).split()) for b in real.B])))
