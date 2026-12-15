package com.hans.android.adaptivekeyboard;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.PriorityQueue;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/** Private on-device learning model: user's selections override German/English defaults. */
public final class PredictionModel {
    private static final int UNKNOWN_RANK=999999;
    // Not a real word; cannot be returned by TextContext.fromBeforeCursor().
    // This represents only CONFIRMED words typed at the start of a sentence.
    private static final String SENTENCE_START="<bos>";
    private static final class Word {
        String surface;
        String lexicalSurface;
        String englishSurface;
        String germanSurface;
        int baseRank=UNKNOWN_RANK;
        int deRank=UNKNOWN_RANK;
        int enRank=UNKNOWN_RANK;
        int typed;
        int selected;
        long lastUsedMs;
        Word(String text) {surface=text;}
    }
    public static final class Event {
        public final String word, previous, beforePrevious, prefix;
        public final boolean selected;
        public final long timestamp;
        public final String oldestEvicted,oldestContextEvicted;
        final long previousLastUsedMs;
        static final class DiskUndo {
            String pairEvicted,contextEvicted;
            long previousLastUsedMs;
        }
        DiskUndo diskUndo=new DiskUndo();
        private Event(String word,String previous,String beforePrevious,String prefix,boolean selected,
                      long timestamp,String oldestEvicted,String oldestContextEvicted,long previousLastUsedMs) {
            this.word=word;this.previous=previous;this.beforePrevious=beforePrevious;this.prefix=prefix;
            this.selected=selected;this.timestamp=timestamp;this.oldestEvicted=oldestEvicted;
            this.oldestContextEvicted=oldestContextEvicted;
            this.previousLastUsedMs=previousLastUsedMs;
        }
    }
    public static final class Rejection {
        public final String word,previous,beforePrevious,prefix;
        private Rejection(String word,String prev,String prev2,String prefix) {
            this.word=word;previous=prev;beforePrevious=prev2;this.prefix=prefix;
        }
    }
    private static final class Scored {
        final String output;
        final double score;
        Scored(String value,double score) {this.output=value;this.score=score;}
    }
    // Build one sorted prefix index lazily; HashMap makes startup substantially faster.
    private final Map<String,Word> words = new HashMap<>();
    private final java.util.NavigableSet<String> learnedKeys=new java.util.TreeSet<>();
    private List<String> sortedKeys=Collections.emptyList();
    private boolean indexDirty=true;
    // Prefixes of one or two characters can match thousands of words. Only
    // a bounded, relevance-ranked shortlist is needed for three suggestions.
    private final Map<String,List<String>> commonPrefixCache=new HashMap<>();
    private static final int SHORTLIST_SIZE=160;
    private final Map<String,Set<String>> nextByPrevious=new HashMap<>();
    private final Map<String,Set<String>> nextByTwoPrevious=new HashMap<>();
    private final Map<String,Integer> pairs=new HashMap<>();
    // Explicitly confirmed next words, newest observations last, per context.
    // This history never contains mere displayed model guesses.
    private final Map<String,java.util.ArrayDeque<String>> recentByPrevious=new HashMap<>();
    private List<String> cachedLegacyOpenings=null;
    private final Map<String,Integer> triples=new HashMap<>();
    // Exact target-word provenance, already present in schema 8. This does
    // not infer the origin of older aggregate counts or alter ranking.
    private static final class Sources {
        final int manual,selected;
        Sources(int m,int s){manual=m;selected=s;}
    }
    private static final Sources UNKNOWN_SOURCE=new Sources(0,0);
    private final Map<String,Sources> pairSources=new HashMap<>(),tripleSources=new HashMap<>();
    // Derived in-memory view only. Persisted inclusive/manual/selected
    // counts and exact-context statistical ranking remain unchanged.
    private Map<String,Integer> diagnosticTopicDiscounts;
    // Derived only from the language lexicon, confirmed word totals,
    // message-opening counts and diagnostic discount. Reusing the result
    // while a user types a partial word avoids a full vocabulary scan.
    private List<String> englishSubjectTerms,germanSubjectTerms;
    private void invalidateSubjectTerms(){
        englishSubjectTerms=null;germanSubjectTerms=null;
    }
    private void invalidateDiagnosticProfile(String b,String a,String w){
        if(HistoricalDiagnosticProfile.relevant(b,a,w)){
            diagnosticTopicDiscounts=null;invalidateSubjectTerms();
        }
    }
    synchronized Map<String,Integer> diagnosticTopicDiscounts(){
        if(diagnosticTopicDiscounts==null)
            diagnosticTopicDiscounts=HistoricalDiagnosticProfile.estimate(tripleSources.keySet(),
                k->tripleSources.getOrDefault(k,UNKNOWN_SOURCE).manual);
        return diagnosticTopicDiscounts;
    }

    private static void setSources(Map<String,Sources> target,String key,int total,int manual,int selected){
        if(total<=0||manual<0||selected<0||(long)manual+selected>total||manual==0&&selected==0)
            target.remove(key);
        else target.put(key,new Sources(manual,selected));
    }
    private static void adjustSources(Map<String,Sources> target,String key,int total,boolean selected,int delta){
        Sources old=target.getOrDefault(key,UNKNOWN_SOURCE);
        setSources(target,key,total,Math.max(0,old.manual+(selected?0:delta)),
            Math.max(0,old.selected+(selected?delta:0)));
    }

