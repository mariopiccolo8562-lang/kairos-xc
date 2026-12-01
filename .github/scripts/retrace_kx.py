# Solo per leggere un errore (1 dicembre 2026): traduce i nomi ridotti (R8) di tre chiusure di HomeActivity in XC 3.4.55.
import re, sys
M = open(sys.argv[1], encoding='utf8').read().splitlines()
cls = {}; cur = None
for ln in M:
    if ln.startswith('#'): continue
    m = re.match(r'^(\S+) -> (\S+):$', ln)
    if m: cur = {'orig': m.group(1), 'meth': []}; cls[m.group(2)] = cur; continue
    m = re.match(r'^\s+(?:(\d+):(\d+):)?(.+?) -> (\S+)$', ln)
    if m and cur is not None and '(' in m.group(3):
        cur['meth'].append((int(m.group(1) or 0), int(m.group(2) or 0), m.group(3), m.group(4)))
FR = [('q', 'd', 1), ('c', 'b', 11), ('b', 'i', 36), ('o', '<init>', 281), ('e', 'b', 82), ('c', 'j', 89), ('O0', 'b', 9), ('HomeActivity', 't', 148)]
for short, meth, line in FR:
    hits = [(k, v) for k, v in cls.items() if k.split('.')[-1] == short]
    print(f'=== {short}.{meth}:{line}  ({len(hits)} classi)')
    for k, v in hits:
        ms = [x for x in v['meth'] if x[3] == meth and (x[0] == 0 or x[0] <= line <= x[1])]
        if ms and (v['orig'].startswith('com.kairos') or len(hits) < 6):
            for a, b, sig, ob in ms[:6]: print(f'   {k} = {v["orig"]}  ::  {sig}  [{a}:{b}]')
