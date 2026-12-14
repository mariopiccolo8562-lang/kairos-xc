import re, sys
for n in sys.argv[1:]:
    L = [dict(re.findall(r'(\w+)=(\S+)', l)) for l in open(f'kxp-{n}.log') if 'pos=' in l]
    if not L: print(n, 'NIENTE VISIONE'); continue
    f = [i for i, x in enumerate(L) if x['play'] == 'true']; st = f[0] if f else 0; R = L[st:]
    print(f"{n:8} secondi={len(R)} FERMO={sum(x['play'] != 'true' for x in R)}s volte={sum(a['play'] == 'true' and b['play'] != 'true' for a, b in zip(R, R[1:]))} riattacchi={R[-1]['joins']} scorta_max={max(int(x['buf']) for x in R)/1000:.1f}s partenza={st}s lento={sum(x['v'] != '1.0' for x in R)}s crash={len(open(f'crash-{n}.log').read().strip())}")
