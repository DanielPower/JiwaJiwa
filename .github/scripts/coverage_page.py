"""The vocabulary coverage chart (#1046): adds this run's counts to the history and writes the page.

    python3 .github/scripts/coverage_page.py HISTORY ROW COMMIT DATE PAGE

ROW is what `./gradlew -PcoreOnly=true :core:coverage` writes (core/build/reports/coverage/coverage.csv):
a header and one row of counts. This appends it to HISTORY (history.csv, made if missing) with the date
and commit in front and `live` under `measured` (tools/coverage/backfill_history.py wrote the `backfilled`
rows from before the chart, #1143), then writes PAGE (index.html) from the whole history: the latest numbers and how they
moved. Stdlib only, and the page is self-contained (inline SVG, no scripts), so it opens from anywhere.
"""

import csv
import html
import sys

SPLITS = [
    ("foundation", "Foundation"),
    ("core", "Core"),
    ("library", "Library"),
    ("main", "Foundation + core"),
    ("all", "All stories"),
]
LEVELS = [5, 4, 3, 2, 1]
# Why the backfilled history goes no further back, as tools/coverage/backfill_history.py found (#1143).
STOPS = "before that there is no stories.json, the list of stories the reader starts from"
# The two lines each trend chart draws: the main line a learner reads, and every story.
TREND = [("main", "Foundation + core", "s1"), ("all", "All stories", "s2")]


def append(history, row_file, commit, date):
    """Adds the row to the history and returns every row, oldest first. A run again on a commit
    already there (by hand) replaces its row, so no commit has two points."""
    with open(row_file, newline="") as f:
        row = next(csv.DictReader(f))
    row = {"date": date, "commit": commit, **row, "measured": "live"}
    try:
        with open(history, newline="") as f:
            reader = csv.DictReader(f)
            header = list(reader.fieldnames or [])
            rows = list(reader)
    except FileNotFoundError:
        header, rows = [], []
    # Rows from before the column were all live.
    for r in rows:
        r["measured"] = r.get("measured") or "live"
    again = any(r.get("commit") == commit for r in rows)
    rows = [row if r.get("commit") == commit else r for r in rows] + ([] if again else [row])
    if header and not again and all(k in header for k in row):
        # The usual case: only a line is added.
        with open(history, "a", newline="") as f:
            csv.DictWriter(f, header, restval="").writerow(row)
    else:
        # A new file, a commit run again, or the tool counts something new (the header grows, older rows leave it blank).
        header = header + [k for k in row if k not in header]
        with open(history, "w", newline="") as f:
            w = csv.DictWriter(f, header, restval="")
            w.writeheader()
            w.writerows(rows)
    return rows


def backfilled(row):
    return row.get("measured") == "backfilled"


def num(row, key):
    v = row.get(key, "")
    return int(v) if v not in ("", None) else None


def nice(v):
    """The smallest of 1, 2 or 5 times a power of ten at least [v], for the y axis's top."""
    step = 1
    while True:
        for m in (1, 2, 5):
            if m * step >= v:
                return m * step
        step *= 10


def pct(met, total):
    return f"{100 * met / total:.0f}%" if total else ""


def cell(met, total):
    """A table cell: the count, its share and a thin bar."""
    if met is None:
        return "<td></td>"
    if not total:
        return f'<td class="n">{met}</td>'
    w = 100 * met / total
    return (f'<td class="n">{met} <span class="pct">{pct(met, total)}</span>'
            f'<span class="bar" aria-hidden="true"><span style="width:{w:.1f}%"></span></span></td>')


def table(row, title, rows, caption):
    head = "".join(f"<th>{html.escape(label)}</th>" for _, label in SPLITS)
    body = []
    for label, measure, total_key in rows:
        total = num(row, total_key) if total_key else None
        cells = "".join(cell(num(row, f"{s}_{measure}"), total) for s, _ in SPLITS)
        body.append(f'<tr><th scope="row">{label}</th>{cells}<td class="n total">{total if total is not None else "—"}</td></tr>')
    return (f'<h2>{title}</h2><p class="cap">{caption}</p><div class="scroll"><table>'
            f'<thead><tr><th></th>{head}<th>Out of</th></tr></thead><tbody>{"".join(body)}</tbody></table></div>')


