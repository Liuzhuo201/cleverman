# Cleverman field guide for Minecraft 26.3

Every Cleverman runs the same rules. Use an expendable world because they hunt livestock, harvest trees and alter terrain. The night hunt is enabled by default in 0.8. Give the bot a full morning near livestock, trees and exposed rock. A spawn egg gives it no equipment.

## Watch a plan unfold

Replace Clever_12345678 with the name above the bot. Use cheats or game master permission.

```mcfunction
/cleverman status Clever_12345678
/cleverman skill Clever_12345678 night_hunt off
/cleverman skill Clever_12345678 night_hunt on
```

Status shows the immediate action, the longer goal, hunger, eligible kills by species and the enabled skills. Settings belong to the current controller. Stopping and restarting it clears the plan. There is no saved memory across world reloads.

## Daytime checklist

The bot checks its actual inventory again after interruptions. A missing ingredient can send it back to an earlier task. Nearby threats, air and eating can interrupt work. The stages describe the next need. The bot can take an opportunity such as picking up coal while searching for stone.

| Condition | What to do | Skill |
|---|---|---|
| No food | Pick up visible food. Otherwise pursue an adult cow, pig or sheep, hit at player reach when the attack is charged and collect the meat. Skip named, leashed, ridden and baby animals. | hunt |
| Need wood | Look for a soil-rooted trunk with natural leaves. Approach the base, break up to five logs, collect the drops and check for apples. | wood |
| Have logs | Turn logs into planks. Use four planks for a workbench and two for sticks. Place the bench and use three planks and two sticks for a wooden pick. | craft |
| Have a pick | Break visible stone, collect cobblestone and return to the bench. Budget three cobble for the stone pick, two for a sword and eight for a furnace. Make extra sticks when needed. | mine, craft |
| Need a shield | Mine coal with a pick. Use a stone or iron pick on exposed iron ore. Place the furnace, load raw iron and coal and return for the ingot. Combine it with six matching planks at the bench. | mine, craft, shield |
| Shield made and daytime left | Use the furnace for beef, pork or mutton and more iron. Reuse remaining heat. Make and equip an iron chestplate for eight ingots, then leggings for seven. With two more ingots and a stick, make an iron sword. The sword can also take priority late in the day. | craft, shield, night_hunt |
| Equipped | Aim for four food items before dusk. Keep scouting and check for local threats. | hunt, night_hunt |
| Short of air | Abort the dive, ascend and recover air. When safe, swim toward the destination or a bank. | swim |
| No patrol planned | Use matching wool and planks to craft a bed. If sleep is unavailable, collect dirt and try to enclose a standing space before dark. | sleep, shelter |

The bot remembers recent sightings of trees, rock, coal and iron and can revisit them after making tools. It searches exposed faces around foot level. Buried ore, inaccessible trees, blocked workstations and mixed wood supplies can stall the sequence. A shield is often the limiting item. If local iron is scarce, dropping a shield lets the bot use it after pickup. Turning off mining still allows dirt edits for navigation and shelter.

## Deciding whether to hunt

With combat and night_hunt enabled in the Overworld, start checking readiness at time 10500. Commit with a stone or iron sword, a shield with shield use enabled, at least one food item, 16 health points and 16 hunger points. Otherwise use the ordinary rest routine. A sealed shelter takes priority.

From 13000 through 22999, scout for visible zombies and skeletons up to 32 blocks away. Six direct killing blows on standard zombies or skeletons complete the goal. The counters reset at dawn. A kill from a fall, sunlight, another player or another mob type does not count. After completion the bot can sleep or seek shelter and still defend itself.

Patrol pauses when health falls below 15 or hunger below 17. Eat and recover when possible. Losing the weapon or shield, dropping below nine health or reaching 23000 cancels the commitment. A nearby threat can still force action during recovery. After equipping, the bot remembers a camp location and usually circles back beyond 22 blocks by day or 42 while patrolling. A chase or escape can override the radius.

## Combat decisions

| Situation | Response |
|---|---|
| Lone zombie or spider | Close with a sword, wait for a charged swing and try a descending hit when headroom allows. |
| Pillager, skeleton, spear or trident wielder | Detect at up to 18 blocks outside patrol. With a sword and shield, put the shield in the offhand, face the shooter, approach on level ground, strike and guard during cooldown. With a shield alone, block. Without equipment, escape. |
| Vindicator or hostile enderman | Keep distance while recharging and strike without a jump. Ignore a neutral enderman. |
| Witch or evoker | Close quickly with a weapon when isolated. Avoid spending time on a jump. |
| Phantom | Evade until it comes within striking range. |
| Enemy aligned with a drop | Check the ground behind it and attempt sprint knockback. |
| Creeper or overwhelming group | Sprint away, score routes against the visible threats and slow near an unsafe edge. A healthy equipped bot may engage a small group. Distant sightings alone do not trigger retreat. |

Use `/cleverman skill Clever_12345678 combat off` for an avoidance experiment. Turn off only `night_hunt` to keep defensive combat while favoring sleep. Turn off `hunt` to prevent active livestock hunting. Swimming is a safety skill and disabling it can lead to drowning.

## Results from the installed 0.8 build

In a Normal difficulty test with natural nighttime spawns, the bot made its iron chestplate by tick 4462, leggings by 7448 and sword by 8086. It killed four zombies and six skeletons, then reached dawn with 19.25 health and 20 hunger. The last four kills came during defense after the six-kill objective. The separate cliff arena ended with three kills of each type and 20 health. It survived all 19 individual matchups. The pillager died and the shield took five points of wear.

See the [recorded test output](tests/night-results.txt). These are individual results. Earlier development runs included falls, deaths to a spear and arrows, and nights with very few spawns. Resource availability and positioning matter.

## Reproduce the experiments

Run `python build.py patrol` for the full day and night. The arena supplies trees, cattle and exposed resources. A Survival bot starts empty with basal hunger enabled. During night the fixture releases alternating bow skeletons and zombies at fixed locations, up to ten opportunities. It does not assign their targets. They can move, fight and overlap. The trial requires equipment before night, six kills including both species and survival to dawn.

Run `python build.py threats` for separate encounters with a supplied stone sword, shield and food. Each attacker starts targeting the bot. Health and inventory reset between cases. The check runs for 550 ticks per case and requires survival, plus a dead pillager in that case. This measures short encounters. Neither trial estimates survival rates in arbitrary terrain or against a raid.


Run `python build.py wild` to test natural nighttime spawns. The experiment uses a flat test world with a plains area, four cows, two trees and a two-layer rock face with abundant exposed iron and coal. The extra ore gives the bot an opportunity to craft armor. The patrol arena has a smaller ore supply. It keeps the test chunks active and enables mob spawning at 13000 so daytime slimes on the low flat map do not consume the spawn cap. Minecraft selects the hostiles, positions and timing. No wave script, hostile target assignment or replacement supplies are used. Look for PLAN, WILD, PACK and Night hunt in the log. A run can fail through poor preparation, overwhelming groups, retreat outside the active area or insufficient kills.

The 19 matchup cases cover a crossbow pillager, zombie, skeleton, spider, spear husk, stray, drowned, axe vindicator, cave spider, large slime, witch, bogged, parched, zombie villager, silverfish, phantom, hostile enderman, evoker and creeper. Some can be survived by evasion. The test does not require an attack to land. It does not cover every weapon, enchantment, biome, structure or mob combination.