    // Total observations of each pair for which a preceding word is known.
    private final Map<String,Integer> pairWithContext=new HashMap<>();
    private final Map<String,Integer> choices=new HashMap<>();
    private final Map<String,Long> choiceTimes=new HashMap<>();
    private final Map<String,Long> latestChoiceByPrefix=new HashMap<>();
    private final Map<String,Integer> rejections=new HashMap<>();
    private BaselineNgrams baseline;
    public synchronized int size() {return words.size();}
    public synchronized void setBaselineNgrams(BaselineNgrams sharedBaseline) {
        this.baseline=sharedBaseline;
    }
    private static String norm(String w) {return TextContext.normalize(w);}
    private static String key(String...parts) {return String.join("\u0001",parts);}
    static String recentContextKey(String b,String a){return key(b,a);}
    private static int get(Map<String,Integer> table,String k) {return table.getOrDefault(k,0);}
    private static void adjust(Map<String,Integer> m,String k,int delta) {
        int value=Math.max(0,get(m,k)+delta);
        if(value==0)m.remove(k);else m.put(k,value);
    }
    public synchronized void addBaseWord(String value,int rank) {addBaseWord(value,rank,"de");}
    public synchronized void addBaseWord(String value,int rank,String language) {
        String k=norm(value);
        if(!PersonalNextWords.valid(value))return;
        if(learnedKeys.contains(k))invalidateSubjectTerms();
        Word w=words.get(k);
        if(w==null){w=new Word(value);words.put(k,w);indexDirty=true;
            commonPrefixCache.clear();}
        int r=Math.max(0,rank);
        if("en".equals(language)) {
            if(r<w.enRank)w.englishSurface=value;
            w.enRank=Math.min(w.enRank,r);
        } else {
            if(r<w.deRank)w.germanSurface=value;
            w.deRank=Math.min(w.deRank,r);
        }
        if(r<w.baseRank){
            commonPrefixCache.clear();
            w.baseRank=r;
            w.lexicalSurface=value; // canonical noun/name case, not last sentence case
            if(w.typed==0&&w.selected==0)w.surface=value;
        }
    }
    public synchronized Event learnTyped(String value,String prev,String prev2) {
        return learn(value,prev,prev2,"",false);
    }
    public synchronized Event learnSelection(String typedPrefix,String chosen,String prev,String prev2) {
        return learn(chosen,prev,prev2,typedPrefix,true);
    }
    private Event learn(String raw,String prev,String prev2,String pref,boolean selected) {
        return learn(raw,prev,prev2,pref,selected,System.currentTimeMillis());
    }
    private Event learn(String raw,String prev,String prev2,String pref,boolean selected,long now) {
        cachedLegacyOpenings=null;
        String word=norm(raw),a=norm(prev),b=norm(prev2),prefix=norm(pref);
        if(!PersonalNextWords.valid(raw))return null;
        invalidateSubjectTerms();
        // At a real sentence start no previous word is present. Record the
        // confirmed first word explicitly; never infer it from a dictionary.
        if(a.isEmpty()&&b.isEmpty())a=SENTENCE_START;
        Word w=words.get(word);
        if(w==null){w=new Word(raw);words.put(word,w);indexDirty=true;}
        // Explicit user confirmation wins over dictionary spelling and noun casing.
        w.surface=raw;
        commonPrefixCache.clear();
        long previousLastUsed=w.lastUsedMs;
        w.lastUsedMs=now;
        // Old databases can contain selected-only counts. The inclusive
        // total is at least the number of selected uses, never less.
        w.typed=Math.max(w.typed,w.selected)+1;learnedKeys.add(word);
        if(selected)w.selected++;
        String evicted=null,contextEvicted=null;
        if(!a.isEmpty()) {
            adjust(pairs,key(a,word),1);
            adjustSources(pairSources,key(a,word),get(pairs,key(a,word)),selected,1);
            rememberNext(a,b,word);
            evicted=PersonalNextWords.append(recentByPrevious.computeIfAbsent(a,
                k->new java.util.ArrayDeque<>(PersonalNextWords.WINDOW)),word);
        }
        if(!b.isEmpty()&&!a.isEmpty()) {
            adjust(triples,key(b,a,word),1);
            adjustSources(tripleSources,key(b,a,word),get(triples,key(b,a,word)),selected,1);
            if(!selected)invalidateDiagnosticProfile(b,a,word);
            adjust(pairWithContext,key(a,word),1);
            contextEvicted=PersonalNextWords.append(recentByPrevious.computeIfAbsent(
                recentContextKey(b,a),k->new java.util.ArrayDeque<>(PersonalNextWords.WINDOW)),word);
        }
        if(selected&&!prefix.isEmpty())updateChoices(b,a,prefix,word,1,now);
        return new Event(word,a,b,prefix,selected,now,evicted,contextEvicted,previousLastUsed);
    }
    synchronized Event replay(Event event,String surface){
        Event copy=learn(surface,event.previous,event.beforePrevious,event.prefix,event.selected,event.timestamp);
        if(copy!=null)copy.diskUndo=event.diskUndo;
        return copy;
    }
    private void rememberNext(String a,String b,String word) {
        if(a.isEmpty())return;
        nextByPrevious.computeIfAbsent(a,k->new HashSet<>()).add(word);
        if(!b.isEmpty())nextByTwoPrevious.computeIfAbsent(key(b,a),k->new HashSet<>()).add(word);
    }
    private void updateChoices(String b,String a,String prefix,String word,int delta,long timestamp) {
        for(int len=1;len<=prefix.length();len++) {
            String part=prefix.substring(0,len);
            if(!a.isEmpty()||!b.isEmpty())updateChoice(b,a,part,word,delta,timestamp);
            updateChoice("","",part,word,delta,timestamp);
        }
    }
    private void updateChoice(String b,String a,String prefix,String word,int delta,long timestamp) {
        String k=key(b,a,prefix,word);
        adjust(choices,k,delta);
        if(delta>0) {
            choiceTimes.put(k,timestamp);
            latestChoiceByPrefix.merge(key(b,a,prefix),timestamp,Math::max);
        } else choiceTimes.remove(k); // Undo clears the latest token's recent preference.
    }
    public synchronized Rejection learnRejection(String shownPrefix,String candidate,String prev,String prev2) {
        String prefix=norm(shownPrefix),word=norm(candidate),a=norm(prev),b=norm(prev2);
        if(prefix.length()<2 || !word.startsWith(prefix) || word.length()==prefix.length())return null;
        if(!a.isEmpty()||!b.isEmpty())adjust(rejections,key(b,a,prefix,word),1);
        adjust(rejections,key("","",prefix,word),1);
        return new Rejection(word,a,b,prefix);
    }
    public synchronized void undo(Event e) {
        if(e==null)return;
        cachedLegacyOpenings=null;invalidateSubjectTerms();
        Word w=words.get(e.word);
        commonPrefixCache.clear();
        if(w!=null){
            w.typed=Math.max(0,w.typed-1);
            if(e.selected)w.selected=Math.max(0,w.selected-1);
            if(w.lastUsedMs==e.timestamp)w.lastUsedMs=e.previousLastUsedMs;
            if(w.typed==0&&w.selected==0)learnedKeys.remove(e.word);
            if(w.typed==0 && w.selected==0 && w.baseRank==UNKNOWN_RANK){words.remove(e.word);indexDirty=true;}
        }
        if(!e.previous.isEmpty()) {
            PersonalNextWords.undoLast(recentByPrevious.get(e.previous),e.word,e.oldestEvicted);
            adjust(pairs,key(e.previous,e.word),-1);
            adjustSources(pairSources,key(e.previous,e.word),get(pairs,key(e.previous,e.word)),e.selected,-1);
            if(get(pairs,key(e.previous,e.word))==0) {
                Set<String> after=nextByPrevious.get(e.previous);
                if(after!=null)after.remove(e.word);
            }
        }
        if(!e.beforePrevious.isEmpty()&&!e.previous.isEmpty()) {
            PersonalNextWords.undoLast(recentByPrevious.get(recentContextKey(e.beforePrevious,e.previous)),
                e.word,e.oldestContextEvicted);
            adjust(triples,key(e.beforePrevious,e.previous,e.word),-1);
            adjustSources(tripleSources,key(e.beforePrevious,e.previous,e.word),
                get(triples,key(e.beforePrevious,e.previous,e.word)),e.selected,-1);
            if(!e.selected)invalidateDiagnosticProfile(e.beforePrevious,e.previous,e.word);
            adjust(pairWithContext,key(e.previous,e.word),-1);
            if(get(triples,key(e.beforePrevious,e.previous,e.word))==0) {
                Set<String> after=nextByTwoPrevious.get(key(e.beforePrevious,e.previous));
                if(after!=null)after.remove(e.word);
            }
        }
        if(e.selected&&!e.prefix.isEmpty())updateChoices(e.beforePrevious,e.previous,e.prefix,e.word,-1,0);
    }
    public synchronized void restoreWord(String surface,int typed,int selected) {
        restoreWord(surface,typed,selected,0);
    }
    public synchronized void restoreWord(String surface,int typed,int selected,long lastUsedMs) {
        cachedLegacyOpenings=null;
        if(!PersonalNextWords.valid(surface))return;
        invalidateSubjectTerms();
        String k=norm(surface);
        Word w=words.get(k);
        if(w==null){w=new Word(surface);words.put(k,w);indexDirty=true;}
        commonPrefixCache.clear();
        w.surface=surface;w.typed=Math.max(0,Math.max(typed,selected));w.selected=Math.max(0,selected);
        w.lastUsedMs=Math.max(0,lastUsedMs);
        if(w.typed>0||w.selected>0)learnedKeys.add(k);else learnedKeys.remove(k);
    }
    public synchronized void restorePair(String a,String word,int count) {
        restorePair(a,word,count,0,0);
    }
    synchronized void restorePair(String a,String word,int count,int manual,int selected) {
        cachedLegacyOpenings=null;
        if(count>0 && PersonalNextWords.valid(word)){
            if(SENTENCE_START.equals(a))invalidateSubjectTerms();
            pairs.put(key(a,word),count);rememberNext(a,"",word);
            setSources(pairSources,key(a,word),count,manual,selected);
        }
    }
    public synchronized void restoreRecent(String previous,String serialized) {
        cachedLegacyOpenings=null;
        if(previous==null||previous.isEmpty())return;
        java.util.ArrayDeque<String> tokens=PersonalNextWords.decode(serialized);
        if(!tokens.isEmpty())recentByPrevious.put(norm(previous),tokens);
    }
    public synchronized void restoreTriple(String b,String a,String word,int count) {
        restoreTriple(b,a,word,count,0,0);
    }
    synchronized void restoreTriple(String b,String a,String word,int count,int manual,int selected) {
        if(count<=0 || !PersonalNextWords.valid(word))return;
        Integer old=triples.put(key(b,a,word),count);
        setSources(tripleSources,key(b,a,word),count,manual,selected);
        invalidateDiagnosticProfile(b,a,word);
        adjust(pairWithContext,key(a,word),count-(old==null?0:old));
        rememberNext(a,b,word);
    }
    public synchronized void restoreChoice(String b,String a,String prefix,String word,int count) {
        restoreChoice(b,a,prefix,word,count,0);
    }
    public synchronized void restoreChoice(String b,String a,String prefix,String word,int count,long lastSeenMs) {
        if(count>0) {
            String k=key(b,a,prefix,word);
            choices.put(k,count);
            if(lastSeenMs>0) {
                choiceTimes.put(k,lastSeenMs);
                latestChoiceByPrefix.merge(key(b,a,prefix),lastSeenMs,Math::max);
            }
        }
    }
    public synchronized void restoreRejection(String b,String a,String prefix,String word,int count) {
        if(count>0)rejections.put(key(b,a,prefix,word),count);
    }
    private void ensureIndex() {
        if(!indexDirty)return;
        sortedKeys=new ArrayList<>(words.keySet());
        Collections.sort(sortedKeys);
        commonPrefixCache.clear();
        indexDirty=false;
    }
    /** Build expensive dictionary and short-prefix indexes off the UI thread. */
    public synchronized void prepareForUse() {
        ensureIndex();
        for(String common:new String[]{"a","i","h","w","s","d","t","e","m","g","b",
            "sch","ha","ich","wo","ge","he","un"})shortPrefixCandidates(common);
    }

