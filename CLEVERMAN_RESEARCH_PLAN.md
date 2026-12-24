# Cleverman research plan

## Research question

Can agents running identical code with the same expert knowledge learn different useful roles, coordinate, and survive disruption better than independent generalists? Measure survival first. A persistent occupation that hurts survival is a failure.

## Experimental rules

- Give every agent the same recipes, tool requirements, food values, combat knowledge, building procedures and trading rules. It knows how to farm. It must discover where the water is.
- Use the same executable, initial policy, learning rate, equipment and preferences. Never branch on identity, assign professions, grant skill bonuses or seed personality differences. Log random tie breaks. Separate each agent's observations, inventory, promises and learned estimates.
- Allow only player actions. Test reach, occlusion, movement, break duration, inventory conservation, damage, hunger, hostile targeting, trading and block use against a human Survival player. Keep world setup and scoring privileges outside the controller.
- Start with an optional global metabolism rule in an isolated test world. Apply to all active Survival players including Clevermen. Add exhaustion each simulated tick, keeping vanilla activity costs and food processing. Aim for four extra food points per 24,000 ticks at rest with zero starting saturation. Calibrate empirically and compare 0, 4 and 8. Log saturation separately. Exclude paused time and offline agents. Avoid additional penalties until this effect is understood.

## Week one, one developer

**Prototype update.** The 26.3-Cleverman HMCL profile is staged. A separate headless Fabric GameTest run passed the forage scenario with occlusion, zombie interruption, real apple pickup and consumption, idle hunger and close-range creeper targeting. The other reported test is Minecraft's built-in control. Longer-range creeper checks were inconclusive. The visual client launch, human parity checks and ten paired trials remain open.

Target Minecraft Java 26.3, JDK 25, Fabric Loader 0.20.1, Fabric API 0.170.0+26.3 and Carpet 26.3+v260915. The original HMCL 3.15.2 profiles are 26.2 and 26.2-Fabric. Java 25.0.4.1 is available. The two mod jars in D:/mc/Cleverman-lab/26.3 passed SHA-512 and dependency metadata checks. The Carpet jar contains both fake player and action pack classes.

Use a separate HMCL game directory with only the target dependencies and a disposable save under D:/mc. Keep existing profiles and saves untouched. Use a development server for repeatable trials and the launcher for the final visual check. Keep reproduction off during week one. Record stable agent IDs, simulation tick, food transfers and deaths from day one.

1. **Body feasibility.** Spawn one Survival fake player. Verify movement, damage, hunger, pickup and zombie and creeper targeting separately with no competing targets. Compare to a real player. If parity fails, isolate the cause and record the gap before expanding AI.
2. **Physical actions.** Aim, walk, stop, attack a visible block, collect drops, select a hotbar slot and hold use to eat. Record attempted actions and observed outcomes. Test a wall and an unreachable target. Prioritize eating over mining if time is tight.
3. **Metabolism and instruments.** Run paired idle trials with equal starting state. Record tick, position, food, saturation, health, action, reason and outcome. Add deterministic reset and a simple trace viewer or text log.
4. **Perception.** Sample visible food drops and hostile entities within a limited view. Remember last seen position, time and confidence. Use short unobstructed routes in a flat arena. Reject hidden food and invalidate a missing target on revisiting it.
5. **Decision loop.** Prioritize imminent danger, then food need, then exploration. Interrupt food collection, retreat toward observed safe ground, reassess and resume if feasible. Bound retries. Log why each change occurred.
6. **Experiments.** Run ten paired layouts against a controller with danger interruption disabled. Begin hungry with an empty inventory and visible edible drops. Introduce a zombie during approach, then remove it on a fixed schedule. Include separate no-threat, blocked-view and missing-food tests. Measure survival, damage, food consumed, time to react and time to resume.
7. **Reproduce and review.** Run the demo in the isolated launcher profile. Archive versions, configuration, layout seeds, traces and failures. Report all trials. Decide whether the next bottleneck is embodiment, sensing or planning.

Proposed demo target in at least 8 of 10 threat trials is to survive, start retreat within 10 server ticks of first detection, and eat within 600 ticks after the threat clears. Verify that the food came from a real pickup. Count failures to detect separately and as failed trials. Compare damage and completion to the baseline. Ten trials are a smoke test. If integration consumes the week, deliver the body tests, idle calibration and unthreatened pickup/eating loop first.

