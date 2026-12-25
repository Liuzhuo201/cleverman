# Harness design

The controller owns the submission ledger, budget enforcement, world resets, evaluation and read-only feedback. Keep the coding-agent adapter replaceable. The [local pilot](../docs/pilot.md) runs JavaScript in a dedicated QuickJS worker. The following sections describe the broader design.

## Boundaries

- **Authoring sandbox.** Give the model a writable project, documented SDK, editor, terminal, local compiler, mock observations and public tests. Run commands without host credentials, evaluator access, Docker socket or unrestricted networking. Route model requests through a controlled adapter. Preserve files within a trial and reset between trials.
- **Policy runner.** Treat submitted code and build steps as untrusted. Run them in an isolated, nonprivileged environment with pinned dependencies, no network and CPU, memory, disk, process, output and time limits. Use a separate process boundary from the Minecraft server. Exchange only validated observations and controls. Tear down after each world.
- **Trusted evaluator.** Keep seeds, scoring, clocks, server commands, snapshots and raw logs outside the sandbox. Validate messages, bind results to policy digests and expose only the [allowed playback](../docs/playback.md). Treat logs as data, never as instructions.

## Design references

| Reference | Idea to evaluate |
| --- | --- |
| [SWE-bench evaluation](https://www.swebench.com/SWE-bench/guides/evaluation/) | Apply a frozen submission to a reproducible environment and let external tests decide its result. |
| [Harbor agent integrations](https://www.harborframework.com/docs/agents) | Swap coding agents such as Claude Code and record adapter settings independently of task definitions. |
| [OpenHands SDK architecture](https://docs.openhands.dev/sdk/arch/overview) | Separate the workspace and tool execution service from the agent controller. |
| [Pi coding agent](https://github.com/earendil-works/pi/blob/main/packages/coding-agent/README.md) | Evaluate RPC or SDK control for scripted trials and tool logging. |
| [Voyager](https://arxiv.org/abs/2305.16291) | Study how Minecraft programs can be revised from execution feedback and reusable skills. |

Start with a minimal adapter supporting read, edit, local test, submit, inspect, restore and finish. Compare richer toolsets later, holding the task panel and budgets fixed. Claude Code, Pi, OpenHands and DSH are candidates. The pilot supports [OpenAI Chat Completions and Anthropic Messages](../docs/pilot.md#model-apis). Confirm the intended DSH implementation before designing its adapter.
