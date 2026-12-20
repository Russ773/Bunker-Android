# Google Play release checklist

## 1. Signing

1. Create an upload key (once, keep it and its passwords safe, never commit it):
   `keytool -genkeypair -v -keystore bunker-upload.jks -alias bunker -keyalg RSA -keysize 2048 -validity 10000`
2. Create `keystore.properties` next to `settings.gradle.kts` (it is git-ignored):
   ```
   storeFile=../bunker-upload.jks
   storePassword=...
   keyAlias=bunker
   keyPassword=...
   ```
3. `./gradlew :app:bundleRelease` -> `app/build/outputs/bundle/release/app-release.aab`. Enrol in Play App Signing.

## 2. Things Play will ask about

| Topic | Answer |
| --- | --- |
| **Package name** | `get.bunker.rcon` (the `applicationId` in `app/build.gradle.kts`; the Kotlin `namespace` stays `app.getbunker.rcon`). It must match the app created in Play Console and cannot change after the first upload. |
| **Target / min SDK** | target 36, min 26 (Android 8). |
| **Foreground service** | Declared as `specialUse` (`ConnectionService`). Justification text is already in the manifest: it keeps the admin's own WebSocket (RCON) connection open while the screen is off. You must complete the *Foreground service permissions* declaration form and may be asked for a short demo video. A user-visible notification is always shown and it stops when you leave the server. |
| **Cleartext traffic** | Rust's WebRCON is plain `ws://`, so `network_security_config.xml` allows cleartext. Explain in review: connections go only to the server address the user typed in. |
| **Permissions** | `INTERNET`, `ACCESS_NETWORK_STATE`, `POST_NOTIFICATIONS`, `FOREGROUND_SERVICE(_SPECIAL_USE)`. (No new permissions since 0.2.0: the alerts, the notification buttons and the demo use the existing ones.) |
| **Data safety** | Collects nothing about the app's user (no account, analytics or ads). Since 0.2.0 the **player card** sends a *player's* Steam ID (not the app user's data) to Steam (steamcommunity.com, and api.steampowered.com when the user adds their own optional Steam key) whenever the user opens that player's card; it is optional and can be switched off in Settings. To be safe, declare **User IDs: shared with a third party (Steam), for app functionality, optional**, and check Google's current wording in the Play Console before submitting. Everything else goes to the user's own game server, or downloads the public Rust item list/pictures from GitHub. Passwords are stored encrypted on the device. No analytics, no ads, no accounts. Data deletion: uninstall the app (all data is local). |
| **Content rating** | Utility/tools. The app administers a game server but contains no game content. |
| **Privacy policy URL** | `https://getbunker.app/privacy.html`. The page now covers Android (Keystore, notifications, background connection, app lock), but the updated `privacy.html` in `Bunker-Website` must be **uploaded to the site** before you submit. |
| **App category** | Tools (or Productivity). |
| **Reviewer access (App access)** | Choose *Some functionality is restricted* and explain: no account or login. The app needs a Rust server with WebRCON, so since 0.2.1 the welcome screen has a **Try the demo** button that opens a built-in pretend server (made-up players, chat, plugins and bans, nothing sent over the network). The reviewer taps it and can use every screen. |
| **Trademark** | Make sure the listing says it is not affiliated with Facepunch. The wordmark says "Rust server admin", which is descriptive, but avoid the Rust logo/art in screenshots. |

## 3. Store listing (draft)

**Name:** Bunker RCON (matches the Microsoft Store listing)

**Short description (80):** Admin your Rust server from your phone: console, players, chat and moderation.

**Full description (used from 0.2.3; Play limit 4000 characters):**
```
Bunker is a Rust server admin app: the RCON console for your Rust server, on your phone. Watch the live console, see who is online, read and answer in-game chat, and kick, ban, mute, teleport or give items to players with a tap. It connects straight to your server over WebRCON, so there is nothing to install on the server and no account to make.

New to Bunker? Try the built-in demo server first. It has made-up players and chat, so you can try every screen without a Rust server.

LIVE CONSOLE
• The full server console as it happens, with search and filters
• Send any RCON command, with your command history kept
• Hide noisy plugins or words so the console stays readable
• Typed a chat message into the console by mistake? Bunker spots it and offers to send it as chat

PLAYER MANAGEMENT
• Online players with ping, health and time played
• Tap a player for their Steam profile and VAC and game bans; add your own free Steam key for hours in Rust and account age too
• Kick, ban, unban, mute, teleport, give items and keep your own notes
• Timed bans: ban for 1 day, 3 days, a week, two weeks, 30 days, or for good
• Pick several players at once and kick, mute, teleport or give items to all of them
• Combat log on the player card: who they hit, who hit them, with what, and from how far
• Player database: everyone who has joined, with first and last seen, time played and a join and leave feed
• Ban list with unban
• F7 player reports: every report in one list, with a notification for each new one
• Give items: search every Rust item with pictures and give it to one player or everyone
• Mass give: send a list of items at once, and save your lists as kits

CHAT
• In-game chat that looks like the game
• Talk back as yourself, with your own name, colour and Steam picture (with the small free Bunker Chat plugin for Carbon or Oxide/uMod), or as SERVER
• Watch-words: get a notification when someone says a word you care about

ALERTS AND MONITORING
• Server restarted, including restarts you missed while reconnecting
• Low server FPS for more than two minutes
• Sudden drop in players, a sign of a crash or heavy lag
• Watch list: be told the moment a player you are watching joins any of your servers
• Connection lost, while Bunker is in the background
• Discord alerts: post alerts to a channel through a webhook
• Home screen widget with players and FPS
• Server health charts for players, FPS, entities and memory
• Overview of all your servers on one screen

SERVER TOOLS
• Quick actions: save the world, set the time, restart with an in-game countdown
• Announcements with saved messages
• Scheduler: run commands on a timer or at a time of day
• Shortcuts: your own buttons for any console command
• Wipe countdown for the monthly forced wipe or your own schedule, with optional warnings in game chat
• Carbon and Oxide/uMod plugins: list, reload, load and unload

PRIVACY AND SECURITY
• RCON passwords are encrypted with the Android Keystore and only ever sent to your own server
• No accounts, no ads, no analytics
• Optional app lock with fingerprint, face or screen lock
• Optional: hide Bunker from screenshots and the recent apps screen
• Back up your setup to a file and restore it on a new phone. Passwords are never in the file

Works with vanilla, Carbon and Oxide/uMod Rust servers. Your server needs WebRCON turned on with the startup parameters +rcon.web 1 +rcon.port and +rcon.password. Several servers, automatic reconnect, light and dark themes, and an optional background connection with a notification are included.

Questions or ideas? Use Send feedback in Settings or email support@getbunker.app.

Bunker is an independent community tool. It is not affiliated with or endorsed by Facepunch Studios. Rust is a trademark of Facepunch Studios.
```

**Assets already in the repo (`store/`):** `play-store-icon-512.png` (the icon), `play/feature-graphic.png` (1024x500) and `play/screenshot-*.png` (eight 1080x1920 phone screenshots with captions, taken from the emulator against the mock server). Re-make them with `powershell -ExecutionPolicy Bypass -File tools\make-store-assets.ps1` after replacing the raw shots in `store/raw/`. Retake the raw shots if the UI changes. The server names and addresses in them are made up.

## 4. Before the first upload

* Test on a real device against a real Rust server (Carbon and Oxide), including the `bunker.say` chat plugin.
* Try Android 8, 13 (notification permission) and 14/15 (foreground service types) if possible.
* Add `versionCode`/`versionName` bumps for every upload (`app/build.gradle.kts`).
* Internal testing track first, then closed testing (new personal developer accounts need 12 testers for 14 days before production).

## 5. iOS later

The protocol layer (`rcon/`, `core/ServerSession`, parsers and their unit tests) is plain logic with no Android UI, which makes it
the part to port (Swift + `URLSessionWebSocketTask`, Keychain for passwords). The mock server in `tools/` works for iOS too
(simulator reaches the Mac/PC through its LAN address).
