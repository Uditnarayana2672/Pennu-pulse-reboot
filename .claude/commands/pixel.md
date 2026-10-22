Review the screen named $1 against the rendered targets design/reference/html/<theme>/$1.png (all four themes; the older
design/reference/*.png are the previous design: ignore them for styling).

1. Run the Roborazzi test for $1 in each theme (390x844 @2x) and read the diff output.
2. Launch the pixel-reviewer subagent for $1 and have it print the difference table (element, expected, actual, fixed?).
3. Apply every finding; read DOM numbers from headless Chromium rather than guessing.
4. Repeat from step 1 until the table is empty in every theme, or you have looped 3 times.
5. Record the result in docs/progress.md.
