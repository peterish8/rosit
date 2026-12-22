import sys,emb; L=emb.load; emb.load=lambda m: L('bestq' if m=='best' else m)
import numpy as np, final as f, data, real2
for s,n in ((x,x) for x in f.sets):
    if s in f.G: print('large',n,f.pct(f.ranks(f.SC['large'][s],f.G[s])))
S=f.SC['large']
own=[S[s][np.arange(len(f.G[s])),f.G[s]] for s in f.sets if s in('dev','exam','fresh')]; none=[S[s].max(1) for s in f.sets if 'none' in s]
o=np.concatenate(own); z=np.concatenate(none)
for t in (.3,.34,.38,.42,.46,.5): print(t,'keeps %.0f%% says nothing %.0f%%'%(100*(o>=t).mean(),100*(z<t).mean()))
if len(sys.argv)==1:
    c=emb.load('best'); dp=emb.P['best'][1]; m=np.mean([c[dp+t][0] for b in data.B for t in (b[1],b[2],emb.whole(b))],0).astype(np.float32)
    k=dict(np.load('constants.npz')); k['best_text_mean']=m
    order=['light_text_mean','light_word_mean','light_themes','balanced_text_mean','balanced_word_mean','best_text_mean']
    np.concatenate([k[x].reshape(-1) for x in order]).astype('<f4').tofile('meaning.bin'); np.savez('constants_q4.npz',**k); print('constants',sum(k[x].size for x in order))
