#!/usr/bin/env python3
"""Generate the Room port of the deployed Postgres schema (architecture.md Part F').

Reads docs/migrations/deployed/<table>.sql (made by tools/extract_deployed.py) and writes:
  android/core/database/src/main/kotlin/.../entity/Entities.kt   Room entities (columns, FKs, indices as Room expects them)
  android/core/database/src/main/kotlin/.../schema/PortedSchema.kt raw SQLite DDL incl. CHECK constraints and partial indexes
  android/core/database/src/main/assets/penny_seed.sql            seed rows (COPY data) as INSERT statements
Never hand-edit the outputs; fix the generator or the extracted SQL.
"""
import re, sys, os, json

ROOT = sys.argv[1]
SRC = f'{ROOT}/docs/migrations/deployed'
KT = f'{ROOT}/android/core/database/src/main/kotlin/app/pennypulse/core/database'
ASSETS = f'{ROOT}/android/core/database/src/main/assets'
PHASE1 = ['profile', 'category_template', 'category', 'account', 'balance_anchor', 'budget_period', 'budget_limit', 'txn',
          'habit_log', 'streak', 'icon_pack', 'icon_asset', 'colour_swatch', 'currency', 'analysis_block']
PHASE2 = ['notification_ledger', 'recurring', 'merchant_rule']
TABLES = PHASE1 + PHASE2
SEED = ['currency', 'colour_swatch', 'icon_pack', 'icon_asset', 'category_template', 'analysis_block']
# Columns dropped on purpose, each with its reason recorded in docs/migrations/PORT_NOTES.md
DROP_COLUMNS = {('icon_asset', 'keywords')}  # text[] -> child table icon_asset_keyword (F'3)
# CHECK bodies replaced on purpose, each with its reason recorded in docs/migrations/PORT_NOTES.md
CHECK_OVERRIDES = {
    # 31 = "last day of every month" (Room v2, MIGRATION_1_2)
    ('profile', 'profile_month_start_day_check'): '((month_start_day >= 1) AND (month_start_day <= 28)) OR (month_start_day = 31)',
}


def camel(s):
    p = s.split('_'); return p[0] + ''.join(x.capitalize() for x in p[1:])


def pascal(s):
    return ''.join(x.capitalize() for x in s.split('_'))


def split_top(s):
    out, depth, cur, q = [], 0, '', False
    for ch in s:
        if ch == "'": q = not q
        if not q:
            if ch == '(': depth += 1
            elif ch == ')': depth -= 1
            elif ch == ',' and depth == 0:
                out.append(cur.strip()); cur = ''; continue
        cur += ch
    if cur.strip(): out.append(cur.strip())
    return out


class Col:
    def __init__(s, name, pgtype, notnull, default, generated):
        s.name, s.pgtype, s.notnull, s.default, s.generated = name, pgtype, notnull, default, generated
        t = pgtype.lower()
        s.is_bool = t == 'boolean'
        if t in ('smallint', 'integer', 'bigint', 'boolean'): s.sql = 'INTEGER'
        else: s.sql = 'TEXT'
        s.kt = {'boolean': 'Boolean', 'bigint': 'Long', 'smallint': 'Int', 'integer': 'Int'}.get(t, 'String')
        m = re.match(r'character\((\d+)\)', t); s.char_len = int(m.group(1)) if m else None


