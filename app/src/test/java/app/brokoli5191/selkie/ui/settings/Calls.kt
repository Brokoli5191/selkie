package app.brokoli5191.selkie.ui.settings

import java.lang.reflect.Proxy

/** Somebody who writes down what they are told, for example `openArchive` or `choose Stable`. */
inline fun <reified T : Any> writingTo(calls: MutableList<String>): T =
    Proxy.newProxyInstance(T::class.java.classLoader, arrayOf(T::class.java)) { self, method, args
        ->
        when (method.name) {
            "equals" -> self === args[0]
            "hashCode" -> 0
            "toString" -> "writer"
            else -> {
                calls += (listOf(method.name) + args.orEmpty()).joinToString(" ")
                null
            }
        }
    } as T
