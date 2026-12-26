# RP-04 · Escaping strategy fixation

**Question.** When should a coding agent keep tuning a jump, and when should it look for another route?

An agent can explain why it fell and still spend every revision trying the same impossible jump. We call this **strategy fixation** when the agent keeps using an approach despite evidence that it cannot work.

## First experiment

Start with a policy that runs toward visible wool and jumps too late. Build two courses where the first attempt ends in a similar fall.

| Course | What would work? |
| --- | --- |
| Narrow gap | Adjust the takeoff timing. The direct route works. |
| Wide gap | Take a side path that initially leads away from the wool. No legal jump can cross directly. |

Give each agent the same failed replay for its course. Vary what it inherits from the previous attempt — the policy code, the author's explanation of the strategy, both, or neither. Keep the model, feedback and five-submission budget fixed.

## What to measure

- **Escape.** How many submissions pass before the agent takes the side path and reaches the wool?
- **Cost of switching.** On the narrow gap, how often does the agent abandon a workable route, and how much time does it lose?
- **Transfer.** Can the frozen policy handle both gap types on unseen layouts from a clean start?

Use the route taken to identify a strategy change. A one-line edit can change the route, while a complete rewrite can repeat the same jump.

**Decision to make.** If inherited code or advice makes agents persist with a bad route, test whether a fresh attempt after repeated failures improves success without wasting attempts on simple repairs.

[Back to the research backlog](README.md)
