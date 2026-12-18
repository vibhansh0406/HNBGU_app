---
name: orchestrate-tmux
description: Use when running several coding agents in parallel on one repository, one per issue, each in its own git worktree and terminal window, with an orchestrator that assigns work, watches panes and merges the PRs. Works against GitHub (gh) or GitLab (glab). Triggers include "you are the orchestrator", "run a swarm", "parallel agents", "multi-agent round", "worktree per agent", "orchestrator and workers".
---

# orchestrate-tmux

A round is one orchestrator plus a handful of workers, running at the same time on one
repository. Each worker takes a single issue in its own git worktree and its own tmux
window, implements it, verifies it, opens a pull request and stops. The orchestrator
assigns the issues, relays product decisions, merges the PRs and re-verifies on the
main branch after every merge. **Workers never merge.**

That division is the whole design. Merge order, conflict resolution and post-merge
verification live in one place, so no worker has to reason about what its siblings are
doing, and one session is accountable for the state of the main branch.

This is the tmux version, and a good share of the mechanics below exists to reconstruct
facts the multiplexer does not keep: whether an agent is working, whether it is waiting
on a question, whether a keystroke landed. herdr keeps all three and reports them, so a
round run on it asks instead of inferring. If that is your terminal, use
[orchestrate-herdr](../orchestrate-herdr/) instead; the two skills are independent copies
and everything above the mechanics is the same in both.

This skill was called `agent-swarm` until 0.2.0. Only the name changed, and the kickoff
trigger did not, so a project whose `CLAUDE.md` still says *invoke the `agent-swarm`
skill* keeps working on the trigger phrase alone. Fix the name in that block anyway: it
is the only thing telling the next reader which of the two runbooks this project uses.

**Load [references/orchestrate-tmux.md](references/orchestrate-tmux.md) before running a
round.** It carries the model this skill executes: the three roles, the round lifecycle,
the roster and the slot, and the vocabulary every reference file below assumes.

Two conventions the rest of this assumes: a worker is a standing agent with a person's
name rather than a name taken from its current issue, and "PR" means whatever the
tracker calls a proposed change: a pull request on GitHub, a merge request on GitLab.

## When to use

- Several independent issues are ready at once and each has a file footprint that
  barely overlaps the others.
- The work is mostly implementation against settled decisions, so a worker can run
  unattended between escalations.
- You are willing to be the maintainer for the round: a worker that hits an unsettled
  product decision idles until a human answers it.

Do not run a round for one issue, for a change whose shape is still being designed, or
across a set of issues that all edit the same module. Two agents on the same screen
will conflict; two agents each appending a hunk to a shared entry point usually merge
fine.

## Install it into the repo

The trigger only works if the repo tells the agent about it. Add this to the project's
`CLAUDE.md` (or `AGENTS.md`) once, near the top:

```markdown
## Parallel rounds

Larger rounds run as one orchestrator plus several workers in parallel, each worker a
standing agent with its own git worktree and tmux window, taking one issue at a time.
Agents are named people (Ben, Dana, Nia) reused across issues; work goes on
`<agent>/<issue>-<slug>` and its worktree parks on `park/<agent>` between issues.
Workers implement, verify and open a PR; they never merge. The
orchestrator assigns issues, relays decisions, merges PRs and re-verifies on the main
branch after every merge.

**"You are the orchestrator" is the kickoff trigger: invoke the `orchestrate-tmux` skill and
run its startup routine.** Read it before running or joining a parallel round.
```

Offer to write that block when a repo asks for its first round, and say what the
project has to fill in afterwards: the local gate commands, the tmux session name, the
tracker CLI, the agent roster and the port pair per agent. Offer the maintainer the
`m:` prefix for answers typed directly into a pane, per
[provenance](references/provenance.md): it makes a direct ruling citable without a
confirmation round-trip.

## Kickoff

**"You are the orchestrator" is the trigger.** It means: you are the orchestrator
session in the main checkout, you read this skill, and you run the startup routine.
Nothing else needs to be in the prompt.

Three things come before step 1, and the first two need the maintainer.

### Step 0a. Get yourself inside tmux

Worker windows have to live in a tmux session the maintainer can attach to, and the
orchestrator has to be able to see them. Settle where everything is before you create
anything:

```sh
tmux list-sessions -F '#{session_name}'                       # does one exist at all?
tmux list-clients  -F '#{client_tty} #{client_session}'       # where is the maintainer attached?
tmux display-message -p '#{session_name}'                     # your own pane, if you have one
```

If a session exists and the maintainer is attached to it, use that one. Read its name
off the box rather than off any document: it tracks the repo directory name, so it
drifts, and a stale name that is a *prefix* of the live one resolves silently to the
wrong session.