    /** Reset private learning without dropping the bundled base dictionary. */
    public synchronized void clearLearningData() {
        cachedLegacyOpenings=null;invalidateSubjectTerms();
        java.util.Iterator<Map.Entry<String,Word>> iter=words.entrySet().iterator();
        while(iter.hasNext()) {
            Word w=iter.next().getValue();
            if(w.baseRank==UNKNOWN_RANK)iter.remove();
            else {w.typed=0;w.selected=0;w.lastUsedMs=0;
                if(w.lexicalSurface!=null)w.surface=w.lexicalSurface;}
        }
        learnedKeys.clear();pairs.clear();triples.clear();pairSources.clear();tripleSources.clear();diagnosticTopicDiscounts=null;pairWithContext.clear();recentByPrevious.clear();choices.clear();choiceTimes.clear();
        latestChoiceByPrefix.clear();rejections.clear();nextByPrevious.clear();
        nextByTwoPrevious.clear();commonPrefixCache.clear();indexDirty=true;
    }
    private int indexAtOrAfter(String word) {
        int position=Collections.binarySearch(sortedKeys,word);
        return position>=0?position:-position-1;
    }
    private double shortcutPriority(String word) {
        Word w=words.get(word);
        if(w==null)return -1000;
        double base=w.baseRank==UNKNOWN_RANK?-10:18-1.9*Math.log1p(w.baseRank);
        return base+7*Math.log1p(w.typed)+9*Math.log1p(w.selected);
    }
    private List<String> shortPrefixCandidates(String prefix) {
        List<String> cached=commonPrefixCache.get(prefix);
        if(cached!=null)return cached;
        PriorityQueue<String> heap=new PriorityQueue<>(SHORTLIST_SIZE+1,
            (a,b)->{
                int c=Double.compare(shortcutPriority(a),shortcutPriority(b));
                return c!=0?c:b.compareTo(a);
            });
        for(int i=indexAtOrAfter(prefix);i<sortedKeys.size();i++) {
            String word=sortedKeys.get(i);
            if(!word.startsWith(prefix))break;
            if(heap.size()<SHORTLIST_SIZE)heap.add(word);
            else {
                String weakest=heap.peek();
                if(shortcutPriority(word)>shortcutPriority(weakest)){
                    heap.poll();heap.add(word);
                }
            }
        }
        List<String> best=new ArrayList<>(heap);
        best.sort((a,b)->{
            int c=Double.compare(shortcutPriority(b),shortcutPriority(a));
            return c!=0?c:a.compareTo(b);
        });
        if(commonPrefixCache.size()>=128)commonPrefixCache.clear();
        commonPrefixCache.put(prefix,best);
        return best;
    }

    // Frequent words such as "to" join many unrelated constructions. A word
    // observed exclusively in a different construction needs fresh evidence.
    private boolean onlyOtherContext(String a,String b,String word,int pair,int triple) {
        Word previous=words.get(a);
        return !b.isEmpty() && triple==0 && pair>0 && previous!=null &&
            previous.baseRank<120 && get(pairWithContext,key(a,word))>=pair;
    }

