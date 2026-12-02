package SingleIssue
import chisel3._
import chisel3.util._
import Core.Constants._
import Core.Instructions._
import scala.collection.mutable

class Core extends Module{
  val io = IO(new Bundle{
    val imem = Flipped(new IMemPortIO())
    val dmem = Flipped(new DMemPortIO())
    val debug = Output(new Bundle {
      val x5 = UInt(WORD_LEN.W)
      val x6 = UInt(WORD_LEN.W)
      val x7 = UInt(WORD_LEN.W)
      val x10 = UInt(WORD_LEN.W)
    })
  })

  /* 基础设施 */
  val pc_reg = RegInit(START_ADDR)   // 程序起始地址，此处设置为0

  /* 取指 */
  pc_reg := pc_reg + 8.U(WORD_LEN.W)   // 一次取出相邻的两个指令，地址增8
  io.imem.addr := pc_reg >> 2          // imem内部是以4字节的字编址的
  val inst = io.imem.inst              // 读取第一条指令（和单发射相同）
  val inst2 = io.imem.inst_2           // 读取并行执行的下一条指令

  /* 调试打印 */
  printf(p"pc_reg: 0x${Hexadecimal(pc_reg)}\n")
  printf(p"inst: 0x${Hexadecimal(inst)}\n")
  printf(p"inst2: 0x${Hexadecimal(inst2)}\n")
  printf("-----------\n")

  /* 译码 */
  val regfile = RegInit(VecInit(Seq.fill(32)(0.U(WORD_LEN.W))))   // 寄存器文件

  /* 译码器1 */
  val rs1_addr = inst(19, 15)
  val rs2_addr = inst(24, 20)
  val wb_addr = inst(11, 7)

  val rs1_data = Mux((rs1_addr =/= 0.U(WORD_LEN.W)),   // R0读出为0
    regfile(rs1_addr), 0.U(WORD_LEN.W))
  val rs2_data = Mux((rs2_addr =/= 0.U(WORD_LEN.W)),   // R0读出为0
    regfile(rs2_addr), 0.U(WORD_LEN.W))

  val imm_i = inst(31, 20)
  val imm_i_sext = Cat(Fill(20, imm_i(11)), imm_i)
  val imm_s = Cat(inst(31,25), inst(11,7))
  val imm_s_sext = Cat(Fill(20, imm_s(11)), imm_s)

  /* B型立即数（分支偏移）：仅第一发射槽支持BEQ，第二槽不译码分支立即数 */
  // imm[12]=inst(31), imm[11]=inst(7), imm[10:5]=inst(30,25), imm[4:1]=inst(11,8), imm[0]=0
  val imm_b_sext = Cat(
    Fill(19, inst(31)), inst(31), inst(7), inst(30, 25), inst(11, 8), 0.U(1.W)
  )

  /* 分支判断：BEQ仅允许出现在第一发射槽 */
  val is_beq = (inst === BEQ)
  val branch_taken = is_beq && (rs1_data === rs2_data)   // 相等则分支成立
  val branch_target = pc_reg + imm_b_sext                 // 分支目标地址 = 当前PC + 符号扩展偏移

  // 分支成立时覆盖默认的顺序PC；不成立则维持 pc_reg+8 的双发射顺序取指
  when(branch_taken) {
    pc_reg := branch_target
  }

  printf(p"is_beq: ${is_beq}, branch_taken: ${branch_taken}, branch_target: 0x${Hexadecimal(branch_target)}\n")

  /* 译码器2：从指令2中译码出对应字段 */
  val rs1_addr_2 = inst2(19, 15)   // 从指令2中译码出的寄存器编号
  val rs2_addr_2 = inst2(24, 20)   // 从指令2中译码出的寄存器编号
  val wb_addr_2 = inst2(11, 7)     // 从指令2中译码出的写回寄存器编号

  val rs1_data_2 = Mux((rs1_addr_2 =/= 0.U(WORD_LEN.W)),
    regfile(rs1_addr_2), 0.U(WORD_LEN.W))   // 读出寄存器数据
  val rs2_data_2 = Mux((rs2_addr_2 =/= 0.U(WORD_LEN.W)),
    regfile(rs2_addr_2), 0.U(WORD_LEN.W))   // 读出寄存器数据

  val imm_i_2 = inst2(31, 20)                               // 从指令2提取立即数
  val imm_i_sext_2 = Cat(Fill(20, imm_i_2(11)), imm_i_2)
  val imm_s_2 = Cat(inst2(31,25), inst2(11,7))
  val imm_s_sext_2 = Cat(Fill(20, imm_s_2(11)), imm_s_2)

  /* 调试信息 */
  printf(p"rs1_addr: ${rs1_addr}\n")
  printf(p"rs1_data: 0x${Hexadecimal(rs1_data)}\n")
  printf(p"rs2_addr: ${rs2_addr}\n")
  printf(p"rs2_data: 0x${Hexadecimal(rs2_data)}\n")
  printf(p"rs1_addr_2: ${rs1_addr_2}\n")
  printf(p"rs1_data_2: 0x${Hexadecimal(rs1_data_2)}\n")
  printf(p"rs2_addr_2: ${rs2_addr_2}\n")
  printf(p"rs2_data_2: 0x${Hexadecimal(rs2_data_2)}\n")

