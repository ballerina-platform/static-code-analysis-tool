# Changelog

All notable changes to the Ballerina scan tool are documented in this file.

The format is based on [Keep a Changelog](https://keepachangelog.com/en/1.1.0/), and this project adheres to [Semantic Versioning](https://semver.org/spec/v2.0.0.html). Each release states the Ballerina distribution it is built against. This branch maintains the 0.11.x line for Ballerina 2201.12 (Update 12). Releases for newer distributions are made from `main`.

## [Unreleased]

### Added

- Each issue that `bal scan` reports has a fingerprint, `ballerinaScanHash/v1`, written to the `partialFingerprints` of each result in the SARIF report and of each issue in `scan_results.json` and the JSON printed to standard output, shown in the HTML report, and given to platform plugins by the new default method `Issue.partialFingerprints()`. It is a hash of the rule ID, the package, the file path relative to the package root and the tokens of the first flagged line, so the hash does not change when lines are added above the issue, the line is re-indented or a comment is added to it. Identical issues in one file are numbered in source order after the hash, such as `:1` and `:2`, so adding an identical issue above them shifts their numbers, such as `:2` to `:3`, while their hash stays the same. Scans run through the language server do not compute fingerprints. (backport of [#245](https://github.com/ballerina-platform/static-code-analysis-tool/pull/245); [#113](https://github.com/ballerina-platform/static-code-analysis-tool/issues/113))
- Rule metadata: each rule has a name, a severity (`BLOCKER`, `HIGH`, `MEDIUM`, `LOW` or `INFO`), a full description, a link to its documentation, tags and the CWE and OWASP Top 10 categories it covers. The core rules carry it, with a link to the rule ID anchor on `ballerina.io/learn/scan-rules`, such as `#ballerina-1`, and a static code analyzer can declare it with the optional `name`, `fullDescription`, `helpUri`, `severity`, `tags` and `standards` fields of its `rules.json` or the new default methods `Rule.name()`, `details()`, `helpUri()`, `severity()`, `tags()` and `standards()`, with the new `Severity`, `Standards` and `OwaspCoverage` types. The metadata is written to the `rule` of each issue in the JSON output and `scan_results.json`, to the HTML report, and to the SARIF rules as `helpUri`, `fullDescription` and `properties.tags`, with `external/cwe/cwe-<n>` and `external/owasp/owasp-a<nn>-<year>` tags. A `severity` in an analyzer's `rules.json` that is not one of the five fails the scan, and so does a `standards` with a CWE number or OWASP year that is not a whole number of 1 or more, an OWASP category outside `1` to `10`, a missing OWASP `year` or a `null` entry, with `invalid standards for rule <id> in plugin '<plugin>'`, and a rule `id` that is not a whole number of 1 or more, such as `1.5`, which was read as `1`. A rule that an analyzer implements in Java with only a `description()` has no `name` or `details` of its own. `bal scan --list-rules` gains a `Severity` column, which shows a rule that declares no severity with the severity its kind is counted as, followed by `(kind)`, such as `HIGH (kind)`, and names the last column `Rule Name` instead of `Rule Description`, as it lists the name of each rule. (backport of [#90](https://github.com/ballerina-platform/static-code-analysis-tool/pull/90), [#103](https://github.com/ballerina-platform/static-code-analysis-tool/pull/103) and [#259](https://github.com/ballerina-platform/static-code-analysis-tool/pull/259))

### Changed

- **Breaking:** The quality gate counts each issue, and the SARIF report gives the `level` of each result, by the severity of its rule instead of by its kind. A rule without a severity is still counted by its kind, `BUG` as `HIGH`, `VULNERABILITY` as `MEDIUM` and `CODE_SMELL` as `LOW`, and the core rules are `LOW`, as before. `GateSeverity.of(RuleKind)` is removed in favour of `ScanUtils.effectiveSeverity(Rule)`, and the `Constants.SARIF_TOOL_URI` constant and the SARIF `informationUri` are removed. (backport of [#90](https://github.com/ballerina-platform/static-code-analysis-tool/pull/90) and [#103](https://github.com/ballerina-platform/static-code-analysis-tool/pull/103))
- **Breaking:** `Rule.description()` of a core rule returns a sentence that describes the rule instead of its title, which `Rule.name()` returns, such as `Avoid checkpanic`, so the `rule` of each issue in the JSON output gives the title as `name` and the sentence as `description`, and `Assertions.assertRule` of `scan-command-test-utils` matches the sentence. A SARIF rule has a `helpUri` only when the rule gives one, and a SARIF result gives the full description of its rule as its message. `bal scan --list-rules` adds a `Severity` column and lists each rule by its name. (backport of [#90](https://github.com/ballerina-platform/static-code-analysis-tool/pull/90) and [#103](https://github.com/ballerina-platform/static-code-analysis-tool/pull/103))
- `--report=<json|sarif|html>` selects the reports saved in the `report` folder, and can be given more than once or as a comma-separated list, so one run can save, for example, `scan_results.sarif` for code scanning and the HTML report: `bal scan --report=sarif,html`. The default is `json`, as before. `--format` and `--scan-report` are deprecated and hidden from the help, and print a warning that names their replacement: `--format=sarif` is `--report=sarif`, `--format=json` and `--format=ballerina` are `--report=json`, and `--scan-report` adds `html`. Until it is removed, `--format=sarif` also prints SARIF to standard output, as before. `--format` cannot be combined with `--report`. When more than one results file is saved, each is listed under "View scan results at". (backport of [#242](https://github.com/ballerina-platform/static-code-analysis-tool/pull/242); [#132](https://github.com/ballerina-platform/static-code-analysis-tool/issues/132))
- **Breaking:** `tool-scan/resources/rule-info.json`, which the `tool_scan` bala packs, is an object, `{"schemaVersion": "1.0", "rules": [...]}`, instead of an array, and identifies each rule by `rules[].key` instead of `[].sqKey`, so readers of the file must be updated. It lists every published rule in a platform-neutral format instead of the SonarQube format: the fields of each rule's `rules.json` entry, its code examples, a lifecycle with the distribution, scan tool and library versions that added, deprecated or removed it, and a `sonar` extension for the SonarQube values that cannot be derived. It covers the core rules, including those added in later scan tool versions, and the rules of the `ballerina` libraries, and a planned rule-info API of Ballerina Central will serve it to tools such as the SonarQube plugin. The format is documented in [Rule info](docs/static-code-analysis-tool/RuleInfo.md). A test checks the file and that its core rules match the scan tool, and a workflow fails a pull request that deletes a rule from it. (backport of [#246](https://github.com/ballerina-platform/static-code-analysis-tool/pull/246))
- **Breaking:** A relative `--target-dir` is resolved against the current directory, like other command-line paths, instead of against the package root. `bal scan ../orders --target-dir=out` saves to `out/report` in the current directory instead of `../orders/out/report`. (backport of [#240](https://github.com/ballerina-platform/static-code-analysis-tool/pull/240); [#137](https://github.com/ballerina-platform/static-code-analysis-tool/issues/137))
- A single Ballerina file saves its results, and the HTML report with `--report=html`, in the `report` folder of the current directory, as `bal build` saves the executable of a single file there, or in `<dir>/report` with `--target-dir=<dir>`. Before, nothing was saved, and `--target-dir` and `--scan-report` were ignored with a warning. The HTML report of a single file is named after the file. Through the API, such as the test runner of an analyzer, a single file is still saved only when a target directory is given, and a relative one is resolved against the folder of the file. (backport of [#240](https://github.com/ballerina-platform/static-code-analysis-tool/pull/240); [#137](https://github.com/ballerina-platform/static-code-analysis-tool/issues/137))
- A rule ID in the `[rule]` table of a package's own `Scan.toml` that is not a rule of the package, such as `exclude = ["ballerina:999"]`, fails the scan with an error at its line and column, exit code `1`, instead of being ignored. An unknown core rule ID is an error in any `Scan.toml`, while a `Scan.toml` shared through a remote or outside `configPath` only warns about an analyzer rule the package lacks. An unknown rule in `--include-rules` or `--exclude-rules` is still reported first, with exit code `2`. `--list-rules` still lists the rules. (backport of [#238](https://github.com/ballerina-platform/static-code-analysis-tool/pull/238); [#166](https://github.com/ballerina-platform/static-code-analysis-tool/issues/166))
- The project loader decides what the scan target is, as for `bal build`, instead of separate path checks: a package or a source file outside a package. A path that is neither a directory with a `Ballerina.toml` nor a source file, such as a module directory or a bala, is still rejected without loading anything, with exit code `3`, and a file inside a package, also one that does not load, still names the package to scan. (port of [#136](https://github.com/ballerina-platform/static-code-analysis-tool/issues/136))

### Fixed

- An unknown option, such as `--bogus` or `-x`, and an option written without its value, such as `--report` at the end of the command, exit with code `2`, also when `--help` is given, and are reported as `bal scan: error: unknown option '--bogus'` or `bal scan: error: missing value for --report; expected json, sarif or html`, as the exit code table states. Before, the `bal` launcher rejected them before the tool ran, with exit code `1`. An unknown option written where an option expects its value, such as `--target-dir --bogus`, is reported too, instead of being taken as the value. A path that starts with a dash, such as `-mypkg`, is now read as an unknown option, so write it after `--`, as in `bal scan -- -mypkg`. A value given to an on/off option, such as `--scan-report=yes`, and an option given twice, other than `--report`, `--include-rules`, `--exclude-rules` and `--platforms`, are still rejected by the launcher. (backport of [#236](https://github.com/ballerina-platform/static-code-analysis-tool/pull/236); [#195](https://github.com/ballerina-platform/static-code-analysis-tool/issues/195))
- `--fail-on-count=99999999999` and `failOnCount = 99999999999` in `Scan.toml` say that the number is too large, instead of asking for a whole number of 1 or more, and a quoted value in `Scan.toml` for a setting that does not take a string, such as `failOnCount = "5"` or `excludeTests = "true"`, says that it must not be a string. (backport of [#236](https://github.com/ballerina-platform/static-code-analysis-tool/pull/236); [#195](https://github.com/ballerina-platform/static-code-analysis-tool/issues/195))
- An `[[analyzer]]` in `Scan.toml` that cannot be resolved, such as one with a misspelled `org` or `name` or a `version` that does not exist, fails the scan and `--list-rules` with a Scan.toml error at its position, with the resolution message when there is one, instead of being skipped while the scan looked clean. An analyzer whose `version` does not exist fails even when an older version of it is locked. A package's own `Scan.toml` that names the package itself is an error, while a shared one, through `configPath`, is not imported by that package. (backport of [#230](https://github.com/ballerina-platform/static-code-analysis-tool/pull/230); [#191](https://github.com/ballerina-platform/static-code-analysis-tool/issues/191))
- An `[[analyzer]]` entry with an unknown key, a missing, empty or invalid `org` or `name`, a `version` that is not a version, such as `"latest"`, a `repository` other than `"local"`, or `repository = "local"` without a `version` is a Scan.toml error at its position, instead of the entry or the value being left out without notice. A pre-release `version`, such as `"1.0.0-alpha"`, is accepted. (backport of [#230](https://github.com/ballerina-platform/static-code-analysis-tool/pull/230); [#191](https://github.com/ballerina-platform/static-code-analysis-tool/issues/191), [#190](https://github.com/ballerina-platform/static-code-analysis-tool/issues/190))
- A `[[platform]]` entry in `Scan.toml` without a `name`, for example because the key is misspelled as `nmae`, or with an empty or blank `name`, such as `name = " "`, is reported with its position along with the other errors of the file, instead of being left out without notice. Before, `bal scan` ignored the entry, and `--platforms` said that the platform was not available and should be added to `[[platform]]`, which it already was. (backport of [#227](https://github.com/ballerina-platform/static-code-analysis-tool/pull/227); [#217](https://github.com/ballerina-platform/static-code-analysis-tool/issues/217))
- `Reporter.reportIssue(Document, Location, Rule)` accepts a `Rule` that an analyzer implements itself, instead of failing with a `ClassCastException`. The issue's rule is written to the JSON, SARIF and HTML reports in the same shape as the scan tool's own rules. A rule without an ID, kind or description fails where it is reported instead of while the reports are written. (backport of [#233](https://github.com/ballerina-platform/static-code-analysis-tool/pull/233); [#64](https://github.com/ballerina-platform/static-code-analysis-tool/issues/64))
- The scan reads the issues an analyzer reports without casting the `ScannerContext`'s `Reporter` to the tool's own implementation, so a `ProjectAnalyzer` whose `getScannerContext` gives any `Reporter` works, and that reporter still receives every report. A report that reporter rejects is not counted. (backport of [#233](https://github.com/ballerina-platform/static-code-analysis-tool/pull/233); [#64](https://github.com/ballerina-platform/static-code-analysis-tool/issues/64))
- A quoted key or table name in `Scan.toml`, such as `"sonar.host.url" = "..."` or `["rule"]`, is read as the same bare name, as TOML defines. Before, the quotes were kept, so a quoted `[[platform]]` argument reached the plugin's `platformArgs()` with its quotes, a quoted argument ending in `Path` was not resolved against the folder of `Scan.toml`, and a quoted table name was reported as an unknown table. A name written both quoted and bare, such as `[rule]` and `["rule"]`, is reported as a duplicate, while `[["platform"]]` and `[[platform]]` entries form one list. (backport of [#225](https://github.com/ballerina-platform/static-code-analysis-tool/pull/225); [#221](https://github.com/ballerina-platform/static-code-analysis-tool/issues/221))
- The JSON and SARIF reports, the JSON and SARIF printed to standard output and the HTML report list issues in the same order in every run: by file path, start line, start column, end line, end column and rule ID. Before, the order followed the order the modules were scanned in, which changed between runs. Issues at the same place whose rules have the same provider and `Rule.numericId()`, such as analyzer rules `myorg/tool:S2` and `myorg/tool:S10` that both give `0`, are ordered by their full rule ID with numbers compared by value, so `myorg/tool:S2` comes first, and in the JSON and SARIF reports a file with no path on disk comes after the files on disk. The HTML report also lists its files by path. (backport of [#232](https://github.com/ballerina-platform/static-code-analysis-tool/pull/232); [#193](https://github.com/ballerina-platform/static-code-analysis-tool/issues/193))

## [0.11.2] - 2026-11-17

Built against Ballerina 2201.12.0.

### Changed

- **Breaking:** The `location` of each issue in `scan_results.json` and in the JSON printed to standard output gives one-based lines and columns, as the SARIF report and the compiler's diagnostics do, and the path of the file relative to the package root instead of only its file name. Consumers that added one to the lines or columns, or matched files by name, need to be updated. `ScanUtils.convertIssuesToJsonString(List, Project, Map)` is added, and `convertIssuesToJsonString(List)` is deprecated, as it can give only the file name; it also gives one-based lines and columns now, as does the JSON printed by the deprecated `ScanUtils.printToConsole(List, PrintStream)` and `printToConsole(List, PrintStream, boolean, Project)`, so a platform plugin or other code that calls them must be updated too. The `Issue` objects that platform plugins receive are unchanged, and `Issue.location()` stays zero-based. (backport of [#174](https://github.com/ballerina-platform/static-code-analysis-tool/pull/174); [#172](https://github.com/ballerina-platform/static-code-analysis-tool/issues/172), [#152](https://github.com/ballerina-platform/static-code-analysis-tool/issues/152))

### Deprecated

- `ScanCodeAnalyzerUtils.isDefinedQualifiedNameReference`, which matches the prefix a module is imported with instead of the module, and is no longer used by the core rules.

### Fixed

- `bal scan --help` gives the default of `--target-dir`, the `target` directory of the package, and how a relative path is resolved. Its examples use the real rule IDs `ballerina:1` and `ballerina:2` instead of `ballerina:101` and `ballerina/io:101`. The warnings for `--target-dir` and `--scan-report` on a single Ballerina file name the option they ignore. (backport of [#212](https://github.com/ballerina-platform/static-code-analysis-tool/pull/212); [#194](https://github.com/ballerina-platform/static-code-analysis-tool/issues/194))
- Output printed to `System.out` by a compiler plugin while the package compiles, or by a platform plugin, is written to standard error, so `bal scan > issues.json` saves valid JSON, also with `--platforms`. Before, it was appended to the results on standard output. A process started by a platform plugin writes to the streams directly, so a plugin must not let it inherit standard output, as the platform plugin guide now states. (backport of [#175](https://github.com/ballerina-platform/static-code-analysis-tool/pull/175))
- `ballerina:2` no longer reports parameters whose signature is fixed elsewhere: methods that implement a method of an object type included with `*T` or of the type of an object constructor, resource methods of a service declaration typed by a service contract, and anonymous functions used where a function type is expected, such as an argument to `reduce`, to a function of the package or to an optional function-typed parameter, or a member of a list or mapping of functions, including one that is destructured or iterated by a `foreach` that declares a named type. An anonymous function with no expected type, such as the value of a `var` variable or a member of a `var` list, is still reported. (backport of [#173](https://github.com/ballerina-platform/static-code-analysis-tool/pull/173); [#169](https://github.com/ballerina-platform/static-code-analysis-tool/issues/169))
- `ballerina:2` takes the type of an object constructor or anonymous function that initializes a class field, a record field default, a defaultable parameter or a `let` variable from the declared type of that field, parameter or variable. The methods of an object constructor that initializes a typed class field, such as `final Op op = object { ... }`, are no longer reported, and the methods of one that initializes a field, default value or `let` variable typed by `object {}` or another object type that does not declare them, or declared with `var`, are reported. (backport of [#204](https://github.com/ballerina-platform/static-code-analysis-tool/pull/204); [#201](https://github.com/ballerina-platform/static-code-analysis-tool/issues/201))
- `ballerina:2` takes the type of the operand of a type cast from the cast's type wherever the cast is, so an anonymous function in a cast list iterated by `foreach`, such as `foreach F f in <F[]>[function(int a, int b) returns int => a]`, or cast to a function type, such as `any f = <F>function(int a, int b) returns int => a`, is no longer reported. A mapping constructor with only annotations, such as `foreach F f in <@a>{first: function ...}`, is iterated as a map of that type. A cast to `any`, or a cast with only annotations where no type is expected, is still reported. (backport of [#204](https://github.com/ballerina-platform/static-code-analysis-tool/pull/204); [#183](https://github.com/ballerina-platform/static-code-analysis-tool/issues/183))
- `ballerina:3` to `ballerina:6` no longer report public constructs in test sources, which are not part of the public API of the package. (backport of [#173](https://github.com/ballerina-platform/static-code-analysis-tool/pull/173); [#179](https://github.com/ballerina-platform/static-code-analysis-tool/issues/179))
- `ballerina:5` no longer reports `readonly` classes, and `ballerina:6` no longer reports public `service object` types. (backport of [#173](https://github.com/ballerina-platform/static-code-analysis-tool/pull/173); [#170](https://github.com/ballerina-platform/static-code-analysis-tool/issues/170), [#171](https://github.com/ballerina-platform/static-code-analysis-tool/issues/171))
- `ballerina:7` and `ballerina:8` report a comparison with `int:MAX_VALUE`, `int:MIN_VALUE`, `float:Infinity` or `-float:Infinity` on either side of the operator, with any prefix for the `lang.int` and `lang.float` modules, and with a `+` sign or braces. `x <= float:Infinity` is no longer reported as always true, as it is false when `x` is `NaN`, nor is `x <= int:MAX_VALUE` when `x` can be nil. (backport of [#173](https://github.com/ballerina-platform/static-code-analysis-tool/pull/173); [#87](https://github.com/ballerina-platform/static-code-analysis-tool/issues/87))
- `ballerina:12` reports invalid ranges written with hexadecimal literals or with values outside the 32-bit range. (backport of [#173](https://github.com/ballerina-platform/static-code-analysis-tool/pull/173); [#88](https://github.com/ballerina-platform/static-code-analysis-tool/issues/88))
- `ballerina:1` and the other rules check the body of an arrow function, such as `(total, value) => total + checkpanic f()` or `() => checkpanic f()`. (backport of [#173](https://github.com/ballerina-platform/static-code-analysis-tool/pull/173))
- An issue in the default value of a parameter, such as `int value = checkpanic f()`, is reported once instead of twice. (backport of [#173](https://github.com/ballerina-platform/static-code-analysis-tool/pull/173))
- `ballerina:2` reports unused parameters of object constructor methods, whose references the compiler gives twice. (backport of [#173](https://github.com/ballerina-platform/static-code-analysis-tool/pull/173))
- The SARIF report gives the file name as the `uri` of a single Ballerina file instead of an empty path. (backport of [#174](https://github.com/ballerina-platform/static-code-analysis-tool/pull/174))
- An unknown table or key in `Scan.toml`, such as `[gates]`, `[rules]` or `foo = 1`, is reported with its line and column along with the other errors of the file, instead of being ignored, and so is `[platform]` written as a table instead of `[[platform]]` tables, or a `[[platform]]` `name` or `path` that is not a string. `--platforms` naming a `[[platform]]` entry that has no `path` says that the `path` is missing, in the same run as a platform that is not declared. (backport of [#215](https://github.com/ballerina-platform/static-code-analysis-tool/pull/215); [#190](https://github.com/ballerina-platform/static-code-analysis-tool/issues/190))

## [0.11.1] - 2026-11-10

Built against Ballerina 2201.12.0.

### Added

- In-source suppression of scan findings with the `@scan:Suppress` annotation. Suppressed findings are left out of the console output and stay reviewable in the saved reports. ([#119](https://github.com/ballerina-platform/static-code-analysis-tool/pull/119), backport of [#115](https://github.com/ballerina-platform/static-code-analysis-tool/pull/115))
- Each issue in the JSON and SARIF output carries the source text it covers, as `location.snippet` and `region.snippet.text`.

### Changed

- The "Running scans" message is printed earlier in the run. ([#76](https://github.com/ballerina-platform/static-code-analysis-tool/pull/76))
- Single file and package scans print their output in the same order, with one blank line between sections: configuration, warnings, progress, issues, issue summary, report locations, platform output and the gate result. Warnings are printed before the section that follows them, and the blank lines are written to standard error, so standard output holds only the results. `--platforms` is rejected for a single Ballerina file.
- `--include-rules` and `--exclude-rules` add to `include` and `exclude` in `Scan.toml` instead of replacing them.
- The HTML scan report uses the redesigned report of 0.12.0: syntax highlighting, a folder tree that lists every scanned file, issue filtering, and the severity of each issue, which is the one the gate counts its rule kind as. (backport of [#92](https://github.com/ballerina-platform/static-code-analysis-tool/pull/92), [#97](https://github.com/ballerina-platform/static-code-analysis-tool/pull/97) and [#102](https://github.com/ballerina-platform/static-code-analysis-tool/pull/102))
- The build provisions the Ballerina distribution itself and uses Gradle 9.5.1. ([#120](https://github.com/ballerina-platform/static-code-analysis-tool/pull/120))
- A package is scanned, or has its rules listed, only when its dependencies are locked in `Dependencies.toml`; otherwise the scan asks to run `bal build` first.
- `bal scan --list-rules` prints "Resolving scan rules from package dependencies" instead of "Running Scans", and fails when the package does not compile.
- The `fileName` of an issue in a single Ballerina file is the file name, without a `./` prefix.

### Fixed

- `ballerina:2` and `ballerina:11` report the location of the parameter or field declaration instead of including its doc comment and annotations. ([#120](https://github.com/ballerina-platform/static-code-analysis-tool/pull/120), backport of [#117](https://github.com/ballerina-platform/static-code-analysis-tool/pull/117) and [#118](https://github.com/ballerina-platform/static-code-analysis-tool/pull/118))
- `ballerina:2` no longer reports parameters of external functions. ([#120](https://github.com/ballerina-platform/static-code-analysis-tool/pull/120))
- The published tool package contains up-to-date tool TOML files. ([#122](https://github.com/ballerina-platform/static-code-analysis-tool/pull/122))
- `bal scan --exclude-tests` no longer fails with `NoClassDefFoundError` on the picocli version bundled with the `bal` launcher.
- `bal scan .` scans the package in the current directory instead of failing with "'.' is already within a Ballerina package".

## [0.11.0] - 2025-08-06

Built against Ballerina 2201.12.0.

### Added

- `--format=<json|sarif>` option to choose the report format. ([#70](https://github.com/ballerina-platform/static-code-analysis-tool/pull/70))

## [0.10.0] - 2025-06-02

Built against Ballerina 2201.12.0.

### Added

- Test API (`scan-command-test-utils`) for testing analyzers and rules of compiler plugins.
- Rule documentation in the README.

### Fixed

- Line coverage shown in the HTML report.

## [0.9.0] - 2025-03-17

Built against Ballerina 2201.12.0.

### Added

- `ballerina:3` to `ballerina:6`: non-isolated public functions, methods, classes and objects.
- `ballerina:7` to `ballerina:9`: operations that always evaluate to true, to false, or to the same value.
- `ballerina:10`: variables assigned to themselves.
- `ballerina:11`: unused private class fields.
- `ballerina:12`: invalid range expressions.

### Changed

- Rules are sorted by their numeric ID when listed.

## [0.5.0] - 2024-11-05

Built against Ballerina 2201.10.2.

### Added

- `bal scan` command with console output, a JSON report and an HTML report (`--scan-report`).
- `ballerina:1` (avoid `checkpanic`) and `ballerina:2` (unused function parameters) rules.
- Rule selection with `--include-rules`, `--exclude-rules` and `--list-rules`, and configuration through `Scan.toml`, including remote configurations.
- Loading analyzers from compiler plugins and reporting to static code analysis platforms with `--platforms`.

[Unreleased]: https://github.com/ballerina-platform/static-code-analysis-tool/compare/v0.11.2...support/dist-2201.12/0.11.x
[0.11.2]: https://github.com/ballerina-platform/static-code-analysis-tool/compare/v0.11.1...v0.11.2
[0.11.1]: https://github.com/ballerina-platform/static-code-analysis-tool/compare/v0.11.0...v0.11.1
[0.11.0]: https://github.com/ballerina-platform/static-code-analysis-tool/compare/v0.10.0...v0.11.0
[0.10.0]: https://github.com/ballerina-platform/static-code-analysis-tool/compare/v0.9.0...v0.10.0
[0.9.0]: https://github.com/ballerina-platform/static-code-analysis-tool/compare/v0.5.0...v0.9.0
[0.5.0]: https://github.com/ballerina-platform/static-code-analysis-tool/releases/tag/v0.5.0
