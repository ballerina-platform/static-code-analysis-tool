# Changelog

All notable changes to the Ballerina scan tool are documented in this file.

The format is based on [Keep a Changelog](https://keepachangelog.com/en/1.1.0/), and this project adheres to [Semantic Versioning](https://semver.org/spec/v2.0.0.html). Each release states the Ballerina distribution it is built against. Releases for older distributions are maintained on the `support/*` branches, which keep their own changelog.

## [Unreleased]

### Changed

- **Breaking:** `tool-scan/resources/rule-info.json`, which the `tool_scan` bala packs, is an object, `{"schemaVersion": "1.0", "rules": [...]}`, instead of an array, and identifies each rule by `rules[].key` instead of `[].sqKey`, so readers of the file must be updated. It lists every published rule in a platform-neutral format instead of the SonarQube format: the fields of each rule's `rules.json` entry, its code examples, a lifecycle with the distribution, scan tool and library versions that added, deprecated or removed it, and a `sonar` extension for the SonarQube values that cannot be derived. It covers the core rules and the rules of the `ballerina` libraries, and a planned rule-info API of Ballerina Central will serve it to tools such as the SonarQube plugin. The format is documented in [Rule info](docs/static-code-analysis-tool/RuleInfo.md). A test checks the file and that its core rules match the scan tool, and a workflow fails a pull request that deletes a rule from it.
- `--report=<json|sarif|html>` selects the reports saved in the `report` folder, and can be given more than once or as a comma-separated list, so one run can save, for example, `scan_results.sarif` for code scanning and the HTML report: `bal scan --report=sarif,html`. The default is `json`, as before. `--format` and `--scan-report` are deprecated and hidden from the help, and print a warning that names their replacement: `--format=sarif` is `--report=sarif`, `--format=json` and `--format=ballerina` are `--report=json`, and `--scan-report` adds `html`. Until it is removed, `--format=sarif` also prints SARIF to standard output, as before. `--format` cannot be combined with `--report`. When more than one results file is saved, each is listed under "View scan results at". ([#132](https://github.com/ballerina-platform/static-code-analysis-tool/issues/132))
- **Breaking:** A relative `--target-dir` is resolved against the current directory, like other command-line paths, instead of against the package or workspace root. `bal scan ../orders --target-dir=out` saves to `out/report` in the current directory instead of `../orders/out/report`. ([#137](https://github.com/ballerina-platform/static-code-analysis-tool/issues/137))
- A single Ballerina file saves its results, and the HTML report with `--report=html`, in the `report` folder of the current directory, as `bal build` saves the executable of a single file there, or in `<dir>/report` with `--target-dir=<dir>`. Before, nothing was saved, and `--target-dir` and `--scan-report` were ignored with a warning. The HTML report of a single file is named after the file. Through the API, such as the test runner of an analyzer, a single file is still saved only when a target directory is given, and a relative one is resolved against the folder of the file. ([#137](https://github.com/ballerina-platform/static-code-analysis-tool/issues/137))
- In a workspace scan, `--target-dir` names one directory for the whole workspace, as it does for `bal build`: the combined results and the HTML report are saved in `<dir>/report` and the results of each package in `<dir>/<package path>/report`, or in `<dir>/_external/<org>/<name>/report` for a package outside the workspace root. Before, an absolute directory made every package write its results to the same file, which the combined results then replaced, so the results of the packages were lost, and a relative directory was created in each package, as `<package>/<dir>/report`. Scripts that read the results of a package from there need to read them from `<dir>/<package path>/report`. Without `--target-dir`, each package still saves its results in its own `target/report`. The same layout applies to a target directory given through the API, such as `TestOptions` of the test runner, which is resolved against the workspace root. ([#192](https://github.com/ballerina-platform/static-code-analysis-tool/issues/192))
- The project loader decides what the scan target is, as for `bal build`, instead of separate path checks: a package, a workspace, the root of a workspace package, which is scanned with its workspace, or a source file outside a package. A path that is neither a directory with a `Ballerina.toml` nor a source file, such as a module directory or a bala, is still rejected without loading anything, with exit code `3`, and a file inside a package, also one that does not load, still names the package to scan. ([#136](https://github.com/ballerina-platform/static-code-analysis-tool/issues/136))
- `bal scan --list-rules` names its last column `Rule Name` instead of `Rule Description`, as it lists the name of each rule, and lists a rule that declares no severity with the severity the quality gate counts it as, followed by `(kind)`, such as `HIGH (kind)` for a `BUG` rule, instead of `-`.
- `bal scan --help` keeps its NAME, SYNOPSIS, DESCRIPTION, OPTIONS and EXAMPLES sections and fits in 80 columns: each option is one line, in alphabetical order, with long and short forms together and a fixed default as `(default: x)`, the details, including the defaults that `Scan.toml` can change, move to the description, and each example has a one-line comment. The command has one description everywhere, "Perform static code analysis of Ballerina source code", in the help, the usage and the picocli command. `?` is no longer a hidden alias of `--help`; `bal scan ?` scans the path `?`. ([#140](https://github.com/ballerina-platform/static-code-analysis-tool/issues/140))

- The HTML report shows a rule that declares no severity with the severity its kind is counted as, `HIGH` for `BUG`, `MEDIUM` for `VULNERABILITY` and `LOW` for `CODE_SMELL`, as the quality gate and the SARIF level count it. Before, it showed no severity for such a rule. The JSON results still give only a severity the rule declares.

### Added

- Each issue that `bal scan` reports has a fingerprint, `ballerinaScanHash/v1`, written to the `partialFingerprints` of each result in the SARIF report and of each issue in `scan_results.json` and the JSON printed to standard output, shown in the HTML report, and given to platform plugins by the new default method `Issue.partialFingerprints()`. It is a hash of the rule ID, the package, the file path relative to the package root and the tokens of the first flagged line, so the hash does not change when lines are added above the issue, the line is re-indented or a comment is added to it. Identical issues in one file are numbered in source order after the hash, such as `:1` and `:2`, so adding an identical issue above them shifts their numbers, such as `:2` to `:3`, while their hash stays the same. Scans run through the language server do not compute fingerprints. ([#113](https://github.com/ballerina-platform/static-code-analysis-tool/issues/113))

### Fixed

- An unknown option, such as `--bogus` or `-x`, and an option written without its value, such as `--report` at the end of the command, exit with code `2`, also when `--help` is given, and are reported as `bal scan: error: unknown option '--bogus'` or `bal scan: error: missing value for --report; expected json, sarif or html`, as the exit code table states. Before, the `bal` launcher rejected them before the tool ran, with exit code `1`. An unknown option written where an option expects its value, such as `--target-dir --bogus`, is reported too, instead of being taken as the value. A path that starts with a dash, such as `-mypkg`, is now read as an unknown option, so write it after `--`, as in `bal scan -- -mypkg`. A value given to an on/off option, such as `--scan-report=yes`, and an option given twice, other than `--report`, `--include-rules`, `--exclude-rules` and `--platforms`, are still rejected by the launcher. ([#195](https://github.com/ballerina-platform/static-code-analysis-tool/issues/195))
- `--fail-on-count=99999999999` and `failOnCount = 99999999999` in `Scan.toml` say that the number is too large, instead of asking for a whole number of 1 or more, and a quoted value in `Scan.toml` for a setting that does not take a string, such as `failOnCount = "5"` or `excludeTests = "true"`, says that it must not be a string. ([#195](https://github.com/ballerina-platform/static-code-analysis-tool/issues/195))
- An `[[analyzer]]` in `Scan.toml` that cannot be resolved, such as one with a misspelled `org` or `name` or a `version` that does not exist, fails the scan and `--list-rules` with a Scan.toml error at its position, with the resolution message when there is one, instead of being skipped while the scan looked clean. An analyzer of a workspace `Scan.toml` that cannot be resolved stops the scan at the first package it fails for instead of failing every package, and one that names a package of the workspace is no longer imported by that package or by the packages it depends on, which overflowed the compiler's stack. A package's own `Scan.toml` that names the package itself is an error. ([#191](https://github.com/ballerina-platform/static-code-analysis-tool/issues/191))
- An `[[analyzer]]` entry with an unknown key, a missing, empty or invalid `org` or `name`, a `version` that is not a version, such as `"latest"`, a `repository` other than `"local"`, or `repository = "local"` without a `version` is a Scan.toml error at its position, instead of the entry or the value being left out without notice. A pre-release `version`, such as `"1.0.0-alpha"`, is accepted. ([#191](https://github.com/ballerina-platform/static-code-analysis-tool/issues/191), [#190](https://github.com/ballerina-platform/static-code-analysis-tool/issues/190))
- A rule ID in the `[rule]` table of a package's own `Scan.toml` that is not a rule of the package, such as `exclude = ["ballerina:999"]`, fails the scan with an error at its line and column, exit code `1`, instead of being ignored. An unknown core rule ID, such as `ballerina:999`, is an error in any `Scan.toml` and is reported before any package is scanned. A rule of the workspace `Scan.toml` fails the scan only when no package that reads it provides it; a rule that only some packages provide is still a warning for the others. A `Scan.toml` shared in another way, such as a remote one, a `configPath` outside the package, or the workspace file of a package scanned on its own, only warns about an analyzer rule the package lacks. An unknown rule in `--include-rules` or `--exclude-rules` is still reported first, with exit code `2`. `--list-rules` still lists the rules. ([#166](https://github.com/ballerina-platform/static-code-analysis-tool/issues/166))
- A `[[platform]]` entry in `Scan.toml` without a `name`, for example because the key is misspelled as `nmae`, or with an empty or blank `name`, such as `name = " "`, is reported with its position along with the other errors of the file, instead of being left out without notice. Before, `bal scan` ignored the entry, and `--platforms` said that the platform was not available and should be added to `[[platform]]`, which it already was. ([#217](https://github.com/ballerina-platform/static-code-analysis-tool/issues/217))
- The JSON and SARIF reports, the JSON and SARIF printed to standard output and the HTML report list issues in the same order in every run: by file path, start line, start column, end line, end column and rule ID. Before, the order followed the order the modules and packages were scanned in, which changed between runs. Issues at the same place whose rules have the same provider and `Rule.numericId()`, such as analyzer rules `myorg/tool:S2` and `myorg/tool:S10` that both give `0`, are ordered by their full rule ID with numbers compared by value, so `myorg/tool:S2` comes first, and in the JSON and SARIF reports a file with no path on disk comes after the files on disk. The HTML report also lists its files and workspace packages by path. ([#193](https://github.com/ballerina-platform/static-code-analysis-tool/issues/193))
- The description of `ballerina:12` stated the empty case of the inclusive `...` and exclusive `..<` range operators the wrong way round. A range is empty when its lower bound is greater than its upper bound, or for `..<`, greater than or equal to it, which is what the rule checks.
- `Reporter.reportIssue(Document, Location, Rule)` accepts a `Rule` that an analyzer implements itself, instead of failing with a `ClassCastException`. The issue's rule is written to the JSON, SARIF and HTML reports in the same shape as the scan tool's own rules. A rule without an ID, kind or description, or with a null tag, fails where it is reported instead of while the reports are written. ([#64](https://github.com/ballerina-platform/static-code-analysis-tool/issues/64))
- The scan reads the issues an analyzer reports without casting the `ScannerContext`'s `Reporter` to the tool's own implementation, so a `ProjectAnalyzer` whose `getScannerContext` gives any `Reporter` works, and that reporter still receives every report. A report that reporter rejects is not counted. ([#64](https://github.com/ballerina-platform/static-code-analysis-tool/issues/64))

- A quoted key or table name in `Scan.toml`, such as `"sonar.host.url" = "..."` or `["rule"]`, is read as the same bare name, as TOML defines. Before, the quotes were kept, so a quoted `[[platform]]` argument reached the plugin's `platformArgs()` with its quotes, a quoted argument ending in `Path` was not resolved against the folder of `Scan.toml`, and a quoted table name was reported as an unknown table. A name written both quoted and bare, such as `[rule]` and `["rule"]`, is reported as a duplicate, while `[["platform"]]` and `[[platform]]` entries form one list. Adding or removing a rule exclusion from the editor updates a quoted `["rule"]` table instead of adding a second one, and keeps a key such as `"sonar.host.url"` quoted. It no longer rewrites a `Scan.toml` that has errors, which would drop the parts it could not read. ([#221](https://github.com/ballerina-platform/static-code-analysis-tool/issues/221))
- A `rules.json` entry of an analyzer whose `standards` has a CWE number or OWASP year that is not a whole number of 1 or more, an OWASP category outside `1` to `10`, a missing OWASP `year` or a `null` entry fails the scan with `invalid standards for rule <id> in plugin '<plugin>'`, and a rule `id` that is not a whole number of 1 or more, such as `1.5`, with the invalid rule error. Before, a missing year was taken as `0` and a `null` CWE kept, giving SARIF tags such as `external/owasp/owasp-a03-0` and `external/cwe/cwe-null`, and an `id` of `1.5` was read as `1`. The CWE and OWASP lists of a rule can no longer be changed through `Rule.standards()`.
- A `rules.json` entry of an analyzer with a field of the wrong type, such as `"tags": "security"`, `"tags": ["security", null]`, `"name": []`, `"helpUri": {}` or a `kind` or `description` that is not a string, fails the scan with `invalid '<field>' for rule <id> in plugin '<plugin>'` or the invalid rule, kind or severity error, which now also names the rule, a `rules.json` that is not valid JSON or has content after the array with `invalid json in 'rules.json' of plugin '<plugin>'` and the position of the error, an empty entry, such as one after a trailing comma, with its index, and an entry that is not an object with the invalid rule error. The lines of `rules.json` are kept apart when it is read, so a `//` comment no longer hides the rest of the file, and a line break written inside a string is kept instead of being removed. Before, the scan stopped with a raw Gson exception, a `null` tag with a `NullPointerException` while the reports were written, and a number given for `name`, `fullDescription`, `helpUri` or `description` was taken as text.
- A rule that an analyzer implements in Java with only a `description()` is reported without a `name` and `details` in the JSON output, as the same rule declared in `rules.json` is. Before, both repeated the description.

## [0.14.0] - 2026-11-17

Built against Ballerina 2201.13.2.

### Changed

- **Breaking:** The `location` of each issue in `scan_results.json` and in the JSON printed to standard output gives one-based lines and columns, as the SARIF report and the compiler's diagnostics do, and the path of the file relative to the package root, or to the workspace root in the output and combined report of a workspace scan, instead of only its file name. The `scan_results.json` of each workspace package gives paths relative to the root of that package. Consumers that added one to the lines or columns, or matched files by name, must be updated. `ScanUtils.convertIssuesToJsonString(List, Project, Map)` is added, and the overloads without the project are deprecated, as they can give only the file name; they also give one-based lines and columns now, as does the JSON printed by the deprecated `ScanUtils.printToConsole(List, PrintStream)` and `printToConsole(List, PrintStream, boolean, Project)`, so a platform plugin or other code that calls them must be updated too. The `Issue` objects that platform plugins receive are unchanged, and `Issue.location()` stays zero-based. ([#172](https://github.com/ballerina-platform/static-code-analysis-tool/issues/172), [#152](https://github.com/ballerina-platform/static-code-analysis-tool/issues/152), [#174](https://github.com/ballerina-platform/static-code-analysis-tool/pull/174))
- `ballerina:13` and `ballerina:14` report a password, passphrase, passcode, `passwd` or `pwd` for any value that is not a placeholder, as well as a secret whose name mentions one, such as `passwordToken`, or a value in a map of passwords, but other secrets, such as API keys, tokens, credentials, auth values and client secrets, only for a value that looks generated: at least 8 characters, not made of words only, not a run of consecutive characters such as `"12345678"`, and with at least 2.5 bits of entropy per character. A run of more than 15 letters in one case is not taken as a word, as base32 and hexadecimal keys are written that way, so it is checked for randomness: `apiKey = "correcthorsebatterystaple"` is reported, as is `totpSecret = "JBSWYDPEHPKPXPQR"`. Values such as `"true"`, `"Basic "`, `"Authorization"` or `"No Proxy"` given to a key, token or auth target are no longer reported, nor are short or readable values under these names, such as `apiKey = "admin"` or `jwtSecret = "my-secret-key"`, as Sonar's `S6418` and gitleaks also require a random-looking value for these secrets. Such a value is still reported where it reaches a password, and a value built from fixed parts, such as `"sk_live_" + KEY`, including parts held by variables, fields or a configurable's default, is checked as a whole. A placeholder is not reported for any secret: an empty value, one character or one repeated character, such as `"a"`, `"*"` or `"xxxxxxxx"`, a template or variable reference, such as `"${DB_PASSWORD}"`, `"{{password}}"`, `"<password>"`, `"$DB_PASSWORD"` or `"%DB_PASSWORD%"`, a value such as `"your-password-here"` or `"YOUR_API_KEY"`, or, in any case, `"changeme"`, `"change_me"`, `"change-me"`, `"changeit"`, `"dummy"`, `"placeholder"`, `"example"`, `"sample"`, `"redacted"`, `"todo"` or `"tbd"`. A password that contains a `${...}` or `{{...}}` reference is not reported either, as its value is given elsewhere, while the rest of a key or token around such a reference is still checked. ([#178](https://github.com/ballerina-platform/static-code-analysis-tool/issues/178), [#180](https://github.com/ballerina-platform/static-code-analysis-tool/pull/180))
- The full descriptions of `ballerina:2` to `ballerina:6` state which constructs they skip. ([#169](https://github.com/ballerina-platform/static-code-analysis-tool/issues/169), [#170](https://github.com/ballerina-platform/static-code-analysis-tool/issues/170), [#171](https://github.com/ballerina-platform/static-code-analysis-tool/issues/171), [#179](https://github.com/ballerina-platform/static-code-analysis-tool/issues/179))

### Deprecated

- `ScanCodeAnalyzerUtils.isDefinedQualifiedNameReference`, which matches the prefix a module is imported with instead of the module, and is no longer used by the core rules.

### Fixed

- `ballerina:2` no longer reports parameters whose signature is fixed elsewhere: methods that implement a method of an object type included with `*T` or of the type of an object constructor, resource methods of a service declaration typed by a service contract, and anonymous functions used where a function type is expected, such as an argument to `reduce`, to a function of the package or to an optional function-typed parameter, or a member of a list or mapping of functions, including one that is destructured or iterated by a `foreach` that declares a named type. An anonymous function with no expected type, such as the value of a `var` variable or a member of a `var` list, is still reported. ([#169](https://github.com/ballerina-platform/static-code-analysis-tool/issues/169))
- `ballerina:2` takes the type of an object constructor or anonymous function that initializes a class field, a record field default, a defaultable parameter or a `let` variable from the declared type of that field, parameter or variable. The methods of an object constructor that initializes a typed class field, such as `final Op op = object { ... }`, are no longer reported, and the methods of one that initializes a field, default value or `let` variable typed by `object {}` or another object type that does not declare them, or declared with `var`, are reported. ([#201](https://github.com/ballerina-platform/static-code-analysis-tool/issues/201))
- `ballerina:2` takes the type of the operand of a type cast from the cast's type wherever the cast is, so an anonymous function in a cast list iterated by `foreach`, such as `foreach F f in <F[]>[function(int a, int b) returns int => a]`, or cast to a function type, such as `any f = <F>function(int a, int b) returns int => a`, is no longer reported. A mapping constructor with only annotations, such as `foreach F f in <@a>{first: function ...}`, is iterated as a map of that type. A cast to `any`, or a cast with only annotations where no type is expected, is still reported. ([#183](https://github.com/ballerina-platform/static-code-analysis-tool/issues/183))
- `ballerina:3` to `ballerina:6` no longer report public constructs in test sources, which are not part of the public API of the package. ([#179](https://github.com/ballerina-platform/static-code-analysis-tool/issues/179))
- `ballerina:5` no longer reports `readonly` classes, and `ballerina:6` no longer reports public `service object` types. ([#170](https://github.com/ballerina-platform/static-code-analysis-tool/issues/170), [#171](https://github.com/ballerina-platform/static-code-analysis-tool/issues/171))
- `ballerina:7` and `ballerina:8` report a comparison with `int:MAX_VALUE`, `int:MIN_VALUE`, `float:Infinity` or `-float:Infinity` on either side of the operator, with any prefix for the `lang.int` and `lang.float` modules, and with a `+` sign or braces. `x <= float:Infinity` is no longer reported as always true, as it is false when `x` is `NaN`, nor is `x <= int:MAX_VALUE` when `x` can be nil. ([#87](https://github.com/ballerina-platform/static-code-analysis-tool/issues/87))
- `ballerina:11` reports an unused private field of an object constructor inside a function, whose references the compiler does not give. ([#204](https://github.com/ballerina-platform/static-code-analysis-tool/pull/204))
- `ballerina:12` reports invalid ranges written with hexadecimal literals or with values outside the 32-bit range. ([#88](https://github.com/ballerina-platform/static-code-analysis-tool/issues/88))
- `ballerina:1` and the other rules check the body of an arrow function, such as `(total, value) => total + checkpanic f()` or `() => checkpanic f()`.
- An issue in the default value of a parameter, such as `int value = checkpanic f()`, is reported once instead of twice.
- `ballerina:2` reports unused parameters of object constructor methods, in a package or a single file. The compiler gives the references of such a parameter twice when the module has an anonymous function, and none otherwise, so the rule now looks up the uses of a parameter in its document. ([#189](https://github.com/ballerina-platform/static-code-analysis-tool/issues/189))
- The SARIF report gives the file name as the `uri` of a single Ballerina file instead of an empty path, and of a file outside the project root instead of a `../` path. ([#174](https://github.com/ballerina-platform/static-code-analysis-tool/pull/174))
- `bal scan --help`, the usage line printed after a usage error and the too-many-arguments error mention workspaces, as in `bal scan [OPTIONS] [<workspace>|<package>|<source-file>]`. The help no longer says that `--list-rules` works only inside a project, as it also lists the rules for a single Ballerina file, and gives the default of `--target-dir` and how a relative path is resolved. Its examples use the real rule IDs `ballerina:1` and `ballerina:2` instead of `ballerina:101` and `ballerina/io:101`. The warnings for `--target-dir` and `--scan-report` on a single Ballerina file name the option they ignore. ([#194](https://github.com/ballerina-platform/static-code-analysis-tool/issues/194))
- Output printed to `System.out` by a compiler plugin while the package compiles, or by a platform plugin, is written to standard error, so `bal scan > issues.json` saves valid JSON, also with `--platforms`. Before, it was appended to the results on standard output. A process started by a platform plugin writes to the streams directly, so a plugin must not let it inherit standard output, as the platform plugin guide now states. ([#175](https://github.com/ballerina-platform/static-code-analysis-tool/pull/175))
- An unknown table or key in `Scan.toml`, such as `[gates]`, `[rules]` or `foo = 1`, is reported with its line and column along with the other errors of the file, instead of being ignored, and so is `[platform]` written as a table instead of `[[platform]]` tables, or a `[[platform]]` `name` or `path` that is not a string. `--platforms` naming a `[[platform]]` entry that has no `path` says that the `path` is missing; in a workspace, such a package is skipped with a warning, as a package that does not declare the platform is, and the scan fails only when no package gives the platform a `path`. A platform without a `path` and one that is not declared are reported in the same run. ([#190](https://github.com/ballerina-platform/static-code-analysis-tool/issues/190))

## [0.13.0] - 2026-11-05

Built against Ballerina 2201.13.2.

### Added

- In-source suppression of scan findings with the `@scan:Suppress` annotation. Suppressed findings are left out of the console output and stay reviewable in the saved reports. ([#115](https://github.com/ballerina-platform/static-code-analysis-tool/pull/115))
- Quality gate with the `--fail-on-severity` and `--fail-on-count` options and a `[gate]` table in `Scan.toml`. The scan exits with code `1` when the number of issues at or above the severity reaches the count. In a workspace, each package is gated on its own issues. ([#146](https://github.com/ballerina-platform/static-code-analysis-tool/pull/146))
- `--exclude-tests[=<true|false>]` option and an `[analysis] excludeTests` setting in `Scan.toml` to leave test sources out of the scan. `ScannerContext.isExcludeTests()` lets analyzers skip test sources. ([#146](https://github.com/ballerina-platform/static-code-analysis-tool/pull/146))
- Workspace `Scan.toml`, used by each workspace package that has no `Scan.toml` of its own. The two files are not merged, and `[[platform]]` is not allowed in the workspace file. ([#146](https://github.com/ballerina-platform/static-code-analysis-tool/pull/146))

### Changed

- `ballerina:13` and `ballerina:14` skip values that cannot be secrets, such as booleans, nil defaults, records of configurables, objects and obvious placeholders. ([#147](https://github.com/ballerina-platform/static-code-analysis-tool/pull/147))
- `ballerina:13` and `ballerina:14` match secret names by word instead of by substring, so names such as `author` and `tokenizer` are no longer reported, and names such as `dbCredential` and `privateKey` are. ([#148](https://github.com/ballerina-platform/static-code-analysis-tool/pull/148))
- `ballerina:13` and `ballerina:14` trace the value given to a secret-named target back to its origin before choosing a rule, so values built from configurables or computed at run time are no longer reported as fixed secrets, and a value is reported once instead of at each step of a chain. ([#150](https://github.com/ballerina-platform/static-code-analysis-tool/pull/150))
- `bal scan` exits with `1` when the scan fails or the gate is tripped, `2` on invalid command-line input and `3` when the path is not a Ballerina package, workspace or source file. Errors are printed as `bal scan: error: <message>`, followed by the location of each problem. ([#146](https://github.com/ballerina-platform/static-code-analysis-tool/pull/146))
- `Scan.toml` validation reports every error with its location, and rejects unknown keys and wrongly typed values. An unknown rule ID in `--include-rules` or `--exclude-rules` is now an error, and include and exclude rules cannot be combined. ([#146](https://github.com/ballerina-platform/static-code-analysis-tool/pull/146))
- A platform declared in `Scan.toml` is reported to only when it is named in `--platforms`, and a platform that fails now fails the scan. A relative platform `path` is resolved against the folder of `Scan.toml` instead of the working directory. ([#146](https://github.com/ballerina-platform/static-code-analysis-tool/pull/146))
- Single file, package and workspace scans print their output in the same order, with one blank line between sections: configuration, warnings, progress, issues, issue summary, report locations, platform output and the gate result. Warnings are printed before the section that follows them. The issue summary now comes before the report locations, single file and workspace scans now print a `Running Scans` heading, and the blank lines are written to standard error, so standard output holds only the results. `--platforms` is rejected for a single Ballerina file. ([#163](https://github.com/ballerina-platform/static-code-analysis-tool/pull/163))
- `TestRunner` and the test-runner `ScanCmd` constructor in `scan-command-test-utils` throw `ScanToolException` instead of `BLauncherException`. ([#146](https://github.com/ballerina-platform/static-code-analysis-tool/pull/146))
- The build provisions the Ballerina distribution itself and uses Gradle 9.5.1. ([#116](https://github.com/ballerina-platform/static-code-analysis-tool/pull/116))

### Fixed

- `ballerina:13` and `ballerina:14` check positional arguments to secret-named parameters in `bal scan`, including calls to library functions, remote methods, resource access actions and `new` expressions. Before, these arguments were only checked in the tests. ([#145](https://github.com/ballerina-platform/static-code-analysis-tool/pull/145))
- `ballerina:2` and `ballerina:11` report the location of the parameter or field declaration instead of including its doc comment and annotations. ([#117](https://github.com/ballerina-platform/static-code-analysis-tool/pull/117), [#118](https://github.com/ballerina-platform/static-code-analysis-tool/pull/118))
- The published tool package contains up-to-date tool TOML files. ([#123](https://github.com/ballerina-platform/static-code-analysis-tool/pull/123))

## [0.12.0] - 2026-10-05

Built against Ballerina 2201.13.2.

### Added

- `ballerina:13` (hard-coded secrets) and `ballerina:14` (non-configurable secrets) rules. ([#90](https://github.com/ballerina-platform/static-code-analysis-tool/pull/90))
- Rule metadata: severity, tags, full descriptions and CWE/OWASP mappings for the core rules, included in the JSON and SARIF reports. ([#90](https://github.com/ballerina-platform/static-code-analysis-tool/pull/90))
- Scanning of workspace projects. ([#79](https://github.com/ballerina-platform/static-code-analysis-tool/pull/79))
- Language server entry point for running scans from the IDE, including issues in dependent workspace packages. ([#86](https://github.com/ballerina-platform/static-code-analysis-tool/pull/86))
- HTML report shows rule metadata and supports filtering issues. ([#92](https://github.com/ballerina-platform/static-code-analysis-tool/pull/92))
- HTML report syntax highlighting, a folder tree and per-package views for workspaces. ([#97](https://github.com/ballerina-platform/static-code-analysis-tool/pull/97))

### Changed

- `bal scan` stops without analyzing when the project has compilation errors. ([#91](https://github.com/ballerina-platform/static-code-analysis-tool/pull/91))
- The "Running scans" message is printed earlier in the run. ([#76](https://github.com/ballerina-platform/static-code-analysis-tool/pull/76))
- Rule help links point to the rule ID anchors on `ballerina.io/learn/scan-rules`. ([#103](https://github.com/ballerina-platform/static-code-analysis-tool/pull/103))

### Fixed

- `ballerina:2` no longer reports parameters of external functions. ([#90](https://github.com/ballerina-platform/static-code-analysis-tool/pull/90))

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

[Unreleased]: https://github.com/ballerina-platform/static-code-analysis-tool/compare/v0.14.0...HEAD
[0.14.0]: https://github.com/ballerina-platform/static-code-analysis-tool/compare/v0.13.0...v0.14.0
[0.13.0]: https://github.com/ballerina-platform/static-code-analysis-tool/compare/v0.12.0...v0.13.0
[0.12.0]: https://github.com/ballerina-platform/static-code-analysis-tool/compare/v0.11.0...v0.12.0
[0.11.0]: https://github.com/ballerina-platform/static-code-analysis-tool/compare/v0.10.0...v0.11.0
[0.10.0]: https://github.com/ballerina-platform/static-code-analysis-tool/compare/v0.9.0...v0.10.0
[0.9.0]: https://github.com/ballerina-platform/static-code-analysis-tool/compare/v0.5.0...v0.9.0
[0.5.0]: https://github.com/ballerina-platform/static-code-analysis-tool/releases/tag/v0.5.0
