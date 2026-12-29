# R2: Java event classes from AsyncAPI without Node

**Question.** How do we generate Java event classes from an AsyncAPI document inside Gradle, without Node?

## Answer

On the JVM, only one route is mature: **generate the classes from the JSON Schema of each event payload**. The AsyncAPI document (version 3.0) describes the events and references each payload schema with `$ref`. The jsonschema2pojo Gradle plugin **1.3.3** (2026-02-08, `annotationStyle = jackson3`) generates the classes from those schema files.

The catch: jsonschema2pojo makes mutable classes, not records (request open since 2022).

Generators that read the AsyncAPI document itself exist on the JVM, but each has a cost:
- ZenWave SDK 2.10.0 handles AsyncAPI 2 and 3 and wraps jsonschema2pojo. It has no Gradle plugin, so it runs through JBang or a `JavaExec` task.
- The evryfs generator makes records, but it is a 0.3.4 beta with five stars.

The official AsyncAPI Java templates need Node, and the Spring template is archived.

## Options compared

| Tool | JVM, no Node | AsyncAPI | Output | State |
|---|---|---|---|---|
| jsonschema2pojo Gradle plugin | Yes | Reads JSON Schema only | Classes with Jackson annotations, no records | 1.3.3, 2026-02-08, widely used |
| ZenWave SDK (`asyncapi-jsonschema2pojo`) | Yes, via JBang or JavaExec | 2 and 3 | Same classes as jsonschema2pojo, chosen by message name | 2.10.0, 2026-12-01, one main author |
| evryfs asyncapi-generator | Yes, Gradle plugin | 3.0 only | Classes or records | 0.3.4-BETA, 2026-08-25 |
| yojo | Yes | 2.0, 2.6, 3.0 | Lombok classes | 1.6.5, 2026-11-08, small |
| AsyncAPI Generator templates, Modelina | No (Node) | — | — | Spring template archived |
| Springwolf | Code to contract (the other direction) | 3.0 | Documentation | 3.0.0, 2026-11-27 |

Jackson 3 still uses the Jackson 2 annotation package, so annotation-only generated classes work with Jackson 3.

## Sources

- jsonschema2pojo 1.3.0 (JDK 17, Jackson 3 annotations): https://github.com/joelittlejohn/jsonschema2pojo/releases/tag/jsonschema2pojo-1.3.0; records request: https://github.com/joelittlejohn/jsonschema2pojo/issues/1405
- Jackson 3 migration (annotations unchanged): https://github.com/FasterXML/jackson/blob/main/jackson3/MIGRATING_TO_JACKSON_3.md
- ZenWave: https://github.com/ZenWave360/zenwave-sdk/blob/main/plugins/asyncapi-jsonschema2pojo/README.md
- evryfs: https://evryfs.github.io/asyncapi-generator/reference/supported-capabilities/
- AsyncAPI Java template (Node): https://github.com/asyncapi/java-template
- Springwolf 3.0.0: https://github.com/springwolf/springwolf-core/releases/tag/v3.0.0

## Open: only a try can tell

- Whether jsonschema2pojo 1.3.3 runs on Gradle 9.9.3 with the configuration cache.
- Whether mutable generated classes are acceptable as event types, or whether records are worth a beta tool.

## Choices

Mutable classes: each event payload is a JSON Schema file, and jsonschema2pojo generates the classes. The recommendation above yields **mutable classes, not records**; the mature, widely used generator was preferred over a beta tool that makes records.
