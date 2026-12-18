import example.generator.ImmutableEventsRuleFactory

buildscript {
    dependencies { classpath("example.build:build-logic") }
}

// The generator builds every class with this rule factory, which makes the constructor without parameters private
// and copies each list a constructor is given.
jsonSchema2Pojo {
    setCustomRuleFactory(ImmutableEventsRuleFactory::class.java)
}

// The plugin does not know the rule is an input: without this, a changed rule leaves the classes as they were.
tasks.named("generateJsonSchema2Pojo") {
    inputs.files(buildscript.configurations.named("classpath")).withNormalizer(ClasspathNormalizer::class.java)
}
