# Patch Tracker — Feature Guide

Version 0.1.18 · last updated 2026-12-13

Patch Tracker is an Android app for a local APA (American Poolplayers Association)
pool league. It keeps track of which patches each player has earned, whether the
patch was handed over on the spot or is still owed, and organizes everything by
session so a league rep can manage one round of play at a time.

This guide describes what the app does from a league rep's point of view. It is
kept current with every functional change to the app — if a screen behaves
differently than described here, this file is out of date and should be fixed.

This same guide is available **inside the app**: every screen has a **?** button
in the top bar that opens the help for that screen. Next to it, an **ⓘ** button
opens an About screen with the app name, version number, and a one-line description.

---

## The five tabs

The app has a bar of five tabs along the bottom:

| Tab | What it's for |
| --- | --- |
| **Patches** | The main screen — the list of patch awards, and where you add new ones. |
| **Players** | The league roster. |
| **Teams** | Teams, their division, and their rosters. |
| **Patch Types** | The catalog of patches that can be awarded. |
| **Sessions** | Managing the current session, exporting, and finishing sessions. |

---

## Patches

The Patches tab is the heart of the app. It lists every patch award, newest first.

### What a patch award is

One award entry records **one player earning one or more patches in a session**.
Each entry captures:

- The **player**
- The **session** (defaults to the current session)
- The **division** the player was in when they earned the patch (or "No division")
- The **date earned**
- One or more **patches**, each with its own status (see below)
- An optional **photo** of the player with their patches

Because a player can earn several patches in one night, a single entry can hold
several patches — you don't create a separate record for each one. Each patch on
the entry is still tracked independently.

### Awarded, Owed, or Raffle

Every patch on an award is one of:

- **Awarded** — handed to the player at the time.
- **Owed** — earned but not yet handed over. An owed patch can later be marked
  **Fulfilled** (with the date it was handed over) straight from the list.
- **Raffle** — the player took the Mini Mania raffle **instead of** the patch.
  Like Awarded, this is a final status — there's nothing left to fulfill later.

**Mini Mania is an add-on.** A player can enter the raffle instead of taking the
patch, or as well as taking it: on an awarded patch, tick **Also entered Mini
Mania raffle** and the patch stays **Awarded**, with a purple **Raffle** mark
beside it. Every raffle entry costs the player **$1**, collected as they opt in
— the form won't save a raffle entry until **Raffle $1 collected** is ticked.

### Adding and editing an award

The **+** button opens the add form. To find the player, start typing their name
or number — matching players appear as suggestions once you've typed a couple of
characters. Pick one to select them.

- **Division** is a dropdown of the divisions of the teams that player is on. If
  they're on one team, it fills in automatically; if they're on several, you pick.
  There's also a **"No division"** option for a player who isn't currently on a
  team (e.g. dropped from a lineup).
- **+ Add Another Patch** adds another patch to the same entry; the trash icon on
  a patch row removes it (an entry always keeps at least one patch). Each patch
  row picks its status — **Awarded at the time**, **Still owed**, or **Opted
  for Mini Mania raffle** (which means instead of the patch). An awarded patch
  can also be ticked **Also entered Mini Mania raffle**, and a raffle entry then
  asks for the **Raffle $1 collected** tick.
- You can add a **photo** of the player with their patches — either **Take Photo**
  with the camera or **Choose from Device** to pick an existing photo from your
  gallery. Once added, you can retake/re-choose or remove it.

Editing an existing award reopens the same form with everything pre-filled.

### Viewing and editing a photo

Tap a photo's thumbnail to view it full-size. From there, an **Edit** button opens
a simple crop-and-rotate editor:

- **Rotate** the photo 90° at a time.
- **Crop** by dragging the corner handles or dragging the selection itself; the
  area outside the selection dims to show what will be cut.
