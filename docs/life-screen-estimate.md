# The lifeGLANCE screen: estimate

December 18, 2026. The answer to [LIFE_SCREEN_SPEC.md](LIFE_SCREEN_SPEC.md), from reading lifeGLANCE
5.3.0 and this launcher at decision 86. The proposals are decision 87 in
[decisions.md](decisions.md). Pieces 1, 2, 3, 4, 6 and 9 have since been built, as decisions 88
and 89. Apart from the next section, the rest of this page is as it was written before that.

## What's left

As of December 20, 2026.

To build:
- Chapter cycling (piece 5): the hub's arrows step from the year through the chapters, latest
  first. Each fills the ring from its start to its end, or a little past today, with its own
  milestones, its dates and the user's ages.

To decide:
- Whether a chapter's band, touched, shows in the hub first, as a milestone does.
- Whether Design B (pieces 7 and 8) is still wanted now that Design A is in use. Two of its ideas
  would fit this page without it: the next birthday, and "A year ago".

To try on a device: speaking a milestone into search, and a captured milestone syncing to the
user's other devices.

Later, not planned:
- A "show on launcher" flag for a milestone or a category. The snapshot already filters hidden
  milestones, so it needs no launcher change.
- The "weeks of your life" grid, as a card.
- A background run in lifeGLANCE, so the launcher sees changes from other devices before the app
  is next opened.

Known: on a phone with larger text and several chapters, the ends of the hub's lines touch the ring.

## What lifeGLANCE has today

| | |
| --- | --- |
| Milestones | Title, date, precision (day, month or year), category, colour, note, media, annual recurrence. A month is stored as the 15th and a year as January 1, both at UTC midnight. |
| Recurrence | Annual only. Each year is a milestone of its own, sharing a `recurrence_id`, up to the end year chosen (three years ahead unless changed). |
| Chapters | Title, start, end or ongoing, their own colour, an optional category, and an explicit list of member milestones. The precision of the dates is not saved. Overlaps are allowed. |
| Categories | Seven built in, and the user's own. |
| Birth date | A setting, which can be empty. |
| Lives | Since 5.0 the app can hold several people's lives. The widgets show only the user's own. |
| Widget snapshot | Yes, pushed to native storage a second after a change and when the app goes to the background. It has one current chapter, no list of chapters and no freshness stamps, so it cannot serve this page as it is. |
| On this day | Past milestones on today's month and day. A month-precision one counts all month; a year-precision one never does. |
| Intents | Sync-borne creates from dayGLANCE and lastGLANCE, deduplicated by id. Nothing on the device: no provider, permission or automation receiver. |
| Links | A milestone opens through an extra on the app's activity. A chapter has no link. |
| Voice | No entry point. |
| Background refresh | None. The only worker redraws widgets. |

## Sizes

The hours are Claude's working time, with tests, docs and emulator checks. They are judged against
thingGLANCE joining the launcher (decisions 80 and 81): about 2,450 lines here and 1,650 there,
built in under a day. They leave out review, tablet checks and app releases.

| | Piece | Hours | Depends on | Main risk |
| --- | --- | --- | --- | --- |
| 1 | lifeGLANCE app side | 1 to 1.5 | Nothing | A write that arrives while the app is closed waits until it is opened |
| 2 | Launcher data | 0.75 to 1.25 | 1's contract, not its code | Dates and precision read wrongly, which every view would inherit |
| 3 | The page, its shell and the shared cards | 1 to 1.5 | 2, on demo data | Home is no longer the last page, which its index, the indicator and Back assume |
| 4 | A: year view | 1.5 to 2.5 | 3 | A sparse ring: most milestones are in other years |
| 5 | A: chapter cycling | 1 to 1.5 | 4 | Ticks and labels that read well from three months to twenty years |
| 6 | A: portrait and phone | 0.5 to 1 | 4 | Hub text on a small dial |
| 7 | B: tablet landscape | 1.5 to 2 | 3 | Labels colliding on the ribbon |
| 8 | B: portrait and phone | 1 to 1.5 | 7 | The same labels in a narrow column |
| 9 | Search chip and capture | 0.75 to 1.25 | 1, 2 | Past dates, which the quick-add grammar does not read |

| Choice | Hours |
| --- | --- |
| Shared by both: 1, 2, 3 and 9 | 3.5 to 5.5 |
| A complete | 6.5 to 10.5 |
| B complete | 6 to 9 |
| Both, each with its own phone layout | 9 to 14 |
| Moving from one to the other later | Only the second design: 3 to 5 for A, 2.5 to 3.5 for B |

A live test also needs a lifeGLANCE build with piece 1 in it on the device. Pieces 2 to 8 can be
built and looked at on demo data before that.

## What makes the designs harder than they look

- **Month and year dates look exact.** Drawn as stored, month milestones pile up on the 15th and
  year ones on January 1. Proposed: a month is a short soft arc (a bar on the ribbon) across that
  month. A year is not drawn on the year ring; on longer spans it covers its year.
- **Chapter dates do not say how precise they are.** The page shows them as month and year.
- **Colours are not always colours.** Custom categories and the app's chapter swatches are stored as
  CSS names such as `var(--purple)`, and a milestone keeps its old colour when its category is
  recoloured. The snapshot has to send the resolved hex, taken from the category.
- **Chapters have their own colour,** apart from their category's. The spec says category colour;
  the app draws the chapter's, and so should the launcher.
- **A yearly milestone floods On this day,** once for every past year. The page shows a series once.
- **A yearly series ends.** When the stored years run out, it leaves Coming up.
- **Titles are free text,** so "in year six of the ... years" will not read for every title.
  Proposed: "in year six of", then the title as written. With several current chapters, the one
  that started last, as the widget picks. With none, the age alone.
- **The app's On this day is a day early west of UTC.** It reads the stored date in local time; its
  widget reads the calendar date and is right. The launcher follows the widget's reading, and the
  app's is a small fix to make with piece 1. Found in the code, not yet seen in the app.
- **lifeGLANCE is landscape only,** so on a phone a tap through to it turns the screen.

## Design B on a phone

A vertical timeline: past above, future below, today centred, chapters as bands down the left edge.
Labels have the full width there, which is where the ribbon is weakest, and it reuses the ribbon's
scale and label rules. If A is built anyway, narrow windows can fall back to it for about 0.25 hours
instead of piece 8. If only B is built, that fallback would need A's pieces 4 and 6 and cost more.
