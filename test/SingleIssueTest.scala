package SingleIssue
import chisel3._
import chiseltest._
import org.scalatest.flatspec.AnyFlatSpec

import scala.collection.mutable

class SingleIssueTest extends AnyFlatSpec with ChiselScalatestTester {

  "SingleIssue" should "pass" in {
    test(new Top("src/hex/memory.txt")) { c =>
      c.clock.step(5)   // 单周期数据通路，5条指令仿真5个周期
    }
  }
}
