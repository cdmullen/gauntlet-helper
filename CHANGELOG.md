# Changelog

## 1.3.1

### New

- The performance report has a new header, with the number of fights and the dates of the first and last, and a card with your success rate, wins, deaths and latest 25 fights. Beside it is your latest fight with its outcome and time.
- The performance report shows your prep, kill and total times: a column for each in the table, your average and best of each in the summary, and charts of your prep and kill times. Kill times cover every fight you've saved. Prep and total times start with fights saved from this version on.
- Show deaths, a button above the performance report's charts (off at first), adds each death between your successful runs, in red.
- Hide averages, a button beside Show deaths, hides the average line, such as 5-run average, in every chart; Show averages brings it back.
- The performance report's table has a Lost ticks column with the ticks you lost in each fight.
- Every fight in the performance report has a number, deaths included: the first column of the table, and the same number in the charts. Point at a chart to see a fight's number and date.
- Point at a column heading in the report's table to see what it counts.

### Changes

- The report's Tick Efficiency chart ends at 100% and starts near your lowest fight instead of at zero, so you can see the differences between your runs.
- The report shows your success rate instead of your average ticks, and its table no longer has a Ticks column. Point at a kill time to see the fight's exact ticks.
- The report's table has faint lines between its columns, so each value is easy to match to its heading.
- The report's column headings and chart labels are in plain words, such as Damage taken instead of Damage and 5-run average instead of 5-Run MA.
- The report's small text is easier to read, most of all in light mode.
- Dates in the report and the side panel are easier to read, such as Dec 4, 10:38 AM. Fights from earlier years show the year instead of the time, and the report uses your browser's language. Point at a date in the report's table for the full date and time.

### Fixes

- Copy report path tries again when another program is using the clipboard, and its button now says when the path couldn't be copied or the report couldn't be written, instead of staying unchanged.

## 1.3.0

### New

- Performance settings section, for seeing how well you fought Hunllef once the fight is over. Nothing about a fight is shown until it's over.
- Track performance (on by default). Saves each Hunllef fight's stats on your computer: ticks, lost ticks, prayer and attack style mistakes, tornado and floor tile hits, damage and DPS. It shows nothing by itself.
- Performance overlay (off by default). Your last fight's stats in the Gauntlet lobby.
- Performance panel (on by default). A side panel with your recent Hunllef fights and a button that copies the path of a report of all of them, with charts of how you improve over time. Paste the path into your browser to open the report. The Corrupted and regular Gauntlet are kept separate.
- Report wrong attacks as lost ticks (off by default). Counts attacks into Hunllef's protection prayer as lost ticks in the overlay, the panel and the report.

### Changes

- The room map always uses Gauntlet Map's tiles now. The Map style setting, with its plain Simple style, is gone.
- The Show current room resources setting is gone. Your own room on the room map shows your marker.

### Fixes

- When fishing spots you've already found have enough fish for what you still need, the guide goes to them instead of lighting another room farther along.
- The sceptre is no longer marked to drop while the guide is still going to light another room.
- While you pick up an item, Next now shows the resource the guide goes to afterward.
- On the way to a demi-boss you still need, the guide now goes to the demi-boss instead of the resources in its room.
- After a demi-boss kill, Next points at the door the guide takes, no longer skips a kill in the same room, and no longer shows fish the guide won't go to yet.
- When picking up an item fills your inventory, Next now shows the trip home.
- While you fight a demi-boss, Next now shows the resources you still need in its room.
- While hunting demi-bosses, the guide no longer sends you back to a previous room to kill an enemy you walked past.
- Before the last demi-boss, the guide now lets you catch one more fish when fish are all you still need.
- The guide no longer tells you to teleport home while you still have resources to gather in the room during the demi-boss hunt.
- With a full inventory at home and resources still to gather, the guide now tells you to leave one cooked fish there instead of only asking you to make space.

## 1.2.1

### Fixes

- Spare shards are no longer marked to drop while gathering additional resources.
- While you're out gathering the last resources, shards from gathering no longer send you back home early.
- No more brief walking path flashing up while the teleport crystal is casting.
- After a kill, the next enemy no longer flashes as the target before the drop appears.
- The resource shown as Next is now the one the guide picks next, instead of switching to a different spot once the current one is done.
- Smaller code size for Plugin Hub review. No change in behavior.

## 1.2.0

### Changes

- With T1 or T2 armor configured, the first loop now only includes a kill for the weapon frame. Gathering covers the shards for the first trip home. Also suggests crafting vials and making dust before T1 armor, so potions are made consistently every run.
- In the first loop, grinding dust now waits until home instead of happening during the loop, leaving room for more fish.

### Fixes

- When configured for T2 armor, if time runs low at home and an armor upgrade can't be afforded, the guide now marks its shards and materials to drop instead of getting stuck on making inventory space.
- After demi kills, the guide now recommends searching nearby rooms for remaining resources rather than teleporting home immediately.
- On the teleport home after the demis, Next now lists everything still left to gather.
- The README is shorter and easier to read.

## 1.1.0

### New

- Room map (off by default; turn it on with Overlay → Map overlay). A 7x7 map of the dungeon in the top-left corner during prep. It shows only what you've seen: lit rooms, your room, home, Hunllef, and the resources and demi-bosses seen in lit rooms. Unlit rooms show only the fixed layout: the guaranteed demi rooms in red, the other edge and corner rooms in orange.
- Map settings section: Map style (Classic, which uses Gauntlet Map's tiles, or Simple), tile size, opacity, resource icons (with the option to hide completed ones), current room resources, current room highlight and the room map route.
- Guaranteed demi doors (Highlights, on by default). A soft-red "Demi room" label floats past each unlit doorway into a guaranteed demi room you haven't found yet. It shows only while a demi upgrade you selected is still missing.
- Now conflicts with Gauntlet Map, so having both enabled switches one of them off.

### Fixes

- Teleports home first after the demis when the last resource is closer to home.
- At home, every raw fish is cooked before the barrier, and cooking at the range finishes before the bowl. Cook paddlefish now shows ×n.
- The sceptre is kept while another trip out of home is still ahead, and is dropped before a teleport home.
- Returns home for the staff after a frame drops mid-hunt.
- During the demi hunt, freeing an inventory slot cancels a return home that a full inventory forced.
- When the demi sweep directions are tied, it goes the way that passes a known needed resource.
- Once you have a weapon's demi-boss drop, buying vials no longer spends the shards you need to attune that weapon.
- Clearer wording when a repeat demi kill offers another chance at the wanted drop.
- Singing bowl: no more yellow. Wanted recipes you won't craft this visit are shown plain.
- "Store fish" is now "drop fish / fish left at home" throughout. The wording for Craft T1 armor, Fish, Weapon upgrades and the tooltips is clearer.
- Boss tile and resource overlays now draw under overhead text. Room markers are outline only.
- Hunllef room tile markers are outline only, with no fill.
- The "Hide the game's Time Left box" config now also hides the box during the Hunllef fight.
- The top-left corner now stacks the map, then the timer, then the guide panel, then other plugins' infoboxes.
- The "Mapping" settings section is renamed "Minimap", and your saved settings are kept.
- Attempt recording stops for the rest of an attempt after a write failure, instead of starting new files and deleting older recordings.
- Less work every game tick, especially outside the Gauntlet.

## 1.0.0

First release: step-by-step prep guidance for the Corrupted and regular Gauntlet, with resource targets, routes and crafting cues.
