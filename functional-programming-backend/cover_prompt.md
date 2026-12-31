# Cover Design Log

## Version 1 (2026-12-31)
- Concept: A (minimalist) — a solid pure core inside a shell that is a dashed plan on the left (description) and solid on the right (execution)
- Tool: hand-written SVG in HTML, rendered with local headless Chrome at 1600x2560 (no image API)
- Type and colour: Avenir Next; background #12343b, title #f3f6f2, shell #8fb8b0, core and author #f2b632
- Result: cover.png
- Alt text: Dark teal book cover titled "Functional Programming for Backend Engineers", with a solid amber circle inside a ring that is a dashed outline on the left and solid pale green on the right.
- Notes: checked at full size and at 160 px wide; the title stays readable at thumbnail size.
- Source:

```html
<!DOCTYPE html><meta charset=utf-8><style>html,body{margin:0;background:#12343b}svg{display:block}text{font-family:"Avenir Next"}</style>
<svg xmlns="http://www.w3.org/2000/svg" width="1600" height="2560" viewBox="0 0 1600 2560">
<rect width="1600" height="2560" fill="#12343b"/>
<g font-size="208" font-weight="700" fill="#f3f6f2" letter-spacing="0">
<text x="116" y="290">Func<tspan dx="9">tional</tspan></text><text x="116" y="518">Programming</text><text x="122" y="746">for Backend</text><text x="116" y="974">Engineers</text></g>
<g transform="translate(800 1590)">
<!-- shell, executed half: solid -->
<path d="M0-480A480 480 0 0 1 0 480V330A330 330 0 0 0 0-330Z" fill="#8fb8b0"/>
<!-- shell, described half: plan outline -->
<g fill="none" stroke="#8fb8b0" stroke-width="9" stroke-dasharray="34 22.4">
<path d="M-14-475A475 475 0 0 0-14 475"/><path d="M-14-335A335 335 0 0 0-14 335"/></g>
<!-- pure core -->
<circle r="200" fill="#f2b632"/></g>
<g font-size="54" font-weight="500" fill="#c9dbd6"><text x="120" y="2232">Domain Models, Typed Errors, and Effect Systems</text><text x="120" y="2304">for Java and Kotlin Developers</text></g>
<text x="120" y="2440" font-size="50" font-weight="700" fill="#f2b632">Toby-AI</text>
</svg>
```
