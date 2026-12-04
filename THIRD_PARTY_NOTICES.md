# Third-party notices and credits

Gauntlet Helper adapts code from, and borrows ideas from, other RuneLite plugins. This page lists the code adapted
into this plugin, with its license, and the plugins whose ideas shaped it.

## Code adapted into this plugin

### The Gauntlet, by rdutta

[The Gauntlet](https://github.com/LlemonDuck/the-gauntlet) (reference commit
`bf0246abf6dc04ce5541264c10e663536f9864c2`) is the foundation for a good part of this plugin's visuals:

- **Resource node outlines.** ResourceOverlay.java adapts the model outline rendering and the default
  ore/bark/fiber/herb/fish palette from
  [MazeOverlay.java](https://github.com/LlemonDuck/the-gauntlet/blob/main/src/main/java/ca/gauntlet/module/maze/MazeOverlay.java)
  and [TheGauntletConfig.java](https://github.com/LlemonDuck/the-gauntlet/blob/main/src/main/java/ca/gauntlet/TheGauntletConfig.java).
- **Hunllef and tornado tiles.** BossTileOverlay.java adapts the protection-prayer tile colors and copies
  `renderTornadoes` (with local setting names, an observed NPC-list adapter and the current WorldView lookup) from
  `module/boss/BossOverlay.java`, and takes Hunllef and tornado NPC identification from `module/boss/BossModule.java`.

Both files keep the original copyright notice and license in their headers, and the same notice ships inside the
plugin jar as META-INF/gauntlet-helper/THIRD_PARTY_NOTICES.txt.

~~~text
BSD 2-Clause License

Copyright (c) 2023, rdutta <https://github.com/rdutta>
All rights reserved.

Redistribution and use in source and binary forms, with or without
modification, are permitted provided that the following conditions are met:

1. Redistributions of source code must retain the above copyright notice, this
   list of conditions and the following disclaimer.
2. Redistributions in binary form must reproduce the above copyright notice,
   this list of conditions and the following disclaimer in the documentation
   and/or other materials provided with the distribution.

THIS SOFTWARE IS PROVIDED BY THE COPYRIGHT HOLDERS AND CONTRIBUTORS "AS IS" AND
ANY EXPRESS OR IMPLIED WARRANTIES, INCLUDING, BUT NOT LIMITED TO, THE IMPLIED
WARRANTIES OF MERCHANTABILITY AND FITNESS FOR A PARTICULAR PURPOSE ARE
DISCLAIMED. IN NO EVENT SHALL THE COPYRIGHT OWNER OR CONTRIBUTORS BE LIABLE FOR
ANY DIRECT, INDIRECT, INCIDENTAL, SPECIAL, EXEMPLARY, OR CONSEQUENTIAL DAMAGES
(INCLUDING, BUT NOT LIMITED TO, PROCUREMENT OF SUBSTITUTE GOODS OR SERVICES;
LOSS OF USE, DATA, OR PROFITS; OR BUSINESS INTERRUPTION) HOWEVER CAUSED AND
ON ANY THEORY OF LIABILITY, WHETHER IN CONTRACT, STRICT LIABILITY, OR TORT
(INCLUDING NEGLIGENCE OR OTHERWISE) ARISING IN ANY WAY OUT OF THE USE OF THIS
SOFTWARE, EVEN IF ADVISED OF THE POSSIBILITY OF SUCH DAMAGE.
~~~

### Hunllef Projectiles, by neonsulfur (from Vardorvis Projectiles, by InfernoStats)

[Hunllef Projectiles](https://github.com/neonsulfur/hunllef-projectiles) (Plugin Hub: `hunllef-projectiles`, reference
commit `789940ebf93dc1d55c921725758f9d8c71aa5b22`) redraws the orb of Hunllef's prayer-disable attack as another boss's
projectile. It is built on InfernoStats'
[Vardorvis Projectiles](https://github.com/InfernoStats/vardorvis-projectiles), and its license carries InfernoStats'
copyright.

- **Prayer-disable projectile.** HunllefProjectiles.java adapts `replaceProjectile` from
  `HunllefProjectilesPlugin.java` (copy the orb with a new graphic, keep its path, timing and target, hide the
  original), moved to RuneLite's WorldPoint projectile API and extended to the Corrupted orb.
  HunllefProjectileStyle.java takes its Inferno, CoX, ToB and ToA graphics from `HunllefProjectilesConfig.java`.

Both files keep the original copyright notice and license in their headers.

~~~text
BSD 2-Clause License

Copyright (c) 2023, InfernoStats

Redistribution and use in source and binary forms, with or without
modification, are permitted provided that the following conditions are met:

1. Redistributions of source code must retain the above copyright notice, this
   list of conditions and the following disclaimer.

2. Redistributions in binary form must reproduce the above copyright notice,
   this list of conditions and the following disclaimer in the documentation
   and/or other materials provided with the distribution.

THIS SOFTWARE IS PROVIDED BY THE COPYRIGHT HOLDERS AND CONTRIBUTORS "AS IS"
AND ANY EXPRESS OR IMPLIED WARRANTIES, INCLUDING, BUT NOT LIMITED TO, THE
IMPLIED WARRANTIES OF MERCHANTABILITY AND FITNESS FOR A PARTICULAR PURPOSE ARE
DISCLAIMED. IN NO EVENT SHALL THE COPYRIGHT HOLDER OR CONTRIBUTORS BE LIABLE
FOR ANY DIRECT, INDIRECT, INCIDENTAL, SPECIAL, EXEMPLARY, OR CONSEQUENTIAL
DAMAGES (INCLUDING, BUT NOT LIMITED TO, PROCUREMENT OF SUBSTITUTE GOODS OR
SERVICES; LOSS OF USE, DATA, OR PROFITS; OR BUSINESS INTERRUPTION) HOWEVER
CAUSED AND ON ANY THEORY OF LIABILITY, WHETHER IN CONTRACT, STRICT LIABILITY,
OR TORT (INCLUDING NEGLIGENCE OR OTHERWISE) ARISING IN ANY WAY OUT OF THE USE
OF THIS SOFTWARE, EVEN IF ADVISED OF THE POSSIBILITY OF SUCH DAMAGE.
~~~

### Gauntlet Map, by Tyler (StickySerum)

[Gauntlet Map](https://github.com/StickySerum/gauntlet-map) (Plugin Hub: `gauntlet-map`, reference commit `25d36de`)
draws a map of the Gauntlet's rooms from its own tile images.

- **Room map tiles.** The room map's default style, Gauntlet Map, draws all 109 of its PNG tiles, copied unchanged
  from `src/main/resources/com/gauntletmap` into `src/main/resources/com/gauntlethelper/overlay/gauntletmap`: the lit
  and unlit room tiles (`active*`, `inactive*`), the corrupted and regular sets of demi room, Hunllef, player and start
  room tiles (`corrupted/`, `regular/`), the demi-boss tiles (`demiboss/`) and the fish and grym leaf tiles
  (`resources/`). GauntletMapStyle.java places them as Gauntlet Map's overlay does (a 7x7 grid in a standard overlay
  panel, 23 px tiles by default, scaled the same way): a lit room with a living demi-boss, fish or grym leaves shows
  that tile instead of the plain lit one. Its tracking code is not used: what the tiles show comes from this plugin's
  own observed room model. At run time the plugin tints the red demi room tile orange for the other edge rooms and,
  with the Current room resources setting, redraws the player's room from the player and resource tiles' own pixels
  (the player mark and the icons smaller, side by side); the files themselves are unchanged.

The license ships beside the tiles as `gauntletmap/LICENSE.txt`.

~~~text
BSD 2-Clause License

Copyright (c) 2023, Tyler

Redistribution and use in source and binary forms, with or without
modification, are permitted provided that the following conditions are met:

1. Redistributions of source code must retain the above copyright notice, this
   list of conditions and the following disclaimer.

2. Redistributions in binary form must reproduce the above copyright notice,
   this list of conditions and the following disclaimer in the documentation
   and/or other materials provided with the distribution.

THIS SOFTWARE IS PROVIDED BY THE COPYRIGHT HOLDERS AND CONTRIBUTORS "AS IS"
AND ANY EXPRESS OR IMPLIED WARRANTIES, INCLUDING, BUT NOT LIMITED TO, THE
IMPLIED WARRANTIES OF MERCHANTABILITY AND FITNESS FOR A PARTICULAR PURPOSE ARE
DISCLAIMED. IN NO EVENT SHALL THE COPYRIGHT HOLDER OR CONTRIBUTORS BE LIABLE
FOR ANY DIRECT, INDIRECT, INCIDENTAL, SPECIAL, EXEMPLARY, OR CONSEQUENTIAL
DAMAGES (INCLUDING, BUT NOT LIMITED TO, PROCUREMENT OF SUBSTITUTE GOODS OR
SERVICES; LOSS OF USE, DATA, OR PROFITS; OR BUSINESS INTERRUPTION) HOWEVER
CAUSED AND ON ANY THEORY OF LIABILITY, WHETHER IN CONTRACT, STRICT LIABILITY,
OR TORT (INCLUDING NEGLIGENCE OR OTHERWISE) ARISING IN ANY WAY OUT OF THE USE
OF THIS SOFTWARE, EVEN IF ADVISED OF THE POSSIBILITY OF SUCH DAMAGE.
~~~

### The Gauntlet, by sudonate91 (with RLCG Performance Tracker, by powerus117)

sudonate91's [The Gauntlet](https://github.com/sudonate91/the-gauntlet) (reference commit
`a91cb51430ebcfc99ed9124542c766fa561da7f1`) continues rdutta's plugin with a run history and an HTML report. Its fight
tracking is based on powerus117's [RLCG Performance Tracker](https://github.com/powerus117/RLCGPerformanceTracker)
(Plugin Hub: `gauntlet-performance-tracker`).

- **Performance stats.** FightTracker.java adapts the fight events, the lost-tick and food-delay rules and the prayer and
  attack style checks from `module/boss/BossModule.java` and `module/history/StatsTracker.java`; RunStats.java adapts
  `module/history/RunStats.java`; and the page in `src/main/resources/com/gauntlethelper/history/report.html` adapts
  the report written by `module/history/RunHistoryManager.java`: its summary, charts, table, formulas and look. Deadeye,
  Mystic Vigour, Chivalry and Zeal count as right offensive prayers here, and the regular Gauntlet's damaging floor tile
  counts too. Holding a kill for a tick, in case the player died with Hunllef, follows
  [rsbfox's copy](https://github.com/rsbfox/the-gauntlet) (commit `750a103dea449d03717ac055d2e559eefcf690c8`).

PerformanceOverlay.java shows the lines of RLCG Performance Tracker's overlay, in the lobby only, as
`module/overlay/PerformanceStatsOverlay.java` does. PerformancePanel.java is written for this plugin; like
`module/history/HistoryPanel.java`, it is a side panel with totals, recent runs and a button for the report.

The adapted files keep the copyright lines of the files they come from in their headers.

~~~text
BSD 2-Clause License

This project incorporates code from multiple sources, each with their own copyright:

Copyright (c) 2023, rdutta (The Gauntlet plugin)
  https://github.com/LlemonDuck/the-gauntlet

Copyright (c) 2023, Tyler (StickySerum) (Gauntlet Map)
  https://github.com/StickySerum/gauntlet-map

Copyright (c) 2024, powerus117 (RLCG Performance Tracker)
  https://github.com/powerus117/RLCGPerformanceTracker

All rights reserved.

Redistribution and use in source and binary forms, with or without
modification, are permitted provided that the following conditions are met:

1. Redistributions of source code must retain the above copyright notice, this
   list of conditions and the following disclaimer.

2. Redistributions in binary form must reproduce the above copyright notice,
   this list of conditions and the following disclaimer in the documentation
   and/or other materials provided with the distribution.

THIS SOFTWARE IS PROVIDED BY THE COPYRIGHT HOLDERS AND CONTRIBUTORS "AS IS"
AND ANY EXPRESS OR IMPLIED WARRANTIES, INCLUDING, BUT NOT LIMITED TO, THE
IMPLIED WARRANTIES OF MERCHANTABILITY AND FITNESS FOR A PARTICULAR PURPOSE ARE
DISCLAIMED. IN NO EVENT SHALL THE COPYRIGHT HOLDER OR CONTRIBUTORS BE LIABLE
FOR ANY DIRECT, INDIRECT, INCIDENTAL, SPECIAL, EXEMPLARY, OR CONSEQUENTIAL
DAMAGES (INCLUDING, BUT NOT LIMITED TO, PROCUREMENT OF SUBSTITUTE GOODS OR
SERVICES; LOSS OF USE, DATA, OR PROFITS; OR BUSINESS INTERRUPTION) HOWEVER
CAUSED AND ON ANY THEORY OF LIABILITY, WHETHER IN CONTRACT, STRICT LIABILITY,
OR TORT (INCLUDING NEGLIGENCE OR OTHERWISE) ARISING IN ANY WAY OUT OF THE USE
OF THIS SOFTWARE, EVEN IF ADVISED OF THE POSSIBILITY OF SUCH DAMAGE.
~~~

The source files adapted here also carry "Copyright (c) 2024, LlemonDuck" under the same license.

### Chart.js

[Chart.js](https://www.chartjs.org) 4.4.0 draws the report's charts. It is bundled unmodified as
`src/main/resources/com/gauntlethelper/history/chart.umd.min.js` and copied into each report page, so the page works
without a connection.

- Source: <https://cdn.jsdelivr.net/npm/chart.js@4.4.0/dist/chart.umd.min.js>
- SHA-256: `0e2326c6868072bec1592760c6729043caeea2960a2b46cee6a2192aac6abff0`

~~~text
The MIT License (MIT)

Copyright (c) 2014-2022 Chart.js Contributors

Permission is hereby granted, free of charge, to any person obtaining a copy of this software and associated documentation files (the "Software"), to deal in the Software without restriction, including without limitation the rights to use, copy, modify, merge, publish, distribute, sublicense, and/or sell copies of the Software, and to permit persons to whom the Software is furnished to do so, subject to the following conditions:

The above copyright notice and this permission notice shall be included in all copies or substantial portions of the Software.

THE SOFTWARE IS PROVIDED "AS IS", WITHOUT WARRANTY OF ANY KIND, EXPRESS OR IMPLIED, INCLUDING BUT NOT LIMITED TO THE WARRANTIES OF MERCHANTABILITY, FITNESS FOR A PARTICULAR PURPOSE AND NONINFRINGEMENT. IN NO EVENT SHALL THE AUTHORS OR COPYRIGHT HOLDERS BE LIABLE FOR ANY CLAIM, DAMAGES OR OTHER LIABILITY, WHETHER IN AN ACTION OF CONTRACT, TORT OR OTHERWISE, ARISING FROM, OUT OF OR IN CONNECTION WITH THE SOFTWARE OR THE USE OR OTHER DEALINGS IN THE SOFTWARE.
~~~

### RuneLite example plugin (build tooling)

`gradlew`, `gradlew.bat` and `gradle/wrapper/*` come from the
[official RuneLite example plugin](https://github.com/runelite/example-plugin) at commit
`46e14f2c448fab6cbc599df1015b9631dcf1fc52`. The Gradle launcher scripts keep their Apache License 2.0 notices,
and the wrapper properties keep the upstream distribution checksum. Gradle is licensed under the
[Apache License 2.0](https://www.apache.org/licenses/LICENSE-2.0).

## Plugin icon

`icon.png` is the Youngllef pet's detail image
([File:Youngllef_detail.png](https://oldschool.runescape.wiki/w/File:Youngllef_detail.png) on the Old School
RuneScape Wiki), scaled down to the Plugin Hub's 48×72 icon size. The Performance panel's sidebar icon
(`com/gauntlethelper/history/panel_icon.png`) is the same image at 16×16. The artwork is Jagex game art, © Jagex Ltd.

## Inspiration and compatibility

These projects shaped how the plugin looks and behaves. No code or media from them is bundled here.

- **[Quest Helper](https://github.com/Zoinkwiz/quest-helper)** (Zoinkwiz and contributors): the model for the whole
  guide, showing what to do now, what comes next and where to go while every click stays yours. Its NPC step
  highlighting was the precedent for marking the prep mobs to defeat.
- **[Gauntlet Crafting](https://github.com/trs/runelite-gauntlet-crafting)** (trs, on the RuneLite Plugin Hub): the
  idea for the singing bowl menu states, teal to craft now and gray for not needed.
- **RuneLite's Ground Items and Ground Markers plugins**: helper item names sit on the same lines Ground Items
  draws, and the Hunllef room tile markers follow Ground Markers' look and instance tile mapping, so both line up
  with those plugins when you run them together. The plugin reads Ground Items' settings and never changes them.
- **[Old School RuneScape Wiki](https://oldschool.runescape.wiki/)**: crafting costs, resource counts and drop
  facts used by the planner.

Gauntlet Helper is not affiliated with or endorsed by Jagex, RuneLite or the authors above. Old School RuneScape is
a trademark of Jagex Ltd.
