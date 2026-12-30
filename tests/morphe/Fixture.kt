package fixtures.morphe

import app.morphe.patcher.extensions.InstructionExtensions.replaceInstruction
import app.morphe.patcher.patch.*
import com.android.tools.smali.dexlib2.iface.instruction.OneRegisterInstruction
import com.android.tools.smali.dexlib2.iface.instruction.ReferenceInstruction
import com.android.tools.smali.dexlib2.iface.reference.StringReference

private fun target(tv: Boolean, code: Int) = Compatibility(
    packageName = "com.amazon.amazonvideo.livingroom", name = "Fixture",
    formFactor = if (tv) FormFactor.TV else FormFactor.MOBILE,
    targets = listOf(AppTarget(version = "0.7-lab", versionCode = code))
)

@Suppress("unused")
val caption = patch(name = "Lab caption", description = "Change a log message in the synthetic player.", default = false) {
    compatibleWith(target(true, 700))
    execute {
        val player = mutableClassDefBy { it.type == "Llab/cadence/Player;" }
        val method = player.methods.single { it.name == "audioState" }
        val instructions = method.implementation!!.instructions
        val index = instructions.indexOfFirst {
            ((it as? ReferenceInstruction)?.reference as? StringReference)?.string == "Silent track started"
        }
        val register = (instructions[index] as OneRegisterInstruction).registerA
        method.replaceInstruction(index, "const-string v$register, \"Raccord fixture marker\"")
    }
}

@Suppress("unused")
val phone = patch(name = "Phone only") {
    compatibleWith(target(false, 700))
    execute { error("Mobile patch must never run") }
}

@Suppress("unused")
val wrongCode = patch(name = "Other version") {
    compatibleWith(target(true, 701))
    execute { error("Mismatched version must never run") }
}
