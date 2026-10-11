#!/usr/bin/env python3
"""Extract per-table DDL + seed data from the Supabase cluster dump into docs/migrations/deployed/<table>.sql.
Usage: tools/extract_deployed.py <dump> <outdir>"""
import re, sys, os, collections
dump, out = sys.argv[1], sys.argv[2]
PHASE1 = ['profile','category','category_template','account','balance_anchor','budget_period','budget_limit','txn',
          'habit_log','streak','icon_pack','icon_asset','colour_swatch','currency','analysis_block']
PHASE2 = ['notification_ledger','recurring','merchant_rule']
TABLES = PHASE1 + PHASE2
SEED = ['category_template','icon_pack','icon_asset','colour_swatch','currency','analysis_block']  # user rows are never extracted
lines = open(dump, encoding='utf8').read().split('\n')
stmts = []  # (kind, table, text)
i = 0
buf = []
while i < len(lines):
    l = lines[i]
    if l.startswith('--') or (not buf and not l.strip()):
        i += 1; continue
    if l.startswith('COPY ') and not buf:
        j = i
        while lines[j] != '\\.': j += 1
        sch, tb = l.split()[1].split('.')[0:2]
        stmts.append(('copy', tb.strip('"') if sch == 'public' else None, '\n'.join(lines[i:j+1])))
        i = j + 1; continue
    buf.append(l)
    if l.rstrip().endswith(';') and not (l.startswith('    ') and buf[0].startswith('CREATE FUNCTION')):
        text = '\n'.join(buf)
        # a function body spans many ';' — handle by $$ tracking
        if text.count('$$') % 2 == 0 and text.count('$_$') % 2 == 0:
            stmts.append(('stmt', None, text)); buf = []
    i += 1
files = collections.defaultdict(list)
for kind, t, text in stmts:
    if kind == 'copy':
        if t in SEED: files[t].append(('3 seed', text))
        continue
    m = re.match(r'CREATE TABLE public\.(\w+) ', text)
    if m and m.group(1) in TABLES: files[m.group(1)].append(('0 table', text)); continue
    m = re.match(r'ALTER TABLE ONLY public\.(\w+)\s', text)
    if m and m.group(1) in TABLES and 'ADD CONSTRAINT' in text: files[m.group(1)].append(('1 constraint', text)); continue
    m = re.match(r'CREATE (?:UNIQUE )?INDEX \w+ ON public\.(\w+) ', text)
    if m and m.group(1) in TABLES: files[m.group(1)].append(('2 index', text)); continue
    m = re.match(r'CREATE TRIGGER \w+ .*? ON public\.(\w+) ', text, re.S)
    if m and m.group(1) in TABLES: files[m.group(1)].append(('4 trigger (NOT ported - see architecture F-prime3)', text)); continue
    m = re.match(r'COMMENT ON (?:TABLE|COLUMN) public\.(\w+)', text)
    if m and m.group(1) in TABLES: files[m.group(1)].append(('5 comment', text))
os.makedirs(out, exist_ok=True)
for t in TABLES:
    parts = sorted(files[t], key=lambda x: x[0])
    with open(f'{out}/{t}.sql', 'w', encoding='utf8') as f:
        f.write(f'-- AUTO-EXTRACTED from the cluster dump by tools/extract_deployed.py. Do not edit.\n-- table: {t}\n\n')
        for k, text in parts:
            f.write(f'-- [{k[2:]}]\n{text}\n\n')
    print(t, {k[2:9]: sum(1 for x in parts if x[0]==k) for k in sorted({p[0] for p in parts})})
