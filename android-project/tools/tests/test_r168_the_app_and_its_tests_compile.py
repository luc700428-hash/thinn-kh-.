"""r168: a one-line function inside another one ends its line.

`fun due(min: Int) = min > 2; assertFalse(due(2))` is a syntax error when it stands inside a function: Kotlin takes the
`;` as part of the inner function and then finds code where a new line should start. One such line in one test file
stopped all three test machines before a single test ran, so it is looked for here, where no compiler is at hand.
"""
from pathlib import Path
import re
import unittest

APP = Path(__file__).resolve().parents[2]
CLASS = re.compile(r'(?<![:.\w])(?:class|interface|object)\b')
FUN = re.compile(r'((?:\w+[ \t]+)*)fun\s+(?:<[^>]*>\s*)?(?:[\w<>?, ]+\.)?(`[^`]+`|\w+)\s*\(')


def bare(text):
    """The same text, letter for letter in place, with what stands in comments and in quotes blanked out."""
    out = list(text); n = len(text)

    def blank(a, b):
        for k in range(a, min(b, n)):
            if out[k] != '\n':
                out[k] = ' '

    def code(i, nested):
        depth = 0
        while i < n:
            two = text[i:i + 2]
            if two == '//':
                j = text.find('\n', i); j = n if j < 0 else j
                blank(i, j); i = j
            elif two == '/*':
                j, level = i + 2, 1
                while j < n and level:
                    if text[j:j + 2] == '/*': level += 1; j += 2
                    elif text[j:j + 2] == '*/': level -= 1; j += 2
                    else: j += 1
                blank(i, j); i = j
            elif text[i] == '"':
                i = quoted(i)
            elif text[i] == "'":
                j = i + 1
                while j < n and text[j] != "'":
                    j += 2 if text[j] == '\\' else 1
                blank(i, j + 1); i = j + 1
            elif text[i] == '`':
                j = text.find('`', i + 1); i = (n if j < 0 else j + 1)
            else:
                if nested and text[i] == '{': depth += 1
                if nested and text[i] == '}':
                    if depth == 0: return i
                    depth -= 1
                i += 1
        return i

    def quoted(i):
        raw = text.startswith('"""', i); end = '"""' if raw else '"'
        start = i; i += len(end)
        while i < n:
            if text.startswith(end, i):
                i += len(end)
                while raw and i < n and text[i] == '"': i += 1
                break
            if not raw and text[i] == '\\': i += 2
            elif text.startswith('${', i): i = code(i + 2, True) + 1
            else: i += 1
        blank(start, i)
        return i

    code(0, False)
    return ''.join(out)


def crowded_lines(text):
    """Line numbers of the functions inside a function that share their line with what comes after them."""
    s = bare(text); found = []; kinds = []; at = 0; starts = {m.start(2): m for m in FUN.finditer(s)}
    for i, c in enumerate(s):
        if c == '{':
            head = s[at:i]; named = [m.end() for m in CLASS.finditer(head)]
            kinds.append('class' if named and not re.search(r'\bfun\b|->', head[named[-1]:]) else 'code'); at = i + 1
        elif c == '}':
            if kinds: kinds.pop()
            at = i + 1
        elif c == ';':
            at = i + 1
        m = starts.get(i)
        if m is None or not kinds or kinds[-1] == 'class' or re.search(r'\b(override|private|internal|public)\b', m[1]):
            continue
        # From the parameters on: past them, past the type, to an `=`, and along the expression to its end.
        k, depth, body = m.end() - 1, 0, False
        while k < len(s):
            ch = s[k]
            if ch in '([{':
                if ch == '{' and depth == 0 and not body: break
                depth += 1
            elif ch in ')]}':
                depth -= 1
                if depth < 0: break
            elif ch == '=' and depth == 0 and not body:
                body = True
            elif ch == ';' and depth == 0:
                rest = s[k + 1:].split('\n', 1)[0].strip()
                if body and rest and not rest.startswith('}'): found.append(s.count('\n', 0, i) + 1)
                break
            elif ch == '\n' and depth == 0 and body:
                before = s[:k].rstrip()[-2:]; after = s[k:].lstrip()[:2]
                if not (before[-1:] in '=+-*/%,<>&|(:' or after[:1] == '.' or after in ('?.', '?:', '&&', '||')): break
            k += 1
    return found


class OneLineFunctions(unittest.TestCase):
    def test_the_line_that_stopped_the_build_is_seen(self):
        bad = 'class T {\n  @Test fun a() {\n    val n = 1L\n    fun due(m: Int, b: Boolean) = d(n, n + m, b); no(due(2, true)); yes(due(3, true))\n  }\n}\n'
        self.assertEqual([4], crowded_lines(bad))
        self.assertEqual([1], crowded_lines('fun a() { fun b(x: Int) = "}; ${x}"; b(1) }'))

    def test_what_kotlin_accepts_is_left_alone(self):
        for good in ('class T {\n  fun a() = 1; fun b() = 2\n}\n',
                     'fun a() = 1; fun b() = 2\n',
                     'fun a() {\n  fun b() = 1\n  b()\n}\n',
                     'fun a() {\n  fun b() = 1; // said\n  b()\n}\n',
                     'fun a() { fun b() { c() }; b() }',
                     'fun a() { fun b() = 1; }',
                     'val a = object : B {\n  override fun c() = 1; override fun d() = 2\n}\n',
                     'fun a() { val x = "fun b() = 1; b()"; c(x) }'):
            self.assertEqual([], crowded_lines(good), good)

    def test_no_kotlin_file_has_one(self):
        files = [p for part in ('app/src', 'core/src') for p in sorted((APP / part).rglob('*.kt'))]
        self.assertGreater(len(files), 500)
        found = [f'{p.relative_to(APP)}:{n}' for p in files for n in crowded_lines(p.read_text(encoding='utf-8'))]
        self.assertEqual([], found, 'put the function on a line of its own')


if __name__ == '__main__':
    unittest.main()
