# Patch Tracker — first steps

This guide shows you how to use Patch Tracker. It is written for a league rep who
has never used the app before. You do not need to know anything about computers.

The app has an Android version (for Android phones and tablets) and an iPhone and
iPad version. Both work the same way. Where they differ, this guide says so.

**What you need:**

- A phone or tablet with Patch Tracker on it. To install it, read
  [`tester-install.md`](tester-install.md).
- Two things from the league owner, if you will send your sessions to the league:
  - a **report link** (a long internet address)
  - your **device token** (a long code)

  Part 7 shows where to type them. If the owner has not given you them, you can
  still use the app. Nothing will be sent anywhere.

**About the pictures:** the Android pictures are screenshots of the app. Three of
them (11, 12 and 15) come from the real Settings screen with the rep's own link,
token and name painted out and made-up values written in, so no real key is shown.
The iPhone pictures come from a test that the build machine runs on an iPhone
simulator, so no Mac is needed. Ten of the fifteen are in place; the other five
(01, 07, 12, 13 and 14) still have a short note in their place, and
[`screenshots/README.md`](screenshots/README.md) says why. Every picture is listed
there, with what it must show.

---

## Contents

1. [Open the app](#1-open-the-app)
2. [Add your players](#2-add-your-players)
3. [Add your teams (if you want to)](#3-add-your-teams-if-you-want-to)
4. [Start a session](#4-start-a-session)
5. [Record a patch](#5-record-a-patch)
6. [Hand over a patch later](#6-hand-over-a-patch-later)
7. [Add the report link and device token](#7-add-the-report-link-and-device-token)
8. [Send your session to the league](#8-send-your-session-to-the-league)
9. [Finish a session and export a copy](#9-finish-a-session-and-export-a-copy)
10. [Get your sessions back on a new phone](#10-get-your-sessions-back-on-a-new-phone)
11. [If something goes wrong](#11-if-something-goes-wrong)

---

## 1. Open the app

Tap the **Patch Tracker** icon.

![Android: the Patch Tracker icon in the phone's search](screenshots/app-android-01-icon.png)

> **iPhone picture not taken yet:** `app-ios-01-icon.png` — the same icon.

The app opens on the **Patches** screen. There is a bar of five tabs along the
bottom:

| Tab | What it holds |
| --- | --- |
| **Patches** | Every patch you have recorded. This is the screen you use most. |
| **Players** | Your league players. |
| **Teams** | Teams, their division, and who is on them. |
| **Patch Types** | The patches you can give out. They are already filled in. |
| **Sessions** | One session is one run of play. You start a new one here. |

![Android: the Patches screen and the five tabs](screenshots/app-android-02-five-tabs.png)

![iPhone: the same screen](screenshots/app-ios-02-five-tabs.png)

The **+** button is at the bottom right on Android and at the top on iPhone. Both
open the same screen.

At the top of the **Patches** screen there are three small marks: a **gear** (⚙),
a **?** and an **ⓘ**.

- The **gear** opens Settings. Part 7 uses it.
- The **?** opens the help for the screen you are on.
- The **ⓘ** shows the app name and version.

---

## 2. Add your players

1. Tap **Players**.
2. Tap the **+** button, at the bottom right.
3. In **Player Name**, type the player's name.
4. In **Player Number**, type their number. It must be exactly 5 digits.
5. You can fill in **Phone Number** and **Email Address** if you want. These stay
   on your device and are never sent to the league.
6. Tap **Save**.

![Android: the players you have added](screenshots/app-android-03-players.png)

![iPhone: the Players tab](screenshots/app-ios-03-players.png)

![Android: the Add Player form, filled in](screenshots/app-android-04-add-player.png)

![iPhone: the same form, filled in](screenshots/app-ios-04-add-player.png)

**Many players at once:** the Players tab has an upload button at the top (a page
with an arrow). It reads a CSV file, so you do not have to type the whole roster.
The app tells you which rows it skipped and why.

---

## 3. Add your teams (if you want to)

You do not have to add teams. But if you do, the app fills in a player's division
for you when you record a patch.

1. Tap **Teams**.
2. Tap the **+** button, at the bottom right.
3. In **Team Name**, type the team name.
4. In **Division**, type the division. It must be exactly 3 digits.
5. Under **Players**, type a name in **Player 1 (Captain)** and tap the player when
   they appear. Do the same in the lower slots. The first slot is the captain.
   You can leave the other slots empty.
6. Scroll down and tap **Save**.

![Android: a saved team](screenshots/app-android-05-team.png)

![iPhone: a saved team](screenshots/app-ios-05-team.png)

A saved team shows its division and its players, with **— Captain** beside the
first one. Tap **Edit Team** to change it.

A team is not part of a session. The app keeps your teams from one session to the
next. When a session is over, you can delete every team in one step. Part 9 shows
how.

---

## 4. Start a session

A **session** is one run of play, for example one league night or one whole
season. Every patch you record goes into a session.

1. Tap **Sessions**.
2. Tap the **+** button, at the bottom right.
3. In **Session name**, type a name, for example `Fall 2026`.
4. Tap **Save**. This session is now the current one.

![Android: the Sessions tab with a current session](screenshots/app-android-06-sessions.png)

![iPhone: the Sessions tab](screenshots/app-ios-06-sessions.png)

A new patch award goes into the current session unless you pick another one.

---

## 5. Record a patch

1. Tap **Patches**.
2. Tap the **+** button, at the bottom right. The **Add Patch Award** screen opens.
3. In **Player**, type the first letters of the player's name or their number, then
   tap the player when they appear.
4. Check the **division**. If the player is on one team, the app fills it in. If
   they are on two teams, tap it and pick one. If they are on no team, it says
   **No division**.
5. **Date Earned** shows today. Tap **Change** if the patch was earned on another
   day.
6. Tap **Patch** and pick the patch. Tap **+ Add Another Patch** if the player
   earned more than one patch that night.
7. For each patch, pick one of the three choices:
   - **Awarded at the time** — you gave the patch to the player.
   - **Still owed** — the player earned it, but you will give it later. If you
     have already given it, tick **Since fulfilled** and set **Fulfilled Date**.
   - **Opted for Mini Mania raffle** — the player took the raffle instead.
8. You can take a **photo** of the player with their patches: tap **Take Photo** or
   **Choose from Device**. The photo stays on your device.
9. Scroll down and tap **Save**.

![Android: the Add Patch Award screen, filled in](screenshots/app-android-07-add-award.png)

> **iPhone picture not taken yet:** `app-ios-07-add-award.png` — the same screen.

The new award is at the top of the **Patches** list. A patch that is still owed
shows an **Owed** mark and a **Mark Fulfilled** button.

![Android: an owed patch in the list](screenshots/app-android-08-owed-row.png)

![iPhone: an owed patch in the list](screenshots/app-ios-08-owed-row.png)

The four buttons above the list, **All**, **Awarded**, **Owed** and **Raffle**,
show only the patches with that status.

**Two rules about money:**

- The first time a player earns a patch, it costs nothing.
- If the same player earns the **same patch again in the same session and
  division**, that second one is a **repeat** and costs the player **$1**. The
  list shows a gold **Repeat** mark.
- You must tick **$1 collected** before the app lets you mark that repeat as
  awarded. If you have not collected the $1 yet, save it as **Still owed**. Later
  you can tap **Collect $1** on the list, and then **Mark Fulfilled**.
- Entering the Mini Mania raffle also costs **$1**. The app will not save a raffle
  entry until you tick **Raffle $1 collected**.

The app never shows money totals. The league's Google Sheet adds them up.

---

## 6. Hand over a patch later

When you give a player a patch you owed them:

1. Tap **Patches**.
2. Tap **Owed** above the list, so only the owed patches show.
3. Tap **Mark Fulfilled** on that row.

The app records **today** as the day you handed it over. The row stops saying
Owed and shows **Awarded** instead. There is no question to answer.

![Android: the same rows after marking one fulfilled](screenshots/app-android-09-fulfill.png)

![iPhone: the same rows, all handed over](screenshots/app-ios-09-fulfill.png)

If you handed it over on a different day, open the award, tick **Since fulfilled**
and set **Fulfilled Date**, then tap **Save**.

---

## 7. Add the report link and device token

You only do this once on each device. You need the two things the league owner sent
you.

**What they are**

- The **report link** is a long internet address. It starts with
  `https://script.google.com/` and ends with `/exec`. Copy the whole thing.
- The **device token** is a long code, like a password. It tells the league which
  rep you are. **Keep it private.** Do not share it, and do not put it in a group
  chat.

**On an Android phone or tablet**

1. Tap the **Patches** tab.
2. Tap the **gear** (⚙) at the top right. This is the only tab with a gear.

   ![Android: the gear at the top of the Patches screen](screenshots/app-android-10-gear.png)

3. Scroll down to the **League Reporting** heading.
4. Tap **Report URL** and paste the link.
5. Tap **This device's token** and paste the code.
6. Under the same heading, fill in **Your player number** (your own 5-digit
   number), **Your name on the report** and **Your divisions**, for example
   `012, 034`.
7. Tap the **X** at the top left to close. The app saves as you type.

![Android: the League Reporting boxes, empty](screenshots/app-android-11-reporting-empty.png)

![Android: the same boxes with a made-up link and token](screenshots/app-android-12-reporting-filled.png)

The second picture uses a made-up link and a made-up token. Your real ones look
longer.

**On an iPhone or iPad**

1. Tap the **Sessions** tab.
2. Tap the **gear** (⚙) at the top right. The **League Reporting** page opens.
3. Tap the top box (it shows `https://script.google.com/macros/s/…/exec` as a
   hint) and paste the link.
4. Tap **This device's token** and paste the code.
5. Under **Who is reporting**, fill in your player number, your name and your
   divisions.
6. Tap **Done**.

![iPhone: the gear on the Sessions tab](screenshots/app-ios-10-gear.png)

![iPhone: the League Reporting boxes, empty](screenshots/app-ios-11-reporting-empty.png)

> **iPhone picture not taken yet:** `app-ios-12-reporting-filled.png` — the same
> boxes with a made-up link and token typed in.

**Notes**

- If these two boxes are empty, everything stays on your device. Nothing breaks.
- One token belongs to one rep. If two reps share a token, their patches land on
  the same tab, and the league cannot tell them apart.
- The app checks your name, number and divisions before it sends anything. If one
  is wrong, it shows a red line and greys out the send button.

---

## 8. Send your session to the league

You can send during the night, and again at the end. Sending never locks the
session.

1. Tap **Sessions**.
2. Tap the session you want to send.
3. Tap **Sync now**.
4. The app says how many patch lines went up, for example
   `Uploaded 12 patch lines.`

![Android: a session with Export Backup and Sync now](screenshots/app-android-13-sync.png)

> **iPhone picture not taken yet:** `app-ios-13-sync.png` — the same screen.

**Good to know**

- The button says **Nothing to sync** when nothing has changed since the last
  send. That is normal.
- Sending the same session twice does not double anything. The league's sheet
  replaces its copy of that session.
- If the send fails, the app says why and keeps the work waiting. Try again later.
- The app sends patch names, player numbers, divisions, dates and status. It does
  **not** send player names, phone numbers, emails or photos.
- The line under **Sync now** shows who you are reporting as, for example
  `Reporting as Dana (#12345) · 012`. Check it before your first send.

---

## 9. Finish a session and export a copy

Do this **after** you have started the next session. Patches you still owe move
into the new session, so they are not lost.

1. Tap **Sessions**.
2. Tap the session that has finished.
3. Tap **Export Backup**.
4. Pick where to save the file. Keep it — it is a full copy of the session.
5. The app locks the session. You can no longer edit its patches.

![Android: the Export Backup button](screenshots/app-android-14-export.png)

> **iPhone picture not taken yet:** `app-ios-14-export.png` — the Export button.

After the export, the app's own copy of the session is ready to send. Tap
**Sync now** to send the finished version.

**Clear the teams before the next season**

Teams are not part of a session. The app keeps them, so you can use the same
teams again next season. When the session is over, delete them in one step, so the
next season starts with an empty list:

1. Tap **Teams**.
2. Tap the red **trash** button at the top right. On Android it shows only while
   the app has teams. On iPhone it stays in place but is grey until a team exists.
3. The app asks **Delete all teams?** and tells you how many teams it will
   delete.
4. Tap **Delete**. Every team and its player slots go.

Your players, their patches and the patch types stay. Only the teams and who is on
them are deleted. If you are not sure, tap **Cancel**. Nothing is deleted until
you tap **Delete**.

This deletes **every** team, not only the teams of the session you just finished.
If you want to keep a team, do not tap **Delete**.

**Delete the players when you start a new roster**

The roster is not part of a session either, so the players stay for next season.
When you begin a season with a new roster, clear the old one in one step:

1. Tap **Players**.
2. Tap the red **trash** button at the top right. As on the Teams tab, Android
   shows it only while players exist, and iPhone keeps it grey until one does.
3. The app asks **Delete all players?** and tells you how many players it will
   delete.
4. Tap **Delete**.

This deletes more than the teams reset does: **every player, and every patch
record for those players**. The teams stay, but they lose those players. Patch
types and sessions stay. **Export the session first** if its patches must be
kept — the app cannot bring them back.

---

## 10. Get your sessions back on a new phone

If you lose your phone, or move to a new one, the league's report can give your
sessions back.

1. Ask the league owner for a new token for **the same rep**. Do not ask for a new
   rep.
2. Put the report link and the new token into the app (part 7).
3. On Android, tap the gear on the **Patches** tab. On iPhone, tap the gear on the
   **Sessions** tab.
4. Tap **Restore from the league report** and wait.
5. The app adds the sessions the report holds. The newest one becomes current.

![Android: Restore from the league report](screenshots/app-android-15-restore.png)

![iPhone: Restore from the league report](screenshots/app-ios-15-restore.png)

Restore only **adds** sessions you do not already have. It never deletes
anything. Photos do not come back, because photos never leave the old phone.

---

## 11. If something goes wrong

| What you see | What to do |
| --- | --- |
| The send button is grey and a red line appears under the League Reporting boxes | The name is over 40 characters, the player number is not 5 digits, a division is not 3 digits, or you listed more than 10 divisions. Fix it and try again. |
| `Couldn't reach the league report` | Check the phone has internet. Check the report link is the whole address and ends with `/exec`. |
| `The league report rejected this upload (unknown_token)` | The code is wrong or was replaced. Ask the owner for the current token. |
| `Nothing to sync` | Nothing has changed since the last send. This is normal. |
| The send says it worked, but the league's sheet shows nothing new | Tell the owner. Do not send again and again. |
| You cannot edit a patch | Its session was exported and is locked. That is on purpose. |
| The iPhone app stops opening after a few days | Test builds stop after 7 days. Sign it again with Sideloadly. See [`tester-install.md`](tester-install.md). |

If nothing here helps, send a screenshot of the message to the league owner, and
say what you tapped just before it.

---

## Pictures in this guide

The pictures live in [`screenshots/`](screenshots/). Each one is named for the
phone it came from, `app-android-NN-…` or `app-ios-NN-…`, so the two versions can
sit side by side. The list of pictures still to take, and what each must show, is
in [`screenshots/README.md`](screenshots/README.md).

**A printed copy:** [`getting-started.pdf`](getting-started.pdf) is this guide as
an A4 manual, with each step's Android and iPhone pictures side by side. After a
change to this file or to a picture, rebuild it with
`python docs/build-manual.py`.
