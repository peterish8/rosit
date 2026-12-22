# Which features help, scored on 100 random splits by book. python combine.py
import numpy as np,data,real,pickle,os,features as F
G={'dev':np.arange(60),'exam':np.array([i for _,i in real.QS]),'ta':np.array([i for _,i in data.TA])}
def ranks(f,g): return (f>=f[np.arange(len(g)),g][:,None]).sum(1)
def get(ms):
    return {m:F.build(m,['dev','exam','ta']) for m in ms}
def fair(O,keys,splits=100,nw=800,seed=0):
    sc={k:O[k[0]]['dev'][k[1]].std() for k in keys}
    X={s:np.stack([O[m][s][n]/sc[(m,n)] for m,n in keys]) for s in ('dev','exam')}
    rng=np.random.default_rng(seed); W=np.vstack([np.ones(len(keys)),np.eye(len(keys)),rng.choice([0,.25,.5,1],(nw,len(keys)))])
    R=np.concatenate([np.array([ranks(np.tensordot(w,X[s],1),G[s]) for w in W]) for s in ('dev','exam')],1)   # weights x 160 questions
    H1,H3=(R<=1).astype(float),(R<=3).astype(float); g=np.r_[G['dev'],60+G['exam']]; out=[]
    for _ in range(splits):
        tr=rng.permutation(110)<55; q=tr[g]; top=np.argsort(-(H3[:,q].mean(1)+.3*H1[:,q].mean(1)),kind='stable')[:15]; w=W[top].mean(0)
        r=np.concatenate([ranks(np.tensordot(w,X[s],1),G[s]) for s in ('dev','exam')]); e=~q; e[:60]=False
        out.append(((r[e]<=1).mean(),(r[e]<=3).mean()))
    out=100*np.array(out); top=np.argsort(-(H3.mean(1)+.3*H1.mean(1)),kind='stable')[:15]
    return out[:,0].mean(),out[:,1].mean(),out[:,1].min(),dict(zip(keys,W[top].mean(0))),sc
if __name__=='__main__':
    have=[m for m in (os.environ.get('MODELS') or 'light,balanced,best').split(',')]
    O=get(have)
    T={'small':['light'],'medium':['light','balanced'],'large':['best','light'],'large only':['best']}
    for t,ms in T.items():
        if not all(m in O for m in ms): continue
        all_=[(m,n) for m in ms for n in ('sum','best','clause','words','wordsw','themes') if n in O[m]['dev']]
        sets={'all':all_+[(ms[0],'rare')],
              'sum':[(m,'sum') for m in ms],
              'sum+words':[(m,n) for m in ms for n in ('sum','words') if n in O[m]['dev']],
              'sum+words+clause':[(m,n) for m in ms for n in ('sum','words','clause') if n in O[m]['dev']],
              'sum+words+rare':[(m,n) for m in ms for n in ('sum','words') if n in O[m]['dev']]+[(ms[0],'rare')],
              'sum+words+themes':[(m,n) for m in ms for n in ('sum','words','themes') if n in O[m]['dev']],
              'sum1+words':[(m,n) for m in ms for n in ('sum1','words') if n in O[m]['dev']],
              'best+words':[(m,n) for m in ms for n in ('best','words') if n in O[m]['dev']],
        }
        for name,k in sets.items():
            a,b,w,_,_=fair(O,k); print(f'{t:11} {name:18} first {a:.1f} top3 {b:.1f} worst {w:.0f}',flush=True)
