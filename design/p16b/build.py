#!/usr/bin/env python3
"""P16b Phase 0 layout proposal (Lilac). Writes comp.html; render.mjs turns each row into a PNG. All data is made up."""
from pathlib import Path

CSS = """
@font-face{font-family:IS;src:url(../../android/core/ui/src/main/res/font/instrument_sans.ttf)}
*{box-sizing:border-box;margin:0;padding:0}
body{background:#8a8a8a;font-family:IS,system-ui,sans-serif;color:#121212}
.row{display:inline-flex;gap:24px;padding:16px;background:#8a8a8a;align-items:flex-start}
figure{width:390px}figcaption{color:#fff;font-size:13px;font-weight:600;margin-bottom:8px;min-height:34px}
.phone{width:390px;height:720px;background:#FBF8EE;position:relative;overflow:hidden;display:flex;flex-direction:column}
.bar{display:flex;align-items:center;gap:2px;padding:6px 6px 6px 4px;background:#fff;border-bottom:.5px solid rgba(18,18,18,.10)}
.ib{width:48px;height:48px;display:flex;align-items:center;justify-content:center;flex:none}
.t{flex:1;min-width:0;font-size:17px;font-weight:500;white-space:nowrap;overflow:hidden;text-overflow:ellipsis}
.route{font-size:11px;color:#5E5A52;border:.5px solid rgba(18,18,18,.10);border-radius:99px;padding:5px 9px;white-space:nowrap;flex:none}
.route::before{content:"";display:inline-block;width:7px;height:7px;border-radius:50%;background:#1F7A4C;margin-right:5px}
.body{flex:1;padding:14px;display:flex;flex-direction:column;gap:12px;overflow:hidden}
.me{align-self:flex-end;background:#E7D6FB;color:#2A1B47;padding:9px 13px;border-radius:16px 16px 4px 16px;font-size:13.5px;max-width:80%}
.a{font-size:13.5px;line-height:1.55}
.line{font-size:10.5px;color:#8D887D;text-align:center}
.line b{color:#1D3FD6;font-weight:500}
.comp{padding:10px 12px 8px;border-top:.5px solid rgba(18,18,18,.10);display:flex;gap:8px;align-items:center}
.inp{flex:1;background:#fff;border:.5px solid rgba(18,18,18,.10);border-radius:11px;padding:13px;color:#8D887D;font-size:13.5px}
.send{width:44px;height:44px;border-radius:50%;background:#F3EEE2;display:flex;align-items:center;justify-content:center}
.foot{font-size:9.5px;color:#8D887D;text-align:center;padding:0 8px 10px}
.empty{flex:1;display:flex;align-items:center;justify-content:center;color:#8D887D;font-size:12.5px;text-align:center}
.group{background:#fff;border:.5px solid rgba(18,18,18,.10);border-radius:13px}
.item{padding:11px 13px;display:flex;gap:10px;align-items:center;min-height:52px}
.item+.item{border-top:.5px solid rgba(18,18,18,.07)}
.grow{flex:1;min-width:0}
.h{display:flex;justify-content:space-between;gap:8px;font-size:12.5px}
.h span:first-child{white-space:nowrap;overflow:hidden;text-overflow:ellipsis}
.d{font-size:10.5px;color:#8D887D;flex:none}
.s{font-size:11px;color:#5E5A52;margin-top:3px;white-space:nowrap;overflow:hidden;text-overflow:ellipsis}
.sec{font-size:10px;font-weight:500;letter-spacing:.09em;text-transform:uppercase;color:#8D887D;margin-bottom:-5px}
.x{color:#5E5A52;font-size:17px;width:28px;text-align:center}
.scrim{position:absolute;inset:0;background:rgba(18,18,18,.28)}
.dlg{position:absolute;top:96px;left:20px;right:20px;background:#fff;border-radius:18px;padding:16px;display:flex;flex-direction:column;gap:10px;box-shadow:0 2px 18px rgba(18,18,18,.18)}
.dt{display:flex;justify-content:space-between;font-size:16px;font-weight:500}
.pick{border:.5px solid rgba(18,18,18,.10);border-radius:11px;padding:13px;font-size:13px}
.field{border:1px solid #1D3FD6;border-radius:11px;padding:12px;font-size:13.5px}
.btn{border-radius:11px;padding:12px;text-align:center;font-size:13px;font-weight:500}
.pri{background:#1D3FD6;color:#fff}.quiet{background:#F3EEE2}.two{display:flex;gap:8px}.two>*{flex:1}
.card{background:#fff;border:.5px solid rgba(18,18,18,.10);border-radius:14px;padding:13px;display:flex;flex-direction:column;gap:9px;font-size:13px}
.old{background:#fff;border:.5px dashed rgba(18,18,18,.18);border-radius:14px;padding:11px 13px;font-size:11.5px;color:#8D887D}
.old strong{display:block;color:#5E5A52;font-weight:500;margin-bottom:3px}
"""

def icon(kind):
    paths = {
        "back": '<path d="M15 6l-6 6 6 6"/>',
        "plus": '<path d="M12 5v14M5 12h14"/>',
        "history": '<path d="M12 8v4l3 2"/><path d="M3.5 11a8.5 8.5 0 1 1 2.2 6.5"/><path d="M3 21v-4h4"/>',
        "send": '<path d="M21 3L10 14M21 3l-7 18-4-7-7-4z"/>',
    }
    return f'<svg width="20" height="20" viewBox="0 0 24 24" fill="none" stroke="#121212" stroke-width="1.7" stroke-linecap="round" stroke-linejoin="round">{paths[kind]}</svg>'

