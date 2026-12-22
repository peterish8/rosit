# Turns cached vectors into (question x book) score tables. python features.py MODEL...
import sys,numpy as np,data,real,real2,lex
from emb import load,P,windows,whole
TH=[l.strip() for l in open('themes.txt') if l.strip()]
SETS={'dev':(data.B,[b[3] for b in data.B]),'exam':(real.B,[q for q,_ in real.QS]),'dnone':(data.B,data.NONE),'enone':(real.B,real.NONE),
      'ta':(data.B,[q for q,_ in data.TA]),'fresh':(real.B,[q for _,q in real2.QS]),'fnone':(real.B,real2.NONE)}
n=lambda x:x/(np.linalg.norm(x,axis=-1,keepdims=True)+1e-9)
def build(m,sets,corpus_mean=False):
    qp,dp=P[m]; c=load(m); V=lambda t:c[t][0]
    dev3=np.array([[V(dp+t) for t in (b[1],b[2],whole(b))] for b in data.B]); MU=dev3.reshape(-1,dev3.shape[-1]).mean(0)
    tok=m!='best'; themes=all(qp+'a book about '+t in c for t in TH)
    if tok:
        def sel(t):
            w,v=c[t][1]; ix=[i for i,x in enumerate(w) if x not in lex.STOP]
            return v[ix] if ix else V(t)[None]
        TMU=np.concatenate([sel(dp+whole(b)) for b in data.B]).mean(0)
    if themes: T=n(np.array([V(qp+'a book about '+t) for t in TH])-MU)
    out={}
    for name in sets:
        B,Q=SETS[name]
        d3=np.array([[V(dp+t) for t in (b[1],b[2],whole(b))] for b in B]); mu=d3.reshape(-1,d3.shape[-1]).mean(0) if corpus_mean else MU
        d3=n(d3-mu); q1=n(np.array([V(qp+q) for q in Q])-mu); q2=n(np.array([V(qp+'a book about '+q) for q in Q])-mu); q=n(q1+q2)
        f={}
        S=np.einsum('qd,bkd->qbk',q,d3)
        f['sum']=S.sum(2); f['sum1']=np.einsum('qd,bkd->qbk',q1,d3).sum(2); f['best']=S.max(2); f['whole']=S[:,:,2]
        cl=[n(np.array([V(dp+t) for t in windows(b[1])+windows(b[2])])-mu) for b in B]
        f['clause']=np.array([(q@x.T).max(1) for x in cl]).T
        if tok:
            D=[n(sel(dp+whole(b))-TMU) for b in B]
            A=[n(sel(qp+x)-TMU) for x in Q]
            M=[np.array([(a@d.T).max(1) for d in D]) for a in A]   # books x question words
            f['words']=np.array([x.mean(1) for x in M])
            f['wordsw']=np.array([(x*(lambda s:s/s.sum())(x.max(0)-x.mean(0)+1e-6)).sum(1) for x in M])
        if themes:
            td=d3[:,2]@T.T; a=n(np.maximum(td,0)); tq=q@T.T; z=(tq-tq.mean(1,keepdims=True))/tq.std(1,keepdims=True); b=n(np.maximum(z-1,0))
            f['themes']=b@a.T
        ix=lex.index(B)
        f['rare']=np.array([lex.rare(ix,x) for x in Q]); f['lex']=np.array([lex.search(ix,x) for x in Q])
        out[name]=f
    return out
