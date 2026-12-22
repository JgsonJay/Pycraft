# Block textures

| Block | Texture |
|---|---|
| Code Block | `assets/pycraft/textures/block/code_block.png`, the same on all six sides. |
| Countdown | `assets/pycraft/textures/block/countdown.png`, a green pixel-art hourglass on black, the same on all six sides. |
| Pattern | `assets/pycraft/textures/block/pattern.png`: the demo's 5 x 5 matrix in miniature (white diagonal, red below, blue above), in wool colours on black. |
| Pattern Flip | `assets/pycraft/textures/block/pattern_flip.png`: two arrows chasing each other round a circle, one red and one blue. |
| Pattern Rotate | `assets/pycraft/textures/block/pattern_rotate.png`: one white arrow going counter-clockwise round a circle, its head on the right pointing up. |
| Pattern Shear | `assets/pycraft/textures/block/pattern_shear.png`: the Pattern matrix slanted, each row one pixel east of the row below. |
| Pattern Scale | `assets/pycraft/textures/block/pattern_scale.png`: the Pattern matrix small in the bottom left and twice as large in the top right. |
| Pattern Inverse | `assets/pycraft/textures/block/pattern_inverse.png`: a white undo arrow, its head at the top left pointing left. |
| Plot Map | `assets/pycraft/textures/block/plot_map.png`: a small graph on black, white axes with a blue sine and an orange cosine wave; drawn by `tools/make_plot_map_texture.py`. |
| Matrix Quiz | `assets/pycraft/textures/block/matrix_quiz.png`: a white question mark beside a blue outline of the quiz's house; drawn by `tools/make_matrix_quiz_texture.py`. |
| Image Map | `assets/pycraft/textures/block/image_map.png`: a small landscape (sky, sun, hill, water) in a white frame; drawn by `tools/make_image_map_texture.py`. |
| Gold Trail | The game's own gold block texture. Its model (`assets/pycraft/models/block/gold_trail.json`) points at `minecraft:block/gold_block`, so no copy of that file is in the mod. |

## The Code Block texture

Black background with the 2x2 identity matrix, `[1 0]` over `[0 1]`: a 1 in the top left, a 0 in the top
right, a 0 in the bottom left and a 1 in the bottom right. The digits are Minecraft's own font, in
Minecraft's "green" (`#55FF55`), each centred in its quadrant of the block.

- **It is 80x80, not the usual 16x16.** A digit in Minecraft's font is 5 pixels wide and 7 tall. To keep
  every digit exactly centred, the space left around it in its quadrant must be an even number of
  texels on both axes, and the texture size must be a multiple of 16 so that Minecraft can mipmap it. A
  16x16 texture cannot centre a digit (it would sit half a pixel off). At 80x80 each font pixel is drawn
  4x4, so the digits keep the shape of Minecraft's font and are exactly centred: 10 texels of space on each
  side and 6 above and below.
- **The digit size is a choice.** The first version was 32x32 (each font pixel 2x2), and the digits were
  "slightly overwhelming", so they were made about 20% smaller. The options are:

  | Size | Scale | Digit height, as a share of the block |
  |---|---|---|
  | 32 | 2 | 44% (the first version) |
  | 80 | 4 | 35% (current) |
  | 48 | 2 | 29% |
  | 64 | 2 | 22% |

  The font pixels of a bigger texture are finer than the pixels of an ordinary 16x16 block, so the digits
  look slightly smoother than the textures around them.
- **It is generated from the game's font file**, so the digits are the real ones:

  ```bash
  python3 tools/make_code_block_texture.py <path to the Minecraft 1.21.1 jar> src/main/resources/assets/pycraft/textures/block/code_block.png [size scale]
  ```

  The size and scale are optional (the default is 80 and 4). The script stops with a message if a digit
  could not be centred exactly at the size you ask for. It needs the Pillow library (`pip install pillow`).
  Change `DIGIT_COLOUR` or `BACKGROUND` at the top of the script to recolour it.
- **Tests** (`TexturesTest`) check that the texture is black and green only, that it is the identity matrix,
  that every digit has equal margins on both sides, that the size is a multiple of 16, and that every block
  model points at a texture that exists.

## The Countdown texture

An 80x80 pixel-art hourglass in the same green (`#55FF55`) on black as the Code Block, centred, with each
pixel of the 16x16 drawing drawn 5x5, so its pixels are the same size as those of the Code Block's texture.
It was chosen from four ideas (the 3 2 / 1 0 digits in green, a big green 10, a big red 10, and the
hourglass). Regenerate it with `python3 tools/make_countdown_texture.py <output png>`; the drawing is in the
script, and the script refuses a drawing that is not symmetrical left to right. The tests check that it is
black and green only, that the size is a multiple of 16, and that it is centred and symmetrical.

## The Pattern demo block textures

All six are 80x80, drawn from 16x16 pixel art with each pixel 5x5 (the same pixel size as the Code Block and
Countdown), on black, in the colours of the wool the demos build. Pattern shows the demo's matrix itself, each
entry a 2x2 square. Pattern Flip shows a "flip" sign: a red arrow running clockwise over the top and a blue one
along the bottom; under a half turn each arrow becomes the other, as the flip swaps the red and blue halves.
Pattern Rotate shows one white arrow going counter-clockwise three quarters of the way round a circle. Pattern
Shear shows Pattern's matrix with each row one art pixel east of the row below it. Pattern Scale shows the
matrix twice: small (one art pixel per entry) in the bottom left and twice as large (2x2 per entry) in the top
right. Pattern Inverse shows a white undo arrow: up the right side from the bottom and back along the top
to its head on the left. The
drawings are in `tools/make_pattern_textures.py`; regenerate with
`python3 tools/make_pattern_textures.py src/main/resources/assets/pycraft/textures/block`. The tests check that
Pattern is the matrix, that the flip arrows swap colour under a half turn, that the rotate arrow's head points up on
the right, that the shear rows slide one pixel each, that Scale shows the matrix at both sizes, that the undo arrow's head is on the left at the top, and that the arrows keep clear of the edges.

## Adding a texture for a new block

Put a PNG at `assets/pycraft/textures/block/<name>.png` and make the block's model point at
`pycraft:block/<name>`, or point the model at an existing texture such as `minecraft:block/gold_block`, as
Gold Trail does. Add the block to the list in `TexturesTest.everyBlockModelPointsAtATextureThatExists`, which
catches a texture that is missing.
