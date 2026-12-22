# Cached, resumable embeddings. One model per process. python emb.py MODEL [fresh]
import sys,os,re,pickle,time; sys.path.insert(0,'lib')
import numpy as np, data, real
S=os.path.abspath('..')
P={'light':('',''),'balanced':('query: ','passage: '),'best':('task: search result | query: ','title: none | text: ')}

def windows(t):
    w=t.split()
    return [' '.join(w)] if len(w)<=10 else [' '.join(w[i:i+10]) for i in range(0,len(w)-5,5)]
def whole(b): return b[0]+'. '+b[1]+'. '+b[2]
def doc_texts(b): return [b[1],b[2],whole(b)]+windows(b[1])+windows(b[2])

def queries(fresh=False):
    if fresh:
        import real2; return [q for _,q in real2.QS]+real2.NONE
    return [b[3] for b in data.B]+[q for q,_ in real.QS]+data.NONE+real.NONE+[q for q,_ in data.TA]

def load(m):
    f=f'cache_{m}.pkl'
    return pickle.load(open(f,'rb')) if os.path.exists(f) else {}
def save(m,c):
    pickle.dump(c,open(f'cache_{m}.tmp','wb')); os.replace(f'cache_{m}.tmp',f'cache_{m}.pkl')

def make(m):
    if m=='best':
        from ai_edge_litert.interpreter import Interpreter; import sentencepiece as sp
        k=sp.SentencePieceProcessor(model_file='gem/sentencepiece.model'); it=Interpreter('gem/gemma.tflite',num_threads=3); it.allocate_tensors(); I=it.get_input_details(); O=it.get_output_details()
        def e(t):
            ids=([2]+k.encode(t)+[1])[:512]
            for n,d in enumerate(I):
                x=np.zeros(d['shape'],d['dtype']); x[0,:len(ids)]=ids if n==0 else 1; it.set_tensor(d['index'],x)
            it.invoke(); v=it.get_tensor(O[0]['index']).reshape(-1).astype(np.float32); return v/np.linalg.norm(v),None
        return e
    import onnxruntime as o; from tokenizers import Tokenizer
    so=o.SessionOptions(); so.intra_op_num_threads=3; s=o.InferenceSession(f'{S}/models/{m}/model.onnx',so); tk=Tokenizer.from_file(f'{S}/models/{m}/tokenizer.json'); tk.no_padding(); tk.enable_truncation(256); names=[i.name for i in s.get_inputs()]
    def e(t):
        x=tk.encode(t); f={'input_ids':x.ids,'attention_mask':x.attention_mask,'token_type_ids':x.type_ids}
        h=s.run(None,{k:np.array([f[k]],np.int64) for k in names})[0][0]; v=h.mean(0)
        # one vector per word, after the prefix
        p=next((len(p) for p in P[m] if p and t.startswith(p)),0); words=[]; vecs=[]
        for mt in re.finditer(r'[\w\u0900-\u0DFF]+',t[p:]):
            a,b=mt.start()+p,mt.end()+p; ix=[i for i,(u,w) in enumerate(x.offsets) if w>a and u<b and w>u]
            if ix: w_=h[ix].mean(0); words.append(mt[0].lower()); vecs.append(w_/np.linalg.norm(w_))
        return (v/np.linalg.norm(v)).astype(np.float32),(words,np.array(vecs,np.float32))
    return e

if __name__=='__main__':
    m=sys.argv[1]; fresh=len(sys.argv)>2; qp,dp=P[m]; c=load(m)
    # reuse the large vectors already made for the practice set
    if m=='best' and not c:
        z=np.load('best.npz'); v=lambda a:a.astype(np.float32)
        for i,b in enumerate(data.B):
            for k,t in enumerate([b[1],b[2],whole(b)]): c[dp+t]=(v(z['dev_d'][k,i]),None)
        for w,qs in (('q',[b[3] for b in data.B]),('n',data.NONE)):
            for i,q in enumerate(qs):
                c[qp+q]=(v(z['dev_'+w][0,i]),None); c[qp+'a book about '+q]=(v(z['dev_'+w][1,i]),None)
    need=[] if fresh else [dp+t for b in data.B+real.B for t in doc_texts(b)]
    need+=[qp+x for q in queries(fresh) for x in (q,'a book about '+q)]
    if m!='best' and not fresh: need+=[qp+'a book about '+t.strip() for t in open('themes.txt') if t.strip()]
    need=[t for t in dict.fromkeys(need) if t not in c]
    print(m,len(need),'to embed',flush=True); e=make(m); t0=time.time()
    for i,t in enumerate(need):
        c[t]=e(t)
        if i%50==49: save(m,c); print(i+1,round(1000*(time.time()-t0)/(i+1)),'ms each',flush=True)
    save(m,c); print('done',round(time.time()-t0),'s',flush=True)
