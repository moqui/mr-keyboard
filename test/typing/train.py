import numpy as np,sys,collections
# Fit the weights of TypingCorrection.kt: one linear score for each option, and a softmax over the options.
# usage: train.py dev.features...   (needs numpy; five-fold results first, then the weights)
OK=11 # weight of one correct word; the cases hold fewer of them than real typing does
NAMES='lm lmhi dist distlen freq known norm wl split keep keepknown keepfreq keeplen keepcap prefix first samelen keepoov splitfreq swap'.split()
def load(f):
    C=[];cur=None
    for l in open(f):
        p=l.rstrip('\n').split('\t')
        if p[0]=='#': cur=[p[1],p[2],p[3],[]];C.append(cur)
        else: cur[3].append((p[0],*map(float,p[1:])))
    return C
def swap(a,b): return len(a)==len(b) and a!=b and any(a==b[:i]+b[i+1]+b[i]+b[i+2:] for i in range(len(b)-1))
def feats(c):
    t=c[1];lo=t.lower();O=c[3];X=[]
    for i,(w,p,d,fr,n,wl,sp) in enumerate(O):
        k=i==0; f=max(fr,0)/255
        X.append([np.log(p+1e-3),-np.log(1-min(p,1)+.02),d,d/len(t),0 if k else f,0 if k else float(fr>0),0 if k else n,0 if k else wl,0 if k else sp,
          k,k*(fr>0),k*f,k*min(len(t),8)/8,k*t[0].isupper(),float(w.startswith(lo) and not k),float(w[0]!=lo[0]),float(len(w)!=len(lo)),k*(fr<=0)*np.log(p+1e-3),0 if k else sp*f,float(swap(lo,w))])
    return np.array(X,float)
def pack(C):
    X=[feats(c) for c in C];m=max(len(x) for x in X);A=np.zeros((len(C),m,len(NAMES)));M=np.zeros((len(C),m),bool);y=np.full(len(C),-1)
    for i,(c,x) in enumerate(zip(C,X)):
        A[i,:len(x)]=x;M[i,:len(x)]=1
        for j,o in enumerate(c[3]):
            if o[0]==c[2].lower(): y[i]=j;break
    return A,M,y
def fit(C,okw,l2=1e-3,it=1500):
    A,M,y=pack(C);typo=np.array([c[0]=='typo' for c in C]);
    # target not offered: the best action is to keep the typed word
    y=np.where(y<0,0,y);W=np.where(typo,1.0,okw)
    miss=typo&(y==0);W=np.where(miss,.3,W)
    sd=A[M].std(0)+1e-9;B=A/sd;w=np.zeros(B.shape[2]);m=v=0
    for t in range(1,it+1):
        s=B@w;s[~M]=-1e9;s-=s.max(1,keepdims=True);P=np.exp(s);P/=P.sum(1,keepdims=True)
        G=P.copy();G[np.arange(len(y)),y]-=1
        g=np.einsum('i,ij,ijk->k',W,G,B)/W.sum()+l2*w
        m=.9*m+.1*g;v=.999*v+.001*g*g;w-=.05*(m/(1-.9**t))/(np.sqrt(v/(1-.999**t))+1e-8)
    return w/sd
def ev(C,w,th):
    A,M,y=pack(C);s=A@w;s[~M]=-1e9;b=s[:,1:].argmax(1)+1;mar=s[np.arange(len(s)),b]-s[:,0];r=collections.Counter()
    top=np.argsort(-s[:,1:],1)[:,:3]+1
    for i,c in enumerate(C):
        ch=b[i] if mar[i]>th else 0
        if c[0]=='typo': r['t']+=1;r['fix']+=ch>0 and ch==y[i];r['wrong']+=ch>0 and ch!=y[i];r['top3']+=y[i] in top[i]
        else: r['o']+=1;r['broke']+=ch>0
    return r
def show(n,r): 
    t=max(r['t'],1);o=max(r['o'],1);print(f"{n} fixed {r['fix']/t:.1%} wrong {r['wrong']/t:.1%} top3 {r['top3']/t:.1%} broken {r['broke']/o:.2%} of {r['o']}")
if __name__=='__main__':
    known=lambda f:[c[:3]+[c[3][:1]+[o for o in c[3][1:] if o[3]>0 or o[5]>0 or o[6]>0]] for c in load(f)]
    C=[c for f in sys.argv[1:] for c in known(f)];np.random.RandomState(1).shuffle(C);P=[C[i::5] for i in range(5)]
    R=[fit([c for j in range(5) if j!=i for c in P[j]],OK) for i in range(5)]
    for th in (0,.25,.5,.75,1): show(f'margin {th}',sum((ev(P[i],R[i],th) for i in range(5)),collections.Counter()))
    for n,x in zip(NAMES,fit(C,OK)): print(f'{n:10}{x:8.3f}')
