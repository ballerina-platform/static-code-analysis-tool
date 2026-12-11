## Overview

`bal scan` checks Ballerina code for bugs, vulnerabilities and code smells without running it. It scans a package, a workspace or a single Ballerina file against the core rules and the rules of the libraries and analyzers the code uses, prints the issues, saves them as JSON, SARIF or an HTML report, and can report them to platforms such as SonarQube.

For every option and behaviour, see the [scan tool reference](https://github.com/ballerina-platform/static-code-analysis-tool/blob/main/docs/static-code-analysis-tool/ScanToolReference.md).

## Install

```bash
bal tool pull scan
```

The scan uses the dependency versions locked in `Dependencies.toml`, so run `bal build` on a package once before scanning it.

## Usage

```bash
bal scan [OPTIONS] [<workspace>|<package>|<source-file>]
```

| Command | What it does |
|---|---|
| `bal scan` | Scans the package or workspace in the current directory. |
| `bal scan main.bal` | Scans a standalone Ballerina file. |
| `bal scan --report=json,html` | Also saves an HTML report in `target/report`. |
| `bal scan --report=sarif` | Saves the results in SARIF, for example for GitHub code scanning. |
| `bal scan --list-rules` | Lists the rules available to the package. |
| `bal scan --include-rules="ballerina:1, ballerina:2"` | Scans only these rules. |
| `bal scan --exclude-rules="ballerina:2"` | Leaves out a rule. |
| `bal scan --exclude-rules="exampleOrg/examplePlugin:*"` | Leaves out every rule of an analyzer. |
| `bal scan --fail-on-severity=HIGH` | Fails when there is a `BLOCKER` or `HIGH` issue. |
| `bal scan --fail-on-severity=MEDIUM --fail-on-count=5` | Fails on 5 or more issues at or above `MEDIUM`. |
| `bal scan --platforms=sonarqube` | Reports the issues to a platform declared in `Scan.toml`. |
| `bal scan --exclude-tests` | Leaves the test sources out. |

Each issue is printed as JSON with its location, rule and a message that says what is wrong and how to fix it, shortened here:

```json
{
  "location": {"filePath": "main.bal", "startLine": 23, "startColumn": 17, "snippet": "checkpanic parseCount(\"12\")"},
  "rule": {"id": "ballerina:1", "name": "\"checkpanic\" should not be used", "severity": "LOW"},
  "message": "`checkpanic` panics if `parseCount(\"12\")` returns an error. Use `check` to return the error to the caller, or handle the error explicitly, instead of `checkpanic`."
}
```

See [Options](https://github.com/ballerina-platform/static-code-analysis-tool/blob/main/docs/static-code-analysis-tool/ScanToolReference.md#command) and [Report locations](https://github.com/ballerina-platform/static-code-analysis-tool/blob/main/docs/static-code-analysis-tool/ScanToolReference.md#report-locations) for the details.

## HTML report

`bal scan --report=json,html` saves `target/report/index.html`, with a summary of the issues in each file and a view of each file with its issues highlighted.

![scan-report-summary-view](https://raw.githubusercontent.com/ballerina-platform/static-code-analysis-tool/main/scan-command/tool-scan/images/scan-tool-html-report-summary-view.png)

## Configure with Scan.toml

Put a `Scan.toml` in the package root. In a workspace, a `Scan.toml` in the workspace root is used by each package that has none of its own. Most settings match a command-line option:

```toml
[rule]
exclude = ["ballerina:2"]

[gate]
failOnSeverity = "HIGH"

[[platform]]
name = "sonarqube"
path = "path/to/sonar-platform-plugin.jar"
```

See [Scan.toml configurations](https://github.com/ballerina-platform/static-code-analysis-tool/blob/main/docs/static-code-analysis-tool/ScanFileConfigurations.md) for every table, including analyzers and suppression settings.

## Suppress an issue

Accept a single issue in the source with `@scan:Suppress` from the `ballerina/scan` package, and give the reason:

```ballerina
import ballerina/scan;

@scan:Suppress {rules: ["ballerina:2"], reason: "Kept for the v1 API"}
public function handle(string legacyId) {
}
```

Suppressed issues are not printed or sent to platforms, but stay in the saved reports with their reason. `--ignore-suppressions` reports them all. See [Suppressing issues](https://github.com/ballerina-platform/static-code-analysis-tool/blob/main/docs/static-code-analysis-tool/ScanToolReference.md#suppressing-issues).

## Exit codes

| Code | Meaning |
|---|---|
| `0` | The scan completed, and the gate, if set, was not tripped. |
| `1` | The gate was tripped, or the scan could not complete, such as for a compilation error or an invalid `Scan.toml`. |
| `2` | Invalid command-line input, such as an unknown option or rule. |
| `3` | The path is not a package, workspace or standalone Ballerina file. |

See [Exit codes and the gate](https://github.com/ballerina-platform/static-code-analysis-tool/blob/main/docs/static-code-analysis-tool/ScanToolReference.md#exit-codes-and-the-gate).

## Rules

Each rule has a severity: `BLOCKER`, `HIGH`, `MEDIUM`, `LOW` or `INFO`. The core rules are:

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

- [Scan tool reference](https://github.com/ballerina-platform/static-code-analysis-tool/blob/main/docs/static-code-analysis-tool/ScanToolReference.md): every option, the output format, report locations, `Dependencies.toml` and build tools, exit codes and the gate
- [Scan tool guide on ballerina.io](https://ballerina.io/learn/scan-tool/)
- [Writing a static code analyzer](https://github.com/ballerina-platform/static-code-analysis-tool/blob/main/docs/static-code-analysis-tool/StaticCodeAnalyzerCompilerPlugin.md) and [a platform plugin](https://github.com/ballerina-platform/static-code-analysis-tool/blob/main/docs/static-code-analysis-tool/StaticCodeAnalysisPlatformPlugin.md)
