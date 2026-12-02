# App icon

The source of Alfaaz's adaptive icon. Each SVG here is one layer on Android's 108 × 108 dp grid, and each has a
vector drawable twin in `app/src/main/res/drawable/` with the same shapes and colours.

| Layer | SVG | Drawable |
|---|---|---|
| Background: oxblood, lighter at the top left | `ic_launcher_background.svg` | `ic_launcher_background.xml` |
| Foreground: the name, الفاظ, with its dots in gold | `ic_launcher_foreground.svg` | `ic_launcher_foreground.xml` |
| Monochrome: the foreground in one colour, for themed icons | `ic_launcher_monochrome.svg` | `ic_launcher_monochrome.xml` |

## The mark

The name is set in [Aref Ruqaa](https://github.com/alif-type/aref-ruqaa) Bold and kept as outlines, so no font
ships with the icon. Aref Ruqaa is under the SIL Open Font License 1.1; its licence is in
`app/src/main/assets/licenses/ArefRuqaa-OFL.txt`. The mark is about 57 dp wide and reaches at most 31 dp from the
centre, inside the 66 dp circle that every launcher mask shows.

The two dots are gold because, in the app, the line being sung is the one that lights up.

## Colours

| Name | Hex | Use |
|---|---|---|
| Oxblood light | `#8A1C2B` | Gradient top |
| Oxblood deep | `#4A0B15` | Gradient bottom |
| Cream | `#F6EEDC` | The letters |
| Gold | `#F2C14E` | The dots, on dark grounds only |

Cream on the oxblood measures about 10.5:1 contrast, and gold about 7.2:1. On a light ground gold measures under
2:1, so there the whole mark is one colour.

## Changing the icon

Edit the SVGs, then carry the same path data and colours into the drawables. Android Studio's *Vector Asset* tool
imports an SVG, but it drops the background's gradient, so keep the `<gradient>` in `ic_launcher_background.xml`
by hand. Android Auto caches app icons: reconnect the head unit after reinstalling before judging a change.
