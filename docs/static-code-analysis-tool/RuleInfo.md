# Rule info

[`scan-command/tool-scan/resources/rule-info.json`](../../scan-command/tool-scan/resources/rule-info.json) lists every published Ballerina scan rule: the core rules of the scan tool and the rules of the `ballerina` and `ballerinax` libraries. It is the single source of rule metadata for tools that do not run the scan tool, such as the SonarQube plugin. It is packed into the `tool_scan` bala. Ballerina Central will serve it through a rule-info API, which is planned, so that tools only need to reach Central.

The file is platform-neutral. Each rule carries the fields of its `rules.json` entry, its documentation, its lifecycle, and optional platform-specific extensions for values that cannot be derived from the generic fields.

## Format

```json
{
  "schemaVersion": "2.0",
  "rules": [
    {
      "key": "ballerina/http:1",
      "id": 1,
      "kind": "VULNERABILITY",
      "severity": "MEDIUM",
      "name": "HTTP resources should not use the \"default\" accessor",
      "description": "One sentence, as in rules.json.",
      "fullDescription": "Why this is an issue, as in rules.json.",
      "exceptions": ["What is not reported, and why, as in rules.json."],
      "message": {"template": "Resource `{0}` accepts every HTTP method through the `default` accessor.", "parameters": ["resourcePath"], "default": "This resource accepts every HTTP method through the `default` accessor."},
      "hint": "How to fix an issue of the rule, as in rules.json.",
      "remediationEffort": "EASY",
      "helpUri": "https://ballerina.io/learn/scan-rules/#ballerina-http-1",
      "tags": ["http", "csrf"],
      "standards": {"cwe": [352, 749], "owasp": [{"year": 2025, "categories": [1]}]},
      "examples": [
        {"noncompliant": [{"language": "ballerina", "code": "..."}], "compliant": [{"description": "...", "language": "ballerina", "code": "..."}]}
      ],
      "lifecycle": {"added": {"distribution": "2201.11.0", "scanTool": "0.5.0", "library": "2.13.0"}},
      "extensions": {"sonar": {"cleanCodeAttribute": "TRUSTWORTHY"}}
    }
  ]
}
```

`schemaVersion` is a string, `2.x`. Within a major version, changes to the schema only add optional fields, and readers ignore fields and extensions they do not know. Version 2 changes the type of `hint`, which can be a template object instead of a string, so a reader of version 1 must be updated before it reads version 2. The rules in the file change independently of the schema: rules are added, and the metadata of a rule is updated, but its key never changes.

## Generic fields

