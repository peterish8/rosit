# Constants the app needs: the two fixed means per model and the theme vectors. Made from the 60 invented books only.
import numpy as np,data,lex
from emb import load,P,whole
TH=[l.strip() for l in open('themes.txt') if l.strip()]
out={}
for m in ('light','balanced','best'):
    qp,dp=P[m]; c=load(m); n=lambda x:x/np.linalg.norm(x,axis=-1,keepdims=True)
    out[m+'_text_mean']=np.mean([c[dp+t][0] for b in data.B for t in (b[1],b[2],whole(b))],0)
    if m!='best':
        out[m+'_word_mean']=np.concatenate([c[dp+whole(b)][1][1][[i for i,w in enumerate(c[dp+whole(b)][1][0]) if w not in lex.STOP]] for b in data.B]).mean(0)
    if m=='light': out['light_themes']=n(np.array([c[qp+'a book about '+t][0] for t in TH])-out['light_text_mean'])
np.savez('constants.npz',**{k:v.astype(np.float32) for k,v in out.items()}); print({k:v.shape for k,v in out.items()})
