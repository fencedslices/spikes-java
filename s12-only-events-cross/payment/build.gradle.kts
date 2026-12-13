dependencies {
    // Only checkout's API module: checkout's implementation is not on payment's compile class path.
    implementation(project(":checkout-api"))
    implementation("org.springframework.modulith:spring-modulith-events-api") // @ApplicationModuleListener
}

// PaymentCompileFenceTest compiles probe classes against payment's own compile class path.
tasks.test {
    val compileClasspath = sourceSets.main.get().compileClasspath
    inputs.files(compileClasspath).withPropertyName("paymentCompileClasspath")
    jvmArgumentProviders.add(CommandLineArgumentProvider { listOf("-Dpayment.compile.classpath=" + compileClasspath.asPath) })
}
