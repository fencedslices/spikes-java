# R1: Spring server interfaces and models from OpenAPI

**Question.** How do we generate Spring Boot 4 server interfaces and models from each slice's OpenAPI file with Gradle?

## Answer

Use the `org.openapi.generator` Gradle plugin **7.28.0** (2026-11-26) with `generatorName = "spring"` and `library = "spring-boot"`, one generation task per slice. Settings: `interfaceOnly=true`, `useSpringBoot4=true` (also turns on Jakarta EE), `useJackson3=true`, `useTags=true`, `skipDefaultInterface=true`, `hideGenerationTimestamp=true`, `openApiNullable=false`. A hand-written `@RestController` implements the generated interface, and the compiler forces every operation to be implemented. Generated code goes to `build/generated/openapi` and is not committed.

The plugin must come from the Gradle Plugin Portal. The copy on Maven Central stops at 7.14.0.

## Options compared

| Setting | Choice | Why |
|---|---|---|
| `useSpringBoot4` | `true` | Targets Boot 4; also sets `useJakartaEe`. `useSpringBoot3` is still the default, so set this explicitly. |
| `useJackson3` | `true` | Allowed only with `useSpringBoot4`. Spring support since 7.20.0. |
| `interfaceOnly` vs delegate pattern | `interfaceOnly` | The delegate pattern generates controller classes; ours are hand-written. |
| `skipDefaultInterface` | `true` | Without it, unimplemented operations silently answer 501. |
| `useRecords` | Try, don't rely on it | New in 7.27.0 (2026-11-02). Falls back to classes for oneOf/anyOf, inheritance, `byte[]` and more, and logs why. |
| `openApiNullable` | `false` | Avoids `JsonNullable` and an extra dependency. |
| Commit generated code | No | Output changes with every generator upgrade; the plugin supports the build cache and configuration cache. |

Per slice: `inputSpec` = the slice's `src/main/openapi/api.yaml`, `apiPackage`/`modelPackage` under the slice's base package (so Spring Modulith counts them as part of the slice), `cleanupOutput=true`, and the output added to `sourceSets.main`.

## Sources

- Spring generator options: https://github.com/OpenAPITools/openapi-generator/blob/master/docs/generators/spring.md (master, 2026-11)
- Records: https://github.com/OpenAPITools/openapi-generator/releases/tag/v7.27.0 (2026-11-02)
- Jackson 3: https://github.com/OpenAPITools/openapi-generator/releases/tag/v7.20.0 (2026-02-16) and v7.22.0 (2026-04-28)
- Gradle plugin, configuration cache and `cleanupOutput`: https://github.com/OpenAPITools/openapi-generator/blob/master/modules/openapi-generator-gradle-plugin/README.adoc
- Plugin versions: Gradle Plugin Portal `org.openapi.generator` (7.28.0) and Maven Central `org.openapitools:openapi-generator-gradle-plugin` (7.14.0)
- Issues to watch: OpenAPITools/openapi-generator#25789 (oneOf and `@NotNull`), OpenAPITools/openapi-generator#25249 (optional request body warning)

## Open: only a try can tell

- Whether the plugin runs cleanly on Gradle 9.9.3 with the configuration cache.
- Whether the generated interfaces compile with Spring Framework 7, Jackson 3 and Bean Validation on Java 25.
- Which of our models become records with `useRecords`.
