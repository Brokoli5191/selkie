package app.brokoli5191.selkie.ui.scene

import android.util.Xml
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Matrix
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.PathParser
import java.io.InputStream
import org.xmlpull.v1.XmlPullParser

/**
 * Reads a drawing from an SVG file. Any program can show and change such a file, but only the few
 * things that our drawings consist of are understood here. `docs/DRAWINGS.md` says which.
 */
internal fun readDrawing(file: InputStream): Drawing {
    val parser = Xml.newPullParser()
    parser.setInput(file, null)
    while (parser.next() != XmlPullParser.START_TAG) Unit
    val (_, _, width, height) = parser.text("viewBox").numbers()
    return Drawing(Size(width, height), parser.readNodes(Matrix()))
}

/** Everything inside of the current element. */
private fun XmlPullParser.readNodes(matrix: Matrix): List<Drawing.Node> = buildList {
    while (next() != XmlPullParser.END_TAG) {
        if (eventType != XmlPullParser.START_TAG) continue
        if (name == "g") {
            addAll(readGroup(matrix))
        } else {
            add(readShape(matrix))
            while (next() != XmlPullParser.END_TAG) Unit
        }
    }
}

/** A group that does not move is nothing but its shapes. */
private fun XmlPullParser.readGroup(around: Matrix): List<Drawing.Node> {
    val id = attribute("id")
    val movements = attribute("data-motion")?.split(';')?.map(Movement::of).orEmpty()
    val time = attribute("data-time")?.let(::timeOfDay)
    val reaction = attribute("data-tap")?.let(Reaction::of)
    val nodes = readNodes(around.with(attribute("transform")))
    return if (id == null && movements.isEmpty() && time == null && reaction == null) nodes
    else listOf(Drawing.Part(id, movements, time, reaction, nodes))
}

private fun timeOfDay(name: String): TimeOfDay =
    when (name) {
        "day" -> TimeOfDay.Day
        "night" -> TimeOfDay.Night
        else -> error("Unknown time \"$name\"")
    }

private fun XmlPullParser.readShape(matrix: Matrix): Drawing.Shape {
    val path =
        when (name) {
            "path" -> PathParser().parsePathString(text("d")).toPath()
            "circle" -> oval(number("cx"), number("cy"), number("r"), number("r"))
            "ellipse" -> oval(number("cx"), number("cy"), number("rx"), number("ry"))
            "rect" -> rectangle()
            else -> error("A drawing cannot have <$name>")
        }
    path.transform(matrix)
    val color = text("class")
    val isLine = color.startsWith(LINE)
    val scale = if (isLine) matrix.map(Rect(0f, 0f, 1f, 1f)).maxDimension else 1f
    return Drawing.Shape(
        path = path,
        role = Role.of(color.removePrefix(LINE)),
        stroke =
            if (isLine) {
                Stroke(
                    width = number("stroke-width") * scale,
                    cap = StrokeCap.Round,
                    join = StrokeJoin.Round,
                )
            } else {
                null
            },
    )
}

private fun oval(x: Float, y: Float, radiusX: Float, radiusY: Float) =
    Path().apply { addOval(Rect(x - radiusX, y - radiusY, x + radiusX, y + radiusY)) }

private fun XmlPullParser.rectangle(): Path {
    val left = number("x")
    val top = number("y")
    val corner = attribute("rx")?.toFloat() ?: 0f
    return Path().apply {
        addRoundRect(
            RoundRect(
                left = left,
                top = top,
                right = left + number("width"),
                bottom = top + number("height"),
                cornerRadius = CornerRadius(corner),
            ),
        )
    }
}

private const val LINE = "line-"

private fun XmlPullParser.attribute(name: String): String? = getAttributeValue(null, name)

private fun XmlPullParser.text(name: String): String =
    requireNotNull(attribute(name)) { "<${this.name}> has no \"$name\"" }

private fun XmlPullParser.number(name: String): Float = text(name).toFloat()

private fun String.numbers(): List<Float> = trim().split(Spaces).map(String::toFloat)

private val Spaces = Regex("[\\s,]+")

/** For example "translate(28 99) scale(0.7)". As in SVG, the last one comes first. */
private val Transforms = Regex("(\\w+)\\(([^)]*)\\)")

private fun Matrix.with(transform: String?): Matrix {
    if (transform == null) return this
    val result = Matrix(values.copyOf())
    for ((name, text) in Transforms.findAll(transform).map { it.destructured }) {
        val numbers = text.numbers()
        val x = numbers[0]
        when (name) {
            "translate" -> result.translate(x, numbers.getOrElse(1) { 0f })
            "scale" -> result.scale(x, numbers.getOrElse(1) { x })
            "rotate" -> {
                val centerX = numbers.getOrElse(1) { 0f }
                val centerY = numbers.getOrElse(2) { 0f }
                result.translate(centerX, centerY)
                result.rotateZ(x)
                result.translate(-centerX, -centerY)
            }
            else -> error("Unknown transform \"$name\"")
        }
    }
    return result
}
