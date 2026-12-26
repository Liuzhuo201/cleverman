# Experiment reports

| ID | Experiment | Main finding | Data |
| --- | --- | --- | --- |
| 001 | [Finding red wool with Scout and DeepSeek Flash](001-red-wool-pilot/README.md) | Both Scout and the revised Flash policy succeeded on both worlds. Scout finished sooner on each. | [Results](001-red-wool-pilot/results.json) |
| 002 | [DeepSeek Flash on the forest ridge](002-ridge-deepseek/README.md) | Submission 5 scored 40.25 on development, then fell on the holdout's last turn. | [Results](002-ridge-deepseek/results.json) |

## Publishing an experiment

Use one `NNN-short-title/` folder per experiment, even when it spans multiple trials. Add a row above. Put the research question, hypothesis, setup, baselines, results, behavioral analysis, limitations, follow-up questions and reproduction steps in `README.md`. Link to the accompanying `results.json` and any charts in `figures/`.

## Designing comparisons

Start with one model, one adapter and [Find the Red Wool](../tasks/find_red_wool/README.md). Repeat with matched world panels and several independent model trials. Change one factor at a time, including model, coding agent, tool permissions, token budget, playback detail or access to revision metrics.

Record trial ID, model revision, sampling parameters, adapter version, prompts, tools, task and API versions, world panel digest, runtime image, resource limits and random seeds where available. Keep private manifests separate from public records.

For each attempt store source digest and parent, budget usage, elapsed time, episode outcomes, termination reasons, playback references and change metrics. Include the selected attempt and hidden aggregate in the final report. Keep credentials, raw worlds and privileged traces outside version control. Publish aggregate results with the number of trials and uncertainty.
