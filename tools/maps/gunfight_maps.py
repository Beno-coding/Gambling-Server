# Entwirft die Gunfight-Maps als Raster und prüft sie (Erreichbarkeit, Sichtlinien). Aufruf: python3 tools/maps/gunfight_maps.py out.json
import json, math, sys
from collections import deque
W,H=40,30
BLOCK='#pc'
def new(): return [['#']*W for _ in range(H)]
def rect(g,x1,z1,x2,z2,ch='.'):
    for z in range(z1,z2+1):
        for x in range(x1,x2+1): g[z][x]=ch
def put(g,pts,ch):
    for x,z in pts:
        assert g[z][x] not in '#', (x,z,g[z][x]); g[z][x]=ch
def reach(g,start):
    seen={start};q=deque([start])
    while q:
        x,z=q.popleft()
        for dx,dz in((1,0),(-1,0),(0,1),(0,-1)):
            nx,nz=x+dx,z+dz
            if 0<=nx<W and 0<=nz<H and (nx,nz) not in seen and g[nz][nx] not in BLOCK:
                seen.add((nx,nz));q.append((nx,nz))
    return seen
def los(g,a,b):
    # Sichtlinie zwischen Zellmitten (feines Abtasten)
    (x0,z0),(x1,z1)=a,b
    n=int(max(abs(x1-x0),abs(z1-z0))*4)+1
    for i in range(1,n):
        t=i/n; x=x0+(x1-x0)*t+0.5; z=z0+(z1-z0)*t+0.5
        if g[int(z)][int(x)] in BLOCK: return False
    return True
def cells(g,chs): return [(x,z) for z in range(H) for x in range(W) if g[z][x] in chs]
def longest_run(g):
    best=(0,None)
    for z in range(H):
        for x in range(W):
            if g[z][x] in BLOCK: continue
            for dx,dz in((1,0),(0,1),(1,1),(1,-1)):
                n=0; cx,cz=x,z
                while 0<=cx<W and 0<=cz<H and g[cz][cx] not in BLOCK: n+=1; cx+=dx; cz+=dz
                if n>best[0]: best=(n,(x,z,dx,dz))
    return best
def analyse(name,g,sites):
    a=cells(g,'a')[0]; r=reach(g,a)
    found={g[z][x] for x,z in r}
    ok=set(sites+'d')<=found
    spawnA=cells(g,'a'); spawnD=cells(g,'d'); siteC=cells(g,sites)
    vis_a=sum(1 for s in spawnA for t in siteC if los(g,s,t))
    vis_d=sum(1 for s in spawnD for t in siteC if los(g,s,t))
    mid=[c for c in cells(g,'.') if 15<=c[0]<=24 and 9<=c[1]<=18]
    vis_mid=sum(1 for s in spawnA+spawnD for t in mid if los(g,s,t))
    lr=longest_run(g)
    print(f"{name}: verbunden={ok} Spawn->Platz sichtbar A:{vis_a} D:{vis_d} Spawn->Mitte:{vis_mid} längste Gerade={lr[0]} Zellen bei {lr[1]}")
    return ok and vis_a==0 and vis_d==0

