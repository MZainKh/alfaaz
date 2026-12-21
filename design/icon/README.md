# App icon

The source of Alfaaz's adaptive icon. Each SVG here is one layer on Android's 108 × 108 dp grid, and each has a
vector drawable twin in `app/src/main/res/drawable/` with the same shape and colour.

| Layer | SVG | Drawable |
|---|---|---|
| Background: flat teal | `ic_launcher_background.svg` | `ic_launcher_background.xml` |
| Foreground: the pen wave, in white | `ic_launcher_foreground.svg` | `ic_launcher_foreground.xml` |
| Monochrome: the same shape, for themed icons | `ic_launcher_monochrome.svg` | `ic_launcher_monochrome.xml` |

## The mark

One wavy stroke, thick in the middle and pointed at both ends like a stroke from a reed pen. It stands for the
line being sung, the way the app's progress bar does, and points at Arabic and Urdu script without spelling a
word, so it still reads at the 24 px size of the Android Auto media card.

The shape is drawn by hand, looks the same turned upside down, and needs no font. It is about 59 dp wide and
reaches at most 29.7 dp from the centre, inside the 66 dp circle that every launcher mask shows.

## Colours

| Name | Hex | Use |
|---|---|---|
| Teal | `#0B7468` | The background |
| White | `#FFFFFF` | The stroke |

White on the teal measures about 5.7:1 contrast. The teal against a black car screen measures about 3.7:1, so
the icon's edge still shows there.

## Changing the icon

Edit the SVGs, then carry the same path data and colours into the drawables. Android Studio's *Vector Asset*
tool imports an SVG. Android Auto caches app icons: reconnect the head unit after reinstalling before judging a
change.