    /**
     * Strict personal-history priority. If the previous word has confirmed
     * continuations matching the user's typed prefix, use ONLY those words.
     * Generic corpora and neural output are not allowed to overrule them.
     */
    private List<String> personalNext(String rawPrefix,String previous,
                                      String beforePrevious,String language,boolean wholePhrase,int limit) {
        String a=norm(previous),b=norm(beforePrevious),prefix=norm(rawPrefix);
        if(a.isEmpty()&&b.isEmpty())a=SENTENCE_START;
        if(a.isEmpty())return Collections.emptyList();
        Set<String> successors=nextByPrevious.get(a);
        if(successors==null||successors.isEmpty())return Collections.emptyList();
        // A longer observed context wins; within that context use actual
        // lifetime counts. Stable lexical ties do not depend on recent taps.
        class Ranked {
            final String word;
            final int pair,triple;
            Ranked(String word,int pair,int triple){this.word=word;this.pair=pair;this.triple=triple;}
        }
        List<Ranked> results=new ArrayList<>(successors.size());
        for(String word:successors) {
            if(!word.startsWith(prefix))continue;
            int count=get(pairs,key(a,word));
            int match=get(triples,key(b,a,word));
            if(count<=0 || (wholePhrase && !b.isEmpty() && match==0) || onlyOtherContext(a,b,word,count,match))continue;
            results.add(new Ranked(word,count,match));
        }
        if(results.isEmpty())return Collections.emptyList();
        results.sort((x,y)->{
            int tier=Boolean.compare(y.triple>0,x.triple>0);
            if(tier!=0)return tier;
            int count=x.triple>0?Integer.compare(y.triple,x.triple):Integer.compare(y.pair,x.pair);
            return count!=0?count:x.word.compareTo(y.word);
        });
        List<String> out=new ArrayList<>(Math.min(limit,results.size()));
        for(int i=0;i<results.size() && out.size()<limit;i++) {
            String token=results.get(i).word;
            Word w=words.get(token);
            // Store the exact form the user typed for personal history, but
            // never reuse sentence-initial case as the spelling of a common
            // word in the middle of an unrelated sentence. The language's
            // baseline lexicon supplies canonical case for known vocabulary.
            String spelling=token;
            if(w!=null) {
                spelling=w.surface==null?token:w.surface;
                if("en".equals(language) && w.englishSurface!=null)
                    spelling=w.englishSurface;
                else if("de".equals(language) && w.germanSurface!=null)
                    spelling=w.germanSurface;
            }
            out.add(caseMatched(spelling,rawPrefix));
        }
        return out;
    }

    /**
     * Earlier app versions recorded personal words and adjacent word pairs,
     * but never marked which ones began a sentence. Reuse that REAL historical
     * material at an untouched field rather than generating corpus phrases or
     * leaving the suggestion bar empty. Each candidate must have been typed,
     * selected, or observed as the first word of an actual adjacent pair.
     */
    private List<String> personalOpeningBackfill(List<String> confirmedStarts,int limit) {
        // Explicitly observed starts rank first. Earlier recorded words and
        // adjacent pairs can fill remaining slots, but can never outrank a
        // confirmed sentence beginning or fabricate an unobserved phrase.
        if(confirmedStarts.size()>=limit)return new ArrayList<>(confirmedStarts.subList(0,limit));
        if(cachedLegacyOpenings!=null)
            return new ArrayList<>(cachedLegacyOpenings.subList(0,Math.min(limit,cachedLegacyOpenings.size())));
        Map<String,Integer> outgoing=new HashMap<>();
        for(Map.Entry<String,Integer> item:pairs.entrySet()) {
            String path=item.getKey();
            int divider=path.indexOf('\u0001');
            if(divider<=0 || item.getValue()<=0)continue;
            String preceding=path.substring(0,divider);
            if(preceding.equals(SENTENCE_START) || !PersonalNextWords.valid(preceding))continue;
            outgoing.merge(preceding,item.getValue(),Integer::sum);
        }
        class PersonalCandidate {
            final String normalized,display;
            final double score;
            PersonalCandidate(String normalized,String display,double score) {
                this.normalized=normalized;this.display=display;this.score=score;
            }
        }
        java.util.List<PersonalCandidate> choices=new ArrayList<>();
        for(Map.Entry<String,Word> item:words.entrySet()) {
            String token=item.getKey();
            Word record=item.getValue();
            int transitions=outgoing.getOrDefault(token,0);
            if(!PersonalNextWords.valid(token))continue;
            if(record.typed<=0 && record.selected<=0 && transitions<=0)continue;
            String surface=record.surface==null?token:record.surface;
            // The inclusive total already contains accepted suggestions.
            double score=Math.max(Math.max(record.typed,record.selected),transitions);
            choices.add(new PersonalCandidate(token,surface,score));
        }
        // A legacy pair is itself a confirmed observation even if the old
        // word table has no entry for the preceding word.
        for(Map.Entry<String,Integer> entry:outgoing.entrySet()) {
            if(words.containsKey(entry.getKey()))continue;
            String token=entry.getKey();
            choices.add(new PersonalCandidate(token,token,entry.getValue()));
        }
        choices.sort((left,right) -> {
            int order=Double.compare(right.score,left.score);
            return order!=0?order:left.normalized.compareTo(right.normalized);
        });
        java.util.List<String> result=new ArrayList<>(6);
        java.util.Set<String> seen=new HashSet<>();
        for(String entry:confirmedStarts) {
            if(seen.add(norm(entry)))result.add(entry);
        }
        for(PersonalCandidate entry:choices) {
            if(result.size()>=6)break;
            if(seen.add(entry.normalized))result.add(entry.display);
        }
        cachedLegacyOpenings=Collections.unmodifiableList(result);
        return new ArrayList<>(result.subList(0,Math.min(limit,result.size())));
    }

    /** Whether the owner has used a matching continuation after this word. */
    public synchronized boolean hasPersonalNext(String rawPrefix,String previous) {
        String a=norm(previous),prefix=norm(rawPrefix);
        if(a.isEmpty())a=SENTENCE_START;
        Set<String> successors=nextByPrevious.get(a);
        if(successors==null)return false;
        for(String word:successors)
            if(word.startsWith(prefix) && get(pairs,key(a,word))>0)return true;
        return false;
    }

    /** A learned pair after another word must have been observed as one triple. */
    public synchronized List<String> personalPhraseNext(TextContext following,String language) {
        return personalNext("",following.previous,following.beforePrevious,language,true,3);
    }

