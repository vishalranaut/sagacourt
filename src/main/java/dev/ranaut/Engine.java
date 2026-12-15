package dev.ranaut;

import java.util.*;
import org.springframework.boot.*;
import org.springframework.boot.autoconfigure.*;
import org.springframework.http.*;
import org.springframework.web.bind.annotation.*;

@SpringBootApplication
@RestController
public class Engine {
  public static void main(String[] args) {
    SpringApplication.run(Engine.class, args);
  }

  @ExceptionHandler({IllegalArgumentException.class, ArithmeticException.class})
  @ResponseStatus(HttpStatus.BAD_REQUEST)
  public Map<String, String> invalid() {
    return Map.of("error", "Invalid request");
  }

  public record Event(String id, String kind, String step) {}

  public record Request(String saga, List<String> steps, List<Event> events) {}

  public record View(String status, List<String> remaining, String command) {}

  private static void require(boolean ok) {
    if (!ok) throw new IllegalArgumentException();
  }

  @PostMapping("/evaluate")
  public View evaluate(@RequestBody Request r) {
    require(
        r != null
            && r.saga != null
            && !r.saga.isBlank()
            && r.steps != null
            && !r.steps.isEmpty()
            && r.events != null);
    require(
        new HashSet<>(r.steps).size() == r.steps.size()
            && r.steps.stream().allMatch(s -> s != null && !s.isBlank()));
    var seen = new HashMap<String, Event>();
    var stack = new ArrayDeque<String>();
    boolean abort = false;
    for (Event e : r.events) {
      require(e != null && e.id != null && !e.id.isBlank() && e.kind != null && e.step != null);
      Event old = seen.putIfAbsent(e.id, e);
      if (old != null) {
        require(old.equals(e));
        continue;
      }
      if (abort) {
        require("UNDONE".equals(e.kind) && e.step.equals(stack.peek()));
        stack.pop();
      } else {
        require(stack.size() < r.steps.size() && e.step.equals(r.steps.get(stack.size())));
        switch (e.kind) {
          case "DONE" -> stack.push(e.step);
          case "FAILED" -> abort = true;
          default -> throw new IllegalArgumentException();
        }
      }
    }
    if (abort)
      return new View(
          stack.isEmpty() ? "ROLLED_BACK" : "UNDOING",
          List.copyOf(stack),
          stack.isEmpty() ? null : r.saga + ":undo:" + stack.peek());
    if (stack.size() == r.steps.size()) return new View("COMMITTED", List.of(), null);
    return new View("RUNNING", List.of(), r.saga + ":do:" + r.steps.get(stack.size()));
  }
}