- **Save** keeps the cropped/rotated result on this award (the original capture
  is left untouched, so there's nothing to lose by experimenting).
- **Save to Photos** exports a copy of the current crop/rotate result to the
  device's own Photos/gallery app, independent of whether you also keep it on
  the award — handy for sharing a copy outside the app.

Viewing a photo is always available, even on a locked (finalized) award; editing
is not.

### Finding awards in the list

Above the list are filters that work together — pick any combination:

- **Session** — which session's awards to show.
- **Division**, **Player**, **Date Earned** dropdowns — narrow to a specific one.
- **Awarded / Owed / Raffle** chips — show only patches with that status; the
  **Raffle** chip shows every patch that entered the Mini Mania raffle,
  including the ones that took their patch as well.

The dropdown filters are *interdependent*: choosing one narrows the choices
offered by the others, so you only ever see combinations that actually exist.
The list is sorted by date earned (newest first), then division, then player name.

### Repeat awards

If a player earns the **same patch again in the same session and division**, the
later award is flagged with a gold **Repeat** badge, so a duplicate stands out at
a glance. Earning the same patch in a *different* division counts as a fresh
award, not a repeat.

Owed patches that were **carried over from a previous session** (see "Exporting
finalizes a session" below) don't count toward repeats in the session they land
in: they're never flagged themselves, and they don't turn a genuinely-new award
of the same patch into a repeat. Only patches actually earned in the current
session are compared against each other.

**The first award is free; a repeat costs the player $1.** If a player earns the
same patch again in the same session and division, the rep records that the $1 was
collected — the **$1 collected** tickbox on that patch in the award form, or the
**Collect $1** button on the Patches list, which appears on **any** unpaid repeat
even one already marked Awarded — and only then can the repeat be marked
**Awarded** (**Awarded at the time** in the form, or **Mark Fulfilled** from the
list). Until the $1 is recorded, those choices are blocked with a red reason, and
the repeat saves as **Owed** so it can be settled later; a repeat can never be
saved as Awarded while its $1 is uncollected. A paid repeat shows a quiet
**Paid** mark beside its **Repeat** badge. A repeat the player took the
raffle **instead of** pays nothing, and its fee controls are hidden — entering
the raffle as well as taking the patch does not waive the repeat's $1. The mark
travels with the patch line to the league sheet (`feePaid`), so it comes back on
a restored phone; a report written before this was added counts every repeat as
paid, while a phone still on an older app version records its repeats as unpaid.

### Sharing awards

The Patches list has a **selection mode** (the checklist icon in the top bar, or
long-press a row). Pick several awards and tap the share icon to bring up an
**editable preview** of the auto-generated summary — add anything you like before
sending, then tap **Share** to bring up the phone's normal share sheet. The award
photos are attached as images, and the (possibly edited) text is copied to your
clipboard so you can paste it as the caption. Each auto-generated summary line
shows the **player's name and their team** (the team they're on in that award's
division), followed by the patches — with each patch tagged **(repeat)** if the
player has earned it before in the same session and division, and/or
**(raffle)** if they entered the Mini Mania raffle (whether they took that patch
or not). Both tags can apply to the same patch. If the same patch appears more
than once on one award (e.g. the player received two of the same patch at
once), it's shown once with a **×N** suffix instead of being listed twice —
and if any of those N are themselves a repeat, the repeat tag gets its own
count of how many, e.g. **×3 (repeat ×2)** for three of the same patch where
only the first is the player's first award of it this session. For example:

> Ariel Lopez (Storm Breakers) — 8-Ball Clean Sweep
> Damian Aviles (ShotCallers) — 8-Ball Clean Sweep (repeat)
> Angel Ponce (Fantastic 8) — 8-Ball on the Break (repeat, raffle)
> Wild Bill Keister (Cue Crew) — 9-Ball on the Snap ×3 (repeat ×2)

(Posting to the league's Facebook group is the final manual step — pick the group
in the share sheet and paste the caption.)

### Locked awards

Once a session has been exported/finalized, its awards are **locked**: you can't
add, edit, or delete them, and the edit screen shows a locked banner. See
**Sessions** below.

---

## Players

The Players tab is the league roster. Each player has:

- **Name** — required.
- **Player Number** — required, exactly 5 digits, and unique. The app blocks
  saving if the number is blank, the wrong length, or already used by another
  player.
- **Phone number** and **email** — optional.

Opening a player shows a read-only summary with an **Edit Player** button. The
summary also lists:

- The **patches they've earned**, grouped by patch type with a "×N" count.
- The **teams** they're a member of.

A brand-new player opens straight into the edit form.

### Delete all players

The **red trash icon** in the top bar clears the whole roster in one step, for
starting a new season from a fresh import. It asks **"Delete all players?"**
first, naming how many players go, with **Delete** / **Cancel**.

- It deletes every player **and every patch record for those players** — the same
  as deleting one player does, for all of them at once.
- **Teams stay**, but they lose those players from their rosters. **Patch types
  and sessions stay**; the sessions are simply left with no awards.
- The award photos those records pointed at are deleted from the phone.
- It cannot be undone. Export a session first if its awards must be kept.
- Android shows the trash only while players exist; iPhone greys it out instead,
  so the toolbar does not move.

### Import players from a CSV

The **upload icon** in the top bar lets you bulk-add players from a CSV file
(handy for onboarding a whole roster at once). Pick the file and the app imports
every valid row, then shows a summary of how many were added and which rows were
skipped and why.

- Required columns: **name** and **playerNumber** (a 5-digit, unique number).
  Optional: **phoneNumber**, **email**. Column order and minor header spelling
  don't matter.
- Rows are skipped (not the whole file) when the name is missing, the number
  isn't exactly 5 digits, or the number is already used (in the app or earlier in
  the same file).

