package clever;

// A per-agent allowlist. The priority policy lives in Brain, individual skills
// keep their own progress and can be interrupted by more urgent needs.
enum Skill {
    SWIM, WOOD, CRAFT, MINE, HUNT, COMBAT, SHIELD, SLEEP, SHELTER, NIGHT_HUNT
}