def parse_table(t):
    txt = open(f'{SRC}/{t}.sql', encoding='utf8').read()
    m = re.search(r'CREATE TABLE public\.%s \((.*?)\n\);' % t, txt, re.S)
    body = m.group(1)
    cols, checks = [], []
    for item in split_top(body):
        item = ' '.join(item.split())
        if item.startswith('CONSTRAINT'):
            cm = re.match(r'CONSTRAINT (\w+) CHECK \((.*)\)$', item)
            checks.append((cm.group(1), CHECK_OVERRIDES.get((t, cm.group(1)), cm.group(2))))
            continue
        cm = re.match(r'(\w+) (.+)$', item)
        name, rest = cm.group(1), cm.group(2)
        generated = None
        gm = re.search(r' GENERATED ALWAYS AS \((.*)\) STORED', rest)
        if gm:
            generated = gm.group(1); rest = rest.replace(gm.group(0), '')
        notnull = ' NOT NULL' in rest
        rest = rest.replace(' NOT NULL', '')
        dm = re.search(r' DEFAULT (.+)$', rest)
        default = dm.group(1) if dm else None
        if dm: rest = rest[:dm.start()]
        cols.append(Col(name, rest.strip(), notnull, default, generated))
    pk, uniques, fks, indexes = None, [], [], []
    for cm in re.finditer(r'ALTER TABLE ONLY public\.%s\s+ADD CONSTRAINT (\w+) (.*?);' % t, txt, re.S):
        name, c = cm.group(1), ' '.join(cm.group(2).split())
        if c.startswith('PRIMARY KEY'):
            pk = [x.strip() for x in re.search(r'\((.*?)\)', c).group(1).split(',')]
        elif c.startswith('UNIQUE'):
            uniques.append((name, [x.strip() for x in re.search(r'\((.*?)\)', c).group(1).split(',')]))
        elif c.startswith('FOREIGN KEY'):
            fm = re.match(r'FOREIGN KEY \((.*?)\) REFERENCES (\S+?)\((.*?)\)(.*)$', c)
            ref = fm.group(2)
            if not ref.startswith('public.') or ref.split('.')[1] not in TABLES:
                continue  # auth.users, household and Phase 3+ tables: dropped (F'4)
            tail = fm.group(4)
            od = re.search(r'ON DELETE (CASCADE|SET NULL|RESTRICT|NO ACTION)', tail)
            fks.append(dict(name=name, cols=[x.strip() for x in fm.group(1).split(',')], ref=ref.split('.')[1],
                            refcols=[x.strip() for x in fm.group(3).split(',')], on_delete=od.group(1) if od else 'NO ACTION',
                            deferred='DEFERRABLE INITIALLY DEFERRED' in tail))
        # EXCLUDE (period_no_overlap) has no SQLite equivalent: PeriodPlanner asserts it (C-09)
    for im in re.finditer(r'CREATE (UNIQUE )?INDEX (\w+) ON public\.%s USING (\w+) \(([^;]*?)\)( WHERE ([^;]*))?;' % t, txt):
        unique, name, method, ixcols, where = bool(im.group(1)), im.group(2), im.group(3), im.group(4), im.group(6)
        if method != 'btree': continue  # gin/trigram: no SQLite equivalent (search uses LIKE / FTS later)
        parts = []
        for c in split_top(ixcols):
            c = c.strip(); desc = c.endswith(' DESC'); c = re.sub(r' (DESC|ASC)$', '', c)
            parts.append((c, 'DESC' if desc else 'ASC'))
        indexes.append(dict(name=name, unique=unique, cols=parts, where=where))
    return dict(name=t, cols=cols, checks=checks, pk=pk, uniques=uniques, fks=fks, indexes=indexes)


def tr_expr(e, boolcols, bare_bool=False):
    e = e.strip()
    # regex check (colour_swatch.hex) -> GLOB
    e = re.sub(r"\((\w+) ~ '\^#\[0-9A-Fa-f\]\{6\}\$'::text\)",
               r"(length(\1) = 7 AND \1 GLOB '#[0-9A-Fa-f][0-9A-Fa-f][0-9A-Fa-f][0-9A-Fa-f][0-9A-Fa-f][0-9A-Fa-f]')", e)
    e = re.sub(r"\(date_trunc\('week'::text, \((\w+)\)::timestamp without time zone\)\)::date", r"date(\1, '-6 days', 'weekday 1')", e)
    def anyarr(m):
        items = re.findall(r"'([^']*)'::text", m.group(2))
        return f"{m.group(1)} IN ({', '.join(repr(i).replace(chr(34), chr(39)) for i in items)})"
    e = re.sub(r"\((\w+) = ANY \(ARRAY\[(.*?)\]\)\)", lambda m: '(' + anyarr(m) + ')', e)
    e = re.sub(r"::(text|bpchar|jsonb|date|character varying)", '', e)
    e = re.sub(r"= true\b", '= 1', e); e = re.sub(r"= false\b", '= 0', e)
    e = re.sub(r"\bUSING \w+\b", '', e)
    if bare_bool:
        for b in boolcols:
            e = re.sub(r"(?<![\w.])%s(?![\w])(?!\s*(=|<>|!=|IS\b))" % b, f"{b} = 1", e)
    return e


