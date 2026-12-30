# Make cases from the Aalto mobile typing logs (Palin et al., 2019), words typed one letter at a time.
# usage: extract.py log.sql dev.tsv test.tsv
import re,collections,json,random,sys
sec=collections.defaultdict(list)
rx=re.compile(r"\((\d+),(\d+),(\d+),'([^']*)','((?:[^'\\]|\\.)*)','((?:[^'\\]|\\.)*)','((?:[^'\\]|\\.)*)','((?:[^'\\]|\\.)*)',.*?,(-?[\d.]+|NULL),(-?[\d.]+|NULL),(-?[\d.]+|NULL)\)[,;]",re.S)
un=lambda s:re.sub(r"\\(.)",r"\1",s)
with open(sys.argv[1],encoding='latin1') as f:
    for line in f:
        if not line.startswith('INSERT'): continue
        for m in rx.finditer(line):
            ts,_,sid,typ,_,_,data,inp,sw,pr,au=m.groups()
            if typ!='input': continue
            try: inp=un(inp).encode('latin1').decode('utf8')
            except Exception: inp=un(inp)
            sec[int(sid)].append((int(ts),inp.replace('\u2019',"'"),any(x not in('0','NULL','0.0') for x in(sw,pr,au))))
fin={}
for s,ev in sec.items():
    ev.sort(); fin[s]=max((e[1] for e in ev[-3:]),key=len).strip()
cnt=collections.Counter(fin.values())
targets=[t for t,c in cnt.items() if c>=3 and len(t.split())>=3]
bylen=collections.defaultdict(list)
for t in targets: bylen[len(t.split())].append(t)
norm=lambda w:w.strip(".,!?;:\"()").lower()
rows=[];used=0
for s,ev in sec.items():
    fw=[norm(w) for w in fin[s].split()]
    best=None;bs=0
    for t in bylen.get(len(fw),[]):
        tw=[norm(w) for w in t.split()]; k=sum(a==b for a,b in zip(fw,tw))/len(fw)
        if k*1000+cnt[t]>bs: bs=k*1000+cnt[t];best=t;bk=k
    if not best or bk<0.7: continue
    tw=best.split();used+=1;seen=set();prev='';clean=0
    for ts,inp,ite in ev:
        if ite or not(inp[:-1]==prev or inp==prev[:-1]): clean=None            # something other than one tap changed the text
        if inp.endswith(' ') and inp[:-1]==prev and clean is not None:
            ws=inp.split();i=len(ws)-1
            if 0<=i<len(tw) and i not in seen and len(ws)>0 and [norm(w) for w in ws[:-1]][-2:]==[norm(w) for w in tw[:i]][-2:]:
                seen.add(i);ty,ex=ws[-1],tw[i]
                if re.fullmatch(r"[A-Za-z']+",ty) and re.fullmatch(r"[A-Za-z']+",ex): rows.append((' '.join(tw[:i]),ty,ex))
        if inp.endswith(' ') or inp=='': clean=0
        elif not inp.startswith(prev) and clean is not None: clean=None if len(prev)-len(inp)>1 else clean
        prev=inp
low=[r for r in rows if len(r[1])>1]
err=[r for r in low if r[1].lower()!=r[2].lower()]
# far pairs are misaligned words, not typos
def lev(a,b):
    p=list(range(len(b)+1))
    for i,x in enumerate(a,1):
        q=[i]
        for j,y in enumerate(b,1): q.append(min(p[j]+1,q[-1]+1,p[j-1]+(x!=y)))
        p=q
    return p[-1]
err=[r for r in err if lev(r[1].lower(),r[2].lower())<=max(1,len(r[2])*0.4+0.5)]
ok=[r for r in low if r[1].lower()==r[2].lower()]
print('sections',len(sec),'aligned',used,'targets',len(targets),'words',len(low),'correct',len(ok),'typos',len(err),file=sys.stderr)
random.seed(7);random.shuffle(ok);random.shuffle(err)
for path,typos,right in ((sys.argv[2],err[:3000],ok[:6000]),(sys.argv[3],err[3000:7000],ok[6000:16000])):
    with open(path,'w') as o:
        for r in typos+right: o.write('\t'.join(('typo' if r[1].lower()!=r[2].lower() else 'ok',)+r)+'\n')
