import sys,zipfile,collections,struct
for f in sys.argv[1:]:
    z=zipfile.ZipFile(f); import os
    print('JAR',os.path.basename(f),os.path.getsize(f),'files',len(z.infolist()))
    if 'sources' in f: continue
    s=collections.defaultdict(lambda:[0,0,0]); k=[]
    for i in z.infolist():
        e=i.filename.rsplit('.',1)[-1] if '.' in i.filename else i.filename
        v=s[e]; v[0]+=1; v[1]+=i.file_size; v[2]+=i.compress_size
        k.append((i.compress_size,i.file_size,i.filename))
    for e,v in sorted(s.items(),key=lambda x:-x[1][2]): print('KIND',e,*v)
    for x in sorted(k,reverse=True)[:70]: print('BIG',*x)
    # what is in the classes: debug attributes against the rest
    a=collections.Counter()
    def cls(b):
        n=struct.unpack('>H',b[8:10])[0]; p=10; u={}; i=1
        while i<n:
            t=b[p]
            if t==1: l=struct.unpack('>H',b[p+1:p+3])[0]; u[i]=b[p+3:p+3+l].decode('utf8','replace'); a['utf8']+=l+3; p+=3+l
            elif t in(3,4,9,10,11,12,17,18): p+=5
            elif t in(5,6): p+=9; i+=1
            elif t==15: p+=4
            else: p+=3
            i+=1
        a['pool']+=p-10
        p+=6; c=struct.unpack('>H',b[p:p+2])[0]; p+=2+2*c
        def attrs(p):
            c=struct.unpack('>H',b[p:p+2])[0]; p+=2
            for _ in range(c):
                nm,l=struct.unpack('>HI',b[p:p+6]); nm=u[nm]; q=p+6
                if nm=='Code':
                    ms,ml,cl=struct.unpack('>HHI',b[q:q+8]); a['code']+=cl; r=q+8+cl; el=struct.unpack('>H',b[r:r+2])[0]; r+=2+8*el; attrs(r)
                else: a[nm]+=l+6
                p=q+l
            return p
        for _ in range(2):
            c=struct.unpack('>H',b[p:p+2])[0]; p+=2
            for _ in range(c): p=attrs(p+6)
        attrs(p)
    for i in z.infolist():
        if i.filename.endswith('.class'): cls(z.read(i))
    print('INSIDE',a.most_common(25))