def tr_default(c):
    d = c.default
    if d is None or d.startswith('now()') or d.startswith('gen_random'): return None
    d = re.sub(r"::(text|bpchar|jsonb|date)", '', d)
    if d == 'true': return '1'
    if d == 'false': return '0'
    return d


def kt_default(c):
    if c.notnull and c.default is not None:
        d = tr_default(c)
        if d is None: return None
        if c.kt == 'Boolean': return 'true' if d == '1' else 'false'
        if c.kt in ('Int', 'Long'): return d + ('L' if c.kt == 'Long' else '')
        if d.startswith("'"): return '"' + d.strip("'") + '"'
        return '"' + d + '"'  # numeric stored as TEXT -> String
    if not c.notnull: return 'null'
    return None


def table_ddl(tb):
    t = tb['name']; boolcols = [c.name for c in tb['cols'] if c.is_bool]
    lines, extra_checks = [], []
    for c in tb['cols']:
        if (t, c.name) in DROP_COLUMNS: continue
        d = tr_default(c); nn = c.notnull
        if c.generated:
            # SQLite < 3.31 (Android 8-10) has no generated columns: a plain column kept consistent by a CHECK
            nn = True; d = d or '0' if c.sql == 'INTEGER' else d
            extra_checks.append((f'{t}_{c.name}_consistent', f'{c.name} = ({tr_expr(c.generated, boolcols)})'))
        line = f'{c.name} {c.sql}' + (' NOT NULL' if nn else '') + (f' DEFAULT {d}' if d is not None else '')
        lines.append(line)
        if c.char_len: extra_checks.append((f'{t}_{c.name}_len', f'{c.name} IS NULL OR length({c.name}) = {c.char_len}'))
    if tb['pk']: lines.append(f"PRIMARY KEY ({', '.join(tb['pk'])})")
    for n, cols in tb['uniques']: lines.append(f"CONSTRAINT {n} UNIQUE ({', '.join(cols)})")
    for fk in tb['fks']:
        lines.append(f"FOREIGN KEY ({', '.join(fk['cols'])}) REFERENCES {fk['ref']}({', '.join(fk['refcols'])})"
                     + (f" ON DELETE {fk['on_delete']}" if fk['on_delete'] != 'NO ACTION' else '')
                     + (' DEFERRABLE INITIALLY DEFERRED' if fk['deferred'] else ''))
    for n, e in tb['checks'] + extra_checks:
        lines.append(f'CONSTRAINT {n} CHECK ({tr_expr(e, boolcols)})')
    return f'CREATE TABLE {t} (\n    ' + ',\n    '.join(lines) + '\n)'


def index_ddl(tb, ix):
    boolcols = [c.name for c in tb['cols'] if c.is_bool]
    cols = ', '.join(c + (' DESC' if o == 'DESC' else '') for c, o in ix['cols'])
    w = f" WHERE {tr_expr(ix['where'], boolcols, bare_bool=True)}" if ix['where'] else ''
    return f"CREATE {'UNIQUE ' if ix['unique'] else ''}INDEX {ix['name']} ON {tb['name']} ({cols}){w}"