    /** Precisely observed personal ranking, without model or generic filler. */
    public synchronized List<String> predictPersonal(String rawPrefix,String prev,String prev2,
                                                     String language) {
        return predictPersonal(rawPrefix,prev,prev2,language,3);
    }
    /** Six-slot UI preserves the same personal-first ranking as the old three-slot API. */
    public synchronized List<String> predictPersonal(String rawPrefix,String prev,String prev2,
                                                     String language,int limit) {
        limit=Math.max(0,Math.min(6,limit));
        if(limit==0)return Collections.emptyList();
        boolean opening=norm(rawPrefix).isEmpty() && norm(prev).isEmpty() && norm(prev2).isEmpty();
        // Cache always uses the complete six-start evidence set, regardless of
        // which legacy three-slot overload was called earlier.
        List<String> personal=personalNext(rawPrefix,prev,prev2,language,false,opening?6:limit);
        if(opening)return personalOpeningBackfill(personal,limit);
        if(!norm(rawPrefix).isEmpty()&&personal.size()<limit) {
            // Complete a typed prefix from observed usage before generic
            // dictionaries, even if this particular context is new.
            String prefix=norm(rawPrefix);
            List<String> observed=new ArrayList<>();
            Set<String> used=new HashSet<>();
            for(String x:personal)used.add(norm(x));
            // The learned vocabulary is already a sorted NavigableSet.
            // Start at the prefix, and stop at its first nonmatching key.
            for(String x:learnedKeys.tailSet(prefix,true)){
                if(!x.startsWith(prefix))break;
                if(used.contains(x))continue;
                Word record=words.get(x);
                if(record!=null&&Math.max(record.typed,record.selected)>0)observed.add(x);
            }
            observed.sort((x,y)->{
                Word a=words.get(x),b=words.get(y);
                int c=Integer.compare(Math.max(b.typed,b.selected),Math.max(a.typed,a.selected));
                return c!=0?c:x.compareTo(y);
            });
            List<String> result=new ArrayList<>(personal);
            for(String x:observed){
                if(result.size()>=limit)break;
                Word record=words.get(x);
                result.add(caseMatched(record.surface==null?x:record.surface,rawPrefix));
            }
            return result;
        }
        return personal;
    }
    /** Observed topic vocabulary, without invented
     * historical sentences or model-score bonuses. */
    synchronized List<String> subjectTerms(String language){
        // Keep the original ranking and returned-list ownership. Only the
        // two actual language routes are cached; any other input retains
        // the original computation.
        if("en".equals(language)){
            if(englishSubjectTerms==null)englishSubjectTerms=computeSubjectTerms(language);
            return new ArrayList<>(englishSubjectTerms);
        }
        if("de".equals(language)){
            if(germanSubjectTerms==null)germanSubjectTerms=computeSubjectTerms(language);
            return new ArrayList<>(germanSubjectTerms);
        }
        return computeSubjectTerms(language);
    }
    private List<String> computeSubjectTerms(String language){
        Map<String,Integer> diagnostic=diagnosticTopicDiscounts();
        Map<String,Double> scores=new HashMap<>();
        Map<String,String> forms=new HashMap<>();
        for(String k:learnedKeys){
            Word w=words.get(k);
            int manual=w==null?0:Math.max(0,w.typed-w.selected-diagnostic.getOrDefault(k,0));
            // Bare numbers are valid confirmed words and prefix candidates,
            // but never independent lexical topics for another message.
            if(manual<2||k.length()<4||!k.codePoints().anyMatch(Character::isLetter)||
                !PersonalNextWords.valid(w.surface)||w.surface.length()>32)continue;
            int rank="de".equals(language)?w.deRank:w.enRank;
            double signal=signal(k);
            if(rank<500||("de".equals(language)&&signal>.5)||("en".equals(language)&&signal<-.5))continue;
            if(get(pairs,key(SENTENCE_START,k))>=manual*.35)continue;
            String form=w.surface;
            if("de".equals(language)){
                if(w.germanSurface!=null)form=w.germanSurface;
                if(!Character.isUpperCase(form.codePointAt(0)))continue;
            }else if(w.englishSurface!=null)form=w.englishSurface;
            double rare=Math.min(2.0,Math.log1p(rank/500.0));
            scores.put(k,Math.log1p(manual)*rare);
            forms.put(k,form);
        }
        List<String> keys=new ArrayList<>(scores.keySet());
        keys.sort((a,b)->{int c=Double.compare(scores.get(b),scores.get(a));return c!=0?c:a.compareTo(b);});
        List<String> result=new ArrayList<>();
        for(String k:keys){
            if(result.size()>=4)break;
            if(result.stream().anyMatch(x->norm(x).startsWith(k)&&norm(x).length()-k.length()<=2||
                k.startsWith(norm(x))&&k.length()-norm(x).length()<=2))continue;
            result.add(forms.get(k));
        }
        return result;
    }
    /** A bounded snapshot of real observations for the LLM prompt. Never
     * expose generic dictionary entries as personal statistics. */
    synchronized List<GemmaPrompt.Evidence> gemmaEvidence(String rawPrefix,String prev,
                                                        String prev2,String language) {
        String prefix=norm(rawPrefix),a=norm(prev),b=norm(prev2);
        String previous=a.isEmpty()&&b.isEmpty()?SENTENCE_START:a;
        Map<String,Double> recency=PersonalNextWords.recentShares(recentByPrevious.get(previous));
        Map<String,Double> exactRecency=b.isEmpty()?Collections.emptyMap():
            PersonalNextWords.recentShares(recentByPrevious.get(recentContextKey(b,previous)));
        LinkedHashMap<String,GemmaPrompt.Evidence> out=new LinkedHashMap<>();
        java.util.function.Consumer<String> add=word->{
            String key=norm(word);Word w=words.get(key);
            int pair=get(pairs,key(previous,key)),triple=get(triples,key(b,previous,key));
            if((w==null||w.typed<=0&&w.selected<=0)&&pair<=0&&triple<=0)return;
            String surface=w!=null&&w.surface!=null?w.surface:word;
            if(!PersonalNextWords.valid(surface))return;
            int choice=get(choices,key(b,previous,prefix,key))+get(choices,key("","",prefix,key));
            Sources ps=pairSources.getOrDefault(key(previous,key),UNKNOWN_SOURCE);
            Sources ts=tripleSources.getOrDefault(key(b,previous,key),UNKNOWN_SOURCE);
            out.putIfAbsent(key,new GemmaPrompt.Evidence(surface,w==null?0:w.typed,
                w==null?0:w.selected,pair,triple,choice,
                (triple>0?exactRecency:recency).getOrDefault(key,0.0),
                ps.manual,ps.selected,ts.manual,ts.selected));
        };
        // Same ordering as the six actual personal slots, including old DB
        // opening backfill. Additional exact prefix matches supply evidence
        // for project names which have not followed this particular context.
        for(String word:predictPersonal(rawPrefix,prev,prev2,language,6))add.accept(word);
        if(!prefix.isEmpty()&&out.size()<GemmaPrompt.MAX_HISTORY){
            List<String> matches=new ArrayList<>();
            for(String word:learnedKeys.tailSet(prefix,true)){
                if(!word.startsWith(prefix))break;
                matches.add(word);
            }
            matches.sort((x,y)->{
                Word wx=words.get(x),wy=words.get(y);
                double sx=shortcutPriority(x)+recencyBonus(wx.lastUsedMs,5);
                double sy=shortcutPriority(y)+recencyBonus(wy.lastUsedMs,5);
                int c=Double.compare(sy,sx);return c==0?x.compareTo(y):c;
            });
            for(String word:matches){
                if(out.size()>=GemmaPrompt.MAX_HISTORY)break;
                add.accept(word);
            }
        }
        return new ArrayList<>(out.values());
    }