---

## Teams

A team has a **name**, a **division** (a 3-digit code), and up to **8 players**
drawn from the roster. Player slot 1 is the **team captain**.

- A **Division** dropdown at the top of the Teams list filters it to a single
  division (or **All Divisions** for the full list).
- Opening an existing team shows a read-only view (name, division, ordered player
  list with "— Captain" on the first slot) with an **Edit Team** button. A
  brand-new team opens straight into edit mode.
- **Division** must be exactly 3 digits.
- Each of the 8 player slots is a type-to-search picker. A player already used in
  another slot on this team, or already rostered on another team **in the same
  division**, won't appear as a choice — the app enforces one team per division
  per player.

### Delete all teams

The **trash icon** in the top bar clears the whole team list at the end of a
session, in one step. It asks **"Delete all teams?"** first, naming how many teams
go, with **Delete** / **Cancel**.

- It deletes every team **and its roster**. **Players and patch awards stay** —
  the roster is only a list of who plays on which team.
- It cannot be undone. Export your session first if you want a copy of it, and
  re-import the teams from a CSV file if you want them back.
- The button only appears while there are teams to delete.

### Import teams from a CSV

The **upload icon** in the top bar bulk-adds teams from a CSV file, with a
summary of what was added, skipped, and any warnings. **Import your players
first** — teams reference players by number, so the players must already exist.

- Columns: **name**, **division** (3 digits), and **player1**…**player8** holding
  the 5-digit **player numbers** of team members (player1 is the captain).
