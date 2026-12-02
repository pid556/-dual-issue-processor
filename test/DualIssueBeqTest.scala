package DualIssue

import chisel3._
import chiseltest._
import org.scalatest.flatspec.AnyFlatSpec
import SingleIssue.Top

// 测试BEQ分支成立：x5=x6=5，beq应跳转到 8+12=20（0x14），
// 跳过地址12/16两条addi（它们永远不会被提交到regfile），
// 分支目标处的 addi x10,x0,0x55 正常执行。
// 预期：x7保持为0（从未被写入），x10最终为0x55。
class DualIssueBeqTakenTest extends AnyFlatSpec with ChiselScalatestTester {
  "DualIssue BEQ taken" should "branch to target, skip the fall-through instructions, and update PC correctly" in {
    test(new Top("src/hex/beq_taken.txt")) { c =>
      c.clock.step(10)
      c.io.debug.x7.expect(0.U)      // 地址12/16的addi被冲刷，x7从未被写入
      c.io.debug.x10.expect(0x55.U) // 分支目标(pc=20)处的addi正常执行
    }
  }
}

// 测试BEQ分支不成立：x5=5, x6=7，beq不跳转，顺序执行，
// 同一取指周期内的第二条指令(addi x7,x0,0xAA)和下一对指令
// (addi x10,x0,0xBB / addi x6,x0,0x55)均正常提交。
// 预期：x7=0xAA，x10=0xBB。
class DualIssueBeqNotTakenTest extends AnyFlatSpec with ChiselScalatestTester {
  "DualIssue BEQ not taken" should "fall through sequentially and commit both slots normally" in {
    test(new Top("src/hex/beq_not_taken.txt")) { c =>
      c.clock.step(10)
      c.io.debug.x7.expect(0xAA.U)
      c.io.debug.x10.expect(0xBB.U)
    }
  }
}
