# Cleverman 0.8

updated on Dec.24th, 2026  
Branch haoqian active  

---  

See the [day and night survival guide](SURVIVAL_GUIDE.md) for conditional rules, equipment requirements, commands and experiments. Night hunting is enabled by default when equipped.

Experimental server-side Fabric mod for Minecraft Java 26.3. Each controlled Carpet fake player has an independent controller. Use a disposable Overworld with cheats enabled, a daylight cycle, open grass, dirt and nearby livestock. The bot moves, consumes food and can die.

## Build on Windows

Install JDK 25, Python 3 and requests. From this directory run

```powershell
python setup.py
python build.py test
python build.py mountain
python build.py patrol
python build.py threats
```

The setup script downloads the official server bundle, Fabric dependencies and pinned Carpet and Fabric API releases. The build uses javac directly. Tests use a separate Fabric GameTest server under `D:\mc\Cleverman-lab\26.3\headless`. Check its logs/latest.log and reports/report.xml. Only test fixtures use privileged world setup. Run `python build.py` to build without launching tests.

## Play in HMCL

On this machine select `26.3-Cleverman-0.8`. The isolated profile already contains the three jars. HMCL may download remaining assets and libraries on first launch. After rebuilding, copy the new build/cleverman.jar to that profile's mods directory with the game closed.

Use an isolated Java 26.3 instance with Fabric Loader 0.20.1. Put these three jars in that instance's mods directory.

- `build/cleverman.jar`
- `D:/mc/Cleverman-lab/26.3/fabric-carpet-26.3+v260915.jar`
- `D:/mc/Cleverman-lab/26.3/fabric-api-0.170.0+26.3.jar`

Keep the test jars out of the playable instance. Restart the game after updating the mod.

1. Enter Creative mode. In the Spawn Eggs tab choose **Cleverman Spawn Egg** (teal with a face). You can also search for Cleverman in English or use the Chinese item name in Chinese.
2. Right-click the top of a solid block with two air blocks above it. Choose open flat terrain. Carpet may take a few seconds to resolve the new player's name.
3. The new Survival player starts exploring on its own. Drop an apple nearby. At full hunger it keeps the apple for later. When hungry it eats from the hotbar.

If needed, use `/give @s cleverman:cleverman_spawn_egg`. The egg is Creative-only. Keep the mod installed on both client and server. Fake players leave when the world closes.

### Optional controls

Use the name shown above the bot in place of CleverTrial. Use `/cleverman status CleverTrial` to inspect the current action and hunger. Use `/cleverman start CleverTrial` to resume a stopped Survival fake player.

- `/cleverman stop CleverTrial` releases control. Use Carpet to disconnect the fake player separately.
- `/cleverman metabolism on` adds basal exhaustion for **all** Survival players, including humans. Default off. Disable with `/cleverman metabolism off`.
- Use `/cleverman skill CleverTrial mine off` to disable mineral gathering for one bot. Replace `off` with `on` to restore it. The status command lists enabled skills. Movement can still cut a dirt step and shelter building can still collect dirt.
- Control and metabolism reset on server restart. A new controller starts with every skill enabled.

## Survival rules

Use a disposable world. Clevermen can kill livestock and break blocks. They cannot reliably distinguish farms or landscaped trees from wilderness.

- Every two ticks, check for threats while on land outside a sealed shelter. Detect visible creepers and archers up to 18 blocks away. During patrol a creeper that is not targeting the bot triggers avoidance at 11 blocks. During patrol search up to 32 blocks for zombies and skeletons. Retreat from dangerous groups and creepers. Choose an open escape heading, sprint if hunger permits and briefly remember danger after sight is lost.
- Eat when missing at least three hunger points or when hungry and injured. Move food into the hotbar as needed. Pick up nearby supported food before hunting. With a reserve, work on tools and shelter.
- Pursue a visible adult cow, sheep or pig within 20 blocks. Skip babies and named, leashed or ridden animals. Attack at normal player reach and collect meat. The agent can eat raw beef, pork or mutton. During patrol preparation it can cook meat after making a shield.
- Check for a short trunk on soil with natural leaves. Mine visible logs within reach and watch for apples. Leaf decay and loot use normal Minecraft rules. An apple is never guaranteed.
- Survey short routes, preferring visible grass and ground outside recent search areas. The controller can jump a single step and walk down one or two blocks onto a clear, solid landing. It slows at a descent and rejects larger drops during route scoring. Cliffs, corners, water, dense forests and groups of monsters can still trap it.

