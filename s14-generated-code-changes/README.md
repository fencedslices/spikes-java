# s14: The generator makes event classes nobody can change

Run on 2026-12-18.

## Question

Spike [S4](../s4-event-classes/) generates event classes with jsonschema2pojo and then changes the written Java files with a regular expression: a constructor copies every list it is given (`List.copyOf`, a missing list becomes `List.of()`), and the constructor without parameters becomes private. Can the generator make both changes itself, through its own extension point, so that no step has to change the written text afterwards?

A Java parser or OpenRewrite on the written files would only be worth comparing if the generator could not make one of the two changes. It can make both, so neither was tried.

## Research it comes from

Issue #42 of this repository, 2026-12-18, which compares ways to make these two changes.

## Result

**Works.** A `RuleFactory` of its own, named in the plugin's `customRuleFactory` setting, makes both changes while the generator builds its code model. It needs one workaround: the plugin does not treat the rule as an input of its task, so the build file declares it, or a changed rule leaves the old classes in place.

## Layout

| Folder | Holds |
|---|---|
| `schemas/` | `order-placed.json` and `order-cancelled.json` from S4, and `order-packed.json` for the cases S4 does not have |
| `tests/` | `ImmutableEventsTest`, the one test class both subprojects run |
| `build-logic/` | an included build with `ImmutableEventsRuleFactory`, the generator rule |
| `generator-rule/` | generates the classes with the rule |
| `regex/` | generates the classes and changes them with S4's regular expression, for comparison |
| `manual/reformat.init.gradle.kts` | an init script for the manual try with other line breaks |

The root build file applies S4's generator settings and the shared tests to both subprojects. Only the change differs.

### The rule

`ImmutableEventsRuleFactory` extends the generator's `RuleFactory` and overrides `getConstructorRule()`. It runs the generator's own constructor rule, then, on each constructor it wrote:

- without parameters: makes it private (`JMods.setPrivate()`);
- with parameters: inserts, right after `super()`, `lines = ((lines == null)?List.of():List.copyOf(lines));` for each parameter whose type is `java.util.List`, so the field assignments that follow take the copy.

It wraps the generator's rule instead of extending `ConstructorRule`, because that class's constructor is package-private.

**Where it lives.** The plugin creates the rule factory from a class. The build file passes it as a class, `setCustomRuleFactory(ImmutableEventsRuleFactory::class.java)`, so the class only needs to be on that build file's class path: `buildscript { dependencies { classpath("example.build:build-logic") } }`, with `includeBuild("build-logic")` in the settings. Given as a class name in a string instead, the plugin looks it up with its own class loader, which does not see a class on a subproject's class path (reading, `JsonSchemaExtension.setCustomRuleFactory(String)`). `build-logic` has jsonschema2pojo only as `compileOnly`, so the plugin's own copy is the one that runs.

## Versions tried, and why

| What | Version | Why |
|---|---|---|
| Gradle | 9.9.3 | The shared wrapper of this repository |
| Java toolchain | 25 | The repository's JDK |
| jsonschema2pojo (plugin and core) | 1.3.3 | S4's version; latest release on Maven Central on 2026-12-18 |
| Spring Boot BOM | 4.2.1 | Latest release on Maven Central on 2026-12-18; manages Jackson 3, JUnit and AssertJ |
| jMolecules | 2.1.0 | Latest release on Maven Central on 2026-12-18; the schemas name its marker interfaces |

## Results

Run with: `./gradlew --project-dir s14-generated-code-changes check`

| | Generator rule | Regex (S4, for comparison) |
|---|---|---|
| List with generics and annotations, `List<@Valid Line>` | correct: `anEventKeepsItsOwnCopyOfEachList`, `aMissingListIsEmptyAndNobodyCanChangeIt` | correct: same tests |
| Class without lists (`OrderPlaced`, `CancelledBy`) | correct: `onlyTheConstructorForAllValuesSetsThem` | correct: same test |
| Three lists in one class; `skus` is part of `skusBackordered` | correct: the tests above, on `OrderPacked` | correct: same tests |
| Nested object; list of nested objects that have a list as their first property (`Box.skus`) | correct: the tests above, on `CancelledBy`, `Line`, `Box` | correct: same tests |
| List inside a list | outer list copied; inner lists stay the caller's: `aListInsideAListIsNotCopied` | the same |
| Two constructors in one class (without parameters, and for all values) | each changed as it should: `onlyTheConstructorForAllValuesSetsThem` | the same |
| Jackson 3 reads an event back; its lists cannot be changed | correct: `jacksonReadsAnEventBackWithoutSetters`, `nobodyCanChangeAListOfAnEventReadBack` | correct: same tests |
| Other line breaks in the generated text | not affected: it changes the code model, before any text exists; the manual try below stays green | **breaks silently**: changes nothing, 13 of 15 tests fail (manual try below) |
| Red when a change is undone, or the copies are moved one statement down | yes, each (manual try below) | not repeated here |
| Own lines, without comments and blank lines | 28 in the rule (7 of them imports), 10 in `generator-rule/build.gradle.kts`, 13 for `build-logic`'s build and settings, 1 `includeBuild` | 11 |
| Pulls in | an included build; no library beyond the generator | nothing |
| Time of the generate task, with the change (3 runs, `--profile`) | 0.20 to 0.28 s | 0.21 to 0.28 s |
| Configuration cache | reused (seen 2026-12-18: "Configuration cache entry reused.") | reused |
| Build cache | the plugin's task is not cacheable and runs again after `clean`; `compileJava` and `test` come from the cache | the same |

