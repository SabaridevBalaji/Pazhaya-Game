# Pazhaya Game

**Run as the hamster. Escape Alan H.R Berg. Grab every pink-blue Bottle.**

<p align="center">
  <img src="./alan.jpg" alt="Alan H.R Berg chasing hamsters" width="300" />
</p>

*Pazhaya Game* ("Old Game" in Malayalam) is a fast-paced **Subway Surfers-style 3D endless runner** set inside Alan H.R Berg's two-story house. Dodge coffee tables, roll under overhead barriers, sidestep sofas, and outrun Alan before he grabs you!

---

## Features

- **3-Lane 3D Endless Runner** through rotating house zones: **Living Room**, **Kitchen**, **Sunset Veranda**, and **Cozy Loft** — complete with tall arched wooden doorways and upper sunlit windows.
- **Collect Pink-to-Blue Gradient Bottles** (steel flask bottles) instead of coins — complete with a hollow metallic clang sound when grabbed!
- **Real Subway Surfers Chase Tension:** Alan H.R Berg stays out of sight behind the camera until you stumble. Clip an obstacle and he surges right behind you; hit again and he turns around holding your hamster up to the camera.
- **Missions, Multiplier & Bottle Upgrades Shop:** Complete rotating missions to permanently boost your **Score Multiplier**, then spend Bottles to upgrade power-up durations.
- **Near-Miss Bonuses:** Thread past obstacles at the last second for **CLOSE CALL! +50** adrenaline bonuses.

---

## Playable Hamsters

Pick your favorite coat and **age perk** right on the start screen:

| Hamster Coat | Style |
| :--- | :--- |
| **Black** | Solid sleek charcoal |
| **White w/ Brown Spot** | Cream white with chestnut patch |
| **Brown w/ White Spot** | Warm brown with cream patch |
| **Black w/ White Spot** | Charcoal with crisp white patch |
| **White w/ Black Spots** | Spotted white classic |

- **Puthiya (New):** Snappier lane switches & jumps.
- **Pazhaya (Old):** +25% chance for bonus Bottles on every pickup.

---

## Power-Ups

| Pickup | Effect |
| :--- | :--- |
| **Shield** *(Blue)* | Translucent hamster ball absorbs 1 hit |
| **Magnet** *(Pink)* | Pulls nearby Bottles toward your lane |
| **2× Mult** *(Gold)* | Doubles your active score multiplier |
| **Jetpack** *(Orange)* | Soars high inside the two-story hall through sky-high Bottle lines |

---

## Controls

- **Mobile / Touch:** Swipe **◀ / ▶** to switch lanes · **▲** to jump · **▼** to roll / fast-drop
- **Desktop:** **A / D** or **← / →** · **W / ↑ / Space** to jump · **S / ↓** to roll

---

## What's in This Repo

- **`index.html`** — Playable 3D HTML/Three.js prototype (works in desktop & mobile browsers; also includes `manifest.json` + `sw.js` for PWA install).
- **`android-native/`** — Native **Kotlin + OpenGL ES 2.0 (`GLSurfaceView`)** Android Studio project with zero WebView/JS. Open this folder in Android Studio, let Gradle sync, and press **Run ▶** (or **Build → Build APK(s)**).
- **`alan.jpg` / `alan-face.jpg` / `icon-*.png`** — Character & app icon assets.
