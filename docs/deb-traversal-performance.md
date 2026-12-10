# DEB traversal performance exploration

This branch reduces filesystem work before jdeb assembles a package. It caches
symbolic-link ancestry for one DEB copy action and skips filesystem permission
detection when explicit permissions already determine the packaged mode.

## Implementation

- `ParentSymlinkResolver` is package-private and belongs to one
  `DebFileVisitorStrategy`. It remembers both the nearest symbolic-link parent
  and the absence of one. Paths retain their original lexical spelling; resolving
  canonical paths here would hide symbolic links.
- Each packaging execution creates a new visitor and resolver. Nothing is cached
  statically or across tasks. As with the copy operation itself, input filesystem
  structure is expected to remain stable while the action executes.
- Individual files are still checked for symbolic links. Existing relative-link,
  external-link, filtered-file, ownership, and permission behavior is preserved.
- Permission fallback uses an explicit null check, so mode `0000` remains valid.
  Parameterized debug logging reports the selected mode without evaluating an
  unused fallback or constructing interpolated messages when logging is off.
- There are no task-property, DSL, jdeb-version, or compression-setting changes.
  The existing `JavaNIOUtils.parentSymbolicLink` method remains available to other
  callers.

## Local measurements

Measured on December 10, 2026, using Gradle 9.5.1, Oracle JDK 21.0.2, macOS ARM64,
and jdeb 1.14. The baseline plugin was built from commit `5d7cf74`; the candidate
was built from this branch's source changes. Saved plugin JARs isolated the two
versions from subsequent builds.

The benchmark used the actual `Deb` task, with a delegating copy action recording
traversal and archive-assembly phases. Task-action timing excludes Gradle startup,
configuration, dependency resolution, and input snapshot checks. JFR and build
caching were disabled. Each case used a fresh single-use Gradle daemon, two warmup
executions, and five measured executions, serially, with warm filesystem caches.

The small-file fixture contained 12,000 1 KiB text files in 2,000 leaf directories.
The JAR fixture contained 231 distinct JARs from a local Gradle distribution,
totaling 129.77 MiB. The explicit-permissions case set mode `0640` on every file.

| Fixture | Baseline median action | Candidate median action | Change |
| --- | ---: | ---: | ---: |
| Small files, default permissions | 1.362 s | 1.290 s | 5.3% faster |
| Small files, explicit permissions | 1.427 s | 1.227 s | 14.0% faster |
| JARs, default permissions | 3.525 s | 3.563 s | 1.1% slower |

Median traversal time fell from 0.771 to 0.644 seconds for the default small-file
case and from 0.795 to 0.556 seconds with explicit permissions. Median archive
assembly time remained about 0.6 seconds. Phase medians need not sum exactly to
the median total.

These are exploratory local results. Small-file runs had substantial outliers:
baseline default action times ranged from 1.306 to 2.329 seconds and candidate
times from 1.187 to 2.156 seconds. A final baseline repeat had a 1.409-second median,
versus the initial 1.362 seconds. Cases were run in this order: baseline default,
candidate default, candidate explicit, baseline explicit, baseline JARs, candidate
JARs, baseline default repeat. The default-permissions improvement is modest
relative to this variability; the JAR fixture shows no meaningful improvement.
These measurements do not establish production CI or fleet-wide savings.

The standalone harness and raw timing JSON are retained locally under
`/private/tmp/ospackage-traversal-20261210`. They use saved plugin JARs and fixed
payloads; the earlier jdeb-buffering experiment is a separate comparison and is
not included in these results.

## Correctness checks

- All 61 `DebPluginTest` cases and four resolver tests passed. Coverage includes
  executable-bit fallback, explicit permissions, file filters, relative and
  absolute symlinks, and links outside the copied root.
- A new packaging regression reuses a task while an input directory changes to a
  symlink and back to a directory. It checks that cached ancestry does not leak
  into a subsequent execution.
- Configuration-cache tests passed on Gradle 8.6, 9.5.1, and 9.8.2, including
  changing only copy-spec metadata and checking that unchanged metadata remains
  up to date.
- Archive validation compares every benchmark payload file with its source hash
  and compares control-file contents, entry paths, types, modes, owners, groups,
  sizes, and link targets between baseline and candidate. Tar timestamps and gzip
  headers are excluded because they vary with build time. This is archive
  validation, not a package-installation test.

Run the relevant regression suites from the repository root:

```sh
./gradlew test \
  --tests 'com.netflix.gradle.plugins.deb.DebPluginTest' \
  --tests 'com.netflix.gradle.plugins.deb.ParentSymlinkResolverSpec' \
  --tests 'com.netflix.gradle.plugins.CopySpecConfigurationCacheSpec'
```