### Manual tries, 2026-12-18

**Each change undone.** With a backup of `ImmutableEventsRuleFactory.java`, restored after each run:

- `constructor.mods().setPrivate()` removed: `onlyTheConstructorForAllValuesSetsThem` fails for all 6 classes, "15 tests completed, 6 failed".
- The list filter set to `param -> false`: `anEventKeepsItsOwnCopyOfEachList` and `aMissingListIsEmptyAndNobodyCanChangeIt` fail for all 3 classes with lists, and `nobodyCanChangeAListOfAnEventReadBack` fails, "15 tests completed, 7 failed".

- `pos(1)` changed to `pos(2)`, which puts the copies after the first field assignment, where `pos(1)` would put them if the generator wrote no `super()`: `anEventKeepsItsOwnCopyOfEachList`, `aMissingListIsEmptyAndNobodyCanChangeIt` and `nobodyCanChangeAListOfAnEventReadBack` fail for `Box`, "15 tests completed, 3 failed".

The first try of the first change, before `generator-rule/build.gradle.kts` declared the rule as an input, stayed green: `generateJsonSchema2Pojo UP-TO-DATE`, `test UP-TO-DATE`. The plugin's task inputs are its settings as text, which name the rule class but not its code (reading, `GenerateJsonSchemaJavaTask`). Declaring the build file's class path as an input fixed it; the runs above are with that line.

**Other line breaks.** `./gradlew --project-dir s14-generated-code-changes --init-script manual/reformat.init.gradle.kts --continue :regex:test :generator-rule:test` puts a line break after `=` in each assignment and the brace of the constructor without parameters on its own line, before the regex runs. The regex then matches nothing, and the file stays as generated:

```
    public OrderCancelled()
    {
    }
    ...
        this.lines =
            lines;
```

`:regex:test`: "15 tests completed, 13 failed". `:generator-rule:test` passes.

## On a generator upgrade (reading)

The rule uses only public parts of jsonschema2pojo 1.3.3: `RuleFactory`'s public constructor, `getConstructorRule()`, the `Rule` interface, and the code model's `JMods.setPrivate()`, `JBlock.pos(int)` and `JBlock.assign`. It does not extend `ConstructorRule` or touch package-private code. It assumes two things about what the generator writes: a constructor with parameters starts with exactly one statement, `super()`, before the field assignments, and a list parameter is assigned to its field. The copies go in at position 1 of the constructor body. If the generator wrote one statement fewer or more there, the copy of `Box`'s first property, the list `skus`, would come after `this.skus = skus`, and three tests fail for `Box` (manual try below). The guard is that one schema with a list as its first property; a change that moves the copies only after a field that is not a list stays unnoticed.

## Not proven

- `includeRequiredPropertiesConstructor` and `includeCopyConstructor`, which add more constructors, are off in S4's settings and were not tried. By reading, the rule would copy lists in a required-values constructor too, but not in a copy constructor, whose parameter is the class itself.
- A class without any properties gets no constructor from the generator, so Java's implicit public one remains. No schema here has one.
- Maps (`additionalProperties` or `existingJavaType`), sets (`uniqueItems`) and inheritance (`extends`) were not tried.
- The rule as a class in a build script or in `buildSrc`, instead of an included build.
- The time difference between the two: both runs are within the noise of a 0.2 s task on a loaded machine.

## Recommendation

Use the generator rule. It is the generator's own extension point, works on the code model instead of the text, so a change in the generator's formatting cannot break it, and it costs about 50 lines including the included build. Declare the rule as an input of the generate task, or a changed rule is not picked up.
