# GLANCElauncher: the lifeGLANCE screen (exploration spec)

Dec 18, 2026. A third launcher page, to the right of Home, built around lifeGLANCE. Two
candidate designs are described below. **This spec is for estimating, not building yet:** the
first task is a report on how much work each piece is (see "What I want back").

Design mockups (tablet landscape, 1280 x 800) exist for both on a Claude Design canvas:
"A · Life Dial" and "B · Horizon". The descriptions below are the source of truth; the
mockups only show the intent.

## Why

Home is today (the Day Dial). Planning, a swipe left, is this week and month. The new page, a
swipe right, is the long view: the chapters and milestones of a life. Swiping left to right
reads as zooming out: week, day, life. It should feel slower and more contemplative than the
other two pages: more space, more of the Lora serif, fewer numbers, and no counters that
demand action.

## Shared by both designs

**Page.** A third pager page to the right of Home, on every window class. Home stays the
default page and where the Home button and Back return. No change to the planning page.

**Data shown** (all from lifeGLANCE):

- The user's age (lifeGLANCE already shows "52 y.o.", so the birth date is in its settings).
- Chapters: title, category colour, start, end or ongoing.
- Milestones: title, date (with whatever precision lifeGLANCE stores: day, month, year),
  category colour, past or future, recurring or not.
- Derived: the current chapter(s) and how long they have run; days left in the year; next
  birthday.

**Column or cards** (both designs carry these, laid out differently):

- **On this day**: milestones from today's month and day in earlier years, with "N years ago,
  you were NN". lifeGLANCE has an "on this day" feature; reuse its rules.
- **Coming up**: the next few future milestones, recurring ones included, with countdowns.
- **Recently**: the last one or two past milestones.
- Tapping any milestone or chapter deep-links into lifeGLANCE at that item.

**Capture.** The search bar gains a third chip, lifeGLANCE, alongside dayGLANCE and lastGLANCE.
With it selected, a sentence creates a milestone ("saw Tool, Ball Arena, tonight"). The mic
works the same way as for dayGLANCE if lifeGLANCE has a voice entry point; if not, say so.

**Hiding milestones (deferred).** A per-milestone or per-category "show on launcher" flag,
default shown. Not in the first build. Note whether the snapshot design leaves room for it.

## Design A: Life Dial

The Home layout mirrored: a large dial with a column beside it (landscape), or the dial over
the column (portrait and phone). Its advantage over B is that it works in portrait and on
phones with no redesign, exactly as the Day Dial does.

**Default view: the current year.** The ring is January to December, January at the top,
clockwise, with month labels and ticks. A year is a true cycle, so recurring milestones land
in the same spot every year.

- Chapters active during the year draw as bands around the ring: solid where lived, dashed
  ahead of today for ongoing ones. Concurrent chapters stack as concentric lanes, using the
  same lane packing the Day Dial uses for overlapping blocks (`IntervalLanes`).
- Milestones are dots on the ring: filled when past, hollow when ahead, the most recent one
  emphasised. Category colours as in lifeGLANCE.
- The needle points at today.
- The hub: age ("52 YEARS OLD"), the year in Lora, a divider, the current chapter in italic
  serif with its running length, and "N days left in the year".

**Chapter cycling** (replaces any Life or Decade view). The hub's chevrons, as on the Day
Dial, step from the year view through the user's chapters, most recent first, and back.

- In a chapter view the ring runs from the chapter's start (at the top) to its end, linear
  rather than cyclic. The ring rescales per chapter: a five-year chapter and a three-month one
  both fill it. Tick and label density adapts to the span (years, months or weeks).
- An ongoing chapter runs from its start to today, the needle near the top as the leading
  edge, or to a soft dashed horizon past today. Code: propose one.
- Milestones inside the chapter's span are the dots. Other chapters overlapping it draw as
  quieter inner lanes.
- The hub shows the chapter's title, its dates and length, and the age span ("ages 47 to 52").

**Module.** Assess whether the Life Dial belongs in `:daydial` (sharing geometry, lanes,
needle, hub layout) or in its own module that depends on shared pieces. It never writes data
except through callbacks, like the Day Dial.

## Design B: Horizon

No dial. Tuned for tablet landscape.

- A large serif sentence at the top: "Monday, November 2. You are 52, in year six of the bdo
  years." with a smaller line under it (days left in the year, next birthday).
- A horizontal ribbon, roughly 18 months either side of today: the past fading out on the
  left, a TODAY line, the future to the right. Chapters as bands along the bottom, milestones
  as labelled dots above (filled past, hollow future), year labels on the axis.
- Three cards below: On this day, A year ago (the nearest milestone to this date last year),
  Next.

**Portrait and phone are the open problem.** Options to assess: a vertical timeline (past
above, future below, today centred), or falling back to Design A on narrow windows. Estimate
whichever you recommend, and say why.

## Data: lifeGLANCE joins the launcher

The same pattern as dayGLANCE and lastGLANCE (SPEC.md, "Real data"), a third time:

- `buildLauncherSnapshot` in lifeGLANCE's JS, pushed on the same triggers as its widget
  snapshot if it has one: the birth date, chapters, milestones, categories, and `meta` with
  `updatedAt`, `checkedAt` and `syncedAt` as the other two apps now carry.
- A read-only `LauncherProvider` at `content://<lifeGLANCE package>.launcher/<collection>`.
- `com.lifeglance.permission.LAUNCHER` (or the matching package name), `signature|knownSigner`
  over the launcher's certificates, as in the other two apps.
- A `LauncherIntentReceiver` for `CREATE` (a milestone), idempotent on the client id.
- `GlanceRepository` gains milestones, chapters and the birth date; `FakeRepository` gains
  seeded lifeGLANCE data for demo mode; the header's data status covers a third app.
- Freshness matters least here: milestones change rarely. Note whether lifeGLANCE needs the
  REFRESH and heartbeat work at all, or whether the snapshot as of the last app run is enough.

First, report what lifeGLANCE already has: its data model for chapters and milestones (date
precision, recurrence, categories), any widget snapshot or native bridge, any automation
intents, a voice entry point, and its "on this day" rules.

## Not in scope

Editing chapters or milestones on the launcher beyond capture; the hide-from-launcher flag;
the "weeks of your life" grid (possible later as an opt-in card); iOS.

## What I want back

An estimate before any building, broken into these pieces, each with a rough size (days of
work), what it depends on, and the main risk:

1. lifeGLANCE app side: snapshot, provider, permission, receiver.
2. Launcher data: repository, parser, fake data, the third app in the data status.
3. The third pager page and its shell (both designs need it).
4. Design A, year view.
5. Design A, chapter cycling.
6. Design A on tablet portrait and phone.
7. Design B on tablet landscape.
8. Design B on portrait and phone, with your recommended approach.
9. The lifeGLANCE chip and milestone capture in search, and voice if available.

Also: which pieces are shared between A and B, so the cost of building both, or switching
later, is clear; and anything in lifeGLANCE's data that makes either design harder than it
looks here. Record the estimate and any decisions in README.md as usual. Do not build yet.