def trend(rows, label, measure, total_key):
    """A small line chart of one count over the runs, a line for the main line and one for every story."""
    W, H, L, R, T, B = 300, 150, 40, 12, 12, 24
    total = num(rows[-1], total_key) if total_key else None
    series = [(cls, name, [num(r, f"{s}_{measure}") for r in rows]) for s, name, cls in TREND]
    # Scaled to the counts, not the total: N1's 15 of 3,052 would be a flat line on the floor.
    top = nice(max([v for _, _, vs in series for v in vs if v is not None] + [1]) * 1.1)
    n = len(rows)

    def x(i):
        return L + (W - L - R) * (i / (n - 1) if n > 1 else 0.5)

    def y(v):
        return T + (H - T - B) * (1 - v / top)

    parts = [f'<line class="grid" x1="{L}" x2="{W - R}" y1="{y(g):.1f}" y2="{y(g):.1f}"/>'
             f'<text class="tick" x="{L - 6}" y="{y(g) + 4:.1f}" text-anchor="end">{g}</text>'
             for g in (0, top)]
    for i in sorted({0, n - 1}):
        anchor = "start" if i == 0 and n > 1 else ("end" if n > 1 else "middle")
        parts.append(f'<text class="tick" x="{x(i):.1f}" y="{H - 6}" text-anchor="{anchor}">{html.escape(rows[i]["date"][:10])}</text>')
    for cls, name, vs in series:
        pts = [(x(i), y(v), v, rows[i]) for i, v in enumerate(vs) if v is not None]
        # Backfilled points are dashed up to the first live one; live ones are solid.
        old = sum(backfilled(p[3]) for p in pts)
        for kind, run in (("back", pts[:old + 1] if old else []), ("", pts[old:])):
            if len(run) > 1:
                points = " ".join(f"{a:.1f},{b:.1f}" for a, b, _, _ in run)
                parts.append(f'<polyline class="{f"line {cls} {kind}".strip()}" points="{points}"/>')
        # Closer together than the dots are wide, they'd cover the line: only the latest shows until hovered.
        crowded = n > 1 and (W - L - R) / (n - 1) < 10
        for i, (a, b, v, r) in enumerate(pts):
            tip = f'{name}: {v}{f" of {total}" if total else ""} · {r["date"][:10]} · {r["commit"][:7]}'
            if backfilled(r):
                tip += " · backfilled"
            kind = " back" if backfilled(r) else ""
            hide = " hide" if crowded and i < len(pts) - 1 else ""
            parts.append(f'<g class="pt{hide}"><circle class="hit" cx="{a:.1f}" cy="{b:.1f}" r="9"/>'
                         f'<circle class="dot {cls}{kind}" cx="{a:.1f}" cy="{b:.1f}" r="{3 if kind else 4}"/><title>{html.escape(tip)}</title></g>')
    latest = " · ".join(f"{name} {vs[-1]}" for _, name, vs in series if vs[-1] is not None)
    return (f'<figure><figcaption><b>{label}</b> <span class="cap">{latest}{f" of {total}" if total else ""}</span></figcaption>'
            f'<svg viewBox="0 0 {W} {H}" role="img" aria-label="{html.escape(label)} over time: {html.escape(latest)}">{"".join(parts)}</svg></figure>')


def backfill_note(rows):
    """Says which points weren't counted at the time, and how far back they go."""
    live = [r["date"] for r in rows if not backfilled(r)]
    if len(live) == len(rows) or not live:
        return ""

    def when(date):
        return f"{date[:10]} {date[11:16]} UTC"

    return (f'<p class="cap">Points before {when(min(live))} are backfilled: each day\'s stories counted with today\'s reader, '
            f'ignoring fields it doesn\'t know. History starts at {when(min(r["date"] for r in rows))}: {STOPS}.</p>')