    /** Observed exact-context continuations, independently of the upper
     * row and active fragment. With two preceding words, do not pass off
     * a different construction's bigram as an observed trigram. */
    synchronized List<GemmaPrompt.Evidence> observedContextHistory(String prev,String prev2,int limit){
        limit=Math.max(0,Math.min(12,limit));if(limit==0)return Collections.emptyList();
        String a=norm(prev),b=norm(prev2);
        if(a.isEmpty()&&b.isEmpty())a=SENTENCE_START;
        if(a.isEmpty())return Collections.emptyList();
        Set<String> next=b.isEmpty()?nextByPrevious.get(a):nextByTwoPrevious.get(key(b,a));
        if(next==null||next.isEmpty())return Collections.emptyList();
        Map<String,Double> recent=PersonalNextWords.recentShares(recentByPrevious.get(b.isEmpty()?a:recentContextKey(b,a)));
        List<GemmaPrompt.Evidence> result=new ArrayList<>();
        for(String k:next){
            int pair=get(pairs,key(a,k)),triple=get(triples,key(b,a,k));
            if((b.isEmpty()?pair:triple)<=0)continue;
            Word w=words.get(k);String surface=w==null?k:w.surface;
            if(!PersonalNextWords.valid(surface))continue;
            Sources ps=pairSources.getOrDefault(key(a,k),UNKNOWN_SOURCE);
            Sources ts=tripleSources.getOrDefault(key(b,a,k),UNKNOWN_SOURCE);
            result.add(new GemmaPrompt.Evidence(surface,w==null?0:w.typed,w==null?0:w.selected,
                pair,triple,0,recent.getOrDefault(k,0.0),ps.manual,ps.selected,ts.manual,ts.selected));
        }
        result.sort((x,y)->{int c=Integer.compare(y.contextualCount(),x.contextualCount());
            return c!=0?c:norm(x.word).compareTo(norm(y.word));});
        return new ArrayList<>(result.subList(0,Math.min(limit,result.size())));
    }

    /** Bounded dictionary lookup for one inserted/deleted/substituted or
     * transposed character anywhere in the active fragment, including its
     * first letter. Only real dictionary/personal spellings may be corrected. */
    synchronized List<String> gemmaSpellingCandidates(String rawPrefix,String prev,
                                                      String prev2,String language,int limit) {
        String p=norm(rawPrefix),a=norm(prev),b=norm(prev2);
        if(p.length()<3||p.length()>24||limit<=0)return Collections.emptyList();
        ensureIndex();
        Set<String> variants=new HashSet<>();
        final String alphabet="abcdefghijklmnopqrstuvwxyzäöüßéèêáàçíóúñ0123456789";
        for(int i=0;i<p.length();i++){
            String left=p.substring(0,i),right=p.substring(i+1);
            variants.add(left+right);
            if(i+1<p.length())variants.add(left+p.charAt(i+1)+p.charAt(i)+p.substring(i+2));
            for(int j=0;j<alphabet.length();j++){
                char ch=alphabet.charAt(j);
                if(ch!=p.charAt(i))variants.add(left+ch+right);
                variants.add(left+ch+p.substring(i));
            }
        }
        Set<String> found=new HashSet<>();
        for(String variant:variants){
            if(variant.length()<2)continue;
            int examined=0;
            for(int i=indexAtOrAfter(variant);i<sortedKeys.size()&&examined<32;i++,examined++){
                String word=sortedKeys.get(i);
                if(!word.startsWith(variant))break;
                if(!word.startsWith(p)&&languageCompatible(word,words.get(word),language)&&
                    oneEditFromPrefix(p,word))found.add(word);
            }
        }
        List<String> ranked=new ArrayList<>(found);
        java.util.function.ToDoubleFunction<String> score=word->shortcutPriority(word)
            +12*Math.log1p(get(pairs,key(a,word)))+18*Math.log1p(get(triples,key(b,a,word)));
        // Each candidate's score is deterministic under this synchronized
        // method. Avoid recomputing context map lookups and logarithms for
        // every comparator call in the sort.
        Map<String,Double> scores=new HashMap<>();
        for(String word:ranked)scores.put(word,score.applyAsDouble(word));
        ranked.sort((x,y)->{int c=Double.compare(scores.get(y),scores.get(x));
            return c==0?x.compareTo(y):c;});
        List<String> result=new ArrayList<>();
        for(String word:ranked){
            if(result.size()>=limit)break;
            Word w=words.get(word);String surface=w.surface;
            if("de".equals(language)&&w.germanSurface!=null)surface=w.germanSurface;
            else if("en".equals(language)&&w.englishSurface!=null)surface=w.englishSurface;
            result.add(caseMatched(surface,rawPrefix));
        }
        return result;
    }

    public synchronized List<String> predict(String rawPrefix,String prev,String prev2) {
        return predict(rawPrefix,prev,prev2,Collections.emptyMap());
    }