All agents share the same decision rules. Each keeps a separate recent route history, prey choice, skill settings and work locations. There is no group communication, learning or reproduction yet. See [the research plan](CLEVERMAN_RESEARCH_PLAN.md).

### What to watch in 0.8

For a quick demonstration, spawn a bot in the morning near a short oak on grass and an exposed stone face. Drop an apple so it can start gathering wood without hunting. Watch the hotbar and use the status command. The controller checks higher priorities again every two ticks, so a threat can interrupt mining and a low air supply can interrupt a dive.

| Skill | Behavior and dependencies |
|---|---|
| `swim` | Enter water en route to a goal, search for a bank, dive briefly for visible food and surface to recover air. Swimming takes precedence over combat. Avoid flooded caves and strong currents. |
| `hunt` | Hunt for meat. Once equipped with a pick and food, try up to three additional sheep targets for wool if crafting and sleep are enabled. |
| `wood` | Harvest up to five logs per tree. Supports oak, dark oak, spruce, birch, cherry, jungle, acacia and mangrove logs where the trunk and soil checks pass. |
| `craft` | Turn logs into planks, place a crafting table, make sticks and a wooden pickaxe. Upgrade to a stone pickaxe and stone sword and make a furnace when enough cobblestone is available. The hunt plan can also cook meat, forge iron equipment and equip armor. Vanilla menus consume the ingredients. |
| `mine` | Use a pickaxe to gather visible stone, coal ore and iron ore nearby. Iron requires at least a stone pick. The bot searches at foot level and up to two blocks higher. It cannot excavate a mine shaft. |
| `shield` | With crafting enabled, smelt raw iron using coal and combine the ingot with six planks. With combat enabled, face an archer and raise the shield. A bot with only a shield may stay on defense. |
| `combat` | Use the weapon, enemy type, numbers, distance and health to decide whether to fight or retreat. Time sword swings on descent. Try to knock an enemy over an open drop when already aligned. |
| `night_hunt` | Prepare a sword, shield and food, then scout for six zombie and skeleton kills before dawn. Disable this skill for an ordinary shelter experiment. |
| `sleep` | Collect loose wool. Craft a bed with three matching wool and three planks at a table. Place and use the bed near nightfall in the Overworld. Normal multiplayer sleep rules apply. |
| `shelter` | Use the dirt shelter routine below when no bed is available or sleep attempts fail. A sealed shelter still runs its safety and exit routine. |

The bot can leave workstations and beds behind. It can lose access to a table or fail to find a flat placement site. A skill switch controls decisions, so disabling swimming in water can be fatal. A bot can damage terrain, including player builds.

Run each scenario separately using `python build.py` followed by one argument. The arenas isolate different skills and supply some starting materials.

| Argument | What the trial measures |
|---|---|
| `patrol` | Start empty at sunrise, prepare equipment, find released enemies and survive to dawn with six kills including both species. |
| `threats` | Survive 19 separate matchups with basic gear, including a crossbow pillager. |
| `wild` | Experimental full cycle with natural hostile spawning on a constructed pasture. |
| `tools` | Collect logs with crafting disabled, enable crafting and progress from the tree to stone equipment and a furnace. |
| `forge` | Start with logs, a furnace and a stone pick. Mine coal and iron, smelt and craft a shield. |
| `water` | Cross a six-block river for an apple, recover from low air at five blocks depth and dive for submerged food. |
| `battle` | Fight a live zombie, knock a stationary zombie off a ledge and block shots from a bow-equipped skeleton. The fixture supplies weapons and prompts one shot. |
| `rest` | Collect dropped wool, craft a bed from wool and birch wood, then enter it at night. |
| `test` and `mountain` | Run the earlier survival, navigation and pursuit experiments described below. |

## Movement in 0.6