  /*================ EX阶段 ==================*/
  // 第一个数据通路的ALU
  val alu_out = MuxCase(
    0.U(WORD_LEN.W),
    Seq(
      (inst === LW) -> (rs1_data + imm_i_sext),
      (inst === SW) -> (rs1_data + imm_s_sext),
      (inst === ADD) -> (rs1_data + rs2_data),
      (inst === ADDI) -> (rs1_data + imm_i_sext),
      (inst === SUB) -> (rs1_data - rs2_data),
      (inst === AND) -> (rs1_data & rs2_data),
      (inst === OR) -> (rs1_data | rs2_data),
      (inst === XOR) -> (rs1_data ^ rs2_data),
      (inst === ANDI) -> (rs1_data & imm_i_sext),
      (inst === ORI) -> (rs1_data | imm_i_sext),
      (inst === XORI) -> (rs1_data ^ imm_i_sext)
    )
  )

  // 第二个数据通路的ALU
  val alu_out_2 = MuxCase(
    0.U(WORD_LEN.W),
    Seq(
      (inst2 === LW) -> (rs1_data_2 + imm_i_sext_2),
      (inst2 === SW) -> (rs1_data_2 + imm_s_sext_2),
      (inst2 === ADD) -> (rs1_data_2 + rs2_data_2),
      (inst2 === ADDI) -> (rs1_data_2 + imm_i_sext_2),
      (inst2 === SUB) -> (rs1_data_2 - rs2_data_2),
      (inst2 === AND) -> (rs1_data_2 & rs2_data_2),
      (inst2 === OR) -> (rs1_data_2 | rs2_data_2),
      (inst2 === XOR) -> (rs1_data_2 ^ rs2_data_2),
      (inst2 === ANDI) -> (rs1_data_2 & imm_i_sext_2),
      (inst2 === ORI) -> (rs1_data_2 | imm_i_sext_2),
      (inst2 === XORI) -> (rs1_data_2 ^ imm_i_sext_2)
    )
  )

  /*================ MEM阶段 =================*/
  // 第一数据通路访存
  io.dmem.addr := alu_out >> 2   // 指令用的字节地址，内存用的字地址
  io.dmem.write_enable := (inst === SW)
  io.dmem.write_data := rs2_data

  // 第二数据通路访存
  io.dmem.addr_2 := alu_out_2 >> 2          // 把访存地址传输给扩展的内存接口
  io.dmem.write_enable_2 := (inst2 === SW) && !branch_taken  // 分支成立时，第二槽处于被冲刷的错误路径，禁止写内存
  io.dmem.write_data_2 := rs2_data_2        // 把写数据传输给扩展的内存接口

  /*================ WB阶段 ==================*/
  // 第一数据通路写回
  val wb_data = Mux(inst === LW, io.dmem.read_data, alu_out)

  val wb_valid = (
    inst === LW || inst === ADD || inst === ADDI || inst === SUB
      || inst === AND || inst === OR || inst === XOR || inst === ANDI
      || inst === ORI || inst === XORI
  )

  // 第二数据通路写回
  val wb_data_2 = MuxCase(
    alu_out_2,                              // 使用第二个ALU输出的结果
    Seq(
      (inst2 === LW) -> io.dmem.read_data_2  // 从扩展的内存接口接收写回数据
    )
  )

  val wb_valid_2 = (
    inst2 === LW || inst2 === ADD || inst2 === ADDI || inst2 === SUB
      || inst2 === AND || inst2 === OR || inst2 === XOR || inst2 === ANDI
      || inst2 === ORI || inst2 === XORI
  ) && !branch_taken   // 分支成立时第二槽被冲刷（它取自错误路径pc+4），不允许写回

  // 若两路写回地址相同（WAW冒险），按程序顺序以第二条指令的结果为准，
  // 第一支路在此情况下放弃写回
  val waw_conflict = wb_valid && wb_valid_2 && (wb_addr === wb_addr_2)

  when(wb_valid && !waw_conflict) {
    regfile(wb_addr) := wb_data
  }

  when(wb_valid_2) {
    regfile(wb_addr_2) := wb_data_2   // 寄存器相同时，第二条指令的写回结果生效
  }

  /*========调试打印===========*/
  printf(p"wb_addr, 0x${Hexadecimal(wb_addr)}\n")
  printf(p"alu_out: 0x${Hexadecimal(alu_out)}\n")
  printf(p"wb_data: 0x${Hexadecimal(wb_data)}\n")
  printf(p"dmem.addr: 0x${Hexadecimal(io.dmem.addr)}\n")
  printf(p"dmem.wen: 0x${Hexadecimal(io.dmem.write_enable)}\n")
  printf(p"dmem.wdata: 0x${Hexadecimal(io.dmem.write_data)}\n")
  printf(p"wb_addr_2, 0x${Hexadecimal(wb_addr_2)}\n")
  printf(p"alu_out_2: 0x${Hexadecimal(alu_out_2)}\n")
  printf(p"wb_data_2: 0x${Hexadecimal(wb_data_2)}\n")
  printf(p"dmem.addr_2: 0x${Hexadecimal(io.dmem.addr_2)}\n")
  printf(p"dmem.wen_2: 0x${Hexadecimal(io.dmem.write_enable_2)}\n")
  printf(p"dmem.wdata_2: 0x${Hexadecimal(io.dmem.write_data_2)}\n")

  // 仿真观察用：x5(t0)、x6(t1)、x7(t2)、x10(a0) 的寄存器值
  io.debug.x5 := regfile(5)
  io.debug.x6 := regfile(6)
  io.debug.x7 := regfile(7)
  io.debug.x10 := regfile(10)
}
