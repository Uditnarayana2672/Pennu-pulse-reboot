"""Writes comp.html, the LLD 23 §6.5 cards comp (approved by Udit, 28 Nov 2026). All figures are invented sample data."""
import pathlib

THEMES = {
    'midnight': '--bg:#0E0E10;--surf:#17181A;--ink:#F2F2F3;--muted:#8E9099;--dim:#6E7076;--line:rgba(255,255,255,.09);--divider:rgba(255,255,255,.06);--track:rgba(255,255,255,.07);--bad:#E5604F;--warn:#E8A53A;--neg:#e66767;--grid:#2c2c2a;--soft:#26272D;--onSoft:#F2F2F3;--d1:#b7d3f6;--d3:#86b6ef;--d6:#3987e5;--d9:#6E7076;--s0:#3987e5;--s1:#d95926;--s2:#199e70;--s3:#6E7076',
    'lilac': '--bg:#FBF8EE;--surf:#FFFFFF;--ink:#121212;--muted:#5E5A52;--dim:#8D887D;--line:rgba(18,18,18,.10);--divider:rgba(18,18,18,.07);--track:rgba(18,18,18,.07);--bad:#C2412D;--warn:#9A6B00;--neg:#C2412D;--grid:#E7E1D3;--soft:#E7D6FB;--onSoft:#2A1B47;--s0:#1D3FD6;--s1:#8E62D4;--s2:#1F7A4C;--s3:#8D887D',
}

def chart(actual, ahead, limit, h, labels, changed=None):
    w, n = 212, 29
    top = max([limit] + ahead + (changed or [])) * 1.08
    def pts(vals, start): return ' '.join(f'{(start+i)*w/n:.1f},{h-v/top*h:.1f}' for i, v in enumerate(vals))
    y = h - limit / top * h
    s = f'<svg viewBox="0 0 {w} {h}" width="{w}" height="{h}">'
    s += f'<line x1="0" y1="{h}" x2="{w}" y2="{h}" stroke="var(--grid)"/>'
    s += f'<line x1="0" y1="{y:.1f}" x2="{w}" y2="{y:.1f}" stroke="var(--neg)" stroke-dasharray="3 4"/>'
    t = (len(actual) - 1) * w / n
    s += f'<line x1="{t:.1f}" y1="0" x2="{t:.1f}" y2="{h}" stroke="var(--dim)" stroke-dasharray="2 3"/>'
    s += f'<polyline fill="none" stroke="var(--s0)" stroke-width="2" points="{pts(actual,0)}"/>'
    s += f'<polyline fill="none" stroke="var(--s0)" stroke-width="2" stroke-dasharray="5 4" points="{pts(ahead,len(actual)-1)}"/>'
    if changed:
        s += f'<polyline fill="none" stroke="var(--s1)" stroke-width="2" stroke-dasharray="5 4" points="{pts(changed,len(actual)-1)}"/>'
    s += '</svg>'
    lab, used = '', []
    for value, text, colour in sorted(labels, key=lambda l: -l[0]):
        at = h - value / top * h - 7
        if used: at = max(at, used[-1] + 14)
        used.append(at)
        lab += f'<span style="top:{at:.0f}px;color:{colour}">{text}</span>'
    return f'<div class="plot">{s}<div class="ends" style="height:{h}px">{lab}</div></div>'

def run(total, days, bumps=()):
    out, acc = [], 0
    for d in range(days):
        acc += total / days * (2.4 if d in bumps else 1)
        out.append(acc)
    return [v * total / acc for v in out]

def line(a, b, days=10): return [a + (b - a) * i / (days - 1) for i in range(days)]

def split():
    parts = [('Food', 2100, 'var(--s0)'), ('Shopping', 1300, 'var(--s1)'), ('Habits elsewhere', 540, 'var(--s2)'), ('Everything else', 260, 'var(--s3)')]
    bar = ''.join(f'<i style="flex:{v};background:{c}"></i>' for _, v, c in parts)
    rows = ''.join(f'<div class="row"><b style="background:{c}"></b><span>{n}</span><em>₹{v:,}</em></div>' for n, v, c in parts)
    return f'<div class="card"><h2>Where the ₹4,200 comes from</h2><div class="bar">{bar}</div>{rows}</div>'

def category(name, status, spent, limit, end, over, spent_n, limit_n, end_n, facts, bumps):
    c = chart(run(spent_n, 20, bumps), line(spent_n, end_n), limit_n, 64,
              [(end_n, f'{end} expected', 'var(--s0)'), (limit_n, f'{limit} limit', 'var(--muted)')])
    rows = ''.join(f'<p>{f}</p>' for f in facts)
    return (f'<div class="card"><div class="head"><h2>{name}</h2><span class="pill">{status}</span></div>'
            f'<p class="sub">{spent} spent · {over} over by 30 Nov</p>{c}{rows}</div>')

def calendar():
    on = {2, 4, 6, 10, 12}
    cells = ''.join(f'<small>{d}</small>' for d in 'MTWTFSS')
    cells += '<u></u>' * 6   # 1 Nov 2026 is a Sunday
    for d in range(1, 31):
        kind = 'on' if d in on else ('off' if d <= 20 else 'future')
        cells += f'<u><i class="{kind}"></i></u>'
    return f'<div class="cal">{cells}</div>'

