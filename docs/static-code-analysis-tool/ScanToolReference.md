# Scan Tool Reference

The full reference for `bal scan`: its options, output, reports, configuration, exit codes, suppressions and rules. For a short introduction, see the [scan tool README](../../scan-command/tool-scan/README.md), which is the page of the `ballerina/tool_scan` package on Ballerina Central.

## Overview

Static Code Analysis (SCA) uses tools to examine code without executing it. It is used for identifying potential issues like bugs, vulnerabilities, and code smells early, improving software quality, maintainability, and security. Ballerina supports SCA using the Ballerina scan tool.

The scan tool compiles and performs static code analysis, prints results to the console, and reports results. It analyzes the source code defined in each module when compiling a package, analyzes each package in dependency order when compiling a workspace, or analyzes the given source file when compiling a single Ballerina file. Given the root of a package of a workspace, it scans only that package, as `bal build` builds only that package and the workspace packages it imports: the imports of other workspace packages are resolved in the workspace, and the package is reported as a package, with its own `Scan.toml` and platforms and its results in its own `target/report`. When the package has no `Scan.toml` of its own, it uses the workspace one, whose platforms only a workspace scan reports to.

> **Note**: Analyzing individual Ballerina files of a package is not allowed.

Each issue reported by the tool is backed by a **rule**. Every rule has a `severity` (`BLOCKER`, `HIGH`, `MEDIUM`, `LOW`, or `INFO`) that indicates how important it is to act on it, and where applicable, is mapped to its relevant CWE and OWASP Top 10 coverage. See [Severity levels](#severity-levels) and [Rules](#rules) below for details.

## Command

**Synopsis:**

```bash
bal scan [OPTIONS] [<workspace>|<package>|<source-file>]
```

**Options:**

All options are optional. Rule filters and platforms can also be configured in a `Scan.toml` file. See [Configuration](#configuration).

| Option | Description |
|--------|-------------|
| `--target-dir=<path>` | Target directory path for saving analysis reports. Default is the `target` directory of the package or workspace, or the current directory for a single Ballerina file. A relative path is resolved against the current directory. In a workspace, it is one directory for every package. See [Report locations](#report-locations). |
| `--report=<json\|sarif\|html>[,...]` | Reports to save in the `report` folder of the target directory: `scan_results.json`, `scan_results.sarif` or `index.html`, the HTML report. Can be given more than once, and the values are combined. Default is `json`. The issues printed to standard output are JSON, or SARIF with the deprecated `--format=sarif`. See [Report locations](#report-locations). |
| `--list-rules` | List the rules available to the workspace, package or source file, along with their kind and severity. Lists only the core rules and the rules contributed by the dependencies (library tools and static code analyzer plugins), and for a package or workspace, by the analyzers declared in `Scan.toml`. |
| `--include-rules=<rule1, ...>` | Run analysis for a specific set of rules. By default, all available rules are included. A rule that is not available to the project is an error. |
| `--exclude-rules=<rule1, ...>` | Exclude analysis for a specific set of rules. By default, no rules are excluded. A rule that is not available to the project is an error. A provider followed by `:*`, such as `exampleOrg/examplePlugin:*`, names every rule of that provider, here and in `--include-rules`. |
| `--platforms=<platformName1, ...>` | Define platform(s) to report results to. More than one platform can be defined. By default, results are not reported to any platform. Not supported for a single Ballerina file. |
| `--ignore-suppressions` | Disregard `@scan:Suppress` annotations and report every issue, to audit the unsuppressed results. Rule inclusion and exclusion still apply. Same as `enabled = false` in `Scan.toml`. See [Suppressing issues](#suppressing-issues). |
| `--require-suppression-reason` | Fail the scan when a `@scan:Suppress` annotation does not give a reason. Same as `requireReason = true` in `Scan.toml`. Has no effect with `--ignore-suppressions` or `enabled = false`. |
| `--require-suppression-rule-id` | Fail the scan when a `@scan:Suppress` annotation does not name the rules it suppresses. Same as `requireRuleId = true` in `Scan.toml`. Has no effect with `--ignore-suppressions` or `enabled = false`. |
| `--fail-on-severity=<BLOCKER\|HIGH\|MEDIUM\|LOW\|INFO\|NONE>` | Fail the scan when the number of issues at or above this severity reaches `--fail-on-count`, or `1` if the count is not set. `NONE` turns the gate off. Replaces only `failOnSeverity` in `Scan.toml`. See [Exit codes and the gate](#exit-codes-and-the-gate). |
| `--fail-on-count=<n>` | Fail the scan when there are `n` or more issues at or above `--fail-on-severity`, or of any severity if it is not set. Replaces only `failOnCount` in `Scan.toml`, and has no effect when the severity is `NONE`. |
| `--exclude-tests[=<true\|false>]` | Leave the test sources of each package out of the scan. Written alone, it means `true`. Overrides `excludeTests` in the `[analysis]` table of `Scan.toml` either way. |

## Examples

```bash
# Run analysis against all Ballerina documents in the current package, print results to the
# console, and save results in JSON file format in the target directory.
bal scan

# Run analysis against a standalone Ballerina file, print results to the console and save
# them in the report directory of the current directory. The file path of the Ballerina file
# can be relative or absolute.
bal scan main.bal

# Run analysis and save analysis results in a specified directory, relative to the current
# directory.
bal scan --target-dir="results"

# Run analysis and save the JSON results and the HTML report in the target directory.
bal scan --report=json,html

# Run analysis and save the results in SARIF format, for example for code scanning.
bal scan --report=sarif

# Run analysis and save the results in SARIF format and the HTML report in one run.
bal scan --report=sarif,html

# View the rules available to the current package.
bal scan --list-rules

# Run analysis for a specific rule.
bal scan --include-rules="ballerina:1"

# Run analysis for a specific set of rules.
bal scan --include-rules="ballerina:1, ballerina:2"

# Exclude analysis for a specific rule.
bal scan --exclude-rules="ballerina:2"

# Exclude analysis for a specific set of rules.
bal scan --exclude-rules="ballerina:1, ballerina:2"

# Exclude the issues reported by every rule of an analyzer; the analyzer still runs.
bal scan --exclude-rules="exampleOrg/examplePlugin:*"

# Run analysis and report to sonarqube.
bal scan --platforms=sonarqube

# Run analysis and report to multiple platforms.
bal scan --platforms="sonarqube, semgrep, codeql"

# Run analysis reporting every issue, including those suppressed with @scan:Suppress.
bal scan --ignore-suppressions

# Run analysis and fail if any @scan:Suppress annotation lacks a reason.
bal scan --require-suppression-reason

# Run analysis and fail on one or more BLOCKER or HIGH issues.
bal scan --fail-on-severity=HIGH

# Run analysis and fail on 5 or more BLOCKER, HIGH or MEDIUM issues.
bal scan --fail-on-severity=MEDIUM --fail-on-count=5
```

### Example output

Running `bal scan --list-rules` prints a table of the rules available to the workspace, package or source file, with their kind, severity and name. A rule that declares no severity is listed with the severity its kind is counted as, followed by `(kind)`, such as `HIGH (kind)` for a `BUG` rule:

```
RuleID       | Rule Kind     | Severity | Rule Name
-------------|---------------|----------|-------------------------------------------------------
ballerina:1  | CODE_SMELL    | LOW      | "checkpanic" should not be used
ballerina:2  | CODE_SMELL    | LOW      | Unused function parameters should be removed
...
ballerina:13 | VULNERABILITY | HIGH     | Secrets should not be hard-coded
ballerina:14 | VULNERABILITY | MEDIUM   | Secrets should be read from configurable variables
...
```

Running `bal scan` reports each finding as a JSON issue with its location and full rule metadata, including the rule's `severity`:

```json
[
  {
    "location": {
      "filePath": "main.bal",
      "startLine": 23,
      "endLine": 23,
      "startColumn": 17,
      "endColumn": 44,
      "startOffset": 875,
      "length": 27,
      "snippet": "checkpanic parseCount(\"12\")"
    },
    "rule": {
      "id": "ballerina:1",
      "numericId": 1,
      "name": "\"checkpanic\" should not be used",
      "description": "An expression is checked with `checkpanic`, which panics instead of returning the error.",
      "details": "If the checked expression evaluates to an error, `checkpanic` raises a panic instead of returning the error. Unless a caller traps the panic with `trap`, it unwinds the call stack and can terminate the program.",
      "helpUri": "https://ballerina.io/learn/scan-rules/#ballerina-1",
      "severity": "LOW",
      "tags": [
        "error-handling"
      ],
      "standards": {
        "cwe": [
          248,
          636
        ],
        "owasp": [
          {
            "year": 2025,
            "categories": [
              10
            ]
          }
        ]
      },
      "remediationEffort": "EASY",
      "ruleKind": "CODE_SMELL"
    },
    "source": "BUILT_IN",
    "fileName": "main.bal",
    "filePath": "/home/user/bal-scan-demo/main.bal",
    "message": "`checkpanic` panics if `parseCount(\"12\")` returns an error.",
    "hint": "Use `check` to return the error to the caller, or handle the error explicitly, instead of `checkpanic`."
  }
]
```

The `message` of an issue says what is wrong at that place, such as ``Parameter `retries` is never used.``, and its `hint` says how to fix it, such as ``Remove the unused parameter `retries`, or use it.``. Each of the two is the text the analyzer gives the issue, or else the text of its rule in `rules.json`. Most core rules give an issue both, naming its code, and neither when the code is blank, longer than 60 characters, written over more than one line or holding a backtick, so the issue uses the text of its rule, such as `This function parameter is never used.` Some issues differ: a `checkpanic` and a URL with a hard-coded password get only a message and use the hint of their rule, and a compound assignment such as `a -= a`, or a comparison such as `x >= x` of a value that can hold a float, gets a general message and hint of its own when its code cannot be quoted. An issue whose rule has no message either uses the `description` of the rule, and an issue without a hint has no `hint` field. In the SARIF report, the message is the `message.text` of the result and the hint is its `properties.hint`, and the hint of the rule starts "How to fix it" in its `help`.

The `location` gives one-based lines and columns, as the compiler's diagnostics and the SARIF report do, and the path of the file relative to the package root, such as `modules/db/db.bal`, or to the workspace root in the output and combined report of a workspace scan. The `scan_results.json` of each workspace package gives paths relative to the root of that package, and a single Ballerina file gives its file name. The top-level `filePath` is the path of the file as the scan loaded it.

The issues are listed in the same order in every run and every output: by file path, then by start line, start column, end line and end column, then by rule ID, with suppressed issues in their place among the others. In a workspace, the files of every package are sorted together by their path from the workspace root. Paths are compared folder by folder, so the files of a folder stay together, and rule IDs with the same prefix are compared by number, so `ballerina:2` comes before `ballerina:10`. The SARIF report and the HTML report use the same order, and platforms receive the issues in it.

Only the issues are written to standard output, so `bal scan > issues.json` saves valid JSON, or SARIF with the deprecated `--format=sarif`. For SARIF, save it with `--report=sarif` and read `target/report/scan_results.sarif`. Progress messages, warnings, the issue summary, such as `3 issue(s)`, report paths, and the blank lines between sections are written to standard error.

The console output is printed as sections, in this order, with one blank line between them: build tool output, configuration, warnings, progress, issues, issue summary, report locations, platform output and the gate result. A section that prints nothing is left out, and warnings raised during the scan, such as unmatched suppressions, are printed before the section that follows them.

The scan uses the dependency versions locked in `Dependencies.toml`, as `bal build --locking-mode=hard` does. A package without `Dependencies.toml` is not scanned, in the command line or the editor, and neither are its rules listed; run `bal build` first to lock its dependencies. An empty package needs none. A package whose `Dependencies.toml` is out of date is not scanned either; run `bal build`, or `bal pack` for a library, to update it. The file is out of date when it does not lock the package itself, such as after the package is renamed, or when `bal build` would change how it locks a dependency the package uses: a dependency it does not lock, such as one imported by code that a build tool generated after the last `bal build`, a dependency the package imports that it locks as a transitive dependency, since `bal build` can then pick a newer version, a dependency locked at another version, or one locked with another scope, such as `testOnly` for a dependency the sources use. A dependency that resolves to an older version of the same major than the locked one, such as `ballerina/task` 2.7.0 for a locked 2.11.3, is not reported, as the resolution of Ballerina 2201.13.2 and later can pick one that `bal build` does not write ([ballerina-lang#44845](https://github.com/ballerina-platform/ballerina-lang/issues/44845)); the scan then compiles against the older version. The packages of a workspace that a package imports are built from source, so they need no entry. Entries for dependencies the package no longer uses are not checked, since they do not change what the scan compiles against. A package that imports a module of another package that cannot be resolved is reported with each such import, instead of with every compilation error the missing module causes. The scan does not update `Dependencies.toml`. Only the analyzers declared in `Scan.toml` are resolved by the scan, since they are not dependencies of the package. In a workspace, each package needs its own `Dependencies.toml`, and the issues of every package are printed as one document.

Before compiling, `bal scan` runs the build tools of each package, the `[[tool]]` entries of `Ballerina.toml`, as `bal build` does, so that the modules they generate, such as the client of `bal persist`, exist on a clean checkout. Like `bal build`, resolving the build tools can look them up in Ballerina Central and pull a tool that is not in the local repository. A build tool that fails, or that is skipped because of an error such as invalid options, stops the scan with an error that names the package. If resolving the build tools throws an error, such as for an invalid tool entry, the task that runs them ends the process with its own error, as it does for `bal build`. A build tool that cannot be found, such as one that is not in the local repository in offline mode, stops the scan with an error that names the package. For a package with build tools, the scan only checks that `Dependencies.toml` exists before the tools run, and compares it with the dependencies the package uses after they ran, so it must also lock the dependencies that the generated code imports, while generated code left by an earlier build stops counting once the tools replace or remove it; a generated file they leave in place is still checked. `--list-rules` and the scan in the editor do not run build tools, so they need the generated modules, for example from an earlier `bal build`.

## Scan report

To generate a detailed HTML report of the analysis results, add `html` to `--report`:

```bash
bal scan --report=json,html
```

This produces an HTML report and the scan results in JSON format inside the `target/report` directory, or in the `report` directory under the path given with `--target-dir`. It is generated even when the results are also reported to a platform.

`--report` selects only the files saved in the `report` folder; the issues printed to standard output are JSON, except with the deprecated `--format=sarif` described below. For example, `bal scan --report=sarif,html` saves `scan_results.sarif` and `index.html`. Without `--report`, only `scan_results.json` is saved. `--format` and `--scan-report` are deprecated and will be removed: `--format=sarif` is `--report=sarif`, `--format=json` is `--report=json`, and `--scan-report` adds `html` to the reports. Each prints a warning that names its replacement, and `--format` cannot be combined with `--report`. Until it is removed, `--format=sarif` also prints SARIF to standard output, as before.

### Report locations

A package scan saves its results, `scan_results.json` or `scan_results.sarif`, and the HTML report in the `report` folder of the target directory: `target/report` in the package, or `<dir>/report` with `--target-dir=<dir>`. A relative `--target-dir` is resolved against the current directory, so `bal scan ../orders --target-dir=out` saves to `out/report` in the current directory.

A single Ballerina file has no `target` directory, so its results and HTML report are saved in the `report` folder of the current directory, as `bal build` saves the executable of a single file in the current directory, or in `<dir>/report` with `--target-dir=<dir>`. For example, `bal scan src/main.bal --report=json,html` saves `report/scan_results.json` and `report/index.html` in the current directory.

A workspace scan saves the results of each package in the `target/report` folder of that package, and the combined results of every package and the HTML report in the `target/report` folder of the workspace. With `--target-dir=<dir>`, the workspace uses one directory for all its packages, as `bal build --target-dir` does: the combined results and the HTML report are saved in `<dir>/report`, and the results of each package in `<dir>/<package path>/report`, where the package path is its path from the workspace root, such as `apps/orders`, or `_external/<org>/<name>` for a package outside the workspace root, such as `../shared`. If two packages would save their results to the same directory, for example a package in the `_external/myorg/utils` folder of the workspace and the package `myorg/utils` outside it, the scan fails before any package is scanned. For example, `bal scan --target-dir=/tmp/scan` in a workspace with the packages `orders` and `apps/billing` saves:

```
/tmp/scan/report/scan_results.json                 combined results
/tmp/scan/report/index.html                        HTML report, with --report=json,html
/tmp/scan/orders/report/scan_results.json
/tmp/scan/apps/billing/report/scan_results.json
```

The HTML report includes a summary of the total number of files scanned and the number of code smells, bugs, and vulnerabilities found in each file. You can filter, search, and export the list of files.

![scan-report-summary-view](https://raw.githubusercontent.com/ballerina-platform/static-code-analysis-tool/main/scan-command/tool-scan/images/scan-tool-html-report-summary-view.png)

To investigate further, click on a file name to open the file view. This view shows the source of the file and highlights the exact lines where problems were detected. Hover over a highlight to see a summary of the issue, or click it to see the full details.

![scan-report-file-view](https://raw.githubusercontent.com/ballerina-platform/static-code-analysis-tool/main/scan-command/tool-scan/images/scan-tool-html-report-file-view.png)

The issues found in the file are listed in a table with the line, rule ID, name, kind, severity, CWE, and OWASP Top 10 category of each issue. Expand an issue to see its description and the full rule details, such as its location, source, and tags. From there, you can jump to the issue in the source using **Show in code**, or open the rule's documentation using **Rule documentation**.

![scan-report-issue-view](https://raw.githubusercontent.com/ballerina-platform/static-code-analysis-tool/main/scan-command/tool-scan/images/scan-tool-html-report-issue-view.png)

## Configuration

Rule filters, platform plugins, and static code analyzer plugins can also be configured in a `Scan.toml` file (only for Ballerina projects). The tool picks up a `Scan.toml` in the package root, or the file (local path or URL) specified in `Ballerina.toml`:

```toml
[scan]
configPath = "path/to/Scan.toml"
```

A sample `Scan.toml`:

```toml
# Rules to include or exclude in the analysis (same as --include-rules and --exclude-rules)
[rule]
include = ["ballerina:1", "ballerina/io:2"]
# exclude = ["ballerina:1"]

# Platform plugins that --platforms can report results to
[[platform]]
name = "sonarqube"
path = "path/to/sonar_platform_plugin.jar"

# How @scan:Suppress annotations are applied
[suppression]
enabled = true        # false reports every issue, same as --ignore-suppressions
requireReason = true  # same as --require-suppression-reason
requireRuleId = true  # same as --require-suppression-rule-id

# When the scan fails on its findings (same as --fail-on-severity and --fail-on-count)
[gate]
failOnSeverity = "MEDIUM"
failOnCount = 5

# Leave the test sources out of the scan (same as --exclude-tests)
[analysis]
excludeTests = true
```

The rules given with `--include-rules` are added to `include`, and those given with `--exclude-rules` are added to `exclude`, for that run. For example, with `exclude = ["ballerina:1"]` in `Scan.toml`, `--exclude-rules=ballerina:2` excludes both rules. Including and excluding rules at the same time is not allowed, so an option that conflicts with the other setting in `Scan.toml` is a usage error: with `exclude = ["ballerina:1"]` in `Scan.toml`, `--include-rules=ballerina:2` exits with code `2`.

`bal scan` checks the whole `Scan.toml` file and reports every mistake at once with its line and column, exiting with code `1`: an unknown table or key, such as `[gates]`, a value of the wrong type in `[[platform]]`, `[rule]`, `[suppression]`, `[gate]` or `[analysis]`, and an `[[analyzer]]` entry with an unknown key, a missing or invalid `org` or `name`, an invalid `version`, a `repository` other than `"local"`, or `repository = "local"` without a `version`. An analyzer that cannot be resolved, such as one with a misspelled `org` or `name` or a `version` that does not exist, is an error too, instead of being skipped.

Each `[[platform]]` entry requires both a `name` and a `path`. The `path` must point to the platform plugin JAR, either as a local file path (resolved relative to the folder of the `Scan.toml` file) or as a URL to download it from. A declared platform is reported to only when it is named in `--platforms`, and `--platforms` can only name platforms declared there. The plugin JAR is checked, or downloaded, only when its platform is named; a path that is then neither an existing file nor a URL stops the scan with an error. The results are always printed and saved first, and the named platforms then run one after another. If any platform fails, the scan lists every failure and exits with code `1`. A workspace scan reports once for the whole workspace, to the platforms of the workspace `Scan.toml` only, and ignores the `[[platform]]` entries of each package's `Scan.toml` with a warning.

See [Configure the scan with Scan.toml](https://ballerina.io/learn/scan-tool/#configure-the-scan-with-scantoml) for all available options, including the `Scan.toml` of a workspace.

## Exit codes and the gate

`bal scan` exits with the standard exit codes of Ballerina CLI tools, so scripts, Git hooks and CI/CD pipelines can act on the result:

| Code | Meaning |
|------|---------|
| `0` | The scan completed, and no gate is set or the gate was not tripped. |
| `1` | The gate was tripped, or the scan could not be completed, for example because of an invalid `Scan.toml`, a package that cannot be loaded, such as one whose `Ballerina.toml` has an error, a compilation error, an empty package (an empty workspace member is skipped with a warning), a plugin failure, an invalid suppression or a report that cannot be written. |
| `2` | Invalid command-line input, such as an invalid option value, an unknown option (write a path that starts with a dash after `--`, as in `bal scan -- -mypkg`), an option written without its value, such as `--report` alone, both `--include-rules` and `--exclude-rules`, a rule option that conflicts with the `[rule]` table of `Scan.toml`, `--platforms` with a single Ballerina file, or an unknown rule ID. |
| `3` | The path is not a Ballerina package, workspace or standalone file, or is a `.bal` file inside a package. |
| `130` | The scan was interrupted. |

Every failure other than an interrupt is reported on standard error as `bal scan: error: <message>`, followed by the problems that caused it, such as `Scan.toml:2:18: error: <message>`. Warnings are reported as `bal scan: warning: <message>` and never change the exit code.

The `bal` launcher parses the options before the tool runs, and rejects two kinds of input itself, which exit with `1` and are reported as `ballerina: <message>`: a value given to an on/off option other than `true` or `false`, such as `--scan-report=yes`, and an option given twice, such as `--format=json --format=sarif` or `--scan-report --scan-report`. Only `--report`, `--include-rules`, `--exclude-rules` and `--platforms` can be given more than once, and their values are combined.

By default no gate is set, so findings never fail the scan. The gate is set with `--fail-on-severity` and `--fail-on-count`, or with the `[gate]` table of `Scan.toml`, and fails the scan when the number of issues at or above the severity reaches the count:

| --fail-on-severity | --fail-on-count | Fails when |
|----------------------|-------------------|------------|
| Not set | Not set | Never. The gate is off. |
| Not set | `n` | There are `n` or more issues of any severity. |
| `X` | Not set | There is at least one issue at or above `X`. |
| `X` | `n` | There are `n` or more issues at or above `X`. |
| `NONE` | Any | Never. The gate is off. |

Each command-line option replaces only its own setting in `Scan.toml` for that run, so a setting left off the command line is still read from `Scan.toml`. For example, `--fail-on-count=2` with `failOnSeverity = "HIGH"` in `Scan.toml` fails on 2 or more issues at or above `HIGH`. `--fail-on-count` does not turn on a gate that `failOnSeverity = "NONE"` turns off; the scan warns that the count has no effect.

The gate counts the issues left after rule selection and suppressions, and runs after the reports are written, so a failing scan still leaves a full report. An error always wins over a tripped gate. In a workspace, each package is checked against its own gate with the issues of that package only, whether the gate comes from the command line, the workspace `Scan.toml` or the package `Scan.toml`. The gate is not checked when a platform fails, since an error wins over the gate.

## Suppressing issues

An individual issue can be accepted in the source with the `@scan:Suppress` annotation from the `ballerina/scan` package. Unlike excluding a rule, which turns it off for the whole project, a suppression applies only to the construct it is attached to and records why the issue is accepted:

```ballerina
import ballerina/crypto;
import ballerina/scan;

function hashPassword(string password) returns string|error {
    @scan:Suppress {rules: ["ballerina/crypto:2"], reason: "Legacy hash kept for the migration window, SEC-1042"}
    string hashed = check crypto:hashBcrypt(password, 4);
    return hashed;
}
```

- **Placement.** The annotation applies to issues reported within the construct it is attached to: a variable or constant declaration, a function, method or resource, a parameter, a return type, a field, a type, a class, a service, a listener, a worker or an `external` function body. A suppression on a service, class, object type or object constructor does not reach issues inside its members. An issue in a statement that is not a declaration can be suppressed by turning the statement into one, for example `var _ = check f();` instead of `check f();`. A suppression the scan cannot apply, such as one on a destructuring declaration or on the return type of a function type, is reported as a warning and ignored.
- **Fields.** Both fields are optional. Without `rules`, every issue in the construct is suppressed; without `reason`, the issue is suppressed without a justification. The annotation can be attached more than once to give each rule its own reason. See the [`ballerina/scan` package documentation](https://central.ballerina.io/ballerina/scan/latest) for examples of each option, the checks done during `bal build` and the editor's code actions.
- **Rule ID validation.** The compiler plugin of `ballerina/scan` reports a malformed rule ID or an empty rule list as a compile error, and `bal scan` reports them as errors too, so that such a suppression never passes as one of no rule. `bal scan` checks that each rule exists, among the core rules and the rules of every analyzer it engages, and fails before reporting anything when one does not. A rule of an analyzer the scan does not engage cannot be verified and is reported as a warning.
- **Results.** Suppressed issues are not printed to the console or sent to platforms, and the issue summary counts them, such as `3 issue(s), 2 suppressed`. They remain in the saved JSON and SARIF reports with a `suppressions` entry of kind `inSource` carrying the reason, so every accepted issue stays reviewable. The HTML report counts them separately from the active issues and lists them, with their reason and the rules the annotation names, under the `Suppressed` or `All` status filter.
- **Unmatched suppressions.** A suppression that matches no issue is reported as a warning, for example when the issue was fixed. A suppression is not reported for a rule left out by `--include-rules`, `--exclude-rules` or `Scan.toml`, and one without `rules` is only reported when every rule is scanned, since whether it is still needed cannot be told from a narrowed scan. An unknown rule still fails the scan, before anything is reported. A rule that an earlier annotation on the same construct already names is reported as already suppressed instead, since that annotation is the one that applies. Likewise, a second annotation without `rules` on a construct is reported as suppressing rules that are already suppressed.
- **Requirements.** A project can require every suppression to give a reason or name its rules, with `requireReason` and `requireRuleId` in the `[suppression]` table of `Scan.toml`, or with the matching command-line options. The requirements have no effect when suppressions are disabled, since every issue is then reported. A suppression that does not meet a requirement fails the scan before anything is reported: the errors are printed, and no issues are printed, saved to the target directory or sent to platforms. In a workspace, every package is checked first, so no package is reported when one of them fails.
- **Audit.** `--ignore-suppressions` reports every issue as though no suppression existed. To disregard suppressions for every run of a project, for example from a shared `Scan.toml`, set `enabled = false` in the `[suppression]` table.

## Rules

The full list of rules, with detailed explanations and noncompliant/compliant code examples, is documented at [ballerina.io/learn/scan-rules](https://ballerina.io/learn/scan-rules/).

### Severity levels

The `severity` of a rule indicates how urgently a reported issue should be addressed, and how it can affect development and deployment if left unresolved:

| Severity | Meaning | Impact |
|----------|---------|--------|
| `BLOCKER` | A critical issue that is very likely to cause application failure or a security breach. | Should block merging or deployment until fixed. |
| `HIGH` | A serious issue likely to cause incorrect behavior or expose the application to exploitation. | Should be fixed before deployment. |
| `MEDIUM` | An issue that affects reliability, maintainability, or security to a moderate degree. | Should be scheduled and fixed soon, does not need to block deployment on its own. |
| `LOW` | A minor issue such as a code smell that affects readability or maintainability. | Safe to defer, but worth cleaning up over time. |
| `INFO` | An informational finding with no material severity. | Does not require action; useful for awareness. |

### Core rules

The language-level rules below are defined within this tool.

| Rule ID | Name | Kind | Severity | Description |
|---------|------|------|----------|-------------|
| `ballerina:1` | ["checkpanic" should not be used](https://ballerina.io/learn/scan-rules/#ballerina-1) | Code Smell | Low | An expression is checked with `checkpanic`, which panics instead of returning the error. |
| `ballerina:2` | [Unused function parameters should be removed](https://ballerina.io/learn/scan-rules/#ballerina-2) | Code Smell | Low | A function parameter is declared but never used within the function body. |
| `ballerina:3` | [Public functions should be "isolated"](https://ballerina.io/learn/scan-rules/#ballerina-3) | Code Smell | Low | A public function is not marked `isolated`. |
| `ballerina:4` | [Public methods should be "isolated"](https://ballerina.io/learn/scan-rules/#ballerina-4) | Code Smell | Low | A public method is not marked `isolated`. |
| `ballerina:5` | [Public classes should be "isolated"](https://ballerina.io/learn/scan-rules/#ballerina-5) | Code Smell | Low | A public class is not marked `isolated`. |
| `ballerina:6` | [Public objects should be "isolated"](https://ballerina.io/learn/scan-rules/#ballerina-6) | Code Smell | Low | A public object type is not marked `isolated`. |
| `ballerina:7` | [Conditions should not always evaluate to "true"](https://ballerina.io/learn/scan-rules/#ballerina-7) | Code Smell | Low | An operation evaluates to `true` regardless of the runtime values of its operands. |
| `ballerina:8` | [Conditions should not always evaluate to "false"](https://ballerina.io/learn/scan-rules/#ballerina-8) | Code Smell | Low | An operation evaluates to `false` regardless of the runtime values of its operands. |
| `ballerina:9` | [Operations should not always evaluate to the same value](https://ballerina.io/learn/scan-rules/#ballerina-9) | Code Smell | Low | An operation always evaluates to one of its operands. |
| `ballerina:10` | [Variables should not be assigned to themselves](https://ballerina.io/learn/scan-rules/#ballerina-10) | Code Smell | Low | A variable or field is assigned to itself. |
| `ballerina:11` | [Unused private class fields should be removed](https://ballerina.io/learn/scan-rules/#ballerina-11) | Code Smell | Low | A private class field is declared but never used. |
| `ballerina:12` | [Range expressions should not be empty](https://ballerina.io/learn/scan-rules/#ballerina-12) | Code Smell | Low | A range expression's bounds produce no elements. |
| `ballerina:13` | [Secrets should not be hard-coded](https://ballerina.io/learn/scan-rules/#ballerina-13) | Vulnerability | High | A secret such as a password, API key or token is written in the source as a literal or a constant. |
| `ballerina:14` | [Secrets should be read from configurable variables](https://ballerina.io/learn/scan-rules/#ballerina-14) | Vulnerability | Medium | A secret is taken from a non-configurable variable that holds a fixed value. |

### Library tools

Rules for other Ballerina libraries (`ballerina/file`, `ballerina/http`, `ballerina/io`, `ballerina/log`, `ballerina/os`, etc.) are specified separately by each library's own compiler plugin and are reported alongside the core rules when that library is used in the project being scanned. Refer to [ballerina.io/learn/scan-rules](https://ballerina.io/learn/scan-rules/#library-rules) for the full list of rules contributed by each library tool.
