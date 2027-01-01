# stacks.py <cpu.tsv|alloc.tsv> <phase> N [frame...]: shares under TableGameRunner.play by innermost component, self, inclusive, and the children of each frame
import sys,collections,re
f,ph,N=sys.argv[1],sys.argv[2],int(sys.argv[3]); want=sys.argv[4:]; al='alloc' in f
CATS=[('legal actions','LegalActionEnumerator.'),('trigger detection','TriggerDetector'),('projection','StateProjector.'),('projection','ProjectionReuse.'),('board evaluation','BoardFeatures'),('board evaluation','Evaluator.'),('game log','GameLogWriter'),('playout policy (own work)','PlayoutPolicy.'),('action processing (other)','ActionProcessor.'),('strategist/combat (own work)','Strategist.'),('strategist/combat (own work)','CombatAdvisor.')]
strip=lambda m:re.sub(r'-[A-Za-z0-9_-]{7}(\$default)?$',r'\1',m.rstrip('*'))
tot=n=0; cat=collections.Counter(); self_=collections.Counter(); inc=collections.Counter(); cls=collections.Counter(); site=collections.Counter(); ch={w:collections.Counter() for w in want}; cht=collections.Counter()
for l in open(f):
    p=l.rstrip('\n').split('\t')
    if p[1]!=ph: continue
    w=int(p[0]); st=p[-1].split(';')[:-1]; tot+=w
    if not any(s.startswith('TableGameRunner.play') for s in st): continue
    n+=w
    if al: cls[p[2]]+=w
    eng=next((s for s in st if s.endswith('*') and 'Lazy' not in s),st[0]); site[strip(eng)]+=w
    s2=[strip(s) for s in st]; self_[s2[0]]+=w
    for s in set(s2): inc[s]+=w
    for s in s2:
        k=next((a for a,b in CATS if b in s),None)
        if k: cat[k]+=w; break
    else: cat['other']+=w
    for x in want:
        i=next((i for i,s in enumerate(s2) if s.startswith(x)),None)
        if i is not None: cht[x]+=w; ch[x][next((s for s in reversed(s2[:i]) if 'Lazy' not in s),'(self)')]+=w
print(f'phase {ph}: {n:,} in games of {tot:,} total')
def show(t,c,k=N): print(t); [print(f'  {100*v/n:5.1f}% {m}') for m,v in c.most_common(k)]
show('COMPONENT (innermost)',cat,12)
if al: show('CLASS',cls)
show('NEAREST ENGINE FRAME',site)
if not al: show('SELF',self_)
show('INCLUSIVE',inc,2*N+14)
for x in want: print(f'{x} {100*cht[x]/n:.1f}%'); [print(f'   {100*v/n:4.1f}% {m}') for m,v in ch[x].most_common(9)]
