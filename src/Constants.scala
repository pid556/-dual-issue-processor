package Core
import chisel3._

object Constants {
  val WORD_LEN = 32          // 寄存器存储字长
  val START_ADDR = 0.U       // PC起始地址（注意不是标准的0x200）
}
