# Player interface

Reuse the archived Survival player embodiment as a starting point. Keep the Minecraft server authoritative over physics, inventory, interaction reach and game events. The submitted program runs outside the server.

The proposed contract starts with a reset and a versioned task description. At each decision the policy receives its tick, pose, velocity, collision and health state, inventory, visible blocks and entities, current ray hit and the outcome of its previous inputs. Specify visibility, range, sampling cadence, units, input duration and timeout behavior in the SDK. Occluded and unknown cells must be distinguishable from observed air.

Return bounded movement, turn, jump, sneak, sprint, hotbar, use and attack controls. The evaluator validates the request and records which controls actually reached the game. Forbid world queries outside the interface, target coordinates, seed access, direct edits, teleportation, server commands and live model calls.

Allow private policy memory within an episode. Reset it between worlds. Keep the richer [post-run playback](../docs/playback.md) out of the live input channel.
