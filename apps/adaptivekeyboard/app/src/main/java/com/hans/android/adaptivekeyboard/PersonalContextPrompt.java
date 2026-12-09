package com.hans.android.adaptivekeyboard;

import java.util.*;

/** Supplies observed vocabulary and genuine local word transitions as
 * ordinary text. No statistical score is added to a model prediction.
 * The native word decoder and the independent statistical row are unchanged. */
final class PersonalContextPrompt {
    private PersonalContextPrompt(){}
    static GemmaPrompt.Request request(PredictionModel model,String before,TextContext tc,
            List<GemmaPrompt.Evidence> evidence,List<String> candidates){
        GemmaPrompt.Request base=GemmaPrompt.contextStableRequest(model,before,tc,evidence,candidates);
        if(base.completed.isEmpty())return base;
        String completed=base.completed;
        String language=LanguageContext.detect(completed+" ",model);
        List<String> topics=model.subjectTerms(language);
        List<GemmaPrompt.Evidence> stable=model.gemmaEvidence("",tc.previous,tc.beforePrevious,language);
        int strongest=0;
        for(GemmaPrompt.Evidence item:stable)strongest=Math.max(strongest,item.contextualCount());
        List<GemmaPrompt.Evidence> supported=new ArrayList<>();
        for(GemmaPrompt.Evidence item:stable)
            if(item.contextualCount()>=2&&item.contextualCount()*4L>=strongest&&
               (tc.beforePrevious.isEmpty()||item.triple>0))supported.add(item);
        supported.sort((a,b)->{
            int c=Integer.compare(b.contextualCount(),a.contextualCount());
            return c!=0?c:TextContext.normalize(a.word).compareTo(TextContext.normalize(b.word));
        });
        String terms=String.join(", ",topics.subList(0,Math.min(4,topics.size())));
        String tail=completed;
        if(completed.split("\\s+").length<=2)
            tail=("de".equals(language)?"Anfang einer Nachricht:":"A casual message:")+" "+completed;
        List<String> phrases=new ArrayList<>();
        if(!tc.previous.isEmpty()&&supported.size()>=2){
            for(GemmaPrompt.Evidence item:supported){
                if(phrases.size()>=6)break;
                String prefix=item.triple>0&&!tc.beforePrevious.isEmpty()?tc.beforePrevious+" ":"";
                phrases.add(prefix+tc.previous+" "+item.word);
            }
        }
        String profile=terms;
        if(!phrases.isEmpty())profile+="\n"+String.join("\n",phrases);
        if(profile.isBlank())return base;
        return new GemmaPrompt.Request(profile+"\n\n"+tail,completed,base.fragment,base.evidence,base.candidates);
    }
}
