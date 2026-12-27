"""Draw a small flame graph for print from collapsed stacks.

    python3 flamegraph.py cpu.collapsed flame.svg

Real stacks, four simplifications: thread-pool and HTTP plumbing frames
are left out, package names are dropped, stacks are cut after ROWS rows,
and frames narrower than MIN_SHARE are not drawn.
"""
import re
import sys
from xml.sax.saxutils import escape

WIDTH, LEFT, ROW, FONT, ROWS = 1200, 10, 40, 22, 14
MIN_SHARE = 0.004
PLUMBING = re.compile(
    r"^(java/lang/Thread\.|java/util/concurrent/(Thread|Scheduled|Future)"
    r"|com/sun/net/httpserver/Filter|sun/net/httpserver/AuthFilter"
    r"|sun/net/httpserver/ServerImpl\$Exchange|waybill/service/Routes\$\$"
    r"|waybill/service/Routes\.lambda|_?thread_|_pthread_|Thread::call_run"
    r"|WorkerThread::run|sun/nio/ch/SelectorImpl\.lockAnd|start_thread"
    r"|java/util/concurrent/Executors)")
FILLS = {"waybill": "#f5a97c", "library": "#cfe1f7", "native": "#e4e4e4"}


def kind(frame):
    if frame.startswith("waybill/"):
        return "waybill"
    return "library" if "/" in frame else "native"


def label(frame):
    frame = frame.replace("ArraysKt___Arrays", "Arrays")
    frame = re.sub(r"(\w+)Kt___\w+Kt", r"\1Kt", frame)
    if "/" not in frame:
        frame = re.sub(r"^void |<.*?>", "", frame)
    return frame.rsplit("/", 1)[-1]


def read(path):
    root, total = {}, 0
    for line in open(path, encoding="utf-8"):
        stack, count = line.rstrip("\n").rsplit(" ", 1)
        count = int(count)
        total += count
        level = root
        frames = [f for f in stack.split(";") if not PLUMBING.match(f)]
        for frame in frames[:ROWS - 1]:
            node = level.setdefault(frame, [0, {}])
            node[0] += count
            level = node[1]
    return root, total


def fit(text, width):
    """The whole name, else the method alone, else its first letters."""
    room = int((width - 8) / (FONT * 0.53))
    if len(text) <= room:
        return text
    method = re.split(r"[.:]", text)[-1]
    if method in ("run", "work"):
        method = text
    if len(method) <= room:
        return method
    return method[:room - 1] + "\u2026" if room >= 5 else ""


def draw(path_in, path_out):
    root, total = read(path_in)
    scale = (WIDTH - 2 * LEFT) / total
    boxes, deepest = [], 0

    def place(level, x, depth):
        nonlocal deepest
        for frame in sorted(level):
            count, children = level[frame]
            if count / total >= MIN_SHARE:
                boxes.append((x, depth, count, label(frame), kind(frame)))
                deepest = max(deepest, depth)
                place(children, x, depth + 1)
            x += count * scale

    boxes.append((LEFT, 0, total, f"all {total} samples", "native"))
    place(root, LEFT, 1)
    top = 56
    base = top + deepest * ROW
    height = base + ROW + 66
    svg = [f'<svg xmlns="http://www.w3.org/2000/svg" '
           f'viewBox="0 0 {WIDTH} {height}" width="{WIDTH}" '
           f'height="{height}" font-family="Helvetica, Arial, sans-serif" '
           f'font-size="{FONT}" fill="#191919">',
           f'<rect width="{WIDTH}" height="{height}" fill="#ffffff"/>']
    x = LEFT
    for name, text in (("waybill", "Waybill code"),
                       ("library", "JDK and Kotlin library"),
                       ("native", "JVM and system calls")):
        svg.append(f'<rect x="{x}" y="10" width="26" height="26" rx="3" '
                   f'fill="{FILLS[name]}"/>'
                   f'<text x="{x + 36}" y="31">{text}</text>')
        x += 80 + len(text) * 12
    for x, depth, count, text, name in boxes:
        width = count * scale
        y = base - depth * ROW
        svg.append(f'<rect x="{x:.1f}" y="{y}" '
                   f'width="{max(width - 2, 1):.1f}" '
                   f'height="{ROW - 2}" rx="2" fill="{FILLS[name]}"/>')
        text = fit(text, width)
        if text:
            svg.append(f'<text x="{x + 6:.1f}" y="{y + 27}">'
                       f'{escape(text)}</text>')
    y = base + ROW + 8
    for tick in range(0, 101, 25):
        x = LEFT + (WIDTH - 2 * LEFT) * tick / 100
        anchor = {0: "start", 100: "end"}.get(tick, "middle")
        svg.append(f'<path d="M{x:.0f} {y - 6}v8" stroke="#666666" '
                   f'stroke-width="2"/><text x="{x:.0f}" y="{y + 24}" '
                   f'fill="#555555" text-anchor="{anchor}">{tick}%</text>')
    svg.append(f'<text x="{WIDTH / 2:.0f}" y="{y + 52}" fill="#555555" '
               f'text-anchor="middle">width: share of samples; left to right: alphabetical'
               f', not time</text>')
    svg.append("</svg>")
    with open(path_out, "w", encoding="utf-8") as out:
        out.write("\n".join(svg) + "\n")


draw(sys.argv[1], sys.argv[2])
