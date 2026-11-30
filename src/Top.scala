package SingleIssue

import chisel3._

class Top(memoryFile: String = "") extends Module {
  val core = Module(new Core())
  val memory = Module(new Memory(memoryFile))

  core.io.imem <> memory.io.imem
  core.io.dmem <> memory.io.dmem
}

object Top extends App {
  println(emitVerilog(new Top, args))
}
