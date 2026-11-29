package myapp.app;

import static org.junit.Assert.*;
import org.junit.Test;

public class GeneralVoiceSelectionReceiptTest {
  @Test public void acceptedVoiceDoesNotClaimPlayback() {
    String text = GeneralVoiceSelectionReceipt.description(true, "Easton");
    assertTrue(text.contains("acknowledged"));
    assertTrue(text.contains("Playback is not yet verified"));
  }
  @Test public void unsupportedVoiceShowsRealConfiguredFallback() {
    String text = GeneralVoiceSelectionReceipt.description(false, "Easton");
    assertTrue(text.contains("unavailable"));
    assertTrue(text.contains("Easton"));
    assertFalse(text.contains("KITT"));
  }
  @Test public void unknownBackendCannotBeMisrepresented() {
    assertTrue(GeneralVoiceSelectionReceipt.description(true, "").contains("not verified"));
    assertTrue(GeneralVoiceSelectionReceipt.description(false, null).contains("not verified"));
    assertTrue(GeneralVoiceSelectionReceipt.description(false, "X\nsecret").contains("not verified"));
    assertTrue(GeneralVoiceSelectionReceipt.description(false, "xxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxx").contains("not verified"));
  }
}
