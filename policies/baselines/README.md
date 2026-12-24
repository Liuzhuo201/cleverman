# Baseline roadmap

The [scout baseline](scout.js) scans quadrants, explores square waypoints if necessary, remembers a red wool sighting and jumps at obstacles. It aims from eye height and holds attack on a matching crosshair hit. Run it with `python -m harness run`. The remaining comparisons are planned.

| Policy | Research question |
| --- | --- |
| Seeded random walk with legal actions | How often does incidental exploration succeed? |
| Reactive wall following and visible-target pursuit | How much can a memoryless heuristic achieve? |
| Frontier exploration with a voxel map and A* | How much does explicit memory and route planning help? |
| SLAM with exploration and local obstacle avoidance | How robust is mapping when localization is uncertain? |
| Reinforcement learning with a recurrent policy | Can learned exploration transfer to unseen terrain? |
| Adapted historical Cleverman skills | How does a hand-written controller perform under the same interface? |

With exact global pose available, mapping and planning form the appropriate default comparison. Evaluate full simultaneous localization and mapping (SLAM) in a separate relative or noisy pose track. Give every policy in that track the same input quality.

Record training worlds, compute, pretraining, reward shaping and tuning effort for reinforcement learning (RL). Disallow training on hidden seeds. Report pretrained and from-scratch results separately. The archived controller needs an interface audit before it can be a fair baseline.