maps={}
# ======================= OASE (Wüstenstadt, Teleporter) =======================
g=new()
rect(g,15,1,24,3,'d')
rect(g,8,2,13,4); rect(g,14,2,14,3)            # West-Halle Verteidiger
rect(g,26,2,31,4); rect(g,25,2,25,3)           # Ost-Halle
rect(g,2,6,13,13); rect(g,4,8,10,11,'A')       # Platz A
rect(g,9,5,11,5)                               # Tür Verteidiger -> A
rect(g,26,6,37,13); rect(g,29,8,35,11,'B')     # Platz B
rect(g,28,5,30,5)                              # Tür Verteidiger -> B
rect(g,18,4,19,6); rect(g,19,7,22,8); rect(g,21,9,22,9)   # Mitte-Knick von Verteidigern
rect(g,16,10,23,16)                            # Markt
rect(g,14,12,15,13)                            # A-Fenster
rect(g,24,14,26,15); rect(g,27,15,31,18); rect(g,29,14,30,14)  # B-Tür + B-Garten
rect(g,8,15,12,18); rect(g,10,14,11,14); rect(g,8,19,9,19)     # A-Halle
rect(g,3,14,5,17); rect(g,3,18,4,20)           # A-Gasse (Knick)
rect(g,2,20,11,23)                             # A-Vorplatz
rect(g,34,14,36,17); rect(g,35,18,36,20)       # B-Gasse (Knick)
rect(g,28,20,37,23); rect(g,28,19,29,19)       # B-Vorplatz
rect(g,19,17,20,18); rect(g,17,18,18,21); rect(g,17,22,19,23)  # Mitte unten (Knick)
rect(g,6,24,13,25); rect(g,26,24,33,25); rect(g,17,24,22,25)   # Angreifer-Ausgänge
rect(g,14,26,25,28,'a'); rect(g,14,25,16,25); rect(g,23,25,25,25)
g[22][3]='T'; g[22][36]='U'
put(g,[(5,9),(8,10),(11,7),(32,9),(30,12),(35,7),(18,12),(21,14),(7,21),(32,21),(12,24),(27,25),(10,3),(29,3),(16,27),(23,27)],'c')
put(g,[(6,12),(33,12),(19,11),(22,12),(10,16),(29,16),(5,22),(34,22)],'p')
put(g,[(3,7),(12,6),(27,7),(36,12),(16,15),(23,10)],'h')
maps['oase']=(g,'AB')
# ======================= HAFEN (Container, Kanal) =======================
g=new()
rect(g,14,1,25,3,'d')
rect(g,4,4,12,5); rect(g,13,3,13,4)            # West-Kai Verteidiger (Knick)
rect(g,27,4,35,5); rect(g,26,3,26,4)
rect(g,2,6,13,12); rect(g,4,8,10,11,'A')
rect(g,26,6,37,12); rect(g,29,8,35,11,'B')
rect(g,17,4,18,7); rect(g,16,8,23,12)          # Kranplatz über Knick
rect(g,2,13,13,13); rect(g,26,13,37,13); rect(g,16,13,23,13)
rect(g,1,14,38,15,'~')
for x1,x2 in ((5,7),(18,21),(32,34)): rect(g,x1,14,x2,15,'=')
rect(g,2,16,12,16); rect(g,16,16,23,16); rect(g,27,16,37,16)
rect(g,3,17,11,21); rect(g,12,19,13,20)        # A-Lager mit Seitentür
rect(g,28,17,36,21); rect(g,26,19,27,20)
rect(g,18,17,21,19); rect(g,16,19,17,22); rect(g,22,19,23,22)  # Mittelgasse geteilt
rect(g,4,22,35,23)
rect(g,14,24,25,27,'a')
put(g,[(5,7),(9,10),(11,7),(28,7),(33,10),(36,7),(17,10),(22,9),(3,18),(8,20),(10,18),(29,18),(33,20),(35,17),(10,13),(30,13),(19,13),(7,22),(31,23),(16,25),(23,25),(9,4),(30,5),(19,18)],'c')
put(g,[(6,12),(33,12),(20,8),(6,16),(33,16),(12,22),(27,22),(19,22)],'p')
put(g,[(2,9),(37,9),(16,11),(23,11),(4,19),(35,19)],'h')
maps['hafen']=(g,'AB')
# ======================= TEMPEL (3 Plätze) =======================
g=new()
rect(g,15,1,24,3,'d')
rect(g,3,4,13,5); rect(g,26,4,36,5); rect(g,14,3,14,4); rect(g,25,3,25,4)
rect(g,2,7,10,13); rect(g,3,9,8,12,'A')
rect(g,15,7,24,11); rect(g,17,8,22,10,'B')
rect(g,29,7,37,13); rect(g,31,9,36,12,'C')
rect(g,4,6,6,6); rect(g,33,6,35,6)
rect(g,16,12,23,15)
rect(g,4,14,6,16); rect(g,6,17,8,19)             # A-Treppe mit Knick
rect(g,32,14,34,16); rect(g,30,17,32,19)
rect(g,12,16,27,19); rect(g,9,18,11,18); rect(g,28,18,29,18)
rect(g,3,20,10,21); rect(g,29,20,36,21); rect(g,11,20,15,21); rect(g,24,20,28,21)
rect(g,15,22,24,26,'a')
rect(g,11,9,14,10); rect(g,25,9,28,10)
put(g,[(5,8),(9,11),(7,13),(16,8),(23,8),(19,11),(30,8),(34,11),(36,13),(18,13),(21,14),(14,17),(25,18),(19,17),(8,21),(31,20),(17,23),(22,23),(10,5),(29,4)],'c')
put(g,[(6,10),(33,10),(13,9),(26,10),(17,18),(22,17),(4,20),(35,21),(17,14),(22,12),(19,19)],'p')
put(g,[(2,12),(37,12),(20,12),(12,19),(27,16)],'h')
maps['tempel']=(g,'ABC')

