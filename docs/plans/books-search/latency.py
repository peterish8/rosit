import sys,time,numpy as np
import emb,real
m=sys.argv[1]; k=int(sys.argv[2]); qp=emb.P[m][0]; e=emb.make(m); e(qp+'warm up'); e(qp+'warm up again')
T=[]
for q,_ in (real.QS*3)[:k]:
    t=time.perf_counter(); e(qp+q); e(qp+'a book about '+q); T.append(1000*(time.perf_counter()-t))
print(f'{m:9} two passes, ms: best {min(T):.1f} median {np.median(T):.1f} p95 {np.percentile(T,95):.1f} n={k}',flush=True)
if m=='light':
    # comparing with everything saved: whole + 6 pieces + 20 words an entry, 384 numbers each, for a 5-word question
    r=np.random.default_rng(0)
    for N in (100,1000,5000):
        W=r.random((N,384),np.float32); C=r.random((N*6,384),np.float32); D=r.random((N*20,384),np.float32); q=r.random(384,np.float32); Q=r.random((384,5),np.float32); t=[]
        for _ in range(15):
            a=time.perf_counter(); s=W@q+(C@q).reshape(N,6).max(1)+(D@Q).reshape(N,20,5).max(1).mean(1); np.argsort(-s)[:10]; t.append(1000*(time.perf_counter()-a))
        print(f'compare with {N} entries: best {min(t):.2f} median {np.median(t):.2f} ms, {N*27*384/1e6:.0f}M multiplications a pass',flush=True)
