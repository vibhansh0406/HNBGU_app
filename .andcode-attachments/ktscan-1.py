"""Tiny Kotlin-aware scanner used by the refactor scripts (stdlib only).

Handles: // and /* */ comments, "..." and \"\"\"...\"\"\" strings with ${...} templates,
char literals, and nested brackets. Not a parser; just enough to match braces reliably.
"""

PAIRS = {"(": ")", "{": "}", "[": "]"}


def skip_string(text, i):
    """text[i] is the opening quote. Returns index just after the closing quote."""
    if text.startswith('"""', i):
        j = i + 3
        while j < len(text):
            if text.startswith("${", j):
                j = find_matching(text, j + 1) + 1
                continue
            if text.startswith('"""', j):
                return j + 3
            j += 1
        raise ValueError("unterminated raw string")
    j = i + 1
    while j < len(text):
        c = text[j]
        if c == "\\":
            j += 2
            continue
        if text.startswith("${", j):
            j = find_matching(text, j + 1) + 1
            continue
        if c == '"':
            return j + 1
        j += 1
    raise ValueError("unterminated string")


def skip_char(text, i):
    j = i + 1
    if text[j] == "\\":
        j += 2
    else:
        j += 1
    while j < len(text) and text[j] != "'":
        j += 1
    return j + 1


def skip_trivia(text, j):
    """If a comment/string/char starts at j, return the index after it, else j."""
    if text.startswith("//", j):
        k = text.find("\n", j)
        return len(text) if k == -1 else k
    if text.startswith("/*", j):
        k = text.find("*/", j + 2)
        if k == -1:
            raise ValueError("unterminated block comment")
        return k + 2
    c = text[j]
    if c == '"':
        return skip_string(text, j)
    if c == "'":
        return skip_char(text, j)
    return j


def find_matching(text, i):
    """text[i] is one of ( { [ . Returns the index of its matching closer."""
    stack = [text[i]]
    j = i + 1
    n = len(text)
    while j < n:
        k = skip_trivia(text, j)
        if k != j:
            j = k
            continue
        c = text[j]
        if c in PAIRS:
            stack.append(c)
        elif c in ")}]":
            top = stack.pop()
            if PAIRS[top] != c:
                raise ValueError(f"mismatched {top!r} / {c!r} at {j}")
            if not stack:
                return j
        j += 1
    raise ValueError("no matching closer")


def expr_end(text, i):
    """End (exclusive) of a single Kotlin expression starting at i: stops at a newline at
    depth 0 or at an unmatched closer. Balanced groups (including a multi-line `when {}`) are skipped."""
    j = i
    n = len(text)
    while j < n:
        k = skip_trivia(text, j)
        if k != j:
            j = k
            continue
        c = text[j]
        if c in PAIRS:
            j = find_matching(text, j) + 1
            continue
        if c in ")}]" or c == "\n" or c == ";":
            break
        j += 1
    while j > i and text[j - 1] in " \t":
        j -= 1
    return j


def balanced(text):
    """True if (), {}, [] are balanced across the whole file (comment/string aware)."""
    stack = []
    j = 0
    n = len(text)
    while j < n:
        k = skip_trivia(text, j)
        if k != j:
            j = k
            continue
        c = text[j]
        if c in PAIRS:
            stack.append(c)
        elif c in ")}]":
            if not stack or PAIRS[stack.pop()] != c:
                return False
        j += 1
    return not stack
