package dev.ranaut;

import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

import java.util.*;
import org.junit.jupiter.api.*;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.web.servlet.MockMvc;

@SpringBootTest
@AutoConfigureMockMvc
class EngineTest {
  @Autowired MockMvc mvc;
  @Autowired Engine engine;

  @Test
  void endpoint() throws Exception {
    mvc.perform(
            post("/evaluate")
                .contentType("application/json")
                .content(
                    "{\"saga\":\"demo\",\"steps\":[\"reserve\",\"ship\"],\"events\":[{\"id\":\"1\",\"kind\":\"DONE\",\"step\":\"reserve\"},{\"id\":\"2\",\"kind\":\"FAILED\",\"step\":\"ship\"}]}"))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.status").value("UNDOING"));
    mvc.perform(post("/evaluate").contentType("application/json").content("[]"))
        .andExpect(status().isBadRequest());
  }

  @Test
  void crashRecovery() {
    var a = new Engine.Event("1", "DONE", "hold");
    var b = new Engine.Event("2", "FAILED", "ship");
    var c = new Engine.Event("3", "UNDONE", "hold");
    var steps = List.of("hold", "ship");
    assertEquals(
        "s:undo:hold", engine.evaluate(new Engine.Request("s", steps, List.of(a, a, b))).command());
    assertEquals(
        "ROLLED_BACK",
        engine.evaluate(new Engine.Request("s", steps, List.of(a, b, c, c))).status());
    assertThrows(
        IllegalArgumentException.class,
        () -> engine.evaluate(new Engine.Request("s", steps, List.of(b))));
  }

  @Test
  void requireReverseOrderAcrossCompensationRetries() {
    var steps = List.of("hold", "charge", "ship");
    var hold = new Engine.Event("1", "DONE", "hold");
    var charge = new Engine.Event("2", "DONE", "charge");
    var fail = new Engine.Event("3", "FAILED", "ship");
    var refund = new Engine.Event("4", "UNDONE", "charge");
    var release = new Engine.Event("5", "UNDONE", "hold");
    var wrong = new Engine.Request("s", steps, List.of(hold, charge, fail, release));
    assertThrows(IllegalArgumentException.class, () -> engine.evaluate(wrong));
    var retry = new Engine.Request("s", steps, List.of(hold, charge, fail, refund, refund));
    assertEquals("s:undo:hold", engine.evaluate(retry).command());
    assertEquals(List.of("hold"), engine.evaluate(retry).remaining());
  }
}
