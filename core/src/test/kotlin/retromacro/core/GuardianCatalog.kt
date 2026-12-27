package retromacro.core

import java.io.File

fun main(args: Array<String>) {
    File(args.single()).bufferedWriter().use { out ->
        out.appendLine("guardian\tid\ttitle\trelative\tframes\tsteps")
        for (hero in Guardian.entries) for (move in GuardianMoves.actions(hero)) {
            val frames = move.steps.sumOf { it.delay + it.duration }
            val steps = move.steps.joinToString(";") { step ->
                "${step.delay},${step.duration}," + step.inputs.joinToString("+") { it.token }
            }
            out.appendLine(listOf(hero.name, move.id, move.title, move.relativeToFacing, frames, steps).joinToString("\t"))
        }
    }
}
