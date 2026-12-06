package com.hans.android.adaptivekeyboard;

import org.junit.Test;
import static org.junit.Assert.*;
import java.util.List;

public final class SuggestionMixerTest {
    @Test public void onePersonalWordCanBeCompletedToThreeWithoutLosingPriority() {
        assertEquals(List.of("go","going","good"),SuggestionMixer.merge(
            List.of("go"),List.of("going","go","good","gone"),3,"g"));
    }
    @Test public void twoPersonalWordsOutrankMoreConfidentNeuralSuggestions() {
        assertEquals(List.of("jetzt","morgen","heute"),SuggestionMixer.merge(
            List.of("jetzt","morgen"),List.of("heute","jetzt","so"),3,""));
    }
    @Test public void sameWordWithDifferentCaseCannotTakeTwoSlots() {
        assertEquals(List.of("Now","next","not"),SuggestionMixer.merge(
            List.of("Now"),List.of("now","next","not"),3,"n"));
        assertEquals(List.of("Let's","later","look"),SuggestionMixer.merge(
            List.of("Let's"),List.of("let’s","later","look"),3,"l"));
    }
    @Test public void missingContextCannotInventGenericFillerWords() {
        assertTrue(SuggestionMixer.merge(List.of(),List.of(),3,"").isEmpty());
        assertEquals(List.of("Haus"),SuggestionMixer.merge(List.of("Haus"),List.of(),3,"hau"));
    }
    @Test public void learnedCommaOrExclamationRunIsNotHiddenBehindThreeWords() {
        assertEquals(List.of("world",",","there"),SuggestionMixer.personalAndSymbols(
            List.of("world","there","friend"),List.of(","),3,""));
        assertEquals(List.of("world","!!!!","there"),SuggestionMixer.personalAndSymbols(
            List.of("world","there","friend"),List.of("!!!!"),3,""));
        assertEquals(List.of("!!!!"),SuggestionMixer.personalAndSymbols(
            List.of("world"),List.of("!!!!"),3,"!!"));
        assertEquals(List.of("world","there","friend"),SuggestionMixer.personalAndSymbols(
            List.of("world","there","friend"),List.of("extra"),3,""));
    }
    @Test public void oneEditTypoCorrectionIsStillAvailable(){
        assertEquals(List.of("tastatur"),SuggestionMixer.merge(
            List.of(),List.of("tastatur"),3,"tastatru"));
    }
    @Test public void variantsMustAgreeWithWhatUserAlreadyTyped() {
        assertEquals(List.of("größer","grün"),SuggestionMixer.merge(
            List.of("größer"),List.of("grün","ganz"),3,"gr"));
    }
    @Test public void personalPredictionCannotBeDisplacedByTokenHistoryOrNeuralFallback() {
        List<String> personal=List.of("their", "there");
        List<String> tokenHistory=List.of("the", "them", "then");
        List<String> neural=List.of("these", "there", "the");
        assertEquals(List.of("their", "there", "the"),SuggestionMixer.merge(
            personal,SuggestionMixer.merge(tokenHistory,neural,3,"th"),3,"th"));
    }

}
