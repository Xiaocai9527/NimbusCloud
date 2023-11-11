package space.xiaocai


fun main() {
    val age = 18
    val name = "xiaokun"

    val a: String = String.format("我叫%s,%d 岁", name, age)
    println(a)
    echo()
}

object Utils {
    @JvmStatic
    fun sayMessage(msg: String) {
        println(msg)
    }
}

fun echo(name: String = "xiaokun") {
    println("$name")
}