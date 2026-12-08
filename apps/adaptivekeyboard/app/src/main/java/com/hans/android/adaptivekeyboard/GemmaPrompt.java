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
        final double recent;
        Evidence(String w,int t,int s,int p,int tr,int c,double r){
            word=w;typed=t;selected=s;pair=p;triple=tr;choices=c;recent=r;
        }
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
        final boolean topicalExamples;
        Request(String p,String c,String f,List<Evidence> e,List<String> words){
            this(p,c,f,e,words,false,"",Collections.emptyList());
        }
        Request(String p,String c,String f,List<Evidence> e,List<String> words,
                boolean allowSymbols,String symbolPrefix,List<String> marks){
            this(p,c,f,e,words,allowSymbols,symbolPrefix,marks,
                p.endsWith(c)&&(p.startsWith("Previously used phrases: ")||
                    p.substring(0,p.length()-c.length()).contains("\n\n")));
        }
        Request(String p,String c,String f,List<Evidence> e,List<String> words,
                boolean allowSymbols,String symbolPrefix,List<String> marks,boolean topicalExamples){
            prompt=p;completed=c;fragment=f;evidence=e;candidates=words;
            this.allowSymbols=allowSymbols;this.symbolPrefix=symbolPrefix;this.symbolCandidates=marks;
            this.topicalExamples=topicalExamples;
        }
        Request withSymbols(String prefix,List<String> marks){
            if(!fragment.isEmpty()||completed.isEmpty())return this;
            String symbol=TokenHistory.isSymbol(prefix)?prefix:"";
            List<String> safe=new ArrayList<>();
            for(String mark:marks){
                if(safe.size()>=6)break;
                if(TokenHistory.isSymbol(mark)&&mark.startsWith(symbol)&&!mark.equals(symbol)&&!safe.contains(mark))
                    safe.add(mark);
            }
            return new Request(prompt,completed,fragment,evidence,candidates,true,symbol,Collections.unmodifiableList(safe),topicalExamples);
        }
    }
    private static String norm(String s){return TextContext.normalize(Normalizer.normalize(s,Normalizer.Form.NFC));}
    static String lastSentences(String text){
        // Walk back over two previous sentence boundaries. A final delimiter
        // is not a new nonempty sentence; retain three actual text sentences.
        String s=text==null?"":trimTrailing(text);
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
        int limited=Math.max(cut,s.length()-MAX_CHARS);
        if(limited>cut){
            int at=limited;
            while(at<s.length()&&!Character.isWhitespace(s.charAt(at)))at++;
            if(at<s.length())limited=at+1;
            if(limited<s.length()&&Character.isLowSurrogate(s.charAt(limited)))limited++;
        }
        int start=Math.min(s.length(),limited);
        while(start<s.length()&&Character.isWhitespace(s.charAt(start)))start++;
        return s.substring(start);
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
    /** Add compact, genuinely observed earlier phrases. Preserve the
     * independent statistical row, candidate constraints and the already
     * validated message-opening behavior. No active fragment in this
     * extra context: successive letters reuse exactly the same prompt. */
    static Request personalizedRequest(PredictionModel model,String before,TextContext tc,
                                       List<Evidence> evidence,List<String> candidates){
        Request actual=contextStableRequest(model,before,tc,evidence,candidates);
        if(actual.completed.isEmpty())return actual;
        List<PredictionModel.PersonalPhrase> phrases=model.personalPhrases(actual.completed);
        if(phrases.isEmpty())return actual;
        StringBuilder extra=new StringBuilder();
        for(PredictionModel.PersonalPhrase p:phrases){
            if(extra.length()+p.text.length()>150)break;
            if(extra.length()>0)extra.append("; ");
            extra.append(p.text);
        }
        if(extra.length()==0)return actual;
        String prompt="Previously used phrases: "+extra+". "+
            (actual.prompt.equals(actual.completed)?"Text: ":"")+actual.prompt;
        return new Request(prompt,actual.completed,actual.fragment,actual.evidence,actual.candidates);
    }
    /** Present recalled phrases as short natural examples, not as prose
     * about frequencies. Candidate scoring still receives the live
     * personal evidence, including both manually typed and selected uses. */
    static Request naturalPersonalRequest(PredictionModel model,String before,TextContext tc,
                                          List<Evidence> evidence,List<String> candidates){
        Request actual=personalizedRequest(model,before,tc,evidence,candidates);
        if(actual.completed.isEmpty()||!actual.prompt.endsWith(actual.completed))return actual;
        String header=actual.prompt.substring(0,actual.prompt.length()-actual.completed.length());
        boolean frequencies=header.contains("Previously used words and frequencies: ");
        String phrases="";
        String prefix="Previously used phrases: ";
        if(header.startsWith(prefix)){
            String tail=header.substring(prefix.length());
            int end=tail.indexOf(". ");
            if(end>=0)phrases=tail.substring(0,end);
        }
        if(!frequencies&&phrases.isEmpty())return actual;
        String language=LanguageContext.detect(actual.completed+" ",model);
        String frame="de".equals(language)?"Nachricht: ":"Message: ";
        String prompt=(phrases.isEmpty()?"":phrases.replace("; ",".\n")+".\n\n")+frame+actual.completed;
        return new Request(prompt,actual.completed,actual.fragment,actual.evidence,actual.candidates);
    }
    /** Ephemeral per-editor conditioning. Keep the history header stable
     * while actual text grows, without freezing the current word candidates.
     * Refresh on a sentence boundary, an edit, a changed model/editor, the
     * first available topical phrase, or a bounded number of new words.
     */
    static final int PERSONAL_CONTEXT_WINDOW=6;
    static final double REPETITION_STRENGTH=1.0;
    static final double AUTHORED_STRENGTH=1.4;
    static final double BROAD_PERSONAL_STRENGTH=.8;
    static final class Session {
        private PredictionModel owner;
        private long epoch=Long.MIN_VALUE;
        private String previous="",header="";
        private int anchorWords;
        private boolean topical;
        synchronized void clear(){
            owner=null;epoch=Long.MIN_VALUE;previous="";header="";anchorWords=0;topical=false;
        }
        synchronized Request stabilize(PredictionModel model,long editorEpoch,Request fresh,int window){
            return stabilize(model,editorEpoch,fresh,window,()->true);
        }
        synchronized Request stabilize(PredictionModel model,long editorEpoch,Request fresh,int window,
                                        java.util.function.BooleanSupplier current){
            // A worker superseded by an editor or privacy transition must
            // not reintroduce a just-cleared private conditioning header.
            if(!current.getAsBoolean())return fresh;
            String completed=fresh.completed;
            String h=fresh.prompt.endsWith(completed)?
                fresh.prompt.substring(0,fresh.prompt.length()-completed.length()):null;
            int words=wordCount(completed);
            boolean hasTopic=h!=null&&fresh.topicalExamples;
            boolean extendsText=completed.equals(previous)||
                (!previous.isEmpty()&&completed.startsWith(previous+" "));
            boolean newSentence=GrammarTokens.lastSentenceStart(completed)!=GrammarTokens.lastSentenceStart(previous);
            if(owner!=model||epoch!=editorEpoch||h==null||!extendsText||
                words<=2||wordCount(previous)<=2||newSentence||
                words-anchorWords>=window||(!topical&&hasTopic)){
                owner=model;epoch=editorEpoch;header=h==null?"":h;
                anchorWords=words;topical=hasTopic;
            }
            previous=completed;
            if(h==null)return fresh;
            return new Request(header+completed,completed,fresh.fragment,fresh.evidence,fresh.candidates,
                fresh.allowSymbols,fresh.symbolPrefix,fresh.symbolCandidates,topical);
        }
        private static int wordCount(String text){
            int n=0;for(GrammarTokens.Token t:GrammarTokens.tokenize(text))if(t.word)n++;
            return n;
        }
    }

    private static final Set<String> COMMON_REPETITION_WORDS=Set.of(
        "that","this","these","those","with","from","have","will","would","could","should","shall",
        "they","them","their","there","then","than","when","where","what","which","your","some",
        "more","most","such","also","only","into","over","been","being","were","very","just",
        "aber","auch","eine","einen","einem","einer","eines","dies","diese","dieser","dieses",
        "dass","wenn","dann","noch","nicht","sich","sein","seine","ihre","ihren","ihrem",
        "haben","hatte","wird","werden","wurde","würde","kann","können","soll","sollen",
        "muss","müssen","oder","mehr","sehr","nach","über","unter","beim","durch","damit",
        "hier","dort","weil","welche","welcher","unser","unsere","euch","ihnen","wieder");
    static boolean commonRepetitionWord(String word){return COMMON_REPETITION_WORDS.contains(word);}
    /** A soft model-score adjustment, never an unscored statistical
     * fallback. Repeated content words and repeated sequences are
     * discouraged only for untyped next-word proposals. */
    static double repetitionPenalty(Request request,String word){
        if(!request.fragment.isEmpty())return 0;
        String key=norm(word);
        List<String> context=new ArrayList<>();
        for(GrammarTokens.Token t:GrammarTokens.tokenize(request.completed))if(t.word)context.add(norm(t.text));
        int n=context.size();if(n==0)return 0;
        int start=Math.max(0,n-22),occurrences=0,nearest=100;
        double penalty=0;
        for(int i=start;i<n;i++)if(context.get(i).equals(key)){
            occurrences++;nearest=n-i;
        }
        boolean content=key.length()>=4&&!COMMON_REPETITION_WORDS.contains(key);
        if(content){
            if(occurrences>=2)penalty+=Math.min(3.8,1.15*occurrences);
            if(nearest<=4)penalty+=1.2;
        }
        if(context.get(n-1).equals(key))penalty+=2.8;
        int pairs=0,triples=0;
        for(int i=start;i<n-1;i++){
            if(context.get(i).equals(context.get(n-1))&&context.get(i+1).equals(key))pairs++;
            if(n>=2&&i+2<n&&context.get(i).equals(context.get(n-2))&&
               context.get(i+1).equals(context.get(n-1))&&context.get(i+2).equals(key))triples++;
        }
        if(pairs>0&&(content||pairs>1))penalty+=Math.min(3,1.1*pairs);
        if(triples>0)penalty+=Math.min(4,2.0*triples);
        // Respect independently typed contextual habits. Legacy transition
        // counts include both input sources, so do not claim a triple was
        // manually typed merely because the word itself was.
        for(Evidence e:request.evidence)if(norm(e.word).equals(key)&&e.triple>=2&&e.typed-e.selected>=2){
            penalty*=.45;break;
        }
        return Math.min(7,penalty);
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
    /** Offer the most relevant manually authored candidates to the real
     * decoder, preserving its four fixed-path budget. No statistical-only
     * candidate is displayed in the neural row. */
    static Request authoredCandidates(PredictionModel model,Request r,Map<String,Double> prior,
                                      List<String> upper){
        if(prior.isEmpty()||!r.fragment.isEmpty())return r;
        Set<String> excluded=new HashSet<>();
        for(String w:upper)excluded.add(norm(w));
        LinkedHashMap<String,String> words=new LinkedHashMap<>();
        for(String key:prior.keySet()){
            if(words.size()>=2)break;
            String w=model.observedSurface(key);
            if(!excluded.contains(key)&&PersonalNextWords.valid(w)&&compatible(w,r.fragment))
                words.putIfAbsent(key,w);
        }
        for(String w:r.candidates)if(words.size()<MAX_CANDIDATES)words.putIfAbsent(norm(w),w);
        return new Request(r.prompt,r.completed,r.fragment,r.evidence,
            Collections.unmodifiableList(new ArrayList<>(words.values())),r.allowSymbols,r.symbolPrefix,r.symbolCandidates,r.topicalExamples);
    }
    /** Keep the existing source-aware shortlist first. Broader retrieval
     * may reserve one additional fixed path for a related learned word or
     * an independently used exact completion. Never exceed the native
     * four-fixed-path budget or insert an unscored result. */
    static Request broaderCandidates(PredictionModel model,Request r,Map<String,Double> authored,
                                     PredictionModel.BroaderHistory broader,List<String> upper){
        Set<String> excluded=new HashSet<>();
        for(String w:upper)excluded.add(norm(w));
        LinkedHashMap<String,String> words=new LinkedHashMap<>();
        if(r.fragment.isEmpty())for(String key:authored.keySet()){
            if(words.size()>=2)break;
            String word=model.observedSurface(key);
            if(!excluded.contains(key)&&PersonalNextWords.valid(word)&&compatible(word,r.fragment))
                words.putIfAbsent(key,word);
        }
        int limit=words.size()+1;
        for(String word:broader.candidates){
            if(words.size()>=limit)break;
            String key=norm(word);
            if(!excluded.contains(key)&&PersonalNextWords.valid(word)&&exact(word,r.fragment))
                words.putIfAbsent(key,word);
        }
        for(String w:r.candidates)if(words.size()<MAX_CANDIDATES)words.putIfAbsent(norm(w),w);
        return new Request(r.prompt,r.completed,r.fragment,r.evidence,
            Collections.unmodifiableList(new ArrayList<>(words.values())),r.allowSymbols,r.symbolPrefix,r.symbolCandidates,r.topicalExamples);
    }
    /** Natural snippets are observed sequences, not prose about personal
     * statistics. Keep the actual current text last. */
    static Request styleExamplesRequest(PredictionModel model,Request r,String language){
        List<String> examples=model.styleExamples(language);
        if(examples.isEmpty())return r;
        StringBuilder p=new StringBuilder();
        for(String sample:examples)p.append(sample).append(".\n");
        p.append("\n");
        p.append(r.prompt);
        return new Request(p.toString(),r.completed,r.fragment,r.evidence,r.candidates,
            r.allowSymbols,r.symbolPrefix,r.symbolCandidates,r.topicalExamples);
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
        return rankGenerated(statistics,generated,request,limit,0);
    }
    static List<String> rankGenerated(List<String> statistics,List<ScoredWord> generated,
                                      Request request,int limit,double repetitionStrength){
        return rankGenerated(statistics,generated,request,limit,repetitionStrength,Collections.emptyMap(),0);
    }
    static List<String> rankGenerated(List<String> statistics,List<ScoredWord> generated,
                                      Request request,int limit,double repetitionStrength,
                                      Map<String,Double> authoredPrior,double priorStrength){
        return rankGenerated(statistics,generated,request,limit,repetitionStrength,authoredPrior,
            priorStrength,Collections.emptyMap(),Collections.emptyMap(),0);
    }
    static List<String> rankGenerated(List<String> statistics,List<ScoredWord> generated,
                                      Request request,int limit,double repetitionStrength,
                                      Map<String,Double> authoredPrior,double priorStrength,
                                      Map<String,Double> vocabulary,Map<String,Double> topics,double broadStrength){
        Set<String> excluded=new HashSet<>();
        for(String word:statistics)excluded.add(norm(word));
        Map<String,Double> scores=new HashMap<>();
        Map<String,String> forms=new HashMap<>();
        double bestModel=Double.NEGATIVE_INFINITY;
        for(ScoredWord w:generated)
            if(PersonalNextWords.valid(w.word)&&compatible(w.word,request.fragment)&&
                !excluded.contains(norm(w.word))&&Double.isFinite(w.logProbability))
                bestModel=Math.max(bestModel,w.logProbability);
        TextContext completed=TextContext.fromBeforeCursor(request.completed+" ");
        String repeated=request.fragment.isEmpty()&&norm(completed.previous).equals(norm(completed.beforePrevious))?
            norm(completed.previous):"";
        for(ScoredWord w:generated){
            boolean symbol=request.allowSymbols&&request.fragment.isEmpty()&&TokenHistory.isSymbol(w.word)&&
                w.word.startsWith(request.symbolPrefix)&&!w.word.equals(request.symbolPrefix);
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
            if(repetitionStrength>0)score-=repetitionStrength*repetitionPenalty(request,w.word);
            if(request.fragment.isEmpty()&&priorStrength>0)
                score+=priorStrength*authoredPrior.getOrDefault(key,0.0);
            // Personal usage adjusts the real model score, but do not
            // promote a wildly implausible unrelated word. Exact typed
            // completions keep their existing spelling rules.
            if(broadStrength>0&&w.logProbability>=bestModel-7.0){
                double bonus=vocabulary.getOrDefault(key,0.0)+topics.getOrDefault(key,0.0);
                if(!request.fragment.isEmpty()&&!exact(w.word,request.fragment))bonus=0;
                score+=broadStrength*Math.min(3.8,bonus);
            }
            if(!scores.containsKey(key)||scores.get(key)<score){scores.put(key,score);forms.put(key,w.word);}
        }
        List<String> ranked=new ArrayList<>(scores.keySet());
        ranked.sort((a,b)->{int k=Double.compare(scores.get(b),scores.get(a));return k==0?a.compareTo(b):k;});
        List<String> out=new ArrayList<>();
        for(String key:ranked){if(out.size()>=limit)break;out.add(forms.get(key));}
        return out;
    }
    /** The historical 0.34 ranking, without later repetition or personal
     * reweighting. The optional symbol branch does not alter word scores. */
    static List<String> rankRestored034(List<String> statistics,List<ScoredWord> generated,
                                      Request request,int limit){
        Set<String> excluded=new HashSet<>();
        for(String word:statistics)excluded.add(norm(word));
        Map<String,Double> scores=new HashMap<>();
        Map<String,String> forms=new HashMap<>();
        for(ScoredWord w:generated){
            boolean symbol=request.allowSymbols&&request.fragment.isEmpty()&&TokenHistory.isSymbol(w.word)&&
                w.word.startsWith(request.symbolPrefix)&&!w.word.equals(request.symbolPrefix);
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