The controller sets a direction every two ticks. Each tick it turns by at most 16 degrees during ordinary travel, using forward and sideways inputs to follow the route through the turn. Retreat allows 48 degrees per tick. Attacking, mining and block placement still aim directly.

An uphill destination, collision, visible obstruction or pause triggers a bounded A* search. Each search processes at most 480 queue entries. Level steps cost less than jumping, dropping two blocks, mining or placing dirt. The bot keeps useful corners and skips them once a direct route fits its body. If it repeatedly fails to move, or circles for three seconds without getting closer to a fixed goal, it drops that goal and temporarily avoids the area. This is local navigation. Long mazes, water and crowds can still trap it.

Use `/cleverman status <name>` to distinguish travelling from waiting for drops, eating, mining or spending the night inside shelter. The latter pauses are deliberate.

The final movement fixture in `tests/MovementTrial.java` puts a wall across a known destination and records travel time, peak turn, cumulative turn and pauses. It then closes the route and checks that the bot gives up and resumes exploration. See the DETOUR and RECOVERY entries in test output.

## Mountain navigation

The planner uses Minecraft ground navigation as a design reference. In the local Java 26.3 server, zombie melee goals and villager movement behaviors call PathNavigation. GroundPathNavigation uses WalkNodeEvaluator and PathFinder. Cleverman uses its own search because the controlled body is a Survival player and can change the terrain.

- The planner considers four horizontal directions, headroom and dry footing. It reads nearby loaded block geometry for routing, including terrain behind obstacles. Resource and enemy selection still require line of sight.
- On a two-block ledge the bot can remove the upper dirt or grass block to make a step, or jump and place one carried dirt block below itself. It replans after the change. The planner uses approximate action costs. It cannot tunnel through arbitrary rock or build long bridges.
- Escape searches score separation from the closest of all visible threats along each route and reward gaining height. The search budget is 390 queue entries. The bot avoids mining during a chase and avoids starting a pillar near enemies. For eight seconds after sighting danger, it discounts survey destinations near the last known threats.
- Use a disposable world. The bot cannot identify player-owned terrain. Status may show CUT or PILLAR when a terrain change is planned.

Run `python build.py mountain` for the isolated ridge fixture. The first three trials give the controller a destination and check that it can conserve a dirt block on a walkable route, cut a step on a soil face and consume one dirt block on a stone face. The fourth trial gives it five hostile creepers targeting it and no summit waypoint. The course rises five blocks with two offset passes. The test checks that at least three creepers move toward the bot while targeting it, that it reaches the upper plateau and that it survives through tick 240. RESULT and PURSUIT appear in the server log. Run `python build.py test` separately for the first-night and movement fixtures.

## First-night experiment

For the original shelter experiment, turn off `night_hunt` and `sleep`. Spawn one agent at sunrise on open grassland. Keep daylight cycling, use Normal difficulty and avoid sleeping through the night. Enable `/cleverman metabolism on` to match the trial. Watch the server console or run `/cleverman status <name>` with the bot's actual name.

| Overworld time | Intended behavior |
|---|---|
| Morning | Hunt or forage, keep food for later and avoid visible threats. |
| 6000 | Begin gathering ten dirt blocks if food is available. |
| 9500 | Give gathering priority even without a food reserve. |
| 10500 | Find a clear, level site with room to jump and a way out. Build four two-block walls around one standing space, a support and a roof. |
| Night | Stay inside the sealed hut. |
| 400 after sunrise | Break a two-block doorway and walk out. Resume eating, watching for threats and searching. |

The agent mines and places through player controls. It leaves holes and a partial hut behind. A late start, unsuitable terrain, interference by other entities or lack of soil can defeat this plan. Keep the world running for the entire test. No save/reload recovery is implemented.

The first-night stage of `python build.py test` uses a controlled arena. It checks a two-block descent to an apple and classifies a four-block cliff as unsafe. It then resets inventory and time, provides a live cow and grass over dirt, and runs 24,800 ticks with basal metabolism enabled. A zombie and a skeleton are placed outside at night. The test checks food acquisition, shelter, survival, departure and hunger. It does not measure survival rates across natural world seeds.