MID={'oase':(16,10,23,16),'hafen':(16,8,23,12),'tempel':(16,12,23,19)}
def midcells(g,k):
    x1,z1,x2,z2=MID[k]; return [(x,z) for z in range(z1,z2+1) for x in range(x1,x2+1) if g[z][x] not in BLOCK]
def line_cells(a,b):
    (x0,z0),(x1,z1)=a,b; n=int(max(abs(x1-x0),abs(z1-z0))*4)+1; out=set()
    for i in range(1,n):
        t=i/n; out.add((int(x0+(x1-x0)*t+0.5),int(z0+(z1-z0)*t+0.5)))
    return out
def optimise(k,g,sites):
    a0=cells(g,'a')[0]
    need=set(sites+'d')
    for it in range(80):
        targets=cells(g,sites)+midcells(g,k)
        lines=[(s,t) for s in cells(g,'ad') for t in targets if los(g,s,t) and not (g[t[1]][t[0]] in sites+'.' and t in cells(g,sites) and False)]
        lines=[(s,t) for s,t in lines if not (g[s[1]][s[0]]=='d' and t in midcells(g,k) and False)]
        lr=longest_run(g)
        if not lines and lr[0]<=16: break
        cnt={}
        for s,t in lines:
            for c in line_cells(s,t):
                if g[c[1]][c[0]] in '.=~h' and c not in (s,t): cnt[c]=cnt.get(c,0)+1
        if lr[0]>16:
            x,z,dx,dz=lr[1]; mid=(x+dx*(lr[0]//2), z+dz*(lr[0]//2))
            if g[mid[1]][mid[0]] in '.=~h': cnt[mid]=cnt.get(mid,0)+50
        placed=False
        for c,_ in sorted(cnt.items(), key=lambda kv:-kv[1]):
            old=g[c[1]][c[0]]
            g[c[1]][c[0]]='p'
            found={g[z][x] for x,z in reach(g,a0)}
            # alle begehbaren Zellen müssen erreichbar bleiben
            walk=set(cells(g,'.adABCT U=~h'.replace(' ','')))
            if need<=found and walk<=reach(g,a0)|set():
                placed=True; break
            g[c[1]][c[0]]=old
        if not placed: break
allok=True
out={}
for k,(g,s) in maps.items():
    optimise(k,g,s)
    allok &= analyse(k,g,s)
    out[k]=[''.join(r) for r in g]
json.dump(out, open(sys.argv[1],'w'))
print('ALLES OK' if allok else 'NACHBESSERN')
