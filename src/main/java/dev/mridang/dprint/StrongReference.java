package dev.mridang.dprint;

import java.lang.ref.ReferenceQueue;
import org.jspecify.annotations.Nullable;

/**
 * Takes the place of {@code WeakReference}. TeaVM's garbage collector reads invalid memory when it
 * marks its weak references, so the module holds every referent until the reference itself is free.
 *
 * @param <T> the type of the referent
 */
public class StrongReference<T> {
  private @Nullable T referent;

  /**
   * Creates a reference.
   *
   * @param referent the object to hold
   */
  public StrongReference(T referent) {
    this.referent = referent;
  }

  /**
   * Creates a reference. Nothing is ever added to the queue, because nothing is ever collected.
   *
   * @param referent the object to hold
   * @param queue unused
   */
  public StrongReference(T referent, ReferenceQueue<? super T> queue) {
    this(referent);
  }

  /**
   * Returns the referent.
   *
   * @return the referent, or null once cleared
   */
  public @Nullable T get() {
    return referent;
  }

  /** Drops the referent. */
  public void clear() {
    referent = null;
  }

  /**
   * Whether the reference is in its queue, which it never is.
   *
   * @return false
   */
  public boolean isEnqueued() {
    return false;
  }

  /**
   * Does not add the reference to a queue.
   *
   * @return false
   */
  public boolean enqueue() {
    return false;
  }
}