- A team is skipped if its name is missing, its division isn't 3 digits, or a team
  with the same name already exists in that division (so re-importing the same
  file won't create duplicates).
- Individual players are dropped with a warning (the team is still created) when a
  number isn't found in the app, or the player is already on another team in that
  division. Teams are capped at 8 players.

---

## Patch Types

The Patch Types tab is the catalog of patches that can be awarded. It comes
pre-loaded with the real APA patch catalog. The standard patches are shown as a
picture of the physical patch itself, photographed for the league's patch store
(the 9-ball patch for running a match to a 20-0 shutout is named simply
**20-0**). A patch with no picture yet is drawn as a coloured icon with a
small badge where relevant (such as a skill-level number), and a photo you
capture yourself always replaces either. Where there is only room for a tiny
icon — a patch-type picker or a list row — you get the coloured icon and its
badge instead of the picture, so patches with near-identical artwork (the
8-ball and 9-ball "I Beat a 7") stay easy to tell apart. 8-ball patches
are drawn in blue and 9-ball patches in green, so even the two Clean Sweeps,
which have no badge, stay distinguishable there.

- The catalog restores itself automatically — the standard APA patches can't be
  permanently lost.
- You can add your own **custom patch type** and take a **photo** of it, which is
  used as its icon.
- **No prices are kept in the app.** The league's prices live on its Google
  Sheet (the `Prices` tab), where each patch line is priced by the date it was
  earned. The app never asks for a price and never shows money.
- The **standard APA patches keep their names**. Editing one can change its photo,
  but its name stays fixed: the catalog refills itself by name, so renaming one
  would make the original name come back as a duplicate on the next launch.
  Custom patches you add are yours and can be renamed.

---

## Sessions

A **session** is a round of league play. The app always has one **current
session**, and new patch awards default to it.

The Sessions tab lets you:

- **Start a new session** — the new one becomes the current session.
- **Rename** a session.
- **Set** a different session as current.
- **Clear Patches for This Session** — bulk-remove all of that session's awards,
  **including any patch still owed**, once it's finished. It cannot be undone: only
  a `.zip` backup brings the awards back, and exporting first is what carries owed
  patches forward into the current session.
- **Export** a session to a self-contained backup **`.zip`** (all its data plus
  photos, and no prices) through the phone's file picker.
- **Review a backup** — reopen a previously exported `.zip` read-only, without
  touching the live data. **Nothing can be restored or re-sent from a review** — it
  is only a viewer.
- **Sync now** — send a finalized session's patch lines to the league's online
  report, if the owner has set one up (see below).

### Where costs live

The app shows no money at all. Costs are calculated on the league's **Google
Sheet**: its `Prices` tab prices each patch, and its Report tab totals the lines a
session uploads, pricing each line by the date it was earned. That is why syncing a
session is what feeds the totals — and why a phone that has never been set up to sync
still tracks patches but no spend.

### Exporting finalizes a session and carries owed patches forward

Exporting a session also **finalizes** it. A finalized session's awards are locked
from any further add/edit/delete, and it drops out of the session picker when
adding new awards. Finalizing is also the only way to unlock **deleting** a
session — **except the current session, which can never be deleted**, finalized
or not.

When you export/finalize a session, the app tidies up its patches automatically:

- **Patches already awarded** (handed over on the spot, an owed patch you've
  since marked fulfilled, or one where the player took the Mini Mania raffle
  instead of the patch) are **cleared** — they've served their purpose, and the backup you
  just saved keeps the full record.
- **Patches still owed** **carry over to the current session**, so the league
  doesn't lose track of what it still owes players. They appear there as Owed,
  dated before the current session started (the day they were originally earned),
  ready to Mark Fulfilled when handed over. Because they're dated earlier, they're
  treated as leftovers from before and don't count toward Repeat flagging in the
  session they carry into (see "Repeat awards" above).

Exporting also quietly cleans up any award photo files left behind on the device
that nothing points to anymore (e.g. a photo replaced by a retake, or a capture
that was never saved) — this is routine housekeeping with no effect on any photo
still attached to an award.

Because owed patches move into the **current** session, you export the *old*
session **after** you've started the next one. If you try to export the session
that's still marked current, the app stops you with a reminder to start (or set)
the next session first — otherwise the owed patches would have nowhere to go.

---

### Syncing to the league report

If the league owner has set up the online report and given this phone a token,
**any** session's screen shows a **Sync now** button — the same on Android and on
iPhone/iPad — so you can keep the league up to date during the night, without
finishing the session first.

- **Only what changed is sent.** Sync now sends the session only when something
  changed since that session's last successful sync; with nothing changed the
  button says **Nothing to sync** and sends nothing. A new award, an edit to one
  (its patch, date earned, division, status or raffle choice, or a repeat's $1
  marked), or deleting an award readies the session again — and only a successful
  upload marks it sent, so a failed tap leaves it waiting.
- **Exporting prepares the upload.** Exporting a session also gets its upload
  ready, so you can export now and sync later. The prepared upload waits on the
  phone until it succeeds and survives closing the app.
- **Who is reporting is set once.** The rep fills in **Your player number** (the
  same 5-digit number they have on the roster), **Your name on the report** and
  **Your divisions** in Settings (Android) or under League Reporting (the gear on
  the iPhone/iPad Sessions tab). The divisions are one comma-separated field, up
  to 10 codes, so a rep who covers several divisions — the owner's case
  is five — reports all of them with the one token they already have. Each upload
  then says who it is from, so the league report labels that rep's own tab from it
  (like `Dana (#12345) · 012, 034`), and the tab is still one per rep and
  division. The player number is what keeps two reps with the same name apart.
  Leave the name blank to use the name the league owner set for the phone's token.
  A session screen shows the identity it is reporting as before you send it, and
  won't send if the name is over 40 characters, the number is not 5 digits, a
  division is not 3 digits, or more than 10 divisions are listed, saying which one
  is wrong — because the league report rejects the whole upload over any of them.
  Number and divisions take only digits (5 and 3), so most typos can't be typed.
- **A division fills in awards logged without one only when there is exactly one.**
  A rep who declares one division gets today's fallback exactly. A rep who declares
  several does **not** have their awards guessed into one of them: an award logged
  with no division stays division-less (on the `… · no division` tab), and exporting
  warns first, naming those awards, so a division can still be added before the
  session is locked. The warning never stops the export — **Export anyway** proceeds.
- **What is sent:** player numbers, divisions, dates earned, patch names, each
  patch's status (awarded / owed / raffle instead of the patch), whether the
  patch also entered the Mini Mania raffle, and the rep's own name and divisions.
  **Not sent:** player names, phone numbers, emails, photos — and never prices.
- **Safe to retry.** Syncing the same session twice replaces its rows in the
  report instead of adding a second copy, so a retry can't double the totals.
- **If it fails,** the app says why (no connection, wrong report URL, or the
  report refusing the upload) and the upload stays waiting. Nothing is lost.
- **Afterwards** it tells you how many patch lines went up, and names any patch
  the league hasn't priced yet — that's the owner's to-do list, not a problem on
  the phone.
- **Syncing never finishes the session.** A tap during league night sends the
  patches logged so far, and every later tap replaces those rows with the newer
  count. Exporting is still what locks the session, and the export's final upload
  replaces the night's rows with the complete session. The league report shows a
  running count, so a night's total can still change until the session is
  exported.
- **Voids and division fixes belong to the final upload.** A re-sync renumbers the
  lines, so a `rowKey` copied from an unfinished session can point at a different
  line later; add voids and fixes after that session's final upload.
- **An empty session has nothing to send.** The button appears once at least one
  patch has been logged, or once that session has been synced before (which is
  how a rep who removed every patch clears its rows).
- **Nothing is ever uploaded on its own.** It is always a tap, never a background
  job or an upload triggered by an edit. If the report URL and token aren't set,
  everything stays on the device.

### Restoring after losing the phone

The league's sheet keeps what each phone has sent, so a replacement phone can
pull it back:

- **Restore from the league report** in Settings (Android) or under League
  Reporting (the gear on the iPhone/iPad Sessions tab). It brings back every
  session that phone sent, with its awards and patch lines; the newest becomes
  the current session unless one already is.
- **Only what was last synced comes back.** Patches logged after the last tap of
  Sync are gone with the phone. Player names, award photos and prices were never
  uploaded, so those are yours to redo — each player comes back as their roster
  number, ready to rename.
- **Which repeats were paid comes back with them** (the sheet's `feePaid` column),
  so an awarded repeat is still awarded and an unpaid one can still be settled. A
  report written before this was added counts every repeat as paid.
- **It only adds.** A session already on the phone is left exactly as it is, so
  running a restore twice adds nothing.
- **A session you deleted comes back.** Deleting removes the phone's copy only;
  the league's Report still counts that session, so a restore returns it.
- **Your name, number and divisions come back too**, filling only the fields you
  haven't typed on the new phone.
- **The owner must reissue your token** for that same rep (`reissueRepToken`);
  a brand-new rep token would find none of your old rows, and the restore would
  have nothing to add.

---

## Settings

The **gear icon** opens Settings — on Android it's on the Patches tab, on
iPhone/iPad it's on the Sessions tab:

- **Store new award photos on SD card** — when the device has a removable SD
  card, this switch sends newly captured/edited award photos there instead of
  the phone's internal storage, useful for a device that's short on internal
  space. It's Android-only. Existing photos aren't moved when you toggle it —
  only new photos taken or edited afterward use the new location. If the switch
  is on but no card is currently in the device, new photos quietly fall back to
  internal storage rather than failing.

- **League Reporting** — the **Report URL** and **this device's token**, both
  supplied by the league owner. With both filled in, any session can be sent to
  the league's online report with **Sync now**, final or still in progress (see
  "Syncing to the league report" above). The token identifies this phone — one per rep, never a shared
  one — and is stored only on this device. Below them, **Your divisions** is a
  comma-separated list of up to 10 codes (Android), so one token covers every
  division the rep reports for. Leave the URL and token blank to keep everything
  local: nothing is ever uploaded.

---

## Data & backups

- All data lives on the device unless a report URL and token are set and you tap
  **Sync now** (see "Syncing to the league report" above) — nothing is ever
  uploaded on its own.
- The backup/restore paths are per-session **Export** and **Review** described
  above, plus **Restore from the league report** (see "Restoring after losing the
  phone"). Exporting a session is how you preserve a completed round, and a
  replacement phone pulls back the sessions the sheet last received.
