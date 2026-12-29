# R4: Swagger UI serving the committed contract

**Question.** How does Swagger UI on Spring Boot 4 show the hand-written `api.yaml` of each slice, rather than a spec generated from code?

## Answer

Use springdoc-openapi **3.2.1** (2026-11-20), built on Spring Boot 4.2 and Jackson 3. Serve each slice's `api.yaml` as a static resource and list them with `springdoc.swagger-ui.urls[n].url` and `.name`, one entry per slice.

Keep the generated `/v3/api-docs` switched on. In 3.2.1, Swagger UI only loads while it is on; switching it off needs three extra beans. It is also useful: a test can compare it with the committed file to catch a controller that drifted from its contract (see R5).

## Options compared

| Setup | Properties | Effect |
|---|---|---|
| One static file | `springdoc.swagger-ui.url=/open-api.yaml` | Documented in the FAQ; no other setup. |
| One file per slice | `springdoc.swagger-ui.urls[0].url=/contracts/checkout.yaml`, `urls[0].name=checkout`, … | A dropdown per slice. `url` is ignored when `urls` is set. |
| Generated docs off | `springdoc.api-docs.enabled=false` plus three beans from the FAQ | Without the beans, Swagger UI disappears too. |
| Generated docs on, compared with the file | default | Enables a drift test. |

## Sources

- Compatibility matrix and static file setup: https://springdoc.org/faq.html
- Properties: https://springdoc.org/properties.html
- Release 3.2.1: https://github.com/springdoc/springdoc-openapi/releases/tag/v3.2.1 (2026-11-20)
- Source at v3.2.1: `SwaggerConfig` is conditional on `SpringDocConfiguration`, which is conditional on `springdoc.api-docs.enabled`.

## Open: only a try can tell

- Whether `$ref`s between files resolve in the browser. One bundled file per slice avoids the question.
- How close `/v3/api-docs` comes to the hand-written file; a drift test should only fail on breaking differences.

**To confirm by trying:** the claim that switching off `/v3/api-docs` needs three extra beans comes from the springdoc FAQ and the 3.2.1 source. It has not been tried.
