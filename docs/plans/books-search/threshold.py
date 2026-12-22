# One fixed absolute number per tier (works whatever the library size). Set on the old questions.
from final import *
for t,S in SC.items():
    r={s:ranks(S[s],G[s]) for s in ('dev','exam')}
    gates=['all']+[(m,k) for m,k,w in TIERS[t] if k in ('whole','words','clause')]
    for g in gates:
        own=np.r_[part(t,'dev',g).max(1)[r['dev']<=3],part(t,'exam',g).max(1)[r['exam']<=3]]; th=np.floor(np.quantile(own,.05)*100)/100
        none=np.r_[part(t,'dnone',g).max(1),part(t,'enone',g).max(1)]
        print(f'{t:7} {str(g):22} threshold {th:.2f} keeps {100*(own>=th).mean():.0f}% of real answers, says nothing {100*(none<th).mean():.0f}% (n={len(none)})')
