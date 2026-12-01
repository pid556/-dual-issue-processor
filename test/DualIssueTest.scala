package DualIssue

import chisel3._
import chiseltest._
import org.scalatest.flatspec.AnyFlatSpec
import SingleIssue.Top

class DualIssueTest extends AnyFlatSpec with ChiselScalatestTester {
  "DualIssue" should "pass" in {
    test(new Top("src/hex/dmemory.txt")) { c =>
      c.clock.step(10)
    }
  }
}
