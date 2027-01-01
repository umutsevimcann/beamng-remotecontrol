BeamNG.drive Remote Control
===========================

[![Latest Release](https://img.shields.io/github/v/release/umutsevimcann/beamng-remotecontrol?color=ff6600&label=Release)](https://github.com/umutsevimcann/beamng-remotecontrol/releases/latest)
[![Downloads](https://img.shields.io/github/downloads/umutsevimcann/beamng-remotecontrol/total?color=ff6600&label=Downloads)](https://github.com/umutsevimcann/beamng-remotecontrol/releases)
[![BeamNG Forum](https://img.shields.io/badge/BeamNG%20Forum-Thread-ff6600)](https://www.beamng.com/threads/108007/)
[![Android](https://img.shields.io/badge/Android-5.0%2B-3ddc84)](#setup-guide-for-players)
[![License: ISC](https://img.shields.io/badge/License-ISC-blue)](LICENSE)

Turn your Android phone into a steering wheel, controller and live dashboard for
the PC game [BeamNG.drive](http://beamng.com/), over your local Wi-Fi.

A modernized, actively maintained fork of the archived official Remote Control
app, rewritten in 100% Kotlin and Jetpack Compose for modern Android phones and
BeamNG.drive v0.40+ (tested with 0.41).

➡️ **[Download the latest APK (v3.1.0)](https://github.com/umutsevimcann/beamng-remotecontrol/releases/latest)** · **[BeamNG Forum Thread](https://www.beamng.com/threads/108007/)** · Android 5.0+ (minSdk 21)

https://github.com/user-attachments/assets/907fce23-bb84-4afc-a005-b18feb657afe

<details>
<summary><b>Version history (v3.0 → v3.1.0)</b></summary>

* **v3.1.0 (mod 2.10):** Tilt steering with whole turns like a real wheel, a screen for a phone fixed to a real wheel, a second phone as gas and brake (by hand or by foot), directions to the target on the game's map with a voice, lap times, brake temperatures, tidier settings and a guide chapter for every feature.
* **v3.0.10 (mod 2.7):** The drive screen can be arranged: keys and parts trade places, or stand anywhere, and change size. Damage screen, start/stop button, a speed limit for tilt steering, shifting with the volume keys, settings backup, colour-blind mode and a notice when a new version is out. Gas and brake are released in under a second when the connection drops.
* **v3.0.9 (mod 2.6):** Tilt steering on phones without a gyroscope reacts sooner and adapts to the phone, with a short setup and automatic learning. On foot, these phones look around by tilting. Settings can be reset with one button.
* **v3.0.8 (mod 2.6):** New look after the game's own menus, the Cabin dashboard, your own car from above on the Drift dashboard, rendered wheels with six pedal sets and seven shifters, play over a USB cable, drive presets, cruise control and slow motion keys, and 11 more languages (20 in all). The drift angle and the G meter now match the game.
* **v3.0.7 (mod 2.5):** Full split-screen support (each phone gets its own car's gauges, vibration, drift meter and player colour border), zero-setup gauges with the mod, resizable on-screen wheel (60–100%), Overpass typography & `#FF6600` BeamNG orange accents, and persistent in-app language on Android 12 and below.
* **v3.0.6 (mod 2.4):** Menu control from the phone (D-pad, OK, back, tabs) and paged key row.
* **v3.0.5 (mod 2.3):** Walking screen on foot (stick, drag/gyro look, jump, crouch, interact, zoom), finer haptics and layout choices.
* **v3.0.4 (mod 2.2):** Force-feedback steering wheel, 8 steering-wheel designs, 8 dashboards, and keys for ESC/drive modes, 4WD, nitrous, doors, camera, gearbox mode and pause.
* **v3.0.3 (mod 2.0):** Complete UI redesign, 4 dashboards, light/dark themes, 9 languages, and the optional RemoteControlPro companion mod.
* **v3.0.0:** Complete rewrite in 100% Kotlin & Jetpack Compose with working OutGauge live dashboard.

</details>

## Videos: Setup & Features in Action

<details>
<summary><b>Real-World Hand Cam: Turn the Phone to Aim &amp; Drive Live in Your Hands</b></summary>

https://github.com/user-attachments/assets/7b8084a6-9782-4768-b288-46157f320412

</details>

<details>
<summary><b>1. Installation Guide (PC Mod & Android APK)</b></summary>

https://github.com/user-attachments/assets/9eeceb08-4af3-478e-af3d-c665ce5f9994

</details>

<details>
<summary><b>2. Connect Without Mods (Controls, OutGauge & MotionSim)</b></summary>

https://github.com/user-attachments/assets/7b1f46bd-6ce6-4274-a9ee-1dbd0295f0bc

</details>

<details>
<summary><b>3. Connect With RemoteControlPro Mod (1-Second Pairing & Analog Pedals)</b></summary>

https://github.com/user-attachments/assets/5212eb79-3aec-48be-bb03-23a010229ce7

</details>

<details>
<summary><b>4. Force Feedback Wheel & Look Around From the Gauges</b></summary>

https://github.com/user-attachments/assets/249e3e7f-1650-43a6-9c63-f3be9a968a47

</details>

<details>
<summary><b>5. 3 Steering Modes (Wheel Size, Tilt, Arrow Keys) & 8 Wheel Designs</b></summary>

https://github.com/user-attachments/assets/6d473f64-870b-4b66-b297-528ca177bfd1

</details>

<details>
<summary><b>6. 8 Live Dashboards, Drift Meter & Light/Dark Themes</b></summary>

https://github.com/user-attachments/assets/a00731b3-7514-4ea8-8da7-a6088a6671f0

</details>

<details>
<summary><b>7. Vehicle Keys, Doors, Big Map & Gamepad Menu Control</b></summary>

https://github.com/user-attachments/assets/cf398ec6-058b-4efd-9a37-d8eb0a02cb0f

</details>

<details>
<summary><b>8. Walking Mode (Step Out On Foot & Get Back In)</b></summary>

https://github.com/user-attachments/assets/5304ccdf-03ee-4356-91c6-d4d6478b6397

</details>

<details>
<summary><b>9. Split-Screen Multiplayer (Player Colours, Own Gauges & Doors)</b></summary>

https://github.com/user-attachments/assets/93dbda0b-95aa-44bd-abad-19ad16a2d579

</details>

<details>
<summary><b>10. Haptics, Layout Settings & Languages</b></summary>

https://github.com/user-attachments/assets/77b22b10-aeb1-48f3-8e72-13b49a472fa5

</details>

## Features

* **Auto-Connect** — camera-free pairing over Wi-Fi; no QR needed, works on any
  phone (scanning the QR or entering the code by hand are still available).
* **USB cable** — play without Wi-Fi: turn on USB tethering and the app finds the
  PC through the cable. See [Play over a USB cable](#play-over-a-usb-cable).
* **Steering, throttle & brake** from the phone — tilt the phone, turn an on-screen
  wheel, or use arrow keys. Steering is linear: the app cancels the game's own
  steering curve, so a small turn is a small turn.
* **Tilt steering without a gyroscope** — such phones have only an accelerometer, which
  is slower and coarser. The app adapts to it: **Get to know my phone** sets full lock, dead
  zone and smoothing in about 20 seconds, **Learn automatically** adjusts the smoothing after
  each drive. Both appear only on phones without a gyroscope.
* **Nine dashboard designs** — Modern, Classic, Race, Minimal, Retro (LCD
  digits), Cockpit (aircraft tapes), Drift (your own car from above, with its lamps and tyre smoke; mod 2.6+), Telemetry
  (a rolling graph) and Cabin (real dials in a leather dashboard) — plus light, dark and follow-the-system themes, and a
  mirrored layout for left-handers.
* **Steer with whole turns**: turn the phone like a real wheel, half a turn up to one and a
  quarter until full lock, or as far as the car's own wheel (mod). Off by default.
* **Phone on a real wheel**: a screen without pedals for a phone fixed to a steering wheel. The
  dial stays upright, up to six keys of your choice stand around it, and a shift light warns
  you before the rev limit (mod 2.8).
* **Second phone as gas and brake**: one phone steers, the other is only pedals, pressed by
  hand or, on a rocking board, by foot. A lesson sets it up. Half pedals need the mod.
* **Directions**: set a target on the game's map and the next turns appear above the gauges,
  with the road ahead one tap away. The phone can also say them aloud (mod 2.9).
* **Lap times and brake temperatures**: your lap and the difference to your best one in
  races and time trials, and how hot each brake is on the Drift dashboard (mod 2.10).
* **Eight steering wheels** — Sport, GT, Formula, Classic, Drift, Truck, Yoke
  and Retro, with a **resizable on-screen wheel (60%–100%)** to fit your thumb.
* **Six pedal sets and seven shifters** — chosen on their own or matched to the
  wheel. Shifters need the mod.
* **Drive presets** — Daily, Drift, Race and Off-road set dashboard, wheel, pedals,
  shifter and keys with one tap.
* **Split-screen multiplayer (BeamNG.drive 0.40+, mod 2.5)** — connect multiple
  phones and assign each to a player; every phone drives its own car, gets its
  own live gauges, vibration and drift meter, and shows its player's colour.
* **Your choice of layout** — pedals side by side or one per thumb (tilt
  steering), handbrake held or latched, horn under the wheel, in its centre or
  both, every mod key switched on or off on its own.
* **RemoteControlPro mod (optional)** — pairs in about a second with no code, and
  adds shift up/down, handbrake, horn, headlights, fog lights, turn signals,
  hazards and recover, analog pedals, force-feedback steering, cruise control,
  slow motion, keys for drive
  mode / ESC, 4WD, low range, diff lock, nitrous, doors, camera, gearbox mode,
  reset, pause, map and interact, a rev counter and steering wheel that match
  the car you are driving, and a **walking screen** on foot. See [The optional mod](#the-optional-mod-remotecontrolpro).
* **Live dashboard** using the game's built-in OutGauge stream (no mod required;
  with mod 2.5 it works without any game setting, also in split screen):
  speedometer, animated RPM gauge with redline, gear, fuel, engine temperature,
  turbo boost (auto-shown on turbo cars), and real dashboard warning lights
  (turn signals, high beam, handbrake, ABS, TC, oil, battery).
* **Drift meter** — live slip angle above the speedometer plus a session record
  (uses the game's MotionSim stream). With mod 2.6 the Drift dashboard shows the
  car you are driving from above, in its own paint and with its damage: the lamps
  light up as in the game and smoke rises from the tyres that slide.
* **0-100 timer** — optional; times launches from standstill and keeps your best.
* **Dashboard-only mode** — hide the controls and use the phone as a pure gauge
  cluster (great with a wheel/keyboard).
* **Vibration** — crashes (read from the car's body acceleration, stronger the
  harder the hit), hard landings, gear changes, ABS, traction control / ESC and
  the rev limiter; each one switched on or off on its own.
* **Auto-reconnect** — connect once; the app re-registers with the game after
  being backgrounded.
* **In-app Setup Guide** — a personalized how-to that shows *your* phone's IP and
  the exact ports, so nothing gets mistyped into the game. Its Features chapter says where
  every feature is and how it is used.
* **Arrange the drive screen**: move the keys, wheel, pedals and gauges and change
  their size (Settings, Driving).
* **Settings backup** to a file, and a **colour-blind mode** (Settings, General, Theme).
* **20 languages** — English, Türkçe, Deutsch, Русский, Українська, Polski, Français,
  Português (BR), Español, 简体中文, 繁體中文, 日本語, 한국어, Italiano, Nederlands,
  Čeština, Magyar, Bahasa Indonesia, Tiếng Việt and العربية, switched in the app.
  Most are not reviewed by native speakers. Corrections are welcome.

## Setup Guide (for players)

> The app has a built-in **Setup Guide** screen that shows your exact IP and
> ports. The steps below are the same, for reference.

### 1. Connect the controls (required)

1. Install the APK on your Android phone (see [Releases](https://github.com/umutsevimcann/beamng-remotecontrol/releases)).
2. Make sure the phone and the PC are on the **same Wi-Fi network**.
3. In BeamNG.drive open **Options → Controls → Hardware** and set **"Use your
   phone or tablet"** to **Yes**.
4. In the app tap **CONNECT** — no QR needed. Drive!

> On **2.4 GHz Wi-Fi** the very first search can take 2–3 minutes: the app has to
> try the game's 5-digit code space slowly, or the router drops the game's answer.
> After that it remembers the PC and reconnects in seconds. On 5 GHz, or with the
> mod installed, it is near-instant.

> Prefer scanning? **SCAN QR CODE** and **READ QR FROM A PHOTO** are still there,
> and you can type the 5-digit code by hand. The in-app Setup Guide explains each
> method, including where to find that code.

#### Play over a USB cable

1. Connect the phone to the PC with a cable that carries data.
2. On the phone, turn on **USB tethering** (in the hotspot settings).
3. Tap **Connect via USB** in the app. The button appears while the cable is in use.

> To have USB tethering turn on by itself with every cable, set **Default USB
> configuration** to **USB tethering** in Android's Developer options, on phones
> that have this setting. If the phone's Wi-Fi is off, the PC may use its mobile data.

### 2. Live dashboard (optional — speed / RPM / gear / lights)

> **Have the RemoteControlPro mod 2.5 or newer?** Skip steps 2 and 3: the mod sends
> each phone its own car's gauges and motion data, also in split screen. The steps
> below are for playing without the mod.

Uses BeamNG's built-in **OutGauge** stream, no mod required:

1. Open the app — the start screen (and Setup Guide) shows **your phone's IP**.
2. In BeamNG.drive (v0.39+): **Options → Advanced → Protocols**, tick **OutGauge support** and set:
   * **Address** = the IP shown in the app
   * **Port** = `4445`
   * **Max update rate** = `60`
3. **Reload the vehicle once (Ctrl+R)** — the game reads this when the car spawns.
4. The app's status turns green ("Connected") and the gauges come alive.

### 3. Drift meter (optional)

Same place as OutGauge — in **Options → Advanced → Protocols**, tick **MotionSim
enabled** and set the same IP with **Port `4446`**, then Ctrl+R.

### The optional mod: RemoteControlPro

The app works without it. Add it and the phone can do what the game's own phone
remote cannot:

| Without the mod | With the mod |
|---|---|
| Steering, gas, brake | + shift up/down, handbrake, horn, lights, fog lights, signals, hazards, recover |
| Pairing searches for the game's code (first time: up to 2–3 min on 2.4 GHz) | Pairs in about a second, no code, no QR |
| Pedals are on/off | Analog pedals |
| Rev counter guesses the redline; on-screen wheel always turns 450° | Both match the car you are driving |
| Let go of the on-screen wheel and it returns by estimate | The car turns it with the game's own force feedback, as on a wheel set |
| — | Drive mode / ESC, 4WD, low range, diff lock, nitrous, doors (shown only on cars that have them) |
| — | Camera, automatic/manual gearbox, reset, pause, big map, interact (start missions and jobs) |
| — | Cruise control and slow motion (mod 2.6) |
| The Drift dashboard shows a drawn grey car | It shows your own car from above, with its paint, damage, lamps and tyre smoke (mod 2.6) |
| — | **Damage screen**: a button counts what is broken; a tap shows your own car from above with the damaged parts coloured and a list of faults (mod 2.7) |
| — | **Directions** to the target on the game's map, above the gauges or spoken by the phone. In split screen only for player 1 (mod 2.9) |
| — | **Lap times** in races and time trials, **brake temperatures** on the Drift dashboard (mod 2.10) |
| — | Shift light and gauges on a phone fixed to a real wheel; gauges on every phone of the same car (mod 2.8) |
| — | Drag the gauges to look around from the car |
| — | **Menu control**: open the game's menu and steer it from the phone like a gamepad (D-pad, select, back, tabs) |
| — | **Walking screen**: get out and walk with a stick, drag (or turn the phone) to look, jump, crouch, zoom, get back in |
| Gauges, vibration and drift meter need OutGauge / MotionSim set up in the game; empty in split screen | Work with no game setting (mod 2.5); in **split screen** every phone gets its own car's gauges and shows its player's colour |

Install:

1. Download `remotecontrolpro_umutsevimcann.zip` from the
   [latest release](https://github.com/umutsevimcann/beamng-remotecontrol/releases/latest).
2. Move the zip, **without extracting it**, into the game's mods folder:
   `%LOCALAPPDATA%\BeamNG\BeamNG.drive\current\mods`
3. Start the game and tap **CONNECT** in the app. A **MOD** label on the drive
   screen shows the link is active.

The mod follows BeamNG's modding rules: it replaces no game file, runs next to the
stock phone remote on its own UDP port (4450) with its own input device, and is
removed by deleting the zip. From 2.5 it also sends each phone the gauges and
motion data of its own car, in the game's own OutGauge and MotionSim formats, unless
the game already sends them to that phone (set up as in steps 2 and 3). From 2.6 your
game takes the picture for the Drift dashboard itself. It pauses for about 0.05 s each
time: for a new car, after a crash or a repair, and only while a phone shows that
dashboard.
Source: [`BeamNG-Mod/`](BeamNG-Mod/).

#### Split screen (BeamNG.drive 0.40+, mod 2.5)

Each player connects their own phone and assigns it to their player in the
game's split-screen setup. With the mod every phone drives its own car, gets that
car's gauges, vibration and drift meter, and shows its player number and colour
(the same colour as the player's strip in the game).

#### Walking (mod 2.3 or newer)

Tap **WALK** on the game page of the key row (or press the game's own key) and
the phone switches to a walking screen by itself; get back in and the drive
screen returns.

* **Stick** on the left half (it appears where your thumb lands): walk; push
  it to the edge to sprint, or use a separate sprint key.
* **Drag the right half** to look around, like a mouse. Optionally turn the
  phone to aim, and invert the up/down look. On a phone without a gyroscope,
  tilt it right or left to turn the camera instead.
* **Keys**: jump, crouch (held or latched), use / interact, zoom (like
  binoculars), get back in, and the map.
* **Left-handed?** Put the stick on the right in Settings → Walking.

The game's own phone remote cannot walk; all of this needs the mod.

### Troubleshooting

* **Phone and PC on the same network?** Their IP addresses must start with the
  same three numbers: `192.168.0.x` and `192.168.31.x` are different networks, even
  in the same house. Several routers in one home often split devices like this.
  Connect both to the same Wi-Fi, or turn on the PC's **Mobile hotspot** and
  connect the phone to it.
* **The game shows a firewall lock next to "Use your phone or tablet"?** The
  game checks only once, when the option is switched on, and never updates the
  warning afterwards. Switch the option off and on to recheck; what counts is
  whether the phone connects.
* **Gauges frozen?** Re-check the IP in the app (routers reassign it), then Ctrl+R.
* **Nothing arrives?** Allow BeamNG.drive through the Windows Firewall, and confirm
  phone + PC share the same network (guest Wi-Fi often isolates devices).
* **Tilt steering stutters or reacts late?** If the phone has no gyroscope, run
  **Get to know my phone** in Settings → Driving → Control type, with **Tilt phone** selected.
* **No voice for the directions?** The phone speaks with its own speech engine. Settings →
  Dashboard → **Spoken directions** says if the voice for your language is missing and opens the
  page where you can download it. Also check the media volume.
* **Settings mixed up?** Settings → General → **Reset all settings** takes the app back to its
  first launch. The saved PC is removed too, so connect again afterwards.
* **Throttle/brake feel on/off rather than gradual?** That's stock game behavior —
  it treats them as buttons. Install the optional mod (above) for analog pedals.
* **Using the phone's hotspot instead of a router?** Supported: connect the PC to
  the hotspot and tap CONNECT.
* **Auto-Connect stuck on "Searching"?** Update to the latest version — older
  builds could route over mobile data instead of Wi-Fi. Also confirm the phone
  and PC share the same network (guest/hotel Wi-Fi often isolates devices).
* **Updating from an older version?** v3.0.x installs over the top. Coming from a
  2.x build (a different signing key)? Uninstall the old app first, then install.

## Building from source

Requires **JDK 17+**, **Android SDK 35**, and Android Studio (Koala or newer).

1. Clone the repository.
2. Create `Android/Udpsteering/local.properties` with your SDK path:
   `sdk.dir=/path/to/Android/Sdk`
3. Build a debug APK:
   ```
   cd Android/Udpsteering
   ./gradlew assembleDebug
   ```
4. Run the wire-protocol unit tests: `./gradlew testDebugUnitTest`

**Release builds** read signing config from `local.properties` (never committed):
`RELEASE_STORE_FILE`, `RELEASE_STORE_PASSWORD`, `RELEASE_KEY_ALIAS`,
`RELEASE_KEY_PASSWORD`. Without them, `assembleRelease` falls back to the debug
key (for local testing only).

### Tech stack

* 100% **Kotlin** (2.4), **Jetpack Compose** UI (Material 3), coroutines for the
  UDP networking.
* Gradle 8.11, AGP 8.10, minSdk 21 / target & compile SDK 35.
* Lightweight architecture: `protocol/` (pure Kotlin, unit-tested wire format),
  `network/`, `settings/`, `input/` (steering strategy pattern), `ui/` (Compose).

## Protocol reference

All communication is UDP on the local network.

* **Discovery:** app broadcasts `beamng|<device-name>|<code>` on port **4444**;
  the game replies `beamng|<code>` on port **4445**. The `<code>` comes from the
  QR, or Auto-Connect finds it by sweeping the game's 5-digit code space until the
  game answers. The drive screen re-sends this periodically to survive the game's
  10s idle timeout.
* **Control (app → game, port 4444):** 16 bytes, four Big-Endian floats —
  steering (0 = right … 1 = left), throttle 0..1, brake 0..1, packet id.
  The stock game thresholds throttle/brake at 0.5 (on/off) and applies a steering
  curve of `input^2.5`, which the app cancels by sending `input^(1/2.5)`.
* **RemoteControlPro mod (port 4450, protocol 1):** hello `RCP?|1|<device>` →
  reply `RCP!|1|<pc-name>|<mod-version>`; control is 28 bytes Little-Endian
  (36 from app 3.0.5: two more floats, the look drag; 40 with mod 2.4: a uint32 of
  menu keys, which the mod passes straight to the game's UI navigation) —
  `"RCP"`, version byte, floats steering (-1..1), throttle, brake, clutch,
  handbrake (0..1), then a uint32 button mask (bit 0 shift up, 1 shift down,
  2 horn, 3 headlights, 4 fog, 5 left signal, 6 right signal, 7 hazards,
  8 recover, 9 reset, 10 drive mode/ESC, 11 4WD, 12 low range, 13 diff lock,
  14 nitrous, 15 nitrous hold, 16 doors open, 17 doors close, 18 camera,
  19 gearbox mode, 20 pause, 21 big map, 22 walking mode, 23 interact,
  24 zoom on foot, 25 slow motion, 26 cruise control; bit 31 is a flag, "nobody holds the on-screen
  wheel"). On foot the mod reads the same axes as walking: forward = throttle −
  brake, sideways = steering, handbrake = sprint, shift up = jump, shift down =
  crouch. The mod sends back
  `RCPV|<maxRpm>|<steeringLockDeg>|<vehicle>|<features>` about twice a second
  (features: 1 drive modes/ESC, 2 4WD, 4 nitrous, 8 cruise control on) and, while
  the wheel is free, `RCPS|<angle>` about 60 times a second: the angle its force feedback
  has turned the wheel to. The hello may end with `|<wheelReturn%>` (20..200).
  `RCPW|1` / `RCPW|0` says the player got out of the car / back in; the
  phone swaps screens on it. `RCPP|<n>|<#rrggbb>|<name>` (mod 2.5) is the
  split-screen player the phone drives, in the game's colour for that player;
  `RCPP|0` outside split screen.
* **Picture of the car (mod 2.6):** a hello that ends with `|<wheelReturn%>|1` asks for
  it. The mod offers `RCPI|<id>|<bytes>|<side in cm>|<wheels>|<lamps>` (`RCPI|0` =
  none), the phone asks for pieces with `RCPG|<id>|<first>|<count>`, each comes as
  `RCPB`, uint32 id, uint16 index and up to 1024 bytes of a PNG. The car sends
  `RCPL|<id>|<lamps>|<wheels>`: how bright each lamp is and how much each tyre smokes.
  The header of [`main.lua`](BeamNG-Mod/lua/ge/extensions/remotecontrolpro/main.lua)
  has the details.
* **Route, laps and brakes (mod 2.9 and 2.10):** the hello can go on with
  `|<car>|<route>|<laps>|<brakes>`, each 0 or 1 (route 2 = with the shape of the road). The mod then
  sends `RCPN` (next turns), `RCPR` and `RCPM` (road ahead and the car's place on it), `RCPT` (lap
  times) and `RCPK` (brake temperatures). The header of `main.lua` has the fields.
* **Telemetry (game → app, port 4445):** the standard 96-byte OutGauge struct,
  sent by BeamNG's built-in `protocols_outgauge` (Options → Advanced → Protocols),
  or from mod 2.5 by the mod itself, from the phone's own car, in the same format.
  A companion mod may append a 4-byte odometer (100 bytes).
* **Motion (game → app, port 4446):** the MotionSim struct (`BNG1` magic), used
  for the drift meter, the released-wheel estimate and crash / landing vibration
  (body acceleration at bytes 28–39, gravity excluded).

### OutGauge struct (Little-Endian)

| type           | name        | description                                   | bytes |
|----------------|-------------|-----------------------------------------------|-------|
| unsigned       | time        | milliseconds (0 in-game)                      | 0-3   |
| char[4]        | car         | car name ("beam")                             | 4-7   |
| unsigned short | flags       | info bits (OG_x below)                         | 8-9   |
| char           | gear        | Reverse:0, Neutral:1, First:2 …               | 10    |
| char           | plid        | viewed player id (0)                          | 11    |
| float          | speed       | m/s                                           | 12-15 |
| float          | rpm         | RPM                                           | 16-19 |
| float          | turbo       | BAR                                           | 20-23 |
| float          | engTemp     | °C                                            | 24-27 |
| float          | fuel        | 0..1                                          | 28-31 |
| float          | oilPressure | BAR (0 in-game)                               | 32-35 |
| float          | oilTemp     | °C                                            | 36-39 |
| unsigned       | dashLights  | lights available                             | 40-43 |
| unsigned       | showLights  | lights currently on (DL_x below)              | 44-47 |
| float          | throttle    | 0..1                                          | 48-51 |
| float          | brake       | 0..1                                          | 52-55 |
| float          | clutch      | 0..1                                          | 56-59 |
| char[16]       | display1    | (empty in-game)                               | 60-75 |
| char[16]       | display2    | (empty in-game)                               | 76-91 |
| int            | id          | 0 in the stock game                           | 92-95 |
| unsigned       | odometer    | optional (companion mod), meters              | 96-99 |

```
// OG_x — flags
OG_TURBO   8192    // show turbo gauge (set only on turbo cars)
OG_KM      16384   // if not set, user prefers MILES

// DL_x — showLights bits
DL_SHIFT     1      DL_FULLBEAM  2      DL_HANDBRAKE 4
DL_TC        16     DL_SIGNAL_L  32     DL_SIGNAL_R  64
DL_OILWARN   256    DL_BATTERY   512    DL_ABS       1024
```

## License

ISC — see [LICENSE](LICENSE). Original app © 2014 BeamNG GmbH; this fork continues
under the same license.

The app's typeface is Overpass (© The Overpass Project Authors), used under the
SIL Open Font License 1.1: see [docs/licenses/Overpass-OFL.txt](docs/licenses/Overpass-OFL.txt).
