# Patch Tracker — tester install guide

Patch Tracker records the patches APA pool-league players earn: who earned what,
in which session, and whether the patch was handed over or is still owed.

New to the app? Read [`getting-started.md`](getting-started.md) after you install.
It walks through your first league night, step by step, with pictures.

This page has the install steps for the current test build, which is **v0.1.18**
(Android `versionCode` 11, iPhone build 11). It is rewritten for each new build.

**The files on the v0.1.18 release page are older than the newest test build.**
They work, but they were made before the red **trash** button on the **Teams** tab
that clears all the teams at the end of a session. Ask the league owner for the
newest file instead. Each section below says how. Thanks for trying it.

---

## Android phone or tablet

You need the APK file: **`patch-tracker-v0.1.18.apk`**.

**Use the newest build, not the release file.** The APK on the **v0.1.18** release
page is the **older** build. It still works, but it does not have the red **trash**
button on the **Teams** tab. Do not install that release file if you want the new
button.

Ask the league owner for the newest `.apk` file. The owner builds it and sends it
to you. Its name is `patch-tracker-v0.1.18.apk`, which is the same name as the old
file, so check it after you install:

1. Open the **Teams** tab and look for a red **trash** button at the top right.
2. If the trash button is there, this is the newest build. Tap the button and then
   **Cancel** — nothing is deleted.
3. If there is no trash button, this is the older build. Ask the owner for the new
   file.

1. Put the APK file on the phone or tablet. For example, send it to yourself by
   email and save the attachment.
2. Tap the file. You can also find it in the notification tray, or in
   **Files → Downloads**.
3. Android may say it cannot install apps from this place. Tap **Settings** in that
   message, turn on **Allow from this source**, then tap the file again.
4. Tap **Install**.
5. If Google Play Protect says the app was not scanned, tap **More details** and
   then **Install anyway**. Test builds are not in the Play Store, so this warning
   is normal.
6. Open **Patch Tracker**.

**Data:** this build installs over v0.1.17 without an uninstall, and keeps all
sessions, players and awards. Later builds install the same way.

---

## iPhone or iPad

The iPhone build is **unsigned**. It will not open until you sign it with an Apple
ID.

**Use the newest build, not the release file.** The iPhone file on the
**v0.1.18** release page is the **older** build. It still works, but it does not
have the red **trash** button on the **Teams** tab that clears all the teams at the
end of a session. Do not install that release file if you want the new button.

Ask the league owner for the newest `.ipa` file. The owner downloads it from the
build machine and sends it to you. Its name is `PatchTracker-0.1.18-b11.ipa`,
which is the same name as the old file, so check it after you install:

1. Open the **Teams** tab and look for a red **trash** button at the top right.
2. If the trash button is there, this is the newest build. Tap the button and then
   **Cancel** — nothing is deleted.
3. If there is no trash button, this is the older build. Ask the owner for the new
   file.

The newest file needs **iOS 17 or later**. You also need:

- a Windows or Mac computer
- a cable that carries data, not a charge-only cable

1. On the computer, install **Sideloadly** from <https://sideloadly.io>. On
   Windows, also install **Apple Devices** (or iTunes) from the Microsoft Store.
2. Connect the iPhone by cable. If the phone asks, tap **Trust** and type the
   passcode.
3. Drag the `.ipa` file into the Sideloadly window. Type your **Apple ID** in
   **Apple Account** and tap **Start**.
4. Type the Apple ID password. If the account uses two-factor login, type the
   code that Sideloadly asks for.
5. When Sideloadly says **Done**, open the phone's
   **Settings → General → VPN & Device Management**. Tap your Apple ID under
   **Developer App**, then tap **Trust**.
6. On iOS 16 or later, turn on **Settings → Privacy & Security → Developer
   Mode**, restart the phone, and tap **Turn On** when it asks.
7. Open **Patch Tracker**.

### The 7-day rule

A free Apple ID signs an app for **7 days**. After that the app stops opening.
To use it again, do steps 1–5 again with the same `.ipa` file. The app's data
stays on the phone; only deleting the app removes it.

A paid Apple Developer account signs for **1 year**. With a paid account, add the
phone's UDID to the account first, or the signed app will not install.

---

## If it does not install

| What you see | What to do |
| --- | --- |
| Android: nothing happens when you tap the file | The file is still copying to the phone, or **Allow from this source** is still off. Check step 3. |
| Android: **App not installed** | An older copy was signed with a different key. Uninstall the old copy, then install again. Uninstalling deletes the app's data. |
| Android: the file opens as a zip or a text file | You tapped the wrong file. Ask the owner for the `.apk` again. |
| iPhone: **Unable to install** | Trust the developer profile (step 5). Check that **Developer Mode** is on (step 6). |
| iPhone: the app closes as soon as it opens | The 7 days may have run out. Sign it again with Sideloadly. |
| iPhone: Sideloadly cannot find the device | Unlock the phone, tap **Trust**, and try a different cable. |

If nothing here helps, send the league owner a screenshot of the error and say
what you tapped just before it.

---

## Notes for testers

- This is a **test build**. Do not use the league's live Google Sheet with it
  until the league owner says the report is ready. Ask for a scratch sheet.
- Apps you install this way do not update on their own. Android: put the new APK
  on the phone and install it over the top. iPhone: sign the new `.ipa` with
  Sideloadly.
- A test build can change or lose data. Keep a backup with the app's session
  **Export** before you start a session you care about.
