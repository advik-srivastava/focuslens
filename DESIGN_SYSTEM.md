# Design system

The approved preview is [docs/preview.html](docs/preview.html). The app follows it using native Android controls and the phone's own font. No Apple fonts or artwork are included.

## Principles

1. One large number answers the main question. Detail comes after it.
2. Grouped white rows on a quiet background. No decorative shadows or gradients.
3. Colour identifies something. It is never the only sign: labels and legends always repeat it.
4. Missing data is striped and named, never drawn as zero.

## Colours

Defined in `ui/Theme.kt`.

| Role | Light | Dark |
|---|---|---|
| Background | `#F2F2F7` | `#000000` |
| Surface | `#FFFFFF` | `#1C1C1E` |
| Text | `#1C1C1E` | `#F5F5F7` |
| Secondary text | `#5F5F64` | `#AEAEB2` |
| Accent | `#0066D6` | `#4DA3FF` |
| YouTube and Shorts | `#E8291F` | `#FF453A` |
| Other YouTube | `#D06A5F` | `#A2544E` |
| Games | `#7954C9` | `#9D7DF0` |
| Other apps | `#83838D` | `#7C7C85` |

Numbers on the month calendar switch between black and white, whichever reads better on that day's blue.

## Type

System font. Sizes follow the phone's text-size setting.

| Style | Size | Use |
|---|---|---|
| Big | 44 | The main total |
| Title | 32 | Screen names |
| Number | 28 | Card totals |
| Section | 20 | Headings |
| Body | 16 | Rows |
| Small, tiny | 14, 13 | Notes and labels |

Short labels in fixed spaces (tabs, weekdays, PIN keys) shrink slightly instead of being cut off at large text sizes.

## Layout and access

- Touch targets are at least 48 dp. An automated test checks the main screens.
- Content is at most 640 dp wide, so tablets stay readable.
- Charts describe each bar to TalkBack. Headings, tabs and switches carry their roles.
- Light and dark follow the phone.
