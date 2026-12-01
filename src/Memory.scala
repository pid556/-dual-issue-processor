package SingleIssue

import chisel3._
import chisel3.util._
import chisel3.util.experimental.loadMemoryFromFileInline
import Core.Constants._

class IMemPortIO extends Bundle {
  val addr = Input(UInt(32.W))
  val inst = Output(UInt(32.W))
  val inst_2 = Output(UInt(32.W))   // 第二条数据通道/支路的指令
}

class DMemPortIO extends Bundle {
  val addr = Input(UInt(32.W))
  val read_data = Output(UInt(32.W))
  val write_enable = Input(Bool())
  val write_data = Input(UInt(32.W))

  // 服务于第二条数据通路的 DMem 访问接口
  val addr_2 = Input(UInt(32.W))
  val read_data_2 = Output(UInt(32.W))
  val write_enable_2 = Input(Bool())
  val write_data_2 = Input(UInt(32.W))
}

class Memory(memoryFile: String = "") extends Module {
  val io = IO(new Bundle {
    val imem = new IMemPortIO()
    val dmem = new DMemPortIO()
  })

  // TODO 1：声明 16384 个 32 位字的指令内存和数据内存
  val imem = Mem(16384, UInt(32.W))
  val dmem = Mem(16384, UInt(32.W))

  // TODO 2：从 memoryFile 加载指令镜像
  if (memoryFile.trim.nonEmpty) {
    loadMemoryFromFileInline(imem, memoryFile)
  }

  // TODO 3：根据指令地址读取指令
  io.imem.inst := imem(io.imem.addr)
  io.imem.inst_2 := imem(io.imem.addr + 1.U)   // IMem 位宽4字节，地址只需+1，读取相邻的下一条指令

  // TODO 4：根据数据地址读取数据
  io.dmem.read_data := dmem(io.dmem.addr)
  io.dmem.read_data_2 := dmem(io.dmem.addr_2)  // 第二数据通路/支路的读DMem

  // TODO 5：当写使能有效时，将 write_data 写入 dmem 对应地址
  when(io.dmem.write_enable) {
    dmem(io.dmem.addr) := io.dmem.write_data
  }
  // 第二支路的写DMem（如考虑可综合性，不要求两条写存指令同时发生）
  when(io.dmem.write_enable_2) {
    dmem(io.dmem.addr_2) := io.dmem.write_data_2
  }
}