def page(rows):
    row = rows[-1]
    words = [(f"N{l}", f"n{l}", f"total_n{l}") for l in LEVELS] + [("Not JLPT", "non_jlpt", None)]
    common = [(f"N{l}", f"common_n{l}", f"total_common_n{l}") for l in LEVELS] + [("Not JLPT", "common_non_jlpt", "total_common_non_jlpt")]
    grammar = [(f"N{l}", f"grammar_n{l}", f"total_grammar_n{l}") for l in LEVELS if num(row, f"total_grammar_n{l}")]
    legend = "".join(f'<span class="key"><i class="{cls}"></i>{name}</span>' for _, name, cls in TREND)
    if any(backfilled(r) for r in rows):
        legend += '<span class="key"><i class="back"></i>Backfilled (dashed)</span>'
    charts = [(f"Words N{l}", f"n{l}", f"total_n{l}") for l in LEVELS] + [("Words not JLPT", "non_jlpt", None)]
    charts += [(f"Common N{l}", f"common_n{l}", f"total_common_n{l}") for l in LEVELS] + [("Common not JLPT", "common_non_jlpt", "total_common_non_jlpt")]
    charts += [(f"Grammar N{l}", f"grammar_n{l}", f"total_grammar_n{l}") for l in LEVELS if num(row, f"total_grammar_n{l}")]
    commit = html.escape(row["commit"])
    return f"""<!doctype html>
<html lang="en"><head><meta charset="utf-8"><meta name="viewport" content="width=device-width, initial-scale=1">
<title>Story coverage</title>
<style>
:root {{ color-scheme: light; --bg:#faf8f3; --ink:#191919; --quiet:#666; --rule:#e2ded4; --s1:#257de0; --s2:#f47230; --bar:#257de0; }}
@media (prefers-color-scheme: dark) {{ :root {{ color-scheme: dark; --bg:#191919; --ink:#efefef; --quiet:#9c9c9c; --rule:#383633; --s1:#338ced; --s2:#e76624; --bar:#338ced; }} }}
body {{ margin:0; background:var(--bg); color:var(--ink); font:15px/1.5 system-ui, sans-serif; }}
main {{ max-width:960px; margin:0 auto; padding:24px 16px 48px; }}
h1 {{ font-size:24px; margin:0 0 4px; }} h2 {{ font-size:18px; margin:32px 0 4px; }}
.cap, .tick, .pct {{ color:var(--quiet); fill:var(--quiet); }} .cap {{ margin:0 0 12px; font-size:14px; }}
a {{ color:var(--s1); }}
.scroll {{ overflow-x:auto; }}
table {{ border-collapse:collapse; width:100%; min-width:620px; font-variant-numeric:tabular-nums; }}
th, td {{ padding:6px 8px; border-bottom:1px solid var(--rule); text-align:left; font-weight:normal; }}
thead th {{ color:var(--quiet); font-size:13px; }} tbody th {{ font-weight:600; }}
.n {{ white-space:nowrap; }} .pct {{ font-size:12px; }} .total {{ color:var(--quiet); }}
.bar {{ display:block; height:4px; margin-top:3px; border-radius:2px; background:var(--rule); }}
.bar span {{ display:block; height:100%; border-radius:2px; background:var(--bar); }}
.grid-charts {{ display:grid; grid-template-columns:repeat(auto-fill, minmax(260px, 1fr)); gap:16px 20px; }}
figure {{ margin:0; }} figcaption {{ font-size:14px; }} svg {{ width:100%; height:auto; display:block; }}
.grid {{ stroke:var(--rule); stroke-width:1; }} .tick {{ font-size:11px; }}
.line {{ fill:none; stroke-width:2; stroke-linejoin:round; }} .line.s1 {{ stroke:var(--s1); }} .line.s2 {{ stroke:var(--s2); }}
.line.back {{ stroke-dasharray:4 3; opacity:.55; }}
.dot {{ stroke:var(--bg); stroke-width:2; }} .dot.s1 {{ fill:var(--s1); }} .dot.s2 {{ fill:var(--s2); }} .dot.back {{ opacity:.55; }}
.hit {{ fill:transparent; }} .pt:hover .dot {{ r:5; opacity:1; }} .pt.hide .dot {{ opacity:0; }} .pt.hide:hover .dot {{ opacity:1; }}
.key {{ margin-right:16px; font-size:14px; white-space:nowrap; }} .key i {{ display:inline-block; width:14px; height:3px; border-radius:2px; vertical-align:middle; margin-right:6px; }}
.key i.s1 {{ background:var(--s1); }} .key i.s2 {{ background:var(--s2); }}
.key i.back {{ height:0; border-top:2px dashed var(--quiet); border-radius:0; }}
</style></head><body><main>
<h1>Story coverage</h1>
<p class="cap">Words and grammar the stories teach, at <a href="https://github.com/DanielPower/JiwaJiwa/commit/{commit}">{commit[:7]}</a> on main, {html.escape(row["date"][:10])}. Counted as the app counts them: a word is met when a chapter uses its dictionary entry, and a grammar point when a chapter uses it or its topic's lesson comes before a chapter. The kana prologue is left out. Written by <code>:core:coverage</code> after each story change; the numbers are in <a href="history.csv">history.csv</a>.</p>
{table(row, "Words by JLPT level", words, "Words met, of every dictionary entry at that level. Words with no JLPT level have no total.")}
{table(row, "Common words", common, "The same, for words in Jiten's top 3,000 (the 522 at N5 are the ones that open N4 grammar).")}
{table(row, "Grammar points", grammar, "Grammar points the reader knows (Grammar.kt), by level. It has none at N2 or N1 yet.")}
<h2>Over time</h2>
<p class="cap">One point a run on main. Hover a point for its count, date and commit. {legend}</p>
{backfill_note(rows)}
<div class="grid-charts">{"".join(trend(rows, *c) for c in charts)}</div>
</main></body></html>
"""


def main():
    history, row_file, commit, date, out = sys.argv[1:6]
    rows = append(history, row_file, commit, date)
    with open(out, "w") as f:
        f.write(page(rows))


if __name__ == "__main__":
    main()