def habit():
    return ('<div class="card"><h2>“namma coffee” payments</h2><p class="sub">Cafe · about ₹35 · 3–4 pm · weekdays</p>'
            '<div class="stats"><div><em>₹175</em><span>so far</span></div><div><em>₹70</em><span>still expected</span></div>'
            '<div><em>₹245</em><span>by 30 Nov</span></div></div>' + calendar() +
            '<p class="sub">● paid &nbsp; ○ no payment logged &nbsp; · still to come</p></div>')

def changes():
    rows = [('Food stays at ₹267 a day', '₹900'), ('“bakery” payments are half as often', '₹50'), ('“namma coffee” payments are half as often', '₹35')]
    body = ''.join(f'<div class="row"><span>If {a}</span><em>save {b}</em></div>' for a, b in rows)
    return ('<div class="card"><h2>What changes would do</h2>' + body +
            '<div class="total"><span>All three: save ₹985</span><em>₹3,215 over instead of ₹4,200</em></div></div>')

def screen():
    overall = chart(run(25200, 20, (16, 17, 18)), line(25200, 34200), 30000, 120,
                    [(34200, '₹34,200 usual', 'var(--s0)'), (33215, '₹33,215 with changes', 'var(--s1)'), (30000, '₹30,000 Plan', 'var(--muted)')],
                    changed=line(25200, 33215))
    return ''.join([
        '<div class="me">Where am I overspending?</div>',
        '<p class="answer">At this pace you’ll finish November at about ₹34,200, ₹4,200 over your ₹30,000 plan. Most of it is Food and Shopping.</p>',
        f'<div class="card"><h2>Where this period is heading</h2>{overall}<p class="axis"><span>1 Nov</span><span>today · 20 Nov</span><span>30 Nov</span></p></div>',
        split(),
        category('Food', 'Over pace', '₹7,100', '₹8,000', '₹10,100', '₹2,100', 7100, 8000, 10100,
                 ['Highest: 18 Nov ₹1,100 · 17 Nov ₹950 · 14 Nov ₹900', '6 days above ₹267 a day'], (13, 16, 17)),
        category('Shopping', 'Over limit', '₹4,300', '₹3,000', '₹4,300', '₹1,300', 4300, 3000, 4300,
                 ['From 2 purchases: 8 Nov ₹2,600 · 15 Nov ₹1,700'], (7, 14)),
        habit(), changes()])

CSS = '''@font-face{font-family:IS;src:url(../assets/InstrumentSans-latin-variable.ttf)}
*{box-sizing:border-box;margin:0;padding:0}body{background:#888;font-family:IS,system-ui,sans-serif;display:flex;gap:24px;align-items:flex-start;padding:0}
.phone{width:390px;background:var(--bg);color:var(--ink);padding:14px;display:flex;flex-direction:column;gap:12px}
.me{align-self:flex-end;background:var(--soft);color:var(--onSoft);padding:9px 13px;border-radius:16px 16px 4px 16px;font-size:13.5px}
.answer{font-size:13.5px;line-height:1.55}
.card{background:var(--surf);border:.5px solid var(--line);border-radius:14px;padding:14px;display:flex;flex-direction:column;gap:9px}
h2{font-size:13.5px;font-weight:500}.head{display:flex;justify-content:space-between;align-items:center}
.pill{font-size:9.5px;letter-spacing:.09em;text-transform:uppercase;color:var(--bad);border:.5px solid var(--bad);border-radius:99px;padding:2px 8px}
p{font-size:11.5px;color:var(--muted);line-height:1.45}.sub{font-size:10.5px}
.plot{display:flex;gap:6px}.ends{position:relative;flex:1}.ends span{position:absolute;left:0;font-size:10.5px;white-space:nowrap}
.axis{display:flex;justify-content:space-between;width:212px;font-size:9.5px;color:var(--dim)}
.bar{display:flex;height:10px;border-radius:99px;overflow:hidden;gap:2px}
.row{display:flex;gap:8px;align-items:center;font-size:12px}.row b{width:8px;height:8px;border-radius:2px;flex:none}.row span{flex:1}.row em{font-style:normal;color:var(--muted);white-space:nowrap}
.stats{display:flex}.stats div{flex:1;display:flex;flex-direction:column}.stats em{font-style:normal;font-size:16px;font-weight:500}.stats span{font-size:10.5px;color:var(--muted)}
.cal{display:grid;grid-template-columns:repeat(7,22px);gap:4px 6px;justify-items:center}.cal small{font-size:9.5px;color:var(--dim)}
.cal u{height:14px;display:flex;align-items:center;text-decoration:none}.cal i{width:10px;height:10px;border-radius:50%;display:block}
.cal i.on{background:var(--s0)}.cal i.off{border:1px solid var(--dim)}.cal i.future{width:3px;height:3px;background:var(--dim)}
.total{border-top:.5px solid var(--divider);padding-top:9px;display:flex;flex-direction:column;gap:2px;font-size:12px;font-weight:500}.total em{font-style:normal;font-weight:400;color:var(--muted)}
'''

here = pathlib.Path(__file__).parent
phones = ''.join(f'<div class="phone" id="{k}" style="{v}">{screen()}</div>' for k, v in THEMES.items())
(here / 'comp.html').write_text(f'<!doctype html><meta charset="utf-8"><title>LLD 23 §6.5 cards</title><style>{CSS}</style>{phones}')
