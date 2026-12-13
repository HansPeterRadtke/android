package myapp.app;

import static org.junit.Assert.*;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.Test;

public class VoiceLiveCaptureFenceTest {
  private final Object oldSocket = new Object();
  private final Object newSocket = new Object();
  private final AtomicInteger media = new AtomicInteger();
  private final AtomicInteger boundaries = new AtomicInteger();

  private VoiceLiveCaptureFence<Object> bound(long generation, Object socket, boolean authenticated) {
    VoiceLiveCaptureFence<Object> f=VoiceLiveCaptureFence.bind(generation,socket,authenticated);
    assertNotNull(f);
    assertTrue(f.bindInputRoute(12,15,true));
    return f;
  }

  private VoiceLiveCaptureFence<Object> capture() {
    return bound(41,oldSocket,true);
  }
  private boolean enqueue() { media.incrementAndGet(); return true; }
  private boolean end() { boundaries.incrementAndGet(); return true; }
  private boolean frame(VoiceLiveCaptureFence<Object> f, long generation, Object socket,
      boolean hello, long queued) {
    return f.enqueueFrame(generation,socket,hello,1920,16000,()->queued,this::enqueue);
  }

  @Test public void onlyAnAuthenticatedPositiveGenerationCanBind() {
    assertNull(VoiceLiveCaptureFence.bind(0,oldSocket,true));
    assertNull(VoiceLiveCaptureFence.bind(41,null,true));
    assertNull(VoiceLiveCaptureFence.bind(41,oldSocket,false));
    assertNotNull(capture());
    assertFalse(capture().hasFrames());
  }

  @Test public void queueIncludesTheNewFrameAndCannotOverflow() {
    VoiceLiveCaptureFence<Object> f=capture();
    assertTrue(frame(f,41,oldSocket,true,14080));
    assertTrue(f.hasFrames());
    assertFalse(frame(f,41,oldSocket,true,14081));
    assertTrue(f.interrupted());
    assertEquals(1,media.get());
    assertFalse(frame(f,41,oldSocket,true,0));
    assertFalse(f.finish(41,oldSocket,true,this::end));
    assertEquals(0,boundaries.get());
    VoiceLiveCaptureFence<Object> huge=capture();
    assertFalse(huge.enqueueFrame(41,oldSocket,true,2,Long.MAX_VALUE,
        ()->Long.MAX_VALUE-1,this::enqueue));
    assertEquals(1,media.get());
  }

  @Test public void failedSendPermanentlyFencesThisCaptureEvenAfterQueueDrains() {
    VoiceLiveCaptureFence<Object> f=capture();
    assertTrue(frame(f,41,oldSocket,true,0));
    assertFalse(f.enqueueFrame(41,oldSocket,true,1920,16000,()->0,()->false));
    assertTrue(f.interrupted());
    assertFalse(frame(f,41,oldSocket,true,0));
    assertFalse(f.finish(41,oldSocket,true,this::end));
    assertEquals(1,media.get());
    assertEquals(0,boundaries.get());
  }

  @Test public void replacementSocketCannotReceiveFramesOrEndFromOldCapture() {
    VoiceLiveCaptureFence<Object> f=capture();
    assertTrue(frame(f,41,oldSocket,true,0));
    assertFalse(f.ownsTransport(42,newSocket));
    assertFalse(f.ownsTransport(41,newSocket));
    assertFalse(f.ownsTransport(42,oldSocket));
    assertFalse(f.enqueueFrame(42,newSocket,true,1920,16000,
        ()->{fail("replacement queue inspected");return 0;},this::enqueue));
    assertFalse(f.finish(42,newSocket,true,this::end));
    assertFalse(f.finish(41,oldSocket,true,this::end));
    assertEquals(1,media.get());
    assertEquals(0,boundaries.get());
  }

  @Test public void normalStopUsesExactSocketOnceAndNeverEndsEmptyCapture() {
    VoiceLiveCaptureFence<Object> f=capture();
    assertTrue(frame(f,41,oldSocket,true,0));
    assertTrue(f.finish(41,oldSocket,true,this::end));
    assertFalse(f.finish(41,oldSocket,true,this::end));
    assertFalse(frame(f,41,oldSocket,true,0));
    assertEquals(1,boundaries.get());
    VoiceLiveCaptureFence<Object> empty=capture();
    assertTrue(empty.finish(41,oldSocket,true,this::end));
    assertEquals(1,boundaries.get());
  }

  @Test public void stopAfterReconnectCannotFinalizeTheReplacement() {
    VoiceConnectionTracker tracker=new VoiceConnectionTracker(40);
    long first=tracker.beginConnect();
    assertTrue(tracker.onOpen(first,1));
    assertTrue(tracker.acceptHello(first,first,"c","c",1,VoiceServiceHealth.unknown()));
    VoiceLiveCaptureFence<Object> f=bound(first,oldSocket,tracker.hasHello(first));
    assertTrue(frame(f,first,oldSocket,true,0));
    long replacement=tracker.beginConnect();
    assertTrue(tracker.onOpen(replacement,2));
    assertTrue(tracker.acceptHello(replacement,replacement,"c","c",2,VoiceServiceHealth.unknown()));
    assertFalse(f.finish(replacement,newSocket,tracker.hasHello(replacement),this::end));
    assertTrue(f.interrupted());
    assertFalse(f.ownsTransport(replacement,newSocket));
    assertTrue(tracker.hasHello(replacement));
    assertEquals(0,boundaries.get());
    // A genuinely new, explicitly started capture is independent.
    VoiceLiveCaptureFence<Object> fresh=bound(replacement,newSocket,true);
    assertTrue(frame(fresh,replacement,newSocket,true,0));
    assertTrue(fresh.finish(replacement,newSocket,true,this::end));
    assertEquals(1,boundaries.get());
  }