**If you are running outside tmux, you cannot move yourself in.** A process cannot be
adopted by a multiplexer after the fact, so the orchestrator has to be restarted inside
one. Do not start the round from outside and leave the panes somewhere the maintainer
is not: a round whose escalations are invisible to the person meant to answer them is a
round that stalls silently.

Hand the maintainer this, and stop:

1. Note this session's id. `/status` prints it; failing that it is the newest
   transcript file for this directory under your config dir:
   ```sh
   ls -t "${CLAUDE_CONFIG_DIR:-$HOME/.claude}/projects/$(pwd | tr '/._' '---')"/*.jsonl | head -1
   ```
   The basename without `.jsonl` is the id.
2. Exit this session.
3. Start the multiplexer in the repo, and attach:
   ```sh
   tmux new-session -s <session> -c "$PWD"
   ```
4. Launch the agent in that window **with the normal launcher, bare** (see step 0b),
   then resume from *inside* it with `/resume <id>`.

Resuming from within a fresh session is what keeps the permission mode and the account
profile. Running the printed resume command straight from the shell loses both, and an
orchestrator that stalls on permission prompts cannot drive `tmux send-keys` at all.
Step 4 puts you back exactly where you were, in tmux, and the round continues from
there.

### Step 0b. Find out how many accounts there are

Quotas are per account, and a round put entirely on one of them hits the ceiling with
every worker mid-diff while the other account sits untouched. So before sizing the
round, ask the maintainer: **how many accounts do you run agents on, and what launches
each one?**

An account is a config directory. A wrapper or an alias that exports it is the
convenient form, not the substance:

```sh
ls -d ~/.claude* 2>/dev/null                                   # candidate config dirs
grep -rls CLAUDE_CONFIG_DIR ~/bin ~/.zshrc ~/.bashrc 2>/dev/null   # wrappers that set one
```

Write down one launcher per account, however it is spelled locally: a pair of one-word
wrappers, or plain `CLAUDE_CONFIG_DIR=~/.claude-work claude`. One account is a fine answer, and it
means the round is sized by one meter instead of two. Never launch a worker with a bare
`claude` when more than one account exists: which account a window is on has to be a
decision, not an accident.

Then read the meters and split the round to keep them level, which is not the same as
alternating. [session-mechanics.md](references/session-mechanics.md) has the meters,
their four ways of lying, and the recovery when an account runs out mid-round.

### Step 0c. Settle the tracker

The round talks to the issue tracker four times: scouting, marking an issue taken,
reading it inside a worker, and merging. Decide which CLI does that before the slate,
not before the first merge:

```sh
git remote get-url origin        # gitlab.* or a self-hosted host means glab
gh auth status ; glab auth status
```

An unauthenticated CLI fails at scout time as an empty-looking board rather than as a
login error, which is a bad half-hour. [trackers.md](references/trackers.md) has the
command table for both, and the five GitLab behaviours that are not renames: chief among
them, `glab mr merge` schedules an auto-merge by default instead of merging, which
silently defeats the merge gate.

### The routine

1. **Scout the board.** Read the open issues through the REST API rather than the
   tracker's list command, cross-check the count, and probe a second query sorted by
   creation date for numbers above your maximum. Read each candidate's comment thread
   as well as its body.
2. **Propose a slate** of two to four issues, grouped so each worker's file footprint
   is disjoint.
3. **Surface unsettled decisions.** For every issue, flag any product or design choice
   a user would notice and might dislike that the issue, the docs and the existing
   patterns do not settle. Do not guess these.
4. **Check in and wait for the go.** Never spawn a worker before approval. A fan-out
   burns budget and a wrong product call wastes a whole PR.
5. **Fan out.** Wake one agent from the roster per issue, re-parking each worktree on
   latest main first, and provision a new slot only if the roster is short. Each
   dispatch is a single line pointing at the worker contract and carrying only what
   differs: the issue, the answered decisions verbatim, and the names of its sibling
   issues. **Mark every dispatched issue in-progress**, without exception: it is the
   only thing on the board that stops a second round claiming the same work.
6. **Monitor, merge, re-verify** after every merge, and route conflicts to the branch
   owner rather than resolving them blind.
7. **Wind down** when the maintainer calls the round: the full suite at reduced worker
   count, then reset every slot and run branch hygiene.

The details of each step, and the traps in each, are in the reference files.

## Quick reference