def chat_bar(title):
    return (f'<div class="bar"><div class="ib">{icon("back")}</div><div class="t">{title}</div><span class="route">On this phone</span>'
            f'<div class="ib">{icon("history")}</div><div class="ib">{icon("plus")}</div></div>')

def page_bar(title):
    return f'<div class="bar"><div class="ib">{icon("back")}</div><div class="t">{title}</div></div>'

def composer():
    return (f'<div class="comp"><div class="inp">Ask about your money</div><div class="send">{icon("send")}</div></div>'
            '<div class="foot">Chats stay on this phone for 2 months, then delete themselves. Not in Drive backup.</div>')

def phone(caption, inner):
    return f'<figure><figcaption>{caption}</figcaption><div class="phone">{inner}</div></figure>'

def hist_row(title, date, preview):
    return f'<div class="item"><div class="grow"><div class="h"><span>{title}</span><span class="d">{date}</span></div><div class="s">{preview}</div></div></div>'

history = (page_bar("Chat history") + '<div class="body"><div class="group">'
    + hist_row("Food and December budget", "Today", "Food is at 112% of its limit, mostly weekend orders.")
    + hist_row("Dec plan", "Yesterday", "Saved. Travel and Food limits are set for December.")
    + hist_row("Logged 3 entries · 24 Nov", "24 Nov", "3 entries ready to check.")
    + hist_row("Bike fund", "18 Nov", "You are on track if you keep this month's pace.")
    + '</div></div>')

def memory_row(text, sub=None):
    s = f'<div class="s">{sub}</div>' if sub else ""
    return f'<div class="item"><div class="grow"><div class="h"><span>{text}</span></div>{s}</div><div class="x">×</div></div>'

def section(name, *rows):
    return f'<div class="sec">{name}</div><div class="group">{"".join(rows)}</div>'

memory = (page_bar("Things Penny knows about you") + '<div class="body">'
    + section("People", memory_row("Ravi: friend, splits dinners", "You said this · 24 Nov"))
    + section("What your words mean", memory_row("“Kapda” means clothes", "You said this · 20 Nov"))
    + section("Preferences and routines", memory_row("Prefers short answers", "You said this · 20 Nov"), memory_row("Rent is paid on the 1st", "You said this · 18 Nov"))
    + section("Goals", memory_row("Bike by March · ₹90,000", "Kept by you · 18 Nov"))
    + section("Words from your edits", memory_row("rapido", "→ Travel"))
    + '<div class="btn quiet">Forget all</div></div>')

row1 = [
    phone("A · Header: chat title (tap = rename), new history icon. + is the existing New chat",
          chat_bar("Food and December bu…") + '<div class="body"><div class="me">why is food so high?</div><div class="a">Food is at 112% of its limit. Weekend orders are most of it.</div></div>' + composer()),
    phone("B · New chat (+, cold start, 30 min away). Not saved until you send",
          chat_bar("Ask Penny") + '<div class="body"><div class="empty">Ask about your money, or type what you spent.</div></div>' + composer()),
    phone("C · Chat history (history icon). Tap = resume, long-press = D", history + ""),
]
row2 = [
    phone("D · Long-press in history",
          history + '<div class="scrim"></div><div class="dlg"><div class="dt"><span>Food and December budget</span><span class="x">×</span></div><div class="pick">Rename</div><div class="pick">Delete</div></div>'),
    phone("E · Rename (from D, or by tapping the header title). Delete uses the existing confirm dialog",
          history + '<div class="scrim"></div><div class="dlg"><div class="dt"><span>Rename chat</span><span class="x">×</span></div><div class="field">Food and December budget</div><div class="btn pri">Save</div></div>'),
    phone("F · Resumed chat: old ask is a plain expired line, then the numbers line",
          chat_bar("Dec plan") + '<div class="body"><div class="me">set my budget for December</div><div class="a">I can base it on recent spending.</div>'
          '<div class="old"><strong>Which months should I base it on?</strong>Expired. Ask again if you still need it.</div>'
          '<div class="line">Numbers updated to today</div></div>' + composer()),
]
row3 = [
    phone("G · Settings → Penny AI → Things Penny knows about you (replaces “Things Penny has learned”)", memory),
    phone("H · Next session: one-time line. “See” opens G",
          chat_bar("Ask Penny") + '<div class="body"><div class="line">Penny remembered 2 things · <b>See</b></div><div class="empty">Ask about your money, or type what you spent.</div></div>' + composer()),
    phone("I · A goal asks once, at the next session start",
          chat_bar("Ask Penny") + '<div class="body"><div class="card">Keep this goal? Bike by March, ₹90,000.<div class="two"><div class="btn quiet">No</div><div class="btn pri">Keep</div></div></div><div class="empty">Ask about your money, or type what you spent.</div></div>' + composer()),
]

html = f'<!doctype html><meta charset="utf-8"><title>P16b layout proposal</title><style>{CSS}</style>' + "".join(
    f'<div><div class="row" id="row{i}">{"".join(r)}</div></div>' for i, r in enumerate([row1, row2, row3], 1))
Path(__file__).with_name("comp.html").write_text(html, encoding="utf-8")