## Research milestones after the demo

1. **Self-supply.** Extend to natural food acquisition, crafting, shelter, world edits, navigation and multi-day plans. Test a removed food source and a blocked route. Verify containers, furnaces and villager trades before relying on them.
2. **Learning.** Compare frozen and adaptive policies. Update estimated time, yield and risk by task and context from outcomes including failures. Use identical initial estimates, bounded exploration and occasional reassessment. Persist across reloads. Test reversal after resource locations change.
3. **Cooperation.** Add local observations shared through messages, bids for tasks, expiring claims, explicit transfers and requests for help. Compare independent agents, information sharing alone and full coordination. No shared omniscient map.
4. **Specialization.** Run matched worlds with learning and communication independently enabled or disabled. Track person-days alive, starvation deaths, output per labor hour, duplicated work, task shares by individual and recovery after loss of a supplier. Swap positions and equipment while preserving memory, then repeat with learned estimates reset. Separate effects of opportunity, tools and experience.
5. **Long horizon.** Test shared reserves, roads, settlement investments and teaching under resource shocks. Use held-out seeds and multiple repetitions. Report survival distributions, uncertainty, server tick cost and failure cases. Accept a claimed benefit only when it transfers to new worlds.

## Reproduction and population survival

After autonomous food production and cooperation work, ask whether a community can raise successors without exhausting its food supply. Start with a fixed population control. In the treatment, enable births and permanent death without automatic respawn. Measure persistence over many days and report extinction even if the surviving runs grow quickly.

Proposed first experiment, with all durations configurable and measured in simulated days

- Two adults independently agree to raise one offspring. Both must be free of existing commitments to another birth. Each estimates whether accessible food can feed dependents and the new arrival for two days. The controller must use observed stocks and promises. Give agents discretion over accepting risk.
- Each successful birth costs each parent 4 visible hunger points (two drumsticks) by default. Make the cost configurable. Include replenishing both parents in food forecasts. Immediately before birth, require each parent to retain at least 6 hunger points after payment. With the default cost, each needs at least 10. Defer if either falls short. Clamp saturation to the new food level and log both values before and after payment.
- Reserve real food once per agreement. Release claims if either adult withdraws. Commit both parents' hunger costs, the separate newborn ration, parentage and one safe spawn as a single birth event. Persist its ID across reloads. A failed or cancelled birth costs nothing. Test the 9/10-point boundary, concurrent requests, interrupted births and reloads for missing or duplicate charges.
- Every newborn runs the same code with expert game knowledge, ordinary player capabilities, empty inventory, fresh policy estimates and no inherited map, rank or profession. For three days it cannot reproduce. It can work immediately. Parents or other caregivers can share supplies, directions and equipment. Simulate dependence through lack of resources and local knowledge. Allow adoption if parents die.
- Start with a five-day cooldown per parent. Test different delays and food pressures. Treat the simulation population limit as a performance safeguard. Flag runs that hit it as censored. Avoid interpreting that ceiling as a sustainable population size.
- Compare no births, births without food planning, and births with reserve planning on matched seeds. Track survival to maturity, births and deaths per adult-day, food per capita, caregiver time, starvation, population over time and recovery after a harvest loss. Record adult and offspring survival separately.
- Later, vary teaching while keeping inherited knowledge constant. Test if a settlement retains its routes and skills after all founders die. Run age-related mortality as a separate treatment to distinguish generational replacement from growth.

## Sources for implementation

- [Carpet fake player](https://github.com/gnembon/fabric-carpet/blob/master/src/main/java/carpet/patches/EntityPlayerMPFake.java) and [action controls](https://github.com/gnembon/fabric-carpet/blob/master/src/main/java/carpet/helpers/EntityPlayerActionPack.java). Inspect the pinned release before use. Keep dependency-specific calls behind an adapter.
- [Fabric GameTest](https://docs.fabricmc.net/develop/automatic-testing) for repeatable fixtures.
- [Baritone](https://github.com/cabaletta/baritone) for later pathfinding research. Check server compatibility, perception boundaries and license before reuse.
