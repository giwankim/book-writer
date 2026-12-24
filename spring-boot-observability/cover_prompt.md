# Cover Design Log

## Version 1 (2026-12-24)
- Concept: A (minimalist). One symbol: an opaque box with a round window. A request line crosses the page, disappears into the box, and shows up in the window as a graph line; one moment is linked down through a log line and trace spans.
- Rejected: B (illustrated path through two services; too detailed at thumbnail size), C (typography only; loses the "opaque becomes visible" idea)
- Tool: imagemagick (no image generation tool or API key configured)
- Fonts: Avenir Next Bold, Avenir (macOS system fonts)
- Prompt: none; drawn with this script (run with B="/System/Library/Fonts/Avenir Next.ttc" and M="/System/Library/Fonts/Avenir.ttc")
  ```bash
  set -e
  B=${B:-Avenir-Next-Bold}; M=${M:-Avenir-Next-Medium}
  O=spring-boot-observability/cover.png
  INK='#17323A'; CORAL='#E4623F'; TEAL='#2F8577'; PALE='#C9D8D2'
  # contents of the window, masked to a circle
  magick -size 1600x2560 xc:'#FBF8F1' \
   -fill none -stroke "$TEAL" -strokewidth 16 -draw "stroke-linecap round stroke-linejoin round path 'M 0,1500 L 560,1500 C 640,1500 660,1470 710,1470 C 790,1470 810,1330 880,1330 C 950,1330 960,1500 1050,1500 L 1600,1500'" \
   -stroke none -fill "$PALE" \
   -draw "roundrectangle 440,1606 530,1630 12,12 roundrectangle 556,1606 1010,1630 12,12" \
   -draw "roundrectangle 440,1722 530,1746 12,12 roundrectangle 556,1722 1090,1746 12,12" \
   -fill "$CORAL" -draw "roundrectangle 440,1664 530,1688 12,12 roundrectangle 556,1664 1150,1688 12,12" \
   -fill "$INK" -draw "roundrectangle 540,1828 1080,1866 19,19" \
   -fill "$TEAL" -draw "roundrectangle 640,1888 1040,1926 19,19" \
   -fill "$CORAL" -draw "roundrectangle 740,1948 1000,1986 19,19" \
   -fill none -stroke "$CORAL" -strokewidth 6 -draw "line 880,1330 880,1967" \
   -stroke "$CORAL" -strokewidth 14 -fill '#FBF8F1' -draw "circle 880,1330 880,1304" inner.png
  magick -size 1600x2560 xc:black -fill white -draw "circle 800,1660 800,1220" mask.png
  magick inner.png mask.png -alpha off -compose CopyOpacity -composite lens.png
  magick -size 1600x2560 xc:'#F1EADC' \
   -fill none -stroke "$TEAL" -strokewidth 16 -draw "line 0,1500 1600,1500" \
   -stroke none -fill "$INK" -draw "roundrectangle 180,1080 1420,2240 70,70" \
   lens.png -compose over -composite \
   -fill none -stroke '#F1EADC' -strokewidth 20 -draw "circle 800,1660 800,1220" \
   -stroke none -gravity NorthWest -fill "$INK" -font "$B" -pointsize 198 -kerning -4 \
   -annotate +171+200 "Seeing Inside" -annotate +171+415 "Spring Boot" \
   -kerning 0 -font "$M" -pointsize 70 -fill "$TEAL" \
   -annotate +180+730 "Observability from Your First Metric" -annotate +180+825 "to Your First Incident" \
   -font "$B" -pointsize 60 -fill "$INK" -annotate +180+2350 "Toby-AI" \
   -depth 8 -strip "$O"
  magick "$O" -resize 200x320 thumb.png
  magick "$O" -resize 800x \( thumb.png \) -background white -gravity north +append prev.png
  magick identify "$O"
  ```
- Result: cover.png (1600x2560)
- Alt text: Cover of Seeing Inside Spring Boot by Toby-AI: a dark, opaque box with a round window that reveals a graph line, log lines, and trace spans joined at one moment by an orange line.
- Notes: title readable at 200x320.
