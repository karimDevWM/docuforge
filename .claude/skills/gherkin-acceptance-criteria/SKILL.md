---
name: gherkin-acceptance-criteria
description: Write testable Gherkin acceptance criteria for a feature or bug ticket. Use when drafting or reviewing a ticket's acceptance criteria, or when a tester needs an executable contract.
---

# Gherkin acceptance criteria

The acceptance criteria are the contract between the ticket writer, the developer and the
tester. They are written **before** any code and are the only definition of "works".

## Shape

```gherkin
Feature: <capability, from the user's point of view>

  Background:
    Given the application is running
    And no conversion job exists for my session

  Scenario: <happy path, named as an outcome>
    Given <precondition in the user's vocabulary>
    When <a single user action>
    Then <an observable result>
    And <a further observable result>

  Scenario Outline: <parameterised edge cases>
    Given I upload "<file>"
    When the conversion completes
    Then the result status is "<status>"

    Examples:
      | file                  | status    |
      | plain-prose.pdf       | SUCCEEDED |
      | password-locked.pdf   | REJECTED  |
      | empty.pdf             | REJECTED  |
```

## The test every criterion must pass

> **Could a tester with no access to the source code decide PASS or FAIL from this sentence alone?**

If no, rewrite it.

| Rejected | Why | Accepted |
|---|---|---|
| `Then the conversion works correctly` | not observable | `Then the downloaded file opens in Word and the first heading is styled "Heading 1"` |
| `Then performance is acceptable` | no threshold | `Then the job reaches SUCCEEDED within 30 seconds for a 10-page document` |
| `Then errors are handled` | no behaviour | `Then the response is 413 with a problem+json body of type "upload-too-large"` |
| `Then the UI looks good` | subjective | `Then the progress region has role="status" and announces each status change` |

## Mandatory coverage

Every ticket's criteria must include:
1. the happy path;
2. at least one **negative** scenario (bad input, too large, wrong type, corrupt);
3. at least one **boundary** scenario (empty, exactly at the limit, one over);
4. for a bug fix, a scenario that **fails on the unfixed code** — this becomes the regression test.

## Rules

1. One user action per `When`. Two actions means two scenarios.
2. No implementation vocabulary in a scenario — no class names, no SQL, no library names. If
   the scenario cannot be expressed without them, it is a unit test, not an acceptance criterion.
3. Name scenarios after the outcome, not the mechanism: `Scenario: Scanned PDF is converted via OCR`.
4. For conversion work, always assert against a **named fixture** in the fidelity corpus so the
   result is reproducible.
