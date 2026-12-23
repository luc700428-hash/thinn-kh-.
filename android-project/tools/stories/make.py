#!/usr/bin/env python3
"""Turns the story texts (*.tsv: id, stage direction, then the thirteen languages) into Tales.kt and one table of translations.

    python3 -I make.py [translations.tsv]

A stage direction is who:expression:movement – n the road itself, g the guest, m the companion, h the traveller, b the beast.
"""
import pathlib, sys
here = pathlib.Path(__file__).resolve().parent; root = here.parents[1]
rows = {}; table = []
for f in ('people1', 'people2', 'people3', 'wishes', 'beasts', 'truths', 'promises'):
    for n, line in enumerate((here / f'{f}.tsv').read_text(encoding='utf-8').splitlines(), 1):
        if not line.strip(): continue
        c = line.split('\t'); assert len(c) == 15, f'{f}:{n} has {len(c)} columns'; assert c[0] not in rows, c[0]; rows[c[0]] = (c[1], c[2]); table.append(c[2:])
def q(s): return '"' + s.replace('\\', '\\\\').replace('"', '\\"').replace('$', '\\$') + '"'
def line(i):
    d, t = rows[i]; who, mien, act = (d.split(':') + ['', ''])[:3] if ':' in d else ('n', '', '')
    return f'L({q(t)}, {q(who)}, {q("" if mien == "-" else mien)}, {q(act)})'
belief = {'M': 'MEMORY', 'F': 'FAITH', 'S': 'STAY', 'T': 'COMPANY'}
def answer(i, echo=None):
    d, t = rows[i]; return f'Answer({q(t)}, Belief.{belief[d[0]]}, {1 if d[1] == "+" else -1}' + (f', echo = {q(rows[echo][1])}, stage = {line(echo)}' if echo else '') + ')'
out = ['package io.atmos.weather.widgets.game', '', '/** Made by tools/stories/make.py from the texts beside it; change those, not this. */', 'internal object Tales {',
       '    private fun L(text: String, who: String, mien: String, act: String) = Story.Line(text, null, who[0], mien.ifEmpty { null }, act.ifEmpty { null })',
       '    /** Somebody met on the road: how they are met, a habit, the farewell, and the postcard later. */', '    class Guest(val met: Story.Line, val habit: Story.Line, val farewell: Story.Line, val card: Story.Line)',
       '    /** What they are looking for: a name for it, the wish, a clue, and how it is found. */', '    class Wish(val title: String, val told: Story.Line, val clue: Story.Line, val found: Story.Line)',
       '    /** What the beast has to do with it: the cause, a sign, face to face, and after the fight. */', '    class Trouble(val beast: Beast, val cause: Story.Line, val sign: Story.Line, val faced: Story.Line, val after: Story.Line)',
       '    /** What nobody knew: a hint, the truth, what it asks, three answers, and how it ends. */', '    class Truth(val hint: Story.Line, val told: Story.Line, val question: String, val answers: List<Answer>, val end: Story.Line)',
       '    /** What is promised at the beginning, and how it is remembered at the end. */', '    class Promise(val question: String, val answers: List<Answer>, val recalled: List<Story.Line>)', '']
beasts = ['PUFF', 'DROP', 'SPIKE', 'GHOST', 'SNOWBALL', 'HAIL', 'FLAME', 'TWISTER', 'TYPHOON']
def block(name, kind, items): out.append(f'    val {name}: List<{kind}> = listOf('); out.extend('        ' + x + (',' if k + 1 < len(items) else ')') for k, x in enumerate(items))
def count(p):
    n = 0
    while any(k.startswith(f'{p}{n}.') for k in rows): n += 1
    return n
block('guests', 'Guest', [f'Guest({line(f"g{i}.a")}, {line(f"g{i}.b")}, {line(f"g{i}.c")}, {line(f"g{i}.d")})' for i in range(count('g'))])
block('wishes', 'Wish', [f'Wish({q(rows[f"w{i}.t"][1])}, {line(f"w{i}.a")}, {line(f"w{i}.b")}, {line(f"w{i}.c")})' for i in range(count('w'))])
block('troubles', 'Trouble', [f'Trouble(Beast.{beasts[i]}, {line(f"b{i}.a")}, {line(f"b{i}.b")}, {line(f"b{i}.c")}, {line(f"b{i}.d")})' for i in range(count('b'))])
block('truths', 'Truth', [f'Truth({line(f"t{i}.a")}, {line(f"t{i}.b")}, {q(rows[f"t{i}.q"][1])}, listOf({", ".join(answer(f"t{i}.{j}") for j in (1, 2, 3))}), {line(f"t{i}.x")})' for i in range(count('t'))])
block('promises', 'Promise', [f'Promise({q(rows[f"p{i}.q"][1])}, listOf({", ".join(answer(f"p{i}.{j}", f"p{i}.{j}e") for j in (1, 2, 3))}), listOf({", ".join(line(f"p{i}.{j}r") for j in (1, 2, 3))}))' for i in range(count('p'))])
out.append('    /** Over the title: which chapter, and which part of the three. */'); out.append('    val parts = listOf(' + ', '.join(q(rows[f'x.{j}'][1]) for j in (1, 2, 3)) + ')'); out.append('}')
(root / 'app/src/main/java/io/atmos/weather/widgets/game/Tales.kt').write_text('\n'.join(out) + '\n', encoding='utf-8')
if len(sys.argv) > 1: pathlib.Path(sys.argv[1]).write_text('\n'.join('\t'.join(t) for t in table) + '\n', encoding='utf-8')
print(len(rows), 'texts;', count('g') * count('w') * count('b') * count('t'), 'stories')
