package dev.mridang.dprint;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;

import java.lang.ref.ReferenceQueue;
import org.junit.jupiter.api.Test;

class StrongReferenceTest {

  @Test
  void holdsItsReferentUntilCleared() {
    StrongReference<String> reference = new StrongReference<>("a");
    assertEquals("a", reference.get());
    reference.clear();
    assertNull(reference.get());
  }

  @Test
  void isNeverAddedToItsQueue() {
    ReferenceQueue<String> queue = new ReferenceQueue<>();
    StrongReference<String> reference = new StrongReference<>("a", queue);
    assertFalse(reference.enqueue());
    assertFalse(reference.isEnqueued());
    assertNull(queue.poll());
  }
}
