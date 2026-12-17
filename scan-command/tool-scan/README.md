## Overview

`bal scan` checks Ballerina code for bugs, vulnerabilities and code smells without running it. It scans a package, a workspace or a single Ballerina file against the core rules and the rules of the libraries and analyzers the code uses, prints the issues, saves them as JSON, SARIF or an HTML report, and can report them to platforms such as SonarQube.

## Install

```bash
bal tool pull scan
```

## Before you scan

- **Lock the dependencies.** The scan compiles against the versions locked in `Dependencies.toml` and never updates the file. Run `bal build`, or `bal pack` for a library, before the first scan and after changing imports. A package without `Dependencies.toml`, or with one that `bal build` would change, such as one that does not lock an imported package, is not scanned. A dependency that resolves to an older version of the same major than the locked one is accepted, as Ballerina 2201.13.2 and later can resolve one ([ballerina-lang#44845](https://github.com/ballerina-platform/ballerina-lang/issues/44845)); the scan then compiles against that version.
- **Build tools run first.** The `[[tool]]` entries of `Ballerina.toml`, such as `bal persist`, run before the scan, as in `bal build`, so generated code is scanned on a clean checkout. A failing tool stops the scan.
- **The code must compile.** A compilation error stops the scan with exit code `1`.
- **Scan a package, not its files.** A `.bal` file inside a package cannot be scanned on its own; scan the package.
- **Workspaces.** In a workspace root, every package is scanned and reported as one, and each package needs its own `Dependencies.toml`. Given the root of a workspace package, only that package is scanned, as `bal build` builds it: the workspace packages it imports are resolved in the workspace, and it is reported on its own, with its own `Scan.toml`, or the workspace one when it has none.

## Usage

```bash
bal scan [OPTIONS] [<workspace>|<package>|<source-file>]
```

| Option | Description |
|---|---|
| `--report=<json\|sarif\|html>[,...]` | Reports to save in the `report` folder of the target directory. Default is `json`. |
| `--target-dir=<path>` | Directory to save the reports in, instead of `target`. |
| `--list-rules` | List the rules available to the package, with their kind and severity. |
| `--include-rules=<rule, ...>` | Scan only these rules. |
| `--exclude-rules=<rule, ...>` | Leave out these rules. `<org>/<name>:*` names every rule of an analyzer. |
| `--fail-on-severity=<BLOCKER\|HIGH\|MEDIUM\|LOW\|INFO\|NONE>` | Fail on issues at or above this severity. |
| `--fail-on-count=<n>` | Fail when there are `n` or more such issues. Default is `1`. |
| `--platforms=<name, ...>` | Report to these platforms, declared in `Scan.toml`. |
| `--exclude-tests` | Leave the test sources out of the scan. |
| `--ignore-suppressions` | Report every issue, including those suppressed with `@scan:Suppress`. |
| `--require-suppression-reason` | Fail when a `@scan:Suppress` gives no reason. |
| `--require-suppression-rule-id` | Fail when a `@scan:Suppress` names no rules. |

`--include-rules` and `--exclude-rules` cannot be used together, and add to the `[rule]` table of `Scan.toml` for the run. A rule that is not available to the package is an error. `--format` and `--scan-report` are deprecated: use `--report=sarif` and `--report=json,html` instead.

```bash
# Scan the package or workspace in the current directory
bal scan

# Scan a standalone Ballerina file
bal scan main.bal

# Save the JSON results and the HTML report
bal scan --report=json,html

# Save SARIF, for example for GitHub code scanning
bal scan --report=sarif

# Leave out a rule, or every rule of an analyzer
bal scan --exclude-rules="ballerina:2, exampleOrg/examplePlugin:*"

# Fail the build on 5 or more issues at or above MEDIUM
bal scan --fail-on-severity=MEDIUM --fail-on-count=5
```

## Results and reports

- **Console.** Only the issues are written to standard output, as a JSON array, so `bal scan > issues.json` saves valid JSON. Progress, warnings, the summary, such as `3 issue(s), 1 suppressed`, and report paths go to standard error.
- **Reports.** A package saves its reports in `target/report`: `scan_results.json`, `scan_results.sarif` or `index.html`. A single file saves them in `report` in the current directory. With `--target-dir=<dir>`, they go to `<dir>/report`.
- **Workspaces.** Each package saves its results in its own `target/report`, and the combined results and the HTML report are saved in the `target/report` of the workspace. A workspace package scanned on its own saves its reports only in its own `target/report`.
- **Order.** Issues are listed by file path, line and column, then rule ID, in the same order in every run and every output.

Each issue has its location, its rule, a `message` that says what is wrong there and a `hint` that says how to fix it, shortened here:

```json
{
  "location": {"filePath": "main.bal", "startLine": 23, "startColumn": 17, "snippet": "checkpanic parseCount(\"12\")"},
  "rule": {"id": "ballerina:1", "name": "\"checkpanic\" should not be used", "severity": "LOW"},
  "message": "`checkpanic` panics if `parseCount(\"12\")` returns an error.",
  "hint": "Use `check` to return the error to the caller, or handle the error explicitly, instead of `checkpanic`."
}
```

An issue without a hint has no `hint` field. In the SARIF report, the message is the `message.text` of each result and the hint is its `properties.hint`.

The HTML report shows the issues of each file, with the source highlighted and the full details of each rule:

![scan-report-summary-view](https://raw.githubusercontent.com/ballerina-platform/static-code-analysis-tool/main/scan-command/tool-scan/images/scan-tool-html-report-summary-view.png)

## Configure with Scan.toml

Put a `Scan.toml` in the package root, or name another file, local or a URL, with `configPath` in the `[scan]` table of `Ballerina.toml`. In a workspace, a `Scan.toml` in the workspace root is used by each package that has none of its own; the two are not merged.

```toml
[rule]
exclude = ["ballerina:2"]           # or include = [...]

[gate]
failOnSeverity = "HIGH"             # --fail-on-severity
failOnCount = 1                     # --fail-on-count

[analysis]
excludeTests = true                 # --exclude-tests

[suppression]
requireReason = true                # --require-suppression-reason

[[platform]]
name = "sonarqube"
path = "path/to/sonar-platform-plugin.jar"

[[analyzer]]
org = "exampleOrg"
name = "example_analyzer"
```

- A command-line option replaces only its own setting for the run.
- Every mistake in `Scan.toml`, such as an unknown key or a value of the wrong type, is reported with its line and column, and fails the scan.
- **Analyzers.** An `[[analyzer]]` adds the rules of a static code analyzer that the package does not import. One that cannot be resolved fails the scan.
- **Platforms.** A `[[platform]]` is reported to only when it is named in `--platforms`. The results are saved first, and a failing platform fails the scan. A workspace reports once, to the platforms of the workspace `Scan.toml` only, and a workspace package scanned on its own with the workspace `Scan.toml` is not reported to them: naming one in `--platforms` fails the scan.

See [Scan.toml configurations](https://github.com/ballerina-platform/static-code-analysis-tool/blob/main/docs/static-code-analysis-tool/ScanFileConfigurations.md) for every table.

## Fail the build

No gate is set by default, so issues never fail the scan. Set one with `--fail-on-severity` and `--fail-on-count`, or the `[gate]` table:

| Severity | Count | Fails when |
|---|---|---|
| Not set | `n` | There are `n` or more issues of any severity. |
| `X` | Not set | There is an issue at or above `X`. |
| `X` | `n` | There are `n` or more issues at or above `X`. |
| `NONE` | Any | Never. |

The gate counts the issues left after rule selection and suppressions, and runs after the reports are saved. In a workspace, each package is checked against its own issues.

## Suppress an issue

Accept a single issue in the source with `@scan:Suppress` from the `ballerina/scan` package, naming the rule and the reason:

```ballerina
import ballerina/scan;

@scan:Suppress {rules: ["ballerina:2"], reason: "Kept for the v1 API"}
public function handle(string legacyId) {
}
```

- It applies to the issues within the construct it is attached to, such as a function, a variable declaration, a parameter or a type. Without `rules`, it suppresses every issue there.
- Suppressed issues are not printed or sent to platforms, but stay in the saved reports with their reason.
- A suppression that matches no issue is reported as a warning, and a rule that does not exist fails the scan.
- `--ignore-suppressions`, or `enabled = false` in `[suppression]`, reports every issue.

## Exit codes

| Code | Meaning |
|---|---|
| `0` | The scan completed, and the gate, if set, was not tripped. |
| `1` | The gate was tripped, or the scan could not complete, such as for a compilation error, an invalid `Scan.toml` or a failing platform. |
| `2` | Invalid command-line input, such as an unknown option or rule, or both `--include-rules` and `--exclude-rules`. |
| `3` | The path is not a package, workspace or standalone Ballerina file, or is a file inside a package. |
| `130` | The scan was interrupted. |

Errors are printed as `bal scan: error: <message>`, and warnings as `bal scan: warning: <message>`, which never change the exit code.

## Rules

Each rule has a severity, which says how urgently to act on its issues:

| Severity | Meaning |
|---|---|
| `BLOCKER` | Very likely to cause a failure or a security breach. Block the merge or deployment. |
| `HIGH` | Likely to cause incorrect behaviour or a vulnerability. Fix before deployment. |
| `MEDIUM` | Affects reliability, maintainability or security moderately. Fix soon. |
| `LOW` | A minor issue, such as a code smell. Clean up over time. |
| `INFO` | For awareness only. |

The core rules are:

| Rule ID | Name | Severity |
|---|---|---|
| `ballerina:1` | ["checkpanic" should not be used](https://ballerina.io/learn/scan-rules/#ballerina-1) | Low |
| `ballerina:2` | [Unused function parameters should be removed](https://ballerina.io/learn/scan-rules/#ballerina-2) | Low |
| `ballerina:3` | [Public functions should be "isolated"](https://ballerina.io/learn/scan-rules/#ballerina-3) | Low |
| `ballerina:4` | [Public methods should be "isolated"](https://ballerina.io/learn/scan-rules/#ballerina-4) | Low |
| `ballerina:5` | [Public classes should be "isolated"](https://ballerina.io/learn/scan-rules/#ballerina-5) | Low |
| `ballerina:6` | [Public objects should be "isolated"](https://ballerina.io/learn/scan-rules/#ballerina-6) | Low |
| `ballerina:7` | [Conditions should not always evaluate to "true"](https://ballerina.io/learn/scan-rules/#ballerina-7) | Low |
| `ballerina:8` | [Conditions should not always evaluate to "false"](https://ballerina.io/learn/scan-rules/#ballerina-8) | Low |
| `ballerina:9` | [Operations should not always evaluate to the same value](https://ballerina.io/learn/scan-rules/#ballerina-9) | Low |
| `ballerina:10` | [Variables should not be assigned to themselves](https://ballerina.io/learn/scan-rules/#ballerina-10) | Low |
| `ballerina:11` | [Unused private class fields should be removed](https://ballerina.io/learn/scan-rules/#ballerina-11) | Low |
| `ballerina:12` | [Range expressions should not be empty](https://ballerina.io/learn/scan-rules/#ballerina-12) | Low |
| `ballerina:13` | [Secrets should not be hard-coded](https://ballerina.io/learn/scan-rules/#ballerina-13) | High |
| `ballerina:14` | [Secrets should be read from configurable variables](https://ballerina.io/learn/scan-rules/#ballerina-14) | Medium |

Libraries such as `ballerina/http` and `ballerina/io` add their own rules when the code uses them. See [ballerina.io/learn/scan-rules](https://ballerina.io/learn/scan-rules/) for every rule, with examples.

## Learn more

- [Scan tool guide on ballerina.io](https://ballerina.io/learn/scan-tool/)
- [Scan tool reference](https://github.com/ballerina-platform/static-code-analysis-tool/blob/main/docs/static-code-analysis-tool/ScanToolReference.md): the full output format, report locations with `--target-dir` in a workspace, the `Dependencies.toml` and build tool rules in detail, and the console layout
- [Writing a static code analyzer](https://github.com/ballerina-platform/static-code-analysis-tool/blob/main/docs/static-code-analysis-tool/StaticCodeAnalyzerCompilerPlugin.md) and [a platform plugin](https://github.com/ballerina-platform/static-code-analysis-tool/blob/main/docs/static-code-analysis-tool/StaticCodeAnalysisPlatformPlugin.md)
