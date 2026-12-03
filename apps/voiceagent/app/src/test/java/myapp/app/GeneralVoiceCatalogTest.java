package myapp.app;

import static org.junit.Assert.*;
import java.util.Arrays;
import java.util.Collections;
import java.util.ArrayList;
import java.util.List;
import org.junit.Test;

public class GeneralVoiceCatalogTest {
  private static final String ONE="11111111111111111111111111111111";
  private static final String TWO="22222222222222222222222222222222";
  private static final List<String> FIVE=Arrays.asList("Easton","Preston","Toby","Trevor","Maeve");

  @Test public void actualChoicesAndDefaultAreBoundToThisGeneration() {
    GeneralVoiceCatalog c=new GeneralVoiceCatalog();
    assertTrue(c.begin(10,ONE));
    assertEquals(GeneralVoiceCatalog.State.CHECKING,c.state(10));
    assertTrue(c.choices(10).isEmpty());
    assertTrue(c.accept(10,1,10L,ONE,"verified",FIVE,"Easton"));
    assertEquals(FIVE,c.choices(10)); assertEquals("Easton",c.defaultVoice(10));
    assertEquals(GeneralVoiceCatalog.State.UNKNOWN,c.state(11));
    assertTrue(c.choices(11).isEmpty()); assertEquals("",c.defaultVoice(11));
    assertFalse(c.accept(10,1,10L,ONE,"verified",FIVE,"Easton"));
    c.reset(); assertTrue(c.choices(10).isEmpty());
  }

  @Test public void replacedConnectionAndEarlierRequestCannotRepopulate() {
    GeneralVoiceCatalog c=new GeneralVoiceCatalog();
    c.begin(10,ONE); c.begin(11,TWO);
    assertFalse(c.accept(11,1,10L,ONE,"verified",FIVE,"Easton"));
    assertFalse(c.accept(11,1,11L,ONE,"verified",FIVE,"Easton"));
    assertFalse(c.expire(10,ONE));
    assertTrue(c.choices(11).isEmpty());
    assertTrue(c.accept(11,1,11L,TWO,"verified",Arrays.asList("Easton"),"Easton"));
    assertEquals(Arrays.asList("Easton"),c.choices(11));
  }

  @Test public void rejectsMalformedOrUntrustedCatalogWithoutInventedChoices() {
    GeneralVoiceCatalog c=new GeneralVoiceCatalog(); c.begin(8,ONE);
    assertFalse(c.accept(8,true,8L,ONE,"verified",FIVE,"Easton"));
    assertFalse(c.accept(8,1,8.0,ONE,"verified",FIVE,"Easton"));
    assertFalse(c.accept(8,2,8L,ONE,"verified",FIVE,"Easton"));
    assertFalse(c.accept(8,1,8L,ONE,"verified",Arrays.asList("Easton","easton"),"Easton"));
    assertFalse(c.accept(8,1,8L,ONE,"verified",Arrays.asList("Easton","bad\nname"),"Easton"));
    assertFalse(c.accept(8,1,8L,ONE,"verified",Arrays.asList("Easton",7),"Easton"));
    assertFalse(c.accept(8,1,8L,ONE,"verified",FIVE,"Unknown"));
    assertFalse(c.accept(8,1,8L,ONE,"verified",Collections.emptyList(),"Easton"));
    List<String> many=new ArrayList<>(); for(int i=0;i<65;i++)many.add("v"+i);
    assertFalse(c.accept(8,1,8L,ONE,"verified",many,"v0"));
    assertFalse(c.accept(8,1,8L,ONE,"unavailable",FIVE,"Easton"));
    assertFalse(c.accept(8,1,8L,ONE,"verified",null,"Easton"));
    assertTrue(c.choices(8).isEmpty());
    assertTrue(c.expire(8,ONE));
    assertEquals(GeneralVoiceCatalog.State.TIMED_OUT,c.state(8));
    assertFalse(c.accept(8,1,8L,ONE,"verified",FIVE,"Easton"));
  }

  @Test public void unavailableBusyAndExplicitRefreshAreTruthful() {
    GeneralVoiceCatalog c=new GeneralVoiceCatalog();
    assertFalse(c.begin(0,ONE)); assertFalse(c.begin(3,"bad"));
    c.begin(3,ONE);
    assertTrue(c.accept(3,1,3L,ONE,"busy",Collections.emptyList(),null));
    assertEquals(GeneralVoiceCatalog.State.BUSY,c.state(3));
    assertTrue(c.choices(3).isEmpty());
    c.begin(3,TWO);
    assertTrue(c.accept(3,1,3L,TWO,"unavailable",Collections.emptyList(),null));
    assertEquals(GeneralVoiceCatalog.State.UNAVAILABLE,c.state(3));
    assertEquals("",c.defaultVoice(3));
    c.begin(3,ONE);
    assertTrue(c.accept(3,1,3L,ONE,"verified",FIVE,"Easton"));
    c.begin(3,TWO);
    assertTrue(c.choices(3).isEmpty());
  }
}
