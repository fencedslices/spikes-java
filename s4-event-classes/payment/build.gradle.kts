dependencies {
    // Only the API module of checkout: the implementation stays behind the compile fence.
    implementation(project(":checkout-api"))
    implementation("org.springframework.modulith:spring-modulith-events-api")
    implementation("org.springframework.boot:spring-boot-starter-jdbc")
}

// CompileFenceTest compiles probe classes against payment's own compile class path.
tasks.named<Test>("test") {
    val compileClasspath = project.the<SourceSetContainer>()["main"].compileClasspath
    inputs.files(compileClasspath)
    jvmArgumentProviders.add(CommandLineArgumentProvider { listOf("-Dpayment.compile.classpath=" + compileClasspath.asPath) })
}