def entity_kt(tb):
    t = tb['name']; cn = pascal(t) + 'Entity'
    ann_fks = []
    for fk in tb['fks']:
        od = {'CASCADE': 'CASCADE', 'SET NULL': 'SET_NULL', 'RESTRICT': 'RESTRICT', 'NO ACTION': 'NO_ACTION'}[fk['on_delete']]
        ann_fks.append(f'        ForeignKey(entity = {pascal(fk["ref"])}Entity::class, parentColumns = {json.dumps(fk["refcols"])}, '
                       f'childColumns = {json.dumps(fk["cols"])}, onDelete = ForeignKey.{od}' + (', deferred = true' if fk['deferred'] else '') + ')')
    ann_ix = []
    for ix in tb['indexes']:
        vals = json.dumps([c for c, _ in ix['cols']])
        orders = ', '.join('Index.Order.' + o for _, o in ix['cols'])
        ann_ix.append(f'        Index(name = "{ix["name"]}", value = {vals}, orders = [{orders}]' + (', unique = true' if ix['unique'] else '') + ')')
    pk = tb['pk']
    head = f'@Entity(\n    tableName = "{t}",\n'
    if len(pk) > 1: head += f'    primaryKeys = {json.dumps(pk)},\n'
    if ann_fks: head += '    foreignKeys = [\n' + ',\n'.join(ann_fks) + ',\n    ],\n'
    if ann_ix: head += '    indices = [\n' + ',\n'.join(ann_ix) + ',\n    ],\n'
    head += ')'
    fields = []
    for c in tb['cols']:
        if (t, c.name) in DROP_COLUMNS: continue
        ann = []
        if len(pk) == 1 and pk[0] == c.name: ann.append('@PrimaryKey')
        if camel(c.name) != c.name: ann.append(f'@ColumnInfo(name = "{c.name}")')
        else: ann.append(f'@ColumnInfo(name = "{c.name}")')
        notnull = c.notnull or c.generated is not None
        ktype = c.kt + ('' if notnull else '?')
        d = kt_default(c) if not c.generated else 'false'
        if c.generated and c.kt != 'Boolean': d = None
        fields.append(f"    {' '.join(ann)} val {camel(c.name)}: {ktype}" + (f' = {d}' if d is not None else ''))
    return head + f'\ndata class {cn}(\n' + ',\n'.join(fields) + ',\n)\n'


def parse_copy(t):
    txt = open(f'{SRC}/{t}.sql', encoding='utf8').read()
    m = re.search(r'COPY public\.%s \((.*?)\) FROM stdin;\n(.*?)\n\\\.' % t, txt, re.S)
    cols = [c.strip() for c in m.group(1).split(',')]
    rows = []
    for line in m.group(2).split('\n'):
        vals = line.split('\t')
        assert len(vals) == len(cols), (t, line)
        rows.append(dict(zip(cols, vals)))
    return cols, rows


def pg_unescape(v):
    return re.sub(r'\\(.)', lambda m: {'t': '\t', 'n': '\n', 'r': '\r', '\\': '\\'}.get(m.group(1), m.group(1)), v)


def sql_val(v, col):
    if v == '\\N': return 'NULL'
    if col.is_bool: return '1' if v == 't' else '0'
    if col.sql == 'INTEGER': return v
    v = pg_unescape(v)
    m = re.match(r'(\d{4}-\d\d-\d\d) (\d\d:\d\d:\d\d)(\.\d+)?\+00$', v)
    if m and col.pgtype.startswith('timestamp'): v = f'{m.group(1)}T{m.group(2)}Z'
    return "'" + v.replace("'", "''") + "'"


