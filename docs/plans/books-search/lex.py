# Words only, no model. Easy to port: lowercase words, a small stop list, four kinds of match.
import re,math
STOP=set('the a an and or but to of in on at for with is was were be that this it i my me who how about by from as not no one book someone something made people being your you do which what story when he she they so um uh like'.split())
def words(t): return re.findall(r'[\w\u0900-\u0DFF]+',t.lower())
def content(t): return [w for w in words(t) if w not in STOP]
def one_edit(a,b):
    if abs(len(a)-len(b))>1: return False
    i=0
    while i<min(len(a),len(b)) and a[i]==b[i]: i+=1
    return a[i+1:]==b[i+1:] or a[i:]==b[i+1:] or a[i+1:]==b[i:] or (a[i:i+2]==b[i:i+2][::-1] and a[i+2:]==b[i+2:])
def match(q,w):
    if q==w: return 1.0
    if len(q)>=3 and w.startswith(q): return 0.8
    if len(q)>=5 and len(w)>=5 and q[:5]==w[:5]: return 0.7
    if len(q)>=3 and len(w)>=4 and one_edit(q,w): return 0.6
    return 0.0
def index(books):
    D=[(set(content(b[0])),set(content(b[1]+' '+b[2])),' '.join(words(b[0]))) for b in books]
    df={}
    for t,x,_ in D:
        for w in t|x: df[w]=df.get(w,0)+1
    return D,df
def search(ix,q):
    D,df=ix; N=len(D); qs=content(q) or words(q); phrase=' '.join(words(q)); out=[0.0]*N
    for w in set(qs):
        hit=[(max((match(w,x) for x in t),default=0),max((match(w,x) for x in body),default=0)) for t,body,_ in D]
        n=sum(1 for t,b in hit if t or b)
        if not n: continue
        idf=math.log(1+N/n)
        for i,(t,b) in enumerate(hit): out[i]+=idf*max(3*t,b)
    for i,(_,_,title) in enumerate(D):
        if phrase and (' '+phrase+' ') in (' '+title+' ') : out[i]+=1000*len(phrase)/len(title)
    return out
def rare(ix,q):
    # only words that at most two books have; used to nudge the meaning search
    D,df=ix; out=[0.0]*len(D)
    for w in set(content(q)):
        if len(w)<4: continue
        hit=[max((match(w,x) for x in t|b),default=0) for t,b,_ in D]
        if 0<sum(1 for h in hit if h>=.7)<=2:
            for i,h in enumerate(hit):
                if h>=.7: out[i]+=h
    return out
