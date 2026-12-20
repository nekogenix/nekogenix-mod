<p align="center">
  <a href="https://nekogenix.github.io/"><img src="logo.png" alt="Nekogenix" width="440" /></a>
</p>

<p align="center">
  <a href="https://neoforged.net/"><img src="https://cdn.jsdelivr.net/gh/intergrav/devins-badges@0a3449fd26bf1375d2c5c26f096c8f30aa358766/assets/cozy/supported/neoforge_64h.png" width="119" height="40" alt="Available for NeoForge" /></a>
  <a href="https://www.curseforge.com/minecraft/mc-mods/nekogenix"><img src="https://cdn.jsdelivr.net/gh/intergrav/devins-badges@0a3449fd26bf1375d2c5c26f096c8f30aa358766/assets/cozy/available/curseforge_64h.png" width="123" height="40" alt="Available on CurseForge" /></a>
  <a href="https://github.com/nekogenix/nekogenix-mod/issues"><img src="https://cdn.jsdelivr.net/gh/intergrav/devins-badges@0a3449fd26bf1375d2c5c26f096c8f30aa358766/assets/cozy/documentation/issues_64h.png" width="130" height="40" alt="Report an issue" /></a>
</p>

<p align="center">
  <a href="https://nekogenix.github.io/wiki/"><img src=".github/readme/buttons/wiki.svg" alt="Wiki" /></a>&thinsp;<a href="https://nekogenix.github.io/"><img src=".github/readme/buttons/website.svg" alt="Website" /></a><br />
  <a href="https://liberapay.com/Nekogenix/donate"><img alt="Donate using Liberapay" src="https://liberapay.com/assets/widgets/donate.svg"></a>
</p>

> [!NOTE]
>
> <details>
> <summary>AI disclosure</summary>
>
> <p>
>   <img src=".github/readme/icons/credits-code.svg" width="20" height="20" alt="Code"> Code: AI-assisted<br />
>   <img src=".github/readme/icons/credits-palette.svg" width="20" height="20" alt="Assets"> Assets: made by the developers using <a href="https://www.aseprite.org/">Aseprite</a> and <a href="https://blockbench.net/">Blockbench</a>. We used AI to help write the code for some of the animations.
> </p>
>
> </details>

<h2><img src=".github/readme/icons/cat.svg" width="28" height="28" alt="Cat" /> Minecraft as a cat</h2>

Minecraft already has cats. Nekogenix lets you become one.

Make a Neko Injection and start changing from human to neko, then into a cat with its own model and animations. You pick up feline abilities along the way. If the ears are enough for you, there's a way to stop before the final transformation.

And yes, you can still mine, build, wear armour and fly with elytra. We weren't about to take your inventory away just because you grew paws.

<p align="center">
  <img src=".github/readme/cat.gif" alt="A cat player exploring a cave with armour, elytra, a pickaxe and a torch" width="100%" />
</p>

<h2><img src=".github/readme/icons/paw-print.svg" width="28" height="28" alt="Paw print" /> Feline abilities</h2>

- <img src="src/main/resources/assets/nekogenix/textures/mob_effect/feline_agility.png" width="18" height="18" alt="Feline Agility effect icon" /> **Feline Agility:** Sprint and sneak faster, and jump a second time in mid-air.
- <img src="src/main/resources/assets/nekogenix/textures/mob_effect/feline_vision.png" width="18" height="18" alt="Feline Vision effect icon" /> **Feline Vision:** See in places where you'd usually be fumbling around in the dark.
- <img src="src/main/resources/assets/nekogenix/textures/mob_effect/soft_paw_pads.png" width="18" height="18" alt="Soft Paws effect icon" /> **Soft Paws:** Survive falls that would make a regular player regret their decisions.
- <img src="src/main/resources/assets/nekogenix/textures/mob_effect/feline_scent.png" width="18" height="18" alt="Feline Scent effect icon" /> **Feline Scent:** In full cat form, crouch to spot nearby creatures through walls. Different outline colours tell you what you're dealing with.

<p align="center">
  <img src=".github/readme/abilities.gif" alt="Double-jumping, seeing in the dark, surviving a high fall and tracking creatures by scent" width="100%" />
</p>

Creepers keep their distance, stray cats are less skittish around you, and staying awake won't summon phantoms on your behalf. In cat form, you can also get through one-block passages without crawling like a human.

In Survival, you've got [nine lives](https://nekogenix.github.io/wiki/transformation/#lives). The first eight deaths leave your feline form intact. The ninth sends you back to being human. Try not to spend them all in one afternoon.

<h2><img src=".github/readme/icons/flask-conical.svg" width="28" height="28" alt="Laboratory flask" /> Laboratory and transformation</h2>

Turning into a cat takes some preparation. You'll collect cat saliva, work with nucleocards, and use a centrifuge and pneumatic stand to [make your Neko Injection](https://nekogenix.github.io/wiki/laboratory/#pneumatic).

Is that a ridiculous amount of equipment just to grow cat ears? Perhaps. We built it anyway.

Abilities unlock as the transformation progresses. A separate injection lets you [stop at neko form](https://nekogenix.github.io/wiki/transformation/#stabilize) and keep your ears and abilities without becoming a full cat. That choice is permanent.

<p align="center">
  <img src=".github/readme/laboratory.gif" alt="Processing ingredients in the laboratory and applying the finished Neko Injection" width="100%" />
</p>

<h2><img src=".github/readme/icons/palette.svg" width="28" height="28" alt="Colour palette" /> Cat skins</h2>

Pick one of Minecraft's 11 vanilla cat coats or [import a custom skin](https://nekogenix.github.io/wiki/cat-skins/#file). You can preview it in-game before committing. Your chosen coat also controls the colours of your neko ears.

<p align="center">
  <img src=".github/readme/skins.gif" alt="Importing a custom cat skin and choosing a coat in the in-game skin menu" width="100%" />
</p>

<h2><img src=".github/readme/icons/download.svg" width="28" height="28" alt="Download" /> Installation</h2>

1. Download a `.jar` from [GitHub Releases](https://github.com/nekogenix/nekogenix-mod/releases) for your Minecraft version.
2. Install NeoForge for the same Minecraft version.
3. Put the mod's `.jar` in your game instance's `mods` folder.

For multiplayer, install Nekogenix on the server and on each player's client. The [installation guide](https://nekogenix.github.io/wiki/getting-started/) covers the official launcher, Prism Launcher, Modrinth App and CurseForge App.

<details>
<summary>Building from source</summary>

Clone this repository and use the Java toolchain specified in [build.gradle](https://github.com/nekogenix/nekogenix-mod/blob/main/build.gradle).

On Linux or macOS:

```sh
./gradlew build
```

On Windows:

```powershell
.\gradlew.bat build
```

The built `.jar` is in `build/libs/`.

</details>

<h2><img src=".github/readme/icons/scale.svg" width="28" height="28" alt="Scales" /> License</h2>

Copyright (c) 2026 Rudator and Wechirok.

- **Code:** [GNU General Public License, version 3 only (GPL-3.0-only)](https://github.com/nekogenix/nekogenix-mod/blob/main/LICENSE.md).
- **Assets under `src/main/resources/assets/`:** [All Rights Reserved](https://github.com/nekogenix/nekogenix-mod/blob/main/src/main/resources/assets/LICENSE.md), Rudator and Wechirok.