def main():
    tbs = {t: parse_table(t) for t in TABLES}
    os.makedirs(f'{KT}/entity', exist_ok=True); os.makedirs(f'{KT}/schema', exist_ok=True); os.makedirs(ASSETS, exist_ok=True)
    # --- entities
    ents = ['// GENERATED by tools/gen_room.py from docs/migrations/deployed/*.sql — do not edit.',
            'package app.pennypulse.core.database.entity', '',
            'import androidx.room.ColumnInfo', 'import androidx.room.Entity', 'import androidx.room.ForeignKey',
            'import androidx.room.Index', 'import androidx.room.PrimaryKey', '']
    for t in TABLES: ents.append(entity_kt(tbs[t]))
    ents.append('''/** Child of icon_asset: the deployed text[] `keywords` column as rows so search can use an index (F'3). */
@Entity(
    tableName = "icon_asset_keyword",
    primaryKeys = ["token", "keyword"],
    foreignKeys = [
        ForeignKey(entity = IconAssetEntity::class, parentColumns = ["token"], childColumns = ["token"], onDelete = ForeignKey.CASCADE),
    ],
    indices = [Index(name = "icon_asset_keyword_keyword", value = ["keyword"], orders = [Index.Order.ASC])],
)
data class IconAssetKeywordEntity(
    @ColumnInfo(name = "token") val token: String,
    @ColumnInfo(name = "keyword") val keyword: String,
)
''')
    open(f'{KT}/entity/Entities.kt', 'w').write('\n'.join(ents))
    # --- raw ddl (FK parents first is not required by SQLite, but keep a stable, readable order)
    ddl = [table_ddl(tbs[t]) for t in TABLES]
    ddl.append('CREATE TABLE icon_asset_keyword (\n    token TEXT NOT NULL,\n    keyword TEXT NOT NULL,\n    PRIMARY KEY (token, keyword),\n'
               '    FOREIGN KEY (token) REFERENCES icon_asset(token) ON DELETE CASCADE\n)')
    idx = [index_ddl(tbs[t], ix) for t in TABLES for ix in tbs[t]['indexes']]
    idx.append('CREATE INDEX icon_asset_keyword_keyword ON icon_asset_keyword (keyword)')
    names = TABLES + ['icon_asset_keyword']
    def q(s): return '"""' + s + '"""'
    out = ['// GENERATED by tools/gen_room.py from docs/migrations/deployed/*.sql — do not edit.',
           'package app.pennypulse.core.database.schema', '',
           '/** Raw SQLite DDL of the ported schema, including the CHECK constraints Room cannot generate (F\'2). */',
           'object PortedSchema {', '    val tableNames: List<String> = listOf(' + ', '.join(f'"{n}"' for n in names) + ')', '',
           '    val createTables: List<String> = listOf(']
    out += [f'        {q(s)}.trimIndent(),' for s in ddl]
    out += ['    )', '', '    val createIndexes: List<String> = listOf(']
    out += [f'        "{s}",' for s in idx]
    out += ['    )', '}', '']
    open(f'{KT}/schema/PortedSchema.kt', 'w').write('\n'.join(out))
    # --- seed
    lines = ['-- GENERATED by tools/gen_room.py from the COPY blocks of the deployed dump. One statement per line.']
    counts = {}
    for t in SEED:
        cols, rows = parse_copy(t); counts[t] = len(rows)
        colmap = {c.name: c for c in tbs[t]['cols']}
        outcols = [c for c in cols if (t, c) not in DROP_COLUMNS]
        for r in rows:
            vals = ', '.join(sql_val(r[c], colmap[c]) for c in outcols)
            lines.append(f"INSERT INTO {t} ({', '.join(outcols)}) VALUES ({vals});")
            if t == 'icon_asset':
                kws = r['keywords'].strip('{}')
                for kw in [k.strip().strip('"') for k in kws.split(',') if k.strip()]:
                    lines.append(f"INSERT INTO icon_asset_keyword (token, keyword) VALUES ('{r['token']}', '{kw}');")
    open(f'{ASSETS}/penny_seed.sql', 'w', encoding='utf8').write('\n'.join(lines) + '\n')
    print('seed rows', counts)
    print('entities', len(TABLES) + 1, 'indexes', len(idx))


main()
