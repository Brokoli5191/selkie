# Drawings

Five places have a picture: the page that welcomes somebody, Home and the list of all downloads as long as they are
empty, the preview of the look, and the page about Selkie. That is on purpose. On a page with settings, a picture would
only push down what somebody is looking for.

The files are `app/src/main/res/raw/scene_<name>.svg`, `Picture` lists them, and `Scene` draws them.

A drawing has no colors of its own. Every shape says what it is, and the theme says what color that has. So the
pictures go with every wallpaper, and it is day in the light theme and night in the dark one.

## Style

- Flat shapes in few tones, like a screen print of the fifties. No gradients, shadows, outlines or transparency.
- Few large and calm shapes, one thing to look at, and two or three details that somebody discovers later.
- The seal is always the same animal: a round body, a short muzzle, a large dark eye, no ears.
- No text and no logos. Words come from the app, because they need a translation.
- Nothing important lies within 14 units of an edge. The corners of the card are round.

## File

`viewBox="0 0 320 180"`. The first shape fills everything. These elements are understood, and anything else stops the
tests:

| Element | Attributes |
| --- | --- |
| `path` | `d` |
| `circle` | `cx`, `cy`, `r` |
| `ellipse` | `cx`, `cy`, `rx`, `ry` |
| `rect` | `x`, `y`, `width`, `height`, `rx` |
| `g` | `transform` with `translate`, `rotate` and `scale`, and what stands below |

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

With `line-` in front of it, for example `class="line-ink"`, a path is a line and needs `stroke-width` and
`stroke-linecap="round"`.

## What moves

A `g` with one of these attributes is a part of its own. It has no `transform`, but there can be another `g` with one
inside of it. All points and lengths are in the units of the whole picture.

- `id="seal"`: the app can move or hide this part (`Scene(move = …)`).
- `data-time="night"` or `"day"`: is only there in the dark or in the light theme.
- `data-motion="bob 3 4s"`: moves by itself. Several movements are separated by `;`.
- `data-tap="hop"`: does something when somebody taps the picture.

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

- `@0.2`: it is a fifth of the period late. What hangs on something follows it, for example the hand of a wing.
- `x3 8s`: it swings three times and rests until 8 seconds are over. A tap on the picture sets it going as well.

| Tap | What it does |
| --- | --- |
| `hop` | jumps |
| `burst`, `bang` | a bubble is gone at once and grows again later, and what can only be seen while it bursts |
| `asleep`, `awake` | eyes that are closed until somebody is woken up, and those that are open then |

What to look for:

- Every movement begins where the part was drawn, and slowly. Whoever turns animations off sees the picture as it is in
  the file, and so do the screenshot tests.
- Nobody moves all the time. Whoever waves, claps or flaps rests in between, and only the sea and the breath go on.
- Slow and small movements are enough, and not all of them with the same period. One wind goes through a whole picture.
- Nothing stands in the air. A drop falls, and a gull beats its wings or glides on the wind.
- Something large glides. A body that goes up and down every two seconds seems to hop.
- Whoever lies or sits has something below the whole body that could carry it.