  @Test public void failedEndCannotBecomeAFinalOnTheNextSocket() {
    VoiceLiveCaptureFence<Object> f=capture();
    assertTrue(frame(f,41,oldSocket,true,0));
    assertFalse(f.finish(41,oldSocket,true,()->false));
    assertFalse(f.finish(42,newSocket,true,this::end));
    assertEquals(0,boundaries.get());
    assertTrue(f.interrupted());
  }

  @Test public void missingHelloOrReadExceptionCannotBeSilentlyIgnored() {
    VoiceLiveCaptureFence<Object> f=capture();
    assertFalse(frame(f,41,oldSocket,false,0));
    assertFalse(frame(f,41,oldSocket,true,0));
    VoiceLiveCaptureFence<Object> x=capture();
    assertFalse(x.enqueueFrame(41,oldSocket,true,1920,16000,
        ()->{throw new IllegalStateException("closed");},this::enqueue));
    assertTrue(x.interrupted());
    assertFalse(x.finish(41,oldSocket,true,this::end));
    assertEquals(0,media.get());
    assertEquals(0,boundaries.get());
  }
  @Test public void initialRouteMustBeVerifiedBeforeAnyFrame() {
    VoiceLiveCaptureFence<Object> f=VoiceLiveCaptureFence.bind(41,oldSocket,true);
    assertFalse(frame(f,41,oldSocket,true,0));
    assertFalse(f.finish(41,oldSocket,true,this::end));
    assertEquals(0,media.get());
    assertEquals(0,boundaries.get());
  }

  @Test public void invalidInitialRouteCannotBeRebound() {
    for (int[] route : new int[][]{{0,15,1},{12,0,1},{12,15,0},{-1,0,0}}) {
      VoiceLiveCaptureFence<Object> f=VoiceLiveCaptureFence.bind(41,oldSocket,true);
      assertFalse(f.bindInputRoute(route[0],route[1],route[2]!=0));
      assertFalse(f.bindInputRoute(12,15,true));
      assertFalse(frame(f,41,oldSocket,true,0));
    }
    assertEquals(0,media.get());
  }

  @Test public void lostRouteFencesFrameAndBoundaryEvenIfOriginalReturns() {
    for (int[] route : new int[][]{{13,15,1},{12,7,1},{12,15,0},{-1,0,0}}) {
      VoiceLiveCaptureFence<Object> f=capture();
      assertTrue(f.observeInputRoute(12,15,true));
      assertTrue(frame(f,41,oldSocket,true,0));
      assertFalse(f.observeInputRoute(route[0],route[1],route[2]!=0));
      assertFalse(f.observeInputRoute(12,15,true));
      assertFalse(frame(f,41,oldSocket,true,0));
      assertFalse(f.finish(41,oldSocket,true,this::end));
    }
    assertEquals(4,media.get());
    assertEquals(0,boundaries.get());
  }

  @Test public void routeLossBeforeStopCannotFinalizeAnEarlierAcceptedPrefix() {
    VoiceLiveCaptureFence<Object> f=capture();
    assertTrue(frame(f,41,oldSocket,true,0));
    assertFalse(f.observeInputRoute(-1,0,false));
    assertFalse(f.finish(41,oldSocket,true,this::end));
    assertEquals(1,media.get());
    assertEquals(0,boundaries.get());
  }

  @Test public void unchangedRouteAllowsNormalFinishAndFreshCaptureMayUseNewRoute() {
    VoiceLiveCaptureFence<Object> f=capture();
    assertTrue(f.observeInputRoute(12,15,true));
    assertTrue(frame(f,41,oldSocket,true,0));
    assertTrue(f.observeInputRoute(12,15,true));
    assertTrue(f.finish(41,oldSocket,true,this::end));
    VoiceLiveCaptureFence<Object> fresh=VoiceLiveCaptureFence.bind(42,newSocket,true);
    assertTrue(fresh.bindInputRoute(13,7,true));
    assertTrue(fresh.observeInputRoute(13,7,true));
    assertTrue(frame(fresh,42,newSocket,true,0));
    assertTrue(fresh.finish(42,newSocket,true,this::end));
    assertEquals(2,media.get());
    assertEquals(2,boundaries.get());
  }

  @Test public void rebindingEvenToTheSameDeviceIsNotARecovery() {
    VoiceLiveCaptureFence<Object> f=capture();
    assertTrue(frame(f,41,oldSocket,true,0));
    assertFalse(f.bindInputRoute(12,15,true));
    assertFalse(f.observeInputRoute(12,15,true));
    assertFalse(f.finish(41,oldSocket,true,this::end));
    assertEquals(0,boundaries.get());
  }
}
