// Manual try: run with --init-script manual/reformat.init.gradle.kts.
// Writes the generated files with other line breaks before a subproject's own change runs:
// a break after "=" in each assignment, and the opening brace of a constructor without parameters on its own line.
gradle.beforeProject {
    tasks.matching { it.name == "generateJsonSchema2Pojo" }.configureEach {
        doLast {
            outputs.files.asFileTree.forEach { file ->
                file.writeText(file.readText()
                    .replace(Regex("(this\\.\\w+) = (\\w+);"), "$1 =\n            $2;")
                    .replace("${file.nameWithoutExtension}() {", "${file.nameWithoutExtension}()\n    {"))
            }
        }
    }
}
