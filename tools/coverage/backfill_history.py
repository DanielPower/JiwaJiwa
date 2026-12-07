"""One-off (#1143): fills the coverage chart's history from before it existed. Not run by any workflow.

    git worktree add --detach WORKTREE origin/main
    python3 WORKTREE/tools/dictionary/build_dictionary.py
    python3 tools/coverage/backfill_history.py WORKTREE HISTORY [--gradle "..."]

Walks main back from today, swapping each picked commit's tools/stories into WORKTREE (today's code and
dictionary) and running :core:coverage there. It stops at the first commit that code can't read, and adds
the counts from before the first live row to HISTORY (the generated-docs branch's coverage/history.csv),
marked `backfilled`. Picked commits are each day's last (UTC) and the last merge of each run of story merges.
"""

import argparse
import csv
import io
import shlex
import shutil
import subprocess
import tarfile
from datetime import datetime, timezone
from pathlib import Path

# A merge changing this many files under tools/stories brings stories in; ones this close together are one stack.
STORY_FILES = 3
STACK_GAP = 10 * 60


def git(*args, binary=False):
    out = subprocess.run(["git", *args], check=True, capture_output=True).stdout
    return out if binary else out.decode()


def iso(seconds):
    return datetime.fromtimestamp(seconds, timezone.utc).strftime("%Y-%m-%dT%H:%M:%SZ")


def story_files(commit):
    return len(git("diff", "--name-only", f"{commit}^1", commit, "--", "tools/stories").splitlines())


def picked(log):
    """The positions in [log] (newest first) to count."""
    out, days, last_story = [], set(), None
    for i, (commit, when) in enumerate(log):
        day = iso(when)[:10]
        take = day not in days
        days.add(day)
        if i + 1 < len(log) and story_files(commit) >= STORY_FILES:
            # Walking back, a story merge starts a stack's pick unless a later one of the same stack follows close.
            take = take or last_story is None or last_story - when > STACK_GAP
            last_story = when
        if take:
            yield i


class Counter:
    def __init__(self, worktree, gradle):
        self.worktree, self.gradle, self.seen = worktree, gradle, {}

    def count(self, commit):
        """The counts for [commit]'s stories, or None and why if today's code can't read them."""
        try:
            tree = git("rev-parse", "--verify", "-q", f"{commit}:tools/stories").strip()
        except subprocess.CalledProcessError:
            return None, "no tools/stories"
        if tree not in self.seen:
            self.seen[tree] = self.run(commit)
        return self.seen[tree]

    def run(self, commit):
        stories = self.worktree / "tools" / "stories"
        shutil.rmtree(stories)
        with tarfile.open(fileobj=io.BytesIO(git("archive", commit, "tools/stories", binary=True))) as tar:
            tar.extractall(self.worktree, filter="data")
        report = self.worktree / "core/build/reports/coverage/coverage.csv"
        report.unlink(missing_ok=True)
        done = subprocess.run(self.gradle, cwd=self.worktree, capture_output=True, text=True)
        if done.returncode == 0:
            with open(report, newline="") as f:
                return next(csv.DictReader(f)), ""
        log = done.stdout + done.stderr
        # Anything but the tool itself failing (the build, a lock, Docker) says nothing about the stories.
        if "Execution failed for task ':core:coverage'" not in log:
            raise SystemExit(f"{commit}: the run failed before reading the stories:\n{log[-4000:]}")
        why = next((line for line in log.splitlines() if line.startswith("Exception in thread")), log[-2000:])
        return None, why


def main():
    p = argparse.ArgumentParser()
    p.add_argument("worktree", type=Path)
    p.add_argument("history", type=Path)
    p.add_argument("--branch", default="origin/main")
    p.add_argument("--gradle", default="./gradlew -PcoreOnly=true :core:coverage")
    args = p.parse_args()

    with open(args.history, newline="") as f:
        reader = csv.DictReader(f)
        header = list(reader.fieldnames)
        live = list(reader)
    for r in live:
        r["measured"] = r.get("measured") or "live"
    live = [r for r in live if r["measured"] == "live"]
    if "measured" not in header:
        header.append("measured")

    log = [(c, int(t)) for c, t in (line.split() for line in git("log", "--first-parent", "--format=%H %ct", args.branch).splitlines())]
    counter = Counter(args.worktree.resolve(), shlex.split(args.gradle))

    found, oldest, stop = {}, None, None
    for i in picked(log):
        commit, when = log[i]
        counts, why = counter.count(commit)
        print(f"{iso(when)} {commit[:9]} {'counted' if counts else 'unreadable'}", flush=True)
        if counts:
            found[i], oldest = counts, i
            continue
        # The picks skip commits, so step back from the last good one to find exactly where reading stops.
        for j in range((oldest if oldest is not None else -1) + 1, i + 1):
            counts, why = counter.count(log[j][0])
            if not counts:
                stop = (j, why)
                break
            found[j], oldest = counts, j
        break
    if oldest is None:
        raise SystemExit(f"Today's stories can't be read: {stop}")

    # Against the live rows, to show the two ways of counting agree.
    for r in (live[0], live[-1]):
        counts, why = counter.count(r["commit"])
        differ = {k: (r.get(k), v) for k, v in (counts or {}).items() if r.get(k) != v}
        print(f"check {r['date']} {r['commit'][:9]}: {why or differ or 'same as the live row'}")

    first_live = min(r["date"] for r in live)
    known = {r["commit"] for r in live}
    # The oldest readable commit is always kept: it's where the history starts.
    rows = [
        {"date": iso(log[i][1]), "commit": log[i][0], **counts, "measured": "backfilled"}
        for i, counts in sorted(found.items(), reverse=True)
        if iso(log[i][1]) < first_live and log[i][0] not in known
    ]
    header += [k for r in rows for k in r if k not in header]
    header = list(dict.fromkeys(header))
    with open(args.history, "w", newline="") as f:
        w = csv.DictWriter(f, header, restval="")
        w.writeheader()
        w.writerows(rows + live)

    # Put the worktree's stories back to today's.
    counter.run(args.branch)
    print(f"{len(rows)} backfilled rows" + (f", {rows[0]['date']} to {rows[-1]['date']}" if rows else ""))
    print(f"history starts at {iso(log[oldest][1])} {log[oldest][0]}")
    if stop:
        j, why = stop
        print(f"stops at {iso(log[j][1])} {log[j][0]}: {why}")


if __name__ == "__main__":
    main()