    /** Neural scores are optional, async-only and never stored in personal history. */
    public synchronized List<String> predict(String rawPrefix,String prev,String prev2,
                                             Map<String,Double> neuralScores) {
        return predict(rawPrefix,prev,prev2,neuralScores,"");
    }
    public synchronized List<String> predict(String rawPrefix,String prev,String prev2,
                                             Map<String,Double> neuralScores,String language) {
        return predict(rawPrefix,prev,prev2,neuralScores,language,3);
    }
    public synchronized List<String> predict(String rawPrefix,String prev,String prev2,
                                             Map<String,Double> neuralScores,String language,int limit) {
        limit=Math.max(0,Math.min(6,limit));
        if(limit==0)return Collections.emptyList();
        String prefix=norm(rawPrefix),a=norm(prev),b=norm(prev2);
        // This is the ordering rule, not another additive feature. No generic
        // model may reorder or replace previously confirmed next-word choices.
        List<String> personal=predictPersonal(rawPrefix,a,b,language,limit);
        // Real user history always occupies the earliest positions, but does
        // not force the other two buttons to remain blank. Contextual model
        // candidates fill those gaps; they are NOT learned unless selected.
        if(personal.size()>=limit)return personal;
        Map<String,Double> generic=new HashMap<>();
        if(baseline!=null)generic.putAll(baseline.candidates(prefix,a,b,language));
        if(neuralScores!=null)for(Map.Entry<String,Double> e:neuralScores.entrySet()) {
            String word=norm(e.getKey());
            if(PersonalNextWords.valid(e.getKey()) && word.startsWith(prefix) && e.getValue()!=null && e.getValue()>0)
                generic.merge(word,e.getValue(),Double::sum);
        }
        if(prefix.isEmpty()&&a.isEmpty()&&generic.isEmpty())return personal;
        Scored[] best=new Scored[limit];
        double englishBias=languageBias(a,b);
        int exact=0;
        if(prefix.isEmpty()) {
            // Only words actually observed after this context are candidates.
            Set<String> next=new HashSet<>(nextByPrevious.getOrDefault(a,Collections.emptySet()));
            next.addAll(nextByTwoPrevious.getOrDefault(key(b,a),Collections.emptySet()));
            next.addAll(generic.keySet());
            for(String form:next) {
                Word word=words.get(form);
                if(word==null)word=new Word(form);
                if(!languageCompatible(form,word,language))continue;
                offer(best,form,word,a,b,prefix,rawPrefix,englishBias,0,
                    generic.getOrDefault(form,0.0));
            }
        } else {
            ensureIndex();
            Set<String> visited=new HashSet<>();
            if(prefix.length()<=3) {
                for(String word:shortPrefixCandidates(prefix)) {
                    Word value=words.get(word);
                    if(!languageCompatible(word,value,language))continue;
                    exact++;visited.add(word);
                    offer(best,word,value,a,b,prefix,rawPrefix,englishBias,0,
                        generic.getOrDefault(word,0.0));
                }
            } else {
                for(int i=indexAtOrAfter(prefix);i<sortedKeys.size();i++) {
                    String word=sortedKeys.get(i);
                    if(!word.startsWith(prefix))break;
                    Word value=words.get(word);
                    if(!languageCompatible(word,value,language))continue;
                    exact++;visited.add(word);
                    offer(best,word,value,a,b,prefix,rawPrefix,englishBias,0,
                        generic.getOrDefault(word,0.0));
                }
            }
            // Always include words used in this personal context even if they
            // are too rare to reach the global short-prefix shortlist.
            Set<String> contextual=nextByPrevious.getOrDefault(a,Collections.emptySet());
            for(String word:contextual)if(word.startsWith(prefix)&&visited.add(word)) {
                Word learned=words.get(word);
                if(learned!=null && languageCompatible(word,learned,language))
                    offer(best,word,learned,a,b,prefix,rawPrefix,englishBias,0,
                    generic.getOrDefault(word,0.0));
            }
            for(String word:nextByTwoPrevious.getOrDefault(key(b,a),Collections.emptySet()))
                if(word.startsWith(prefix)&&visited.add(word)) {
                    Word learned=words.get(word);
                    if(learned!=null && languageCompatible(word,learned,language))
                    offer(best,word,learned,a,b,prefix,rawPrefix,englishBias,0,
                        generic.getOrDefault(word,0.0));
                }
            for(Map.Entry<String,Double> entry:generic.entrySet()) {
                String word=entry.getKey();
                if(word.startsWith(prefix)&&visited.add(word)) {
                    Word w=words.get(word);
                    if(!languageCompatible(word,w,language))continue;
                    offer(best,word,w==null?new Word(word):w,a,b,prefix,rawPrefix,
                        englishBias,0,entry.getValue());
                }
            }
        }
        // Typo recovery uses a nearby common prefix and a hard candidate cap.
        // Long gibberish prefixes must not cause unbounded allocations or GC.
        if(exact<3 && prefix.length()>=3 && prefix.length()<=13) {
            int common=prefix.length()>=5?prefix.length()-3:Math.min(2,prefix.length()-1);
            String shared=prefix.substring(0,common);
            int scanned=0,offered=0;
            for(int i=indexAtOrAfter(shared);i<sortedKeys.size() && scanned<500;i++) {
                String form=sortedKeys.get(i);
                if(!form.startsWith(shared))break;
                scanned++;
                if(form.startsWith(prefix)||form.length()<prefix.length()-1)continue;
                if(!languageCompatible(form,words.get(form),language))continue;
                if(oneEditFromPrefix(prefix,form)) {
                    offer(best,form,words.get(form),a,b,prefix,rawPrefix,englishBias,-14,
                        generic.getOrDefault(form,0.0));
                    if(++offered>=12)break;
                }
            }
        }
        List<String> out=new ArrayList<>(3);
        for(Scored item:best)if(item!=null)out.add(item.output);
        // No invented fallback: keep a slot available for useful controls
        // when the actual models have fewer than three credible candidates.
        List<String> ranked=SuggestionMixer.merge(personal,out,limit,rawPrefix);
        if(prefix.length()>=2 && personal.size()<limit)
            includeCustomCompletion(ranked,rawPrefix,prefix,limit);
        return ranked;
    }

