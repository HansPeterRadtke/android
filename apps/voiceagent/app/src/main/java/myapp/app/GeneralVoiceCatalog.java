package myapp.app;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.regex.Pattern;

/** Settings-only, connection-bound capability discovery. Never changes the selected voice. */
final class GeneralVoiceCatalog {
  static final int PROTOCOL = 1;
  static final int MAX_VOICES = 64;
  private static final Pattern ID = Pattern.compile("[A-Za-z0-9][A-Za-z0-9_.-]{0,63}");
  private static final Pattern REQUEST = Pattern.compile("[0-9a-f]{32}");

  enum State { UNKNOWN, CHECKING, VERIFIED, UNAVAILABLE, BUSY, TIMED_OUT }
  private long generation = -1;
  private String request = "";
  private State state = State.UNKNOWN;
  private List<String> choices = Collections.emptyList();
  private String defaultVoice = "";

  void reset() {
    generation = -1;
    request = "";
    state = State.UNKNOWN;
    choices = Collections.emptyList();
    defaultVoice = "";
  }

  boolean begin(long currentGeneration, String requestId) {
    if (currentGeneration <= 0 || requestId == null || !REQUEST.matcher(requestId).matches())
      return false;
    reset();
    generation = currentGeneration;
    request = requestId;
    state = State.CHECKING;
    return true;
  }

  long generation() { return generation; }
  State state(long currentGeneration) {
    return currentGeneration > 0 && currentGeneration == generation ? state : State.UNKNOWN;
  }
  List<String> choices(long currentGeneration) {
    return state(currentGeneration) == State.VERIFIED ? choices : Collections.emptyList();
  }
  String defaultVoice(long currentGeneration) {
    return state(currentGeneration) == State.VERIFIED ? defaultVoice : "";
  }

  boolean expire(long currentGeneration, String requestId) {
    if (state(currentGeneration) != State.CHECKING || !request.equals(requestId)) return false;
    request = "";
    state = State.TIMED_OUT;
    return true;
  }

  boolean accept(long currentGeneration, Object protocol, Object reportedGeneration,
      Object requestId, Object status, List<?> ids, Object defaultId) {
    if (state(currentGeneration) != State.CHECKING
        || !Integer.valueOf(PROTOCOL).equals(protocol)
        || !VoiceConnectionTracker.matchesGeneration(reportedGeneration, generation)
        || !request.equals(requestId) || !(status instanceof String) || ids == null)
      return false;
    if ("unavailable".equals(status) || "busy".equals(status)) {
      if (!ids.isEmpty() || defaultId != null) return false;
      state = "busy".equals(status) ? State.BUSY : State.UNAVAILABLE;
      request = "";
      return true;
    }
    if (!"verified".equals(status) || ids.isEmpty() || ids.size() > MAX_VOICES
        || !(defaultId instanceof String)) return false;
    List<String> verified = new ArrayList<>();
    Set<String> seen = new HashSet<>();
    for (Object value : ids) {
      if (!(value instanceof String)) return false;
      String id = (String) value;
      if (!ID.matcher(id).matches() || !seen.add(id.toLowerCase(Locale.ROOT))) return false;
      verified.add(id);
    }
    if (!verified.contains(defaultId)) return false;
    choices = Collections.unmodifiableList(verified);
    defaultVoice = (String) defaultId;
    state = State.VERIFIED;
    request = "";
    return true;
  }
}
