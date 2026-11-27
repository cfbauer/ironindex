# IronIndex design brief: round 4

Round 3 landed well, so keep everything on the board. This round has three fixes, two small text corrections and one
colour change. Nothing new to design. The numbers on the board are sample data, so they don't need to be exact.

## Fixes

1. **Remove the formula sentence from the History set detail.** Delete "Estimated 1RM uses the Epley formula. Distance
   and time exercises show speed and pace here instead." The formula doesn't need explaining on screen. Leave the
   numbers as they are.

2. **Routines › Edit sets clips the weight.** The weight field shows `100.(` at normal text size, because weight and
   reps sit side by side. Stack them (weight above reps, each full width), as the logging screen does. Weights and
   reps must never be cut off at any text size.

3. **Category colour rule, revised.** Check each display colour against **`surfaceContainerHighest` in both themes**.
   That's the surface a dot is hardest to see on: the lightest dark surface (`#2D323A`) and the darkest light surface
   (`#DCE0E6`). Before, light mode was checked against the background, and 10 of the 20 colours fell below 3:1 on
   darker light surfaces such as the highlighted row in the workout sheet. Everything else about the rule stays: keep
   the hue, mix toward white (dark) or black (light) in 2 % steps, and leave colours that already pass unchanged.
   - Recalculate the category table and the "hard to tell apart" list on the tokens page.

## Colour change

**Abs is now `#F1C40F` (yellow)**, replacing `#2C3E50`. After adjustment, `#2C3E50` became nearly identical to Cardio
in dark mode (ΔE 5.9), and calendar dots have no names beside them. Yellow is the most distinct colour left in the
palette. Under the revised rule it shows as `#F1C40F` in dark and `#957A09` in light, and the closest seeded pair
anywhere is Biceps and Glutes in light (ΔE 11.9). Update every Abs dot on the board, including Plank and Hanging Leg
Raise in exercise selection and Routines.

The updated seeded colours, for reference:

| Category | Stored | Dark display | Light display |
|---|---|---|---|
| Shoulders | #8E44AD | #A062BA | #8E44AD |
| Triceps | #27AE60 | #27AE60 | #208F4F |
| Biceps | #F39C12 | #F39C12 | #AF700D |
| Chest | #C0392B | #CA594D | #C0392B |
| Back | #2980B9 | #2D83BA | #2980B9 |
| Quads | #54B2B6 | #54B2B6 | #40878A |
| Hamstrings | #16A085 | #16A085 | #138D75 |
| Glutes | #E67E22 | #E67E22 | #BD671C |
| Calves | #8D6E63 | #927469 | #8D6E63 |
| Abs | #F1C40F | #F1C40F | #957A09 |
| Cardio | #607D8B | #63808D | #607D8B |

## Text corrections

- **Units note** ("Other exercise types" panel): kg / lb is an app-wide setting, **and** each exercise can override
  it in Edit exercise (Default, Metric, Imperial). It still can't be changed on the logging screen.
- **Home card tap area**: the whole exercise card opens the exercise, not only its header. Update the "Set row (Home)"
  note on the tokens page.

## Deliverables

1. The three fixes above.
2. Abs in yellow everywhere it appears.
3. The two text corrections.
