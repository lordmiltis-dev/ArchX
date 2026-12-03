// Creates a sample FaderMoved message and writes it for the C++ test reader.
import archx.guilink.proto.FixtureView
import archx.guilink.proto.GuiToMaster
import archx.guilink.proto.MasterToGui
import archx.guilink.proto.ShowView
import archx.master.guilink.GuiLinkHandler
import archx.master.guilink.GuiLinkServer
import dev.archx.schema.FaderMoved
import dev.archx.schema.faderMoved
import java.io.File
import java.util.concurrent.CopyOnWriteArrayList

private val testView: MasterToGui = MasterToGui.newBuilder().setShowView(
    ShowView.newBuilder().addFixtures(FixtureView.newBuilder().setPatchId(1).setName("Par").setUniverse(1).setAddress(1)),
).build()

fun main() {
    // Create a sample message with the generated Kotlin DSL.
    val msg = faderMoved {
        faderId = 3
        value = 0.75f
        touched = true
    }

    // Serialize the message and print its bytes.
    val bytes = msg.toByteArray()
    println("Bytes: " + bytes.joinToString(" ") { "%02x".format(it) })

    // Write a fixture that the C++ test reader can load.
    val out = File("../schema/testdata/fader_moved.bin")
    out.parentFile.mkdirs()
    out.writeBytes(bytes)

    // Read the serialized bytes back for verification.
    val back = FaderMoved.parseFrom(bytes)
    print(back)

    GuiLinkServer(FakeHandler()).start()
}

private class FakeHandler : GuiLinkHandler {
    val commands = CopyOnWriteArrayList<GuiToMaster>()
    @Volatile var throwOnNextCommand = false
    override fun initialView(): MasterToGui = testView
    override fun onCommand(command: GuiToMaster) {
        if (throwOnNextCommand) {
            throwOnNextCommand = false
            throw IllegalStateException("Handler-Fehler (Absicht)")
        }
        commands += command
    }
}
