package cn.zhuatech.conferencedesk;

import static org.junit.jupiter.api.Assertions.*;

import java.util.Map;
import org.junit.jupiter.api.Test;

class RulesTest {
  @Test
  void cents() {
    assertEquals(1203, Book.cents(Map.of("x", "12.03"), "x"));
  }

  @Test
  void fraction() {
    assertThrows(Problem.class, () -> Book.cents(Map.of("x", "12.039"), "x"));
  }

  @Test
  void limit() {
    assertThrows(Problem.class, () -> Book.fields("1；2；3；4；5；6"));
  }

  @Test
  void options() {
    assertThrows(Problem.class, () -> Book.answers(Map.of("f0", "过期"), "方案|甲|乙"));
  }

  @Test
  void multiple() {
    assertThrows(
        Problem.class, () -> Book.contacts(Map.of("person0", "甲", "phone0", "10000000"), 2));
  }

  @Test
  void over() {
    assertThrows(Problem.class, () -> Book.range(Map.of("x", "0"), "x", 1, 20));
  }

  @Test
  void secret() {
    assertThrows(Problem.class, () -> Rules.password("short"));
  }

  @Test
  void image() {
    assertThrows(Problem.class, () -> Pictures.clean("abcd"));
  }
}
