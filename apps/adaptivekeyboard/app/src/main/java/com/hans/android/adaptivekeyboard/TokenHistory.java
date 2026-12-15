package com.hans.android.adaptivekeyboard;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** Personal word transitions from confirmed input, including older database entries. */
public final class TokenHistory {
    public static final String START="<start>";
    private static final String SEP="\u001f";
    private static final int WINDOW=48;
    public static final class Event {
        public final String before,next,evicted;
        static final class DiskUndo {String evicted;}
        DiskUndo diskUndo=new DiskUndo();
        Event(String before,String next,String evicted) {
            this.before=before;this.next=next;this.evicted=evicted;
        }
    }
    private final Map<String,Map<String,Integer>> counts=new HashMap<>();
    private final Map<String,ArrayDeque<String>> recent=new HashMap<>();

    public static boolean valid(String token) {
        return PersonalNextWords.valid(token) || isSymbol(token);
    }
    /** Punctuation, currency, mathematical symbols and emoji are real typed tokens.
     * Keep whitespace and mixed word/mark garbage out of learning and prediction.
     */
    public static boolean isSymbol(String token) {
        if(token==null || token.isEmpty() || token.codePointCount(0,token.length())>12)
            return false;
        boolean symbol=false;
        for(int i=0;i<token.length();) {
            int cp=token.codePointAt(i);i+=Character.charCount(cp);
            if(Character.isWhitespace(cp) || Character.isSpaceChar(cp) ||
                Character.isISOControl(cp) || cp==0x1f || Character.isLetterOrDigit(cp))return false;
            int type=Character.getType(cp);
            switch(type) {
                case Character.DASH_PUNCTUATION:
                case Character.START_PUNCTUATION:
                case Character.END_PUNCTUATION:
                case Character.CONNECTOR_PUNCTUATION:
                case Character.OTHER_PUNCTUATION:
                case Character.INITIAL_QUOTE_PUNCTUATION:
                case Character.FINAL_QUOTE_PUNCTUATION:
                case Character.MATH_SYMBOL:
                case Character.CURRENCY_SYMBOL:
                case Character.MODIFIER_SYMBOL:
                case Character.OTHER_SYMBOL:
                    symbol=true;break;
                case Character.FORMAT: // Emoji joiners are allowed in a real symbol sequence.
                case Character.NON_SPACING_MARK:
                case Character.COMBINING_SPACING_MARK:
                    break;
                default:return false;
            }
        }
        return symbol;
    }
    public static String norm(String token) {return GrammarTokens.normalize(token);}
    /** Prefix and predecessor of the current word OR punctuation token. */
    public static final class Context {
        public final String previous,prefix;
        Context(String previous,String prefix) {this.previous=previous;this.prefix=prefix;}
    }
    public static Context context(String before) {
        String text=before==null?"":before;
        String prefix=GrammarTokens.activeSymbol(text);
        if(prefix.isEmpty())prefix=GrammarTokens.activeWord(text);
        String left=prefix.isEmpty()?text:text.substring(0,text.length()-prefix.length());
        String previous=GrammarTokens.lastToken(left);
        return new Context(previous.isEmpty()?START:previous,prefix);
    }
    public synchronized Event learn(String preceding,String current) {
        String a=norm(preceding),b=norm(current);
        if(a.isEmpty())a=START;
        if((!valid(a)&&!START.equals(a))||!valid(b))return null;
        counts.computeIfAbsent(a,k->new HashMap<>()).merge(b,1,Integer::sum);
        ArrayDeque<String> sequence=recent.computeIfAbsent(a,k->new ArrayDeque<>(WINDOW));
        String evicted=sequence.size()==WINDOW?sequence.removeFirst():null;
        sequence.addLast(b);
        return new Event(a,b,evicted);
    }
    synchronized Event replay(Event event){
        Event copy=learn(event.before,event.next);
        if(copy!=null)copy.diskUndo=event.diskUndo;
        return copy;
    }
    public synchronized void undo(Event event) {
        if(event==null)return;
        Map<String,Integer> next=counts.get(event.before);
        if(next!=null) {
            next.computeIfPresent(event.next,(k,v)->v>1?v-1:null);
            if(next.isEmpty())counts.remove(event.before);
        }
        ArrayDeque<String> sequence=recent.get(event.before);
        if(sequence!=null&&!sequence.isEmpty()&&sequence.peekLast().equals(event.next)) {
            sequence.removeLast();
            if(valid(event.evicted))sequence.addFirst(event.evicted);
        }
    }
    public synchronized void restore(String preceding,String token,int count) {
        if(count<=0||(!valid(preceding)&&!START.equals(preceding))||!valid(token))return;
        counts.computeIfAbsent(preceding,k->new HashMap<>()).put(token,count);
    }
    public synchronized void restoreRecent(String previous,String serialized) {
        if((!valid(previous)&&!START.equals(previous))||serialized==null)return;
        ArrayDeque<String> tokens=decode(serialized);
        if(!tokens.isEmpty())recent.put(previous,tokens);
    }
    public static ArrayDeque<String> decode(String serialized) {
        ArrayDeque<String> tokens=new ArrayDeque<>();
        if(serialized!=null && !serialized.isEmpty())for(String word:serialized.split(SEP,-1)) {
            if(!valid(word))continue;
            if(tokens.size()==WINDOW)tokens.removeFirst();
            tokens.addLast(word);
        }
        return tokens;
    }
    public static String encode(ArrayDeque<String> tokens) {
        return tokens==null?"":String.join(SEP,tokens);
    }
    public synchronized List<String> predict(String preceding,String rawPrefix,int limit) {
        return predict(preceding,rawPrefix,limit,word->true);
    }
    // Filter impossible insertions before the evidence-ranked slot budget.
    synchronized List<String> predict(String preceding,String rawPrefix,int limit,
                                      java.util.function.Predicate<String> allowed) {
        String a=norm(preceding),prefix=norm(rawPrefix);
        if(a.isEmpty())a=START;
        Map<String,Integer> next=counts.get(a);
        if(next==null||limit<=0)return Collections.emptyList();
        List<String> ranked=new ArrayList<>();
        for(Map.Entry<String,Integer> e:next.entrySet())
            if(e.getKey().startsWith(prefix) && e.getValue()>0&&allowed.test(e.getKey()))ranked.add(e.getKey());
        ranked.sort((x,y)->{
            int order=Integer.compare(next.get(y),next.get(x));
            return order!=0?order:x.compareTo(y);
        });
        return ranked.subList(0,Math.min(limit,ranked.size()));
    }
    /** The comma alone is not a lexical context. Global comma-to-word
     * counts conflate prose, numerical lists and unrelated languages.
     * Keep all stored observations and real symbol continuations; lexical
     * predictions across a comma come from the separate word pair/triple
     * model, which already retains the preceding words. */
    synchronized List<String> predictForEditor(String preceding,String rawPrefix,int limit,
                                               java.util.function.Predicate<String> allowed){
        return predictForEditor(preceding,rawPrefix,limit,false,allowed);
    }
    /** When the lexical ranker already owns this predecessor's words,
     * restrict to the symbols before taking the top-N. Otherwise frequent
     * lexical transitions consume the symbol budget and disappear later. */
    synchronized List<String> predictForEditor(String preceding,String rawPrefix,int limit,
                                               boolean lexicalRankerOwnsWords,
                                               java.util.function.Predicate<String> allowed){
        boolean symbolsOnly=lexicalRankerOwnsWords||",".equals(norm(preceding));
        return predict(preceding,rawPrefix,limit,
            word->(!symbolsOnly||isSymbol(word))&&allowed.test(word));
    }
    public synchronized List<String> predictSymbols(String preceding,String rawPrefix,int limit){
        return predictSymbols(preceding,rawPrefix,limit,word->true);
    }
    synchronized List<String> predictSymbols(String preceding,String rawPrefix,int limit,
                                             java.util.function.Predicate<String> allowed){
        if(limit<=0)return Collections.emptyList();
        String a=norm(preceding),prefix=norm(rawPrefix);
        if(!prefix.isEmpty()&&!isSymbol(prefix))return Collections.emptyList();
        if(a.isEmpty())a=START;
        Map<String,Integer> next=counts.getOrDefault(a,Collections.emptyMap());
        List<String> result=new ArrayList<>();
        for(Map.Entry<String,Integer> e:next.entrySet())
            if(e.getValue()>0&&isSymbol(e.getKey())&&e.getKey().startsWith(prefix)&&
                !e.getKey().equals(prefix)&&allowed.test(e.getKey()))
                result.add(e.getKey());
        result.sort((x,y)->{
            int order=Integer.compare(next.get(y),next.get(x));
            return order!=0?order:x.compareTo(y);
        });
        if(!prefix.isEmpty()&&result.size()<limit){
            Map<String,Integer> overall=new HashMap<>();
            for(Map<String,Integer> after:counts.values())for(Map.Entry<String,Integer> entry:after.entrySet()){
                String mark=entry.getKey();
                if(mark.startsWith(prefix)&&!mark.equals(prefix)&&isSymbol(mark)&&entry.getValue()>0&&allowed.test(mark))
                    overall.merge(mark,entry.getValue(),Integer::sum);
            }
            List<String> global=new ArrayList<>(overall.keySet());
            global.sort((x,y)->{
                int c=Integer.compare(overall.get(y),overall.get(x));return c!=0?c:x.compareTo(y);
            });
            for(String mark:global){
                if(result.size()>=limit)break;
                if(!result.contains(mark))result.add(mark);
            }
        }
        return new ArrayList<>(result.subList(0,Math.min(limit,result.size())));
    }
    private static Map<String,Double> recentShares(ArrayDeque<String> tokens) {
        if(tokens==null||tokens.isEmpty())return Collections.emptyMap();
        Map<String,Double> scores=new HashMap<>();double weight=1,total=0;
        for(java.util.Iterator<String> it=tokens.descendingIterator();it.hasNext();) {
            scores.merge(it.next(),weight,Double::sum);total+=weight;weight*=0.75;
        }
        for(Map.Entry<String,Double> s:scores.entrySet())s.setValue(s.getValue()/total);
        return scores;
    }
}
