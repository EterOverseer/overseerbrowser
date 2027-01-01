#!/usr/bin/env node
/**
 * Automatic SemVer release version calculator with custom 99 rollover.
 *
 * Rules:
 * - Source of truth: Git tags matching vMAJOR.MINOR.PATCH (never reset by deleted GitHub Releases).
 * - Baseline floor: --baseline (default 1.1.0), preventing downgrade below 1.1.0 even if latest tag is 1.0.2.
 * - Rollover:
 *     patch bump: patch + 1; if patch > 99 -> patch = 0, minor + 1; if minor > 99 -> minor = 0, major + 1
 *     minor bump: minor + 1, patch = 0; if minor > 99 -> minor = 0, major + 1
 *     major bump: major + 1, minor = 0, patch = 0
 * - Output (stdout): key=value lines suitable for $GITHUB_OUTPUT or --json.
 */

import { execFileSync } from "node:child_process";
import fs from "node:fs";

const SEMVER_TAG_RE = /^v(\d+)\.(\d+)\.(\d+)$/;
const SEMVER_PLAIN_RE = /^(\d+)\.(\d+)\.(\d+)$/;

function parseArgs(argv) {
  const opts = {
    bump: "patch",
    baseline: "1.1.0",
    overrideTag: "",
    tagsFile: "",
    json: false,
  };
  for (let i = 0; i < argv.length; i++) {
    const arg = argv[i];
    if (arg === "--bump" && argv[i + 1]) {
      opts.bump = argv[++i].trim().toLowerCase();
    } else if (arg === "--baseline" && argv[i + 1]) {
      opts.baseline = argv[++i].trim().replace(/^v/, "");
    } else if (arg === "--override-tag" && argv[i + 1] !== undefined) {
      opts.overrideTag = argv[++i].trim();
    } else if (arg === "--tags-file" && argv[i + 1]) {
      opts.tagsFile = argv[++i].trim();
    } else if (arg === "--json") {
      opts.json = true;
    } else if (arg === "--help" || arg === "-h") {
      console.log("Usage: calc-version.mjs [--bump patch|minor|major] [--baseline 1.1.0] [--override-tag vX.Y.Z] [--tags-file path] [--json]");
      process.exit(0);
    }
  }
  return opts;
}

function parseVersion(raw, requireVPrefix = false) {
  const s = String(raw || "").trim();
  const match = (requireVPrefix ? SEMVER_TAG_RE : SEMVER_PLAIN_RE).exec(s);
  if (!match) return null;
  const major = Number(match[1]);
  const minor = Number(match[2]);
  const patch = Number(match[3]);
  if (!Number.isSafeInteger(major) || !Number.isSafeInteger(minor) || !Number.isSafeInteger(patch)) {
    return null;
  }
  return { major, minor, patch };
}

function compareVersions(a, b) {
  if (a.major !== b.major) return a.major - b.major;
  if (a.minor !== b.minor) return a.minor - b.minor;
  return a.patch - b.patch;
}

function formatVersion(v) {
  return `${v.major}.${v.minor}.${v.patch}`;
}

function computeVersionCode(v) {
  // Strictly monotonic for all 0..99 minor/patch values and safe within Android signed 32-bit Int.
  // Also always greater than legacy versionCode (2) and runNumber offsets (100+run).
  const safeMinor = Math.min(Math.max(v.minor, 0), 99);
  const safePatch = Math.min(Math.max(v.patch, 0), 99);
  const code = v.major * 10000 + safeMinor * 100 + safePatch;
  return Math.max(code, 10000);
}

function bumpVersion(base, bumpType) {
  let { major, minor, patch } = base;
  if (bumpType === "major") {
    major += 1;
    minor = 0;
    patch = 0;
  } else if (bumpType === "minor") {
    minor += 1;
    patch = 0;
    if (minor > 99) {
      minor = 0;
      major += 1;
    }
  } else if (bumpType === "patch") {
    patch += 1;
    if (patch > 99) {
      patch = 0;
      minor += 1;
    }
    if (minor > 99) {
      minor = 0;
      major += 1;
    }
  } else {
    throw new Error(`Invalid bump type '${bumpType}'. Expected patch, minor, or major.`);
  }
  return { major, minor, patch };
}

function loadTags(tagsFile) {
  if (tagsFile) {
    return fs.readFileSync(tagsFile, "utf8").split(/\r?\n/).map((l) => l.trim()).filter(Boolean);
  }
  const out = execFileSync("git", ["tag", "--list", "v*"], { encoding: "utf8" });
  return out.split(/\r?\n/).map((l) => l.trim()).filter(Boolean);
}

function main() {
  const opts = parseArgs(process.argv.slice(2));
  const baseline = parseVersion(opts.baseline, false);
  if (!baseline) {
    throw new Error(`Invalid baseline version '${opts.baseline}'. Expected MAJOR.MINOR.PATCH.`);
  }

  let latestTagVersion = null;
  let latestTagName = "";
  const tags = opts.tagsFile || !opts.overrideTag ? loadTags(opts.tagsFile) : [];
  for (const tag of tags) {
    const parsed = parseVersion(tag, true);
    if (!parsed) continue;
    if (!latestTagVersion || compareVersions(parsed, latestTagVersion) > 0) {
      latestTagVersion = parsed;
      latestTagName = tag;
    }
  }

  let nextVersion;
  let tagExisted = false;
  let baseSource = "baseline";

  if (opts.overrideTag) {
    const cleaned = opts.overrideTag.startsWith("v") ? opts.overrideTag : `v${opts.overrideTag}`;
    const parsed = parseVersion(cleaned, true);
    if (!parsed) {
      throw new Error(`Override tag '${opts.overrideTag}' must match vMAJOR.MINOR.PATCH`);
    }
    if (compareVersions(parsed, baseline) < 0) {
      throw new Error(`Override tag '${cleaned}' is lower than baseline floor 'v${formatVersion(baseline)}'`);
    }
    nextVersion = parsed;
    tagExisted = tags.includes(cleaned);
    baseSource = "override_tag";
  } else {
    let base = baseline;
    if (latestTagVersion && compareVersions(latestTagVersion, baseline) >= 0) {
      base = latestTagVersion;
      baseSource = `tag:${latestTagName}`;
    } else if (latestTagVersion) {
      baseSource = `baseline_floor_over_${latestTagName}`;
    }
    nextVersion = bumpVersion(base, opts.bump);
  }

  const versionName = formatVersion(nextVersion);
  const tag = `v${versionName}`;
  const versionCode = computeVersionCode(nextVersion);

  const result = {
    tag,
    version_name: versionName,
    version_code: String(versionCode),
    previous_tag: latestTagName,
    bump_type: opts.overrideTag ? "override" : opts.bump,
    base_source: baseSource,
    tag_existed: String(tagExisted),
  };

  if (opts.json) {
    console.log(JSON.stringify(result, null, 2));
  } else {
    for (const [k, v] of Object.entries(result)) {
      console.log(`${k}=${v}`);
    }
  }
}

main();