| Field | Required | Description |
|-------|----------|-------------|
| `key` | Yes | `ballerina:<id>` for a core rule, and `<org>/<module>:<id>` for a library rule, such as `ballerina/http:1`. A key never changes and is never reused. |
| `id` | Yes | The `id` of the rule in its `rules.json`. |
| `kind` | Yes | `CODE_SMELL`, `BUG` or `VULNERABILITY`, as in `rules.json`. |
| `name` | Yes | As in `rules.json`: the title of the rule, which says what should or should not be done. |
| `severity` | Yes | `BLOCKER`, `HIGH`, `MEDIUM`, `LOW` or `INFO`, as in `rules.json`. |
| `description` | Yes | As in `rules.json`. |
| `fullDescription` | No | As in `rules.json`. Explains why the rule reports an issue. |
| `exceptions` | No | As in `rules.json`. What the rule does not report, and why, one exception per entry. Added in schema version `2.0`. |
| `message` | No | As in `rules.json`. What is wrong at the spot of an issue of the rule: a string, or a `template` with its `parameters` and a `default`. Added in schema version `2.0`. |
| `hint` | No | As in `rules.json`. How to fix an issue of the rule: a string, or a `template` with its `parameters` and a `default`, the fixed hint. Added in schema version `1.1` as a string; a template from `2.0`. |
| `remediationEffort` | No | As in `rules.json`. `TRIVIAL`, `EASY`, `MEDIUM`, `MAJOR`, `HIGH` or `COMPLEX`; `TRIVIAL` when left out. Added in schema version `2.0`. |
| `helpUri` | No | As in `rules.json`. |
| `tags` | No | As in `rules.json`, without tags for the security standards, which readers derive from `standards`. |
| `standards` | No | As in `rules.json`: CWE numbers, and OWASP Top 10 categories by year. |
| `examples` | No | Code examples. Each example groups one or more noncompliant code blocks with one or more compliant solutions, and readers show every block on each side, since the two sides need not have the same number of blocks. A code block has `code`, and optionally `language`, a Markdown `description` shown before the code and a Markdown `explanation` shown after it. An example may have a `title`. |
| `lifecycle` | Yes | See [Lifecycle](#lifecycle). |
| `extensions` | No | Platform-specific values, keyed by platform. See [SonarQube extension](#sonarqube-extension). |

The fields that come from `rules.json` must match it. Every field of a rule in `rules.json` is in its entry, and its `examples` become one example group whose code blocks have `"language": "ballerina"`. For core rules, `RuleInfoTest` checks that each entry is the one derived from [`core-rules/rules.json`](../../scan-command/src/main/resources/core-rules/rules.json).

## Lifecycle

Each rule records the versions in which it was added, and optionally deprecated and removed. Each stage lists the lowest compatible versions:

| Field | Required | Description |
|-------|----------|-------------|
| `distribution` | Yes | The lowest Ballerina distribution, such as `2201.12.0`. |
| `scanTool` | No | The lowest scan tool version, such as `0.10.0`. |
| `library` | No | For a library rule, the lowest version of the library, such as `2.14.0`. |
| `reason` | For `deprecated` and `removed` | Why the rule is deprecated or removed. |
| `replacedBy` | No | For `deprecated` and `removed`, the key of the rule that replaces it. |

A stage is reached once every version it lists is met. For example, `"added": {"distribution": "2201.12.0", "scanTool": "0.10.0", "library": "2.14.7"}` means that a project needs Ballerina 2201.12.0, scan tool 0.10.0 and the library at 2.14.7 or later to get the rule.

`deprecated` is optional. A rule can be removed directly, for example when a change to the language specification makes it redundant:

```json
"lifecycle": {
  "added": {"distribution": "2201.8.0", "scanTool": "0.9.0"},
  "removed": {"distribution": "2201.14.0", "reason": "The language now rejects this construct at compile time."}
}
```

Rules are never deleted from the file, since SonarQube servers keep reporting a rule for projects on the versions before its removal, and close the issues of a rule that disappears. The `Rule info` workflow fails a pull request that deletes a rule.

## SonarQube extension

The SonarQube plugin derives most of the SonarQube metadata of a rule from its generic fields:

| SonarQube field | Derived from |
|-----------------|--------------|
| Type | `kind` |
| Severity | `severity`: `BLOCKER` to Blocker, `HIGH` to Critical, `MEDIUM` to Major, `LOW` to Minor and `INFO` to Info |
| Impact | The software quality of `kind` (maintainability for `CODE_SMELL`, reliability for `BUG`, security for `VULNERABILITY`), with `severity` |
| Security standards and their tags | `standards`, with the OWASP Top 10:2025 categories |
| Tags | `tags`, lowercased |
| Status | Deprecated when the rule is deprecated or removed, with a notice at the top of its description, and ready otherwise |
| Remediation | `Constant/Issue`, with `remediationEffort` as the cost: `TRIVIAL` to `5min`, `EASY` to `10min`, `MEDIUM` to `20min`, `MAJOR` to `1h`, `HIGH` to `3h` and `COMPLEX` to `1d` |
| "Why is this an issue?" | `fullDescription`, or `description` when it has none, followed by `exceptions` |
| "How can I fix it?" | `hint`, or the `default` of a hint template, then `examples` |
| "More info" | `helpUri`, and links to the CWE and OWASP pages of `standards` |

The `sonar` extension holds what cannot be derived. Every field is optional:

| Field | Default | How to decide it |
|-------|---------|------------------|
| `title` | `name` | Only for a rule whose `name` is not yet a title in the [SonarQube style](https://docs.sonarsource.com/sonarqube-community-build/extension-guide/adding-coding-rules/#guidelines-when-writing-rules-for-issues) that states what should or should not be done, such as `"checkpanic" should not be used`. A rule of a schema version 2 `rules.json` has such a name, and no title. |
| `cleanCodeAttribute` | `CONVENTIONAL` | One of the [clean code attributes](https://docs.sonarsource.com/sonarqube-community-build/core-concepts/clean-code/definition/), such as `CONVENTIONAL`, `CLEAR`, `LOGICAL`, `COMPLETE` or `TRUSTWORTHY`. |
| `impacts` | None | Impacts on [software qualities](https://docs.sonarsource.com/sonarqube-community-build/quality-standards-administration/managing-rules/software-qualities/) other than the one derived from `kind`, as `{"softwareQuality": "RELIABILITY", "severity": "LOW"}`. An entry for the derived quality replaces its severity. |
| `remediation` | From `remediationEffort` | Only for a rule without a `remediationEffort`, or one whose cost depends on the issue: `func` is `Constant/Issue` with `constantCost`, `Linear` with `linearFactor`, or `Linear with offset` with `linearFactor` and `linearOffset`, with an optional `linearDesc`. Efforts are durations such as `5min` or `1h`. |
| `scope` | `All` | `Main`, `Tests` or `All`, the sources the rule applies to. |
| `moreInfo` | None | Extra links, as `{"title": "...", "url": "..."}`. Links to `helpUri`, CWE and OWASP pages are added by the plugin. |

## Changing the file

- **A new rule:** add an entry with the fields of its `rules.json`, including its `lifecycle`, `examples` and `sonar` extension, which a schema version 2 `rules.json` holds.
- **A changed rule:** update the generic fields to match `rules.json`. Keep the key.
- **A deprecated or removed rule:** add `lifecycle.deprecated` or `lifecycle.removed`. Keep the entry.
