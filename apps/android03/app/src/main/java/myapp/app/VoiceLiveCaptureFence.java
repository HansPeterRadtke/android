package myapp.app;

import java.util.function.BooleanSupplier;
import java.util.function.LongSupplier;

/**
 * One continuous microphone recording owns exactly one authenticated transport.
 * Calls from MainActivity are made under its connectionTracker monitor, which
 * serializes socket replacement with queue admission and the final boundary.
 * The fence lives for this capture only; a new handshake does not reset it.
 */
final class VoiceLiveCaptureFence<T> {
  final long generation;
  final T socket;
  private boolean interrupted;
  private boolean ended;
  private boolean hasFrames;
  private boolean inputRouteBound;
  private boolean inputRouteLost;
  private int inputDeviceId;
  private int inputDeviceType;

  // One capture may never adopt a replacement microphone. Android route
  // observations are sampled identity evidence, not proof of acoustic origin.
  boolean bindInputRoute(int deviceId, int deviceType, boolean source) {
    if (inputRouteBound || inputRouteLost || interrupted || ended
        || !source || deviceId <= 0 || deviceType <= 0) {
      inputRouteLost = true;
      return false;
    }
    inputDeviceId = deviceId;
    inputDeviceType = deviceType;
    inputRouteBound = true;
    return true;
  }

  boolean observeInputRoute(int deviceId, int deviceType, boolean source) {
    if (!inputRouteBound || inputRouteLost || !source
        || deviceId != inputDeviceId || deviceType != inputDeviceType) {
      inputRouteLost = true;
      return false;
    }
    return true;
  }

  private boolean inputRouteCurrent() {
    return inputRouteBound && !inputRouteLost;
  }

  private VoiceLiveCaptureFence(long generation, T socket) {
    this.generation = generation;
    this.socket = socket;
  }

  static <T> VoiceLiveCaptureFence<T> bind(long generation, T socket, boolean authenticated) {
    return generation > 0 && socket != null && authenticated
        ? new VoiceLiveCaptureFence<>(generation, socket) : null;
  }

  boolean ownsTransport(long currentGeneration, T currentSocket) {
    return generation == currentGeneration && socket == currentSocket;
  }

  boolean enqueueFrame(long currentGeneration, T currentSocket, boolean authenticated,
      int frameBytes, long maxQueuedBytes, LongSupplier queuedBytes, BooleanSupplier enqueue) {
    if (interrupted || ended) return false;
    if (!ownsTransport(currentGeneration,currentSocket) || !authenticated
        || !inputRouteCurrent() || frameBytes <= 0 || maxQueuedBytes <= 0) return interrupt();
    try {
      long queued = queuedBytes.getAsLong();
      // Include this frame in the cap, without an overflowing addition.
      if (queued < 0 || queued > maxQueuedBytes
          || frameBytes > maxQueuedBytes-queued || !enqueue.getAsBoolean())
        return interrupt();
      hasFrames = true;
      return true;
    } catch (RuntimeException failure) {
      return interrupt();
    }
  }

  boolean finish(long currentGeneration, T currentSocket, boolean authenticated,
      BooleanSupplier enqueueBoundary) {
    if (interrupted || ended) return false;
    if (!ownsTransport(currentGeneration,currentSocket) || !authenticated
        || !inputRouteCurrent()) return interrupt();
    try {
      // A capture which never queued PCM must not finalize some earlier turn.
      if (hasFrames && !enqueueBoundary.getAsBoolean()) return interrupt();
      ended = true;
      return true;
    } catch (RuntimeException failure) {
      return interrupt();
    }
  }

  boolean interrupt() {
    interrupted = true;
    return false;
  }

  boolean interrupted() { return interrupted; }
  boolean hasFrames() { return hasFrames; }
}
