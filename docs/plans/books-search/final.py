# FROZEN search formula. python final.py            practice + real sets
#                        python final.py fresh      the fresh questions, once
import sys,re,numpy as np,data,real,real2,lex,features as F
TIERS={ # (model, score, weight)
 'small':  [('light','whole',1),('light','words',1.5)],
 'medium': [('light','whole',1),('light','words',1),('light','themes',.4),('balanced','clause',1),('balanced','words',1)],
 'large':  [('best','whole',1),('best','clause',1)],
}
G={'dev':np.arange(60),'exam':np.array([i for _,i in real.QS]),'ta':np.array([i for _,i in data.TA]),'fresh':np.array([i for i,_ in real2.QS])}
sets=['fresh','fnone'] if len(sys.argv)>1 else ['dev','exam','ta','dnone','enone']
O={m:F.build(m,sets) for m in ('light','balanced','best')}
SC={t:{s:sum(w*O[m][s][k] for m,k,w in f) for s in sets} for t,f in TIERS.items()}
def ranks(f,g): return (f>=f[np.arange(len(g)),g][:,None]).sum(1)
def pct(r): return f'first {100*(r<=1).mean():.0f}% top3 {100*(r<=3).mean():.0f}% (n={len(r)})'
# "Nothing close" gate: look at the best book's score for one part of the formula.
def part(t,s,gate):
    if gate=='all': return SC[t][s]
    m,k=gate; return O[m][s][k]
GATES={'small':(('light','whole'),),'medium':(('light','whole'),),'large':('all',)}
THRESH={'small':.19,'medium':.19,'large':.42}

if __name__=='__main__':
    if len(sys.argv)==1:
        for t,S in SC.items():
            for s,n in (('dev','practice'),('exam','real'),('ta','tamil/tanglish')): print(f'{t:7} {n:15}',pct(ranks(S[s],G[s])))
    else:
        tang=np.array([i in real2.TANGLISH for i,_ in real2.QS])
        for t,S in SC.items():
            r=ranks(S['fresh'],G['fresh']); own=part(t,'fresh',GATES[t][0]).max(1); none=part(t,'fnone',GATES[t][0]).max(1)
            print(f'{t:7} fresh all     {pct(r)}\n        english       {pct(r[~tang])}\n        tanglish      {pct(r[tang])}')
            print(f'        gate keeps {100*(own>=THRESH[t])[r<=3].mean():.0f}% of right answers, says nothing {100*(none<THRESH[t]).mean():.0f}% (n={len(none)})')
            print('        missed:',[real2.QS[i][1] for i in np.where(r>3)[0]])
        r=[]
        ix=lex.index(real.B)
        for i,q in real2.QS:
            s=np.array(lex.search(ix,q)); r.append(99 if s[i]<=0 else int((s>=s[i]).sum()))
        print('words only, fresh:',pct(np.array(r)))