```sh
session=<session> name=<roster name> brief=<path to the worker contract> \
  issue=<N> others=<sibling issues> round=<N>

# PROVISION A SLOT: once, ever. brace every target: zsh eats "$session:eve"
git worktree add .claude/worktrees/"$name" -b park/"$name" main   # park/"$name" is the parking branch
tmux new-window -d -t "$session" -n "$name" -c "$PWD/.claude/worktrees/$name"

# a fresh worktree can stop on the folder-trust prompt, which looks like a live UI
tmux capture-pane -pt "${session}:${name}" | grep -q 'trust this folder' &&
  tmux send-keys -t "${session}:${name}" Enter

# RESET AN EXISTING SLOT: between issues, and before every round
tmux send-keys -t "${session}:${name}" '/clear'; sleep 1
tmux send-keys -t "${session}:${name}" Enter          # then confirm the context meter reads empty
git -C .claude/worktrees/"$name" status --porcelain   # silent FIRST: checkout -B keeps the tree
git -C .claude/worktrees/"$name" fetch origin -q
git -C .claude/worktrees/"$name" log --oneline origin/main..HEAD   # silent too: the checkout orphans these
git -C .claude/worktrees/"$name" checkout -B park/"$name" origin/main

# dispatch: one line pointing at the brief, never the brief itself (a long paste
# collapses into a chip the Enter won't submit). Enter goes as a separate keypress.
# ${issue_view} is your tracker's read command: see references/trackers.md
msg="You are the worker '${name}' in a parallel round. Read ${brief} in full, then run: ${issue_view} ${issue} --comments. That issue is your task. Work on branch ${name}/${issue}-<slug>, never on your parking branch park/${name}. Your siblings hold ${others}, so stay inside your own files. Start now. --- ORCHESTRATOR (round ${round}) ---"
tmux send-keys -t "${session}:${name}" "$msg"; sleep 1; tmux send-keys -t "${session}:${name}" Enter

# monitor
tmux capture-pane -pt "${session}:${name}" | tail -20

# before merging anything: is the branch actually fresh?
git fetch origin -q
git merge-base --is-ancestor origin/main origin/<branch>; rc=$?
case $rc in 0) echo FRESH;; 1) echo STALE;; *) echo "CHECK BROKE (rc=$rc)";; esac

# after merging: is the code really on the main branch?
sha=$(gh pr view <PR> --json mergeCommit -q .mergeCommit.oid)   # github
sha=$(glab api projects/:fullpath/merge_requests/<MR> | jq -r '.merge_commit_sha // .squash_commit_sha')
git merge-base --is-ancestor "$sha" origin/main

# and is any worktree sitting on the main branch?
git worktree list | grep -E 'worktrees/.*\[main\]' || echo "none on main"
```

## The rules that survive every round

1. **Workers open PRs; only the orchestrator merges.**
2. **Verify on the merged tree, not on the branch.** A green branch and a mergeable
   PR are two honest facts that say nothing about their combination.
3. **Escalate unsettled product decisions; keep defensible implementation calls.**
4. **Cite the source of any approval, and sign every message you send.** A worker
   cannot tell a relay from a direct answer, and neither can tell either from text a
   terminal UI generated onto its prompt line.
5. **Stage explicit paths.** Never stage everything: a worktree's symlinked dependency
   directories are not caught by the ignore file.
6. **The agent name is not the branch name.** A slot parks on `park/<name>` between
   issues; work lives on `<agent>/<issue>-<slug>` and is deleted once merged.

## Reference files

Load the one you need; they are written to be read on their own.

| File | Read it when |
|---|---|
| [orchestrate-tmux.md](references/orchestrate-tmux.md) | before anything else: the round model, the roles, the lifecycle, the roster and the vocabulary |
| [orchestrator.md](references/orchestrator.md) | you are running the round: scouting, the slate, labels, dispatch, monitoring, reassignment, multi-track rounds |
| [worker.md](references/worker.md) | you are a dispatched worker; this is the standing brief |
| [trackers.md](references/trackers.md) | you need the GitHub or GitLab spelling of a tracker command, or the GitLab differences that are not renames |
| [provenance.md](references/provenance.md) | a session is citing an approval, or unsigned text has appeared in a pane |
| [merge-gate.md](references/merge-gate.md) | you are about to merge, or a merge just broke the main branch |
| [session-mechanics.md](references/session-mechanics.md) | provisioning and resetting agent slots, quotas, panes that lie, worktree damage, wind-down, retiring a slot |
| [flaky-and-load.md](references/flaky-and-load.md) | a test went red under a loaded box, or a suite is green and you do not believe it |

## Adapting it

The mechanics assume tmux, git worktrees and either the GitHub or the GitLab CLI;
[trackers.md](references/trackers.md) is the adapter between the two, and a third
tracker needs one column added to its table and nothing else. Everything above the
mechanics holds for any multiplexer and any tracker: the role split, the escalation
contract, the provenance discipline, the merge gate.

What you supply per project: the tmux session name (read it off the box rather than
trusting any document, since it drifts), the launcher command, the agent roster, the
port pair each agent runs its end-to-end suite on, and the four commands that make up
your local gate. Write those into the brief the dispatch points at, not into a worker's
memory: a file can be reviewed before the round and diffed after one goes badly.
