# RETORCH

Multi-module Maven project (Java 8): `retorch-annotations`, `retorch-orchestration`, `retorch-profiling`.

## IRON RULE: specs are always in sync with the code

Specs are grouped by module and every package has its own file: `.claude/specs/<module>/<package>.md`
(index: `.claude/specs/README.md`).

**Any change to a package — behavior, public API, file formats, configuration properties, generated scripts or
Jenkinsfile, CLI arguments, resources, or its tests — MUST update that package's spec in the same change.**

- Before editing a package, read its spec; if the code and the spec disagree, tell the user before continuing.
- A change is not finished until the spec reflects it. Do not report work as done otherwise.
- A new package needs a new file in its module folder and a new row in `.claude/specs/README.md`; a removed package
  loses both.
- Changes that touch several packages update every affected spec.
- Specs describe what the package must do (contract, inputs/outputs, invariants, tests), not line-by-line code.

## IRON RULES: behavioral guidelines

The agent must always follow these rules. They reduce common LLM coding mistakes and apply together with the
project-specific instructions in this file.

**Tradeoff:** These guidelines bias toward caution over speed. For trivial tasks, use judgment.

### 1. Think Before Coding

**Don't assume. Don't hide confusion. Surface tradeoffs.**

Before implementing:
- State your assumptions explicitly. If uncertain, ask.
- If multiple interpretations exist, present them - don't pick silently.
- If a simpler approach exists, say so. Push back when warranted.
- If something is unclear, stop. Name what's confusing. Ask.

### 2. Simplicity First

**Minimum code that solves the problem. Nothing speculative.**

- No features beyond what was asked.
- No abstractions for single-use code.
- No "flexibility" or "configurability" that wasn't requested.
- No error handling for impossible scenarios.
- If you write 200 lines and it could be 50, rewrite it.

Ask yourself: "Would a senior engineer say this is overcomplicated?" If yes, simplify.

### 3. Surgical Changes

**Touch only what you must. Clean up only your own mess.**

When editing existing code:
- Don't "improve" adjacent code, comments, or formatting.
- Don't refactor things that aren't broken.
- Match existing style, even if you'd do it differently.
- If you notice unrelated dead code, mention it - don't delete it.

When your changes create orphans:
- Remove imports/variables/functions that YOUR changes made unused.
- Don't remove pre-existing dead code unless asked.

The test: Every changed line should trace directly to the user's request.

### 4. Goal-Driven Execution

**Define success criteria. Loop until verified.**

Transform tasks into verifiable goals:
- "Add validation" → "Write tests for invalid inputs, then make them pass"
- "Fix the bug" → "Write a test that reproduces it, then make it pass"
- "Refactor X" → "Ensure tests pass before and after"

For multi-step tasks, state a brief plan:
```
1. [Step] → verify: [check]
2. [Step] → verify: [check]
3. [Step] → verify: [check]
```

Strong success criteria let you loop independently. Weak criteria ("make it work") require constant clarification.

## File header
Every source file that can carry a comment starts with this notice (in English; after the shebang in shell scripts, before
`package` in Java, as the first comment in CSS/JS/HTML/XML):

    Copyright (c) Software Engineering Research Group (GIIS), University of Oviedo.
    All intellectual property rights on this file belong to GIIS.

Add it to every new Java, shell template, CSS, JS, HTML and `pom.xml` file. Not for third-party files (e.g.
`echarts.min.js`, the SVG logos), data (JSON, CSV, env, properties) or `.github/workflows`. Generated scripts under
`expected_out/` follow their templates, so regenerate them when a template changes.

## Working notes
- Build and test: `mvn test` from the root (`-pl retorch-orchestration,retorch-profiling -am` for the two modules).
- Tests compare generated scripts and Jenkinsfiles with files under `retorch-orchestration/src/test/resources/expected_out/`
  (default mode) and `.../expected_out/profiling/` (profiling mode). Changing a template means updating both.
- Java 8 only: no `var`, `List.of`, records.
- Do not modify `.github/workflows` unless asked.
