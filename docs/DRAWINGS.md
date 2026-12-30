# Drawings

Five places have a picture: the welcome page, Home and the list of all downloads while they are empty, the preview of the
look, and the page about Selkie. There are no more on purpose. On a page with settings, a picture would only push down
what people are looking for.

The files are `app/src/main/res/raw/scene_<name>.svg`, `Picture` lists them, and `Scene` draws them. The READMEs show
two of them as well: `scripts/draw-readme.py` turns the pictures of Home and of the page about Selkie into the files in
`docs/readme`. Run it again after a change to one of them.

A drawing has no colors of its own. Every shape says what it is, and the theme decides which color that has. So the
pictures match every wallpaper, and it is day in the light theme and night in the dark one.

## Style

- Flat shapes in few tones, like a screen print of the fifties. No gradients, shadows, outlines or transparency.
- A few large, calm shapes, one thing to look at, and two or three details to discover later.
- The seal is always the same animal: a round body, a short muzzle, a large dark eye, no ears.
- No text and no logos. Words come from the app, because they need a translation.
- Nothing important lies within 14 units of an edge. The corners of the card are round.

## File

The file has `viewBox="0 0 320 180"`, and the first shape fills everything. These are the elements the app understands.
Anything else fails the tests.

| Element | Attributes |
| --- | --- |
| `path` | `d` |
| `circle` | `cx`, `cy`, `r` |
| `ellipse` | `cx`, `cy`, `rx`, `ry` |
| `rect` | `x`, `y`, `width`, `height`, `rx` |
| `g` | `transform` with `translate`, `rotate` and `scale`, and the attributes under "What moves" |

Each shape has one `class`:

| Class | For |
| --- | --- |
| `sky`, `skySoft` | what is behind everything, and a brighter ring in it |
| `disc`, `discSoft` | the sun or the moon, and the light around it |
| `far`, `near` | hills and rocks |
| `water`, `waterDeep`, `waterLight` | waves, the dark water behind an animal, the rim of a wave |
| `fur`, `furShade`, `furDark` | muzzle and belly, body, flippers and spots of the seal |
| `ink` | eyes, nose and signs on something bright. It is dark in both themes |
| `accent`, `accentSoft` | the one thing that catches the eye, and a quiet area of the same color |
| `wood`, `woodDark` | crates, stones, devices |

With `line-` in front, for example `class="line-ink"`, a path becomes a line and needs `stroke-width` and
`stroke-linecap="round"`.

## What moves

A `g` with one of these attributes is a part of its own. It has no `transform`, but there can be another `g` with one
inside of it. All points and lengths are in the units of the whole picture.

- `id="seal"`: the app can move or hide this part (`Scene(move = …)`).
- `data-time="night"` or `"day"`: the part is only there in the dark or in the light theme.
- `data-motion="bob 3 4s"`: the part moves by itself. Several movements are separated by `;`.
- `data-tap="hop"`: the part does something when the picture is tapped.

| Movement | What it does |
| --- | --- |
| `bob 3 4s` | up and down by 3 units, once in 4 seconds |
| `drift 8 9s` | to and fro |
| `tilt 4 4s 160,90` | swings by 4 degrees around a point |
| `pulse 0.12 3s` | larger and smaller by 12 percent, like a star |
| `stretch 0.1 3s` | only wider and narrower, like light on the water |
| `breathe 0.06 0.01 5s 168,124` | grows from a point by 6 percent in its height and 1 percent in its width when somebody breathes in. One number counts for both, and one below 0 lets it shrink |
| `heave 2 5s` | is lifted by 2 units by somebody who breathes with the same period |
| `flow -46 9s` | on and on to the left. The shape has to repeat after 46 units and reach that far beyond the edge |
| `cross 300 -75 120s` | leaves the picture on the left, 75 units from where it was drawn, and comes back on the right, 300 units from there |
| `fall 9 46 5s` | a drop that falls every 5 seconds, from 9 units above where it was drawn to 46 below |
| `splash 199,154` | a drop that flies out of the water at this point when somebody taps the picture. It was drawn where it turns around |
| `blink 4.6s 78,130` | eyes that close for a moment, about once in 4.6 seconds and sometimes twice |

What swings (`bob`, `drift`, `tilt`, `pulse`, `stretch`) can say two more things:

- `@0.2`: it is a fifth of the period late. That is for parts that follow another one, for example the outer half of a wing.
- `x3 8s`: it swings three times and then rests until 8 seconds are over. A tap on the picture starts it as well.

| Tap | What it does |
| --- | --- |
| `hop` | jumps |
| `burst`, `bang` | a bubble is gone at once and grows again later, and what can only be seen while it bursts |
| `asleep`, `awake` | eyes that are closed until somebody is woken up, and those that are open then |

What to look for:

- Every movement begins slowly, from where the part was drawn. With animations turned off, the picture looks as it does in
  the file, and the screenshot tests see it like that too.
- Nobody moves all the time. Animals that wave, clap or flap rest in between, and only the sea and their breath go on.
- Slow and small movements are enough, and they don't all have the same period. One wind goes through the whole picture.
- Nothing stands in the air. A drop falls, and a gull beats its wings or glides on the wind.
- Something large glides. A body that goes up and down every two seconds seems to hop.
- An animal that lies or sits has something under its whole body that could carry it.
