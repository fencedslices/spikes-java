// Two changes to the generated code: a constructor copies the list it is given, so that nobody can change it later,
// and the constructor without parameters, which makes an event without values, is private.
tasks.named("generateJsonSchema2Pojo") {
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
