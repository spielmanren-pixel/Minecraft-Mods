import sys,zipfile,zlib,lzma,re
import zopfli.zlib
def d(b):
    o=zlib.compressobj(9,8,-15,9); return len(o.compress(b)+o.flush())
def words(b): return set(re.findall(rb'[A-Za-z/$;_<>()]{6,}',b))
def order(c):
    w={n:words(c[n]) for n in c}
    left=set(c); cur=max(left,key=lambda n:(len(c[n]),n)); o=[cur]; left.discard(cur)
    while left:
        cur=max(left,key=lambda n:(len(w[n]&w[cur])/(len(w[n])+20),n)); o.append(cur); left.discard(cur)
    return o
for f in sys.argv[1:]:
    z=zipfile.ZipFile(f); c={i.filename:z.read(i) for i in z.infolist() if i.filename.endswith('.class')}
    s=b''.join(c[n] for n in order(c))
    print('SIZE3',f.split('/')[-1],'classes',len(c),'raw',len(s),'each',sum(d(b) for b in c.values()),'solid',d(s),'zopfli',len(zopfli.zlib.compress(s,numiterations=5)),'lzma',len(lzma.compress(s,preset=9|lzma.PRESET_EXTREME)))
