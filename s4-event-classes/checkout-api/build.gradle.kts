plugins {
    alias(libs.plugins.jsonschema2pojo)
}

// One JSON Schema file per payload; contract/events.yaml (AsyncAPI 3.0) references them.
jsonSchema2Pojo {
    setSource(files("contract/schemas"))
    targetPackage = "example.shop.checkout"
    setAnnotationStyle("jackson3")
    // @NotNull on required fields, so a validator can report missing ones.
    includeJsr303Annotations = true
    useJakartaValidation = true
    // The default for "format": "date-time" is java.util.Date.
    dateTimeType = "java.time.Instant"
    // No setters: one constructor takes all values. Jackson finds it through @ConstructorProperties.
    includeSetters = false
    includeConstructors = true
    includeAllPropertiesConstructor = true
    setIncludeConstructorPropertiesAnnotation(true)
}

// Two changes to the generated code: a constructor copies the list it is given, so that nobody can change it later,
// and the constructor without parameters, which makes an event without values, is private.
tasks.generateJsonSchema2Pojo {
    doLast {
        outputs.files.asFileTree.forEach { file ->
            val source = file.readText()
            val lists = Regex("private List<.+> (\\w+) =").findAll(source).map { it.groupValues[1] }
            file.writeText(lists.fold(source) { text, list ->
                text.replace("this.$list = $list;", "this.$list = ($list == null) ? List.of() : List.copyOf($list);")
            }.replace("public ${file.nameWithoutExtension}() {", "private ${file.nameWithoutExtension}() {"))
        }
    }
}

// AsyncApiDocumentTest reads contract/events.yaml; rerun it when the contract changes.
tasks.test { inputs.dir("contract") }

dependencies {
    // The schemas name these marker interfaces in "javaInterfaces".
    api(libs.jmolecules.events)
    api(libs.jmolecules.ddd)
    // Jackson 3 keeps its annotations in com.fasterxml.jackson.annotation.
    api("com.fasterxml.jackson.core:jackson-annotations")
    api("jakarta.validation:jakarta.validation-api")

    testImplementation("tools.jackson.core:jackson-databind")
    testImplementation("tools.jackson.dataformat:jackson-dataformat-yaml")
    testImplementation("org.springframework.boot:spring-boot-starter-validation")
    testImplementation(libs.json.schema.validator)
    testImplementation(libs.asyncapi.specs)
    testImplementation("org.webjars:webjars-locator-lite")
}
