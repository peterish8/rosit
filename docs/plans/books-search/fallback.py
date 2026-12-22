# Words-only search: titles (exact, half typed, one-letter mistake) and questions.
import numpy as np,random,data,real,lex
def rank(s,i): return 99 if s[i]<=0 else int((s>=s[i]).sum())   # ties count against
random.seed(1); az='abcdefghijklmnopqrstuvwxyz'
def typo(t):
    w=t.lower().split(); j=max(range(len(w)),key=lambda k:len(w[k])); x=w[j]; p=random.randrange(len(x)); k=random.randrange(3)
    w[j]=x[:p]+x[p+1:] if k==0 else x[:p]+random.choice(az)+x[p+1:] if k==1 else x[:p]+random.choice(az)+x[p:]; return ' '.join(w)
def half(t): 
    w=lex.content(t) or lex.words(t); return ' '.join(x[:max(3,(len(x)+1)//2)] for x in w)
for name,B in (('practice 60',data.B),('real 50',real.B),('all 110',data.B+real.B)):
    ix=lex.index(B)
    for kind,f,reps in (('exact title',lambda t:t,1),('one letter wrong',typo,20),('word beginnings',half,1)):
        r=np.array([rank(np.array(lex.search(ix,f(b[0]))),i) for _ in range(reps) for i,b in enumerate(B)])
        print(f'{name:12} {kind:18} first {100*(r<=1).mean():.1f}%  top3 {100*(r<=3).mean():.1f}%  (n={len(r)})')
for name,B,Q,g in (('practice questions',data.B,[b[3] for b in data.B],range(60)),('real questions',real.B,[q for q,_ in real.QS],[i for _,i in real.QS])):
    ix=lex.index(B); r=np.array([rank(np.array(lex.search(ix,q)),i) for q,i in zip(Q,g)])
    print(f'{name:31} first {100*(r<=1).mean():.0f}%  top3 {100*(r<=3).mean():.0f}%')
