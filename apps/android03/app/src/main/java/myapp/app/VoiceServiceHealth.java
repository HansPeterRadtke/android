package myapp.app;

import java.util.function.Function;

/** Diagnostic evidence only: never grants permission to submit or act. */
final class VoiceServiceHealth {
  enum State { UNKNOWN, DOWN, UP }
  enum Notice {
    CHECKING, SERVER_UNAVAILABLE, TRANSCRIPTION_UNAVAILABLE, STORAGE_UNAVAILABLE,
    DIALOGUE_UNAVAILABLE, FULL_SERVICE_UNAVAILABLE, PLAYBACK_UNAVAILABLE,
    MANUAL_REVIEW_CLASSIFIER_UNAVAILABLE, DEPENDENCIES_READY
  }

  private final State server, stt, quality, agent, tts, storage;
  private final State manualAgent, classifier, manualReview;
  private final boolean splitContract, coherent;

  private VoiceServiceHealth(State server, State stt, State quality,
      State agent, State tts, State storage, State manualAgent, State classifier,
      State manualReview, boolean splitContract, boolean coherent) {
    this.server=server; this.stt=stt; this.quality=quality;
    this.agent=agent; this.tts=tts; this.storage=storage;
    this.manualAgent=manualAgent; this.classifier=classifier;
    this.manualReview=manualReview; this.splitContract=splitContract;
    this.coherent=coherent;
  }

  static VoiceServiceHealth unknown() {
    State u=State.UNKNOWN;
    return new VoiceServiceHealth(u,u,u,u,u,u,u,u,u,false,false);
  }

  private static State state(Object value) {
    return Boolean.TRUE.equals(value) ? State.UP
        : Boolean.FALSE.equals(value) ? State.DOWN : State.UNKNOWN;
  }

  static VoiceServiceHealth from(Function<String,Object> field) {
    if (field==null) return unknown();
    Object refresh=field.apply("refresh_pending");
    if (refresh!=null && !Boolean.FALSE.equals(refresh)) return unknown();
    State server=state(field.apply("server"));
    State stt=state(field.apply("stt"));
    State quality=state(field.apply("stt_quality"));
    State agent=state(field.apply("agent"));
    State tts=state(field.apply("tts"));
    State storage=state(field.apply("storage"));
    Object manualRaw=field.apply("agent_manual_dependencies");
    Object classifierRaw=field.apply("turn_classifier_dependency");
    Object reviewRaw=field.apply("manual_review_dependencies");
    boolean split=manualRaw!=null || classifierRaw!=null || reviewRaw!=null;
    State manual=state(manualRaw), classifier=state(classifierRaw), review=state(reviewRaw);
    boolean coherent=true;
    if (split) {
      coherent=server!=State.UNKNOWN && stt!=State.UNKNOWN && quality!=State.UNKNOWN
          && agent!=State.UNKNOWN && tts!=State.UNKNOWN && storage!=State.UNKNOWN
          && manual!=State.UNKNOWN && classifier!=State.UNKNOWN && review!=State.UNKNOWN
          && (agent==State.UP)==(manual==State.UP && classifier==State.UP)
          && (review==State.UP)==(server==State.UP && stt==State.UP && quality==State.UP
             && manual==State.UP && tts==State.UP && storage==State.UP);
    }
    return new VoiceServiceHealth(server,stt,quality,agent,tts,storage,
        manual,classifier,review,split,coherent);
  }

  VoiceServiceHealth withFailure(String stage) {
    State nextStt=stt, nextAgent=agent, nextTts=tts, nextManual=manualAgent;
    if ("stt".equals(stage)) nextStt=State.DOWN;
    else if ("tts".equals(stage)) nextTts=State.DOWN;
    else if ("llm".equals(stage) || "agent".equals(stage)) {
      nextAgent=State.DOWN;
      nextManual=State.DOWN;
    } else return this;
    return new VoiceServiceHealth(server,nextStt,quality,nextAgent,nextTts,storage,
        nextManual,classifier,State.DOWN,splitContract,coherent);
  }

  Notice notice() {
    if (server==State.DOWN) return Notice.SERVER_UNAVAILABLE;
    if (server!=State.UP) return Notice.CHECKING;
    if (stt==State.DOWN || quality==State.DOWN) return Notice.TRANSCRIPTION_UNAVAILABLE;
    if (storage==State.DOWN) return Notice.STORAGE_UNAVAILABLE;
    if (!coherent) return Notice.CHECKING;
    if (splitContract && manualAgent==State.DOWN) return Notice.DIALOGUE_UNAVAILABLE;
    if (!splitContract && agent==State.DOWN) return Notice.FULL_SERVICE_UNAVAILABLE;
    if (tts==State.DOWN) return Notice.PLAYBACK_UNAVAILABLE;
    if (stt!=State.UP || tts!=State.UP) return Notice.CHECKING;
    if (splitContract) {
      if (manualReview==State.UP && classifier==State.DOWN)
        return Notice.MANUAL_REVIEW_CLASSIFIER_UNAVAILABLE;
      if (manualReview==State.UP && agent==State.UP && classifier==State.UP)
        return Notice.DEPENDENCIES_READY;
      return Notice.CHECKING;
    }
    // Older receivers lacked the detailed capability contract. A positive
    // legacy health response describes dependency health, not auto-send authority.
    return agent==State.UP && quality==State.UP && storage==State.UP
        ? Notice.DEPENDENCIES_READY : Notice.CHECKING;
  }

  boolean manualReviewReportedReady() {
    return splitContract && coherent && manualReview==State.UP;
  }
}
