import emb; L=emb.load; emb.load=lambda m: L('bestq' if m=='best' else m)
import sys,json,numpy as np,data,real,real2,lex,final as f,sentencepiece as sp
from tokenizers import Tokenizer
sys.argv=['x','fresh']; import importlib
S0=f.SC; G=f.G; import features as F
Of={m:F.build(m,['fresh']) for m in ('light','balanced','best')}
SF={t:{'fresh':sum(w*Of[m]['fresh'][k] for m,k,w in ff)} for t,ff in f.TIERS.items()}
N={'small':'Light','medium':'Balanced','large':'Best'}
asks={'dev':[b[3] for b in data.B],'exam':[q for q,_ in real.QS],'ta':[q for q,_ in data.TA],'fresh':[q for _,q in real2.QS]}
bk={'dev':data.B,'exam':real.B,'ta':data.B,'fresh':real.B}; sets=[]
for s in asks:
    X={N[t]:(SF if s=='fresh' else S0)[t][s] for t in N}; ix=lex.index(bk[s])
    def w(q):
        v=np.array(lex.search(ix,q)); return [int(i) for i in np.argsort(-v,kind='stable') if v[i]>0]
    sets.append(dict(name=s,books=[list(b[:3]) for b in bk[s]],asks=asks[s],right=[int(i) for i in G[s]],top={k:[[int(i) for i in np.argsort(-r)[:3]] for r in v] for k,v in X.items()},top3={k:int((f.ranks(v,G[s])<=3).sum()) for k,v in X.items()},words=[w(q) for q in asks[s]]))
T={}
extra=['Café naïve ÀÉÎ — “quotes”… 😀👍🏽 ﬁne №5 １２３','a  b\n\tc','Ōe Kenzaburō 東京の夏 สวัสดี','unbelievablyverylongwordthatkeepsgoing '*3+'end','x','I’m 50% sure; e-mail: a@b.c','नमस्ते दुनिया','வணக்கம் நண்பா, எப்படி இருக்கீங்க?']
texts=list(dict.fromkeys([t for b in data.B+real.B for t in emb.doc_texts(b)]+sum(asks.values(),[])+extra))
for m,n in (('light','Mini'),('balanced','Many'),('best','Gemma')):
    p=emb.P[m]
    if m=='best': k=sp.SentencePieceProcessor(model_file='../models/bestq/tokenizer.model'); enc=k.encode
    else: k=Tokenizer.from_file(f'../models/{m}/tokenizer.json'); k.no_padding(); k.no_truncation(); enc=lambda t:k.encode(t,add_special_tokens=False).ids
    T[n]={x:list(enc(x)) for t in texts for x in ((p[1] or '')+t,)}
json.dump(dict(sets=sets,tokens=T),open('../models/parity/ref.json','w',encoding='utf-8'),ensure_ascii=False); print({s['name']:s['top3'] for s in sets},len(texts))
