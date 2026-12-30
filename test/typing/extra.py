# Error classes that the typing logs miss: known misspellings and a missing space between two words.
# usage: extra.py misspellings.txt words.tsv out.tsv part
#   misspellings.txt  lines "wrong->right" (Wikipedia: Lists of common misspellings/For machines)
#   words.tsv         cases of extract.py;  part  0 for training, 1 for test
import random,re,sys
random.seed(5);pairs=[];part=int(sys.argv[4])
for l in open(sys.argv[1]):
    m=re.match(r"^\s*([a-z']+)->([a-z' ]+)\s*$",l)
    if m and m[1]!=m[2]: pairs.append((m[1],m[2]))
random.shuffle(pairs)
before=['I think that','it was','we need the','','this is','you can','they were','a','the','to','and','please']
rows=[('typo',random.choice(before),a,b) for a,b in pairs[part*700:part*700+700]]
seen={};
for l in open(sys.argv[2]):
    kind,b,_,w=l.rstrip('\n').split('\t');p=b.split()
    if kind=='ok' and p and re.fullmatch(r"[A-Za-z']{4,}",p[-1]+w): seen.setdefault((p[-1]+w).lower(),('typo',' '.join(p[:-1]),p[-1]+w,p[-1]+' '+w))
rows+=random.sample(list(seen.values()),min(500,len(seen)))
with open(sys.argv[3],'w') as o:
    for r in rows: o.write('\t'.join(r)+'\n')