    /** Keep an actual user-coined spelling reachable even in a different sentence. */
    private void includeCustomCompletion(List<String> ranked,String rawPrefix,String prefix,int limit) {
        for(String shown:ranked) {
            Word w=words.get(norm(shown));
            if(w!=null && w.baseRank==UNKNOWN_RANK && (w.typed>0||w.selected>0) &&
                norm(shown).startsWith(prefix))return;
        }
        Word best=null;
        for(String key:learnedKeys.tailSet(prefix,true)) {
            if(!key.startsWith(prefix))break;
            Word w=words.get(key);
            if(w.baseRank!=UNKNOWN_RANK)continue;
            int uses=w.typed+w.selected;
            if(best==null || uses>best.typed+best.selected ||
                (uses==best.typed+best.selected && w.lastUsedMs>best.lastUsedMs))best=w;
        }
        if(best==null)return;
        String value=caseMatched(best.surface,rawPrefix);
        if(ranked.size()<limit)ranked.add(value);else ranked.set(limit-1,value);
    }
    private static double recencyBonus(long lastSeenMs,double strength) {
        if(lastSeenMs<=0)return 0;
        long age=Math.max(0,System.currentTimeMillis()-lastSeenMs);
        // A new confirmed choice matters immediately; old preferences remain
        // represented in their exact occurrence counts instead of vanishing.
        double days=age/86_400_000.0;
        return strength/(1.0+days);
    }
    private double languageBias(String a,String b) {
        return signal(a)*1.2 + signal(b)*0.8;
    }
    /** Never offer dictionary-only German words in an English fallback. */
    private static final java.util.Set<String> INTERNATIONAL=
        java.util.Set.of("okay","ok","cool","internet","email","computer","app",
            "online","wifi","video","smartphone","software","chat","google","youtube");
    private boolean languageCompatible(String token,Word word,String language) {
        if(word==null || word.typed>0 || word.selected>0 || INTERNATIONAL.contains(token))return true;
        if("en".equals(language))
            return word.enRank!=UNKNOWN_RANK || word.deRank==UNKNOWN_RANK;
        if("de".equals(language))
            return word.deRank!=UNKNOWN_RANK || word.enRank==UNKNOWN_RANK;
        return true;
    }
    public synchronized boolean likelyEnglish(String rawPrefix,String previous,String beforePrevious) {
        String a=norm(previous),b=norm(beforePrevious);
        double bias=languageBias(a,b);
        if(bias < -0.35)return false;
        if(bias > 0.35)return true;
        if(rawPrefix!=null && rawPrefix.length()>=3) {
            String prefix=norm(rawPrefix);
            // Distinctive vocabulary is a useful signal in code-switched text.
            if(prefix.startsWith("sch")||prefix.startsWith("über")||
                prefix.startsWith("mö")||prefix.startsWith("dür"))return false;
        }
        return true;
    }
    /** Positive=English, negative=German; ambiguous shared words are neutral. */
    synchronized double signal(String token) {
        Word w=words.get(token);
        if(w==null || (w.enRank==UNKNOWN_RANK && w.deRank==UNKNOWN_RANK))return 0;
        if(w.enRank==UNKNOWN_RANK)return -1;
        if(w.deRank==UNKNOWN_RANK)return 1;
        // Shared vocabulary can have very different frequencies in each language.
        if((w.enRank+20L)*5 < w.deRank+20L)return 0.6;
        if((w.deRank+20L)*5 < w.enRank+20L)return -0.6;
        return 0;
    }
    private void offer(Scored[] best,String form,Word w,String a,String b,String prefix,String rawPrefix,double languageBias,double penalty,double genericScore) {
        int pair=get(pairs,key(a,form)),triple=get(triples,key(b,a,form));
        if(onlyOtherContext(a,b,form,pair,triple))pair=0;
        if(prefix.isEmpty() && pair==0 && triple==0 && genericScore<=0)return;
        double base=w.baseRank==UNKNOWN_RANK?0:Math.max(0,13-1.2*Math.log1p(w.baseRank));
        double preference=0;
        if(w.enRank!=UNKNOWN_RANK && w.deRank==UNKNOWN_RANK)preference=1;
        else if(w.deRank!=UNKNOWN_RANK && w.enRank==UNKNOWN_RANK)preference=-1;
        else if(w.enRank!=UNKNOWN_RANK && w.deRank!=UNKNOWN_RANK) {
            // "help" can appear in both corpora but is chiefly English; a
            // binary language-membership check incorrectly neutralizes it.
            preference=Math.max(-1,Math.min(1,
                Math.log((w.deRank+10.0)/(w.enRank+10.0))/2.5));
        }
        double contextLanguage=5*languageBias*preference*(0.2+0.8*Math.min(1,base/13));
        int contextualChoice=get(choices,key(b,a,prefix,form));
        if(a.isEmpty()&&b.isEmpty())contextualChoice=0; // Global choice counted separately.
        int contextualReject=get(rejections,key(b,a,prefix,form));
        if(a.isEmpty()&&b.isEmpty())contextualReject=0;
        String globalPrefix=key("","",prefix);
        String currentPrefix=key(b,a,prefix);
        long globalLast=choiceTimes.getOrDefault(key("","",prefix,form),0L);
        long contextualLast=choiceTimes.getOrDefault(key(b,a,prefix,form),0L);
        double latestPreference=(globalLast>0 && globalLast==latestChoiceByPrefix.getOrDefault(globalPrefix,0L))
            ?recencyBonus(globalLast,14):0;
        if(!a.isEmpty()||!b.isEmpty()) {
            if(contextualLast>0 && contextualLast==latestChoiceByPrefix.getOrDefault(currentPrefix,0L))
                latestPreference+=recencyBonus(contextualLast,9);
        }
        // Global popularity helps complete a typed prefix. For the next word,
        // the sentence supplies much stronger evidence than dictionary rank.
        double globalWeight=prefix.isEmpty() && !a.isEmpty()?0.15:1.0;
        double score=genericScore+globalWeight*(base+contextLanguage+6*Math.log1p(w.typed)
            +6*Math.log1p(w.selected)+recencyBonus(w.lastUsedMs,5))
            +latestPreference
            +12*Math.log1p(pair)+18*Math.log1p(triple)
            +19*Math.log1p(contextualChoice)
            +9*Math.log1p(get(choices,key("","",prefix,form)))
            +recencyBonus(choiceTimes.getOrDefault(key("","",prefix,form),0L),14)
            +(a.isEmpty()&&b.isEmpty()?0:recencyBonus(choiceTimes.getOrDefault(key(b,a,prefix,form),0L),8))
            -10*Math.log1p(contextualReject)
            -5*Math.log1p(get(rejections,key("","",prefix,form)))
            +(form.equals(prefix)?2:0)+penalty;
        String canonical=w.lexicalSurface!=null ? w.lexicalSurface : w.surface;
        // Custom names with internal capitals remain intact after repeated use.
        if(w.typed>2 && w.surface!=null && w.surface.length()>1 &&
            !w.surface.equals(w.surface.toLowerCase(Locale.GERMAN)) &&
            !w.surface.equals(w.surface.substring(0,1).toUpperCase(Locale.GERMAN)+
                w.surface.substring(1).toLowerCase(Locale.GERMAN))) canonical=w.surface;
        String output=caseMatched(canonical,rawPrefix);
        Scored candidate=new Scored(output,score);
        for(int i=0;i<best.length;i++) {
            if(best[i]==null || candidate.score>best[i].score ||
                (candidate.score==best[i].score && candidate.output.compareToIgnoreCase(best[i].output)<0)) {
                for(int j=best.length-1;j>i;j--)best[j]=best[j-1];
                best[i]=candidate;return;
            }
        }
    }
    static String caseMatched(String surface,String rawPrefix) {
        return WordCase.matchPrefix(surface,rawPrefix);
    }
    private static boolean oneEditFromPrefix(String prefix,String word) {
        int n=prefix.length();
        for(int length=Math.max(1,n-1);length<=Math.min(word.length(),n+1);length++) {
            if(editDistanceWithinOne(prefix,word.substring(0,length)))return true;
        }
        return false;
    }
    private static boolean editDistanceWithinOne(String a,String b) {
        if(Math.abs(a.length()-b.length())>1)return false;
        int i=0,j=0,errors=0;
        while(i<a.length()&&j<b.length()) {
            if(a.charAt(i)==b.charAt(j)){i++;j++;continue;}
            if(++errors>1)return false;
            if(a.length()>b.length())i++;
            else if(a.length()<b.length())j++;
            else if(i+1<a.length()&&j+1<b.length()&&a.charAt(i)==b.charAt(j+1)&&a.charAt(i+1)==b.charAt(j)) {i+=2;j+=2;}
            else {i++;j++;}
        }
        return errors+(i<a.length()?1:0)+(j<b.length()?1:0)<=1;
    }
}
