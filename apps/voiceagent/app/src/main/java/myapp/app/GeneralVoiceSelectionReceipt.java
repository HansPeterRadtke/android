package myapp.app;

import java.util.regex.Pattern;

/** Pure display contract. An acknowledgement is not proof of audible speech. */
final class GeneralVoiceSelectionReceipt {
  private static final Pattern SAFE_ID = Pattern.compile("[A-Za-z0-9][A-Za-z0-9_.-]{0,63}");
  private GeneralVoiceSelectionReceipt() {}

  static String description(boolean supported, String configuredId) {
    if (configuredId == null || !SAFE_ID.matcher(configuredId).matches())
      return "The server has not verified a selectable voice.";
    if (supported)
      return "Server acknowledged voice " + configuredId + ". Playback is not yet verified.";
    return "Requested voice unavailable. Server is configured for " + configuredId + ".";
  }
}
