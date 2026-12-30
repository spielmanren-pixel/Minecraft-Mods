import sys,zipfile,zlib,lzma,collections,struct,re
import zopfli.zlib
z=zipfile.ZipFile(sys.argv[1])
c={i.filename:z.read(i) for i in z.infolist() if i.filename.endswith('.class')}
def d(b): 
    o=zlib.compressobj(9,8,-15,9); return len(o.compress(b)+o.flush())
print('SIZE raw',sum(map(len,c.values())),'each',sum(d(b) for b in c.values()))
def solid(names): return b''.join(c[n] for n in names)
a=sorted(c); print('SIZE by name',d(solid(a)))
b=sorted(c,key=lambda n:(n.count('/'),-len(c[n]))); print('SIZE by size',d(solid(b)))
# next to each other what shares the most words
def words(b): return set(re.findall(rb'[A-Za-z/$;_<>()]{6,}',b))
w={n:words(c[n]) for n in c}
left=set(c); cur=max(left,key=lambda n:len(c[n])); order=[cur]; left.discard(cur)
while left:
    cur=max(left,key=lambda n:(len(w[n]&w[cur])/ (len(w[n])+20),n)); order.append(cur); left.discard(cur)
s=solid(order); print('SIZE by likeness',d(s))
print('SIZE lzma',len(lzma.compress(s,preset=9|lzma.PRESET_EXTREME)))
# utf8 apart from the rest
def split(b):
    n=struct.unpack('>H',b[8:10])[0]; p=10; i=1; u=[]; r=[b[:10]]
    while i<n:
        t=b[p]
        if t==1: l=struct.unpack('>H',b[p+1:p+3])[0]; u.append(b[p+3:p+3+l]); r.append(b'\1'); p+=3+l
        elif t in(3,4,9,10,11,12,17,18): r.append(b[p:p+5]); p+=5
        elif t in(5,6): r.append(b[p:p+9]); p+=9; i+=1
        elif t==15: r.append(b[p:p+4]); p+=4
        else: r.append(b[p:p+3]); p+=3
        i+=1
    r.append(b[p:]); return u,b''.join(r)
al=[split(c[n]) for n in order]
u=set(); [u.update(x[0]) for x in al]
print('SIZE words',sum(len(x) for x in u),len(u),'deflated',d(b'\n'.join(sorted(u))),'the rest deflated',d(b''.join(x[1] for x in al)), 'raw rest',sum(len(x[1]) for x in al))
own=[x for x in u if b' ' in x]; print('SIZE sentences',sum(map(len,own)),d(b'\n'.join(sorted(own))))
import time; t=time.time(); q=zopfli.zlib.compress(s,numiterations=5); print('SIZE zopfli',len(q),int(time.time()-t),'s')
