# sagacourt

Recover the next compensation command from a saga history.

Replay a saga journal into an ordered stack of completed steps. A failure freezes forward progress and exposes one compensation at a time. Deduplicated event IDs and deterministic command keys let a dispatcher retry the pending action across restarts.

## Run the checks

Use JDK 21 and Maven 3.9. From the repository root run the same checks as CI.

```sh
bash verify.sh
```

## HTTP example

Start the local service with `mvn spring-boot:run`. In a second terminal run the following command.

```sh
curl -H "Content-Type: application/json" --data-binary @example.json http://localhost:8080/evaluate
```

The sample returns `status` equal to `"UNDOING"`.

## Executable example

[Source](src/main/java/dev/ranaut/Engine.java) · [Full test suite](src/test/java/dev/ranaut/EngineTest.java) · [Design decision](docs/design.md)

Replay a partial workflow and verify the exact command that remains after compensation. Exercise both valid and malformed HTTP requests. The following example is the full contents of `src/test/java/dev/ranaut/EngineTest.java`.

```java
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
}
```

## Limits

An offline replay and compensation planner. Persist journal records and dispatch commands with idempotent handlers in the calling system. Each POST supplies a complete saga history.

## Further work

Map compensation paths. See [contribution notes](CONTRIBUTING.md) and [license](LICENSE).
