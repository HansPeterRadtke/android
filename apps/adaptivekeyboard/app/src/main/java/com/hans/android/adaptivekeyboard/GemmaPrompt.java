package com.hans.android.adaptivekeyboard;

import java.util.*;
import java.text.Normalizer;

/** Pure policy: completed context, active word, small evidence list. The
 * fragment is a decoding constraint, not a repeatedly rewritten instruction.
 * Keep raw text last: natural continuation won for both base and instruction-trained models. Legacy class name retained for benchmark compatibility.
 */
final class GemmaPrompt {
    static final int MAX_CHARS=1600, MAX_HISTORY=8, MAX_CANDIDATES=12;
    static final class Evidence {
        final String word;final int typed,selected,pair,triple,choices;
        final int pairManual,pairSelected,tripleManual,tripleSelected;
        final double recent;
        Evidence(String w,int t,int s,int p,int tr,int c,double r){
            this(w,t,s,p,tr,c,r,0,0,0,0);
        }
        Evidence(String w,int t,int s,int p,int tr,int c,double r,
                 int pm,int ps,int tm,int ts){
            word=w;typed=t;selected=s;pair=p;triple=tr;choices=c;recent=r;
            // Legacy or inconsistent source counts must not be presented as
            // independently typed observations. Keep the inclusive total.
            boolean pairValid=pm>=0&&ps>=0&&(long)pm+ps<=p;
            boolean tripleValid=tm>=0&&ts>=0&&(long)tm+ts<=tr;
            pairManual=pairValid?pm:0;pairSelected=pairValid?ps:0;
            tripleManual=tripleValid?tm:0;tripleSelected=tripleValid?ts:0;
        }
        int contextManual(){return triple>0?tripleManual:pairManual;}
        int contextSelected(){return triple>0?tripleSelected:pairSelected;}
        int contextUnknown(){return contextualCount()-contextManual()-contextSelected();}
        int count(){return Math.max(Math.max(typed,selected),Math.max(pair,triple));}
        int contextualCount(){return triple>0?triple:pair;}
        double bonus(){return Math.min(7,Math.log1p(count())*.6+
            Math.log1p(contextualCount())*1.6+Math.log1p(choices)*.7+recent);}
    }
    static final class ScoredWord {
        final String word;final double logProbability;
        ScoredWord(String w,double p){word=w;logProbability=p;}
    }
    static final class Request {
        final String prompt,completed,fragment;
        final List<Evidence> evidence;final List<String> candidates;
        final boolean allowSymbols;
        final String symbolPrefix;
        final List<String> symbolCandidates;
        Request(String p,String c,String f,List<Evidence> e,List<String> words){
            this(p,c,f,e,words,false,"",Collections.emptyList());
        }
        Request(String p,String c,String f,List<Evidence> e,List<String> words,
                boolean symbols,String prefix,List<String> marks){
            prompt=p;completed=c;fragment=f;evidence=e;candidates=words;
            allowSymbols=symbols;symbolPrefix=prefix;symbolCandidates=marks;
        }
        Request withSymbols(String prefix,List<String> marks){
            if(!fragment.isEmpty()||completed.isEmpty())return this;
            String symbol=TokenHistory.isSymbol(prefix)?prefix:"";
            List<String> safe=new ArrayList<>();
            PunctuationSuggestions punctuation=PunctuationSuggestions.forRequest(completed,symbol);
            for(String mark:marks){
                if(safe.size()>=6)break;
                if(TokenHistory.isSymbol(mark)&&mark.startsWith(symbol)&&punctuation.allows(mark)&&!safe.contains(mark))
                    safe.add(mark);
            }
            return new Request(prompt,completed,fragment,evidence,candidates,true,symbol,Collections.unmodifiableList(safe));
        }
    }
    private static String norm(String s){return TextContext.normalize(Normalizer.normalize(s,Normalizer.Form.NFC));}
    static String lastSentences(String text){
        // Walk back over two previous sentence boundaries. A final delimiter
        // is not a new nonempty sentence; retain three actual text sentences.
        String raw=text==null?"":text;
        String s=trimTrailing(raw);
        // Ordinary spaces are represented by the native word-start token.
        // Explicit line separators are different: they are already part of
        // the editor's context, and must not disappear before inference.
        String suffix=raw.substring(s.length());
        if(suffix.indexOf('\n')<0&&suffix.indexOf('\r')<0)suffix="";
        if(suffix.length()>=MAX_CHARS)return suffix.substring(suffix.length()-MAX_CHARS);
        int end=s.length(), cut=0, boundaries=0;
        while(end>0&&boundaries<3){
            int k=GrammarTokens.lastSentenceStart(s.substring(0,end));
            if(k<=0)break;
            boolean hasText=false;
            for(int i=k;i<end;i++)if(Character.isLetterOrDigit(s.charAt(i))){hasText=true;break;}
            if(hasText){
                boundaries++;if(boundaries==3){cut=k;break;}
            }
            end=k-1;
            // "!!!!" and "?!" are a single sentence boundary, not a series
            // of empty sentences. Skip the entire run while walking backward.
            while(end>0&&".!?\n\r".indexOf(s.charAt(end-1))>=0)end--;
        }
        int limited=Math.max(cut,s.length()+suffix.length()-MAX_CHARS);
        if(limited>cut){
            int at=limited;
            while(at<s.length()&&!Character.isWhitespace(s.charAt(at)))at++;
            if(at<s.length())limited=at+1;
            if(limited<s.length()&&Character.isLowSurrogate(s.charAt(limited)))limited++;
        }
        int start=Math.min(s.length(),limited);
        while(start<s.length()&&Character.isWhitespace(s.charAt(start)))start++;
        return s.substring(start)+suffix;
    }
    private static String trimTrailing(String s){
        int n=s.length();
        while(n>0&&Character.isWhitespace(s.charAt(n-1)))n--;
        return s.substring(0,n);
    }
    static Request request(String before,String fragment,List<Evidence> evidence,List<String> candidates){
        String text=before==null?"":before;
        String f=fragment==null?"":fragment;
        // Never subtract a guessed prefix from a mismatched editor snapshot.
        String completed=text.endsWith(f)?text.substring(0,text.length()-f.length()):text;
        completed=lastSentences(completed);
        List<Evidence> safe=new ArrayList<>();
        Set<String> seen=new HashSet<>();
        for(Evidence e:evidence){
            if(safe.size()>=MAX_HISTORY)break;
            if(PersonalNextWords.valid(e.word)&&e.count()>0&&seen.add(norm(e.word)))safe.add(e);
        }
        String prompt=completed;
        if(!safe.isEmpty()&&!completed.isEmpty()){
            StringBuilder p=new StringBuilder("Predict the next single word. Previously used candidate words and frequencies: ");
            for(Evidence e:safe){
                if(p.charAt(p.length()-1)!=' ')p.append(", ");
                p.append(e.word).append('=').append(e.contextualCount()>0?e.contextualCount():e.count());
            }
            prompt=p.append(". Text: ").append(completed).toString();
        }
        List<String> words=new ArrayList<>();Set<String> cs=new HashSet<>();
        // Context-specific history is preserved separately. Provide remaining
        // known spellings and likely typo corrections to the native scorer.
        for(Evidence e:safe)if(compatible(e.word,f)&&cs.add(norm(e.word)))words.add(e.word);
        for(String w:candidates){
            if(words.size()>=MAX_CANDIDATES)break;
            if(PersonalNextWords.valid(w)&&compatible(w,f)&&cs.add(norm(w)))words.add(w);
        }
        return new Request(prompt,completed,f,Collections.unmodifiableList(safe),Collections.unmodifiableList(words));
    }
    /** Keep the model context independent of the unfinished word. The
     * historical frequencies describe the completed context. All actual
     * prefix-specific history, spellings and candidate constraints remain
     * available to the decoder and are recalculated on every keypress.
     * This is the compact stable-context variant verified by the benchmark.
     */
    static Request contextStableRequest(PredictionModel model,String before,TextContext tc,
                                        List<Evidence> evidence,List<String> candidates){
        Request actual=request(before,tc.prefix,evidence,candidates);
        String completed=before.endsWith(tc.prefix)?
            before.substring(0,before.length()-tc.prefix.length()):before;
        String stableLanguage=LanguageContext.detect(completed+" ",model);
        List<Evidence> stable=model.gemmaEvidence("",tc.previous,tc.beforePrevious,stableLanguage);
        Request context=request(before,tc.prefix,stable,Collections.emptyList());
        String prompt=context.prompt;
        String start="Predict the next single word. Previously used candidate words and frequencies: ";
        if(prompt.startsWith(start))prompt="Previously used words and frequencies: "+prompt.substring(start.length());
        // LFM's unconditioned BOS distribution favors question/answer
        // markers, not conversational first words. A short frame supplies
        // the missing genre only until there are three completed words of
        // actual context. Never insert the frame into the editor or history.
        if(actual.completed.isEmpty()||actual.completed.split("\\s+").length<=2){
            String language=openingLanguage(model,before,tc,stable);
            String frame="de".equals(language)?"Anfang einer Nachricht:":"A casual message:";
            if(prompt.startsWith("Previously used words and frequencies: ")){
                int at=prompt.indexOf(". Text: ");
                if(at>=0)prompt=prompt.substring(0,at+2)+frame+" "+prompt.substring(at+8);
                else prompt=frame+(actual.completed.isEmpty()?"":" "+actual.completed);
            }else prompt=frame+(actual.completed.isEmpty()?"":" "+actual.completed);
        }
        return new Request(prompt,actual.completed,actual.fragment,actual.evidence,actual.candidates);
    }
    private static String openingLanguage(PredictionModel model,String before,TextContext tc,List<Evidence> stable){
        String language=LanguageContext.detect(before,model);
        if(!tc.previous.isEmpty())return language;
        double signal=model.signal(norm(tc.prefix));
        if(Math.abs(signal)>=.6)return signal>0?"en":"de";
        double balance=0,weight=0;
        for(Evidence h:stable){
            double s=model.signal(norm(h.word));
            if(s==0)s=CommonLexiconCase.languageSignal(norm(h.word));
            double count=Math.log1p(h.contextualCount()>0?h.contextualCount():h.count());
            balance+=s*count;weight+=Math.abs(s)*count;
        }
        if(weight>0&&Math.abs(balance)>=.25*weight)return balance>0?"en":"de";
        return language;
    }
    static boolean exact(String word,String prefix){return norm(word).startsWith(norm(prefix));}
    static boolean compatible(String word,String prefix){
        if(exact(word,prefix))return true;
        String p=norm(prefix),w=norm(word);
        if(p.length()<3||p.length()>24)return false;
        for(int n=Math.max(1,p.length()-1);n<=Math.min(w.length(),p.length()+1);n++)
            if(oneEdit(p,w.substring(0,n)))return true;
        return false;
    }
    static boolean oneEdit(String a,String b){
        if(Math.abs(a.length()-b.length())>1)return false;
        int i=0,j=0,k=0;
        while(i<a.length()&&j<b.length()){
            if(a.charAt(i)==b.charAt(j)){i++;j++;continue;}
            if(++k>1)return false;
            if(a.length()>b.length())i++;
            else if(a.length()<b.length())j++;
            else if(i+1<a.length()&&j+1<b.length()&&a.charAt(i)==b.charAt(j+1)&&a.charAt(i+1)==b.charAt(j)){i+=2;j+=2;}
            else{i++;j++;}
        }
        return k+(a.length()-i)+(b.length()-j)<=1;
    }
    /** Only actual model-scored candidates may occupy the LLM row.
     * Statistics are already part of the prompt, never added as unscored
     * lower-row fallback or used to displace an upper-row suggestion. */
    static List<String> rankGenerated(List<String> statistics,List<ScoredWord> generated,
                                      Request request,int limit){
        Set<String> excluded=new HashSet<>();
        for(String word:statistics)excluded.add(norm(word));
        Map<String,Double> scores=new HashMap<>();
        Map<String,String> forms=new HashMap<>();
        TextContext completed=TextContext.fromBeforeCursor(request.completed+" ");
        String repeated=request.fragment.isEmpty()&&norm(completed.previous).equals(norm(completed.beforePrevious))?
            norm(completed.previous):"";
        PunctuationSuggestions punctuation=PunctuationSuggestions.forRequest(request.completed,request.symbolPrefix);
        for(ScoredWord w:generated){
            boolean symbol=request.allowSymbols&&request.fragment.isEmpty()&&TokenHistory.isSymbol(w.word)&&
                w.word.startsWith(request.symbolPrefix)&&punctuation.allows(w.word);
            if(!Double.isFinite(w.logProbability)||(!symbol&&
                (!PersonalNextWords.valid(w.word)||!compatible(w.word,request.fragment))))continue;
            String key=norm(w.word);
            if(excluded.contains(key))continue;
            if(symbol){
                if(!scores.containsKey(key)||scores.get(key)<w.logProbability){
                    scores.put(key,w.logProbability);forms.put(key,w.word);
                }
                continue;
            }
            if(!repeated.isEmpty()&&repeated.equals(key)&&
                request.evidence.stream().noneMatch(e->e.triple>0&&norm(e.word).equals(key)))continue;
            // Fuzzy alternatives require a real dictionary/history candidate.
            // Exact-prefix open model generation remains unrestricted.
            if(!exact(w.word,request.fragment)&&request.candidates.stream().noneMatch(c->norm(c).equals(key)))continue;
            double score=w.logProbability-(exact(w.word,request.fragment)?0:2.0);
            if(!scores.containsKey(key)||scores.get(key)<score){scores.put(key,score);forms.put(key,w.word);}
        }
        List<String> ranked=new ArrayList<>(scores.keySet());
        ranked.sort((a,b)->{int k=Double.compare(scores.get(b),scores.get(a));return k==0?a.compareTo(b):k;});
        List<String> out=new ArrayList<>();
        for(String key:ranked){if(out.size()>=limit)break;out.add(forms.get(key));}
        return out;
    }
}
