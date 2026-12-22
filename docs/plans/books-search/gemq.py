import sys,time,pickle,numpy as np,onnxruntime as o,sentencepiece as sp,emb,data,real,real2
S=emb.S; so=o.SessionOptions(); so.intra_op_num_threads=4; s=o.InferenceSession(f'{S}/models/bestq/model_q4.onnx',so); print([i.name for i in s.get_inputs()],[(x.name,x.shape) for x in s.get_outputs()])
k=sp.SentencePieceProcessor(model_file=f'{S}/models/bestq/tokenizer.model'); old=emb.load('best'); c={}; T=[]; t0=time.time()
for i,t in enumerate(old):
    ids=[2]+k.encode(t)+[1]; a=np.array([ids],np.int64); x=time.time(); v=s.run(['sentence_embedding'],{'input_ids':a,'attention_mask':np.ones_like(a)})[0][0]; T.append((len(ids),time.time()-x)); c[t]=((v/np.linalg.norm(v)).astype(np.float32),None)
print(len(c),'texts',round(time.time()-t0),'s; ms median',1000*np.median([b for _,b in T]),'tokens',np.median([a for a,_ in T]))
print('same as before, cosine',np.mean([c[t][0]@old[t][0] for t in c]),min(c[t][0]@old[t][0] for t in c))
pickle.dump(c,open('cache_bestq.pkl','wb'))
