# Ballerina Static Code Analyzer

Welcome to the Ballerina static code analysis tool documentation. This section contains,

1. How the Ballerina static code analysis tool works and its features.
2. How to extend the analysis functionalities of the static code analysis tool.
3. How to extend reporting analysis results to static analysis platforms.

These documentations are intended for the developers who wish to understand the internals of the Ballerina static code analysis tool and for developers who are planning to extend features of the tool.

# Contents

- [Overview](#overview)
- [Features](#features)
- [Extending Static Code Analysis Tool's Behavior](#extending-static-code-analysis-tools-behavior)
  - [Compiler Plugins](#compiler-plugins)
  - [Platform Plugins](#platform-plugins)
  - [Adding the scan tool dependency](#adding-the-scan-tool-dependency)
- [References](#references)

# Overview

```mermaid
sequenceDiagram
    actor User
    participant Ballerina Scan Tool
    participant CompilerPlugin
    participant StaticCodeAnalysisPlatformPlugin
    participant Platform
    
    User ->> Ballerina Scan Tool: Runs 'bal scan --platforms=platformName'
    activate User
    deactivate User
    activate Ballerina Scan Tool
    Ballerina Scan Tool ->> Ballerina Scan Tool: Perform core static code analysis
    Ballerina Scan Tool ->> CompilerPlugin: Engage plugins that extend CompilerPlugin
    activate CompilerPlugin
    CompilerPlugin ->> CompilerPlugin: Perform plugin specific static code analysis
    CompilerPlugin ->> Ballerina Scan Tool: Report issues
    deactivate CompilerPlugin
    Ballerina Scan Tool ->> Ballerina Scan Tool: Print and save analysis results
    Ballerina Scan Tool ->> StaticCodeAnalysisPlatformPlugin: Initialize each named platform plugin
    activate StaticCodeAnalysisPlatformPlugin
    Ballerina Scan Tool ->> StaticCodeAnalysisPlatformPlugin: Report analysis results to each named platform plugin
    StaticCodeAnalysisPlatformPlugin ->> Platform: Report analysis results in a platform specific format
    activate Platform
    deactivate Platform
    deactivate StaticCodeAnalysisPlatformPlugin
    deactivate Ballerina Scan Tool
```

The Ballerina static code analysis tool performs analysis on single `BAL` files, Ballerina packages and workspaces, and identifies potential code smells, bugs, and vulnerabilities without executing them.

The tool performs the analysis against a core set of rules based on the core language. If compiler plugins that perform additional static analysis are available, the tool will engage them. It then prints and saves the analysis results, and reports them to the static analysis platforms named in `--platforms` via platform plugins.

# Features

1. Run analysis against all Ballerina documents in a Ballerina package, or in every package of a workspace.

```bash
bal scan
```

2. Run analysis against a standalone Ballerina file. The file path can be relative or absolute.

```bash
bal scan main.bal
```

> Note: Analyzing individual Ballerina files of a package is not allowed; scan the package instead.

3. Run analysis and save analysis results in a specified directory.

```bash
bal scan --target-dir="results"
```

4. Run analysis and save the JSON results and the HTML analysis report.

```bash
bal scan --report=json,html
```

5. Run analysis and save the results in SARIF format and the HTML report in one run.

```bash
bal scan --report=sarif,html
```

> Note: `--report` accepts `json`, `sarif` and `html`, and defaults to `json`. The issues printed to standard output are JSON, or SARIF with the deprecated `--format=sarif`. The deprecated `--format` and `--scan-report` still work, with a warning.

6. View all available rules.

```bash
bal scan --list-rules
```

7. Run analysis for a specific rule.

```bash
bal scan --include-rules="ballerina:1"
```

8. Run analysis for a specific set of rules.

```bash
bal scan --include-rules="ballerina:1, ballerina:2"
```

9. Exclude analysis for a specific rule.

```bash
bal scan --exclude-rules="ballerina:1"
```

10. Exclude analysis for a specific set of rules.

```bash
bal scan --exclude-rules="ballerina:1, ballerina:2"
```

A provider followed by `:*` names every rule of that provider, such as every rule of an analyzer. The analyzer still runs, and the issues it reports are left out:

```bash
bal scan --exclude-rules="exampleOrg/examplePlugin:*"
```

11. Run analysis and report to a static analysis platform (e.g., SonarQube).

```bash
bal scan --platforms=sonarqube
```

> Note: The platform and the path to its plugin JAR must be declared in a `[[platform]]` entry of the `Scan.toml` file. A declared platform is reported to only when it is named in `--platforms`, so a plain `bal scan` never reports to a platform. A scan that a platform runs with `--platform-triggered`, such as the SonarQube Ballerina plugin does, reports to every declared platform unless `--platforms` names some.

12. Run analysis and report to multiple static analysis platforms.

```bash
bal scan --platforms="sonarqube, semgrep, codeql"
```

13. Accept issues in the source with the `@scan:Suppress` annotation, or report every issue regardless of the annotations.

```bash
bal scan --ignore-suppressions
```

14. Fail the scan, with exit code `1`, when the number of issues at or above a severity reaches a count.

```bash
bal scan --fail-on-severity=HIGH --fail-on-count=5
```

15. Leave the test sources out of the scan.

```bash
bal scan --exclude-tests
```

16. Configuring the tool's behavior using a configuration file. (e.g., `Scan.toml`)

```md
📦ballerina_project
 ┣ 📜.devcontainer.json
 ┣ 📜.gitignore
 ┣ 📜Ballerina.toml
 ┣ 📜main.bal
 ┗ 📜Scan.toml
```

For more information on setting up a configuration file, refer to [Scan File Configurations](ScanFileConfigurations.md).

# Extending Static Code Analysis Tool's Behavior

The Ballerina Static Code Analysis tool provides the following methods to extend its behavior,

- Compiler Plugins - plugins that extend the `CompilerPlugin` class can introduce custom rules.
- Platform Plugins - plugins that extend the `StaticCodeAnalysisPlatformPlugin` interface can report analysis results to static analysis platforms.

> Note: Library modules will also implement compiler plugins to introduce library-specific rules. This enables library developers to independently develop and maintain rules applicable to their modules.

## Compiler Plugins

Analysis and reporting of additional issues can be done by implementing plugins that extend the Ballerina `CompilerPlugin` class.

This will be used by,

- Ballerina platform library developers (e.g., ballerina/http, ballerinax/twilio, etc.).
- External users who want to introduce and share custom rules.

As compiler plugins are Ballerina packages, users and organizations can make them available via Ballerina Central.

For more information on performing additional analysis and reporting issues, refer to creating a [Static Code Analyzer Compiler Plugin.](StaticCodeAnalyzerCompilerPlugin.md)

## Platform Plugins

For reporting analysis results to static code analysis platforms, the `StaticCodeAnalysisPlatformPlugin` interface can be implemented.

```java
package io.ballerina.scan;

import java.util.List;

public interface StaticCodeAnalysisPlatformPlugin {
   String platform();
   void init(PlatformPluginContext platformPluginContext);
   void onScan(List<Issue> issues);

   default void onScanComplete(CompletedScan completedScan) {
      onScan(completedScan.issues());
   }
}
```

For each platform named in `--platforms`, the scan tool uses the `platform` method to find the plugin in the JAR declared for that platform in `Scan.toml`. After completing the scans and saving the results, the tool initializes the plugin by calling its `init` method with a platform plugin context, which holds the platform-specific arguments that the user sets in the `[[platform]]` entry of `Scan.toml`, every value as text, so that a boolean `true` reaches the plugin as `"true"`. It then invokes the plugin's `onScanComplete` method once with the completed scan, which gives the issues, the root of the scan and the saved reports, and by default passes the issues to `onScan`. A workspace scan reports once, with the issues of every package, to the platforms of the workspace `Scan.toml` only. The plugin can then report issues to the relevant platform in the expected format. A scan that a platform runs with `--platform-triggered`, such as the SonarQube Ballerina plugin does, reports to every declared platform unless `--platforms` names some, and does not print the results or save the report of each package.

For more information on reporting analysis results to static analysis platforms, refer to creating a [Static Code Analysis Platform Plugin.](StaticCodeAnalysisPlatformPlugin.md)

## Adding the scan tool dependency

Compiler plugins and platform plugins are built against the `io.ballerina.scan:scan-command` artifact, which each release of the scan tool publishes to the GitHub Packages Maven registry of this repository, and against the Ballerina compiler artifacts (`org.ballerinalang`), which the Ballerina language publishes to the GitHub Packages registry of `ballerina-lang`. Neither is on Maven Central, so add the GitHub Packages registry of the `ballerina-platform` organization, which serves both. GitHub Packages requires authentication even for public packages, so use a GitHub user and a personal access token with the `read:packages` scope:

```groovy
repositories {
    mavenCentral()
    maven {
        url = 'https://maven.pkg.github.com/ballerina-platform/*'
        credentials {
            username = System.getenv("packageUser")
            password = System.getenv("packagePAT")
        }
    }
}
```

Each guide lists the dependencies its plugin needs. In them, replace `<scan-tool-version>` with the scan tool release the plugin is built for, from the [releases](https://github.com/ballerina-platform/static-code-analysis-tool/releases), and `<ballerina-version>` with the Ballerina version that release is built against, which the [changelog](../../changelog.md) states for each release. The scan tool runs on Java 21, so compile the plugin for Java 21 or earlier.

The dependencies are `compileOnly`, because the scan tool and the Ballerina distribution provide these classes when `bal scan` runs the plugin. A library the plugin needs that they do not provide must be bundled with the plugin.

To build against unreleased changes of the scan tool, publish it to the local Maven repository, add `mavenLocal()` to the repositories of the plugin, and use the `version` in the `gradle.properties` file of the repository as `<scan-tool-version>`:

```bash
git clone https://github.com/ballerina-platform/static-code-analysis-tool.git
cd static-code-analysis-tool
./gradlew :scan-command:publishToMavenLocal
```

# References

- [Scan Tool Reference](ScanToolReference.md): the options, output, reports, configuration, exit codes, suppressions and rules of `bal scan`
- [Static Code Analysis Support for Ballerina](https://docs.google.com/document/d/1J9Un9zJ05ISLnO1x1olhBqEjmMXqzcfzHnUPoyWwKXQ/edit?usp=sharing)
- [Ballerina Scan Tool](https://docs.google.com/document/d/1l_XvRGPaTJ7YOnn-HQ07erjJQDKjilFRE_mtyga3C-I/edit?usp=sharing)